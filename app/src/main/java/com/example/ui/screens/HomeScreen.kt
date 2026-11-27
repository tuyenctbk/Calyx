package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.data.remote.HormonalWellnessInsight
import com.example.data.remote.HormonalWellnessService
import com.example.ui.components.ActionableGeminiInsightsCard
import com.example.ui.components.CycleFitnessCorrelationChart
import com.example.ui.components.DailyCheckInWidget
import com.example.ui.components.EnergyWaveCanvas
import com.example.ui.components.PhaseCircularProgressDial
import com.example.ui.components.PhaseInsightComponent
import com.example.ui.components.QuickSymptomInputSheet
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CycleCalculator
import com.example.util.CyclePredictionEngine
import com.example.util.CyclePredictionResult
import com.example.util.CycleSnapshot
import com.example.util.HapticUtil
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    logs: List<CycleLogEntity>,
    periods: List<CyclePeriodEntity>,
    cycleSymptoms: List<CycleSymptom> = emptyList(),
    cycleSnapshot: CycleSnapshot = CycleCalculator.calculateSnapshot(periods, logs),
    cyclePrediction: CyclePredictionResult = CyclePredictionEngine.predict(cycleSymptoms, periods),
    onSaveLog: (CycleLogEntity) -> Unit = {},
    onOpenLog: () -> Unit,
    onOpenCycleSymptomInput: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenPeriodLogger: () -> Unit,
    onEmergencyLock: () -> Unit,
    onTriggerNotification: ((CyclePhase, Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val primaryColor = MaterialTheme.colorScheme.primary

    val latestPeriod = remember(periods) { periods.maxByOrNull { it.startDate } }
    val avgCycleLen = cycleSnapshot.averageCycleLength
    val avgPeriodLen = cycleSnapshot.averagePeriodLength
    val todayCycleDay = cycleSnapshot.currentCycleDay

    val todayDateStr = remember(logs.size, cycleSnapshot.currentCycleDay) {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }
    // Keep nullable so UI accurately distinguishes "Logged Today" vs "Pending"
    val todayLog: CycleLogEntity? = remember(logs, todayDateStr) {
        logs.find { it.date == todayDateStr }
    }

    var selectedDayOfCycle by remember(todayCycleDay) { mutableIntStateOf(todayCycleDay) }
    var selectedVisualizationMode by remember { mutableIntStateOf(0) } // 0: Circular Dial, 1: Wave Canvas
    var showQuickLogSheet by remember { mutableStateOf(false) }
    var showPhaseGuideSheet by remember { mutableStateOf(false) }
    var showDeepPhysiologySheet by remember { mutableStateOf(false) }

    val wellnessService = remember { HormonalWellnessService() }
    var aiInsight by remember { mutableStateOf<HormonalWellnessInsight?>(null) }
    var isGeneratingInsight by remember { mutableStateOf(false) }

    val activePhase = CycleCalculator.phaseForDay(selectedDayOfCycle, avgCycleLen, avgPeriodLen)

    LaunchedEffect(activePhase, logs.size, periods.size) {
        // Local-first deterministic insight on initial load & phase browse (0 cloud tokens)
        aiInsight = wellnessService.getOfflineInsight(activePhase, logs)
    }

    val activePhaseColor by animateColorAsState(
        targetValue = when (activePhase) {
            CyclePhase.MENSTRUAL -> PhaseMenstrualColor.copy(alpha = 0.08f)
            CyclePhase.FOLLICULAR -> PhaseFollicularColor.copy(alpha = 0.07f)
            CyclePhase.OVULATORY -> PhaseOvulatoryColor.copy(alpha = 0.09f)
            CyclePhase.LUTEAL -> PhaseLutealColor.copy(alpha = 0.08f)
        },
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "home_phase_glow"
    )

    if (showQuickLogSheet) {
        QuickSymptomInputSheet(
            todayLog = todayLog,
            currentPhase = cycleSnapshot.currentPhase,
            onDismiss = { showQuickLogSheet = false },
            onSaveLog = { updatedLog -> onSaveLog(updatedLog) },
            onOpenFullLog = { onOpenLog() }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        activePhaseColor,
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // ==========================================
            // RANK 0: Top Haven Header & Local Vault Status
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_calyx_icon_1795620494527),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(1.dp, primaryColor.copy(alpha = 0.45f), CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name).uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            letterSpacing = 1.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(CalyxSecondary)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.local_vault_status, logs.size),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            onOpenCalendar()
                        },
                        modifier = Modifier.testTag("open_calendar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = stringResource(R.string.open_calendar),
                            tint = primaryColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            onEmergencyLock()
                        },
                        modifier = Modifier.testTag("emergency_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = stringResource(R.string.lock_haven),
                            tint = primaryColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        onOpenPeriodLogger()
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = CalyxRose.copy(alpha = 0.88f),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("open_period_dialog_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = stringResource(R.string.period_history),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.period_history),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        onOpenCycleSymptomInput()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("quick_log_today_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mood,
                        contentDescription = stringResource(R.string.log_symptoms),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.log_symptoms),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ==========================================
            // RANK 1: Circular Progress Phase Dial & Wave Visualizer
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.biological_visualizer),
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedVisualizationMode == 0) primaryColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = if (selectedVisualizationMode == 0) BorderStroke(1.dp, primaryColor) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedVisualizationMode = 0
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.vis_mode_orbit),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = if (selectedVisualizationMode == 0) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedVisualizationMode == 1) primaryColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = if (selectedVisualizationMode == 1) BorderStroke(1.dp, primaryColor) else null,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedVisualizationMode = 1
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.vis_mode_wave),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                color = if (selectedVisualizationMode == 1) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            AnimatedContent(
                targetState = selectedVisualizationMode,
                label = "vis_mode_anim"
            ) { mode ->
                if (mode == 0) {
                    PhaseCircularProgressDial(
                        currentDayOfCycle = selectedDayOfCycle,
                        totalCycleDays = avgCycleLen,
                        periodDays = avgPeriodLen,
                        onDaySelect = { selectedDayOfCycle = it },
                        onInfoClick = { showPhaseGuideSheet = true }
                    )
                } else {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        EnergyWaveCanvas(
                            currentPhase = activePhase,
                            dayOfCycle = selectedDayOfCycle,
                            totalCycleDays = avgCycleLen,
                            onInfoClick = { showPhaseGuideSheet = true }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 1B: Next Period & Fertile Window Forecast Card
            // ==========================================
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        HapticUtil.performHeartbeat(context)
                        if (cycleSnapshot.hasRecordedPeriods) {
                            onOpenCalendar()
                        } else {
                            onOpenPeriodLogger()
                        }
                    }
                    .testTag("cycle_forecast_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.cycle_forecast_label)} • ${cyclePrediction.confidencePercent}% LOCAL",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = primaryColor,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        if (cycleSnapshot.hasRecordedPeriods || cyclePrediction.symptomRecordsAnalyzed > 0) {
                            Text(
                                text = "${stringResource(cyclePrediction.nextPhase.nameResId)} • ${cyclePrediction.daysUntilNextPhase}d (${cyclePrediction.nextPhaseDateFormatted})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${stringResource(R.string.next_period_forecast, cyclePrediction.daysUntilNextPeriod)} (${cyclePrediction.predictedNextPeriodDateFormatted}) • ${stringResource(R.string.fertile_window_range, cycleSnapshot.fertileWindowStartDay, cycleSnapshot.fertileWindowEndDay)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.calibrate_cycle_prompt),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.calibrate_cycle_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (cycleSnapshot.isInFertileWindow && cycleSnapshot.hasRecordedPeriods) {
                            PhaseOvulatoryColor.copy(alpha = 0.18f)
                        } else {
                            CalyxRose.copy(alpha = 0.14f)
                        }
                    ) {
                        Text(
                            text = when {
                                !cycleSnapshot.hasRecordedPeriods && cyclePrediction.symptomRecordsAnalyzed == 0 -> stringResource(R.string.tap_to_log)
                                cycleSnapshot.isInFertileWindow && cycleSnapshot.hasRecordedPeriods -> stringResource(R.string.phase_ovulatory)
                                else -> "+${cyclePrediction.daysUntilNextPhase}d"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (cycleSnapshot.isInFertileWindow && cycleSnapshot.hasRecordedPeriods) PhaseOvulatoryColor else CalyxRose,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 1C: Deterministic Phase Insight Playbook (Health, Fitness, Nutrition)
            // ==========================================
            PhaseInsightComponent(
                prediction = cyclePrediction,
                cycleSymptoms = cycleSymptoms,
                onLogCheckInClick = onOpenCycleSymptomInput,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 2: Biological Orbit Quick Selector
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cycle_orbit_timeline),
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                if (selectedDayOfCycle != todayCycleDay) {
                    Surface(
                        shape = CircleShape,
                        color = CalyxSecondary.copy(alpha = 0.16f),
                        modifier = Modifier
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedDayOfCycle = todayCycleDay
                            }
                            .testTag("jump_to_today_button")
                    ) {
                        Text(
                            text = stringResource(R.string.jump_to_today, todayCycleDay),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CalyxSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items((1..avgCycleLen).toList()) { day ->
                    val isSelected = selectedDayOfCycle == day
                    val isToday = day == todayCycleDay
                    val phaseForDay = CycleCalculator.phaseForDay(day, avgCycleLen, avgPeriodLen)
                    val phaseColor = when (phaseForDay) {
                        CyclePhase.MENSTRUAL -> PhaseMenstrualColor
                        CyclePhase.FOLLICULAR -> PhaseFollicularColor
                        CyclePhase.OVULATORY -> PhaseOvulatoryColor
                        CyclePhase.LUTEAL -> PhaseLutealColor
                    }

                    Box(
                        modifier = Modifier
                            .widthIn(min = 46.dp)
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isSelected) phaseColor.copy(alpha = 0.26f)
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else if (isToday) 1.dp else 0.5.dp,
                                color = if (isSelected) phaseColor else if (isToday) primaryColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                HapticUtil.performHeartbeat(context)
                                selectedDayOfCycle = day
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.cycle_d_format, day),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                color = if (isSelected) phaseColor else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(phaseColor)
                            )
                            if (isToday) {
                                Text(
                                    text = stringResource(R.string.now_label).uppercase(Locale.getDefault()),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    color = CalyxSecondary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 3: Actionable Gemini Health Insights Card
            // ==========================================
            ActionableGeminiInsightsCard(
                insight = aiInsight,
                currentPhase = activePhase,
                isLoading = isGeneratingInsight,
                onRefresh = {
                    if (!isGeneratingInsight) {
                        scope.launch {
                            isGeneratingInsight = true
                            try {
                                aiInsight = wellnessService.generatePersonalizedInsights(activePhase, logs, periods)
                            } finally {
                                isGeneratingInsight = false
                            }
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 4: Fitness Performance & Cycle Phase Correlation Chart
            // ==========================================
            CycleFitnessCorrelationChart(
                logs = logs,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 5: Biomarker Metrics Grid & Daily Check-In
            // ==========================================
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.todays_signals),
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryColor,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            onOpenLog()
                        },
                        modifier = Modifier.testTag("home_full_log_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(R.string.view_details),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = primaryColor
                        )
                    }

                    IconButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            showDeepPhysiologySheet = true
                        },
                        modifier = Modifier.testTag("biomarker_hint_button")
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

            val latestBbtLog = remember(logs) { logs.firstOrNull { it.bbt > 0f } }
            val latestHrvLog = remember(logs) { logs.firstOrNull { it.hrv > 0 } }
            val latestSleepLog = remember(logs) { logs.firstOrNull { it.sleepHours > 0f || it.sleepQuality > 0 } }

            val displayBbt = when {
                (todayLog?.bbt ?: 0f) > 0f -> "${String.format(Locale.US, "%.2f", todayLog!!.bbt)}°C"
                latestBbtLog != null -> "${String.format(Locale.US, "%.2f", latestBbtLog.bbt)}°C"
                else -> "-- °C"
            }
            val bbtDelta = when {
                (todayLog?.bbt ?: 0f) > 0f -> stringResource(R.string.logged_today)
                cycleSnapshot.bbtShiftCelsius != null -> String.format(Locale.US, "%+.2f°C Shift", cycleSnapshot.bbtShiftCelsius)
                else -> stringResource(R.string.tap_to_log)
            }

            val displayHrv = when {
                (todayLog?.hrv ?: 0) > 0 -> "${todayLog!!.hrv} ms"
                latestHrvLog != null -> "${latestHrvLog.hrv} ms"
                else -> "-- ms"
            }
            val hrvDelta = when {
                (todayLog?.hrv ?: 0) > 0 -> stringResource(R.string.logged_today)
                latestHrvLog != null -> stringResource(R.string.last_date_format, latestHrvLog.date)
                else -> stringResource(R.string.tap_to_log)
            }

            val sleepToShow = todayLog?.takeIf { it.sleepHours > 0f || it.sleepQuality > 0 } ?: latestSleepLog
            val displaySleep = when {
                sleepToShow != null && sleepToShow.sleepHours > 0f -> "${String.format(Locale.US, "%.1f", sleepToShow.sleepHours)}h"
                sleepToShow != null && sleepToShow.sleepQuality > 0 -> "${sleepToShow.sleepQuality}/5"
                else -> "-- h"
            }
            val sleepDelta = when {
                sleepToShow != null && sleepToShow.sleepQuality in 1..5 ->
                    "${stringResource(CycleCalculator.sleepQualityLabelResId(sleepToShow.sleepQuality))} (${sleepToShow.sleepQuality}/5)"
                (todayLog?.sleepHours ?: 0f) > 0f -> stringResource(R.string.logged_today)
                else -> stringResource(R.string.tap_to_log)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BiomarkerMetricCard(
                    icon = Icons.Default.Thermostat,
                    label = stringResource(R.string.bbt_temp_label),
                    value = displayBbt,
                    delta = bbtDelta,
                    accentColor = if (activePhase == CyclePhase.OVULATORY) PhaseOvulatoryColor else CalyxSecondary,
                    onClick = { onOpenLog() },
                    modifier = Modifier.weight(1f)
                )

                BiomarkerMetricCard(
                    icon = Icons.Default.Favorite,
                    label = stringResource(R.string.mean_hrv_label),
                    value = displayHrv,
                    delta = hrvDelta,
                    accentColor = primaryColor,
                    onClick = { onOpenLog() },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BiomarkerMetricCard(
                    icon = Icons.Default.Bedtime,
                    label = stringResource(R.string.sleep_and_quality_label),
                    value = displaySleep,
                    delta = sleepDelta,
                    accentColor = CalyxTertiary,
                    onClick = { showQuickLogSheet = true },
                    modifier = Modifier.weight(1f)
                )

                BiomarkerMetricCard(
                    icon = Icons.Default.Eco,
                    label = stringResource(R.string.seed_cycling_label),
                    value = if (selectedDayOfCycle <= (avgCycleLen / 2)) stringResource(R.string.seed_cycling_flax_pumpkin) else stringResource(R.string.seed_cycling_sesame_sunflower),
                    delta = if (selectedDayOfCycle <= (avgCycleLen / 2)) stringResource(R.string.seed_cycling_estrogen_support) else stringResource(R.string.seed_cycling_progesterone_support),
                    accentColor = if (selectedDayOfCycle <= (avgCycleLen / 2)) PhaseFollicularColor else PhaseLutealColor,
                    onClick = { showDeepPhysiologySheet = true },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Daily Check-In Widget (passed real nullable todayLog and today's actual phase)
            DailyCheckInWidget(
                todayLog = todayLog,
                currentPhase = cycleSnapshot.currentPhase,
                onSaveCheckIn = { updatedLog -> onSaveLog(updatedLog) },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ==========================================
            // RANK 6: Period History Summary
            // ==========================================
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        HapticUtil.performHeartbeat(context)
                        onOpenPeriodLogger()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(CalyxRose.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = CalyxRose,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (latestPeriod != null) stringResource(R.string.last_date_format, latestPeriod.startDate) else stringResource(R.string.track_cycle_interval, avgCycleLen),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.cycle_summary_stats, periods.size, avgCycleLen),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = CalyxRose.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = stringResource(R.string.edit),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = CalyxRose,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }

        // Deep Physiology Breakdown Bottom Sheet
        if (showDeepPhysiologySheet) {
            ModalBottomSheet(
                onDismissRequest = { showDeepPhysiologySheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "PHYSIOLOGICAL MECHANISMS",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    PhaseGuideItem(
                        title = "Circadian & Thermoregulation",
                        subtitle = "Progesterone Thermogenic Effect",
                        desc = "Post-ovulation, progesterone elevates baseline body temperature by ~0.35°C, increasing metabolic caloric expenditure by 150–250 kcal/day.",
                        color = PhaseOvulatoryColor
                    )

                    PhaseGuideItem(
                        title = "Heart Rate Variability (HRV)",
                        subtitle = "Autonomic Nervous System",
                        desc = "Parasympathetic tone peaks during Late Follicular/Ovulatory phases, allowing faster athletic recovery and higher stress resilience.",
                        color = primaryColor
                    )

                    PhaseGuideItem(
                        title = "Sleep Architecture & GABA",
                        subtitle = "Restorative Recovery Signals",
                        desc = "Progesterone metabolites interact with GABA-A receptors; late-luteal dips can fragment REM sleep, making daily Sleep Quality tracking an early indicator of hormonal shifts.",
                        color = PhaseLutealColor
                    )

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }

        // Modal Phase Guide Bottom Sheet
        if (showPhaseGuideSheet) {
            ModalBottomSheet(
                onDismissRequest = { showPhaseGuideSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.biomarker_guide).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    PhaseGuideItem(
                        title = "1. ${stringResource(R.string.phase_menstrual)} (1–$avgPeriodLen)",
                        subtitle = stringResource(R.string.phase_menstrual_desc),
                        desc = stringResource(R.string.onboarding_slide2_step1_desc),
                        color = PhaseMenstrualColor
                    )

                    PhaseGuideItem(
                        title = "2. ${stringResource(R.string.phase_follicular)}",
                        subtitle = stringResource(R.string.phase_follicular_desc),
                        desc = stringResource(R.string.seed_cycling_estrogen_support),
                        color = PhaseFollicularColor
                    )

                    PhaseGuideItem(
                        title = "3. ${stringResource(R.string.phase_ovulatory)}",
                        subtitle = stringResource(R.string.phase_ovulatory_desc),
                        desc = stringResource(R.string.onboarding_slide2_step2_desc),
                        color = PhaseOvulatoryColor
                    )

                    PhaseGuideItem(
                        title = "4. ${stringResource(R.string.phase_luteal)}",
                        subtitle = stringResource(R.string.phase_luteal_desc),
                        desc = stringResource(R.string.seed_cycling_progesterone_support),
                        color = PhaseLutealColor
                    )

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun BiomarkerMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    delta: String,
    accentColor: Color,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = delta,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = accentColor,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PhaseGuideItem(
    title: String,
    subtitle: String,
    desc: String,
    color: Color
) {
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 18.sp
        )
    }
}
