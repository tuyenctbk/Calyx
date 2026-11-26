package com.example.data.remote

import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.util.CycleCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

data class HormonalWellnessInsight(
    val phaseOverview: String,
    val hormonalStatus: String,
    val nutritionGuidance: String,
    val fitnessRecommendation: String,
    val sleepOptimization: String,
    val keyBiomarkerAnalysis: String
)

class HormonalWellnessService {

    suspend fun generatePersonalizedInsights(
        currentPhase: CyclePhase,
        recentLogs: List<CycleLogEntity>,
        recentPeriods: List<CyclePeriodEntity>
    ): HormonalWellnessInsight = withContext(Dispatchers.IO) {
        val logSummary = recentLogs.take(14).joinToString("\n") {
            "Date: ${it.date}, Phase: ${it.phase}, BBT: ${it.bbt}°C, HRV: ${it.hrv}ms, Sleep: ${it.sleepHours}h (Quality ${it.sleepQuality}/5), Mood: ${it.mood}, Symptoms: ${it.symptoms}, Energy: ${it.energyLevel}/10"
        }.ifEmpty { "No daily logs recorded yet." }
        val periodSummary = recentPeriods.take(4).joinToString("\n") {
            "Start: ${it.startDate}, End: ${it.endDate}, CycleLength: ${it.cycleLengthDays}d, PeriodLength: ${it.periodLengthDays}d"
        }.ifEmpty { "Baseline 28-day cycle." }

        val prompt = """
            You are Calyx's Clinical Hormonal Wellness AI Consultant.
            Current User Phase: ${currentPhase.displayName} (${currentPhase.description})

            Cycle History:
            $periodSummary

            Recent Daily Biomarkers & Symptoms:
            $logSummary

            Provide a personalized, evidence-based hormonal wellness analysis in clear structured paragraphs covering:
            1. Hormonal Status & Neurotransmitter Profile
            2. Phase-Specific Nutrition & Micronutrients
            3. Adaptive Exercise & Adrenal Load
            4. Sleep Architecture & Restorative Recovery
            5. Key Biomarker Correlation (BBT, HRV & Sleep Quality analysis)

            Be empowering, medically rigorous, and actionable.
        """.trimIndent()

        val result = GeminiClient.executeTieredTextRequest(
            feature = AiFeature.WELLNESS_INSIGHT,
            fingerprintSeed = "insight:${currentPhase.name}:${recentLogs.size}:${recentLogs.firstOrNull()?.date}:${recentPeriods.size}",
            prompt = prompt,
            localFallbackProvider = { "" }
        )

        if (result.tier != AiExecutionTier.TIER_3_LOCAL_REFLEX && result.data.isNotBlank()) {
            parseAiInsight(result.data, currentPhase, recentLogs)
        } else {
            getOfflineInsight(currentPhase, recentLogs)
        }
    }

