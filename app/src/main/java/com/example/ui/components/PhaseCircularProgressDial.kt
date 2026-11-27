package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.data.local.entities.CyclePhase
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CycleCalculator
import com.example.util.HapticUtil
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Circular progress visualization mapping a user's personalized menstrual cycle length
 * to proportional hormonal phases with animated orbital selection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhaseCircularProgressDial(
    currentDayOfCycle: Int,
    totalCycleDays: Int = 28,
    periodDays: Int = 5,
    onDaySelect: ((Int) -> Unit)? = null,
    onInfoClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clampedTotal = totalCycleDays.coerceIn(21, 40)
    val clampedPeriod = periodDays.coerceIn(2, 9)
    val normalizedDay = currentDayOfCycle.coerceIn(1, clampedTotal)

    val currentPhase = CycleCalculator.phaseForDay(normalizedDay, clampedTotal, clampedPeriod)

    // Compute dynamic proportional phase boundaries matching CycleCalculator
    val ovulationDay = (clampedTotal - 14).coerceAtLeast(clampedPeriod + 3)
    val ovulatoryStart = (ovulationDay - 1).coerceAtLeast(clampedPeriod + 1)
    val ovulatoryEnd = (ovulationDay + 2).coerceAtMost(clampedTotal - 6)

    val menstrualCount = clampedPeriod.toFloat()
    val follicularCount = (ovulatoryStart - 1 - clampedPeriod).coerceAtLeast(1).toFloat()
    val ovulatoryCount = (ovulatoryEnd - ovulatoryStart + 1).coerceAtLeast(1).toFloat()
    val lutealCount = (clampedTotal - ovulatoryEnd).coerceAtLeast(1).toFloat()

    val activeColor = when (currentPhase) {
        CyclePhase.MENSTRUAL -> PhaseMenstrualColor
        CyclePhase.FOLLICULAR -> PhaseFollicularColor
        CyclePhase.OVULATORY -> PhaseOvulatoryColor
        CyclePhase.LUTEAL -> PhaseLutealColor
    }

    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val markerDotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
    val pointerCoreColor = MaterialTheme.colorScheme.surface

    val animatedDayPosition by animateFloatAsState(
        targetValue = normalizedDay.toFloat(),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "dial_day_position"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse_marker")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("circular_phase_dial_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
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
                            .background(activeColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = activeColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.vis_mode_dial).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 1.2.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${stringResource(currentPhase.nameResId)} • ${stringResource(R.string.track_cycle_interval, clampedTotal)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (onInfoClick != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            onInfoClick()
                        }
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
                                contentDescription = stringResource(R.string.biomarker_guide),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Circular Canvas Dial
            Box(
                modifier = Modifier
                    .size(214.dp)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .size(194.dp)
                        .pointerInput(clampedTotal) {
                            detectTapGestures { offset ->
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val dx = offset.x - center.x
                                val dy = offset.y - center.y
                                val dist = sqrt(dx * dx + dy * dy)
                                if (dist in 40.dp.toPx()..115.dp.toPx()) {
                                    var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                    angle = (angle + 90f + 360f) % 360f
                                    val day = ((angle / 360f) * clampedTotal).toInt() + 1
                                    HapticUtil.performHeartbeat(context)
                                    onDaySelect?.invoke(day.coerceIn(1, clampedTotal))
                                }
                            }
                        }
                        .pointerInput(clampedTotal) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val center = Offset(size.width / 2f, size.height / 2f)
                                val dx = change.position.x - center.x
                                val dy = change.position.y - center.y
                                val dist = sqrt(dx * dx + dy * dy)
                                if (dist in 35.dp.toPx()..120.dp.toPx()) {
                                    var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                    angle = (angle + 90f + 360f) % 360f
                                    val day = ((angle / 360f) * clampedTotal).toInt() + 1
                                    onDaySelect?.invoke(day.coerceIn(1, clampedTotal))
                                }
                            }
                        }
                ) {
                    val strokeWidth = 14.dp.toPx()
                    val diameter = size.minDimension - strokeWidth
                    val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
                    val arcSize = Size(diameter, diameter)
                    val radius = diameter / 2
                    val center = Offset(size.width / 2, size.height / 2)

                    val startAngle = -90f
                    val anglePerDay = 360f / clampedTotal

                    val mAngle = menstrualCount * anglePerDay
                    val fAngle = follicularCount * anglePerDay
                    val oAngle = ovulatoryCount * anglePerDay
                    val lAngle = lutealCount * anglePerDay

                    // 1. Background full track
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )

                    // 2. Segmented Proportional Phase Arcs
                    drawArc(
                        color = PhaseMenstrualColor.copy(alpha = if (currentPhase == CyclePhase.MENSTRUAL) 1f else 0.42f),
                        startAngle = startAngle,
                        sweepAngle = (mAngle - 3f).coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = if (currentPhase == CyclePhase.MENSTRUAL) strokeWidth * 1.15f else strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = PhaseFollicularColor.copy(alpha = if (currentPhase == CyclePhase.FOLLICULAR) 1f else 0.42f),
                        startAngle = startAngle + mAngle,
                        sweepAngle = (fAngle - 3f).coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = if (currentPhase == CyclePhase.FOLLICULAR) strokeWidth * 1.15f else strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = PhaseOvulatoryColor.copy(alpha = if (currentPhase == CyclePhase.OVULATORY) 1f else 0.42f),
                        startAngle = startAngle + mAngle + fAngle,
                        sweepAngle = (oAngle - 3f).coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = if (currentPhase == CyclePhase.OVULATORY) strokeWidth * 1.15f else strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = PhaseLutealColor.copy(alpha = if (currentPhase == CyclePhase.LUTEAL) 1f else 0.42f),
                        startAngle = startAngle + mAngle + fAngle + oAngle,
                        sweepAngle = (lAngle - 3f).coerceAtLeast(2f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = if (currentPhase == CyclePhase.LUTEAL) strokeWidth * 1.15f else strokeWidth, cap = StrokeCap.Round)
                    )

                    // 3. Transition Boundary Dots
                    val transitionDays = listOf(
                        menstrualCount,
                        menstrualCount + follicularCount,
                        menstrualCount + follicularCount + ovulatoryCount,
                        clampedTotal.toFloat()
                    )
                    transitionDays.forEach { tDay ->
                        val rad = Math.toRadians((startAngle + tDay * anglePerDay).toDouble())
                        val tx = center.x + (radius * cos(rad)).toFloat()
                        val ty = center.y + (radius * sin(rad)).toFloat()
                        drawCircle(
                            color = markerDotColor,
                            radius = 2.8.dp.toPx(),
                            center = Offset(tx, ty)
                        )
                    }

                    // 4. Smoothly Animated Current Day Pointer Indicator
                    val currentProgressAngle = startAngle + (animatedDayPosition - 0.5f) * anglePerDay
                    val curRad = Math.toRadians(currentProgressAngle.toDouble())
                    val px = center.x + (radius * cos(curRad)).toFloat()
                    val py = center.y + (radius * sin(curRad)).toFloat()

                    drawCircle(
                        color = activeColor.copy(alpha = pulseAlpha * 0.4f),
                        radius = 12.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = activeColor,
                        radius = 6.5.dp.toPx(),
                        center = Offset(px, py)
                    )
                    drawCircle(
                        color = pointerCoreColor,
                        radius = 3.2.dp.toPx(),
                        center = Offset(px, py)
                    )
                }

                // Center Information Display
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "DAY",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$normalizedDay",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = activeColor
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = activeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = stringResource(currentPhase.nameResId).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = activeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Dynamic Phase Legend Bar
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PhaseLegendItem(stringResource(R.string.phase_menstrual), PhaseMenstrualColor, currentPhase == CyclePhase.MENSTRUAL)
                PhaseLegendItem(stringResource(R.string.phase_follicular), PhaseFollicularColor, currentPhase == CyclePhase.FOLLICULAR)
                PhaseLegendItem(stringResource(R.string.phase_ovulatory), PhaseOvulatoryColor, currentPhase == CyclePhase.OVULATORY)
                PhaseLegendItem(stringResource(R.string.phase_luteal), PhaseLutealColor, currentPhase == CyclePhase.LUTEAL)
            }
        }
    }
}

@Composable
private fun PhaseLegendItem(
    label: String,
    color: Color,
    isActive: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (isActive) color else color.copy(alpha = 0.4f))
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
            color = if (isActive) color else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}
