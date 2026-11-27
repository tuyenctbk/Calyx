package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleSymptom
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private const val WINDOW_DAYS = 30

data class MoodEnergyPoint(
    val date: String,
    val shortDateLabel: String,
    val dayIndexFromStart: Int, // 0..29 within 30-day window
    val mood: Int,              // 1..5
    val energy: Int,            // 1..5
    val sleepQuality: Int,      // 1..5
    val notes: String
)

data class MoodEnergySeriesResult(
    val windowStartDate: String,
    val windowEndDate: String,
    val windowStartLabel: String,
    val windowMidLabel: String,
    val windowEndLabel: String,
    val points: List<MoodEnergyPoint>,
    val averageMood: Float?,
    val averageEnergy: Float?,
    val moodDelta: Int?,
    val energyDelta: Int?
)

/**
 * Filters and normalizes [CycleSymptom] Room records to the trailing 30-day window
 * ending on [referenceDateIso] (inclusive), ordered chronologically for plotting.
 */
fun buildThirtyDayMoodEnergySeries(
    cycleSymptoms: List<CycleSymptom>,
    referenceDateIso: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
): MoodEnergySeriesResult {
    val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val shortFormat = SimpleDateFormat("MMM d", Locale.US)

    val endDate = runCatching { isoFormat.parse(referenceDateIso) }.getOrNull() ?: Date()
    val endCal = Calendar.getInstance().apply {
        time = endDate
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startCal = (endCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, -(WINDOW_DAYS - 1))
    }
    val midCal = (startCal.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, WINDOW_DAYS / 2)
    }

    val startIso = isoFormat.format(startCal.time)
    val endIso = isoFormat.format(endCal.time)
    val startMillis = startCal.timeInMillis

    val points = cycleSymptoms
        .filter { it.date in startIso..endIso }
        .sortedBy { it.date }
        .mapNotNull { symptom ->
            val parsed = runCatching { isoFormat.parse(symptom.date) }.getOrNull() ?: return@mapNotNull null
            val ptCal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffDays = CycleCalculator.daysBetweenMidnightMillis(startMillis, ptCal.timeInMillis)
                .coerceIn(0, WINDOW_DAYS - 1)
            MoodEnergyPoint(
                date = symptom.date,
                shortDateLabel = shortFormat.format(parsed),
                dayIndexFromStart = diffDays,
                mood = symptom.mood.coerceIn(1, 5),
                energy = symptom.energy.coerceIn(1, 5),
                sleepQuality = symptom.sleepQuality.coerceIn(1, 5),
                notes = symptom.notes
            )
        }

    val avgMood = if (points.isNotEmpty()) points.map { it.mood }.average().toFloat() else null
    val avgEnergy = if (points.isNotEmpty()) points.map { it.energy }.average().toFloat() else null
    val moodDelta = if (points.size >= 2) points.last().mood - points.first().mood else null
    val energyDelta = if (points.size >= 2) points.last().energy - points.first().energy else null

    return MoodEnergySeriesResult(
        windowStartDate = startIso,
        windowEndDate = endIso,
        windowStartLabel = shortFormat.format(startCal.time),
        windowMidLabel = shortFormat.format(midCal.time),
        windowEndLabel = shortFormat.format(endCal.time),
        points = points,
        averageMood = avgMood,
        averageEnergy = avgEnergy,
        moodDelta = moodDelta,
        energyDelta = energyDelta
    )
}

