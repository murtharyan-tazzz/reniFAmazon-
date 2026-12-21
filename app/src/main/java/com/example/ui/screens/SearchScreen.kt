package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.HandoffDraft
import com.example.data.SavedSearch
import com.example.data.SearchBriefResult
import com.example.data.UiState
import com.example.ui.components.ActionChipCard
import com.example.ui.components.BulletSection
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LoadingCard
import com.example.ui.components.StatusPill
import com.example.util.openAmazonSearchExternal

private val SAMPLE_PROMPTS = listOf(
    "Quiet wireless mechanical keyboard under $120",
    "Compact travel espresso maker for flights",
    "USB-C dock for dual 4K Mac monitors",
    "Noise-cancelling earbuds for running"
)

@Composable
fun SearchScreen(
    marketplace: String,
    searchBriefState: UiState<SearchBriefResult>,
    recentSearchesState: UiState<List<SavedSearch>>,
    onRunSearch: (String) -> Unit,
    onAnalyzeScreenshot: (android.net.Uri) -> Unit,
    onOpenInAppBrowser: (String) -> Unit,
    onSendSearchToMuse: (HandoffDraft) -> Unit,
    onClearResult: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var queryText by rememberSaveable { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onAnalyzeScreenshot(uri)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Hero Banner
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF111827),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.height(176.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_search_banner),
                            contentDescription = "MuseCart editorial glass ribbon banner",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            Color(0xFF0B0F17).copy(alpha = 0.90f),
                                            Color(0xFF1E1B4B).copy(alpha = 0.55f),
                                            Color.Transparent
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatusPill(
                                text = "AI Bridge • $marketplace",
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White,
                                icon = Icons.Rounded.AutoAwesome
                            )
                            Column {
                                Text(
                                    text = "Smart Amazon Search",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Describe what you want, paste an Amazon link, or analyze a screenshot — then hand off straight to Muse.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD5DBE7),
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            // Search Input Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = queryText,
                            onValueChange = { queryText = it },
                            placeholder = {
                                Text(
                                    "What are you looking for? Or paste an amazon.com link...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            trailingIcon = {
                                if (queryText.isNotEmpty()) {
                                    IconButton(onClick = { queryText = "" }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search query"
                                        )
                                    }
                                }
                            },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    focusManager.clearFocus()
                                    onRunSearch(queryText)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_search_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onRunSearch(queryText)
                                },
                                enabled = searchBriefState !is UiState.Loading,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("ai_search_submit_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Research with AI")
                            }

                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("upload_screenshot_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = "Analyze Amazon screenshot",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Shot")
                            }
                        }
                    }
                }
            }

            // Starter suggestion chips
            item {
                Column {
                    Text(
                        text = "Quick ideas",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SAMPLE_PROMPTS.forEach { idea ->
                            ActionChipCard(
                                label = idea,
                                icon = Icons.Rounded.AutoAwesome,
                                onClick = {
                                    queryText = idea
                                    onRunSearch(idea)
                                }
                            )
                        }
                    }
                }
            }

            // AI Search Strategy Output
            item {
                AnimatedVisibility(visible = searchBriefState !is UiState.Idle) {
                    when (searchBriefState) {
                        UiState.Idle -> Unit
                        UiState.Loading -> LoadingCard(
                            title = "Building your Amazon search brief...",
                            subtitle = "Optimizing queries, spec checklists, and a Muse handoff summary."
                        )

                        is UiState.Error -> ErrorBanner(message = searchBriefState.message)

                        is UiState.Success -> {
                            SearchBriefResultCard(
                                result = searchBriefState.data,
                                marketplace = marketplace,
                                onOpenInApp = { q -> onOpenInAppBrowser(q) },
                                onOpenAmazonApp = { q -> openAmazonSearchExternal(context, q, marketplace) },
                                onSendToMuse = { r ->
                                    val tempSearch = SavedSearch(
                                        query = r.query,
                                        summary = r.summary,
                                        priceGuidance = r.priceGuidance,
                                        recommendedQueries = r.recommendedQueries,
                                        keySpecs = r.keySpecs,
                                        redFlags = r.redFlags,
                                        museBrief = r.museBrief
                                    )
                                    onSendSearchToMuse(
                                        HandoffDraft(
                                            title = "Search: ${r.query.take(48)}",
                                            summary = r.summary.take(240),
                                            itemCount = r.recommendedQueries.size.coerceAtLeast(1),
                                            searches = listOf(tempSearch)
                                        )
                                    )
                                },
                                onDismiss = onClearResult
                            )
                        }
                    }
                }
            }

            // Recent Searches from Firestore
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recent AI Searches",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            when (recentSearchesState) {
                UiState.Loading -> {
                    item {
                        LoadingCard(
                            title = "Syncing cloud searches...",
                            subtitle = "Loading your saved strategies from Firestore."
                        )
                    }
                }

                is UiState.Error -> {
                    item { ErrorBanner(message = recentSearchesState.message) }
                }

                UiState.Idle -> Unit

                is UiState.Success -> {
                    val items = recentSearchesState.data.take(6)
                    if (items.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Your AI search strategies will appear here and sync automatically across devices. You can also share any product directly from the Amazon Shopping app into MuseCart.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(items, key = { it.id }) { saved ->
                            RecentSearchRowCard(
                                search = saved,
                                onBrowseAmazon = { onOpenInAppBrowser(saved.recommendedQueries.firstOrNull() ?: saved.query) },
                                onSendToMuse = {
                                    onSendSearchToMuse(
                                        HandoffDraft(
                                            title = "Search: ${saved.query.take(48)}",
                                            summary = saved.summary.take(240),
                                            itemCount = saved.recommendedQueries.size.coerceAtLeast(1),
                                            searches = listOf(saved),
                                            linkedSearchId = saved.id
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SearchBriefResultCard(
    result: SearchBriefResult,
    marketplace: String,
    onOpenInApp: (String) -> Unit,
    onOpenAmazonApp: (String) -> Unit,
    onSendToMuse: (SearchBriefResult) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_brief_result_card")
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(
                        text = "AI Strategy Ready",
                        icon = Icons.Rounded.AutoAwesome
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = result.query,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss strategy")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = result.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))
            StatusPill(
                text = "Typical Range: ${result.priceGuidance}",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                icon = Icons.Rounded.Tune
            )

            if (result.recommendedQueries.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Optimized Amazon Queries",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                result.recommendedQueries.forEach { q ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenInApp(q) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = q,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onOpenAmazonApp(q) },
                                modifier = Modifier
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = "Open query in Amazon app",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (result.keySpecs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                BulletSection(
                    title = "Specs to verify",
                    items = result.keySpecs,
                    icon = Icons.Rounded.Shield,
                    tint = MaterialTheme.colorScheme.secondary
                )
            }

            if (result.redFlags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                BulletSection(
                    title = "Watch for red flags",
                    items = result.redFlags,
                    icon = Icons.Rounded.WarningAmber,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onOpenInApp(result.recommendedQueries.firstOrNull() ?: result.query) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Browse")
                }
                Button(
                    onClick = { onSendToMuse(result) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(50.dp)
                        .testTag("search_result_send_muse_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send to Muse")
                }
            }
        }
    }
}

@Composable
private fun RecentSearchRowCard(
    search: SavedSearch,
    onBrowseAmazon: () -> Unit,
    onSendToMuse: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onBrowseAmazon)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = search.query,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = search.priceGuidance.ifBlank { search.summary },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onSendToMuse) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Send search to Muse",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}
