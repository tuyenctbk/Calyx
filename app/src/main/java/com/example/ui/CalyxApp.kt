package com.example.ui

import android.app.Activity
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.local.entities.CyclePhase
import com.example.util.BiometricAuthHelper
import com.example.util.CycleCalculator
import com.example.ui.components.CalyxSplashOverlay
import com.example.ui.components.CycleCalendarSheet
import com.example.ui.components.PeriodLoggingDialog
import com.example.ui.components.PinEntryOverlay
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ClinicalReportScreen
import com.example.ui.screens.CycleSymptomInputScreen
import com.example.ui.screens.DecoyWeatherScreen
import com.example.ui.screens.DetectiveScreen
import com.example.ui.screens.HavenSecurityScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LogSymptomScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.authStateFlow
import com.example.ui.screens.isFirebaseConfigured
import com.example.ui.screens.signOutFromGoogle
import com.example.ui.theme.CalyxTheme
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CalyxApp() {
    val context = LocalContext.current
    var showSplash by rememberSaveable { mutableStateOf(true) }
    var continueOffline by rememberSaveable { mutableStateOf(false) }

    val firebaseAvailable = remember(context) { isFirebaseConfigured(context) }
    val auth = remember(firebaseAvailable) {
        if (firebaseAvailable) runCatching { Firebase.auth }.getOrNull() else null
    }
    val authFlow = remember(auth) { auth?.authStateFlow() ?: flowOf<FirebaseUser?>(null) }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val user = currentUser

    CalyxTheme(darkTheme = true) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (auth != null && user == null && !continueOffline) {
                AuthScreen(
                    onAuthSuccess = {},
                    onContinueOffline = { continueOffline = true }
                )
            } else {
                val uid = user?.uid ?: CalyxViewModel.LOCAL_OFFLINE_USER_ID
                val isCloudAuthenticated = user != null
                key(uid) {
                    val viewModel: CalyxViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY]) {
                                    "APPLICATION_KEY missing from CreationExtras"
                                }
                                CalyxViewModel.create(app, uid)
                            }
                        }
                    )
                    CalyxAuthenticatedContent(
                        viewModel = viewModel,
                        userEmail = user?.email,
                        isCloudAuthenticated = isCloudAuthenticated,
                        showSplash = showSplash,
                        onSignedOutToOffline = { continueOffline = false }
                    )
                }
            }

            // Branded botanical splash overlay on cold start
            AnimatedVisibility(
                visible = showSplash,
                exit = fadeOut(animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing))
            ) {
                CalyxSplashOverlay(onFinished = { showSplash = false })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalyxAuthenticatedContent(
    viewModel: CalyxViewModel,
    userEmail: String?,
    isCloudAuthenticated: Boolean,
    showSplash: Boolean,
    onSignedOutToOffline: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val quotaUiState by viewModel.quotaUiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Enforce Auto-Lock Timeout across background/foreground transitions
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Apply FLAG_SECURE screenshot & recents-tray privacy shield when enabled
    DisposableEffect(context, uiState.screenPrivacyEnabled, uiState.isDecoyModeActive) {
        val window = (context as? Activity)?.window
        val shouldProtect = uiState.screenPrivacyEnabled && !uiState.isDecoyModeActive
        if (window != null) {
            if (shouldProtect) {
                window.setFlags(
                    WindowManager.LayoutParams.FLAG_SECURE,
                    WindowManager.LayoutParams.FLAG_SECURE
                )
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        onDispose { }
    }

    // Keep local daily & pre-period reminders synchronized with cycle forecast
    LaunchedEffect(uiState.notificationsEnabled, uiState.cycleSnapshot, uiState.reminderHour24) {
        viewModel.syncScheduledReminders()
    }

    val currentPhase = uiState.cycleSnapshot.currentPhase
    val todayDateStr = remember(uiState.showLogSheet, uiState.showCalendarSheet, uiState.logs.size) {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    val targetLogDate = uiState.editingLogDate ?: todayDateStr
    val targetExistingLog = remember(uiState.logs, targetLogDate) {
        uiState.logs.find { it.date == targetLogDate }
    }
    val targetExistingMucus = remember(uiState.symptomLogs, targetLogDate) {
        uiState.symptomLogs.find { it.date == targetLogDate }?.cervicalMucus.orEmpty()
    }
    val targetDatePhase = remember(uiState.periods, targetLogDate, uiState.cycleSnapshot) {
        CycleCalculator.cycleDayAndPhaseForDate(
            dateIso = targetLogDate,
            periods = uiState.periods,
            fallbackSnapshot = uiState.cycleSnapshot
        ).second
    }

    val phaseAmbientColor by animateColorAsState(
        targetValue = when (currentPhase) {
            CyclePhase.MENSTRUAL -> PhaseMenstrualColor.copy(alpha = 0.08f)
            CyclePhase.FOLLICULAR -> PhaseFollicularColor.copy(alpha = 0.07f)
            CyclePhase.OVULATORY -> PhaseOvulatoryColor.copy(alpha = 0.09f)
            CyclePhase.LUTEAL -> PhaseLutealColor.copy(alpha = 0.08f)
        },
        animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing),
        label = "phase_ambient_aura"
    )

    // System back returns from secondary tabs to Home (Blueprint)
    BackHandler(
        enabled = !showSplash &&
            !uiState.isOnboardingActive &&
            !uiState.isDecoyModeActive &&
            !uiState.isLocked &&
            !uiState.showLogSheet &&
            !uiState.showCycleSymptomScreen &&
            !uiState.showCalendarSheet &&
            !uiState.showPeriodDialog &&
            uiState.activeTab != CalyxTab.BLUEPRINT
    ) {
        viewModel.setTab(CalyxTab.BLUEPRINT)
    }

    CalyxTheme(darkTheme = uiState.isDarkTheme) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (uiState.isOnboardingActive) {
                OnboardingScreen(
                    onComplete = { viewModel.completeOnboarding() },
                    onApplyBaseline = { viewModel.applyInitialBaseline() }
                )
            } else if (uiState.isDecoyModeActive) {
                DecoyWeatherScreen(onExitDecoyMode = { viewModel.exitDecoyMode() })
            } else {
                val primaryColor = MaterialTheme.colorScheme.primary
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    phaseAmbientColor,
                                    MaterialTheme.colorScheme.background,
                                    MaterialTheme.colorScheme.background
                                )
                            )
                        )
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        containerColor = Color.Transparent,
                        bottomBar = {
                            if (!uiState.isLocked) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    CalyxTab.entries.forEach { tab ->
                                        val isSelected = uiState.activeTab == tab
                                        val icon = when (tab) {
                                            CalyxTab.BLUEPRINT -> Icons.Default.Spa
                                            CalyxTab.DETECTIVE -> Icons.Default.AutoAwesome
                                            CalyxTab.CLINICAL -> Icons.Default.Description
                                            CalyxTab.HAVEN -> Icons.Default.Shield
                                        }

                                        NavigationBarItem(
                                            selected = isSelected,
                                            onClick = { viewModel.setTab(tab) },
                                            icon = { Icon(imageVector = icon, contentDescription = stringResource(tab.titleResId)) },
                                            label = {
                                                Text(
                                                    text = stringResource(tab.titleResId),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                                selectedTextColor = primaryColor,
                                                indicatorColor = primaryColor,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                            ),
                                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            AnimatedContent(
                                targetState = uiState.activeTab,
                                transitionSpec = {
                                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                    (slideInHorizontally(
                                        initialOffsetX = { it / 6 * direction },
                                        animationSpec = tween(320, easing = FastOutSlowInEasing)
                                    ) + fadeIn(animationSpec = tween(320)))
                                        .togetherWith(
                                            slideOutHorizontally(
                                                targetOffsetX = { -it / 6 * direction },
                                                animationSpec = tween(280, easing = FastOutSlowInEasing)
                                            ) + fadeOut(animationSpec = tween(280))
                                        )
                                },
                                label = "tab_screen_transition"
                            ) { tab ->
                                when (tab) {
                                    CalyxTab.BLUEPRINT -> HomeScreen(
                                        logs = uiState.logs,
                                        periods = uiState.periods,
                                        cycleSymptoms = uiState.cycleSymptoms,
                                        cycleSnapshot = uiState.cycleSnapshot,
                                        cyclePrediction = uiState.cyclePrediction,
                                        onSaveLog = { viewModel.saveLog(it) },
                                        onOpenLog = { viewModel.openLogForDate(null) },
                                        onOpenCycleSymptomInput = { viewModel.openCycleSymptomInput(null) },
                                        onOpenCalendar = { viewModel.setShowCalendarSheet(true) },
                                        onOpenPeriodLogger = { viewModel.setShowPeriodDialog(true) },
                                        onEmergencyLock = { viewModel.lockApp() },
                                        onTriggerNotification = { phase, day -> viewModel.sendDailyHormonalNotification(phase, day) }
                                    )
                                    CalyxTab.DETECTIVE -> DetectiveScreen(
                                        logs = uiState.logs,
                                        periods = uiState.periods,
                                        cycleSymptoms = uiState.cycleSymptoms,
                                        cycleSnapshot = uiState.cycleSnapshot,
                                        cyclePrediction = uiState.cyclePrediction,
                                        quotaUiState = quotaUiState,
                                        onOpenCycleSymptomInput = { viewModel.openCycleSymptomInput(null) },
                                        onOpenByokSettings = { viewModel.setTab(CalyxTab.HAVEN) }
                                    )
                                    CalyxTab.CLINICAL -> ClinicalReportScreen(
                                        logs = uiState.logs,
                                        periods = uiState.periods,
                                        cycleSnapshot = uiState.cycleSnapshot
                                    )
                                    CalyxTab.HAVEN -> HavenSecurityScreen(
                                        securitySettings = uiState.securitySettings,
                                        userEmail = userEmail,
                                        quotaUiState = quotaUiState,
                                        isDarkTheme = uiState.isDarkTheme,
                                        onToggleTheme = { viewModel.toggleTheme() },
                                        notificationsEnabled = uiState.notificationsEnabled,
                                        onToggleNotifications = { viewModel.toggleNotifications() },
                                        reminderHour24 = uiState.reminderHour24,
                                        onSetReminderHour = { viewModel.setReminderHour(it) },
                                        onTestNotification = { viewModel.sendDailyHormonalNotification() },
                                        screenPrivacyEnabled = uiState.screenPrivacyEnabled,
                                        onToggleScreenPrivacy = { viewModel.toggleScreenPrivacy() },
                                        onSaveSecurity = { viewModel.saveSecuritySettings(it) },
                                        onExportEncryptedBackup = { viewModel.exportEncryptedBackup() },
                                        onImportEncryptedBackup = { payload, phrase ->
                                            viewModel.importEncryptedBackup(payload, phrase)
                                        },
                                        onClearAllData = { viewModel.clearAllData() },
                                        onTestDecoyMode = { viewModel.activateDecoyMode() },
                                        onSyncToFirestore = if (isCloudAuthenticated) {
                                            { viewModel.syncToFirestore(context) }
                                        } else null,
                                        isSyncing = uiState.isSyncing,
                                        syncStatusMessage = uiState.syncStatusMessage,
                                        onSignOut = if (isCloudAuthenticated) {
                                            {
                                                viewModel.prepareForSignOut()
                                                signOutFromGoogle(credentialManager, scope) {
                                                    onSignedOutToOffline()
                                                }
                                            }
                                        } else null,
                                        onReplayOnboarding = { viewModel.showOnboarding() }
                                    )
                                }
                            }
                        }
                    }

                    // PIN Lock Overlay Screen
                    AnimatedVisibility(
                        visible = uiState.isLocked,
                        enter = fadeIn(animationSpec = tween(200)),
                        exit = fadeOut(animationSpec = tween(200))
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            PinEntryOverlay(
                                onPinEntered = { viewModel.verifyPin(it) },
                                onBiometricUnlock = {
                                    BiometricAuthHelper.authenticate(
                                        context = context,
                                        title = context.getString(R.string.pin_lock_title),
                                        subtitle = context.getString(R.string.pin_biometric_unlock),
                                        negativeButtonText = context.getString(R.string.cancel),
                                        onAuthenticated = { viewModel.unlockWithBiometrics() },
                                        onFailure = { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                },
                                biometricEnabled = uiState.securitySettings?.biometricEnabled ?: true
                            )
                        }
                    }

                    // Interactive Monthly Cycle Calendar Sheet
                    if (uiState.showCalendarSheet) {
                        ModalBottomSheet(
                            onDismissRequest = { viewModel.setShowCalendarSheet(false) },
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            CycleCalendarSheet(
                                logs = uiState.logs,
                                cycleSymptoms = uiState.cycleSymptoms,
                                periods = uiState.periods,
                                cycleSnapshot = uiState.cycleSnapshot,
                                onEditDate = { dateIso -> viewModel.openCycleSymptomInput(dateIso) },
                                onOpenPeriodLogger = {
                                    viewModel.setShowCalendarSheet(false)
                                    viewModel.setShowPeriodDialog(true)
                                }
                            )
                        }
                    }

                    // Modern Dedicated Daily Cycle Symptom Input Screen (CycleSymptom Room Entity)
                    AnimatedVisibility(
                        visible = uiState.showCycleSymptomScreen,
                        enter = slideInVertically(
                            initialOffsetY = { it / 2 },
                            animationSpec = tween(300, easing = FastOutSlowInEasing)
                        ) + fadeIn(animationSpec = tween(260)),
                        exit = slideOutVertically(
                            targetOffsetY = { it / 2 },
                            animationSpec = tween(240, easing = FastOutSlowInEasing)
                        ) + fadeOut(animationSpec = tween(220))
                    ) {
                        CycleSymptomInputScreen(
                            initialDate = uiState.editingLogDate,
                            existingSymptoms = uiState.cycleSymptoms,
                            currentPhase = targetDatePhase,
                            customTags = uiState.customTags,
                            onAddCustomTag = { viewModel.addCustomTag(it) },
                            onSaveSymptom = { symptom -> viewModel.saveCycleSymptom(symptom) },
                            onOpenFullBiomarkerLog = { dateIso -> viewModel.openLogForDate(dateIso) },
                            onClose = { viewModel.closeCycleSymptomInput() }
                        )
                    }

                    // Daily / Retrospective Full Biomarker Logger Bottom Sheet
                    if (uiState.showLogSheet) {
                        ModalBottomSheet(
                            onDismissRequest = { viewModel.setShowLogSheet(false) },
                            containerColor = MaterialTheme.colorScheme.background
                        ) {
                            LogSymptomScreen(
                                targetDate = targetLogDate,
                                existingLog = targetExistingLog,
                                existingMucus = targetExistingMucus,
                                defaultPhase = targetDatePhase,
                                customTags = uiState.customTags,
                                onAddCustomTag = { viewModel.addCustomTag(it) },
                                onRemoveCustomTag = { viewModel.removeCustomTag(it) },
                                onSaveLog = { log, mucus, tagsCsv ->
                                    viewModel.saveLog(log, cervicalMucus = mucus, customTags = tagsCsv)
                                },
                                onClose = { viewModel.setShowLogSheet(false) }
                            )
                        }
                    }

                    // Period & Cycle Intervals Logging Dialog
                    if (uiState.showPeriodDialog) {
                        PeriodLoggingDialog(
                            periods = uiState.periods,
                            onDismiss = { viewModel.setShowPeriodDialog(false) },
                            onSavePeriod = {
                                viewModel.savePeriod(it)
                                viewModel.setShowPeriodDialog(false)
                            },
                            onDeletePeriod = { viewModel.deletePeriod(it) }
                        )
                    }
                }
            }
        }
    }
}
