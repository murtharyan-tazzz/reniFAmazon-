package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AiShoppingRepository
import com.example.data.HandoffDraft
import com.example.data.IncomingShareEvent
import com.example.data.MuseCartRepository
import com.example.data.MuseSettings
import com.example.data.SavedProduct
import com.example.data.UiState
import com.example.firebase.configureAppCheck
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.performSignOut
import com.example.ui.components.ComparisonSheet
import com.example.ui.components.MuseHandoffSheet
import com.example.ui.components.ProductAnalysisSheet
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.MuseScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.MuseCartTheme
import com.example.ui.viewmodel.MuseCartViewModel
import com.example.util.openExternalUrl
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    SEARCH("Search", Icons.Rounded.Search, Icons.Outlined.Search, "nav_search"),
    BROWSER("Amazon", Icons.Rounded.Language, Icons.Outlined.Language, "nav_browser"),
    VAULT("Vault", Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder, "nav_vault"),
    MUSE("Muse", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_muse")
}

class MainActivity : ComponentActivity() {

    private val incomingShareFlow = MutableStateFlow<IncomingShareEvent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge rendering
        enableEdgeToEdge()

        extractIncomingShare(intent)

        setContent {
            MuseCartTheme {
                MuseCartRoot(
                    incomingShareEvents = incomingShareFlow.asStateFlow(),
                    onShareEventConsumed = { incomingShareFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingShare(intent)
    }

    private fun extractIncomingShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val mime = intent.type.orEmpty()
        when {
            mime.startsWith("text/") -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!sharedText.isNullOrBlank()) {
                    incomingShareFlow.value = IncomingShareEvent.SharedText(sharedText)
                }
            }
            mime.startsWith("image/") -> {
                val imageUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (imageUri != null) {
                    incomingShareFlow.value = IncomingShareEvent.SharedImage(imageUri)
                }
            }
        }
    }
}

@Composable
private fun MuseCartRoot(
    incomingShareEvents: kotlinx.coroutines.flow.StateFlow<IncomingShareEvent?>,
    onShareEventConsumed: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedMuseCartApp(
                uid = uid,
                userEmail = user.email.orEmpty(),
                userDisplayName = user.displayName.orEmpty(),
                incomingShareEvents = incomingShareEvents,
                onShareEventConsumed = onShareEventConsumed
            )
        }
    }
}

