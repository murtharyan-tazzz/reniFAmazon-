package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.example.util.extractAmazonAsin
import com.example.util.extractFirstUrl
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiShoppingRepo"
private const val PRIMARY_MODEL_NAME = "gemini-4-hydrogen"
private const val FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiShoppingRepository {

    private val searchBriefSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Concise shopping strategy overview (2-4 sentences)"),
            "priceGuidance" to Schema.string(description = "Estimated sweet-spot price range"),
            "recommendedQueries" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 high-precision Amazon search query strings"
            ),
            "keySpecs" to Schema.array(
                items = Schema.string(),
                description = "4 to 6 critical product specs or features to verify"
            ),
            "redFlags" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 red flags or pitfalls to watch for on product listings"
            ),
            "museBrief" to Schema.string(description = "Clean, ready-to-share shopping brief written for the Muse personal assistant")
        )
    )

    private val productAnalysisSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Product title"),
            "brand" to Schema.string(description = "Brand or manufacturer, empty string if unknown"),
            "asin" to Schema.string(description = "Amazon 10-char ASIN if present, otherwise empty string"),
            "priceText" to Schema.string(description = "Detected price string or 'Check listing'"),
            "ratingText" to Schema.string(description = "Rating and review count summary or 'Not visible'"),
            "category" to Schema.string(description = "Concise product category"),
            "verdict" to Schema.string(description = "Honest, balanced buying verdict (2-3 sentences)"),
            "bestFor" to Schema.string(description = "Who this product is best suited for"),
            "pros" to Schema.array(items = Schema.string(), description = "3 to 5 clear strengths"),
            "cons" to Schema.array(items = Schema.string(), description = "2 to 4 trade-offs or things to verify"),
            "museBrief" to Schema.string(description = "Concise briefing paragraph ready to hand off to Muse personal assistant")
        )
    )

    private val comparisonSchema = Schema.obj(
        properties = mapOf(
            "winnerTitle" to Schema.string(description = "Title of the strongest overall pick"),
            "verdict" to Schema.string(description = "Clear recommendation explaining why it wins and when to pick the runner-up"),
            "criteria" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "feature" to Schema.string(description = "Comparison dimension e.g. Price & Value, Build, Features"),
                        "assessment" to Schema.string(description = "Concise side-by-side takeaway")
                    )
                ),
                description = "4 to 6 key comparison rows"
            ),
            "museDecisionMemo" to Schema.string(description = "Structured decision memo formatted for handing off to Muse personal assistant")
        )
    )

    private fun jsonModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        systemText: String,
        maxTokens: Int = 4096
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemText) },
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun chatModel(
        modelName: String,
        level: ThinkingLevel,
        systemText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemText) },
        generationConfig = generationConfig {
            maxOutputTokens = 2048
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val searchSystemInstruction =
        "You are MuseCart's senior product research analyst. Help shoppers search Amazon effectively without inventing fake live inventory or guaranteed real-time prices. Provide crisp, practical search queries, objective specs to verify, red flags, and a clean handoff brief for their Muse personal assistant."

    private val analysisSystemInstruction =
        "You are MuseCart's product page intelligence analyst. Extract accurate details strictly from the provided URL, page text, or screenshot. Never fabricate ratings, reviews, or prices that aren't visible—note when something isn't shown and advise verifying live availability. Produce a balanced verdict and crisp Muse personal assistant brief."

    private val compareSystemInstruction =
        "You are MuseCart's shopping comparison analyst. Compare only the supplied saved products accurately, highlight trade-offs honestly, name a clear winner with reasoning, and write a concise Muse personal assistant decision memo."

    private val chatSystemInstruction =
        "You are MuseCart's Muse Prep Assistant. You help users refine product searches, compare saved Amazon finds, draft clean handoff briefs for their Muse personal assistant, and decide what to check before buying. Keep answers concise, scannable, and honest about what requires verifying live on Amazon."

    private val primarySearchModel by lazy {
        jsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, searchBriefSchema, searchSystemInstruction)
    }
    private val fallbackSearchModel by lazy {
        jsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, searchBriefSchema, searchSystemInstruction)
    }

    private val primaryAnalysisModel by lazy {
        jsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, productAnalysisSchema, analysisSystemInstruction)
    }
    private val fallbackAnalysisModel by lazy {
        jsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, productAnalysisSchema, analysisSystemInstruction)
    }

    private val primaryCompareModel by lazy {
        jsonModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, comparisonSchema, compareSystemInstruction, maxTokens = 8192)
    }
    private val fallbackCompareModel by lazy {
        jsonModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, comparisonSchema, compareSystemInstruction, maxTokens = 8192)
    }

    private val primaryChatModel by lazy {
        chatModel(PRIMARY_MODEL_NAME, ThinkingLevel.LOW, chatSystemInstruction)
    }
    private val fallbackChatModel by lazy {
        chatModel(FALLBACK_MODEL_NAME, ThinkingLevel.MINIMAL, chatSystemInstruction)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun JSONArray?.toStringList(limit: Int = 8): List<String> {
        if (this == null) return emptyList()
        return (0 until length())
            .mapNotNull { optString(it).takeIf(String::isNotBlank) }
            .take(limit)
    }

    suspend fun generateSearchBrief(
        query: String,
        marketplace: String
    ): SearchBriefResult {
        val prompt = """
            User wants to search $marketplace for:
            "$query"

            Create a high-signal Amazon product research strategy including:
            - Practical buying summary
            - Realistic price range sweet spot (clearly marked as typical estimate)
            - 4-6 optimized Amazon search queries (with smart filter keywords, no fake URLs)
            - Key specifications to check on product pages
            - Red flags to avoid
            - A polished handoff briefing paragraph ready to share with the user's Muse personal assistant
        """.trimIndent()

        val rawJson = runWithFallback(primarySearchModel, fallbackSearchModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty search strategy.")
        }

        val obj = JSONObject(rawJson)
        return SearchBriefResult(
            query = query.trim(),
            summary = obj.optString("summary", "Research strategy generated."),
            priceGuidance = obj.optString("priceGuidance", "Varies by brand and tier"),
            recommendedQueries = obj.optJSONArray("recommendedQueries").toStringList(8),
            keySpecs = obj.optJSONArray("keySpecs").toStringList(10),
            redFlags = obj.optJSONArray("redFlags").toStringList(8),
            museBrief = obj.optString("museBrief", obj.optString("summary", ""))
        )
    }

    suspend fun analyzeProductPage(
        pageTitle: String,
        url: String,
        excerpt: String,
        source: ProductSource
    ): ProductAnalysisResult {
        val detectedUrl = url.ifBlank { extractFirstUrl(excerpt).orEmpty() }
        val detectedAsin = extractAmazonAsin(detectedUrl) ?: extractAmazonAsin(excerpt).orEmpty()
        val prompt = """
            Analyze this Amazon product information captured via ${source.label}:
            Page Title: ${pageTitle.ifBlank { "Unknown" }}
            URL: ${detectedUrl.ifBlank { "Not provided" }}
            Detected ASIN: ${detectedAsin.ifBlank { "None" }}

            Visible Page Content / Shared Snippet:
            ${excerpt.take(6000)}

            Extract accurate product metadata (title, brand, asin, priceText, ratingText, category), give a balanced verdict, bestFor audience, pros, cons, and a crisp Muse personal assistant brief.
        """.trimIndent()

        val rawJson = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty product analysis.")
        }

        return parseProductAnalysis(rawJson, detectedUrl, detectedAsin, source)
    }

    suspend fun analyzeProductScreenshot(
        bitmap: Bitmap,
        note: String,
        marketplace: String
    ): ProductAnalysisResult {
        val prompt = content {
            image(bitmap)
            text(
                """
                Inspect this screenshot from the Amazon app or web page ($marketplace).
                User note: ${note.ifBlank { "None" }}
                Extract all visible product info (title, brand, asin if shown, priceText, ratingText, category). Provide an honest buying verdict, bestFor, pros, cons, and a clean Muse personal assistant handoff brief.
                """.trimIndent()
            )
        }

        val rawJson = runWithFallback(primaryAnalysisModel, fallbackAnalysisModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty screenshot analysis.")
        }

        return parseProductAnalysis(rawJson, url = "", fallbackAsin = "", source = ProductSource.SCREENSHOT_AI)
    }

    private fun parseProductAnalysis(
        rawJson: String,
        url: String,
        fallbackAsin: String,
        source: ProductSource
    ): ProductAnalysisResult {
        val obj = JSONObject(rawJson)
        val asin = obj.optString("asin", "").ifBlank { fallbackAsin }
        return ProductAnalysisResult(
            title = obj.optString("title", "Captured Product").ifBlank { "Captured Product" },
            brand = obj.optString("brand", ""),
            asin = asin,
            url = url,
            priceText = obj.optString("priceText", "Check listing"),
            ratingText = obj.optString("ratingText", "Not visible"),
            category = obj.optString("category", "General"),
            source = source,
            verdict = obj.optString("verdict", ""),
            bestFor = obj.optString("bestFor", ""),
            pros = obj.optJSONArray("pros").toStringList(8),
            cons = obj.optJSONArray("cons").toStringList(8),
            museBrief = obj.optString("museBrief", obj.optString("verdict", ""))
        )
    }

    suspend fun compareProducts(products: List<SavedProduct>): ComparisonResult {
        require(products.size >= 2) { "Select at least 2 saved products to compare." }
        val productSummary = products.mapIndexed { idx, p ->
            """
            Product ${idx + 1}: ${p.title}
            Brand: ${p.brand.ifBlank { "Unknown" }} | Price: ${p.priceText} | Rating: ${p.ratingText}
            Best For: ${p.bestFor}
            Pros: ${p.pros.joinToString("; ")}
            Cons: ${p.cons.joinToString("; ")}
            Target Price Note: ${p.targetPrice.ifBlank { "None" }}
            User Note: ${p.userNote.ifBlank { "None" }}
            """.trimIndent()
        }.joinToString("\n\n")

        val prompt = """
            Compare these ${products.size} saved Amazon products and recommend the strongest choice:

            $productSummary
        """.trimIndent()

        val rawJson = runWithFallback(primaryCompareModel, fallbackCompareModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty comparison.")
        }

        val obj = JSONObject(rawJson)
        val criteriaArr = obj.optJSONArray("criteria")
        val criteria = buildList {
            if (criteriaArr != null) {
                for (i in 0 until criteriaArr.length()) {
                    val item = criteriaArr.optJSONObject(i) ?: continue
                    val feature = item.optString("feature")
                    val assessment = item.optString("assessment")
                    if (feature.isNotBlank() && assessment.isNotBlank()) {
                        add(ComparisonCriterion(feature, assessment))
                    }
                }
            }
        }

        return ComparisonResult(
            winnerTitle = obj.optString("winnerTitle", products.first().title),
            verdict = obj.optString("verdict", ""),
            criteria = criteria,
            museDecisionMemo = obj.optString("museDecisionMemo", obj.optString("verdict", "")),
            comparedProducts = products
        )
    }

    suspend fun streamMusePrepChat(
        history: List<Content>,
        userMessage: String,
        vaultContext: String,
        onDelta: (String) -> Unit
    ): String {
        val groundedMessage = if (vaultContext.isNotBlank() && history.isEmpty()) {
            """
            [Current MuseCart Vault Context]
            $vaultContext

            User message: $userMessage
            """.trimIndent()
        } else {
            userMessage
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(groundedMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onDelta(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }
}
