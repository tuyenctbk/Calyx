package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Authenticated, user-scoped Firestore vault sync service.
 * Enforces R.string.firestore_database_id, FieldValue.serverTimestamp(),
 * and exact parity with /users/{userId}/vaults/{vaultId} security rules.
 */
class FirestoreSyncService(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        firestore = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun syncToCloud(
        deviceVaultId: String,
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity>
    ): Result<Int> = withContext(Dispatchers.IO) {
        val safeVaultId = deviceVaultId
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(64)
            .ifBlank { "primary_vault" }

        var activePath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vaults/$safeVaultId"
        try {
            val uid = requireUserId()
            val vaultRef = firestore.collection("users").document(uid)
                .collection("vaults").document(safeVaultId)
            activePath = vaultRef.path

            val existingVault = vaultRef.get().await()
            if (!existingVault.exists()) {
                vaultRef.set(
                    mapOf(
                        "userId" to uid,
                        "totalLogs" to logs.size,
                        "totalPeriods" to periods.size,
                        "encryptionType" to "AES_GCM_PSEUDONYMIZED",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                vaultRef.update(
                    mapOf(
                        "totalLogs" to logs.size,
                        "totalPeriods" to periods.size,
                        "encryptionType" to "AES_GCM_PSEUDONYMIZED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            var syncedCount = 0
            val validPhases = setOf("MENSTRUAL", "FOLLICULAR", "OVULATORY", "LUTEAL")
            val isoRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
            val logsCollection = vaultRef.collection("cycleLogs")
            for (log in logs) {
                val safeDateId = log.date.trim().take(10)
                if (!isoRegex.matches(safeDateId)) continue
                val safePhase = log.phase.uppercase().takeIf { it in validPhases } ?: "FOLLICULAR"
                val safeFlow = log.flow.trim().take(40).ifEmpty { "NONE" }
                val safeBbt = log.bbt.toDouble().let { if (it.isFinite()) it.coerceIn(0.0, 45.0) else 0.0 }
                val safeHrv = log.hrv.coerceIn(0, 300)
                val safeSleepHours = log.sleepHours.toDouble().let { if (it.isFinite()) it.coerceIn(0.0, 24.0) else 0.0 }
                val safeSleepQuality = log.sleepQuality.coerceIn(0, 5)
                val logDocRef = logsCollection.document(safeDateId)
                activePath = logDocRef.path
                val existingLog = logDocRef.get().await()
                if (!existingLog.exists()) {
                    logDocRef.set(
                        mapOf(
                            "userId" to uid,
                            "date" to safeDateId,
                            "phase" to safePhase,
                            "flow" to safeFlow,
                            "bbt" to safeBbt,
                            "hrv" to safeHrv,
                            "sleepHours" to safeSleepHours,
                            "sleepQuality" to safeSleepQuality,
                            "mood" to log.mood.take(80),
                            "energyLevel" to log.energyLevel.coerceIn(0, 10),
                            "painLevel" to log.painLevel.coerceIn(0, 10),
                            "symptoms" to log.symptoms.take(1000),
                            "notes" to log.notes.take(4000),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    logDocRef.update(
                        mapOf(
                            "phase" to safePhase,
                            "flow" to safeFlow,
                            "bbt" to safeBbt,
                            "hrv" to safeHrv,
                            "sleepHours" to safeSleepHours,
                            "sleepQuality" to safeSleepQuality,
                            "mood" to log.mood.take(80),
                            "energyLevel" to log.energyLevel.coerceIn(0, 10),
                            "painLevel" to log.painLevel.coerceIn(0, 10),
                            "symptoms" to log.symptoms.take(1000),
                            "notes" to log.notes.take(4000),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                syncedCount++
            }

            val periodsCollection = vaultRef.collection("cyclePeriods")
            for (period in periods) {
                val safeStart = period.startDate.trim().take(10)
                val safeEnd = period.endDate.trim().take(10).takeIf { isoRegex.matches(it) } ?: safeStart
                if (!isoRegex.matches(safeStart)) continue
                val periodId = "period_$safeStart"
                val periodDocRef = periodsCollection.document(periodId)
                activePath = periodDocRef.path
                val existingPeriod = periodDocRef.get().await()
                if (!existingPeriod.exists()) {
                    periodDocRef.set(
                        mapOf(
                            "userId" to uid,
                            "startDate" to safeStart,
                            "endDate" to safeEnd,
                            "cycleLengthDays" to period.cycleLengthDays.coerceIn(14, 90),
                            "periodLengthDays" to period.periodLengthDays.coerceIn(1, 21),
                            "anomalyFlag" to period.isAnomaly,
                            "anomalyReason" to period.anomalyReason.take(500),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    periodDocRef.update(
                        mapOf(
                            "startDate" to safeStart,
                            "endDate" to safeEnd,
                            "cycleLengthDays" to period.cycleLengthDays.coerceIn(14, 90),
                            "periodLengthDays" to period.periodLengthDays.coerceIn(1, 21),
                            "anomalyFlag" to period.isAnomaly,
                            "anomalyReason" to period.anomalyReason.take(500),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }

    suspend fun fetchFromCloud(
        deviceVaultId: String
    ): Result<Pair<List<CycleLogEntity>, List<CyclePeriodEntity>>> = withContext(Dispatchers.IO) {
        val safeVaultId = deviceVaultId
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(64)
            .ifBlank { "primary_vault" }

        var activePath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/vaults/$safeVaultId"
        try {
            val uid = requireUserId()
            val vaultRef = firestore.collection("users").document(uid)
                .collection("vaults").document(safeVaultId)
            activePath = "${vaultRef.path}/cycleLogs"
            val logsSnapshot = vaultRef.collection("cycleLogs").get().await()
            activePath = "${vaultRef.path}/cyclePeriods"
            val periodsSnapshot = vaultRef.collection("cyclePeriods").get().await()

            val logs = logsSnapshot.documents.mapNotNull { doc ->
                val date = doc.getString("date") ?: doc.id
                CycleLogEntity(
                    date = date,
                    timestamp = System.currentTimeMillis(),
                    phase = doc.getString("phase") ?: "FOLLICULAR",
                    flow = doc.getString("flow") ?: "NONE",
                    bbt = (doc.getDouble("bbt") ?: 0.0).toFloat(),
                    hrv = (doc.getLong("hrv") ?: 0L).toInt(),
                    sleepHours = (doc.getDouble("sleepHours") ?: 0.0).toFloat(),
                    sleepQuality = (doc.getLong("sleepQuality") ?: 0L).toInt(),
                    mood = doc.getString("mood") ?: "Calm & Grounded",
                    energyLevel = (doc.getLong("energyLevel") ?: 7L).toInt(),
                    painLevel = (doc.getLong("painLevel") ?: 0L).toInt(),
                    symptoms = doc.getString("symptoms") ?: "",
                    notes = doc.getString("notes") ?: ""
                )
            }

            val periods = periodsSnapshot.documents.mapNotNull { doc ->
                val startDate = doc.getString("startDate") ?: return@mapNotNull null
                val endDate = doc.getString("endDate") ?: startDate
                CyclePeriodEntity(
                    startDate = startDate,
                    endDate = endDate,
                    cycleLengthDays = (doc.getLong("cycleLengthDays") ?: 28L).toInt(),
                    periodLengthDays = (doc.getLong("periodLengthDays") ?: 5L).toInt(),
                    isAnomaly = doc.getBoolean("anomalyFlag") ?: false,
                    anomalyReason = doc.getString("anomalyReason") ?: ""
                )
            }

            Result.success(Pair(logs, periods))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, activePath)
            Result.failure(e)
        }
    }
}
