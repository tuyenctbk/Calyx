package com.example.util

import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class PredictionConfidence(val label: String) {
    HIGH("High Confidence"),
    MEDIUM("Moderate Confidence"),
    LOW("Early Pattern"),
    BASELINE("Baseline")
}

data class CyclePredictionResult(
    val predictedCurrentPhase: CyclePhase,
    val currentCycleDay: Int,
    val nextPhase: CyclePhase,
    val daysUntilNextPhase: Int,
    val nextPhaseDateIso: String,
    val nextPhaseDateFormatted: String,
    val daysUntilNextPeriod: Int,
    val predictedNextPeriodDateIso: String,
    val predictedNextPeriodDateFormatted: String,
    val estimatedCycleLengthDays: Int,
    val estimatedPeriodLengthDays: Int,
    val confidencePercent: Int,
    val confidenceTier: PredictionConfidence,
    val primarySignal: String,
    val detectedSignals: List<String>,
    val isPeriodAnchored: Boolean,
    val symptomRecordsAnalyzed: Int,
    val cloudTokensUsed: Int = 0
)

/**
 * Local-first, 100% deterministic cycle prediction engine.
 * Analyzes historical [CycleSymptom] Room entities (mood, energy, sleep quality, tags, notes)
 * alongside optional [CyclePeriodEntity] anchors to forecast the next cycle phase and period onset
 * entirely on-device with zero cloud tokens.
 */
object CyclePredictionEngine {

    private const val DAY_MS_DOUBLE = 86_400_000.0

    private fun daysBetween(startMidnightMs: Long, endMidnightMs: Long): Int =
        ((endMidnightMs - startMidnightMs) / DAY_MS_DOUBLE).roundToInt()

    private val menstrualKeywords = listOf("period", "flow", "cramp", "bleed", "menstrual", "spotting")
    private val ovulatoryKeywords = listOf("ovulat", "peak", "radiant", "egg-white", "libido")
    private val lutealKeywords = listOf("pms", "bloat", "tender", "headache", "migraine", "anxious", "irritable", "fatigue")

    private fun isoFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

    private fun shortDisplayFormat(): SimpleDateFormat =
        SimpleDateFormat("MMM dd", Locale.US)

    private fun midnightMillis(date: Date): Long {
        val cal = Calendar.getInstance().apply {
            time = date
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun parseMidnight(dateIso: String): Long? {
        val parsed = runCatching { isoFormat().parse(dateIso.trim()) }.getOrNull() ?: return null
        return midnightMillis(parsed)
    }

    private fun addDaysFormatted(baseMidnightMs: Long, daysToAdd: Int): Pair<String, String> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = baseMidnightMs
            add(Calendar.DAY_OF_YEAR, daysToAdd)
        }
        return isoFormat().format(cal.time) to shortDisplayFormat().format(cal.time)
    }

    private fun containsAnyKeyword(symptom: CycleSymptom, keywords: List<String>): Boolean {
        val text = "${symptom.notes} ${symptom.customTags}".lowercase(Locale.US)
        return keywords.any { text.contains(it) }
    }

