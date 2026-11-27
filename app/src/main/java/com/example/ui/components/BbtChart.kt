package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entities.CycleLogEntity
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import java.util.Locale

@Composable
fun BbtChart(
    logs: List<CycleLogEntity>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val sortedLogs = remember(logs) {
        logs.filter { it.bbt in 35.0f..38.5f }.sortedBy { it.date }.takeLast(28)
    }
    val snapshot = remember(logs) { CycleCalculator.calculateSnapshot(emptyList(), logs) }
    var inspectedIndex by remember(sortedLogs.size) {
        mutableIntStateOf(if (sortedLogs.isNotEmpty()) sortedLogs.size - 1 else 0)
    }

    val badgeText = when {
        snapshot.bbtShiftCelsius != null && snapshot.hasConfirmedBiphasicShift ->
            String.format(Locale.US, "%+.2f°C ✓", snapshot.bbtShiftCelsius)
        snapshot.bbtShiftCelsius != null ->
            String.format(Locale.US, "%+.2f°C", snapshot.bbtShiftCelsius)
        sortedLogs.isNotEmpty() -> "${sortedLogs.size} BBT"
        else -> stringResource(R.string.tap_to_log)
    }
    val badgeColor = if (snapshot.hasConfirmedBiphasicShift) PhaseOvulatoryColor else CalyxSecondary
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.bbt_title).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.bbt_label),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Inspected Day Tooltip Card
            if (sortedLogs.isNotEmpty() && inspectedIndex in sortedLogs.indices) {
                val selectedLog = sortedLogs[inspectedIndex]
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (selectedLog.bbt >= 36.6f) PhaseOvulatoryColor else CalyxSecondary)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${selectedLog.date} (${selectedLog.phase.lowercase().replaceFirstChar { it.uppercase() }})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        val hrvSuffix = if (selectedLog.hrv > 0) " • HRV ${selectedLog.hrv}ms" else ""
                        Text(
                            text = "${String.format(Locale.US, "%.2f", selectedLog.bbt)}°C$hrvSuffix",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = CalyxSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Canvas Chart Area or Empty State Placeholder
            if (sortedLogs.size < 2) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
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
                                .background(CalyxSecondary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Thermostat,
                                contentDescription = null,
                                tint = CalyxSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.bbt_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.calibrate_cycle_desc),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            lineHeight = 16.sp
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(sortedLogs) {
                                detectTapGestures { offset ->
                                    if (sortedLogs.size > 1) {
                                        val step = size.width / (sortedLogs.size - 1)
                                        val nearestIndex = ((offset.x + step / 2) / step).toInt().coerceIn(0, sortedLogs.size - 1)
                                        if (nearestIndex != inspectedIndex) {
                                            inspectedIndex = nearestIndex
                                            HapticUtil.performHeartbeat(context)
                                        }
                                    }
                                }
                            }
                    ) {
                        val width = size.width
                        val height = size.height

                        val minData = sortedLogs.minOf { it.bbt }
                        val maxData = sortedLogs.maxOf { it.bbt }
                        val minTemp = (minData - 0.25f).coerceAtMost(36.0f)
                        val maxTemp = (maxData + 0.25f).coerceAtLeast(37.2f)
                        val tempRange = (maxTemp - minTemp).coerceAtLeast(0.8f)
                        val stepX = width / (sortedLogs.size - 1)

                        // Horizontal Guidelines (36.2°, 36.5° Coverline, 36.8°)
                        listOf(36.2f, 36.5f, 36.8f).forEach { temp ->
                            val lineY = height - ((temp - minTemp) / tempRange * height)
                            if (lineY in 0f..height) {
                                drawLine(
                                    color = if (temp == 36.5f) PhaseOvulatoryColor.copy(alpha = 0.45f) else gridColor,
                                    start = Offset(0f, lineY),
                                    end = Offset(width, lineY),
                                    strokeWidth = if (temp == 36.5f) 1.5.dp.toPx() else 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                )
                            }
                        }

                        val points = sortedLogs.mapIndexed { index, log ->
                            val clampedBbt = log.bbt.coerceIn(minTemp, maxTemp)
                            val x = index * stepX
                            val y = height - ((clampedBbt - minTemp) / tempRange * height)
                            Offset(x, y)
                        }

                        val fillPath = Path().apply {
                            moveTo(0f, height)
                            points.forEach { pt -> lineTo(pt.x, pt.y) }
                            lineTo(points.last().x, height)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(CalyxSecondary.copy(alpha = 0.25f), Color.Transparent),
                                startY = 0f,
                                endY = height
                            )
                        )

                        val strokePath = Path().apply {
                            points.forEachIndexed { i, pt ->
                                if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
                            }
                        }

                        drawPath(
                            path = strokePath,
                            color = CalyxSecondary,
                            style = Stroke(width = 3.dp.toPx())
                        )

                        points.forEachIndexed { index, pt ->
                            val isSelected = index == inspectedIndex
                            val isElevated = sortedLogs[index].bbt >= 36.55f

                            drawCircle(
                                color = if (isElevated) PhaseOvulatoryColor else CalyxSecondary,
                                radius = if (isSelected) 6.dp.toPx() else 3.8.dp.toPx(),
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
            }

            Spacer(modifier = Modifier.height(8.dp))

            // X-Axis Scale
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = sortedLogs.firstOrNull()?.date ?: "Start",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "Coverline 36.5°C",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = PhaseOvulatoryColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = sortedLogs.lastOrNull()?.date ?: "Latest",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
