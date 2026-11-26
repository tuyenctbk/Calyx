package com.example.data.remote

import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.util.CycleCalculator
import com.example.util.CyclePredictionEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GeminiPart(
    val text: String? = null
)

data class GeminiContent(
    val role: String? = null,
    val parts: List<GeminiPart>
)

data class GeminiRequest(
    val contents: List<GeminiContent>
)

data class GeminiCandidate(
    val content: GeminiContent?
)

data class GeminiResponse(
    val candidates: List<GeminiCandidate>?
)

data class DetectiveChatTurn(
    val isUser: Boolean,
    val text: String,
    val tierBadge: String? = null
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(35, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(35, TimeUnit.SECONDS)
        .build()

    val service: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    /**
     * Executes a 3-tier resilient AI request:
     * - Checks 45s SHA-256 fingerprint dedup cache first (0 tokens).
     * - Checks BYOK key or bundled key + daily quota ledger.
     * - Tier 1 (Primary Flash) -> auto-cascades to Tier 2 (Economy Flash-Lite) on HTTP 429 or Eco Lite Mode.
     * - Refunds credit on error and degrades gracefully to Tier 3 (Local Deterministic Engine).
     */
    suspend fun executeTieredTextRequest(
        feature: AiFeature,
        fingerprintSeed: String,
        prompt: String,
        localFallbackProvider: () -> String
    ): AiCallResult<String> = withContext(Dispatchers.IO) {
        val fp = AiQuotaManager.fingerprint(feature.name, fingerprintSeed)
        AiQuotaManager.getCachedResponse(fp)?.let { cached ->
            return@withContext AiCallResult(
                data = cached,
                tier = AiExecutionTier.CACHED_ZERO_TOKEN,
                statusNote = "Returned from 45s smart dedup cache (0 tokens)"
            )
        }

        val keyPair = AiQuotaManager.getActiveApiKey()
        if (keyPair == null) {
            return@withContext AiCallResult(
                data = localFallbackProvider(),
                tier = AiExecutionTier.TIER_3_LOCAL_REFLEX,
                statusNote = "Running locally with 0 cloud tokens (add free BYOK key in Haven for cloud AI)"
            )
        }

        val (apiKey, isByok) = keyPair
        // Capture pre-deduction snapshot so the final available credit resolves its true cloud tier
        // instead of seeing remainingCredits == 0 after deduction and misreporting TIER_3_LOCAL_REFLEX.
        val preAcquireSnap = AiQuotaManager.refreshSnapshot().copy(
            hasByokKey = isByok,
            hasBundledKey = AiQuotaManager.quotaState.value.hasBundledKey
        )
        if (!AiQuotaManager.tryAcquireCreditRemoteAware(feature, isByok)) {
            AiQuotaManager.recordFallbackCascade()
            return@withContext AiCallResult(
                data = localFallbackProvider(),
                tier = AiExecutionTier.TIER_3_LOCAL_REFLEX,
                quotaExhausted = true,
                statusNote = "Daily free cloud allowance reached — local clinical engine answered instantly"
            )
        }

        val rawTier = UsageQuotaManager.resolveTier(
            snapshot = preAcquireSnap,
            hasCloudKey = true
        )
        val resolvedTier = if (rawTier == AiTier.LOCAL_FALLBACK) AiTier.ECO_LITE else rawTier
        val primaryModel = AiModelConfig.modelForTier(resolvedTier)
            ?: AiModelConfig.ECONOMY_LITE_MODEL
        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt))))
        )

        try {
            val response = service.generateContent(primaryModel, apiKey, request)
            val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim()
            if (!text.isNullOrBlank()) {
                AiQuotaManager.putCachedResponse(fp, text)
                val tier = UsageQuotaManager.executionTierFor(resolvedTier, isByok)
                return@withContext AiCallResult(data = text, tier = tier)
            }
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                AiQuotaManager.refundCreditRemoteAware(feature)
            }
            throw e
        } catch (httpEx: HttpException) {
            // Auto-cascade from Tier 1 -> Tier 2 Economy Flash-Lite on HTTP 429 rate limit
            if (httpEx.code() == 429 && primaryModel != AiModelConfig.ECONOMY_LITE_MODEL) {
                AiQuotaManager.recordFallbackCascade()
                val liteTier = AiTier.ECO_LITE
                val liteModel = AiModelConfig.modelForTier(liteTier) ?: AiModelConfig.ECONOMY_LITE_MODEL
                try {
                    val liteResponse = service.generateContent(liteModel, apiKey, request)
                    val liteText = liteResponse.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim()
                    if (!liteText.isNullOrBlank()) {
                        AiQuotaManager.putCachedResponse(fp, liteText)
                        val tier = UsageQuotaManager.executionTierFor(liteTier, isByok)
                        return@withContext AiCallResult(
                            data = liteText,
                            tier = tier,
                            rateLimited = true,
                            statusNote = "Auto-switched to Eco Lite after rate limit"
                        )
                    }
                } catch (e: CancellationException) {
                    withContext(NonCancellable) {
                        AiQuotaManager.refundCreditRemoteAware(feature)
                    }
                    throw e
                } catch (_: Exception) {
                    // Fall through to Tier 3 refund + local reflex
                }
            }
            AiQuotaManager.refundCreditRemoteAware(feature)
            AiQuotaManager.recordFallbackCascade()
            return@withContext AiCallResult(
                data = localFallbackProvider(),
                tier = AiExecutionTier.TIER_3_LOCAL_REFLEX,
                rateLimited = httpEx.code() == 429,
                statusNote = if (httpEx.code() == 429) {
                    "Cloud rate limit (429) — credit refunded, local engine used"
                } else {
                    "Cloud temporarily unavailable — credit refunded, local engine used"
                }
            )
        } catch (_: Exception) {
            AiQuotaManager.refundCreditRemoteAware(feature)
            AiQuotaManager.recordFallbackCascade()
            return@withContext AiCallResult(
                data = localFallbackProvider(),
                tier = AiExecutionTier.TIER_3_LOCAL_REFLEX,
                statusNote = "Offline — credit refunded, local clinical engine active"
            )
        }

        AiQuotaManager.refundCreditRemoteAware(feature)
        AiCallResult(
            data = localFallbackProvider(),
            tier = AiExecutionTier.TIER_3_LOCAL_REFLEX
        )
    }

    suspend fun analyzeSymptomTriggersTiered(
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity> = emptyList(),
        cycleSymptoms: List<CycleSymptom> = emptyList()
    ): AiCallResult<String> {
        if (logs.isEmpty() && cycleSymptoms.isEmpty()) {
            return AiCallResult(
                data = generateLocalDiagnostic(logs, periods, cycleSymptoms),
                tier = AiExecutionTier.TIER_3_LOCAL_REFLEX
            )
        }
        val logSummaryText = formatLogsForPrompt(logs)
        val forecast = CyclePredictionEngine.predict(cycleSymptoms, periods)
        val prompt = """
            You are "The Detective", Calyx's clinical-grade predictive hormonal AI engine.
            Analyze the following cycle log data and identify hidden symptom correlations, triggers, and potential anomalies.

            Local Forecast Context:
            Current Phase: ${forecast.predictedCurrentPhase.displayName} (Day ${forecast.currentCycleDay}/${forecast.estimatedCycleLengthDays}), Next Phase: ${forecast.nextPhase.displayName} in ${forecast.daysUntilNextPhase}d (${forecast.nextPhaseDateFormatted}), Confidence: ${forecast.confidencePercent}%

            Cycle Data:
            $logSummaryText

            Format your response in 3 concise structured sections:
            1. Hidden Trigger Correlations (sleep quality/duration vs headaches, mood dips, custom tags, or pain)
            2. Biological Anomaly Check (BBT biphasic shift or cycle length variance)
            3. Personalized Phase Action Item (Nutrition, sleep, & cortisol management)

            Keep tone objective, concise, clinical-grade, and empowering.
        """.trimIndent()

        return executeTieredTextRequest(
            feature = AiFeature.DIAGNOSTIC,
            fingerprintSeed = "diag:${logs.size}:${logs.firstOrNull()?.date}:${logs.firstOrNull()?.timestamp}:${periods.size}:${cycleSymptoms.size}",
            prompt = prompt,
            localFallbackProvider = { generateLocalDiagnostic(logs, periods, cycleSymptoms) }
        )
    }

    suspend fun analyzeSymptomTriggers(
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity> = emptyList(),
        cycleSymptoms: List<CycleSymptom> = emptyList()
    ): String = analyzeSymptomTriggersTiered(logs, periods, cycleSymptoms).data

    suspend fun answerUserQuestionTiered(
        question: String,
        logs: List<CycleLogEntity>,
        recentHistory: List<DetectiveChatTurn> = emptyList(),
        periods: List<CyclePeriodEntity> = emptyList(),
        cycleSymptoms: List<CycleSymptom> = emptyList()
    ): AiCallResult<String> {
        if (isForecastQuestion(question)) {
            val localForecastAnswer = generateLocalForecastAnswer(cycleSymptoms, periods)
            return AiCallResult(
                data = localForecastAnswer,
                tier = AiExecutionTier.TIER_3_LOCAL_REFLEX,
                statusNote = "Forecasted locally by deterministic CyclePredictionEngine (0 cloud tokens)"
            )
        }

        val logSummaryText = formatLogsForPrompt(logs)
        val slidingContext = recentHistory
            .takeLast(AiModelConfig.MAX_SLIDING_WINDOW_TURNS)
            .joinToString("\n") { turn ->
                val speaker = if (turn.isUser) "User" else "Detective"
                "$speaker: ${turn.text.take(260)}"
            }

        val prompt = buildString {
            appendLine("""You are "The Detective", Calyx's clinical-grade hormonal health and cycle syncing AI engine.""")
            if (slidingContext.isNotBlank()) {
                appendLine("\nRecent Conversation (last ${AiModelConfig.MAX_SLIDING_WINDOW_TURNS} turns):")
                appendLine(slidingContext)
            }
            appendLine("\nCurrent Question: \"$question\"")
            appendLine("\nCompact Cycle Data Summary:")
            appendLine(logSummaryText)
            appendLine("\nProvide a concise, evidence-based, clinical-grade answer explaining the physiological mechanism and actionable guidance.")
        }.trim()

        return executeTieredTextRequest(
            feature = AiFeature.CONSULTATION,
            fingerprintSeed = "qa:${question.trim().lowercase()}:${logs.firstOrNull()?.date}:${recentHistory.size}:${cycleSymptoms.size}",
            prompt = prompt,
            localFallbackProvider = { generateLocalAnswer(question, logs, periods, cycleSymptoms) }
        )
    }

    suspend fun answerUserQuestion(
        question: String,
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity> = emptyList(),
        cycleSymptoms: List<CycleSymptom> = emptyList()
    ): String = answerUserQuestionTiered(question, logs, emptyList(), periods, cycleSymptoms).data

    fun generateLocalDiagnostic(
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity> = emptyList(),
        cycleSymptoms: List<CycleSymptom> = emptyList()
    ): String {
        val prediction = CyclePredictionEngine.predict(cycleSymptoms, periods)
        if (logs.isEmpty()) {
            return buildString {
                appendLine("1. Hidden Trigger Correlations")
                if (cycleSymptoms.isNotEmpty()) {
                    val avgMood = cycleSymptoms.map { it.mood }.average()
                    val avgEnergy = cycleSymptoms.map { it.energy }.average()
                    appendLine("• Analyzed ${cycleSymptoms.size} CycleSymptom log(s): mean mood ${String.format(Locale.US, "%.1f", avgMood)}/5, mean energy ${String.format(Locale.US, "%.1f", avgEnergy)}/5.")
                } else {
                    appendLine("• No daily symptom logs recorded yet. Record energy, mood, sleep quality, and physical symptoms for 3+ days to uncover personal trigger patterns.")
                }
                appendLine()
                appendLine("2. Local Deterministic Forecast (${prediction.confidencePercent}% Confidence • 0 Tokens)")
                appendLine("• Current: ${prediction.predictedCurrentPhase.displayName} (Day ${prediction.currentCycleDay}/${prediction.estimatedCycleLengthDays})")
                appendLine("• Next Phase: ${prediction.nextPhase.displayName} in ${prediction.daysUntilNextPhase} day(s) (${prediction.nextPhaseDateFormatted})")
                appendLine("• Next Period Est: ${prediction.predictedNextPeriodDateFormatted} (in ${prediction.daysUntilNextPeriod} day(s)) — ${prediction.primarySignal}")
                appendLine()
                appendLine("3. Recommended Starting Action")
                appendLine("• Tap 'Log Symptoms' on Blueprint to capture your daily check-in (mood, energy, sleep quality, and notes).")
            }.trim()
        }

        val snapshot = CycleCalculator.calculateSnapshot(periods, logs)
        val avgEnergy = logs.map { it.energyLevel }.average()
        val sleepLogs = logs.filter { it.sleepHours > 0f }
        val avgSleep = if (sleepLogs.isNotEmpty()) sleepLogs.map { it.sleepHours }.average() else null
        val qualityLogs = logs.filter { it.sleepQuality > 0 }
        val avgQuality = if (qualityLogs.isNotEmpty()) qualityLogs.map { it.sleepQuality }.average() else null
        val lowSleepSymptomDays = logs.count {
            (it.sleepHours in 0.1f..6.9f || it.sleepQuality in 1..2) &&
                (it.painLevel >= 3 || it.symptoms.contains("Headache", true) || it.symptoms.contains("Fatigue", true))
        }

        val topSymptoms = logs
            .flatMap { it.symptoms.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("Mucus:", true) }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(3)
            .joinToString(", ") { "${it.key} (${it.value}d)" }

        return buildString {
            appendLine("1. Hidden Trigger Correlations (${logs.size} logged days)")
            if (topSymptoms.isNotEmpty()) {
                appendLine("• Most frequent signals: $topSymptoms.")
            }
            if (lowSleepSymptomDays > 0) {
                appendLine("• Sleep-symptom link detected on $lowSleepSymptomDays day(s) where reduced sleep coincided with elevated discomfort or fatigue.")
            } else if (avgSleep != null || avgQuality != null) {
                val sleepStr = avgSleep?.let { "${String.format(Locale.US, "%.1f", it)}h avg" } ?: ""
                val qualStr = avgQuality?.let { "${String.format(Locale.US, "%.1f", it)}/5 quality" } ?: ""
                appendLine("• Sleep consistency: ${listOf(sleepStr, qualStr).filter { it.isNotEmpty() }.joinToString(" • ")} with ${String.format(Locale.US, "%.1f", avgEnergy)}/10 mean energy.")
            } else {
                appendLine("• Mean recorded energy is ${String.format(Locale.US, "%.1f", avgEnergy)}/10. Add sleep hours & quality to correlate recovery with mood.")
            }
            appendLine()
            appendLine("2. Biological Anomaly Check")
            appendLine("• ${snapshot.anomalySummary}")
            if (snapshot.bbtShiftCelsius != null) {
                val sign = if (snapshot.bbtShiftCelsius >= 0f) "+" else ""
                appendLine("• Measured BBT follicular-to-luteal shift: $sign${String.format(Locale.US, "%.2f", snapshot.bbtShiftCelsius)}°C.")
            } else {
                appendLine("• Continue logging morning BBT across follicular and luteal days to confirm a biphasic thermal shift.")
            }
            appendLine()
            appendLine("3. Personalized Phase Action (${snapshot.currentPhase.displayName})")
            appendLine(
                when (snapshot.currentPhase) {
                    CyclePhase.MENSTRUAL ->
                        "• Prioritize iron-rich warm meals, magnesium glycinate, hydration, and restorative mobility while hormone levels reset."
                    CyclePhase.FOLLICULAR ->
                        "• Leverage rising estradiol with progressive strength training, lean protein, fermented foods, and deep creative work."
                    CyclePhase.OVULATORY ->
                        "• Peak estrogen & luteinizing hormone support high-output workouts, social collaboration, and fiber-rich cruciferous greens."
                    CyclePhase.LUTEAL ->
                        "• Stabilize blood glucose with complex carbs and healthy fats; keep bedroom cool (<19°C) to protect progesterone-elevated sleep quality."
                }
            )
        }.trim()
    }

    fun generateLocalAnswer(
        question: String,
        logs: List<CycleLogEntity>,
        periods: List<CyclePeriodEntity> = emptyList(),
        cycleSymptoms: List<CycleSymptom> = emptyList()
    ): String {
        if (isForecastQuestion(question)) {
            return generateLocalForecastAnswer(cycleSymptoms, periods)
        }
        val q = question.lowercase()
        val avgSleep = logs.filter { it.sleepHours > 0f }.takeIf { it.isNotEmpty() }?.map { it.sleepHours }?.average()
        val avgQuality = logs.filter { it.sleepQuality > 0 }.takeIf { it.isNotEmpty() }?.map { it.sleepQuality }?.average()

        return when {
            q.contains("hrv") || q.contains("heart rate") ->
                "HRV & Autonomic Tone: During the late Luteal phase, progesterone elevation shifts your autonomic nervous system toward mild sympathetic dominance, often lowering baseline HRV by 8–15ms. Support parasympathetic recovery with slow exhale breathwork, magnesium glycinate, and a cool sleep environment (18°C)."
            q.contains("bbt") || q.contains("temperature") || q.contains("ovulat") ->
                "Biphasic BBT Shift: Ovulation is clinically supported when morning Basal Body Temperature shows a sustained elevation of +0.3°C to +0.5°C above the preceding follicular baseline, driven by thermogenic progesterone secretion from the corpus luteum."
            q.contains("migraine") || q.contains("headache") || q.contains("sleep") -> {
                val personalNote = if (avgSleep != null || avgQuality != null) {
                    val s = avgSleep?.let { "${String.format(Locale.US, "%.1f", it)}h" } ?: "—"
                    val sq = avgQuality?.let { "${String.format(Locale.US, "%.1f", it)}/5" } ?: "—"
                    " Your logged averages: $s duration, $sq sleep quality."
                } else ""
                "Sleep Quality & Pre-Menstrual Headaches: Estrogen withdrawal before menses sensitizes trigeminal vascular pathways. Maintaining steady sleep duration (7.5–8.5h) and restorative sleep quality helps buffer hypothalamic cortisol swings.$personalNote"
            }
            q.contains("seed") || q.contains("cycling") ->
                "Seed Cycling Protocol:\n• Follicular & Ovulatory (Days 1–14): 1 tbsp ground Flax + Pumpkin seeds daily (lignans & zinc to support balanced estrogen metabolism).\n• Luteal (Days 15–28): 1 tbsp ground Sesame + Sunflower seeds daily (selenium & vitamin E to support luteal phase balance)."
            q.contains("training") || q.contains("fitness") || q.contains("workout") || q.contains("hiit") ->
                "Phase-Adaptive Fitness: In Follicular and Ovulatory phases, rising estrogen supports glycogen utilization and strength output—ideal for heavy resistance and interval work. In Luteal and Menstrual phases, pivot toward Zone 2 cardio, Pilates, and mobility to protect recovery."
            q.contains("caffeine") || q.contains("coffee") || q.contains("anxiety") ->
                "Caffeine Clearance & Luteal Anxiety: Elevated luteal progesterone can slow liver CYP1A2 caffeine clearance, extending caffeine's half-life. Keeping intake under 150mg before 11 AM reduces afternoon jitteriness and protects deep sleep quality."
            else ->
                "Clinical Cycle Synchronization: Tracking energy, mood, sleep quality, BBT, and physical symptoms across Menstrual, Follicular, Ovulatory, and Luteal phases helps personalize nutrition, training load, and recovery pacing to your unique physiology."
        }
    }

    private fun isForecastQuestion(question: String): Boolean {
        val q = question.lowercase(Locale.US)
        return q.contains("next period") ||
            q.contains("next phase") ||
            q.contains("predict") ||
            q.contains("forecast") ||
            q.contains("when is my period") ||
            q.contains("cycle length")
    }

    private fun generateLocalForecastAnswer(
        cycleSymptoms: List<CycleSymptom>,
        periods: List<CyclePeriodEntity>
    ): String {
        val prediction = CyclePredictionEngine.predict(cycleSymptoms, periods)
        return buildString {
            appendLine("Local Deterministic Cycle Forecast (${prediction.confidencePercent}% ${prediction.confidenceTier.label} • 0 Cloud Tokens):")
            appendLine("• Current Phase: ${prediction.predictedCurrentPhase.displayName} (Day ${prediction.currentCycleDay} of ~${prediction.estimatedCycleLengthDays})")
            appendLine("• Next Phase: ${prediction.nextPhase.displayName} in ${prediction.daysUntilNextPhase} day(s) (${prediction.nextPhaseDateFormatted})")
            appendLine("• Next Period Window: ${prediction.predictedNextPeriodDateFormatted} (in ${prediction.daysUntilNextPeriod} day(s))")
            appendLine("• Rationale: ${prediction.primarySignal}")
        }.trim()
    }

    private fun formatLogsForPrompt(logs: List<CycleLogEntity>): String {
        if (logs.isEmpty()) return "No daily logs recorded yet."
        return logs.take(14).joinToString("\n") {
            "Date: ${it.date}, Phase: ${it.phase}, BBT: ${it.bbt}°C, HRV: ${it.hrv}ms, Sleep: ${it.sleepHours}h (Quality: ${it.sleepQuality}/5), Energy: ${it.energyLevel}/10, Pain: ${it.painLevel}/10, Mood: ${it.mood}, Symptoms: ${it.symptoms}"
        }
    }
}
