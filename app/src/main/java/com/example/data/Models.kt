package com.example.data

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ProductSource(val label: String) {
    WEB_CAPTURE("Web Capture"),
    APP_SHARE("App Share"),
    SCREENSHOT_AI("Screenshot AI"),
    AI_SEARCH("AI Search");

    companion object {
        fun fromRaw(raw: String?): ProductSource =
            entries.firstOrNull { it.name == raw } ?: AI_SEARCH
    }
}

enum class HandoffFormat(val label: String, val subtitle: String) {
    BRIEFING("Briefing", "Rich structured summary for Muse"),
    COMPACT("Compact", "Quick bullet list for chat paste"),
    JSON("JSON", "Machine-readable schema payload");

    companion object {
        fun fromRaw(raw: String?): HandoffFormat =
            entries.firstOrNull { it.name == raw } ?: BRIEFING
    }
}

enum class HandoffChannel(val label: String) {
    SHARE_SHEET("Share Sheet"),
    CLIPBOARD("Clipboard"),
    DEEP_LINK("Deep Link"),
    WEBHOOK("Webhook");

    companion object {
        fun fromRaw(raw: String?): HandoffChannel =
            entries.firstOrNull { it.name == raw } ?: SHARE_SHEET
    }
}

enum class HandoffStatus(val label: String) {
    SENT("Sent"),
    COPIED("Copied"),
    DELIVERED("Delivered"),
    FAILED("Failed");

    companion object {
        fun fromRaw(raw: String?): HandoffStatus =
            entries.firstOrNull { it.name == raw } ?: SENT
    }
}

@Keep
@IgnoreExtraProperties
data class SavedSearch(
    @DocumentId val id: String = "",
    val userId: String = "",
    val query: String = "",
    val summary: String = "",
    val priceGuidance: String = "",
    val recommendedQueries: List<String> = emptyList(),
    val keySpecs: List<String> = emptyList(),
    val redFlags: List<String> = emptyList(),
    val museBrief: String = "",
    val sharedWithMuse: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedProduct(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val brand: String = "",
    val asin: String = "",
    val url: String = "",
    val priceText: String = "",
    val ratingText: String = "",
    val category: String = "",
    val source: String = ProductSource.AI_SEARCH.name,
    val verdict: String = "",
    val bestFor: String = "",
    val pros: List<String> = emptyList(),
    val cons: List<String> = emptyList(),
    val museBrief: String = "",
    val userNote: String = "",
    val targetPrice: String = "",
    val sharedWithMuse: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MuseHandoff(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val format: String = HandoffFormat.BRIEFING.name,
    val channel: String = HandoffChannel.SHARE_SHEET.name,
    val summary: String = "",
    val payload: String = "",
    val itemCount: Long = 0L,
    val status: String = HandoffStatus.SENT.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MuseSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val preferredFormat: String = HandoffFormat.BRIEFING.name,
    val deepLinkTemplate: String = "",
    val webhookUrl: String = "",
    val marketplace: String = "amazon.com",
    val autoCopyOnShare: Boolean = true,
    val includePriceWatch: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SearchBriefResult(
    val query: String,
    val summary: String,
    val priceGuidance: String,
    val recommendedQueries: List<String>,
    val keySpecs: List<String>,
    val redFlags: List<String>,
    val museBrief: String
)

data class ProductAnalysisResult(
    val title: String,
    val brand: String,
    val asin: String,
    val url: String,
    val priceText: String,
    val ratingText: String,
    val category: String,
    val source: ProductSource,
    val verdict: String,
    val bestFor: String,
    val pros: List<String>,
    val cons: List<String>,
    val museBrief: String
)

data class ComparisonCriterion(
    val feature: String,
    val assessment: String
)

data class ComparisonResult(
    val winnerTitle: String,
    val verdict: String,
    val criteria: List<ComparisonCriterion>,
    val museDecisionMemo: String,
    val comparedProducts: List<SavedProduct>
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

data class HandoffDraft(
    val title: String,
    val summary: String,
    val itemCount: Int,
    val products: List<SavedProduct> = emptyList(),
    val searches: List<SavedSearch> = emptyList(),
    val extraContext: String = "",
    val linkedProductId: String? = null,
    val linkedSearchId: String? = null
)

sealed interface IncomingShareEvent {
    data class SharedText(val text: String) : IncomingShareEvent
    data class SharedImage(val uri: Uri) : IncomingShareEvent
}

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

val SUPPORTED_MARKETPLACES = listOf(
    "amazon.com",
    "amazon.ca",
    "amazon.co.uk",
    "amazon.de",
    "amazon.co.jp",
    "amazon.com.au"
)
