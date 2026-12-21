package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AiShoppingRepository
import com.example.data.ChatMessage
import com.example.data.ComparisonResult
import com.example.data.HandoffChannel
import com.example.data.HandoffDraft
import com.example.data.HandoffFormat
import com.example.data.HandoffStatus
import com.example.data.MuseCartRepository
import com.example.data.MuseHandoff
import com.example.data.MuseSettings
import com.example.data.ProductAnalysisResult
import com.example.data.ProductSource
import com.example.data.SavedProduct
import com.example.data.SavedSearch
import com.example.data.SearchBriefResult
import com.example.data.UiState
import com.example.util.buildVaultContextSummary
import com.example.util.copyTextToClipboard
import com.example.util.extractFirstUrl
import com.example.util.formatMusePayload
import com.example.util.launchMuseDeepLink
import com.example.util.postMuseWebhook
import com.example.util.resolveOmniboxUrl
import com.example.util.shareTextViaSheet
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

private const val TAG = "MuseCartVM"

class MuseCartViewModel(
    private val repository: MuseCartRepository,
    private val aiRepository: AiShoppingRepository,
    val userId: String
) : ViewModel() {

    private fun <T> mapToUiState(
        flow: kotlinx.coroutines.flow.Flow<T>,
        fallbackError: String
    ): StateFlow<UiState<T>> = flow
        .map<T, UiState<T>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(UiState.Error(root.message ?: fallbackError))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val searchesState: StateFlow<UiState<List<SavedSearch>>> =
        mapToUiState(repository.observeSearches(), "Failed to load saved searches.")

    val productsState: StateFlow<UiState<List<SavedProduct>>> =
        mapToUiState(repository.observeProducts(), "Failed to load saved products.")

    val handoffsState: StateFlow<UiState<List<MuseHandoff>>> =
        mapToUiState(repository.observeHandoffs(), "Failed to load Muse handoff history.")

    val settingsState: StateFlow<UiState<MuseSettings>> =
        mapToUiState(repository.observeSettings(), "Failed to load Muse settings.")

    // Search screen AI state
    private val _searchBriefState = MutableStateFlow<UiState<SearchBriefResult>>(UiState.Idle)
    val searchBriefState: StateFlow<UiState<SearchBriefResult>> = _searchBriefState.asStateFlow()

    // Active product analysis (from WebView, shared Amazon link, or screenshot)
    private val _productAnalysisState = MutableStateFlow<UiState<ProductAnalysisResult>>(UiState.Idle)
    val productAnalysisState: StateFlow<UiState<ProductAnalysisResult>> = _productAnalysisState.asStateFlow()

    private val _showAnalysisSheet = MutableStateFlow(false)
    val showAnalysisSheet: StateFlow<Boolean> = _showAnalysisSheet.asStateFlow()

    // Browser URL control so Search tab can jump straight into in-app Amazon browser
    private val _browserTargetUrl = MutableStateFlow<String?>(null)
    val browserTargetUrl: StateFlow<String?> = _browserTargetUrl.asStateFlow()

    // Side-by-side comparison AI state
    private val _comparisonState = MutableStateFlow<UiState<ComparisonResult>>(UiState.Idle)
    val comparisonState: StateFlow<UiState<ComparisonResult>> = _comparisonState.asStateFlow()

    private val _showComparisonSheet = MutableStateFlow(false)
    val showComparisonSheet: StateFlow<Boolean> = _showComparisonSheet.asStateFlow()

    // Active Muse Handoff modal sheet
    private val _activeHandoffDraft = MutableStateFlow<HandoffDraft?>(null)
    val activeHandoffDraft: StateFlow<HandoffDraft?> = _activeHandoffDraft.asStateFlow()

    private val _isSendingWebhook = MutableStateFlow(false)
    val isSendingWebhook: StateFlow<Boolean> = _isSendingWebhook.asStateFlow()

    // Muse Prep streaming chat state
    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val chatHistory = mutableListOf<Content>()

    // Snackbar / toast event stream
    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    val currentSettings: MuseSettings
        get() = (settingsState.value as? UiState.Success)?.data ?: MuseSettings(userId = userId)

    fun queueBrowserNavigation(urlOrQuery: String) {
        _browserTargetUrl.value = resolveOmniboxUrl(urlOrQuery, currentSettings.marketplace)
    }

    fun consumeBrowserTargetUrl() {
        _browserTargetUrl.value = null
    }

    fun dismissAnalysisSheet() {
        _showAnalysisSheet.value = false
    }

    fun openAnalysisSheet() {
        _showAnalysisSheet.value = true
    }

    fun dismissComparisonSheet() {
        _showComparisonSheet.value = false
    }

    fun openHandoffSheet(draft: HandoffDraft) {
        _activeHandoffDraft.value = draft
    }

    fun dismissHandoffSheet() {
        _activeHandoffDraft.value = null
    }

    fun clearSearchResult() {
        _searchBriefState.value = UiState.Idle
    }

    fun runAiSearch(rawQuery: String) {
        val query = rawQuery.trim()
        if (query.isEmpty()) {
            _snackbarEvents.tryEmit("Enter a product idea, brand, or Amazon link first.")
            return
        }

        // If user pasted an Amazon URL directly, run product link analysis
        val detectedUrl = extractFirstUrl(query)
        if (detectedUrl != null && detectedUrl.contains("amazon.", ignoreCase = true) || detectedUrl?.contains("a.co/") == true) {
            analyzeSharedText(query, ProductSource.APP_SHARE)
            return
        }

        viewModelScope.launch {
            _searchBriefState.value = UiState.Loading
            try {
                val result = aiRepository.generateSearchBrief(query, currentSettings.marketplace)
                _searchBriefState.value = UiState.Success(result)
                // Auto-save strategy to Firestore so recent searches stay synced
                repository.saveSearch(result)
                    .onFailure { _snackbarEvents.tryEmit("Strategy generated, but failed to sync search history.") }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Search brief timed out", e)
                _searchBriefState.value = UiState.Error("AI search timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Search brief failed", e)
                _searchBriefState.value = UiState.Error(e.localizedMessage ?: "AI search failed. Check connection and try again.")
            }
        }
    }

    fun analyzeWebPage(title: String, url: String, excerpt: String) {
        if (excerpt.isBlank() && url.isBlank()) {
            _snackbarEvents.tryEmit("Wait for the page to finish loading before analyzing.")
            return
        }
        viewModelScope.launch {
            _showAnalysisSheet.value = true
            _productAnalysisState.value = UiState.Loading
            try {
                val result = aiRepository.analyzeProductPage(
                    pageTitle = title,
                    url = url,
                    excerpt = excerpt.ifBlank { title },
                    source = ProductSource.WEB_CAPTURE
                )
                _productAnalysisState.value = UiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Web capture analysis timed out", e)
                _productAnalysisState.value = UiState.Error("Page analysis timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Web capture analysis failed", e)
                _productAnalysisState.value = UiState.Error(e.localizedMessage ?: "Could not analyze page.")
            }
        }
    }

    fun analyzeSharedText(sharedText: String, source: ProductSource = ProductSource.APP_SHARE) {
        if (sharedText.isBlank()) return
        val url = extractFirstUrl(sharedText).orEmpty()
        viewModelScope.launch {
            _showAnalysisSheet.value = true
            _productAnalysisState.value = UiState.Loading
            try {
                val result = aiRepository.analyzeProductPage(
                    pageTitle = sharedText.lines().firstOrNull().orEmpty().take(120),
                    url = url,
                    excerpt = sharedText,
                    source = source
                )
                _productAnalysisState.value = UiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Shared text analysis timed out", e)
                _productAnalysisState.value = UiState.Error("Analysis timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Shared text analysis failed", e)
                _productAnalysisState.value = UiState.Error(e.localizedMessage ?: "Could not analyze shared product link.")
            }
        }
    }

    fun analyzeScreenshot(context: Context, uri: Uri, note: String = "") {
        viewModelScope.launch {
            _showAnalysisSheet.value = true
            _productAnalysisState.value = UiState.Loading
            try {
                val bitmap = withContext(Dispatchers.IO) { decodeScaledBitmap(context, uri) }
                if (bitmap == null) {
                    _productAnalysisState.value = UiState.Error("Could not read the selected image.")
                    return@launch
                }
                val result = aiRepository.analyzeProductScreenshot(bitmap, note, currentSettings.marketplace)
                _productAnalysisState.value = UiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Screenshot analysis timed out", e)
                _productAnalysisState.value = UiState.Error("Screenshot analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screenshot analysis failed", e)
                _productAnalysisState.value = UiState.Error(e.localizedMessage ?: "Screenshot analysis failed.")
            }
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxSide = 1280
                val width = info.size.width
                val height = info.size.height
                if (width > maxSide || height > maxSide) {
                    val scale = maxSide.toFloat() / maxOf(width, height)
                    decoder.setTargetSize(
                        (width * scale).toInt().coerceAtLeast(1),
                        (height * scale).toInt().coerceAtLeast(1)
                    )
                }
                decoder.isMutableRequired = false
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
        return if (raw.width > 1280 || raw.height > 1280) {
            val scale = 1280f / maxOf(raw.width, raw.height)
            Bitmap.createScaledBitmap(
                raw,
                (raw.width * scale).toInt().coerceAtLeast(1),
                (raw.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            raw
        }
    }

    fun saveAnalyzedProduct(analysis: ProductAnalysisResult, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            repository.saveProduct(analysis)
                .onSuccess { id ->
                    _snackbarEvents.tryEmit("Saved \"${analysis.title.take(32)}\" to Vault.")
                    onSaved(id)
                }
                .onFailure { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "Failed to save product.")
                }
        }
    }

    fun updateProductNotes(productId: String, note: String, targetPrice: String) {
        viewModelScope.launch {
            repository.updateProductNotes(productId, note, targetPrice)
                .onSuccess { _snackbarEvents.tryEmit("Updated product note and target price.") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Update failed.") }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            repository.deleteProduct(productId)
                .onSuccess { _snackbarEvents.tryEmit("Removed from Vault.") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Delete failed.") }
        }
    }

    fun deleteSearch(searchId: String) {
        viewModelScope.launch {
            repository.deleteSearch(searchId)
                .onSuccess { _snackbarEvents.tryEmit("Removed search strategy.") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Delete failed.") }
        }
    }

    fun deleteHandoff(handoffId: String) {
        viewModelScope.launch {
            repository.deleteHandoff(handoffId)
                .onSuccess { _snackbarEvents.tryEmit("Deleted handoff log entry.") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Delete failed.") }
        }
    }

    fun compareSelectedProducts(products: List<SavedProduct>) {
        if (products.size < 2) {
            _snackbarEvents.tryEmit("Select at least 2 products to compare.")
            return
        }
        viewModelScope.launch {
            _showComparisonSheet.value = true
            _comparisonState.value = UiState.Loading
            try {
                val result = aiRepository.compareProducts(products)
                _comparisonState.value = UiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Comparison timed out", e)
                _comparisonState.value = UiState.Error("Comparison timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Comparison failed", e)
                _comparisonState.value = UiState.Error(e.localizedMessage ?: "Could not compare selected items.")
            }
        }
    }

    fun executeHandoff(
        context: Context,
        draft: HandoffDraft,
        format: HandoffFormat,
        channel: HandoffChannel
    ) {
        val settings = currentSettings
        val payload = formatMusePayload(
            draft = draft,
            format = format,
            includePriceWatch = settings.includePriceWatch,
            marketplace = settings.marketplace
        )

        if (settings.autoCopyOnShare && channel != HandoffChannel.CLIPBOARD) {
            copyTextToClipboard(context, draft.title, payload)
        }

        when (channel) {
            HandoffChannel.CLIPBOARD -> {
                copyTextToClipboard(context, draft.title, payload)
                recordHandoffResult(draft, format, channel, payload, HandoffStatus.COPIED, "Copied Muse packet to clipboard.")
            }
            HandoffChannel.SHARE_SHEET -> {
                val launched = shareTextViaSheet(context, draft.title, payload)
                val status = if (launched) HandoffStatus.SENT else HandoffStatus.FAILED
                val msg = if (launched) "Opened Share Sheet for Muse." else "No sharing app available."
                recordHandoffResult(draft, format, channel, payload, status, msg)
            }
            HandoffChannel.DEEP_LINK -> {
                if (settings.deepLinkTemplate.isBlank()) {
                    _snackbarEvents.tryEmit("Set a Muse deep-link template in the Muse tab first.")
                    return
                }
                val launched = launchMuseDeepLink(context, settings.deepLinkTemplate, payload)
                val status = if (launched) HandoffStatus.SENT else HandoffStatus.FAILED
                val msg = if (launched) "Launched Muse deep link." else "Could not open that deep link. Check the URL scheme."
                recordHandoffResult(draft, format, channel, payload, status, msg)
            }
            HandoffChannel.WEBHOOK -> {
                if (settings.webhookUrl.isBlank()) {
                    _snackbarEvents.tryEmit("Add an HTTPS webhook URL in the Muse tab first.")
                    return
                }
                viewModelScope.launch {
                    _isSendingWebhook.value = true
                    val res = postMuseWebhook(settings.webhookUrl, draft.title, format, payload)
                    _isSendingWebhook.value = false
                    res.onSuccess { code ->
                        recordHandoffResult(draft, format, channel, payload, HandoffStatus.DELIVERED, "Delivered to Muse webhook (HTTP $code).")
                    }.onFailure { err ->
                        recordHandoffResult(draft, format, channel, payload, HandoffStatus.FAILED, err.localizedMessage ?: "Webhook delivery failed.")
                    }
                }
            }
        }
    }

    private fun recordHandoffResult(
        draft: HandoffDraft,
        format: HandoffFormat,
        channel: HandoffChannel,
        payload: String,
        status: HandoffStatus,
        message: String
    ) {
        viewModelScope.launch {
            repository.recordHandoff(
                title = draft.title,
                format = format,
                channel = channel,
                summary = draft.summary,
                payloadText = payload,
                itemCount = draft.itemCount,
                status = status
            )
            if (status != HandoffStatus.FAILED) {
                draft.linkedProductId?.let { repository.markProductShared(it) }
                draft.linkedSearchId?.let { repository.markSearchShared(it) }
            }
            _snackbarEvents.tryEmit(message)
            if (status != HandoffStatus.FAILED) {
                _activeHandoffDraft.value = null
            }
        }
    }

    fun saveSettings(settings: MuseSettings) {
        viewModelScope.launch {
            repository.saveSettings(settings)
                .onSuccess { _snackbarEvents.tryEmit("Saved Muse integration preferences.") }
                .onFailure { err -> _snackbarEvents.tryEmit(err.localizedMessage ?: "Could not save settings.") }
        }
    }

    fun sendMusePrepMessage(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _isChatStreaming.value) return

        val userMsg = ChatMessage(UUID.randomUUID().toString(), isUser = true, text = clean)
        val assistantMsgId = UUID.randomUUID().toString()
        _chatMessages.value = _chatMessages.value + userMsg + ChatMessage(
            id = assistantMsgId,
            isUser = false,
            text = "",
            isStreaming = true
        )
        _isChatStreaming.value = true

        val products = (productsState.value as? UiState.Success)?.data.orEmpty()
        val searches = (searchesState.value as? UiState.Success)?.data.orEmpty()
        val vaultContext = buildVaultContextSummary(products, searches)

        viewModelScope.launch {
            try {
                val reply = aiRepository.streamMusePrepChat(
                    history = chatHistory.toList(),
                    userMessage = clean,
                    vaultContext = vaultContext,
                    onDelta = { partial ->
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == assistantMsgId) msg.copy(text = partial, isStreaming = true) else msg
                        }
                    }
                )
                if (reply.isNotBlank()) {
                    chatHistory.add(content("user") { text(clean) })
                    chatHistory.add(content("model") { text(reply) })
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsgId) msg.copy(text = reply, isStreaming = false) else msg
                    }
                } else {
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == assistantMsgId) msg.copy(text = "No response received. Try again.", isStreaming = false) else msg
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Muse Prep chat timed out", e)
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == assistantMsgId) msg.copy(text = "Timed out waiting for AI. Please try again.", isStreaming = false) else msg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Muse Prep chat failed", e)
                _chatMessages.value = _chatMessages.value.map { msg ->
                    if (msg.id == assistantMsgId) {
                        msg.copy(
                            text = "Error: ${e.localizedMessage ?: "Failed to generate reply."}",
                            isStreaming = false
                        )
                    } else msg
                }
            } finally {
                _isChatStreaming.value = false
            }
        }
    }

    fun clearChat() {
        chatHistory.clear()
        _chatMessages.value = emptyList()
    }
}
