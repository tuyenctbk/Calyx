package com.example.data.remote

import android.content.Context
import com.example.BuildConfig
import com.example.util.VaultCryptoUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class AiFeature {
    DIAGNOSTIC,
    CONSULTATION,
    WELLNESS_INSIGHT
}

data class AiQuotaSnapshot(
    val dateIso: String = "",
    val diagnosticUsed: Int = 0,
    val consultationUsed: Int = 0,
    val insightUsed: Int = 0,
    val bonusGraceCredits: Int = 0,
    val graceClaimedToday: Boolean = false,
    val ecoLiteMode: Boolean = false,
    val fallbackCascadeCount: Int = 0,
    val hasByokKey: Boolean = false,
    val hasBundledKey: Boolean = false,
    val dailyAllowance: Int = AiModelConfig.FREE_DAILY_ALLOWANCE
) {
    val totalUsedToday: Int
        get() = diagnosticUsed + consultationUsed + insightUsed

    val effectiveDailyLimit: Int
        get() = dailyAllowance + bonusGraceCredits

    val remainingCredits: Int
        get() = (effectiveDailyLimit - totalUsedToday).coerceAtLeast(0)

    val usagePercent: Int
        get() = if (effectiveDailyLimit <= 0) 100 else ((totalUsedToday * 100) / effectiveDailyLimit).coerceIn(0, 100)

    val isSoftNudgeActive: Boolean
        get() = !hasByokKey && hasBundledKey && usagePercent >= AiModelConfig.SOFT_NUDGE_THRESHOLD_PERCENT && remainingCredits > 0

    val isQuotaExhausted: Boolean
        get() = !hasByokKey && hasBundledKey && remainingCredits <= 0

    val hasAnyCloudKey: Boolean
        get() = hasByokKey || hasBundledKey

    val shouldUseEcoLite: Boolean
        get() = ecoLiteMode || (!hasByokKey && usagePercent >= AiModelConfig.SOFT_NUDGE_THRESHOLD_PERCENT)

    val activeTier: AiTier
        get() = UsageQuotaManager.resolveTier(this)
}

/**
 * Local-first Hybrid Quota Cache Mirror, Fingerprint Deduplication Cache (45s),
 * Atomic Deduct-with-Refund bridge to Firestore [UsageQuotaManager], and encrypted BYOK Gemini API key manager.
 */
object AiQuotaManager {

    private const val PREFS_NAME = "calyx_ai_quota_prefs"
    private const val KEY_DATE_ISO = "quota_date_iso"
    private const val KEY_DIAGNOSTIC_USED = "quota_diagnostic_used"
    private const val KEY_CONSULTATION_USED = "quota_consultation_used"
    private const val KEY_INSIGHT_USED = "quota_insight_used"
    private const val KEY_BONUS_GRACE = "quota_bonus_grace"
    private const val KEY_GRACE_CLAIMED = "quota_grace_claimed"
    private const val KEY_ECO_LITE = "quota_eco_lite_mode"
    private const val KEY_FALLBACK_COUNT = "quota_fallback_cascade_count"
    private const val KEY_BYOK_ENCRYPTED = "quota_byok_encrypted"

    private const val LOCAL_BYOK_SALT_LABEL = "calyx-local-byok-envelope-v1"

    private data class CachedReply(val value: String, val storedAtMs: Long)
    private val dedupCache = ConcurrentHashMap<String, CachedReply>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cachedByokKey: String? = null

    @Volatile
    private var byokCacheLoaded: Boolean = false

    @Volatile
    private var firestoreUsageManager: UsageQuotaManager? = null

    @Volatile
    private var boundUserId: String? = null

    @Volatile
    private var boundScope: kotlinx.coroutines.CoroutineScope? = null

    private val _quotaState = MutableStateFlow(AiQuotaSnapshot(hasBundledKey = isBundledKeyAvailable()))
    val quotaState: StateFlow<AiQuotaSnapshot> = _quotaState.asStateFlow()

    fun init(context: Context) {
        synchronized(this) {
            appContext = context.applicationContext
            cachedByokKey = null
            byokCacheLoaded = false
        }
        refreshSnapshot()
    }

    fun bindFirestoreSession(
        usageQuotaManager: UsageQuotaManager,
        userId: String,
        scope: kotlinx.coroutines.CoroutineScope
    ) {
        firestoreUsageManager = usageQuotaManager
        boundUserId = userId
        boundScope = scope
    }

    fun clearFirestoreSession() {
        firestoreUsageManager = null
        boundUserId = null
        boundScope = null
    }

