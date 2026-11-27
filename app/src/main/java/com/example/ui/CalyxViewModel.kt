package com.example.ui

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.CalyxDatabase
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.data.local.entities.DailySymptomLogEntity
import com.example.data.local.entities.PersonalizedHealthMarkerEntity
import com.example.data.local.entities.SecurityEntity
import com.example.data.remote.AiQuotaManager
import com.example.data.remote.AiQuotaSnapshot
import com.example.data.remote.FirestoreSyncService
import com.example.data.remote.UsageQuotaManager
import com.example.data.repository.CalyxRepository
import com.example.util.CycleCalculator
import com.example.util.CycleNotificationHelper
import com.example.util.CyclePredictionEngine
import com.example.util.CyclePredictionResult
import com.example.util.CycleReminderScheduler
import com.example.util.CycleSnapshot
import com.example.util.SeedPhraseGenerator
import com.example.util.VaultBackupPayload
import com.example.util.VaultCryptoUtil
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class CalyxTab(val titleResId: Int, val title: String) {
    BLUEPRINT(R.string.nav_tab_blueprint, "Blueprint"),
    DETECTIVE(R.string.nav_tab_detective, "Detective"),
    CLINICAL(R.string.nav_tab_clinical, "Clinical"),
    HAVEN(R.string.nav_tab_haven, "Haven")
}

sealed interface QuotaUiState {
    data object Loading : QuotaUiState
    data class Success(val snapshot: AiQuotaSnapshot) : QuotaUiState
    data class Error(val message: String) : QuotaUiState
}

class CycleReminderBridge(appContext: Context) {
    private val context = appContext.applicationContext

    init {
        CycleNotificationHelper.createNotificationChannel(context)
        AiQuotaManager.init(context)
    }

    fun scheduleReminders(enabled: Boolean, snapshot: CycleSnapshot, dailyHour24: Int) {
        CycleReminderScheduler.scheduleReminders(
            context = context,
            enabled = enabled,
            snapshot = snapshot,
            dailyHour24 = dailyHour24
        )
    }

    fun sendDailyNotification(phase: CyclePhase, dayOfCycle: Int): Boolean {
        return CycleNotificationHelper.sendDailyHormonalFocusNotification(
            context = context,
            phase = phase,
            dayOfCycle = dayOfCycle
        )
    }
}

data class CalyxUiState(
    val logs: List<CycleLogEntity> = emptyList(),
    val symptomLogs: List<DailySymptomLogEntity> = emptyList(),
    val cycleSymptoms: List<CycleSymptom> = emptyList(),
    val periods: List<CyclePeriodEntity> = emptyList(),
    val healthMarkers: List<PersonalizedHealthMarkerEntity> = emptyList(),
    val cycleSnapshot: CycleSnapshot = CycleCalculator.calculateSnapshot(emptyList(), emptyList()),
    val cyclePrediction: CyclePredictionResult = CyclePredictionEngine.predict(emptyList(), emptyList()),
    val securitySettings: SecurityEntity? = null,
    val customTags: List<String> = emptyList(),
    val isLocked: Boolean = false,
    val isDecoyModeActive: Boolean = false,
    val activeTab: CalyxTab = CalyxTab.BLUEPRINT,
    val isDarkTheme: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val screenPrivacyEnabled: Boolean = true,
    val reminderHour24: Int = 20,
    val showLogSheet: Boolean = false,
    val showCycleSymptomScreen: Boolean = false,
    val editingLogDate: String? = null,
    val showCalendarSheet: Boolean = false,
    val showPeriodDialog: Boolean = false,
    val isSyncing: Boolean = false,
    val syncStatusMessage: String? = null,
    val isOnboardingActive: Boolean = false
)

