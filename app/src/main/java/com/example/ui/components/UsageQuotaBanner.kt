package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AiQuotaManager
import com.example.data.remote.AiQuotaSnapshot
import com.example.data.remote.AiTier
import com.example.data.remote.UsageQuotaManager
import com.example.ui.QuotaUiState
import com.example.ui.theme.CalyxQuotaAmberDark
import com.example.ui.theme.CalyxQuotaAmberLight
import com.example.ui.theme.CalyxQuotaBlueDark
import com.example.ui.theme.CalyxQuotaBlueLight
import com.example.ui.theme.LocalIsDarkTheme
import com.example.util.HapticUtil
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine

enum class QuotaBannerTone {
    BLUE,
    AMBER
}

data class QuotaBannerModel(
    val tone: QuotaBannerTone,
    val title: String,
    val subtitle: String,
    val badgeLabel: String,
    val showQuickEcoLiteAction: Boolean
)

/**
 * Pure presentation mapper for [UsageQuotaBanner]:
 * - AMBER: >= 80% soft-nudge, Eco Lite conservation tier, or 0 cloud credits left.
 * - BLUE: Healthy Standard cloud quota, BYOK unlimited pass-through, or always-free Local AI.
 */
fun resolveQuotaBannerModel(
    snapshot: AiQuotaSnapshot,
    resetCountdown: String = AiQuotaManager.timeUntilMidnightResetFormatted()
): QuotaBannerModel {
    if (snapshot.hasByokKey) {
        val tierTag = if (snapshot.ecoLiteMode) "BYOK • Lite" else "BYOK"
        return QuotaBannerModel(
            tone = QuotaBannerTone.BLUE,
            title = if (snapshot.ecoLiteMode) "BYOK Eco Lite • Unlimited" else "BYOK Direct • Unlimited",
            subtitle = "Personal Gemini key active • 0 shared quota used",
            badgeLabel = tierTag,
            showQuickEcoLiteAction = false
        )
    }

    if (!snapshot.hasBundledKey) {
        return QuotaBannerModel(
            tone = QuotaBannerTone.BLUE,
            title = "Local Clinical AI • Always Free",
            subtitle = "On-device deterministic engine • 0 cloud tokens",
            badgeLabel = "Local AI",
            showQuickEcoLiteAction = false
        )
    }

    if (snapshot.isQuotaExhausted || snapshot.activeTier == AiTier.LOCAL_FALLBACK) {
        return QuotaBannerModel(
            tone = QuotaBannerTone.AMBER,
            title = "0 of ${snapshot.effectiveDailyLimit} AI credits left today",
            subtitle = "Local AI fallback active • Resets in $resetCountdown",
            badgeLabel = "Local",
            showQuickEcoLiteAction = false
        )
    }

    if (snapshot.isSoftNudgeActive) {
        return QuotaBannerModel(
            tone = QuotaBannerTone.AMBER,
            title = "${snapshot.remainingCredits} of ${snapshot.effectiveDailyLimit} AI credits left (${snapshot.usagePercent}%)",
            subtitle = if (snapshot.ecoLiteMode) {
                "Eco Lite active • Resets in $resetCountdown"
            } else {
                "Near daily cap • Resets in $resetCountdown"
            },
            badgeLabel = if (snapshot.ecoLiteMode) "Eco Lite" else "${snapshot.remainingCredits} left",
            showQuickEcoLiteAction = !snapshot.ecoLiteMode
        )
    }

    if (snapshot.ecoLiteMode || snapshot.activeTier == AiTier.ECO_LITE) {
        return QuotaBannerModel(
            tone = QuotaBannerTone.AMBER,
            title = "${snapshot.remainingCredits}/${snapshot.effectiveDailyLimit} AI credits left",
            subtitle = "Eco Lite mode • Resets in $resetCountdown",
            badgeLabel = "Eco Lite",
            showQuickEcoLiteAction = false
        )
    }

    return QuotaBannerModel(
        tone = QuotaBannerTone.BLUE,
        title = "${snapshot.remainingCredits}/${snapshot.effectiveDailyLimit} AI credits left",
        subtitle = "Standard cloud AI • Resets in $resetCountdown",
        badgeLabel = "Standard",
        showQuickEcoLiteAction = false
    )
}

