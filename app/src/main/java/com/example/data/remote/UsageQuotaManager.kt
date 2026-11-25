package com.example.data.remote

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Firestore document schema for /users/{userId}/usageQuota/daily.
 * Avoids `is`-prefixed Booleans and preserves immutable `userId` and `createdAt`.
 */
@Keep
@IgnoreExtraProperties
data class DailyUsageQuotaDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateIso: String = "",
    val diagnosticUsed: Long = 0L,
    val consultationUsed: Long = 0L,
    val insightUsed: Long = 0L,
    val bonusGraceCredits: Long = 0L,
    val graceClaimed: Boolean = false,
    val ecoLiteMode: Boolean = false,
    val fallbackCascadeCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Firestore-backed UsageQuotaManager implementing the playbook's Hybrid Quota Ledger:
 * - Exposes a real-time Flow<AiQuotaSnapshot> synced from /users/{uid}/usageQuota/daily.
 * - Handles automatic midnight rollover reset while preserving ecoLiteMode preference.
 * - Resolves effective AI tier (AiTier.STANDARD, AiTier.ECO_LITE, AiTier.LOCAL_FALLBACK).
 * - Performs atomic deduct-with-refund and one-time daily +3 Grace Credit claims.
 */
class UsageQuotaManager(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun quotaDocRef(userId: String) =
        db.collection("users").document(userId)
            .collection(COLLECTION_USAGE_QUOTA).document(DOC_DAILY)

    /**
     * Real-time Flow tracking daily AI usage in Firestore.
     * Enforces auth gating so unauthenticated cold starts never trigger PERMISSION_DENIED.
     * Automatically mirrors every Firestore snapshot to local cache for instant cold-start reads.
     */
    fun observeDailyQuota(userId: String): Flow<AiQuotaSnapshot> = flow {
        val signedInUid = auth.currentUser?.uid
        if (userId.isBlank() || signedInUid.isNullOrBlank() || signedInUid != userId) {
            emit(AiQuotaManager.quotaState.value)
            return@flow
        }

        val docRef = quotaDocRef(userId)
        val path = docRef.path

        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    val currentDate = todayIso()
                    val doc = if (snapshot.exists()) {
                        snapshot.toObject(
                            DailyUsageQuotaDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }

                    val localMirror = AiQuotaManager.quotaState.value
                    val resolved = if (doc == null) {
                        AiQuotaSnapshot(
                            dateIso = currentDate,
                            ecoLiteMode = localMirror.ecoLiteMode,
                            hasByokKey = localMirror.hasByokKey,
                            hasBundledKey = localMirror.hasBundledKey
                        )
                    } else if (doc.dateIso != currentDate) {
                        // Date rolled over: project clean daily counters immediately while preserving ecoLiteMode
                        AiQuotaSnapshot(
                            dateIso = currentDate,
                            diagnosticUsed = 0,
                            consultationUsed = 0,
                            insightUsed = 0,
                            bonusGraceCredits = 0,
                            graceClaimedToday = false,
                            ecoLiteMode = doc.ecoLiteMode,
                            fallbackCascadeCount = 0,
                            hasByokKey = localMirror.hasByokKey,
                            hasBundledKey = localMirror.hasBundledKey
                        )
                    } else {
                        AiQuotaSnapshot(
                            dateIso = doc.dateIso,
                            diagnosticUsed = doc.diagnosticUsed.toInt().coerceAtLeast(0),
                            consultationUsed = doc.consultationUsed.toInt().coerceAtLeast(0),
                            insightUsed = doc.insightUsed.toInt().coerceAtLeast(0),
                            bonusGraceCredits = doc.bonusGraceCredits.toInt().coerceAtLeast(0),
                            graceClaimedToday = doc.graceClaimed,
                            ecoLiteMode = doc.ecoLiteMode,
                            fallbackCascadeCount = doc.fallbackCascadeCount.toInt().coerceAtLeast(0),
                            hasByokKey = localMirror.hasByokKey,
                            hasBundledKey = localMirror.hasBundledKey
                        )
                    }

                    AiQuotaManager.applyFirestoreSnapshot(resolved)
                    resolved
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Ensures /users/{userId}/usageQuota/daily exists for today, performing
     * an automatic midnight rollover reset if the stored dateIso is from a prior day.
     */
    suspend fun ensureDailyLedgerReady(userId: String): Result<AiQuotaSnapshot> {
        var docPath = "users/$userId/$COLLECTION_USAGE_QUOTA/$DOC_DAILY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user quota access." }
            val docRef = quotaDocRef(uid)
            docPath = docRef.path

            val today = todayIso()
            val snapshot = docRef.get().await()
            val existing = snapshot.toObject(
                DailyUsageQuotaDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )

            if (!snapshot.exists() || existing == null) {
                val initialEco = AiQuotaManager.quotaState.value.ecoLiteMode
                val payload = mapOf(
                    "userId" to uid,
                    "dateIso" to today,
                    "diagnosticUsed" to 0L,
                    "consultationUsed" to 0L,
                    "insightUsed" to 0L,
                    "bonusGraceCredits" to 0L,
                    "graceClaimed" to false,
                    "ecoLiteMode" to initialEco,
                    "fallbackCascadeCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else if (existing.dateIso != today) {
                // Midnight rollover reset preserving ecoLiteMode
                docRef.update(
                    mapOf(
                        "dateIso" to today,
                        "diagnosticUsed" to 0L,
                        "consultationUsed" to 0L,
                        "insightUsed" to 0L,
                        "bonusGraceCredits" to 0L,
                        "graceClaimed" to false,
                        "fallbackCascadeCount" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(AiQuotaManager.refreshSnapshot())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Records a successful or reserved AI interaction in Firestore (with automatic midnight rollover).
     * Returns true if cloud quota was acquired (or bypassed via BYOK), false if exhausted.
     */
    suspend fun tryAcquireCredit(
        userId: String,
        feature: AiFeature,
        isByok: Boolean
    ): Result<Boolean> {
        var docPath = "users/$userId/$COLLECTION_USAGE_QUOTA/$DOC_DAILY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user write." }
            val docRef = quotaDocRef(uid)
            docPath = docRef.path

            val ensureResult = ensureDailyLedgerReady(uid)
            if (ensureResult.isFailure) {
                return Result.failure(ensureResult.exceptionOrNull() ?: IllegalStateException("Ledger init failed"))
            }

            val acquired = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existing = snap.toObject(DailyUsageQuotaDoc::class.java)
                    ?: throw IllegalStateException("Daily usage quota ledger missing")
                val usedTotal = existing.diagnosticUsed + existing.consultationUsed + existing.insightUsed
                val limit = AiModelConfig.FREE_DAILY_ALLOWANCE + existing.bonusGraceCredits
                if (!isByok && usedTotal >= limit) {
                    false
                } else {
                    val fieldName = featureFieldName(feature)
                    tx.update(
                        docRef,
                        mapOf(
                            fieldName to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()

            Result.success(acquired)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Atomic Deduct-with-Refund: refunds 1 credit when a cloud AI call times out or errors.
     */
    suspend fun refundInteraction(userId: String, feature: AiFeature): Result<Unit> {
        var docPath = "users/$userId/$COLLECTION_USAGE_QUOTA/$DOC_DAILY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user refund." }
            val docRef = quotaDocRef(uid)
            docPath = docRef.path
            val fieldName = featureFieldName(feature)

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val currentCount = snap.getLong(fieldName) ?: 0L
                if (currentCount > 0L) {
                    tx.update(
                        docRef,
                        mapOf(
                            fieldName to (currentCount - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun claimDailyGraceCredits(userId: String): Result<Boolean> {
        var docPath = "users/$userId/$COLLECTION_USAGE_QUOTA/$DOC_DAILY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user grace claim." }
            ensureDailyLedgerReady(uid)
            val docRef = quotaDocRef(uid)
            docPath = docRef.path

            val granted = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val alreadyClaimed = snap.getBoolean("graceClaimed") ?: false
                val currentBonus = snap.getLong("bonusGraceCredits") ?: 0L
                if (alreadyClaimed || currentBonus + AiModelConfig.DAILY_GRACE_CREDITS > 30L) {
                    false
                } else {
                    tx.update(
                        docRef,
                        mapOf(
                            "bonusGraceCredits" to (currentBonus + AiModelConfig.DAILY_GRACE_CREDITS),
                            "graceClaimed" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    true
                }
            }.await()

            Result.success(granted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setEcoLiteMode(userId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/$userId/$COLLECTION_USAGE_QUOTA/$DOC_DAILY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user update." }
            ensureDailyLedgerReady(uid)
            val docRef = quotaDocRef(uid)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "ecoLiteMode" to enabled,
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

    suspend fun recordFallbackCascade(userId: String): Result<Unit> {
        var docPath = "users/$userId/$COLLECTION_USAGE_QUOTA/$DOC_DAILY"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user cascade metric." }
            val docRef = quotaDocRef(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "fallbackCascadeCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to record fallback cascade: ${e.message}")
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun featureFieldName(feature: AiFeature): String = when (feature) {
        AiFeature.DIAGNOSTIC -> "diagnosticUsed"
        AiFeature.CONSULTATION -> "consultationUsed"
        AiFeature.WELLNESS_INSIGHT -> "insightUsed"
    }

    companion object {
        private const val TAG = "UsageQuotaManager"
        const val COLLECTION_USAGE_QUOTA = "usageQuota"
        const val DOC_DAILY = "daily"

        /**
         * Pure Playbook Tier Decision Engine:
         * - LOCAL_FALLBACK: No cloud key available, OR free-tier cloud quota exhausted (0 remaining).
         * - ECO_LITE: HTTP 429 rate-limit cascade, user enabled ecoLiteMode, OR >= 80% quota used.
         * - STANDARD: Healthy quota (< 80%), Eco Lite off, or BYOK user with Eco Lite off.
         */
        fun resolveTier(
            snapshot: AiQuotaSnapshot,
            hasCloudKey: Boolean = snapshot.hasAnyCloudKey,
            forceRateLimitCascade: Boolean = false
        ): AiTier {
            if (!hasCloudKey) return AiTier.LOCAL_FALLBACK
            if (!snapshot.hasByokKey && snapshot.remainingCredits <= 0) return AiTier.LOCAL_FALLBACK
            if (forceRateLimitCascade || snapshot.shouldUseEcoLite) return AiTier.ECO_LITE
            return AiTier.STANDARD
        }

        fun executionTierFor(tier: AiTier, isByok: Boolean): AiExecutionTier = when (tier) {
            AiTier.STANDARD -> if (isByok) AiExecutionTier.BYOK_PRIMARY else AiExecutionTier.TIER_1_PRIMARY
            AiTier.ECO_LITE -> if (isByok) AiExecutionTier.BYOK_ECO_LITE else AiExecutionTier.TIER_2_ECO_LITE
            AiTier.LOCAL_FALLBACK -> AiExecutionTier.TIER_3_LOCAL_REFLEX
        }
    }
}
