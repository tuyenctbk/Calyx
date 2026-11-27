package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.AiModelConfig
import com.example.data.remote.AiQuotaManager
import com.example.data.remote.AiQuotaSnapshot
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.HapticUtil

/**
 * Stage 1 Proactive Soft-Nudge Banner shown at >= 80% daily free-tier usage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSoftNudgeBanner(
    quota: AiQuotaSnapshot,
    onEnableEcoLite: () -> Unit,
    onOpenRecoverySheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!quota.isSoftNudgeActive && !quota.isQuotaExhausted) return
    val context = LocalContext.current
    val resetText = remember(quota.totalUsedToday) { AiQuotaManager.timeUntilMidnightResetFormatted() }
    val bannerColor = if (quota.isQuotaExhausted) CalyxRose else PhaseOvulatoryColor

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = bannerColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                HapticUtil.performHeartbeat(context)
                onOpenRecoverySheet()
            }
            .testTag("ai_soft_nudge_banner")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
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
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = bannerColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (quota.isQuotaExhausted) {
                            "Free cloud allowance reached • Local AI active • Resets in $resetText"
                        } else {
                            "Used ${quota.usagePercent}% of today's cloud AI (${quota.remainingCredits} left • Resets in $resetText)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!quota.ecoLiteMode || quota.isQuotaExhausted) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!quota.ecoLiteMode) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = bannerColor.copy(alpha = 0.22f),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clickable {
                                    HapticUtil.performHeartbeat(context)
                                    onEnableEcoLite()
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 36.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Switch to Eco Lite",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = bannerColor,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                onOpenRecoverySheet()
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (!quota.graceClaimedToday) "Claim +3 Grace / BYOK" else "Quota & BYOK Options",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Stage 2 Smart Quota Recovery & AI Tier Transparency Sheet:
 * Shows Today's Value Receipt, +3 Grace Credits claim, Eco Lite toggle,
 * Local Zero-Cost Reflex Engine status, BYOK pass-through info, and midnight reset countdown.
 */
@Composable
fun AiQuotaRecoverySheetContent(
    quota: AiQuotaSnapshot,
    onClaimGraceCredits: () -> Unit,
    onToggleEcoLite: (Boolean) -> Unit,
    onOpenByokSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val resetCountdown = remember(quota.totalUsedToday) {
        AiQuotaManager.timeUntilMidnightResetFormatted()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(primaryColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = primaryColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = "SMART AI ENGINE & QUOTA",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = when {
                        quota.hasByokKey -> "BYOK Pass-Through Active (Unlimited Direct)"
                        quota.hasBundledKey -> "${quota.remainingCredits} of ${quota.effectiveDailyLimit} free cloud checks left"
                        else -> "100% Local Zero-Cost Clinical Engine Active"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Personal Value Receipt
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "TODAY'S AI VALUE RECEIPT",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = CalyxSecondary,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${quota.diagnosticUsed} diagnostics • ${quota.consultationUsed} consultations • ${quota.insightUsed} phase briefs",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Free daily allowance resets automatically in $resetCountdown (midnight)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Option 1: Claim One-Time Daily Grace Credits
        if (!quota.hasByokKey && quota.hasBundledKey) {
            Button(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    onClaimGraceCredits()
                },
                enabled = !quota.graceClaimedToday,
                colors = ButtonDefaults.buttonColors(containerColor = CalyxSecondary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("claim_grace_credits_button")
            ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (quota.graceClaimedToday) {
                        "+${AiModelConfig.DAILY_GRACE_CREDITS} Grace Credits Claimed Today"
                    } else {
                        "Claim +${AiModelConfig.DAILY_GRACE_CREDITS} Free Grace Credits"
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Option 2: Eco Lite Mode (Tier 2 Flash-Lite)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Eco Lite Mode (${AiModelConfig.ECONOMY_LITE_MODEL})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Uses lightweight high-availability cloud tier to stretch quota 3× further.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = quota.ecoLiteMode,
                    onCheckedChange = {
                        HapticUtil.performHeartbeat(context)
                        onToggleEcoLite(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = primaryColor,
                        checkedTrackColor = primaryColor.copy(alpha = 0.3f)
                    ),
                    modifier = Modifier.testTag("eco_lite_switch")
                )
            }
        }

        // Option 3: Always-Free Local Deterministic Engine
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = CalyxTertiary.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, CalyxTertiary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = CalyxTertiary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tier 3 Local Clinical Engine — Always Free",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Zero-cost on-device correlation analysis & voice check-in parser work 100% offline with 0 cloud tokens.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Option 4: BYOK Direct Pass-Through
        if (onOpenByokSettings != null) {
            OutlinedButton(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    onDismiss()
                    onOpenByokSettings()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("open_byok_settings_button")
            ) {
                Icon(Icons.Default.Key, contentDescription = null, tint = primaryColor, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (quota.hasByokKey) "Manage Your Gemini API Key (BYOK)" else "Use Your Own Free Gemini Key (BYOK)",
                    color = primaryColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
    }
}