    fun predict(
        symptoms: List<CycleSymptom>,
        periods: List<CyclePeriodEntity> = emptyList(),
        referenceDateIso: String? = null
    ): CyclePredictionResult {
        val todayMidnight = referenceDateIso?.let { parseMidnight(it) } ?: midnightMillis(Date())
        val todayIso = isoFormat().format(Date(todayMidnight))

        val sortedPeriodsAsc = periods
            .filter { parseMidnight(it.startDate) != null }
            .sortedBy { it.startDate }

        val validSymptomsAsc = symptoms
            .mapNotNull { s -> parseMidnight(s.date)?.let { ms -> s to ms } }
            .filter { (_, ms) -> ms <= todayMidnight }
            .sortedBy { it.second }

        val signals = mutableListOf<String>()

        // 1. Estimate period length from recorded periods (default 5 days)
        val estPeriodLength = if (sortedPeriodsAsc.isNotEmpty()) {
            sortedPeriodsAsc.map { it.periodLengthDays.coerceIn(2, 9) }.average().roundToInt().coerceIn(2, 9)
        } else {
            5
        }

        // 2. Detect recurring symptom trough clusters (potential menstrual onset signatures)
        val troughDatesMs = validSymptomsAsc
            .filter { (s, _) ->
                val composite = (s.mood.coerceIn(1, 5) + s.energy.coerceIn(1, 5) + s.sleepQuality.coerceIn(1, 5)) / 3.0
                containsAnyKeyword(s, menstrualKeywords) ||
                    composite <= 2.35 ||
                    (s.energy <= 2 && s.mood <= 2)
            }
            .map { it.second }

        val troughClusterStartsMs = mutableListOf<Long>()
        for (ms in troughDatesMs) {
            val prev = troughClusterStartsMs.lastOrNull()
            if (prev == null || daysBetween(prev, ms) > 5) {
                troughClusterStartsMs.add(ms)
            }
        }

        val symptomCycleGaps = troughClusterStartsMs
            .zipWithNext { a, b -> daysBetween(a, b) }
            .filter { it in 21..40 }

        val symptomInferredLength = if (symptomCycleGaps.isNotEmpty()) {
            symptomCycleGaps.average().roundToInt().coerceIn(21, 40)
        } else {
            null
        }

        // 3. Estimate cycle length (exponentially weighted recent periods + symptom spacing)
        val weightedPeriodLength: Int? = if (sortedPeriodsAsc.isNotEmpty()) {
            var weightedSum = 0.0
            var totalWeight = 0.0
            sortedPeriodsAsc.forEachIndexed { idx, period ->
                val w = 1.35.pow(idx.toDouble())
                weightedSum += period.cycleLengthDays.coerceIn(21, 40) * w
                totalWeight += w
            }
            (weightedSum / totalWeight).roundToInt().coerceIn(21, 40)
        } else {
            null
        }

        val estCycleLength = when {
            weightedPeriodLength != null && sortedPeriodsAsc.size >= 2 -> weightedPeriodLength
            weightedPeriodLength != null && symptomInferredLength != null ->
                ((weightedPeriodLength * 0.65) + (symptomInferredLength * 0.35)).roundToInt().coerceIn(21, 40)
            weightedPeriodLength != null -> weightedPeriodLength
            symptomInferredLength != null -> symptomInferredLength
            else -> 28
        }

        if (weightedPeriodLength != null) {
            signals.add("Weighted cycle length: ${estCycleLength}d across ${sortedPeriodsAsc.size} period(s)")
        } else if (symptomInferredLength != null) {
            signals.add("Symptom trough cadence estimates ${estCycleLength}d cycle length")
        }

        // 4. Analyze trailing 14 days of CycleSymptom records for phase signature & slope
        val recent14 = validSymptomsAsc
            .filter { (_, ms) -> daysBetween(ms, todayMidnight) in 0..13 }
            .map { it.first }
        val recentWindow = recent14.takeLast(3)
        val priorWindow = if (recent14.size > 3) recent14.dropLast(3).takeLast(4) else emptyList()

        val recentMoodAvg = if (recentWindow.isNotEmpty()) recentWindow.map { it.mood.coerceIn(1, 5) }.average() else null
        val recentEnergyAvg = if (recentWindow.isNotEmpty()) recentWindow.map { it.energy.coerceIn(1, 5) }.average() else null
        val recentSleepAvg = if (recentWindow.isNotEmpty()) recentWindow.map { it.sleepQuality.coerceIn(1, 5) }.average() else null

        val energySlope = if (recentEnergyAvg != null && priorWindow.isNotEmpty()) {
            recentEnergyAvg - priorWindow.map { it.energy.coerceIn(1, 5) }.average()
        } else 0.0
        val moodSlope = if (recentMoodAvg != null && priorWindow.isNotEmpty()) {
            recentMoodAvg - priorWindow.map { it.mood.coerceIn(1, 5) }.average()
        } else 0.0

        val hasRecentMenstrualTag = recentWindow.any { containsAnyKeyword(it, menstrualKeywords) }
        val hasRecentOvulatoryTag = recentWindow.any { containsAnyKeyword(it, ovulatoryKeywords) }
        val hasRecentLutealTag = recentWindow.any { containsAnyKeyword(it, lutealKeywords) }

        val symptomSuggestedPhase: CyclePhase? = if (recentWindow.isNotEmpty()) {
            val e = recentEnergyAvg ?: 3.0
            val m = recentMoodAvg ?: 3.0
            val s = recentSleepAvg ?: 3.0
            when {
                hasRecentMenstrualTag || (e <= 2.2 && m <= 2.6 && s <= 3.0) -> CyclePhase.MENSTRUAL
                hasRecentOvulatoryTag || (e >= 4.0 && m >= 4.0) -> CyclePhase.OVULATORY
                hasRecentLutealTag || (energySlope <= -0.45 && e <= 3.1) || (moodSlope <= -0.45 && s <= 2.8) -> CyclePhase.LUTEAL
                energySlope >= 0.35 || (e >= 3.2 && m >= 3.3) -> CyclePhase.FOLLICULAR
                else -> CyclePhase.LUTEAL
            }
        } else null

        if (validSymptomsAsc.isNotEmpty()) {
            val count30 = validSymptomsAsc.count { (_, ms) -> daysBetween(ms, todayMidnight) in 0..29 }
            signals.add("Analyzed $count30 CycleSymptom check-in(s) in past 30 days")
        }

        // 5. Anchor current cycle day & phase
        val latestPeriod = sortedPeriodsAsc.lastOrNull { p ->
            val ms = parseMidnight(p.startDate)
            ms != null && ms <= todayMidnight
        }
        val latestPeriodMs = latestPeriod?.let { parseMidnight(it.startDate) }
        val isPeriodAnchored = latestPeriodMs != null && latestPeriodMs <= todayMidnight

        val ovulationDay = (estCycleLength - 14).coerceAtLeast(estPeriodLength + 3)
        val ovulatoryStart = (ovulationDay - 1).coerceAtLeast(estPeriodLength + 1)
        val ovulatoryEnd = (ovulationDay + 2).coerceAtMost(estCycleLength - 6)

        val currentCycleDay: Int = when {
            isPeriodAnchored -> {
                val diff = daysBetween(latestPeriodMs!!, todayMidnight).coerceAtLeast(0)
                (diff % estCycleLength) + 1
            }
            troughClusterStartsMs.isNotEmpty() -> {
                val latestTroughMs = troughClusterStartsMs.last()
                val diff = daysBetween(latestTroughMs, todayMidnight).coerceAtLeast(0)
                (diff % estCycleLength) + 1
            }
            symptomSuggestedPhase != null -> {
                when (symptomSuggestedPhase) {
                    CyclePhase.MENSTRUAL -> (estPeriodLength / 2).coerceAtLeast(1)
                    CyclePhase.FOLLICULAR -> ((estPeriodLength + ovulatoryStart) / 2)
                    CyclePhase.OVULATORY -> ovulationDay
                    CyclePhase.LUTEAL -> ((ovulatoryEnd + 1 + estCycleLength) / 2)
                }
            }
            else -> 1
        }

        val currentPhase = if (isPeriodAnchored || troughClusterStartsMs.isNotEmpty()) {
            CycleCalculator.phaseForDay(currentCycleDay, estCycleLength, estPeriodLength)
        } else {
            symptomSuggestedPhase ?: CycleCalculator.phaseForDay(currentCycleDay, estCycleLength, estPeriodLength)
        }

        // 6. Compute pre-menstrual symptom adjustment (-2..0 days if late-luteal dip detected)
        var preMenstrualShiftDays = 0
        val baseDaysToPeriod = (estCycleLength - currentCycleDay + 1).coerceIn(1, estCycleLength)
        if (currentPhase == CyclePhase.LUTEAL && baseDaysToPeriod <= 6 && recentWindow.isNotEmpty()) {
            val e = recentEnergyAvg ?: 3.0
            val m = recentMoodAvg ?: 3.0
            val s = recentSleepAvg ?: 3.0
            if (hasRecentLutealTag && e <= 2.6 && m <= 2.8) {
                preMenstrualShiftDays = -2
                signals.add("Pre-menstrual mood/energy dip + tags indicate earlier onset (-2d)")
            } else if ((e <= 2.5 && m <= 2.8) || (energySlope <= -0.7 && s <= 2.6)) {
                preMenstrualShiftDays = -1
                signals.add("Late-luteal vitality decline tightened next period forecast (-1d)")
            }
        } else if (symptomSuggestedPhase != null && symptomSuggestedPhase == currentPhase && validSymptomsAsc.size >= 3) {
            signals.add("Recent mood & energy trajectory aligns with ${currentPhase.displayName}")
        } else if (symptomSuggestedPhase != null && validSymptomsAsc.size >= 3) {
            signals.add("Symptom profile leans ${symptomSuggestedPhase.displayName} (recent mood/energy trend)")
        }

        val adjustedDaysUntilPeriod = (baseDaysToPeriod + preMenstrualShiftDays).coerceIn(1, estCycleLength)

        // 7. Determine Next Cycle Phase transition
        val (nextPhase, rawDaysToNextPhase) = when (currentPhase) {
            CyclePhase.MENSTRUAL ->
                CyclePhase.FOLLICULAR to (estPeriodLength - currentCycleDay + 1).coerceAtLeast(1)
            CyclePhase.FOLLICULAR ->
                CyclePhase.OVULATORY to (ovulatoryStart - currentCycleDay).coerceAtLeast(1)
            CyclePhase.OVULATORY ->
                CyclePhase.LUTEAL to (ovulatoryEnd - currentCycleDay + 1).coerceAtLeast(1)
            CyclePhase.LUTEAL ->
                CyclePhase.MENSTRUAL to adjustedDaysUntilPeriod
        }
        val daysUntilNextPhase = rawDaysToNextPhase.coerceAtLeast(1)

        val (nextPhaseIso, nextPhaseFormatted) = addDaysFormatted(todayMidnight, daysUntilNextPhase)
        val (nextPeriodIso, nextPeriodFormatted) = addDaysFormatted(todayMidnight, adjustedDaysUntilPeriod)

        // 8. Deterministic Confidence Scoring (35..96)
        val countLast30 = validSymptomsAsc.count { (_, ms) -> daysBetween(ms, todayMidnight) in 0..29 }
        var confidence = 38
        confidence += (countLast30 * 2).coerceAtMost(32)
        confidence += (sortedPeriodsAsc.size * 7).coerceAtMost(21)
        if (symptomCycleGaps.isNotEmpty()) confidence += 5
        if (symptomSuggestedPhase == currentPhase) confidence += 5
        if (sortedPeriodsAsc.size >= 2) {
            val meanLen = sortedPeriodsAsc.map { it.cycleLengthDays.toDouble() }.average()
            val maxDiff = sortedPeriodsAsc.maxOf { abs(it.cycleLengthDays - meanLen) }
            if (maxDiff > 5.0) confidence -= 10
        }
        val finalConfidence = if (validSymptomsAsc.isEmpty() && sortedPeriodsAsc.isEmpty()) {
            35
        } else {
            confidence.coerceIn(40, 96)
        }

        val confidenceTier = when {
            validSymptomsAsc.isEmpty() && sortedPeriodsAsc.isEmpty() -> PredictionConfidence.BASELINE
            finalConfidence >= 80 -> PredictionConfidence.HIGH
            finalConfidence >= 60 -> PredictionConfidence.MEDIUM
            else -> PredictionConfidence.LOW
        }

        val primarySignal = when {
            validSymptomsAsc.isEmpty() && sortedPeriodsAsc.isEmpty() ->
                "Log daily mood & energy check-ins to train your local cycle predictor (0 cloud tokens)."
            signals.isNotEmpty() -> signals.last()
            else -> "Local cycle phase model active on $todayIso (0 cloud tokens)."
        }

        return CyclePredictionResult(
            predictedCurrentPhase = currentPhase,
            currentCycleDay = currentCycleDay,
            nextPhase = nextPhase,
            daysUntilNextPhase = daysUntilNextPhase,
            nextPhaseDateIso = nextPhaseIso,
            nextPhaseDateFormatted = nextPhaseFormatted,
            daysUntilNextPeriod = adjustedDaysUntilPeriod,
            predictedNextPeriodDateIso = nextPeriodIso,
            predictedNextPeriodDateFormatted = nextPeriodFormatted,
            estimatedCycleLengthDays = estCycleLength,
            estimatedPeriodLengthDays = estPeriodLength,
            confidencePercent = finalConfidence,
            confidenceTier = confidenceTier,
            primarySignal = primarySignal,
            detectedSignals = signals.ifEmpty { listOf("28-day baseline active until check-ins are logged") },
            isPeriodAnchored = isPeriodAnchored,
            symptomRecordsAnalyzed = validSymptomsAsc.size,
            cloudTokensUsed = 0
        )
    }
}