/**
 * Reusable non-blocking pill UI that observes [UsageQuotaManager] (via Firestore real-time Flow
 * merged with the local [AiQuotaManager] mirror, or a supplied [QuotaUiState]) and displays an
 * amber or blue status pill showing remaining AI quota.
 */
@Composable
fun UsageQuotaBanner(
    modifier: Modifier = Modifier,
    usageQuotaManager: UsageQuotaManager? = null,
    userId: String? = null,
    quotaUiState: QuotaUiState? = null,
    showActionChip: Boolean = true,
    onEnableEcoLite: (() -> Unit)? = { AiQuotaManager.setEcoLiteMode(true) },
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val isDark = LocalIsDarkTheme.current
    val localMirror by AiQuotaManager.quotaState.collectAsStateWithLifecycle()

    val resolvedUid = remember(userId, isInspection) {
        userId ?: if (isInspection) null else runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
    }
    val resolvedManager = remember(usageQuotaManager, context, resolvedUid, isInspection) {
        when {
            quotaUiState != null -> null
            usageQuotaManager != null -> usageQuotaManager
            isInspection || resolvedUid.isNullOrBlank() -> null
            else -> runCatching { UsageQuotaManager(context) }.getOrNull()
        }
    }

    val observedSnapshot: AiQuotaSnapshot = if (quotaUiState != null) {
        when (quotaUiState) {
            is QuotaUiState.Success -> quotaUiState.snapshot.copy(
                hasByokKey = localMirror.hasByokKey,
                hasBundledKey = localMirror.hasBundledKey
            )
            is QuotaUiState.Loading, is QuotaUiState.Error -> localMirror
        }
    } else if (resolvedManager != null && !resolvedUid.isNullOrBlank()) {
        val mergedFlow = remember(resolvedManager, resolvedUid) {
            combine(
                resolvedManager.observeDailyQuota(resolvedUid)
                    .catch { emit(AiQuotaManager.quotaState.value) },
                AiQuotaManager.quotaState
            ) { remote, local ->
                remote.copy(
                    hasByokKey = local.hasByokKey,
                    hasBundledKey = local.hasBundledKey
                )
            }
        }
        val state by mergedFlow.collectAsStateWithLifecycle(initialValue = localMirror)
        state
    } else {
        localMirror
    }

    val resetCountdown = remember(observedSnapshot.totalUsedToday, observedSnapshot.dateIso) {
        AiQuotaManager.timeUntilMidnightResetFormatted()
    }
    val model = remember(observedSnapshot, resetCountdown) {
        resolveQuotaBannerModel(observedSnapshot, resetCountdown)
    }

    val targetAccent = when (model.tone) {
        QuotaBannerTone.BLUE -> if (isDark) CalyxQuotaBlueDark else CalyxQuotaBlueLight
        QuotaBannerTone.AMBER -> if (isDark) CalyxQuotaAmberDark else CalyxQuotaAmberLight
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 280),
        label = "quota_banner_accent"
    )

    val statusIcon = when {
        model.tone == QuotaBannerTone.AMBER && observedSnapshot.isQuotaExhausted -> Icons.Default.Schedule
        model.tone == QuotaBannerTone.AMBER -> Icons.Default.Bolt
        !observedSnapshot.hasAnyCloudKey -> Icons.Default.Shield
        else -> Icons.Default.AutoAwesome
    }

    val containerAlpha = if (isDark) 0.14f else 0.10f
    val borderAlpha = if (isDark) 0.42f else 0.34f
    val pillBrush = Brush.horizontalGradient(
        colors = listOf(
            accentColor.copy(alpha = containerAlpha + 0.04f),
            accentColor.copy(alpha = containerAlpha * 0.72f)
        )
    )

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = borderAlpha)),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        HapticUtil.performHeartbeat(context)
                        onClick()
                    }
                } else {
                    Modifier
                }
            )
            .semantics(mergeDescendants = true) {
                contentDescription = "${model.title}. ${model.subtitle}"
            }
            .testTag("usage_quota_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(pillBrush)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = model.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (showActionChip && model.showQuickEcoLiteAction && onEnableEcoLite != null) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable {
                            HapticUtil.performHeartbeat(context)
                            onEnableEcoLite()
                        }
                        .testTag("usage_quota_banner_eco_action")
                ) {
                    Text(
                        text = "Eco Lite",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(2.dp))
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = model.badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}
