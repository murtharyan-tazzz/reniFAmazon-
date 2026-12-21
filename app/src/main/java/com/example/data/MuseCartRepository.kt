package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class MuseCartRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google before accessing cloud data.")

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    fun observeSearches(): Flow<List<SavedSearch>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/searches"
        emitAll(
            userRoot(uid).collection("searches")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedSearch::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProducts(): Flow<List<SavedProduct>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/products"
        emitAll(
            userRoot(uid).collection("products")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedProduct::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHandoffs(): Flow<List<MuseHandoff>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/handoffs"
        emitAll(
            userRoot(uid).collection("handoffs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MuseHandoff::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSettings(): Flow<MuseSettings> = flow {
        val uid = requireUserId()
        val path = "users/$uid/settings/muse"
        emitAll(
            userRoot(uid).collection("settings").document("muse")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        MuseSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: MuseSettings(userId = uid)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveSearch(result: SearchBriefResult, sharedWithMuse: Boolean = false): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searches"
        return try {
            val uid = requireUserId()
            val cleanQuery = result.query.trim().take(500)
            require(cleanQuery.isNotEmpty()) { "Search query cannot be blank." }
            val docRef = userRoot(uid).collection("searches").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "query" to cleanQuery,
                "summary" to result.summary.trim().take(4000),
                "priceGuidance" to result.priceGuidance.trim().take(500),
                "recommendedQueries" to result.recommendedQueries.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(8),
                "keySpecs" to result.keySpecs.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(10),
                "redFlags" to result.redFlags.map { it.trim().take(200) }.filter { it.isNotEmpty() }.take(8),
                "museBrief" to result.museBrief.trim().take(6000),
                "sharedWithMuse" to sharedWithMuse,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markSearchShared(searchId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searches/$searchId"
        return try {
            val uid = requireUserId()
            require(searchId.isNotBlank()) { "Search ID is required." }
            val docRef = userRoot(uid).collection("searches").document(searchId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "sharedWithMuse" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSearch(searchId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/searches/$searchId"
        return try {
            val uid = requireUserId()
            require(searchId.isNotBlank()) { "Search ID is required." }
            val docRef = userRoot(uid).collection("searches").document(searchId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(
        analysis: ProductAnalysisResult,
        userNote: String = "",
        targetPrice: String = "",
        sharedWithMuse: Boolean = false
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products"
        return try {
            val uid = requireUserId()
            val cleanTitle = analysis.title.trim().take(400)
            require(cleanTitle.isNotEmpty()) { "Product title cannot be blank." }
            val docRef = userRoot(uid).collection("products").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "brand" to analysis.brand.trim().take(200),
                "asin" to analysis.asin.trim().take(32),
                "url" to analysis.url.trim().take(1000),
                "priceText" to analysis.priceText.trim().take(100),
                "ratingText" to analysis.ratingText.trim().take(100),
                "category" to analysis.category.trim().take(120),
                "source" to analysis.source.name,
                "verdict" to analysis.verdict.trim().take(2000),
                "bestFor" to analysis.bestFor.trim().take(400),
                "pros" to analysis.pros.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(8),
                "cons" to analysis.cons.map { it.trim().take(240) }.filter { it.isNotEmpty() }.take(8),
                "museBrief" to analysis.museBrief.trim().take(6000),
                "userNote" to userNote.trim().take(1000),
                "targetPrice" to targetPrice.trim().take(60),
                "sharedWithMuse" to sharedWithMuse,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProductNotes(
        productId: String,
        userNote: String,
        targetPrice: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$productId"
        return try {
            val uid = requireUserId()
            require(productId.isNotBlank()) { "Product ID is required." }
            val docRef = userRoot(uid).collection("products").document(productId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "userNote" to userNote.trim().take(1000),
                    "targetPrice" to targetPrice.trim().take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markProductShared(productId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$productId"
        return try {
            val uid = requireUserId()
            require(productId.isNotBlank()) { "Product ID is required." }
            val docRef = userRoot(uid).collection("products").document(productId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "sharedWithMuse" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/products/$productId"
        return try {
            val uid = requireUserId()
            require(productId.isNotBlank()) { "Product ID is required." }
            val docRef = userRoot(uid).collection("products").document(productId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordHandoff(
        title: String,
        format: HandoffFormat,
        channel: HandoffChannel,
        summary: String,
        payloadText: String,
        itemCount: Int,
        status: HandoffStatus
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/handoffs"
        return try {
            val uid = requireUserId()
            val cleanPayload = payloadText.trim().take(12000)
            require(cleanPayload.isNotEmpty()) { "Handoff payload cannot be empty." }
            val docRef = userRoot(uid).collection("handoffs").document()
            docPath = docRef.path
            val data = mapOf(
                "userId" to uid,
                "title" to title.trim().take(300).ifBlank { "Muse Packet" },
                "format" to format.name,
                "channel" to channel.name,
                "summary" to summary.trim().take(2000),
                "payload" to cleanPayload,
                "itemCount" to itemCount.coerceIn(0, 50),
                "status" to status.name,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(data).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHandoff(handoffId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/handoffs/$handoffId"
        return try {
            val uid = requireUserId()
            require(handoffId.isNotBlank()) { "Handoff ID is required." }
            val docRef = userRoot(uid).collection("handoffs").document(handoffId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(settings: MuseSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/muse"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("settings").document("muse")
            docPath = docRef.path
            val existingSnap = docRef.get().await()
            val safeFormat = HandoffFormat.fromRaw(settings.preferredFormat).name
            val safeMarketplace = settings.marketplace.trim().take(60).ifBlank { "amazon.com" }
            val safeDeepLink = settings.deepLinkTemplate.trim().take(500)
            val safeWebhook = settings.webhookUrl.trim().take(500)

            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "preferredFormat" to safeFormat,
                        "deepLinkTemplate" to safeDeepLink,
                        "webhookUrl" to safeWebhook,
                        "marketplace" to safeMarketplace,
                        "autoCopyOnShare" to settings.autoCopyOnShare,
                        "includePriceWatch" to settings.includePriceWatch,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "preferredFormat" to safeFormat,
                        "deepLinkTemplate" to safeDeepLink,
                        "webhookUrl" to safeWebhook,
                        "marketplace" to safeMarketplace,
                        "autoCopyOnShare" to settings.autoCopyOnShare,
                        "includePriceWatch" to settings.includePriceWatch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
