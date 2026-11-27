package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.ui.theme.CalyxRose
import com.example.ui.theme.CalyxSecondary
import com.example.ui.theme.CalyxTertiary
import com.example.ui.theme.PhaseFollicularColor
import com.example.ui.theme.PhaseLutealColor
import com.example.ui.theme.PhaseMenstrualColor
import com.example.ui.theme.PhaseOvulatoryColor
import com.example.util.CycleCalculator
import com.example.util.CycleSnapshot
import com.example.util.HapticUtil
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CycleCalendarSheet(
    logs: List<CycleLogEntity>,
    cycleSymptoms: List<CycleSymptom>,
    periods: List<CyclePeriodEntity>,
    cycleSnapshot: CycleSnapshot,
    onEditDate: (String) -> Unit,
    onOpenPeriodLogger: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val isoFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val monthTitleFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }

    val todayCalendar = remember { Calendar.getInstance() }
    val todayIso = remember { isoFormat.format(Date()) }

    var displayedYear by remember { mutableIntStateOf(todayCalendar.get(Calendar.YEAR)) }
    var displayedMonth by remember { mutableIntStateOf(todayCalendar.get(Calendar.MONTH)) }
    var selectedDateIso by remember { mutableStateOf(todayIso) }

    val logsByDate = remember(logs) { logs.associateBy { it.date } }
    val symptomsByDate = remember(cycleSymptoms) { cycleSymptoms.associateBy { it.date } }
    val latestPeriod = remember(periods) { periods.maxByOrNull { it.startDate } }

    // Precompute period dates, predicted period dates, and fertile dates for visual markers
    val recordedPeriodDates = remember(periods) {
        val set = mutableSetOf<String>()
        periods.forEach { period ->
            val start = runCatching { isoFormat.parse(period.startDate) }.getOrNull() ?: return@forEach
            val cal = Calendar.getInstance().apply { time = start }
            repeat(period.periodLengthDays.coerceIn(1, 10)) {
                set.add(isoFormat.format(cal.time))
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        set
    }

    val predictedPeriodDates = remember(cycleSnapshot) {
        val set = mutableSetOf<String>()
        if (cycleSnapshot.hasRecordedPeriods) {
            val cal = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, cycleSnapshot.daysUntilNextPeriod)
            }
            repeat(cycleSnapshot.averagePeriodLength.coerceIn(2, 9)) {
                set.add(isoFormat.format(cal.time))
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        set
    }

    val fertileDates = remember(latestPeriod, cycleSnapshot, todayIso) {
        val set = mutableSetOf<String>()
        if (cycleSnapshot.hasRecordedPeriods) {
            // Anchor to the start of the active cycle so fertile windows always reflect
            // the current and next cycle even when latestPeriod was recorded months ago.
            val currentCycleStart = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, -(cycleSnapshot.currentCycleDay - 1))
            }.time
            val anchors = buildList {
                add(currentCycleStart)
                latestPeriod?.let { runCatching { isoFormat.parse(it.startDate) }.getOrNull() }?.let { add(it) }
            }
            anchors.forEach { anchor ->
                for (cycleOffset in 0..1) {
                    for (day in cycleSnapshot.fertileWindowStartDay..cycleSnapshot.fertileWindowEndDay) {
                        val cal = Calendar.getInstance().apply {
                            time = anchor
                            add(Calendar.DAY_OF_YEAR, (cycleOffset * cycleSnapshot.averageCycleLength) + (day - 1))
                        }
                        set.add(isoFormat.format(cal.time))
                    }
                }
            }
        }
        set
    }

    val monthCalendar = remember(displayedYear, displayedMonth) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, displayedYear)
            set(Calendar.MONTH, displayedMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = remember(displayedYear, displayedMonth) {
        monthTitleFormat.format(monthCalendar.time)
    }
    val daysInMonth = remember(displayedYear, displayedMonth) {
        monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    // Monday-first offset (0 = Mon ... 6 = Sun)
    val firstDayOffset = remember(displayedYear, displayedMonth) {
        val dow = monthCalendar.get(Calendar.DAY_OF_WEEK) // Sun=1, Mon=2 ... Sat=7
        (dow + 5) % 7
    }

    val selectedLog = logsByDate[selectedDateIso]
    val selectedSymptom = symptomsByDate[selectedDateIso]

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.calendar_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.calendar_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            TextButton(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    displayedYear = todayCalendar.get(Calendar.YEAR)
                    displayedMonth = todayCalendar.get(Calendar.MONTH)
                    selectedDateIso = todayIso
                },
                modifier = Modifier.testTag("calendar_today_button")
            ) {
                Text(stringResource(R.string.now_label), color = primaryColor, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Month Navigation Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    if (displayedMonth == 0) {
                        displayedMonth = 11
                        displayedYear -= 1
                    } else {
                        displayedMonth -= 1
                    }
                },
                modifier = Modifier.testTag("calendar_prev_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous Month",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = monthTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            IconButton(
                onClick = {
                    HapticUtil.performHeartbeat(context)
                    if (displayedMonth == 11) {
                        displayedMonth = 0
                        displayedYear += 1
                    } else {
                        displayedMonth += 1
                    }
                },
                modifier = Modifier.testTag("calendar_next_month")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next Month",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Weekday Labels (Mon-Sun)
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { dayLabel ->
                Text(
                    text = dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Calendar Grid (rows of 7)
        val totalCells = firstDayOffset + daysInMonth
        val rows = (totalCells + 6) / 7
        for (row in 0 until rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (col in 0 until 7) {
                    val cellIdx = row * 7 + col
                    val dayNum = cellIdx - firstDayOffset + 1
                    if (dayNum in 1..daysInMonth) {
                        val dateIso = String.format(
                            Locale.US,
                            "%04d-%02d-%02d",
                            displayedYear,
                            displayedMonth + 1,
                            dayNum
                        )
                        val isSelected = dateIso == selectedDateIso
                        val isToday = dateIso == todayIso
                        val isPeriod = dateIso in recordedPeriodDates
                        val isPredictedPeriod = dateIso in predictedPeriodDates
                        val isFertile = dateIso in fertileDates
                        val hasLog = logsByDate.containsKey(dateIso) || symptomsByDate.containsKey(dateIso)

                        val bgColor = when {
                            isSelected -> primaryColor.copy(alpha = 0.25f)
                            isPeriod -> CalyxRose.copy(alpha = 0.22f)
                            isFertile -> PhaseOvulatoryColor.copy(alpha = 0.16f)
                            else -> Color.Transparent
                        }
                        val borderColor = when {
                            isSelected -> primaryColor
                            isPredictedPeriod -> CalyxRose.copy(alpha = 0.7f)
                            isToday -> CalyxSecondary
                            else -> Color.Transparent
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(bgColor)
                                .border(
                                    width = if (isSelected || isToday || isPredictedPeriod) 1.5.dp else 0.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    HapticUtil.performHeartbeat(context)
                                    selectedDateIso = dateIso
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "$dayNum",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        isSelected -> primaryColor
                                        isPeriod -> CalyxRose
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (hasLog) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(CalyxSecondary)
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Compact Legend
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CalendarLegendItem(color = CalyxRose, label = stringResource(R.string.phase_menstrual))
            CalendarLegendItem(color = CalyxRose.copy(alpha = 0.55f), label = stringResource(R.string.cycle_forecast_label), outlined = true)
            CalendarLegendItem(color = PhaseOvulatoryColor, label = stringResource(R.string.phase_ovulatory))
            CalendarLegendItem(color = CalyxSecondary, label = stringResource(R.string.logged_today))
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Selected Day Detail Card
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedDateIso,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val phaseEnum = selectedLog?.phase?.let {
                            runCatching { CyclePhase.valueOf(it) }.getOrNull()
                        }
                        val phaseText = when {
                            phaseEnum != null -> stringResource(phaseEnum.nameResId)
                            selectedDateIso in recordedPeriodDates -> stringResource(R.string.phase_menstrual)
                            selectedDateIso in predictedPeriodDates -> stringResource(R.string.cycle_forecast_label)
                            selectedDateIso in fertileDates -> stringResource(R.string.phase_ovulatory)
                            else -> stringResource(R.string.calendar_title)
                        }
                        Text(
                            text = phaseText,
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Button(
                        onClick = {
                            HapticUtil.performHeartbeat(context)
                            onEditDate(selectedDateIso)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primaryColor),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("calendar_edit_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedLog != null || selectedSymptom != null) stringResource(R.string.edit) else stringResource(R.string.log_symptoms),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (selectedLog != null || selectedSymptom != null) {
                    val moodVal = selectedSymptom?.mood ?: selectedLog?.mood?.let { CycleCalculator.moodToScore(it) } ?: 3
                    val energyVal = selectedSymptom?.energy ?: selectedLog?.let { ((it.energyLevel + 1) / 2).coerceIn(1, 5) } ?: 3
                    val sleepVal = selectedSymptom?.sleepQuality ?: selectedLog?.sleepQuality?.takeIf { it in 1..5 } ?: 3
                    val notesVal = selectedSymptom?.notes?.ifBlank { selectedLog?.notes ?: "" } ?: selectedLog?.notes.orEmpty()
                    val symptomsStr = selectedLog?.symptoms.orEmpty()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalendarMetricBadge(stringResource(R.string.mood_series_label), "$moodVal/5", CalyxSecondary, Modifier.weight(1f))
                        CalendarMetricBadge(stringResource(R.string.energy_series_label), "$energyVal/5", primaryColor, Modifier.weight(1f))
                        CalendarMetricBadge(stringResource(R.string.sleep_label), "$sleepVal/5", CalyxTertiary, Modifier.weight(1f))
                    }

                    if (symptomsStr.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Signals: $symptomsStr",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (notesVal.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Notes: $notesVal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.calendar_no_entry_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = {
                        HapticUtil.performHeartbeat(context)
                        onOpenPeriodLogger()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(
                        imageVector = Icons.Default.WaterDrop,
                        contentDescription = null,
                        tint = CalyxRose,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.period_history),
                        style = MaterialTheme.typography.labelSmall,
                        color = CalyxRose,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun CalendarLegendItem(
    color: Color,
    label: String,
    outlined: Boolean = false
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (outlined) Color.Transparent else color)
                .border(
                    width = if (outlined) 1.5.dp else 0.dp,
                    color = if (outlined) color else Color.Transparent,
                    shape = CircleShape
                )
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun CalendarMetricBadge(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
