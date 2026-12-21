package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.HandoffDraft
import com.example.data.HandoffFormat
import com.example.data.SavedProduct
import com.example.data.SavedSearch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private val ASIN_REGEX = Regex("(?:/dp/|/gp/product/|/gp/aw/d/|\\b)(B0[A-Z0-9]{8}|[0-9]{9}[0-9X])(?:\\b|/|\\?)")
private val URL_REGEX = Regex("https?://[^\\s<>\"']+")

private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
}

fun extractAmazonAsin(input: String): String? =
    ASIN_REGEX.find(input)?.groupValues?.getOrNull(1)

fun extractFirstUrl(input: String): String? =
    URL_REGEX.find(input)?.value?.trimEnd('.', ',', ')', ']')

fun buildAmazonSearchUrl(query: String, marketplace: String): String {
    val cleanDomain = marketplace.trim().ifBlank { "amazon.com" }.removePrefix("https://").removePrefix("http://").trimEnd('/')
    val encoded = URLEncoder.encode(query.trim(), "UTF-8")
    return "https://www.$cleanDomain/s?k=$encoded"
}

fun buildAmazonProductUrl(asin: String, marketplace: String): String {
    val cleanDomain = marketplace.trim().ifBlank { "amazon.com" }.removePrefix("https://").removePrefix("http://").trimEnd('/')
    return "https://www.$cleanDomain/dp/${asin.trim()}"
}

fun resolveOmniboxUrl(input: String, marketplace: String): String {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return "https://www.${marketplace.ifBlank { "amazon.com" }}"
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
    val asin = if (trimmed.length == 10) extractAmazonAsin(trimmed.uppercase()) else null
    if (asin != null) return buildAmazonProductUrl(asin, marketplace)
    if (trimmed.contains('.') && !trimmed.contains(' ')) return "https://$trimmed"
    return buildAmazonSearchUrl(trimmed, marketplace)
}

fun openExternalUrl(context: Context, url: String): Boolean = try {
    val safeUri = Uri.parse(url)
    if (safeUri.scheme != "https" && safeUri.scheme != "http") {
        false
    } else {
        val intent = Intent(Intent.ACTION_VIEW, safeUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }
} catch (_: Exception) {
    false
}

fun openAmazonSearchExternal(context: Context, query: String, marketplace: String): Boolean =
    openExternalUrl(context, buildAmazonSearchUrl(query, marketplace))

fun shareTextViaSheet(context: Context, title: String, payload: String): Boolean = try {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, payload)
    }
    val chooser = Intent.createChooser(sendIntent, "Share with Muse Assistant").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
} catch (_: Exception) {
    false
}

fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

fun launchMuseDeepLink(context: Context, template: String, payload: String): Boolean {
    val cleanTemplate = template.trim()
    if (cleanTemplate.isEmpty()) return false
    val encoded = URLEncoder.encode(payload.take(2500), "UTF-8")
    val resolved = if ("{payload}" in cleanTemplate) {
        cleanTemplate.replace("{payload}", encoded)
    } else {
        "$cleanTemplate$encoded"
    }
    return try {
        val uri = Uri.parse(resolved)
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "javascript" || scheme == "file" || scheme == "content") return false
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}

suspend fun postMuseWebhook(
    webhookUrl: String,
    title: String,
    format: HandoffFormat,
    payload: String
): Result<Int> = withContext(Dispatchers.IO) {
    val cleanUrl = webhookUrl.trim()
    val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
    if (uri == null || uri.scheme?.lowercase() != "https" || uri.host.isNullOrBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Webhook URL must be a valid https:// address."))
    }

    val bodyJson = JSONObject().apply {
        put("source", "MuseCart")
        put("title", title)
        put("format", format.name)
        put("payload", payload)
        put("timestampMs", System.currentTimeMillis())
    }.toString()

    val request = Request.Builder()
        .url(cleanUrl)
        .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
        .header("User-Agent", "MuseCart-Android/1.0")
        .build()

    runCatching {
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Webhook returned HTTP ${response.code}.")
            }
            response.code
        }
    }
}

fun formatMusePayload(
    draft: HandoffDraft,
    format: HandoffFormat,
    includePriceWatch: Boolean,
    marketplace: String
): String {
    return when (format) {
        HandoffFormat.BRIEFING -> formatBriefing(draft, includePriceWatch, marketplace)
        HandoffFormat.COMPACT -> formatCompact(draft, includePriceWatch)
        HandoffFormat.JSON -> formatJson(draft, includePriceWatch, marketplace)
    }.take(11_500)
}

