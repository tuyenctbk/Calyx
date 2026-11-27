package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.entities.SecurityEntity
import com.example.data.remote.AiModelConfig
import com.example.data.remote.AiQuotaManager
import com.example.ui.QuotaUiState
import com.example.ui.components.SeedPhraseDialog
import com.example.ui.components.UsageQuotaBanner
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.util.HapticUtil
import com.example.util.SeedPhraseGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HavenSecurityScreen(
    securitySettings: SecurityEntity?,
    userEmail: String? = null,
    quotaUiState: QuotaUiState = QuotaUiState.Loading,
    isDarkTheme: Boolean = true,
    onToggleTheme: () -> Unit = {},
    notificationsEnabled: Boolean = true,
    onToggleNotifications: () -> Unit = {},
    reminderHour24: Int = 20,
    onSetReminderHour: (Int) -> Unit = {},
    onTestNotification: () -> Unit = {},
    screenPrivacyEnabled: Boolean = true,
    onToggleScreenPrivacy: () -> Unit = {},
    onSaveSecurity: (SecurityEntity) -> Unit,
    onExportEncryptedBackup: (suspend () -> Result<String>)? = null,
    onImportEncryptedBackup: (suspend (String, String) -> Result<Int>)? = null,
    onClearAllData: () -> Unit,
    onTestDecoyMode: (() -> Unit)? = null,
    onSyncToFirestore: (() -> Unit)? = null,
    isSyncing: Boolean = false,
    syncStatusMessage: String? = null,
    onSignOut: (() -> Unit)? = null,
    onReplayOnboarding: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val primaryColor = MaterialTheme.colorScheme.primary
    val aiQuota by AiQuotaManager.quotaState.collectAsStateWithLifecycle()
    var byokKeyInput by remember { mutableStateOf("") }
    var byokStatusText by remember { mutableStateOf<String?>(null) }
    var byokStatusIsError by remember { mutableStateOf(false) }
    var isSavingByok by remember { mutableStateOf(false) }
    var isExportingBackup by remember { mutableStateOf(false) }

    var showSeedPhraseModal by remember { mutableStateOf(false) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showExportedBackupDialog by remember { mutableStateOf(false) }
    var lastExportedPayload by remember { mutableStateOf<String?>(null) }
    var showRestoreBackupDialog by remember { mutableStateOf(false) }
    var restorePayloadInput by remember { mutableStateOf("") }
    var restorePhraseInput by remember { mutableStateOf("") }
    var restoreFeedback by remember { mutableStateOf<String?>(null) }
    var isRestoring by remember { mutableStateOf(false) }

    var primaryPinInput by remember { mutableStateOf("") }
    var decoyPinInput by remember { mutableStateOf("") }
    var pinErrorText by remember { mutableStateOf<String?>(null) }
    var pinSavedStatus by remember { mutableStateOf(false) }

    var biometricEnabled by remember(securitySettings) {
        mutableStateOf(securitySettings?.biometricEnabled ?: true)
    }
    var lockTimeoutMinutes by remember(securitySettings) {
        mutableIntStateOf(securitySettings?.lockTimeoutMinutes ?: 5)
    }
    var showAdvancedDangerZone by remember { mutableStateOf(false) }
    var showDecoyInfoDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (!notificationsEnabled) onToggleNotifications()
            Toast.makeText(context, "Daily hormonal alerts enabled", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Notification permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    if (showDecoyInfoDialog) {
        AlertDialog(
            onDismissRequest = { showDecoyInfoDialog = false },
            title = { Text(stringResource(R.string.decoy_protocol_title)) },
            text = {
                Text(
                    stringResource(R.string.decoy_protocol_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showDecoyInfoDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showSeedPhraseModal && securitySettings != null) {
        SeedPhraseDialog(
            seedPhrase = securitySettings.recoverySeedPhrase.ifEmpty { SeedPhraseGenerator.generate24Words() },
            onDismiss = { showSeedPhraseModal = false }
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text(stringResource(R.string.wipe_data_title)) },
            text = { Text(stringResource(R.string.wipe_data_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        onClearAllData()
                        showClearDataDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CalyxRose)
                ) {
                    Text(stringResource(R.string.wipe_data_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showExportedBackupDialog) {
        AlertDialog(
            onDismissRequest = { showExportedBackupDialog = false },
            title = { Text(stringResource(R.string.encrypted_backup_ready_title)) },
            text = {
                Text(stringResource(R.string.encrypted_backup_ready_desc))
            },
            confirmButton = {
                Button(
                    onClick = { showExportedBackupDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Text(stringResource(R.string.done))
                }
            },
            dismissButton = {
                if (!lastExportedPayload.isNullOrBlank()) {
                    TextButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Calyx Encrypted Vault Backup")
                                putExtra(Intent.EXTRA_TEXT, lastExportedPayload)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Save Encrypted Backup"))
                            }.onFailure {
                                Toast.makeText(context, "No compatible sharing app found", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.share))
                    }
                }
            }
        )
    }

    if (showRestoreBackupDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isRestoring) {
                    showRestoreBackupDialog = false
                    restoreFeedback = null
                }
            },
            title = { Text(stringResource(R.string.restore_backup_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.restore_backup_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = restorePayloadInput,
                        onValueChange = {
                            restorePayloadInput = it
                            restoreFeedback = null
                        },
                        label = { Text(stringResource(R.string.backup_payload_label), fontSize = 11.sp) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = restorePhraseInput,
                        onValueChange = {
                            restorePhraseInput = it
                            restoreFeedback = null
                        },
                        label = { Text(stringResource(R.string.recovery_phrase_input_label), fontSize = 11.sp) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!restoreFeedback.isNullOrBlank()) {
                        Text(
                            text = restoreFeedback!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = CalyxRose
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isRestoring && restorePayloadInput.isNotBlank() && restorePhraseInput.isNotBlank(),
                    onClick = {
                        val importer = onImportEncryptedBackup ?: return@Button
                        isRestoring = true
                        restoreFeedback = null
                        scope.launch {
                            try {
                                val result = importer(restorePayloadInput, restorePhraseInput)
                                result.onSuccess { restoredCount ->
                                    showRestoreBackupDialog = false
                                    restorePayloadInput = ""
                                    restorePhraseInput = ""
                                    Toast.makeText(
                                        context,
                                        "Vault decrypted: restored $restoredCount records",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }.onFailure { err ->
                                    restoreFeedback = err.message ?: "Unable to decrypt backup with that phrase"
                                }
                            } finally {
                                isRestoring = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor)
                ) {
                    Text(if (isRestoring) "Decrypting..." else stringResource(R.string.decrypt_and_restore))
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isRestoring,
                    onClick = { showRestoreBackupDialog = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.haven_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 1.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.haven_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = primaryColor.copy(alpha = 0.15f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Shield",
                        tint = primaryColor,
                        modifier = Modifier
                            .padding(10.dp)
                            .size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 1: Quick Preferences (Theme & Notifications)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Theme Switcher Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                                    contentDescription = "Theme",
                                    tint = primaryColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isDarkTheme) stringResource(R.string.theme_dark_name) else stringResource(R.string.theme_light_name),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isDarkTheme) stringResource(R.string.theme_dark_desc) else stringResource(R.string.theme_light_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = !isDarkTheme,
                            onCheckedChange = {
                                HapticUtil.performHeartbeat(context)
                                onToggleTheme()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = primaryColor,
                                checkedTrackColor = primaryColor.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.testTag("theme_toggle_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Notifications Row with Android 13+ Runtime Permission Flow
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(CalyxSecondary.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (notificationsEnabled) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                    contentDescription = "Notification",
                                    tint = CalyxSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.daily_focus_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.daily_focus_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = notificationsEnabled,
                            onCheckedChange = { shouldEnable ->
                                HapticUtil.performHeartbeat(context)
                                if (shouldEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (!granted) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        return@Switch
                                    }
                                }
                                onToggleNotifications()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CalyxSecondary,
                                checkedTrackColor = CalyxSecondary.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.testTag("notification_toggle_switch")
                        )
                    }

                    if (notificationsEnabled) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.reminder_schedule_label),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = CalyxSecondary,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val reminderHours = listOf(8 to "8:00 AM", 12 to "12:00 PM", 20 to "8:00 PM", 21 to "9:00 PM")
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            reminderHours.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { (hour, label) ->
                                        val isSelected = reminderHour24 == hour
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) CalyxSecondary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, if (isSelected) CalyxSecondary else Color.Transparent),
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 44.dp)
                                                .clickable {
                                                    HapticUtil.performHeartbeat(context)
                                                    onSetReminderHour(hour)
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelected) CalyxSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onTestNotification()
                                    Toast.makeText(context, "Daily hormonal hint sent", Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_notification_button")
                        ) {
                            Icon(imageVector = Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.test_notification), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 2: Persisted Biometrics & Auto-Lock Settings
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Fingerprint, contentDescription = "Biometric", tint = primaryColor, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.biometric_auth),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = biometricEnabled,
                            onCheckedChange = { enabled ->
                                HapticUtil.performHeartbeat(context)
                                biometricEnabled = enabled
                                val current = securitySettings ?: SecurityEntity()
                                onSaveSecurity(current.copy(biometricEnabled = enabled))
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = primaryColor, checkedTrackColor = primaryColor.copy(alpha = 0.3f))
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(stringResource(R.string.autolock_timeout), style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = primaryColor, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))

                    val timeoutOptions = listOf(0 to "Immediate", 1 to "1 Minute", 5 to "5 Minutes")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        timeoutOptions.forEach { (minutes, label) ->
                            val isSelected = lockTimeoutMinutes == minutes
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) primaryColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (isSelected) primaryColor else Color.Transparent),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .clickable {
                                        HapticUtil.performHeartbeat(context)
                                        lockTimeoutMinutes = minutes
                                        val current = securitySettings ?: SecurityEntity()
                                        onSaveSecurity(current.copy(lockTimeoutMinutes = minutes))
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Screen Privacy Shield (FLAG_SECURE)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "Screen Privacy",
                                tint = CalyxSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.screen_privacy_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.screen_privacy_desc),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Switch(
                            checked = screenPrivacyEnabled,
                            onCheckedChange = {
                                HapticUtil.performHeartbeat(context)
                                onToggleScreenPrivacy()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CalyxSecondary,
                                checkedTrackColor = CalyxSecondary.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.testTag("screen_privacy_switch")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 3: Masked & Validated PIN & Decoy Vault Mode
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = "Decoy Mode",
                                tint = CalyxSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Decoy Vault & Dual PIN Protocol",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        IconButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                showDecoyInfoDialog = true
                            },
                            modifier = Modifier.testTag("decoy_info_hint_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = stringResource(R.string.info_hint),
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = primaryPinInput,
                            onValueChange = { input ->
                                primaryPinInput = input.filter { it.isDigit() }.take(4)
                                pinErrorText = null
                                pinSavedStatus = false
                            },
                            label = { Text(stringResource(R.string.primary_pin), fontSize = 11.sp) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("primary_pin_field")
                        )

                        OutlinedTextField(
                            value = decoyPinInput,
                            onValueChange = { input ->
                                decoyPinInput = input.filter { it.isDigit() }.take(4)
                                pinErrorText = null
                                pinSavedStatus = false
                            },
                            label = { Text(stringResource(R.string.decoy_pin), fontSize = 11.sp) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("decoy_pin_field")
                        )
                    }

                    if (pinErrorText != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = pinErrorText ?: "",
                            style = MaterialTheme.typography.labelSmall,
                            color = CalyxRose
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val pinLengthErr = stringResource(R.string.haven_pin_length_error)
                        val pinMatchErr = stringResource(R.string.haven_pin_match_error)
                        val pinSavedMsg = stringResource(R.string.haven_pin_save_success)
                        Button(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                if (primaryPinInput.isEmpty() && decoyPinInput.isEmpty()) {
                                    pinErrorText = pinLengthErr
                                    return@Button
                                }
                                if ((primaryPinInput.isNotEmpty() && primaryPinInput.length != 4) ||
                                    (decoyPinInput.isNotEmpty() && decoyPinInput.length != 4)
                                ) {
                                    pinErrorText = pinLengthErr
                                    return@Button
                                }
                                if (primaryPinInput.isNotEmpty() && primaryPinInput == decoyPinInput) {
                                    pinErrorText = pinMatchErr
                                    return@Button
                                }

                                val current = securitySettings ?: SecurityEntity()
                                val newPrimaryHash = if (primaryPinInput.length == 4) {
                                    SeedPhraseGenerator.hashPin(primaryPinInput)
                                } else current.pinHash

                                val newDecoyHash = if (decoyPinInput.length == 4) {
                                    SeedPhraseGenerator.hashPin(decoyPinInput)
                                } else current.decoyPinHash

                                if (newPrimaryHash == newDecoyHash) {
                                    pinErrorText = pinMatchErr
                                    return@Button
                                }

                                onSaveSecurity(
                                    current.copy(
                                        pinHash = newPrimaryHash,
                                        decoyPinHash = newDecoyHash,
                                        biometricEnabled = biometricEnabled,
                                        lockTimeoutMinutes = lockTimeoutMinutes,
                                        isSetupCompleted = true
                                    )
                                )
                                primaryPinInput = ""
                                decoyPinInput = ""
                                pinErrorText = null
                                pinSavedStatus = true
                                Toast.makeText(context, pinSavedMsg, Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CalyxSecondary),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("save_pins_button")
                        ) {
                            Icon(
                                imageVector = if (pinSavedStatus) Icons.Default.Check else Icons.Default.Lock,
                                contentDescription = "Save PINs",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (pinSavedStatus) stringResource(R.string.checkin_saved) else stringResource(R.string.save_pins),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (onTestDecoyMode != null) {
                            OutlinedButton(
                                onClick = {
                                    HapticUtil.performHeartbeat(context)
                                    onTestDecoyMode()
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("test_decoy_button")
                            ) {
                                Icon(imageVector = Icons.Default.PlayArrow, contentDescription = "Test Decoy", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.test_decoy),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 4: Recovery Key Vault & Encrypted Backup
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                showSeedPhraseModal = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("view_seed_phrase_button")
                        ) {
                            Icon(imageVector = Icons.Default.Key, contentDescription = "View Key", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.recovery_vault_title),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            enabled = !isExportingBackup,
                            onClick = {
                                if (!isExportingBackup) {
                                    HapticUtil.performHeartbeat(context)
                                    scope.launch {
                                        isExportingBackup = true
                                        try {
                                            val result = onExportEncryptedBackup?.invoke()
                                            result?.onSuccess { encryptedPayload ->
                                                lastExportedPayload = encryptedPayload
                                                clipboardManager.setText(AnnotatedString(encryptedPayload))
                                                showExportedBackupDialog = true
                                            }?.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "Unable to encrypt backup",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        } finally {
                                            isExportingBackup = false
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("export_backup_button")
                        ) {
                            Icon(imageVector = Icons.Default.Upload, contentDescription = "Export", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.export_backup),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (onImportEncryptedBackup != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                restoreFeedback = null
                                showRestoreBackupDialog = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("restore_backup_button")
                        ) {
                            Icon(imageVector = Icons.Default.Download, contentDescription = "Restore", tint = CalyxSecondary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.restore_backup),
                                style = MaterialTheme.typography.labelMedium,
                                color = CalyxSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (onSyncToFirestore != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                HapticUtil.performHeartbeat(context)
                                onSyncToFirestore()
                            },
                            enabled = !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("firestore_sync_button")
                        ) {
                            Icon(imageVector = Icons.Default.CloudSync, contentDescription = "Sync", tint = primaryColor, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isSyncing) "Syncing..." else stringResource(R.string.sync_cloud_vault),
                                style = MaterialTheme.typography.labelMedium,
                                color = primaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (!syncStatusMessage.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = syncStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 4B: Zero-Cost Smart AI Engine, Eco Lite & BYOK Key Vault
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "BYOK AI Engine",
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.haven_ai_byok_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = when {
                                        aiQuota.hasByokKey -> stringResource(R.string.haven_byok_active_desc)
                                        aiQuota.hasBundledKey -> "${aiQuota.remainingCredits}/${aiQuota.effectiveDailyLimit} • ${stringResource(R.string.haven_byok_free_desc)}"
                                        else -> stringResource(R.string.haven_byok_local_desc)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (aiQuota.hasByokKey) CalyxSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    UsageQuotaBanner(
                        quotaUiState = quotaUiState,
                        onEnableEcoLite = { AiQuotaManager.setEcoLiteMode(true) }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Eco Lite Mode Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Eco Lite Mode (${AiModelConfig.ECONOMY_LITE_MODEL})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Faster, lighter cloud model with automatic 429 fallback to local engine.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = aiQuota.ecoLiteMode,
                            onCheckedChange = { enabled ->
                                HapticUtil.performHeartbeat(context)
                                AiQuotaManager.setEcoLiteMode(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CalyxSecondary,
                                checkedTrackColor = CalyxSecondary.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.testTag("haven_eco_lite_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = byokKeyInput,
                        onValueChange = {
                            byokKeyInput = it.trim()
                            byokStatusText = null
                        },
                        label = { Text(stringResource(R.string.haven_byok_input_label), fontSize = 11.sp) },
                        placeholder = { Text(stringResource(R.string.haven_byok_input_placeholder), fontSize = 11.sp) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("byok_api_key_field")
                    )

                    if (!byokStatusText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = byokStatusText!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (byokStatusIsError) CalyxRose else CalyxSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val byokSavedMsg = stringResource(R.string.haven_byok_saved_msg)
                    val byokInvalidMsg = stringResource(R.string.haven_byok_invalid_msg)
                    val byokRemovedMsg = stringResource(R.string.haven_byok_removed_msg)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (!isSavingByok) {
                                    HapticUtil.performHeartbeat(context)
                                    val rawKey = byokKeyInput
                                    scope.launch {
                                        isSavingByok = true
                                        try {
                                            val ok = withContext(Dispatchers.Default) {
                                                AiQuotaManager.saveByokKey(rawKey)
                                            }
                                            if (ok) {
                                                byokKeyInput = ""
                                                byokStatusIsError = false
                                                byokStatusText = byokSavedMsg
                                            } else {
                                                byokStatusIsError = true
                                                byokStatusText = byokInvalidMsg
                                            }
                                        } finally {
                                            isSavingByok = false
                                        }
                                    }
                                }
                            },
                            enabled = !isSavingByok && byokKeyInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("save_byok_key_button")
                        ) {
                            Text(
                                text = stringResource(R.string.haven_byok_save_btn),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (aiQuota.hasByokKey) {
                            OutlinedButton(
                                onClick = {
                                    HapticUtil.performHeartbeat(context)
                                    AiQuotaManager.clearByokKey()
                                    byokStatusIsError = false
                                    byokStatusText = byokRemovedMsg
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("clear_byok_key_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.haven_byok_remove_btn),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CalyxRose,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    val isCloudSignedIn = !userEmail.isNullOrBlank() || onSignOut != null
                    val syncStatusLabel = when (quotaUiState) {
                        is QuotaUiState.Loading -> if (isCloudSignedIn) "Firestore Quota Stream: Connecting..." else "Local Quota Ledger: Initializing..."
                        is QuotaUiState.Success -> if (isCloudSignedIn) {
                            "Firestore Quota Live • Tier: ${quotaUiState.snapshot.activeTier.name}"
                        } else {
                            "Local Zero-Knowledge Quota • Tier: ${quotaUiState.snapshot.activeTier.name}"
                        }
                        is QuotaUiState.Error -> "Quota Stream Offline Mirror (${quotaUiState.message})"
                    }
                    Text(
                        text = syncStatusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!userEmail.isNullOrBlank() || onSignOut != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = userEmail ?: stringResource(R.string.google_account_active),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (onSignOut != null) {
                                TextButton(
                                    onClick = {
                                        HapticUtil.performHeartbeat(context)
                                        onSignOut()
                                    },
                                    modifier = Modifier.testTag("google_sign_out_button")
                                ) {
                                    Text(stringResource(R.string.google_sign_out), color = CalyxRose, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Onboarding & Setup Guide
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        HapticUtil.performHeartbeat(context)
                        onReplayOnboarding()
                    }
                    .testTag("replay_onboarding_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(primaryColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column {
                            Text(
                                text = stringResource(R.string.onboarding_guide_btn),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.onboarding_guide_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Replay",
                        tint = primaryColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 5: Advanced & Danger Zone
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        HapticUtil.performHeartbeat(context)
                        showAdvancedDangerZone = !showAdvancedDangerZone
                    }
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(imageVector = Icons.Default.Warning, contentDescription = "Advanced", tint = CalyxRose, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.advanced_danger_zone),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = CalyxRose,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = if (showAdvancedDangerZone) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(visible = showAdvancedDangerZone) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            Text(
                                text = stringResource(R.string.advanced_danger_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    HapticUtil.performHeartbeat(context)
                                    showClearDataDialog = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = CalyxRose),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wipe_data_button")
                            ) {
                                Text(text = stringResource(R.string.erase_data))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