@Composable
private fun AuthenticatedMuseCartApp(
    uid: String,
    userEmail: String,
    userDisplayName: String,
    incomingShareEvents: kotlinx.coroutines.flow.StateFlow<IncomingShareEvent?>,
    onShareEventConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val vm: MuseCartViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                MuseCartViewModel(
                    repository = MuseCartRepository(context),
                    aiRepository = AiShoppingRepository(),
                    userId = uid
                )
            }
        }
    )

    var selectedTab by remember { mutableStateOf(AppTab.SEARCH) }
    val snackbarHostState = remember { SnackbarHostState() }

    val searchesState by vm.searchesState.collectAsStateWithLifecycle()
    val productsState by vm.productsState.collectAsStateWithLifecycle()
    val handoffsState by vm.handoffsState.collectAsStateWithLifecycle()
    val settingsState by vm.settingsState.collectAsStateWithLifecycle()
    val searchBriefState by vm.searchBriefState.collectAsStateWithLifecycle()
    val productAnalysisState by vm.productAnalysisState.collectAsStateWithLifecycle()
    val showAnalysisSheet by vm.showAnalysisSheet.collectAsStateWithLifecycle()
    val browserTargetUrl by vm.browserTargetUrl.collectAsStateWithLifecycle()
    val comparisonState by vm.comparisonState.collectAsStateWithLifecycle()
    val showComparisonSheet by vm.showComparisonSheet.collectAsStateWithLifecycle()
    val activeHandoffDraft by vm.activeHandoffDraft.collectAsStateWithLifecycle()
    val isSendingWebhook by vm.isSendingWebhook.collectAsStateWithLifecycle()
    val chatMessages by vm.chatMessages.collectAsStateWithLifecycle()
    val isChatStreaming by vm.isChatStreaming.collectAsStateWithLifecycle()
    val incomingShare by incomingShareEvents.collectAsStateWithLifecycle()

    val settings = (settingsState as? UiState.Success)?.data ?: MuseSettings(userId = uid)

    // Back handler on non-home tabs returns cleanly to Search
    BackHandler(enabled = selectedTab != AppTab.SEARCH) {
        selectedTab = AppTab.SEARCH
    }

    // Consume shared Amazon links or screenshots from Android Share Sheet
    LaunchedEffect(incomingShare) {
        when (val event = incomingShare) {
            is IncomingShareEvent.SharedText -> {
                selectedTab = AppTab.SEARCH
                vm.analyzeSharedText(event.text)
                onShareEventConsumed()
            }
            is IncomingShareEvent.SharedImage -> {
                selectedTab = AppTab.SEARCH
                vm.analyzeScreenshot(context, event.uri)
                onShareEventConsumed()
            }
            null -> Unit
        }
    }

    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        AppTab.SEARCH -> SearchScreen(
                            marketplace = settings.marketplace,
                            searchBriefState = searchBriefState,
                            recentSearchesState = searchesState,
                            onRunSearch = { vm.runAiSearch(it) },
                            onAnalyzeScreenshot = { uri -> vm.analyzeScreenshot(context, uri) },
                            onOpenInAppBrowser = { queryOrUrl ->
                                vm.queueBrowserNavigation(queryOrUrl)
                                selectedTab = AppTab.BROWSER
                            },
                            onSendSearchToMuse = { draft -> vm.openHandoffSheet(draft) },
                            onClearResult = { vm.clearSearchResult() }
                        )

                        AppTab.BROWSER -> BrowserScreen(
                            marketplace = settings.marketplace,
                            targetUrl = browserTargetUrl,
                            onTargetUrlConsumed = { vm.consumeBrowserTargetUrl() },
                            onAnalyzePage = { title, url, excerpt ->
                                vm.analyzeWebPage(title, url, excerpt)
                            }
                        )

                        AppTab.VAULT -> VaultScreen(
                            productsState = productsState,
                            searchesState = searchesState,
                            onSendToMuse = { draft -> vm.openHandoffSheet(draft) },
                            onCompareProducts = { selected -> vm.compareSelectedProducts(selected) },
                            onUpdateProductNotes = { id, note, target -> vm.updateProductNotes(id, note, target) },
                            onDeleteProduct = { vm.deleteProduct(it) },
                            onDeleteSearch = { vm.deleteSearch(it) },
                            onOpenInAppBrowser = { queryOrUrl ->
                                vm.queueBrowserNavigation(queryOrUrl)
                                selectedTab = AppTab.BROWSER
                            }
                        )

                        AppTab.MUSE -> MuseScreen(
                            userEmail = userEmail,
                            userDisplayName = userDisplayName,
                            settings = settings,
                            productsState = productsState,
                            handoffsState = handoffsState,
                            chatMessages = chatMessages,
                            isChatStreaming = isChatStreaming,
                            onSendChat = { vm.sendMusePrepMessage(it) },
                            onClearChat = { vm.clearChat() },
                            onSendBatchToMuse = { draft -> vm.openHandoffSheet(draft) },
                            onSaveSettings = { vm.saveSettings(it) },
                            onDeleteHandoff = { vm.deleteHandoff(it) },
                            onSignOut = {
                                performSignOut(
                                    credentialManager = credentialManager,
                                    scope = scope
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAnalysisSheet) {
        ProductAnalysisSheet(
            state = productAnalysisState,
            onDismiss = { vm.dismissAnalysisSheet() },
            onSave = { analysis ->
                vm.saveAnalyzedProduct(analysis) {
                    vm.dismissAnalysisSheet()
                }
            },
            onSendToMuse = { analysis ->
                val tempProduct = SavedProduct(
                    title = analysis.title,
                    brand = analysis.brand,
                    asin = analysis.asin,
                    url = analysis.url,
                    priceText = analysis.priceText,
                    ratingText = analysis.ratingText,
                    category = analysis.category,
                    source = analysis.source.name,
                    verdict = analysis.verdict,
                    bestFor = analysis.bestFor,
                    pros = analysis.pros,
                    cons = analysis.cons,
                    museBrief = analysis.museBrief
                )
                vm.dismissAnalysisSheet()
                vm.openHandoffSheet(
                    HandoffDraft(
                        title = analysis.title.take(48),
                        summary = analysis.verdict.take(240),
                        itemCount = 1,
                        products = listOf(tempProduct)
                    )
                )
            },
            onOpenUrl = { url -> openExternalUrl(context, url) }
        )
    }

    if (showComparisonSheet) {
        ComparisonSheet(
            state = comparisonState,
            onDismiss = { vm.dismissComparisonSheet() },
            onSendToMuse = { comp ->
                vm.dismissComparisonSheet()
                vm.openHandoffSheet(
                    HandoffDraft(
                        title = "Comparison Winner: ${comp.winnerTitle.take(32)}",
                        summary = comp.verdict.take(240),
                        itemCount = comp.comparedProducts.size,
                        products = comp.comparedProducts,
                        extraContext = comp.museDecisionMemo
                    )
                )
            }
        )
    }

    activeHandoffDraft?.let { draft ->
        MuseHandoffSheet(
            draft = draft,
            settings = settings,
            isSendingWebhook = isSendingWebhook,
            onDismiss = { vm.dismissHandoffSheet() },
            onSend = { format, channel ->
                vm.executeHandoff(context, draft, format, channel)
            }
        )
    }
}