class CalyxViewModel(
    private val repository: CalyxRepository,
    private val usageQuotaManager: UsageQuotaManager?,
    private val firestoreSyncService: FirestoreSyncService?,
    private val prefs: SharedPreferences,
    private val reminderBridge: CycleReminderBridge,
    private val currentUserId: String,
    private val defaultCustomTags: List<String> = emptyList()
) : ViewModel() {

    private val _isLocked = MutableStateFlow(false)
    private val _isDecoyModeActive = MutableStateFlow(false)
    private val _activeTab = MutableStateFlow(CalyxTab.BLUEPRINT)
    private val _isDarkTheme = MutableStateFlow(prefs.getBoolean("pref_dark_theme", true))
    private val _notificationsEnabled = MutableStateFlow(prefs.getBoolean("pref_notifications", true))
    private val _screenPrivacyEnabled = MutableStateFlow(prefs.getBoolean("pref_screen_privacy", true))
    private val _reminderHour24 = MutableStateFlow(prefs.getInt("pref_reminder_hour", 20))
    private val _customTags = MutableStateFlow(loadPersistedCustomTags())

    private val _showLogSheet = MutableStateFlow(false)
    private val _showCycleSymptomScreen = MutableStateFlow(false)
    private val _editingLogDate = MutableStateFlow<String?>(null)
    private val _showCalendarSheet = MutableStateFlow(false)
    private val _showPeriodDialog = MutableStateFlow(false)
    private val _isSyncing = MutableStateFlow(false)
    private val _syncStatusMessage = MutableStateFlow<String?>(null)
    private val _isOnboardingActive = MutableStateFlow(!prefs.getBoolean("onboarding_completed", false))

    private var lastBackgroundedAtMs: Long = 0L

    /**
     * Real-time Firestore quota stream when cloud-authenticated, or reactive local AiQuotaManager mirror offline.
     */
    val quotaUiState: StateFlow<QuotaUiState> = if (usageQuotaManager != null && currentUserId != LOCAL_OFFLINE_USER_ID) {
        usageQuotaManager.observeDailyQuota(currentUserId)
            .map<AiQuotaSnapshot, QuotaUiState> { QuotaUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing daily usage quota", rootError)
                emit(QuotaUiState.Error(rootError.localizedMessage ?: "Failed to observe AI quota"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = QuotaUiState.Loading
            )
    } else {
        AiQuotaManager.quotaState
            .map<AiQuotaSnapshot, QuotaUiState> { QuotaUiState.Success(it) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = QuotaUiState.Success(AiQuotaManager.refreshSnapshot())
            )
    }

    val uiState: StateFlow<CalyxUiState>

    init {
        if (usageQuotaManager != null && currentUserId != LOCAL_OFFLINE_USER_ID) {
            AiQuotaManager.bindFirestoreSession(usageQuotaManager, currentUserId, viewModelScope)
            viewModelScope.launch {
                usageQuotaManager.ensureDailyLedgerReady(currentUserId)
            }
        } else {
            AiQuotaManager.clearFirestoreSession()
        }

        viewModelScope.launch {
            repository.seedInitialDataIfNeeded()
        }

        val dataFlow = combine(
            combine(
                repository.allLogs,
                repository.allSymptomLogs,
                repository.allCycleSymptoms
            ) { logs, symptomLogs, cycleSymptoms ->
                Triple(logs, symptomLogs, cycleSymptoms)
            },
            combine(
                repository.allPeriods,
                repository.allHealthMarkers,
                repository.securitySettings
            ) { periods, healthMarkers, security ->
                Triple(periods, healthMarkers, security)
            }
        ) { logTriple, metaTriple ->
            DataBundle(
                logs = logTriple.first,
                symptomLogs = logTriple.second,
                cycleSymptoms = logTriple.third,
                periods = metaTriple.first,
                healthMarkers = metaTriple.second,
                security = metaTriple.third
            )
        }

        val uiControlFlow = combine(
            _isLocked,
            _isDecoyModeActive,
            _activeTab,
            _isDarkTheme,
            _notificationsEnabled
        ) { isLocked, isDecoy, tab, isDark, notifsEnabled ->
            Tuple5(isLocked, isDecoy, tab, isDark, notifsEnabled)
        }

        val prefsExtraFlow = combine(
            _screenPrivacyEnabled,
            _reminderHour24,
            _customTags,
            _showCalendarSheet,
            _editingLogDate
        ) { screenPrivacy, reminderHour, tags, showCalendar, editDate ->
            Tuple5(screenPrivacy, reminderHour, tags, showCalendar, editDate)
        }

        val modalControlFlow = combine(
            _showLogSheet,
            _showCycleSymptomScreen,
            _showPeriodDialog,
            _isSyncing,
            _syncStatusMessage
        ) { showSheet, showSymptomScreen, showPeriod, isSyncing, statusMsg ->
            Tuple5(showSheet, showSymptomScreen, showPeriod, isSyncing, statusMsg)
        }

        val combinedMain = combine(dataFlow, uiControlFlow, prefsExtraFlow, modalControlFlow) { data, uiCtrl, extra, modalCtrl ->
            val snapshot = CycleCalculator.calculateSnapshot(data.periods, data.logs)
            val prediction = CyclePredictionEngine.predict(data.cycleSymptoms, data.periods)
            CalyxUiState(
                logs = data.logs,
                symptomLogs = data.symptomLogs,
                cycleSymptoms = data.cycleSymptoms,
                periods = data.periods,
                healthMarkers = data.healthMarkers,
                cycleSnapshot = snapshot,
                cyclePrediction = prediction,
                securitySettings = data.security,
                customTags = extra.c,
                isLocked = uiCtrl.a,
                isDecoyModeActive = uiCtrl.b,
                activeTab = uiCtrl.c,
                isDarkTheme = uiCtrl.d,
                notificationsEnabled = uiCtrl.e,
                screenPrivacyEnabled = extra.a,
                reminderHour24 = extra.b,
                showLogSheet = modalCtrl.a,
                showCycleSymptomScreen = modalCtrl.b,
                editingLogDate = extra.e,
                showCalendarSheet = extra.d,
                showPeriodDialog = modalCtrl.c,
                isSyncing = modalCtrl.d,
                syncStatusMessage = modalCtrl.e
            )
        }

        uiState = combine(combinedMain, _isOnboardingActive) { state, isOnboarding ->
            state.copy(isOnboardingActive = isOnboarding)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = CalyxUiState(
                customTags = _customTags.value,
                isDarkTheme = _isDarkTheme.value,
                notificationsEnabled = _notificationsEnabled.value,
                screenPrivacyEnabled = _screenPrivacyEnabled.value,
                reminderHour24 = _reminderHour24.value,
                isOnboardingActive = _isOnboardingActive.value
            )
        )
    }

    override fun onCleared() {
        super.onCleared()
        AiQuotaManager.clearFirestoreSession()
    }

    fun prepareForSignOut() {
        AiQuotaManager.clearFirestoreSession()
    }

    private fun loadPersistedCustomTags(): List<String> {
        val raw = prefs.getString("pref_custom_tags", null)
        if (raw == null) {
            return defaultCustomTags.ifEmpty {
                listOf("Caffeine", "Magnesium", "Strength Training", "Hydration", "High Stress")
            }
        }
        return raw.split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun persistCustomTags(tags: List<String>) {
        prefs.edit().putString("pref_custom_tags", tags.joinToString("|")).apply()
    }

    fun addCustomTag(rawTag: String) {
        val cleaned = rawTag.trim().replace("|", "").replace(",", "").take(28)
        if (cleaned.isEmpty()) return
        val current = _customTags.value
        if (current.any { it.equals(cleaned, ignoreCase = true) }) return
        val updated = (current + cleaned).take(30)
        _customTags.value = updated
        persistCustomTags(updated)
    }

    fun removeCustomTag(tag: String) {
        val updated = _customTags.value.filterNot { it.equals(tag, ignoreCase = true) }
        _customTags.value = updated
        persistCustomTags(updated)
    }

    fun onAppBackgrounded() {
        lastBackgroundedAtMs = SystemClock.elapsedRealtime()
    }

    fun onAppForegrounded() {
        val backgroundedAt = lastBackgroundedAtMs
        lastBackgroundedAtMs = 0L
        if (backgroundedAt <= 0L) return
        if (_isOnboardingActive.value || _isDecoyModeActive.value || _isLocked.value) return

        val timeoutMinutes = uiState.value.securitySettings?.lockTimeoutMinutes ?: return
        val elapsedMs = SystemClock.elapsedRealtime() - backgroundedAt
        val thresholdMs = timeoutMinutes * 60_000L
        if (timeoutMinutes == 0 || elapsedMs >= thresholdMs) {
            _isLocked.value = true
        }
    }

    fun toggleScreenPrivacy() {
        val next = !_screenPrivacyEnabled.value
        _screenPrivacyEnabled.value = next
        prefs.edit().putBoolean("pref_screen_privacy", next).apply()
    }

    fun setReminderHour(hour24: Int) {
        val clamped = hour24.coerceIn(7, 22)
        _reminderHour24.value = clamped
        prefs.edit().putInt("pref_reminder_hour", clamped).apply()
        syncScheduledReminders()
    }

    fun syncScheduledReminders() {
        reminderBridge.scheduleReminders(
            enabled = _notificationsEnabled.value,
            snapshot = uiState.value.cycleSnapshot,
            dailyHour24 = _reminderHour24.value
        )
    }

    fun completeOnboarding() {
        prefs.edit().putBoolean("onboarding_completed", true).apply()
        _isOnboardingActive.value = false
        syncScheduledReminders()
    }

    fun showOnboarding() {
        _isOnboardingActive.value = true
    }

    fun applyInitialBaseline(daysAgoStart: Int = 14, cycleLength: Int = 28, periodLength: Int = 5) {
        viewModelScope.launch {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -daysAgoStart.coerceIn(0, 40))
            val startDate = sdf.format(cal.time)
            cal.add(Calendar.DAY_OF_YEAR, (periodLength - 1).coerceAtLeast(1))
            val endDate = sdf.format(cal.time)

            val period = CyclePeriodEntity(
                startDate = startDate,
                endDate = endDate,
                cycleLengthDays = cycleLength.coerceIn(21, 40),
                periodLengthDays = periodLength.coerceIn(2, 9)
            )
            repository.insertPeriod(period)
            syncScheduledReminders()
        }
    }

    fun toggleTheme() {
        val next = !_isDarkTheme.value
        _isDarkTheme.value = next
        prefs.edit().putBoolean("pref_dark_theme", next).apply()
    }

    fun toggleNotifications() {
        val next = !_notificationsEnabled.value
        _notificationsEnabled.value = next
        prefs.edit().putBoolean("pref_notifications", next).apply()
        syncScheduledReminders()
    }

    fun sendDailyHormonalNotification(
        phase: CyclePhase = uiState.value.cycleSnapshot.currentPhase,
        dayOfCycle: Int = uiState.value.cycleSnapshot.currentCycleDay
    ): Boolean {
        if (!_notificationsEnabled.value) return false
        return reminderBridge.sendDailyNotification(phase, dayOfCycle)
    }

    fun verifyPin(enteredPin: String): Boolean {
        val hashedInput = SeedPhraseGenerator.hashPin(enteredPin)
        val security = uiState.value.securitySettings

        val primaryHash = security?.pinHash?.ifEmpty { SeedPhraseGenerator.hashPin("1234") }
            ?: SeedPhraseGenerator.hashPin("1234")
        val decoyHash = security?.decoyPinHash?.ifEmpty { SeedPhraseGenerator.hashPin("0000") }
            ?: SeedPhraseGenerator.hashPin("0000")

        return when (hashedInput) {
            primaryHash -> {
                _isLocked.value = false
                _isDecoyModeActive.value = false
                true
            }
            decoyHash -> {
                _isLocked.value = false
                _isDecoyModeActive.value = true
                true
            }
            else -> false
        }
    }

    fun unlockWithBiometrics() {
        _isLocked.value = false
        _isDecoyModeActive.value = false
    }

    fun activateDecoyMode() {
        _isLocked.value = false
        _isDecoyModeActive.value = true
    }

    fun lockApp() {
        _isLocked.value = true
    }

    fun exitDecoyMode() {
        _isDecoyModeActive.value = false
        _isLocked.value = true
    }

    fun setTab(tab: CalyxTab) {
        _activeTab.value = tab
    }

    fun setShowLogSheet(show: Boolean) {
        if (!show) _editingLogDate.value = null
        _showLogSheet.value = show
    }

    fun openLogForDate(date: String?) {
        _editingLogDate.value = date
        _showCalendarSheet.value = false
        _showCycleSymptomScreen.value = false
        _showLogSheet.value = true
    }

    fun openCycleSymptomInput(date: String? = null) {
        _editingLogDate.value = date
        _showCalendarSheet.value = false
        _showLogSheet.value = false
        _showCycleSymptomScreen.value = true
    }

    fun closeCycleSymptomInput() {
        _showCycleSymptomScreen.value = false
        _editingLogDate.value = null
    }

    fun setShowCalendarSheet(show: Boolean) {
        _showCalendarSheet.value = show
    }

    fun setShowPeriodDialog(show: Boolean) {
        _showPeriodDialog.value = show
    }

    fun saveLog(log: CycleLogEntity, cervicalMucus: String? = null, customTags: String? = null) {
        viewModelScope.launch {
            val state = uiState.value
            val (cycleDay, _) = CycleCalculator.cycleDayAndPhaseForDate(
                dateIso = log.date,
                periods = state.periods,
                fallbackSnapshot = state.cycleSnapshot
            )
            repository.insertLog(
                log = log,
                cycleDay = cycleDay,
                cervicalMucus = cervicalMucus,
                customTags = customTags
            )
        }
    }

    fun saveCycleSymptom(symptom: CycleSymptom) {
        viewModelScope.launch {
            val state = uiState.value
            val (cycleDay, datePhase) = CycleCalculator.cycleDayAndPhaseForDate(
                dateIso = symptom.date,
                periods = state.periods,
                fallbackSnapshot = state.cycleSnapshot
            )
            repository.upsertCycleSymptom(
                symptom = symptom,
                defaultPhase = datePhase.name,
                cycleDay = cycleDay
            )
        }
    }

    fun savePeriod(period: CyclePeriodEntity) {
        viewModelScope.launch {
            repository.insertPeriod(period)
            syncScheduledReminders()
        }
    }

    fun deletePeriod(id: Long) {
        viewModelScope.launch {
            repository.deletePeriod(id)
            syncScheduledReminders()
        }
    }

    fun saveHealthMarker(marker: PersonalizedHealthMarkerEntity) {
        viewModelScope.launch {
            repository.upsertHealthMarker(marker)
        }
    }

    fun deleteHealthMarker(id: Long) {
        viewModelScope.launch {
            repository.deleteHealthMarkerById(id)
        }
    }

    suspend fun exportEncryptedBackup(): Result<String> = withContext(Dispatchers.Default) {
        runCatching {
            val state = uiState.value
            val phrase = state.securitySettings?.recoverySeedPhrase
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Recovery key is not initialized yet")

            val payload = VaultBackupPayload(
                logs = state.logs,
                periods = state.periods,
                cycleSymptoms = state.cycleSymptoms,
                customTags = state.customTags,
                personalizedHealthMarkers = state.healthMarkers
            )
            VaultCryptoUtil.encryptBackup(payload, phrase)
        }
    }

    suspend fun importEncryptedBackup(
        encryptedPayload: String,
        recoveryPhrase: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val decrypted = VaultCryptoUtil.decryptBackup(encryptedPayload, recoveryPhrase)
        decrypted.mapCatching { payload ->
            val count = repository.restoreBackup(payload)
            if (payload.customTags.isNotEmpty()) {
                val merged = (_customTags.value + payload.customTags).distinct().take(30)
                _customTags.value = merged
                persistCustomTags(merged)
            }
            syncScheduledReminders()
            count
        }
    }

    fun syncToFirestore(context: Context? = null) {
        if (_isSyncing.value) return
        val syncService = firestoreSyncService
        if (syncService == null || currentUserId == LOCAL_OFFLINE_USER_ID) {
            _syncStatusMessage.value = "Local Zero-Knowledge Vault Active (Offline)"
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                _syncStatusMessage.value = context?.getString(R.string.syncing_msg)
                    ?: "Encrypting & syncing to Firebase Vault..."
                val logs = uiState.value.logs
                val periods = uiState.value.periods
                val vaultId = uiState.value.securitySettings?.recoverySeedPhrase
                    ?.takeIf { it.isNotBlank() }
                    ?.let { SeedPhraseGenerator.hashPin(it).take(24) }
                    ?: "primary_vault"

                val result = syncService.syncToCloud(vaultId, logs, periods)
                if (result.isSuccess) {
                    _syncStatusMessage.value = context?.getString(R.string.sync_success_msg, result.getOrNull() ?: 0)
                        ?: "Synced ${result.getOrNull()} logs securely to Firestore Vault"
                } else {
                    _syncStatusMessage.value = result.exceptionOrNull()?.localizedMessage
                        ?: "Local Zero-Knowledge Vault Active (Offline)"
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun saveSecuritySettings(settings: SecurityEntity) {
        viewModelScope.launch {
            val existing = repository.getSecuritySettingsDirect()
            val merged = settings.copy(
                id = 1,
                pinHash = settings.pinHash.ifBlank { existing?.pinHash ?: SeedPhraseGenerator.hashPin("1234") },
                decoyPinHash = settings.decoyPinHash.ifBlank { existing?.decoyPinHash ?: SeedPhraseGenerator.hashPin("0000") },
                recoverySeedPhrase = settings.recoverySeedPhrase.ifBlank {
                    existing?.recoverySeedPhrase?.takeIf { it.isNotBlank() } ?: SeedPhraseGenerator.generate24Words()
                }
            )
            repository.saveSecuritySettings(merged)
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            AiQuotaManager.clearByokKey()
            repository.clearAllData()
            syncScheduledReminders()
        }
    }

    companion object {
        private const val TAG = "CalyxVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
        const val LOCAL_OFFLINE_USER_ID = "local_offline_vault"

        fun create(appContext: Context, currentUserId: String): CalyxViewModel {
            val firebaseReady = currentUserId != LOCAL_OFFLINE_USER_ID &&
                runCatching { FirebaseApp.getApps(appContext.applicationContext).isNotEmpty() }.getOrDefault(false)
            val db = if (firebaseReady) {
                runCatching {
                    val databaseId = appContext.getString(R.string.firestore_database_id)
                    FirebaseFirestore.getInstance(databaseId)
                }.getOrNull()
            } else {
                null
            }
            val roomDb = CalyxDatabase.getDatabase(appContext)
            val repository = CalyxRepository(
                dao = roomDb.calyxDao(),
                symptomDao = roomDb.dailySymptomDao(),
                cycleSymptomDao = roomDb.cycleSymptomDao(),
                healthMarkerDao = roomDb.personalizedHealthMarkerDao()
            )
            val defaultTags = try {
                appContext.resources.getStringArray(R.array.default_custom_tags).toList()
            } catch (e: Exception) {
                emptyList()
            }
            return CalyxViewModel(
                repository = repository,
                usageQuotaManager = db?.let { UsageQuotaManager(it) },
                firestoreSyncService = db?.let { FirestoreSyncService(it) },
                prefs = appContext.getSharedPreferences("calyx_prefs", Context.MODE_PRIVATE),
                reminderBridge = CycleReminderBridge(appContext),
                currentUserId = currentUserId,
                defaultCustomTags = defaultTags
            )
        }
    }
}

private data class DataBundle(
    val logs: List<CycleLogEntity>,
    val symptomLogs: List<DailySymptomLogEntity>,
    val cycleSymptoms: List<CycleSymptom>,
    val periods: List<CyclePeriodEntity>,
    val healthMarkers: List<PersonalizedHealthMarkerEntity>,
    val security: SecurityEntity?
)

private data class Tuple5<A, B, C, D, E>(
    val a: A, val b: B, val c: C, val d: D, val e: E
)