    private fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun isBundledKeyAvailable(): Boolean {
        val k = BuildConfig.GEMINI_API_KEY
        return k.isNotBlank() && k != "MY_GEMINI_API_KEY"
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun applyFirestoreSnapshot(snapshot: AiQuotaSnapshot) {
        val p = prefs()
        if (p != null) {
            p.edit()
                .putString(KEY_DATE_ISO, snapshot.dateIso.ifBlank { todayIso() })
                .putInt(KEY_DIAGNOSTIC_USED, snapshot.diagnosticUsed)
                .putInt(KEY_CONSULTATION_USED, snapshot.consultationUsed)
                .putInt(KEY_INSIGHT_USED, snapshot.insightUsed)
                .putInt(KEY_BONUS_GRACE, snapshot.bonusGraceCredits)
                .putBoolean(KEY_GRACE_CLAIMED, snapshot.graceClaimedToday)
                .putBoolean(KEY_ECO_LITE, snapshot.ecoLiteMode)
                .putInt(KEY_FALLBACK_COUNT, snapshot.fallbackCascadeCount)
                .apply()
        }
        val merged = snapshot.copy(
            hasByokKey = !p?.getString(KEY_BYOK_ENCRYPTED, null).isNullOrBlank(),
            hasBundledKey = isBundledKeyAvailable()
        )
        _quotaState.value = merged
    }

    @Synchronized
    fun refreshSnapshot(): AiQuotaSnapshot {
        val p = prefs()
        val today = todayIso()
        if (p == null) {
            val fallback = _quotaState.value.copy(dateIso = today, hasBundledKey = isBundledKeyAvailable())
            _quotaState.value = fallback
            return fallback
        }

        val storedDate = p.getString(KEY_DATE_ISO, "") ?: ""
        if (storedDate != today) {
            // Automatic daily rollover reset while preserving ecoLiteMode & BYOK key
            p.edit()
                .putString(KEY_DATE_ISO, today)
                .putInt(KEY_DIAGNOSTIC_USED, 0)
                .putInt(KEY_CONSULTATION_USED, 0)
                .putInt(KEY_INSIGHT_USED, 0)
                .putInt(KEY_BONUS_GRACE, 0)
                .putBoolean(KEY_GRACE_CLAIMED, false)
                .putInt(KEY_FALLBACK_COUNT, 0)
                .apply()
        }

        val snapshot = AiQuotaSnapshot(
            dateIso = today,
            diagnosticUsed = p.getInt(KEY_DIAGNOSTIC_USED, 0),
            consultationUsed = p.getInt(KEY_CONSULTATION_USED, 0),
            insightUsed = p.getInt(KEY_INSIGHT_USED, 0),
            bonusGraceCredits = p.getInt(KEY_BONUS_GRACE, 0),
            graceClaimedToday = p.getBoolean(KEY_GRACE_CLAIMED, false),
            ecoLiteMode = p.getBoolean(KEY_ECO_LITE, false),
            fallbackCascadeCount = p.getInt(KEY_FALLBACK_COUNT, 0),
            hasByokKey = !p.getString(KEY_BYOK_ENCRYPTED, null).isNullOrBlank(),
            hasBundledKey = isBundledKeyAvailable()
        )
        _quotaState.value = snapshot
        return snapshot
    }

    fun getActiveApiKey(): Pair<String, Boolean>? {
        val byok = readByokKey()
        if (!byok.isNullOrBlank()) return byok to true
        if (isBundledKeyAvailable()) return BuildConfig.GEMINI_API_KEY to false
        return null
    }

    @Synchronized
    fun saveByokKey(rawKey: String): Boolean {
        val trimmed = rawKey.trim()
        if (trimmed.length < 20 || trimmed.contains(" ")) return false
        val p = prefs() ?: return false
        val encrypted = runCatching {
            VaultCryptoUtil.encryptRawJson(trimmed, localDevicePassphrase())
        }.getOrNull() ?: return false
        p.edit().putString(KEY_BYOK_ENCRYPTED, encrypted).apply()
        cachedByokKey = trimmed
        byokCacheLoaded = true
        dedupCache.clear()
        refreshSnapshot()
        return true
    }

    @Synchronized
    fun clearByokKey() {
        prefs()?.edit()?.remove(KEY_BYOK_ENCRYPTED)?.apply()
        cachedByokKey = null
        byokCacheLoaded = true
        dedupCache.clear()
        refreshSnapshot()
    }

    @Synchronized
    private fun readByokKey(): String? {
        if (byokCacheLoaded) return cachedByokKey
        val enc = prefs()?.getString(KEY_BYOK_ENCRYPTED, null)
        val decrypted = if (enc != null) {
            VaultCryptoUtil.decryptRawJson(enc, localDevicePassphrase()).getOrNull()
        } else {
            null
        }
        cachedByokKey = decrypted
        byokCacheLoaded = true
        return decrypted
    }

    private fun localDevicePassphrase(): String {
        val pkg = appContext?.packageName ?: "com.example"
        return "$LOCAL_BYOK_SALT_LABEL:$pkg"
    }

    fun setEcoLiteMode(enabled: Boolean) {
        synchronized(this) {
            prefs()?.edit()?.putBoolean(KEY_ECO_LITE, enabled)?.apply()
            refreshSnapshot()
        }
        val mgr = firestoreUsageManager
        val uid = boundUserId
        val scope = boundScope
        if (mgr != null && !uid.isNullOrBlank() && scope != null) {
            scope.launchSafe {
                mgr.setEcoLiteMode(uid, enabled)
            }
        }
    }

    fun claimDailyGraceCredits(): Boolean {
        val claimedLocally = synchronized(this) {
            val snap = refreshSnapshot()
            if (snap.graceClaimedToday) return@synchronized false
            val p = prefs() ?: return@synchronized false
            p.edit()
                .putInt(KEY_BONUS_GRACE, snap.bonusGraceCredits + AiModelConfig.DAILY_GRACE_CREDITS)
                .putBoolean(KEY_GRACE_CLAIMED, true)
                .apply()
            refreshSnapshot()
            true
        }
        if (claimedLocally) {
            val mgr = firestoreUsageManager
            val uid = boundUserId
            val scope = boundScope
            if (mgr != null && !uid.isNullOrBlank() && scope != null) {
                scope.launchSafe {
                    mgr.claimDailyGraceCredits(uid)
                }
            }
        }
        return claimedLocally
    }

    /**
     * Atomically reserves 1 credit before a cloud call when using the shared free allowance.
     * Mirrors immediately in local SharedPreferences and syncs atomically to Firestore when bound.
     */
    suspend fun tryAcquireCreditRemoteAware(feature: AiFeature, isByok: Boolean): Boolean {
        val mgr = firestoreUsageManager
        val uid = boundUserId
        if (mgr != null && !uid.isNullOrBlank()) {
            val beforeTotal = refreshSnapshot().totalUsedToday
            val remoteResult = mgr.tryAcquireCredit(uid, feature, isByok)
            if (remoteResult.isSuccess) {
                val allowed = remoteResult.getOrDefault(false)
                // Only increment local mirror if the real-time Firestore snapshot listener
                // has not already pushed the incremented count into SharedPreferences.
                if (allowed && refreshSnapshot().totalUsedToday == beforeTotal) {
                    tryAcquireCreditLocalOnly(feature, isByok)
                }
                return allowed
            }
        }
        return tryAcquireCredit(feature, isByok)
    }

    @Synchronized
    fun tryAcquireCredit(feature: AiFeature, isByok: Boolean): Boolean {
        return tryAcquireCreditLocalOnly(feature, isByok)
    }

    @Synchronized
    private fun tryAcquireCreditLocalOnly(feature: AiFeature, isByok: Boolean): Boolean {
        val snap = refreshSnapshot()
        if (!isByok && snap.remainingCredits <= 0) return false
        val p = prefs() ?: return true
        val key = featurePrefKey(feature)
        p.edit().putInt(key, p.getInt(key, 0) + 1).apply()
        refreshSnapshot()
        return true
    }

    suspend fun refundCreditRemoteAware(feature: AiFeature) {
        refundCredit(feature)
        val mgr = firestoreUsageManager
        val uid = boundUserId
        if (mgr != null && !uid.isNullOrBlank()) {
            mgr.refundInteraction(uid, feature)
        }
    }

    @Synchronized
    fun refundCredit(feature: AiFeature) {
        val p = prefs() ?: return
        val key = featurePrefKey(feature)
        val current = p.getInt(key, 0)
        if (current > 0) {
            p.edit().putInt(key, current - 1).apply()
            refreshSnapshot()
        }
    }

    fun recordFallbackCascade() {
        synchronized(this) {
            val p = prefs() ?: return@synchronized
            p.edit().putInt(KEY_FALLBACK_COUNT, p.getInt(KEY_FALLBACK_COUNT, 0) + 1).apply()
            refreshSnapshot()
        }
        val mgr = firestoreUsageManager
        val uid = boundUserId
        val scope = boundScope
        if (mgr != null && !uid.isNullOrBlank() && scope != null) {
            scope.launchSafe {
                mgr.recordFallbackCascade(uid)
            }
        }
    }

    private fun CoroutineScope.launchSafe(block: suspend () -> Unit) {
        this.launch {
            runCatching { block() }
        }
    }

    private fun featurePrefKey(feature: AiFeature): String = when (feature) {
        AiFeature.DIAGNOSTIC -> KEY_DIAGNOSTIC_USED
        AiFeature.CONSULTATION -> KEY_CONSULTATION_USED
        AiFeature.WELLNESS_INSIGHT -> KEY_INSIGHT_USED
    }

    fun fingerprint(vararg parts: String): String {
        val joined = parts.joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256").digest(joined.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun getCachedResponse(fingerprintKey: String): String? {
        val hit = dedupCache[fingerprintKey] ?: return null
        return if (System.currentTimeMillis() - hit.storedAtMs <= AiModelConfig.DEDUP_CACHE_TTL_MS) {
            hit.value
        } else {
            dedupCache.remove(fingerprintKey)
            null
        }
    }

    fun putCachedResponse(fingerprintKey: String, value: String) {
        if (dedupCache.size > 40) {
            dedupCache.clear()
        }
        dedupCache[fingerprintKey] = CachedReply(value, System.currentTimeMillis())
    }

    fun timeUntilMidnightResetFormatted(nowMillis: Long = System.currentTimeMillis()): String {
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val nextMidnight = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMinutes = ((nextMidnight.timeInMillis - nowCal.timeInMillis) / 60_000L).coerceAtLeast(1L)
        val hours = diffMinutes / 60L
        val minutes = diffMinutes % 60L
        return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
    }
}