    internal fun parseAiInsight(
        aiText: String,
        currentPhase: CyclePhase,
        recentLogs: List<CycleLogEntity>
    ): HormonalWellnessInsight {
        val defaultInsight = getOfflineInsight(currentPhase, recentLogs)
        val lines = aiText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        var hormonalStatus = ""
        var nutritionGuidance = ""
        var fitnessRecommendation = ""
        var sleepOptimization = ""
        var keyBiomarkerAnalysis = ""

        fun appendToSection(section: Int, content: String) {
            val cleaned = content.trim()
            if (cleaned.isEmpty()) return
            when (section) {
                1 -> hormonalStatus = if (hormonalStatus.isEmpty()) cleaned else "$hormonalStatus $cleaned"
                2 -> nutritionGuidance = if (nutritionGuidance.isEmpty()) cleaned else "$nutritionGuidance\n$cleaned"
                3 -> fitnessRecommendation = if (fitnessRecommendation.isEmpty()) cleaned else "$fitnessRecommendation $cleaned"
                4 -> sleepOptimization = if (sleepOptimization.isEmpty()) cleaned else "$sleepOptimization $cleaned"
                5 -> keyBiomarkerAnalysis = if (keyBiomarkerAnalysis.isEmpty()) cleaned else "$keyBiomarkerAnalysis $cleaned"
            }
        }

        fun detectSectionHeader(rawLine: String): Pair<Int, String>? {
            val stripped = rawLine
                .removePrefix("###").removePrefix("##").removePrefix("#")
                .trim()
                .trim('*')
                .trim()
            val numberedMatch = Regex("^([1-5])[.)]\\s*(.*)$").find(stripped)
            if (numberedMatch != null) {
                val sec = numberedMatch.groupValues[1].toInt()
                val rest = numberedMatch.groupValues[2].trim('*').trim()
                val inlineBody = rest.substringAfter(":", missingDelimiterValue = "").trim()
                return sec to inlineBody
            }
            val isHeadingStyle = rawLine.startsWith("#") ||
                (rawLine.startsWith("**") && rawLine.endsWith("**")) ||
                (stripped.length <= 65 && !stripped.endsWith("."))
            if (!isHeadingStyle) return null
            val headingPrefix = stripped.substringBefore(":").trim()
            val inlineBody = stripped.substringAfter(":", missingDelimiterValue = "").trim()
            val matchedSection = when {
                headingPrefix.contains("Hormonal Status", ignoreCase = true) -> 1
                headingPrefix.contains("Nutrition", ignoreCase = true) -> 2
                headingPrefix.contains("Exercise", ignoreCase = true) ||
                    headingPrefix.contains("Fitness", ignoreCase = true) -> 3
                headingPrefix.contains("Sleep", ignoreCase = true) -> 4
                headingPrefix.contains("Biomarker", ignoreCase = true) -> 5
                else -> null
            }
            return matchedSection?.let { it to inlineBody }
        }

        var currentSection = 0
        for (line in lines) {
            val headerMatch = detectSectionHeader(line)
            if (headerMatch != null) {
                currentSection = headerMatch.first
                if (headerMatch.second.isNotEmpty()) {
                    appendToSection(currentSection, headerMatch.second)
                }
            } else {
                appendToSection(currentSection, line)
            }
        }

        return HormonalWellnessInsight(
            phaseOverview = "Personalized for ${currentPhase.displayName}",
            hormonalStatus = hormonalStatus.ifEmpty { defaultInsight.hormonalStatus },
            nutritionGuidance = nutritionGuidance.ifEmpty { defaultInsight.nutritionGuidance },
            fitnessRecommendation = fitnessRecommendation.ifEmpty { defaultInsight.fitnessRecommendation },
            sleepOptimization = sleepOptimization.ifEmpty { defaultInsight.sleepOptimization },
            keyBiomarkerAnalysis = keyBiomarkerAnalysis.ifEmpty { defaultInsight.keyBiomarkerAnalysis }
        )
    }

