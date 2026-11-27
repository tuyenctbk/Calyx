package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TipsAndUpdates
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CycleSymptom
import com.example.data.remote.AiExecutionTier
import com.example.data.remote.AiQuotaManager
import com.example.data.remote.DetectiveChatTurn
import com.example.data.remote.GeminiClient
import com.example.ui.QuotaUiState
import com.example.ui.components.AiQuotaRecoverySheetContent
import com.example.ui.components.BbtChart
import com.example.ui.components.MoodEnergyTrendChart
import com.example.ui.components.ThreeCycleSymptomChart
import com.example.ui.components.UsageQuotaBanner
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.util.AnomalyStatus
import com.example.util.CycleCalculator
import com.example.util.CyclePredictionEngine
import com.example.util.CyclePredictionResult
import com.example.util.CycleSnapshot
import com.example.util.HapticUtil
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DetectiveScreen(
    logs: List<CycleLogEntity>,
    periods: List<CyclePeriodEntity> = emptyList(),
    cycleSymptoms: List<CycleSymptom> = emptyList(),
    cycleSnapshot: CycleSnapshot = CycleCalculator.calculateSnapshot(periods, logs),
    cyclePrediction: CyclePredictionResult = CyclePredictionEngine.predict(cycleSymptoms, periods),
    quotaUiState: QuotaUiState? = null,
    onOpenCycleSymptomInput: (() -> Unit)? = null,
    onOpenByokSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary

    val quota by AiQuotaManager.quotaState.collectAsStateWithLifecycle()

    var isAnalyzing by remember { mutableStateOf(false) }
    var aiAnalysisResult by remember(logs, periods, cycleSymptoms) {
        mutableStateOf(GeminiClient.generateLocalDiagnostic(logs, periods, cycleSymptoms))
    }
    var lastDiagnosticTier by remember { mutableStateOf(AiExecutionTier.TIER_3_LOCAL_REFLEX) }
    var aiStatusNote by remember { mutableStateOf<String?>(null) }

    var customQuestion by remember { mutableStateOf("") }
    var customAiAnswer by remember { mutableStateOf<String?>(null) }
    val chatTurns = remember { mutableStateListOf<DetectiveChatTurn>() }
    var isAnsweringQuestion by remember { mutableStateOf(false) }
    var showAnalysisSheet by remember { mutableStateOf(false) }
    var showAnswerSheet by remember { mutableStateOf(false) }
    var showAnomalySheet by remember { mutableStateOf(false) }
    var showQuotaSheet by remember { mutableStateOf(false) }

    val triggerChips = listOf(
        "Sleep Quality & Fatigue",
        "Pain & Cramps Patterns",
        "Post-Ovulation BBT Shift",
        "Seed Cycling Impact",
        "Energy & Luteal Pacing"
    )

    val (anomalyTitle, anomalyColor, anomalyIcon) = when (cycleSnapshot.anomalyStatus) {
        AnomalyStatus.INSUFFICIENT_DATA -> Triple(stringResource(R.string.detective_anomaly_insufficient), CalyxTertiary, Icons.Default.Info)
        AnomalyStatus.NORMAL -> Triple(stringResource(R.string.detective_anomaly_normal), CalyxSecondary, Icons.Default.CheckCircle)
        AnomalyStatus.ATTENTION -> Triple(stringResource(R.string.detective_anomaly_attention), CalyxRose, Icons.Default.Warning)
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
                        text = stringResource(R.string.detective_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        letterSpacing = 1.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.detective_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = CalyxSecondary.copy(alpha = 0.15f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 36.dp)
                        .clickable {
                            HapticUtil.performHeartbeat(context)
                            showQuotaSheet = true
                        }
                        .testTag("detective_ai_tier_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "AI Engine Status",
                            tint = CalyxSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                quota.hasByokKey -> if (quota.ecoLiteMode) "BYOK • Lite" else "BYOK • Flash"
                                quota.hasBundledKey && !quota.isQuotaExhausted ->
                                    if (quota.shouldUseEcoLite) "Eco Lite (${quota.remainingCredits})" else "Cloud (${quota.remainingCredits})"
                                else -> "Local AI"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CalyxSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            UsageQuotaBanner(
                quotaUiState = quotaUiState,
                onEnableEcoLite = { AiQuotaManager.setEcoLiteMode(true) },
                onClick = { showQuotaSheet = true }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Local-First Deterministic Cycle Prediction Card (0 Cloud Tokens)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("local_cycle_prediction_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.detective_local_engine_title).uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CalyxSecondary,
                                letterSpacing = 1.2.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${stringResource(cyclePrediction.nextPhase.nameResId)} • ${cyclePrediction.daysUntilNextPhase}d",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = CalyxSecondary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "${cyclePrediction.confidencePercent}% • 0 Tokens",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = CalyxSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Est. transition ${cyclePrediction.nextPhaseDateFormatted} • Next period ${cyclePrediction.predictedNextPeriodDateFormatted} (${cyclePrediction.daysUntilNextPeriod}d) • Cycle ~${cyclePrediction.estimatedCycleLengthDays}d",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = cyclePrediction.primarySignal,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 30-Day Mood & Energy Trend Chart from CycleSymptom Room Data
            MoodEnergyTrendChart(
                cycleSymptoms = cycleSymptoms,
                onLogTodayClick = onOpenCycleSymptomInput,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            // RANK 1: Real Logged Multi-Metric Trend Visualizer (Energy, Mood, Sleep Quality, Pain)
            ThreeCycleSymptomChart(
                logs = logs,
                periods = periods,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Basal Body Temperature Biphasic Chart
            BbtChart(logs = logs)

            Spacer(modifier = Modifier.height(16.dp))

            // RANK 2: Symptom Trigger Correlation & Clusters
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
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(primaryColor.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Psychology,
                                    contentDescription = "Detective AI",
                                    tint = primaryColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.detective_trigger_correlation),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = {
                                if (!isAnalyzing) {
                                    HapticUtil.performHeartbeat(context)
                                    scope.launch {
                                        isAnalyzing = true
                                        try {
                                            val result = GeminiClient.analyzeSymptomTriggersTiered(logs, periods, cycleSymptoms)
                                            aiAnalysisResult = result.data
                                            lastDiagnosticTier = result.tier
                                            aiStatusNote = result.statusNote
                                            if (result.quotaExhausted || result.rateLimited) {
                                                showQuotaSheet = true
                                            }
                                        } finally {
                                            isAnalyzing = false
                                        }
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                            shape = RoundedCornerShape(14.dp),
                            enabled = !isAnalyzing,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("analyze_triggers_button")
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(R.string.recheck),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.recheck),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = primaryColor.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                showAnalysisSheet = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = aiAnalysisResult,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.95f),
                                lineHeight = 16.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = stringResource(R.string.detective_full_analysis_title),
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = stringResource(R.string.custom_tags_title),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = primaryColor,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        triggerChips.forEach { chip ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable(enabled = !isAnsweringQuestion) {
                                    if (!isAnsweringQuestion) {
                                        HapticUtil.performHeartbeat(context)
                                        customQuestion = ""
                                        scope.launch {
                                            isAnsweringQuestion = true
                                            try {
                                                val historySnapshot = chatTurns.toList()
                                                chatTurns.add(DetectiveChatTurn(isUser = true, text = chip))
                                                val res = GeminiClient.answerUserQuestionTiered(
                                                    question = chip,
                                                    logs = logs,
                                                    recentHistory = historySnapshot,
                                                    periods = periods,
                                                    cycleSymptoms = cycleSymptoms
                                                )
                                                chatTurns.add(DetectiveChatTurn(isUser = false, text = res.data, tierBadge = res.tier.badgeLabel))
                                                customAiAnswer = res.data
                                                aiStatusNote = res.statusNote
                                                if (res.quotaExhausted || res.rateLimited) {
                                                    showQuotaSheet = true
                                                }
                                            } finally {
                                                isAnsweringQuestion = false
                                            }
                                        }
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.TipsAndUpdates,
                                        contentDescription = chip,
                                        tint = CalyxSecondary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = chip,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // RANK 3: AI Consultation & Q&A
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = stringResource(R.string.detective_ask_consultation),
                            tint = CalyxTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.detective_ask_consultation),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = customQuestion,
                        onValueChange = { customQuestion = it },
                        placeholder = { Text(stringResource(R.string.ask_detective_placeholder), fontSize = 13.sp) },
                        trailingIcon = {
                            IconButton(
                                enabled = !isAnsweringQuestion,
                                onClick = {
                                    val promptText = customQuestion.trim()
                                    if (promptText.isNotEmpty() && !isAnsweringQuestion) {
                                        HapticUtil.performHeartbeat(context)
                                        customQuestion = ""
                                        scope.launch {
                                            isAnsweringQuestion = true
                                            try {
                                                val historySnapshot = chatTurns.toList()
                                                chatTurns.add(DetectiveChatTurn(isUser = true, text = promptText))
                                                val res = GeminiClient.answerUserQuestionTiered(
                                                    question = promptText,
                                                    logs = logs,
                                                    recentHistory = historySnapshot,
                                                    periods = periods,
                                                    cycleSymptoms = cycleSymptoms
                                                )
                                                chatTurns.add(DetectiveChatTurn(isUser = false, text = res.data, tierBadge = res.tier.badgeLabel))
                                                customAiAnswer = res.data
                                                aiStatusNote = res.statusNote
                                                if (res.quotaExhausted || res.rateLimited) {
                                                    showQuotaSheet = true
                                                }
                                            } finally {
                                                isAnsweringQuestion = false
                                            }
                                        }
                                    }
                                }
                            ) {
                                if (isAnsweringQuestion) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = primaryColor)
                                } else {
                                    Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.send), tint = primaryColor, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = primaryColor,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (!aiStatusNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = aiStatusNote!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = chatTurns.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            chatTurns.takeLast(4).forEach { turn ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (turn.isUser) {
                                        primaryColor.copy(alpha = 0.14f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = !turn.isUser && turn.text.length > 120) {
                                            HapticUtil.performHeartbeat(context)
                                            customAiAnswer = turn.text
                                            showAnswerSheet = true
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(11.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (turn.isUser) stringResource(R.string.detective_you) else stringResource(R.string.detective_assistant),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (turn.isUser) primaryColor else CalyxSecondary
                                            )
                                            if (!turn.tierBadge.isNullOrBlank()) {
                                                Text(
                                                    text = turn.tierBadge,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontSize = 9.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = turn.text,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            lineHeight = 18.sp,
                                            maxLines = if (turn.isUser) 2 else 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!turn.isUser && turn.text.length > 120) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = stringResource(R.string.detective_read_full_response),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = primaryColor,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // RANK 4: Data-Driven Clinical Anomaly Monitor
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        HapticUtil.performHeartbeat(context)
                        showAnomalySheet = true
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = anomalyIcon,
                            contentDescription = "Anomaly Check",
                            tint = anomalyColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = anomalyTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            showAnomalySheet = true
                        },
                        modifier = Modifier.testTag("anomaly_hint_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = stringResource(R.string.info_hint),
                            tint = primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showAnalysisSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAnalysisSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = Icons.Default.Psychology, contentDescription = null, tint = primaryColor, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.detective_full_analysis_title).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        letterSpacing = 1.sp
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = aiAnalysisResult,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                TextButton(
                    onClick = { showAnalysisSheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.close), color = primaryColor, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAnswerSheet && customAiAnswer != null) {
        ModalBottomSheet(
            onDismissRequest = { showAnswerSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = stringResource(R.string.detective_full_consultation_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = primaryColor
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = customAiAnswer ?: "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                TextButton(
                    onClick = { showAnswerSheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.close), color = primaryColor, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showAnomalySheet) {
        ModalBottomSheet(
            onDismissRequest = { showAnomalySheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(imageVector = anomalyIcon, contentDescription = null, tint = anomalyColor, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.detective_anomaly_dialog_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = cycleSnapshot.anomalySummary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(20.dp))
                TextButton(
                    onClick = { showAnomalySheet = false },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.close), color = primaryColor, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showQuotaSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQuotaSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            AiQuotaRecoverySheetContent(
                quota = quota,
                onClaimGraceCredits = { AiQuotaManager.claimDailyGraceCredits() },
                onToggleEcoLite = { AiQuotaManager.setEcoLiteMode(it) },
                onOpenByokSettings = onOpenByokSettings,
                onDismiss = { showQuotaSheet = false }
            )
        }
    }
}

