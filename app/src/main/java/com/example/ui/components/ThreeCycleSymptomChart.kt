package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import java.util.Locale
import kotlin.math.roundToInt

enum class SymptomMetricType(val label: String, val labelResId: Int, val unit: String, val maxVal: Float) {
    ENERGY("Energy", R.string.energy_series_label, "1–10", 10f),
    MOOD("Mood", R.string.mood_series_label, "1–5", 5f),
    SLEEP_QUALITY("Sleep", R.string.sleep_label, "1–5", 5f),
    PAIN("Pain", R.string.pain_label, "0–10", 10f)
}

data class LoggedMetricPoint(
    val date: String,
    val phase: String,
    val value: Float
)

@Composable
fun ThreeCycleSymptomChart(
    logs: List<CycleLogEntity> = emptyList(),
    periods: List<CyclePeriodEntity> = emptyList(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    var selectedMetric by remember { mutableStateOf(SymptomMetricType.ENERGY) }

    val sortedLogs = remember(logs) { logs.sortedBy { it.date }.takeLast(84) }

    val metricPoints = remember(sortedLogs, selectedMetric) {
        sortedLogs.mapNotNull { log ->
            val value: Float? = when (selectedMetric) {
                SymptomMetricType.ENERGY -> if (log.energyLevel in 1..10) log.energyLevel.toFloat() else null
                SymptomMetricType.MOOD -> if (log.mood.isNotBlank()) CycleCalculator.moodToScore(log.mood).toFloat() else null
                SymptomMetricType.SLEEP_QUALITY -> if (log.sleepQuality in 1..5) log.sleepQuality.toFloat() else null
                SymptomMetricType.PAIN -> log.painLevel.coerceIn(0, 10).toFloat()
            }
            value?.let { LoggedMetricPoint(date = log.date, phase = log.phase, value = it) }
        }
    }

    // Split up to 3 cycle-sized slices for multi-cycle comparison when user has > 28 entries
    val currentSeries = remember(metricPoints) { metricPoints.takeLast(28) }
    val previousSeries = remember(metricPoints) {
        if (metricPoints.size > 28) metricPoints.dropLast(28).takeLast(28) else emptyList()
    }

    var selectedIndex by remember(currentSeries.size, selectedMetric) {
        mutableIntStateOf((currentSeries.size - 1).coerceAtLeast(0))
    }

    val lineAccentColor = when (selectedMetric) {
        SymptomMetricType.ENERGY -> primaryColor
        SymptomMetricType.MOOD -> CalyxSecondary
        SymptomMetricType.SLEEP_QUALITY -> CalyxTertiary
        SymptomMetricType.PAIN -> CalyxRose
    }
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

    val takeawayText = remember(metricPoints, selectedMetric) {
        if (metricPoints.isEmpty()) {
            "Record daily check-ins (Energy, Mood, Sleep Quality, Pain) to reveal your personal phase patterns."
        } else {
            val avg = metricPoints.map { it.value }.average()
            val byPhase = metricPoints.groupBy { it.phase }.mapValues { (_, list) -> list.map { it.value }.average() }
            val topPhase = byPhase.maxByOrNull { it.value }?.key?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Current"
            val lowPhase = byPhase.minByOrNull { it.value }?.key?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Current"
            when (selectedMetric) {
                SymptomMetricType.ENERGY ->
                    "Average logged energy is ${String.format(Locale.US, "%.1f", avg)}/10 across ${metricPoints.size} days (highest in $topPhase phase)."
                SymptomMetricType.MOOD ->
                    "Mean mood score is ${String.format(Locale.US, "%.1f", avg)}/5 across ${metricPoints.size} days (most elevated during $topPhase)."
                SymptomMetricType.SLEEP_QUALITY ->
                    "Mean sleep quality is ${String.format(Locale.US, "%.1f", avg)}/5 (${CycleCalculator.sleepQualityLabel(avg.roundToInt().coerceIn(1, 5))}); lowest rest logged during $lowPhase."
                SymptomMetricType.PAIN ->
                    "Mean pain score is ${String.format(Locale.US, "%.1f", avg)}/10 across ${metricPoints.size} days (peak sensitivity in $topPhase phase)."
            }
        }
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("three_cycle_symptom_chart")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mood_energy_chart_subtitle).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        letterSpacing = 1.2.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.range_3_cycles),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lineAccentColor.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = lineAccentColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${metricPoints.size} Logged Days",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = lineAccentColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Metric Selector Tabs (Scrollable for 4 chips)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SymptomMetricType.entries.forEach { metric ->
                    val isSelected = selectedMetric == metric
                    val icon = when (metric) {
                        SymptomMetricType.ENERGY -> Icons.Default.Bolt
                        SymptomMetricType.MOOD -> Icons.Default.Mood
                        SymptomMetricType.SLEEP_QUALITY -> Icons.Default.Bedtime
                        SymptomMetricType.PAIN -> Icons.Default.Healing
                    }
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            selectedMetric = metric
                        },
                        label = { Text(stringResource(metric.labelResId), fontSize = 11.sp, maxLines = 1, softWrap = false) },
                        leadingIcon = {
                            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = lineAccentColor.copy(alpha = 0.22f),
                            selectedLabelColor = lineAccentColor,
                            selectedLeadingIconColor = lineAccentColor,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) lineAccentColor else Color.Transparent
                        ),
                        modifier = Modifier.testTag("symptom_tab_${metric.name.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (currentSeries.size < 2) {
                // Honest Empty State (no fabricated sine curves)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(lineAccentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timeline,
                                contentDescription = null,
                                tint = lineAccentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.mood_energy_no_data_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.mood_energy_no_data_desc),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }
                }
            } else {
                val safeIndex = selectedIndex.coerceIn(0, currentSeries.lastIndex)
                // Canvas Line Chart from real user entries
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .pointerInput(currentSeries) {
                                detectTapGestures { offset ->
                                    val step = size.width / (currentSeries.size - 1).coerceAtLeast(1)
                                    val idx = ((offset.x + step / 2f) / step).toInt().coerceIn(0, currentSeries.lastIndex)
                                    selectedIndex = idx
                                    HapticUtil.performHeartbeat(context)
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height
                        val maxVal = selectedMetric.maxVal

                        // Horizontal Grid Lines
                        for (i in 0..4) {
                            val y = (h / 4f) * i
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )
                        }

                        fun coordsFor(series: List<LoggedMetricPoint>): List<Offset> {
                            val denom = (series.size - 1).coerceAtLeast(1).toFloat()
                            return series.mapIndexed { idx, pt ->
                                val x = (idx / denom) * w
                                val y = h - ((pt.value.coerceIn(0f, maxVal) / maxVal) * (h - 16f)) - 8f
                                Offset(x, y)
                            }
                        }

                        // Prior cycle overlay if user has > 28 logged entries
                        if (previousSeries.size >= 2) {
                            val prevCoords = coordsFor(previousSeries)
                            val prevPath = Path().apply {
                                prevCoords.forEachIndexed { idx, pt ->
                                    if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                                }
                            }
                            drawPath(
                                path = prevPath,
                                color = CalyxSecondary.copy(alpha = 0.55f),
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                                )
                            )
                        }

                        val coords = coordsFor(currentSeries)
                        val strokePath = Path().apply {
                            coords.forEachIndexed { idx, pt ->
                                if (idx == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(strokePath)
                            lineTo(coords.last().x, h)
                            lineTo(coords.first().x, h)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineAccentColor.copy(alpha = 0.28f), lineAccentColor.copy(alpha = 0.02f)),
                                startY = 0f,
                                endY = h
                            )
                        )

                        drawPath(
                            path = strokePath,
                            color = lineAccentColor,
                            style = Stroke(width = 3.dp.toPx())
                        )

                        coords.forEachIndexed { idx, pt ->
                            val isSelected = idx == safeIndex
                            if (isSelected) {
                                drawLine(
                                    color = lineAccentColor.copy(alpha = 0.6f),
                                    start = Offset(pt.x, 0f),
                                    end = Offset(pt.x, h),
                                    strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f))
                                )
                            }
                            drawCircle(
                                color = lineAccentColor,
                                radius = if (isSelected) 5.5.dp.toPx() else 3.dp.toPx(),
                                center = pt
                            )
                            if (isSelected) {
                                drawCircle(
                                    color = Color.White,
                                    radius = 2.5.dp.toPx(),
                                    center = pt
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LegendIndicator(label = "Recent Window", color = lineAccentColor)
                        if (previousSeries.size >= 2) {
                            LegendIndicator(label = "Prior Window", color = CalyxSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    val inspected = currentSeries[safeIndex]
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${inspected.date}: ${String.format(Locale.US, "%.1f", inspected.value)}/${selectedMetric.maxVal.toInt()}",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = lineAccentColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Dynamic Data-Backed Takeaway Callout
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = lineAccentColor.copy(alpha = 0.1f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = lineAccentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = takeawayText,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendIndicator(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