    fun getOfflineInsight(phase: CyclePhase, logs: List<CycleLogEntity>): HormonalWellnessInsight {
        val validHrvs = logs.map { it.hrv }.filter { it > 0 }
        val validSleeps = logs.map { it.sleepHours }.filter { it > 0f }
        val validQualities = logs.map { it.sleepQuality }.filter { it > 0 }
        val validBbts = logs.map { it.bbt }.filter { it > 0f }

        val personalBiomarkerSummary = buildString {
            if (validBbts.isNotEmpty()) append("Avg BBT ${String.format(Locale.US, "%.2f", validBbts.average())}°C")
            if (validHrvs.isNotEmpty()) {
                if (isNotEmpty()) append(" • ")
                append("HRV ${validHrvs.average().toInt()}ms")
            }
            if (validSleeps.isNotEmpty()) {
                if (isNotEmpty()) append(" • ")
                append("Sleep ${String.format(Locale.US, "%.1f", validSleeps.average())}h")
            }
            if (validQualities.isNotEmpty()) {
                if (isNotEmpty()) append(" • ")
                val avgQ = validQualities.average()
                append("Quality ${String.format(Locale.US, "%.1f", avgQ)}/5 (${CycleCalculator.sleepQualityLabel(avgQ.roundToInt().coerceIn(1, 5))})")
            }
        }.ifEmpty { "Log BBT, HRV, and sleep quality daily to personalize your biomarker correlations." }

        return when (phase) {
            CyclePhase.MENSTRUAL -> HormonalWellnessInsight(
                phaseOverview = "Rest & Rejuvenation • Basal Estrogen & Progesterone",
                hormonalStatus = "Both estrogen and progesterone are at their baseline nadir. The uterine lining is shedding and energy shifts inward toward immune and cellular recovery.",
                nutritionGuidance = "• Iron & Zinc rich foods (lentils, spinach, lean red meat)\n• Warm mineral-dense broths & stews\n• Anti-inflammatory turmeric & ginger tea\n• Seed cycling: 1 tbsp ground flax + pumpkin seeds daily",
                fitnessRecommendation = "Gentle walking, restorative yin yoga, and diaphragmatic breathwork. Avoid maximal HIIT to conserve adrenal recovery capacity.",
                sleepOptimization = "Target 8.0–8.5 hours. Lower core body temperature during menses supports deeper slow-wave restorative sleep.",
                keyBiomarkerAnalysis = "Physiological baseline: BBT ~36.2°C. Your logs: $personalBiomarkerSummary"
            )
            CyclePhase.FOLLICULAR -> HormonalWellnessInsight(
                phaseOverview = "Renewal & Cognitive Surge • Rising Estrogen (Estradiol)",
                hormonalStatus = "FSH stimulates follicle development while estradiol steadily climbs. Dopamine and serotonin sensitivity rise, boosting cognitive clarity and drive.",
                nutritionGuidance = "• Vibrant fermented foods (kimchi, kefir, sauerkraut)\n• Sprouted greens, broccoli sprouts & citrus for liver estrogen clearance\n• High-quality lean proteins to fuel muscle protein synthesis\n• Seed cycling: 1 tbsp ground flax + pumpkin seeds daily",
                fitnessRecommendation = "Ideal window for strength hypertrophy, progressive overload, and cardiovascular conditioning as glycogen storage peaks.",
                sleepOptimization = "Aim for 7.5–8.0 hours with morning natural sunlight exposure to anchor your circadian cortisol curve.",
                keyBiomarkerAnalysis = "Physiological baseline: steady low follicular BBT (~36.3–36.5°C). Your logs: $personalBiomarkerSummary"
            )
            CyclePhase.OVULATORY -> HormonalWellnessInsight(
                phaseOverview = "Peak Vitality & Social Fluency • LH Surge & Estrogen Peak",
                hormonalStatus = "Luteinizing Hormone surges alongside peak estradiol and a brief testosterone rise, elevating verbal fluency, confidence, and neuromuscular output.",
                nutritionGuidance = "• High-fiber cruciferous vegetables (cauliflower, kale, broccoli)\n• Berries, pomegranate & glutathione-rich avocados\n• Hydration with trace mineral electrolytes\n• Seed cycling: 1 tbsp ground flax + pumpkin seeds daily",
                fitnessRecommendation = "Peak power output window—well suited for personal records, sprinting, dynamic intervals, and social endurance sports.",
                sleepOptimization = "Core temperature begins shifting upward; keep your bedroom below 19°C (66°F) to protect overnight sleep continuity.",
                keyBiomarkerAnalysis = "Watch for a sustained +0.3°C to +0.5°C BBT thermal shift post-ovulation. Your logs: $personalBiomarkerSummary"
            )
            CyclePhase.LUTEAL -> HormonalWellnessInsight(
                phaseOverview = "Grounding & Deep Focus • Progesterone Dominance",
                hormonalStatus = "The corpus luteum secretes progesterone, promoting calm GABAergic tone while resting metabolic rate increases by 100–300 kcal/day.",
                nutritionGuidance = "• Complex low-glycemic carbs (sweet potatoes, oats, quinoa) to steady serotonin\n• Magnesium glycinate & vitamin B6 to ease PMS water retention\n• Dark cacao (>75%) and roasted root vegetables\n• Seed cycling: 1 tbsp ground sesame + sunflower seeds daily",
                fitnessRecommendation = "Pivot to steady-state Zone 2 cardio, Pilates, moderate resistance work, and outdoor walks to prevent cortisol overload.",
                sleepOptimization = "Progesterone elevates core body temperature (~+0.35°C), which can fragment REM sleep. Use cool bedding and 4-7-8 wind-down breathwork.",
                keyBiomarkerAnalysis = "Elevated luteal BBT (~36.7–37.0°C) with slightly lower resting HRV is normal. Your logs: $personalBiomarkerSummary"
            )
        }
    }
}