/**
 * Native Jetpack Compose dual-series trend chart plotting 30-day Mood (1–5) and Energy (1–5)
 * trajectories directly from [CycleSymptom] Room entities with interactive point scrubbing.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodEnergyTrendChart(
    cycleSymptoms: List<CycleSymptom>,
    onLogTodayClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val moodColor = CalyxSecondary
    val energyColor = CalyxTertiary
    val axisLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.11f)
    val surfaceDotCenter = MaterialTheme.colorScheme.surface
    val textMeasurer = rememberTextMeasurer()

    val seriesResult = remember(cycleSymptoms) {
        buildThirtyDayMoodEnergySeries(cycleSymptoms)
    }
    val points = seriesResult.points

    var showMoodSeries by remember { mutableStateOf(true) }
    var showEnergySeries by remember { mutableStateOf(true) }
    var selectedPointIndex by remember(points.size) {
        mutableIntStateOf((points.size - 1).coerceAtLeast(0))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mood_energy_30d_chart")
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
                        text = stringResource(R.string.mood_energy_chart_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = primaryColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "${points.size}/30 Days",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Dual-Series Filter Chips + Mean KPIs
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = showMoodSeries,
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        if (!showMoodSeries || showEnergySeries) {
                            showMoodSeries = !showMoodSeries
                        }
                    },
                    label = {
                        val moodLabel = stringResource(R.string.mood_series_label)
                        val avgLabel = seriesResult.averageMood?.let {
                            "$moodLabel • ${String.format(Locale.US, "%.1f", it)}/5"
                        } ?: "$moodLabel (1–5)"
                        Text(
                            text = avgLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Mood,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = moodColor.copy(alpha = 0.18f),
                        selectedLabelColor = moodColor,
                        selectedLeadingIconColor = moodColor,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = showMoodSeries,
                        borderColor = if (showMoodSeries) moodColor.copy(alpha = 0.6f) else Color.Transparent
                    ),
                    modifier = Modifier.testTag("mood_series_toggle_chip")
                )

                FilterChip(
                    selected = showEnergySeries,
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        if (!showEnergySeries || showMoodSeries) {
                            showEnergySeries = !showEnergySeries
                        }
                    },
                    label = {
                        val energyLabel = stringResource(R.string.energy_series_label)
                        val avgLabel = seriesResult.averageEnergy?.let {
                            "$energyLabel • ${String.format(Locale.US, "%.1f", it)}/5"
                        } ?: "$energyLabel (1–5)"
                        Text(
                            text = avgLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = energyColor.copy(alpha = 0.18f),
                        selectedLabelColor = energyColor,
                        selectedLeadingIconColor = energyColor,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = showEnergySeries,
                        borderColor = if (showEnergySeries) energyColor.copy(alpha = 0.6f) else Color.Transparent
                    ),
                    modifier = Modifier.testTag("energy_series_toggle_chip")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (points.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(primaryColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ShowChart,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.mood_energy_no_data_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.mood_energy_no_data_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                        if (onLogTodayClick != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            FilledTonalButton(
                                onClick = {
                                    HapticUtil.performHeartbeat(context)
                                    onLogTodayClick()
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = primaryColor.copy(alpha = 0.2f),
                                    contentColor = primaryColor
                                ),
                                modifier = Modifier.testTag("mood_energy_log_today_cta")
                            ) {
                                Text(stringResource(R.string.mood_energy_log_today_btn), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                val safeIndex = selectedPointIndex.coerceIn(0, points.lastIndex)
                val axisTextStyle = TextStyle(
                    fontSize = 10.sp,
                    color = axisLabelColor,
                    fontWeight = FontWeight.Medium
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 10.dp, end = 14.dp, top = 12.dp, bottom = 10.dp)
                            .pointerInput(points) {
                                fun selectClosestIndex(tapX: Float, canvasWidth: Float) {
                                    val leftPad = 24.dp.toPx()
                                    val plotW = (canvasWidth - leftPad).coerceAtLeast(1f)
                                    val denom = (WINDOW_DAYS - 1).toFloat()
                                    val closestIdx = points.indices.minByOrNull { idx ->
                                        val px = leftPad + (points[idx].dayIndexFromStart / denom) * plotW
                                        abs(px - tapX)
                                    } ?: 0
                                    if (closestIdx != selectedPointIndex) {
                                        selectedPointIndex = closestIdx
                                        HapticUtil.performHeartbeat(context)
                                    }
                                }
                                detectTapGestures { offset ->
                                    selectClosestIndex(offset.x, size.width.toFloat())
                                }
                            }
                            .pointerInput(points) {
                                fun selectClosestIndex(dragX: Float, canvasWidth: Float) {
                                    val leftPad = 24.dp.toPx()
                                    val plotW = (canvasWidth - leftPad).coerceAtLeast(1f)
                                    val denom = (WINDOW_DAYS - 1).toFloat()
                                    val closestIdx = points.indices.minByOrNull { idx ->
                                        val px = leftPad + (points[idx].dayIndexFromStart / denom) * plotW
                                        abs(px - dragX)
                                    } ?: 0
                                    if (closestIdx != selectedPointIndex) {
                                        selectedPointIndex = closestIdx
                                    }
                                }
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    selectClosestIndex(change.position.x, size.width.toFloat())
                                }
                            }
                    ) {
                        val leftPad = 24.dp.toPx()
                        val bottomPad = 22.dp.toPx()
                        val topPad = 6.dp.toPx()
                        val plotW = (size.width - leftPad).coerceAtLeast(1f)
                        val plotH = (size.height - bottomPad - topPad).coerceAtLeast(1f)

                        fun yForScore(score: Float): Float {
                            val normalized = ((score - 1f) / 4f).coerceIn(0f, 1f)
                            return topPad + plotH - (normalized * plotH)
                        }

                        fun xForDay(dayIdx: Int): Float {
                            return leftPad + (dayIdx / (WINDOW_DAYS - 1).toFloat()) * plotW
                        }

                        // Horizontal 1..5 Scale Grid Lines & Y-Axis Labels
                        for (level in 1..5) {
                            val y = yForScore(level.toFloat())
                            drawLine(
                                color = gridColor,
                                start = Offset(leftPad, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                            )
                            val labelLayout = textMeasurer.measure(level.toString(), style = axisTextStyle)
                            drawText(
                                textLayoutResult = labelLayout,
                                topLeft = Offset(
                                    x = (leftPad - labelLayout.size.width - 6.dp.toPx()).coerceAtLeast(0f),
                                    y = y - labelLayout.size.height / 2f
                                )
                            )
                        }

                        // X-Axis 30-Day Window Labels (Start / Mid / End)
                        val startLayout = textMeasurer.measure(seriesResult.windowStartLabel, style = axisTextStyle)
                        val midLayout = textMeasurer.measure(seriesResult.windowMidLabel, style = axisTextStyle)
                        val endLayout = textMeasurer.measure(seriesResult.windowEndLabel, style = axisTextStyle)
                        val axisLabelY = topPad + plotH + 6.dp.toPx()
                        drawText(startLayout, topLeft = Offset(leftPad, axisLabelY))
                        drawText(
                            midLayout,
                            topLeft = Offset(leftPad + plotW / 2f - midLayout.size.width / 2f, axisLabelY)
                        )
                        drawText(
                            endLayout,
                            topLeft = Offset((size.width - endLayout.size.width).coerceAtLeast(leftPad), axisLabelY)
                        )

                        fun buildSmoothPath(coords: List<Offset>): Path = Path().apply {
                            if (coords.isEmpty()) return@apply
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 0 until coords.lastIndex) {
                                val p0 = coords[i]
                                val p1 = coords[i + 1]
                                val midX = (p0.x + p1.x) / 2f
                                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                            }
                        }

                        fun drawSeries(coords: List<Offset>, lineColor: Color) {
                            if (coords.size >= 2) {
                                val strokePath = buildSmoothPath(coords)
                                val fillPath = Path().apply {
                                    addPath(strokePath)
                                    lineTo(coords.last().x, topPad + plotH)
                                    lineTo(coords.first().x, topPad + plotH)
                                    close()
                                }
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            lineColor.copy(alpha = 0.24f),
                                            lineColor.copy(alpha = 0.01f)
                                        ),
                                        startY = topPad,
                                        endY = topPad + plotH
                                    )
                                )
                                drawPath(
                                    path = strokePath,
                                    color = lineColor,
                                    style = Stroke(
                                        width = 2.6.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }

                            coords.forEachIndexed { idx, pt ->
                                val isSelected = idx == safeIndex
                                drawCircle(
                                    color = lineColor,
                                    radius = if (isSelected) 5.5.dp.toPx() else 3.2.dp.toPx(),
                                    center = pt
                                )
                                if (isSelected) {
                                    drawCircle(
                                        color = surfaceDotCenter,
                                        radius = 2.4.dp.toPx(),
                                        center = pt
                                    )
                                }
                            }
                        }

                        val selectedX = xForDay(points[safeIndex].dayIndexFromStart)
                        drawLine(
                            color = primaryColor.copy(alpha = 0.45f),
                            start = Offset(selectedX, topPad),
                            end = Offset(selectedX, topPad + plotH),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                        )

                        if (showEnergySeries) {
                            val energyCoords = points.map {
                                Offset(xForDay(it.dayIndexFromStart), yForScore(it.energy.toFloat()))
                            }
                            drawSeries(energyCoords, energyColor)
                        }

                        if (showMoodSeries) {
                            val moodCoords = points.map {
                                Offset(xForDay(it.dayIndexFromStart), yForScore(it.mood.toFloat()))
                            }
                            drawSeries(moodCoords, moodColor)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Selected Day Inspector Pill
                val inspected = points[safeIndex]
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mood_energy_selected_inspector")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${inspected.shortDateLabel} (${inspected.date})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "${stringResource(R.string.mood_series_label)} ${inspected.mood}/5",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = moodColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "${stringResource(R.string.energy_series_label)} ${inspected.energy}/5",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = energyColor,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (inspected.notes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = inspected.notes,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
