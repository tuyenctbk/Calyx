package com.example.util

import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import androidx.annotation.StringRes
import com.example.R

data class CycleSnapshot(
    val currentCycleDay: Int,
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val currentPhase: CyclePhase,
    val daysUntilNextPeriod: Int,
    val nextPeriodDateFormatted: String,
    val fertileWindowStartDay: Int,
    val fertileWindowEndDay: Int,
    val isInFertileWindow: Boolean,
    val hasRecordedPeriods: Boolean,
    val regularityScorePercent: Int?,
    val cycleStdDevDays: Float?,
    val bbtShiftCelsius: Float?,
    val hasConfirmedBiphasicShift: Boolean,
    val anomalyStatus: AnomalyStatus,
    val anomalySummary: String
)

enum class AnomalyStatus {
    INSUFFICIENT_DATA,
    NORMAL,
    ATTENTION
}

object CycleCalculator {

    private fun isoFormat(): SimpleDateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private fun displayShortFormat(): SimpleDateFormat = SimpleDateFormat("MMM dd", Locale.getDefault())

    private const val DAY_MS_DOUBLE = 86_400_000.0

    /**
     * Normalizes any Date to local midnight (00:00:00.000) so day difference calculations
     * are immune to time-of-day and DST rounding drift.
     */
    private fun toLocalMidnightMillis(date: Date): Long {
        val cal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    internal fun daysBetweenMidnightMillis(startMidnightMs: Long, endMidnightMs: Long): Int {
        return ((endMidnightMs - startMidnightMs) / DAY_MS_DOUBLE).roundToInt()
    }

    fun phaseForDay(
        dayOfCycle: Int,
        totalCycleDays: Int = 28,
        periodDays: Int = 5
    ): CyclePhase {
        val clampedTotal = totalCycleDays.coerceIn(21, 40)
        val clampedPeriod = periodDays.coerceIn(2, 9)
        // Luteal phase is physiologically the most constant (~12-14 days before next menses)
        val ovulationDay = (clampedTotal - 14).coerceAtLeast(clampedPeriod + 3)
        val ovulatoryStart = (ovulationDay - 1).coerceAtLeast(clampedPeriod + 1)
        val ovulatoryEnd = (ovulationDay + 2).coerceAtMost(clampedTotal - 6)

        return when {
            dayOfCycle <= clampedPeriod -> CyclePhase.MENSTRUAL
            dayOfCycle < ovulatoryStart -> CyclePhase.FOLLICULAR
            dayOfCycle <= ovulatoryEnd -> CyclePhase.OVULATORY
            else -> CyclePhase.LUTEAL
        }
    }

    /**
     * Computes the estimated cycle day and phase for a specific ISO date (`yyyy-MM-dd`)
     * using recorded period anchors, ensuring retrospective logs are attributed accurately.
     */
    fun cycleDayAndPhaseForDate(
        dateIso: String,
        periods: List<CyclePeriodEntity>,
        fallbackSnapshot: CycleSnapshot? = null
    ): Pair<Int, CyclePhase> {
        val sdf = isoFormat().apply { isLenient = false }
        val targetDate = runCatching { sdf.parse(dateIso.trim()) }.getOrNull()
        val sortedPeriods = periods.sortedByDescending { it.startDate }
        if (targetDate == null || sortedPeriods.isEmpty()) {
            val snap = fallbackSnapshot ?: calculateSnapshot(periods, emptyList())
            return snap.currentCycleDay to snap.currentPhase
        }

        val avgCycleLen = sortedPeriods.map { it.cycleLengthDays }.average().roundToInt().coerceIn(21, 40)
        val avgPeriodLen = sortedPeriods.map { it.periodLengthDays }.average().roundToInt().coerceIn(2, 9)
        val targetMidnight = toLocalMidnightMillis(targetDate)

        // Prefer the most recent period on or before dateIso; otherwise project backward from the earliest period.
        val anchor = sortedPeriods.firstOrNull { it.startDate <= dateIso.trim() } ?: sortedPeriods.last()
        val anchorDate = runCatching { sdf.parse(anchor.startDate) }.getOrNull()
        if (anchorDate == null) {
            val snap = fallbackSnapshot ?: calculateSnapshot(periods, emptyList())
            return snap.currentCycleDay to snap.currentPhase
        }

        val diffDays = daysBetweenMidnightMillis(toLocalMidnightMillis(anchorDate), targetMidnight)
        val cycleLen = anchor.cycleLengthDays.coerceIn(21, 40).takeIf { sortedPeriods.size == 1 } ?: avgCycleLen
        val modDay = ((diffDays % cycleLen) + cycleLen) % cycleLen
        val dayOfCycle = modDay + 1
        return dayOfCycle to phaseForDay(dayOfCycle, cycleLen, avgPeriodLen)
    }

    fun calculateSnapshot(
        periods: List<CyclePeriodEntity>,
        logs: List<CycleLogEntity>
    ): CycleSnapshot {
        val sdf = isoFormat()
        val todayDate = Date()
        val todayIso = sdf.format(todayDate)
        val sortedPeriods = periods.sortedByDescending { it.startDate }
        val latestPeriod = sortedPeriods.firstOrNull { it.startDate <= todayIso }

        val avgCycleLen = if (sortedPeriods.isNotEmpty()) {
            sortedPeriods.map { it.cycleLengthDays }.average().roundToInt().coerceIn(21, 40)
        } else {
            28
        }

        val avgPeriodLen = if (sortedPeriods.isNotEmpty()) {
            sortedPeriods.map { it.periodLengthDays }.average().roundToInt().coerceIn(2, 9)
        } else {
            5
        }

        val todayMidnight = toLocalMidnightMillis(todayDate)

        val currentCycleDay = if (latestPeriod != null) {
            val parsedStart = runCatching { sdf.parse(latestPeriod.startDate) }.getOrNull()
            if (parsedStart != null) {
                val startMidnight = toLocalMidnightMillis(parsedStart)
                val diffDays = daysBetweenMidnightMillis(startMidnight, todayMidnight)
                if (diffDays >= 0) {
                    (diffDays % avgCycleLen) + 1
                } else {
                    1
                }
            } else {
                1
            }
        } else {
            1
        }

        val currentPhase = phaseForDay(currentCycleDay, avgCycleLen, avgPeriodLen)
        val daysUntilNextPeriod = (avgCycleLen - currentCycleDay + 1).coerceIn(1, avgCycleLen)

        val nextPeriodCal = Calendar.getInstance().apply {
            timeInMillis = todayMidnight
            add(Calendar.DAY_OF_YEAR, daysUntilNextPeriod)
        }
        val nextPeriodDateFormatted = displayShortFormat().format(nextPeriodCal.time)

        val ovulationDay = (avgCycleLen - 14).coerceAtLeast(avgPeriodLen + 3)
        val fertileStart = (ovulationDay - 4).coerceAtLeast(avgPeriodLen + 1)
        val fertileEnd = (ovulationDay + 1).coerceAtMost(avgCycleLen - 5)
        val isFertile = currentCycleDay in fertileStart..fertileEnd

        // Cycle regularity & std dev from recorded periods
        val cycleStdDev: Float? = if (sortedPeriods.size >= 2) {
            val mean = sortedPeriods.map { it.cycleLengthDays.toDouble() }.average()
            val variance = sortedPeriods.map { (it.cycleLengthDays - mean).pow(2) }.average()
            sqrt(variance).toFloat()
        } else if (sortedPeriods.size == 1) {
            0f
        } else {
            null
        }

        val regularityPercent: Int? = cycleStdDev?.let { sd ->
            (100f - (sd * 6.5f)).roundToInt().coerceIn(55, 100)
        }

        // BBT biphasic thermal shift from real user logs
        val validBbtLogs = logs.filter { it.bbt in 35.0f..38.5f }
        val follBbts = validBbtLogs.filter {
            it.phase == CyclePhase.MENSTRUAL.name || it.phase == CyclePhase.FOLLICULAR.name
        }.map { it.bbt }
        val lutBbts = validBbtLogs.filter {
            it.phase == CyclePhase.OVULATORY.name || it.phase == CyclePhase.LUTEAL.name
        }.map { it.bbt }

        val bbtShift: Float? = if (follBbts.isNotEmpty() && lutBbts.isNotEmpty()) {
            (lutBbts.average() - follBbts.average()).toFloat()
        } else {
            null
        }
        val hasBiphasic = bbtShift != null && bbtShift >= 0.25f

        // Real anomaly detection
        val anomalyPair: Pair<AnomalyStatus, String> = when {
            sortedPeriods.isEmpty() && logs.isEmpty() -> {
                AnomalyStatus.INSUFFICIENT_DATA to
                    "Log your last period start date and daily symptoms to unlock clinical cycle regularity and thermal shift monitoring."
            }
            sortedPeriods.any { it.cycleLengthDays < 21 || it.cycleLengthDays > 35 } -> {
                AnomalyStatus.ATTENTION to
                    "One or more recorded cycles fall outside the typical 21–35 day clinical range (mean: $avgCycleLen days). Consider sharing your exported PDF with a clinician."
            }
            cycleStdDev != null && cycleStdDev > 4.0f -> {
                AnomalyStatus.ATTENTION to
                    "Cycle length variability is elevated (±${String.format(Locale.US, "%.1f", cycleStdDev)} days across ${sortedPeriods.size} cycles). Continue logging daily BBT and sleep quality."
            }
            logs.any { it.painLevel >= 8 } -> {
                AnomalyStatus.ATTENTION to
                    "Severe pain ratings (8+/10) were detected in your recent check-ins. Track triggers in Symptom Detective and discuss persistent pelvic pain with your OB-GYN."
            }
            else -> {
                val sdText = if (cycleStdDev != null) "±${String.format(Locale.US, "%.1f", cycleStdDev)}d variance" else "baseline active"
                AnomalyStatus.NORMAL to
                    "Mean cycle length ($avgCycleLen days, $sdText) and logged biomarkers are within standard clinical parameters. No irregular flags detected."
            }
        }

        return CycleSnapshot(
            currentCycleDay = currentCycleDay,
            averageCycleLength = avgCycleLen,
            averagePeriodLength = avgPeriodLen,
            currentPhase = currentPhase,
            daysUntilNextPeriod = daysUntilNextPeriod,
            nextPeriodDateFormatted = nextPeriodDateFormatted,
            fertileWindowStartDay = fertileStart,
            fertileWindowEndDay = fertileEnd,
            isInFertileWindow = isFertile,
            hasRecordedPeriods = sortedPeriods.isNotEmpty(),
            regularityScorePercent = regularityPercent,
            cycleStdDevDays = cycleStdDev,
            bbtShiftCelsius = bbtShift,
            hasConfirmedBiphasicShift = hasBiphasic,
            anomalyStatus = anomalyPair.first,
            anomalySummary = anomalyPair.second
        )
    }

    fun filterLogsByDays(logs: List<CycleLogEntity>, daysBack: Int): List<CycleLogEntity> {
        val sdf = isoFormat()
        val cutoffCal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -daysBack)
        }
        val cutoffStr = sdf.format(cutoffCal.time)
        return logs.filter { it.date >= cutoffStr }
    }

    fun moodToScore(mood: String): Int {
        return when {
            mood.contains("Radiant", ignoreCase = true) ||
                mood.contains("Vibrant", ignoreCase = true) ||
                mood.contains("High Drive", ignoreCase = true) -> 5
            mood.contains("Calm", ignoreCase = true) ||
                mood.contains("Balanced", ignoreCase = true) -> 4
            mood.contains("Sensitive", ignoreCase = true) -> 3
            mood.contains("Fatigued", ignoreCase = true) ||
                mood.contains("Low Battery", ignoreCase = true) ||
                mood.contains("Rest", ignoreCase = true) -> 2
            mood.contains("Anxious", ignoreCase = true) -> 1
            else -> 3
        }
    }

    fun sleepQualityLabel(rating: Int): String = when (rating) {
        1 -> "Restless"
        2 -> "Light"
        3 -> "Fair"
        4 -> "Good"
        5 -> "Restorative"
        else -> "Not logged"
    }

    @StringRes
    fun sleepQualityLabelResId(rating: Int): Int = when (rating) {
        1 -> R.string.sleep_restless
        2 -> R.string.sleep_light
        3 -> R.string.sleep_fair
        4 -> R.string.sleep_good
        5 -> R.string.sleep_restorative
        else -> R.string.sleep_not_logged
    }
}