private fun formatBriefing(
    draft: HandoffDraft,
    includePriceWatch: Boolean,
    marketplace: String
): String = buildString {
    appendLine("# MuseCart Handoff — ${draft.title}")
    appendLine("Marketplace: $marketplace")
    appendLine()
    if (draft.summary.isNotBlank()) {
        appendLine("Summary: ${draft.summary}")
        appendLine()
    }
    if (draft.products.isNotEmpty()) {
        appendLine("## Saved Products (${draft.products.size})")
        draft.products.forEachIndexed { i, p ->
            appendLine("${i + 1}. **${p.title}**")
            val meta = listOfNotNull(
                p.brand.takeIf { it.isNotBlank() },
                p.priceText.takeIf { it.isNotBlank() },
                p.ratingText.takeIf { it.isNotBlank() },
                p.asin.takeIf { it.isNotBlank() }?.let { "ASIN: $it" }
            ).joinToString(" • ")
            if (meta.isNotBlank()) appendLine("   $meta")
            if (p.verdict.isNotBlank()) appendLine("   Verdict: ${p.verdict}")
            if (includePriceWatch && p.targetPrice.isNotBlank()) appendLine("   Target Price: ${p.targetPrice}")
            if (p.userNote.isNotBlank()) appendLine("   Note: ${p.userNote}")
            if (p.url.isNotBlank()) appendLine("   Link: ${p.url}")
            appendLine()
        }
    }
    if (draft.searches.isNotEmpty()) {
        appendLine("## Research Strategies (${draft.searches.size})")
        draft.searches.forEach { s ->
            appendLine("- **${s.query}** (${s.priceGuidance})")
            appendLine("  ${s.museBrief.ifBlank { s.summary }}")
            if (s.recommendedQueries.isNotEmpty()) {
                appendLine("  Suggested queries: ${s.recommendedQueries.joinToString(" | ")}")
            }
            appendLine()
        }
    }
    if (draft.extraContext.isNotBlank()) {
        appendLine("## Additional Notes for Muse")
        appendLine(draft.extraContext)
    }
}.trim()

private fun formatCompact(
    draft: HandoffDraft,
    includePriceWatch: Boolean
): String = buildString {
    appendLine("[MuseCart] ${draft.title}")
    draft.products.forEach { p ->
        val price = p.priceText.ifBlank { "?" }
        val target = if (includePriceWatch && p.targetPrice.isNotBlank()) " (target ${p.targetPrice})" else ""
        val urlPart = p.url.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
        appendLine("• ${p.title} [$price$target]$urlPart")
    }
    draft.searches.forEach { s ->
        appendLine("• Search: \"${s.query}\" — ${s.priceGuidance}")
    }
    if (draft.extraContext.isNotBlank()) {
        appendLine("Note: ${draft.extraContext.take(600)}")
    }
}.trim()

private fun formatJson(
    draft: HandoffDraft,
    includePriceWatch: Boolean,
    marketplace: String
): String {
    val root = JSONObject().apply {
        put("source", "MuseCart")
        put("title", draft.title)
        put("marketplace", marketplace)
        put("summary", draft.summary)
        put("products", JSONArray().apply {
            draft.products.forEach { p ->
                put(JSONObject().apply {
                    put("title", p.title)
                    put("brand", p.brand)
                    put("asin", p.asin)
                    put("url", p.url)
                    put("price", p.priceText)
                    put("rating", p.ratingText)
                    put("verdict", p.verdict)
                    put("pros", JSONArray(p.pros))
                    put("cons", JSONArray(p.cons))
                    if (includePriceWatch) put("targetPrice", p.targetPrice)
                    put("note", p.userNote)
                })
            }
        })
        put("searches", JSONArray().apply {
            draft.searches.forEach { s ->
                put(JSONObject().apply {
                    put("query", s.query)
                    put("priceGuidance", s.priceGuidance)
                    put("recommendedQueries", JSONArray(s.recommendedQueries))
                    put("keySpecs", JSONArray(s.keySpecs))
                    put("redFlags", JSONArray(s.redFlags))
                    put("brief", s.museBrief)
                })
            }
        })
        if (draft.extraContext.isNotBlank()) {
            put("extraContext", draft.extraContext)
        }
    }
    return root.toString(2)
}

fun buildVaultContextSummary(
    products: List<SavedProduct>,
    searches: List<SavedSearch>
): String = buildString {
    if (products.isNotEmpty()) {
        appendLine("Saved Products (${products.size}):")
        products.take(8).forEach { p ->
            appendLine("- ${p.title} (${p.priceText}, ${p.ratingText}) | Verdict: ${p.verdict.take(120)}")
        }
    }
    if (searches.isNotEmpty()) {
        appendLine("Recent Searches (${searches.size}):")
        searches.take(5).forEach { s ->
            appendLine("- ${s.query} (${s.priceGuidance})")
        }
    }
}.trim()
