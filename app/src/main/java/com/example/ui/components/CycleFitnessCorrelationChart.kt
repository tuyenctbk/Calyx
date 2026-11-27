package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePhase
import com.example.ui.theme.CalyxPrimary
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.HapticUtil

enum class FitnessMetric(
    val labelResId: Int,
    val unit: String,
    val primaryColor: Color,
    val insightResId: Int
) {
    CARDIO_STRAIN(
        labelResId = R.string.fitness_metric_cardio_label,
        unit = "Readiness %",
        primaryColor = CalyxSecondary,
        insightResId = R.string.fitness_metric_cardio_insight
    ),
    STRENGTH_POWER(
        labelResId = R.string.fitness_metric_strength_label,
        unit = "Power %",
        primaryColor = CalyxPrimary,
        insightResId = R.string.fitness_metric_strength_insight
    ),
    RECOVERY_HRV(
        labelResId = R.string.fitness_metric_recovery_label,
        unit = "Recovery %",
        primaryColor = CalyxTertiary,
        insightResId = R.string.fitness_metric_recovery_insight
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CycleFitnessCorrelationChart(
    logs: List<CycleLogEntity> = emptyList(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedMetric by remember { mutableStateOf(FitnessMetric.STRENGTH_POWER) }
    var showExplanation by remember { mutableStateOf(false) }

    val phases = listOf(
        Triple(CyclePhase.MENSTRUAL, stringResource(R.string.phase_menstrual), PhaseMenstrualColor),
        Triple(CyclePhase.FOLLICULAR, stringResource(R.string.phase_follicular), PhaseFollicularColor),
        Triple(CyclePhase.OVULATORY, stringResource(R.string.phase_ovulatory), PhaseOvulatoryColor),
        Triple(CyclePhase.LUTEAL, stringResource(R.string.phase_luteal), PhaseLutealColor)
    )

    // Compute strictly user-backed averages per cycle phase (no hardcoded baseline mock data)
    val phaseDataResult: Pair<List<Float?>, Int> = remember(logs, selectedMetric) {
        val values: List<Float?> = phases.map { (phase, _, _) ->
            val phaseLogs = logs.filter { it.phase.equals(phase.name, ignoreCase = true) }
            when (selectedMetric) {
                FitnessMetric.CARDIO_STRAIN, FitnessMetric.STRENGTH_POWER -> {
                    val energies = phaseLogs.map { it.energyLevel }.filter { it in 1..10 }
                    if (energies.isNotEmpty()) (energies.average().toFloat() * 10f).coerceIn(10f, 100f) else null
                }
                FitnessMetric.RECOVERY_HRV -> {
                    val hrvs = phaseLogs.map { it.hrv }.filter { it > 0 }
                    val sleeps = phaseLogs.map { it.sleepQuality }.filter { it in 1..5 }
                    when {
                        hrvs.isNotEmpty() -> hrvs.average().toFloat().coerceIn(20f, 100f)
                        sleeps.isNotEmpty() -> (sleeps.average().toFloat() * 20f).coerceIn(20f, 100f)
                        else -> null
                    }
                }
            }
        }
        val userBackedCount = values.count { it != null }
        Pair(values, userBackedCount)
    }

    val plottedValues = phaseDataResult.first
    val userBackedPhases = phaseDataResult.second
    val firstLoggedIndex = remember(plottedValues) {
        plottedValues.indexOfFirst { it != null }.takeIf { it >= 0 } ?: 0
    }
    var hoveredPhaseIndex by remember(plottedValues) { mutableIntStateOf(firstLoggedIndex) }

    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
            .testTag("fitness_correlation_chart_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Header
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
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(selectedMetric.primaryColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (selectedMetric) {
                                FitnessMetric.CARDIO_STRAIN -> Icons.Default.Speed
                                FitnessMetric.STRENGTH_POWER -> Icons.Default.FitnessCenter
                                FitnessMetric.RECOVERY_HRV -> Icons.AutoMirrored.Filled.DirectionsRun
                            },
                            contentDescription = null,
                            tint = selectedMetric.primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (userBackedPhases > 0) {
                                stringResource(R.string.fitness_readiness_user_backed, userBackedPhases)
                            } else {
                                stringResource(R.string.fitness_readiness_model)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            color = selectedMetric.primaryColor,
                            letterSpacing = 1.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.fitness_phase_vs_athletic),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        showExplanation = !showExplanation
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = stringResource(R.string.info_hint),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showExplanation) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = if (userBackedPhases > 0) {
                            stringResource(R.string.fitness_readiness_user_backed, userBackedPhases)
                        } else {
                            stringResource(R.string.fitness_no_logs_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Metric Switcher Chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FitnessMetric.entries.forEach { metric ->
                    val isSelected = selectedMetric == metric
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            selectedMetric = metric
                        },
                        label = {
                            Text(
                                text = stringResource(metric.labelResId),
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = metric.primaryColor.copy(alpha = 0.2f),
                            selectedLabelColor = metric.primaryColor,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) metric.primaryColor else Color.Transparent
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("fitness_metric_${metric.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (userBackedPhases == 0) {
                // Empty state card inviting the user to record symptoms
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .testTag("fitness_chart_empty_state")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsRun,
                            contentDescription = null,
                            tint = selectedMetric.primaryColor.copy(alpha = 0.75f),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.fitness_no_logs_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.fitness_no_logs_desc),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            } else {
                // Interactive Chart Canvas with real user points
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val stepX = size.width / 4f
                                    val idx = (offset.x / stepX).toInt().coerceIn(0, 3)
                                    hoveredPhaseIndex = idx
                                    HapticUtil.performHeartbeat(context)
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val paddingBottom = 24.dp.toPx()
                        val paddingTop = 12.dp.toPx()
                        val graphHeight = h - paddingBottom - paddingTop
                        val stepX = w / 4f

                        phases.forEachIndexed { index, triple ->
                            val leftX = index * stepX
                            drawRect(
                                color = triple.third.copy(alpha = if (hoveredPhaseIndex == index) 0.14f else 0.05f),
                                topLeft = Offset(leftX, 0f),
                                size = Size(stepX, h - paddingBottom)
                            )
                        }

                        listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { fraction ->
                            val y = paddingTop + graphHeight * (1f - fraction)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )
                        }

                        val validPoints = mutableListOf<Pair<Int, Offset>>()
                        plottedValues.forEachIndexed { idx, value ->
                            if (value != null) {
                                val px = idx * stepX + (stepX / 2f)
                                val py = paddingTop + graphHeight * (1f - (value / 100f))
                                validPoints.add(Pair(idx, Offset(px, py)))
                            }
                        }

                        if (validPoints.size >= 2) {
                            val linePath = Path().apply {
                                moveTo(validPoints.first().second.x, validPoints.first().second.y)
                                for (i in 0 until validPoints.size - 1) {
                                    val p0 = validPoints[i].second
                                    val p1 = validPoints[i + 1].second
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                            }

                            val areaPath = Path().apply {
                                moveTo(validPoints.first().second.x, h - paddingBottom)
                                lineTo(validPoints.first().second.x, validPoints.first().second.y)
                                for (i in 0 until validPoints.size - 1) {
                                    val p0 = validPoints[i].second
                                    val p1 = validPoints[i + 1].second
                                    val cx = (p0.x + p1.x) / 2f
                                    cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                }
                                lineTo(validPoints.last().second.x, h - paddingBottom)
                                close()
                            }

                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        selectedMetric.primaryColor.copy(alpha = 0.32f),
                                        selectedMetric.primaryColor.copy(alpha = 0.02f)
                                    ),
                                    startY = paddingTop,
                                    endY = h - paddingBottom
                                )
                            )

                            drawPath(
                                path = linePath,
                                color = selectedMetric.primaryColor,
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }

                        validPoints.forEach { (idx, point) ->
                            val isHovered = idx == hoveredPhaseIndex
                            if (isHovered) {
                                drawLine(
                                    color = selectedMetric.primaryColor.copy(alpha = 0.5f),
                                    start = Offset(point.x, paddingTop),
                                    end = Offset(point.x, h - paddingBottom),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                                )
                                drawCircle(
                                    color = selectedMetric.primaryColor.copy(alpha = 0.32f),
                                    radius = 9.dp.toPx(),
                                    center = point
                                )
                            }
                            drawCircle(
                                color = if (isHovered) Color.White else selectedMetric.primaryColor,
                                radius = if (isHovered) 4.5.dp.toPx() else 3.5.dp.toPx(),
                                center = point
                            )
                        }
                    }
                }

                // X-Axis Phase Labels Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    phases.forEachIndexed { idx, triple ->
                        val isSelected = idx == hoveredPhaseIndex
                        val userVal = plottedValues[idx]
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    HapticUtil.performHeartbeat(context)
                                    hoveredPhaseIndex = idx
                                }
                        ) {
                            Text(
                                text = triple.second,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) triple.third else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (userVal != null) "${userVal.toInt()}%" else "--",
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) selectedMetric.primaryColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Dynamic Context Insight Pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ShowChart,
                            contentDescription = null,
                            tint = selectedMetric.primaryColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val activeVal = plottedValues[hoveredPhaseIndex]
                        Text(
                            text = if (activeVal != null) {
                                "${phases[hoveredPhaseIndex].second}: ${activeVal.toInt()}% capacity. ${stringResource(selectedMetric.insightResId)}"
                            } else {
                                "${phases[hoveredPhaseIndex].second}: ${stringResource(R.string.fitness_no_logs_title)}. ${stringResource(selectedMetric.insightResId)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}
