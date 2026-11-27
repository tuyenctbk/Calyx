package com.example

import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CyclePhase
import com.example.data.local.entities.CycleSymptom
import com.example.data.local.entities.DailySymptomLogEntity
import com.example.data.remote.AiExecutionTier
import com.example.data.remote.AiModelConfig
import com.example.data.remote.AiQuotaManager
import com.example.data.remote.AiQuotaSnapshot
import com.example.data.remote.AiTier
import com.example.data.remote.GeminiClient
import com.example.data.remote.HormonalWellnessService
import com.example.data.remote.UsageQuotaManager
import com.example.ui.components.QuotaBannerTone
import com.example.ui.components.PhaseAdvicePillar
import com.example.ui.components.buildPhaseInsightModel
import com.example.ui.components.buildThirtyDayMoodEnergySeries
import com.example.ui.components.resolveQuotaBannerModel
import com.example.util.AnomalyStatus
import com.example.util.CycleCalculator
import com.example.util.CyclePredictionEngine
import com.example.util.PredictionConfidence
import com.example.util.SeedPhraseGenerator
import com.example.util.VaultBackupPayload
import com.example.util.VaultCryptoUtil
import com.example.util.VoiceSymptomParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CycleCalculatorTest {

    @Test
    fun `cycle symptom entity stores normalized 1 to 5 ratings and notes`() {
        val symptom = CycleSymptom.validated(
            date = "2026-11-25",
            mood = 5,
            energy = 4,
            sleepQuality = 5,
            notes = "Deep sleep after magnesium and evening walk",
            customTags = "Magnesium, Strength Training"
        )

        assertEquals("2026-11-25", symptom.date)
        assertEquals(5, symptom.mood)
        assertEquals(4, symptom.energy)
        assertEquals(5, symptom.sleepQuality)
        assertEquals("Deep sleep after magnesium and evening walk", symptom.notes)
        assertEquals("Magnesium, Strength Training", symptom.customTags)

        // Verify out-of-bounds values clamp safely to 1..5
        val clamped = CycleSymptom.validated(
            date = "2026-11-26",
            mood = 9,
            energy = -2,
            sleepQuality = 0,
            notes = "  trimmed note  "
        )
        assertEquals(5, clamped.mood)
        assertEquals(1, clamped.energy)
        assertEquals(1, clamped.sleepQuality)
        assertEquals("trimmed note", clamped.notes)
    }

    @Test
    fun `daily symptom log entity preserves sleep quality energy mood and health metrics`() {
        val log = DailySymptomLogEntity(
            date = "2026-11-25",
            cycleDay = 12,
            mood = "Radiant",
            moodScore = 5,
            energyLevel = 9,
            sleepQuality = 5,
            sleepHours = 8.0f,
            physicalSymptoms = "Light Cramps, Clear Skin",
            painLevel = 1,
            flowIntensity = "None",
            bbt = 36.45f,
            hrv = 74,
            cervicalMucus = "Egg-White",
            digestiveSymptoms = "None",
            stressLevel = 2,
            notes = "Restorative sleep and peak follicular energy"
        )

        assertEquals("2026-11-25", log.date)
        assertEquals(12, log.cycleDay)
        assertEquals("Radiant", log.mood)
        assertEquals(5, log.moodScore)
        assertEquals(9, log.energyLevel)
        assertEquals(5, log.sleepQuality)
        assertEquals(8.0f, log.sleepHours, 0.01f)
        assertEquals(36.45f, log.bbt, 0.01f)
        assertEquals(74, log.hrv)
        assertEquals("Egg-White", log.cervicalMucus)
        assertTrue(log.isEncrypted)
    }

    @Test
    fun `aes 256 gcm vault backup encrypts roundtrips and rejects wrong phrase or tampering`() {
        val recoveryPhrase = SeedPhraseGenerator.generate24Words()
        val payload = VaultBackupPayload(
            logs = listOf(
                CycleLogEntity(
                    date = "2026-11-24",
                    phase = CyclePhase.FOLLICULAR.name,
                    bbt = 36.42f,
                    hrv = 68,
                    sleepHours = 7.5f,
                    sleepQuality = 4,
                    mood = "Radiant",
                    energyLevel = 8,
                    painLevel = 1,
                    symptoms = "Peak Focus, Caffeine",
                    notes = "Strong morning session"
                )
            ),
            periods = listOf(
                CyclePeriodEntity(
                    startDate = "2026-11-12",
                    endDate = "2026-11-16",
                    cycleLengthDays = 28,
                    periodLengthDays = 5
                )
            ),
            cycleSymptoms = listOf(
                CycleSymptom.validated(
                    date = "2026-11-24",
                    mood = 5,
                    energy = 4,
                    sleepQuality = 4,
                    notes = "Strong morning session",
                    customTags = "Caffeine"
                )
            ),
            customTags = listOf("Caffeine", "Magnesium")
        )

        val encrypted1 = VaultCryptoUtil.encryptBackup(payload, recoveryPhrase)
        val encrypted2 = VaultCryptoUtil.encryptBackup(payload, recoveryPhrase)

        assertTrue(encrypted1.startsWith("CALYX-VAULT-V2:"))
        // Random salt + IV ensures distinct ciphertext every time
        assertNotEquals(encrypted1, encrypted2)
        // Plaintext notes must never appear in ciphertext
        assertFalse(encrypted1.contains("Strong morning session"))

        val decrypted = VaultCryptoUtil.decryptBackup(encrypted1, recoveryPhrase)
        assertTrue(decrypted.isSuccess)
        val restored = decrypted.getOrThrow()
        assertEquals(1, restored.logs.size)
        assertEquals(1, restored.periods.size)
        assertEquals(1, restored.cycleSymptoms.size)
        assertEquals(5, restored.cycleSymptoms.first().mood)
        assertEquals(4, restored.cycleSymptoms.first().sleepQuality)
        assertEquals("Strong morning session", restored.cycleSymptoms.first().notes)

        // Wrong recovery phrase must fail GCM authentication
        val wrongPhraseResult = VaultCryptoUtil.decryptBackup(encrypted1, "wrong seed phrase words")
        assertTrue(wrongPhraseResult.isFailure)

        // Tampered ciphertext must fail GCM authentication
        val tampered = encrypted1.dropLast(2) + if (encrypted1.endsWith("AA")) "BB" else "AA"
        val tamperedResult = VaultCryptoUtil.decryptBackup(tampered, recoveryPhrase)
        assertTrue(tamperedResult.isFailure)
    }

    @Test
    fun `phase calculation adapts proportionally to custom cycle and period lengths`() {
        assertEquals(CyclePhase.MENSTRUAL, CycleCalculator.phaseForDay(3, totalCycleDays = 28, periodDays = 5))
        assertEquals(CyclePhase.FOLLICULAR, CycleCalculator.phaseForDay(9, totalCycleDays = 28, periodDays = 5))
        assertEquals(CyclePhase.OVULATORY, CycleCalculator.phaseForDay(14, totalCycleDays = 28, periodDays = 5))
        assertEquals(CyclePhase.LUTEAL, CycleCalculator.phaseForDay(22, totalCycleDays = 28, periodDays = 5))

        assertEquals(CyclePhase.FOLLICULAR, CycleCalculator.phaseForDay(14, totalCycleDays = 32, periodDays = 5))
        assertEquals(CyclePhase.OVULATORY, CycleCalculator.phaseForDay(18, totalCycleDays = 32, periodDays = 5))
        assertEquals(CyclePhase.LUTEAL, CycleCalculator.phaseForDay(26, totalCycleDays = 32, periodDays = 5))
    }

    @Test
    fun `empty snapshot reports insufficient data without fabricating metrics`() {
        val snapshot = CycleCalculator.calculateSnapshot(emptyList(), emptyList())
        assertEquals(AnomalyStatus.INSUFFICIENT_DATA, snapshot.anomalyStatus)
        assertFalse(snapshot.hasRecordedPeriods)
        assertNull(snapshot.regularityScorePercent)
        assertNull(snapshot.cycleStdDevDays)
        assertNull(snapshot.bbtShiftCelsius)
        assertFalse(snapshot.hasConfirmedBiphasicShift)
    }

    @Test
    fun `snapshot detects biphasic thermal shift and flags severe pain or irregular cycle length`() {
        val regularPeriods = listOf(
            CyclePeriodEntity(startDate = "2026-10-01", endDate = "2026-10-05", cycleLengthDays = 28, periodLengthDays = 5),
            CyclePeriodEntity(startDate = "2026-09-03", endDate = "2026-09-07", cycleLengthDays = 29, periodLengthDays = 5)
        )
        val biphasicLogs = listOf(
            CycleLogEntity(date = "2026-10-08", phase = CyclePhase.FOLLICULAR.name, bbt = 36.30f, sleepQuality = 4, painLevel = 2),
            CycleLogEntity(date = "2026-10-19", phase = CyclePhase.LUTEAL.name, bbt = 36.70f, sleepQuality = 5, painLevel = 2)
        )

        val normalSnapshot = CycleCalculator.calculateSnapshot(regularPeriods, biphasicLogs)
        assertEquals(AnomalyStatus.NORMAL, normalSnapshot.anomalyStatus)
        assertTrue(normalSnapshot.hasConfirmedBiphasicShift)
        assertEquals(0.40f, normalSnapshot.bbtShiftCelsius ?: 0f, 0.01f)
        assertEquals(29, normalSnapshot.averageCycleLength)

        val severePainLogs = listOf(
            CycleLogEntity(date = "2026-10-02", phase = CyclePhase.MENSTRUAL.name, painLevel = 9, sleepQuality = 2)
        )
        val attentionSnapshot = CycleCalculator.calculateSnapshot(regularPeriods, severePainLogs)
        assertEquals(AnomalyStatus.ATTENTION, attentionSnapshot.anomalyStatus)
    }

    @Test
    fun `mood scores sleep quality labels and seed phrase hashing behave deterministically`() {
        assertEquals(5, CycleCalculator.moodToScore("Radiant"))
        assertEquals(4, CycleCalculator.moodToScore("Calm & Balanced"))
        assertEquals(2, CycleCalculator.moodToScore("Fatigued"))
        assertEquals(1, CycleCalculator.moodToScore("Anxious"))

        assertEquals("Restless", CycleCalculator.sleepQualityLabel(1))
        assertEquals("Restorative", CycleCalculator.sleepQualityLabel(5))
        assertEquals("Not logged", CycleCalculator.sleepQualityLabel(0))

        val words = SeedPhraseGenerator.generate24Words().split(" ")
        assertEquals(24, words.size)
        assertEquals(SeedPhraseGenerator.hashPin("4821"), SeedPhraseGenerator.hashPin("4821"))
        assertNotEquals(SeedPhraseGenerator.hashPin("4821"), SeedPhraseGenerator.hashPin("9910"))
    }

    @Test
    fun `voice symptom parser extracts mood energy sleep and custom tags locally`() {
        val availableTags = listOf("Caffeine", "Magnesium", "Strength Training", "Hydration")

        val highDay = VoiceSymptomParser.parseTranscript(
            transcript = "Feeling radiant and super energetic today! Slept great after magnesium and crushed a gym workout.",
            availableCustomTags = availableTags
        )
        assertEquals(5, highDay.detectedMood)
        assertEquals(5, highDay.detectedEnergy)
        assertEquals(5, highDay.detectedSleepQuality)
        assertTrue(highDay.detectedTags.contains("Magnesium"))
        assertTrue(highDay.detectedTags.contains("Strength Training"))

        val lowDay = VoiceSymptomParser.parseTranscript(
            transcript = "Anxious and drained after insomnia, had two cups of coffee",
            availableCustomTags = availableTags
        )
        assertEquals(1, lowDay.detectedMood)
        assertEquals(2, lowDay.detectedEnergy)
        assertEquals(1, lowDay.detectedSleepQuality)
        assertTrue(lowDay.detectedTags.contains("Caffeine"))

        val neutralDay = VoiceSymptomParser.parseTranscript(
            transcript = "Just checking in for Tuesday",
            availableCustomTags = availableTags
        )
        assertNull(neutralDay.detectedMood)
        assertNull(neutralDay.detectedEnergy)
        assertNull(neutralDay.detectedSleepQuality)
        assertTrue(neutralDay.detectedTags.isEmpty())
    }

    @Test
    fun `ai quota snapshot enforces 80 percent soft nudge grace credits and byok bypass`() {
        val healthy = AiQuotaSnapshot(
            diagnosticUsed = 2,
            consultationUsed = 1,
            insightUsed = 1,
            hasBundledKey = true,
            dailyAllowance = 10
        )
        assertEquals(4, healthy.totalUsedToday)
        assertEquals(6, healthy.remainingCredits)
        assertEquals(40, healthy.usagePercent)
        assertFalse(healthy.isSoftNudgeActive)
        assertFalse(healthy.isQuotaExhausted)
        assertFalse(healthy.shouldUseEcoLite)

        val softNudge = healthy.copy(consultationUsed = 5) // 8 / 10 = 80%
        assertEquals(80, softNudge.usagePercent)
        assertEquals(2, softNudge.remainingCredits)
        assertTrue(softNudge.isSoftNudgeActive)
        assertFalse(softNudge.isQuotaExhausted)
        assertTrue(softNudge.shouldUseEcoLite)

        val exhausted = healthy.copy(consultationUsed = 7) // 10 / 10
        assertEquals(0, exhausted.remainingCredits)
        assertTrue(exhausted.isQuotaExhausted)
        assertFalse(exhausted.isSoftNudgeActive)

        val withGrace = exhausted.copy(bonusGraceCredits = 3, graceClaimedToday = true) // 10 / 13 = 76%
        assertEquals(13, withGrace.effectiveDailyLimit)
        assertEquals(3, withGrace.remainingCredits)
        assertFalse(withGrace.isQuotaExhausted)

        val byokUser = exhausted.copy(hasByokKey = true)
        assertFalse(byokUser.isQuotaExhausted)
        assertFalse(byokUser.isSoftNudgeActive)
        assertFalse(byokUser.shouldUseEcoLite)
        assertTrue(byokUser.hasAnyCloudKey)
    }

    @Test
    fun `ai quota manager fingerprint dedup cache and midnight countdown are deterministic`() {
        val fp1 = AiQuotaManager.fingerprint("CONSULT", "Why am I tired?", "phase=LUTEAL")
        val fp2 = AiQuotaManager.fingerprint("CONSULT", "Why am I tired?", "phase=LUTEAL")
        val fp3 = AiQuotaManager.fingerprint("CONSULT", "Different question", "phase=LUTEAL")

        assertEquals(fp1, fp2)
        assertNotEquals(fp1, fp3)

        AiQuotaManager.putCachedResponse(fp1, "Cached clinical insight")
        assertEquals("Cached clinical insight", AiQuotaManager.getCachedResponse(fp1))
        assertNull(AiQuotaManager.getCachedResponse(fp3))

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals("3h 30m", AiQuotaManager.timeUntilMidnightResetFormatted(cal.timeInMillis))
    }

    @Test
    fun `usage quota manager resolves standard eco lite and local fallback tiers per playbook`() {
        val standardSnap = AiQuotaSnapshot(
            diagnosticUsed = 3,
            consultationUsed = 1,
            insightUsed = 1, // 5/10 = 50% (< 80%)
            hasBundledKey = true,
            dailyAllowance = 10
        )
        assertEquals(AiTier.STANDARD, UsageQuotaManager.resolveTier(standardSnap))
        assertEquals(AiModelConfig.PRIMARY_REASONING_MODEL, AiModelConfig.modelForTier(AiTier.STANDARD))
        assertEquals(AiExecutionTier.TIER_1_PRIMARY, UsageQuotaManager.executionTierFor(AiTier.STANDARD, isByok = false))

        // 429 cascade steps down Standard -> Eco Lite
        assertEquals(AiTier.ECO_LITE, UsageQuotaManager.resolveTier(standardSnap, forceRateLimitCascade = true))
        assertEquals(AiModelConfig.ECONOMY_LITE_MODEL, AiModelConfig.modelForTier(AiTier.ECO_LITE))

        // >= 80% usage activates Eco Lite automatically
        val eightyPercentSnap = standardSnap.copy(consultationUsed = 4) // 8/10 = 80%
        assertEquals(AiTier.ECO_LITE, UsageQuotaManager.resolveTier(eightyPercentSnap))
        assertEquals(AiExecutionTier.TIER_2_ECO_LITE, UsageQuotaManager.executionTierFor(AiTier.ECO_LITE, isByok = false))

        // Manual Eco Lite toggle activates Eco Lite even at 0% usage
        val ecoToggleSnap = standardSnap.copy(diagnosticUsed = 0, consultationUsed = 0, insightUsed = 0, ecoLiteMode = true)
        assertEquals(AiTier.ECO_LITE, UsageQuotaManager.resolveTier(ecoToggleSnap))

        // 0 remaining credits falls back to Local Deterministic Engine
        val exhaustedSnap = standardSnap.copy(consultationUsed = 6) // 10/10
        assertEquals(AiTier.LOCAL_FALLBACK, UsageQuotaManager.resolveTier(exhaustedSnap))
        assertNull(AiModelConfig.modelForTier(AiTier.LOCAL_FALLBACK))
        assertEquals(AiExecutionTier.TIER_3_LOCAL_REFLEX, UsageQuotaManager.executionTierFor(AiTier.LOCAL_FALLBACK, isByok = false))

        // Missing cloud key falls back to Local Deterministic Engine
        val noKeySnap = standardSnap.copy(hasBundledKey = false, hasByokKey = false)
        assertEquals(AiTier.LOCAL_FALLBACK, UsageQuotaManager.resolveTier(noKeySnap))

        // BYOK bypasses quota cap back to Standard (unless user manually toggles Eco Lite)
        val byokSnap = exhaustedSnap.copy(hasByokKey = true, ecoLiteMode = false)
        assertEquals(AiTier.STANDARD, UsageQuotaManager.resolveTier(byokSnap))
        assertEquals(AiExecutionTier.BYOK_PRIMARY, UsageQuotaManager.executionTierFor(AiTier.STANDARD, isByok = true))
    }

    @Test
    fun `usage quota banner resolves blue and amber pill tones accurately across states`() {
        val healthy = AiQuotaSnapshot(
            diagnosticUsed = 2,
            consultationUsed = 1,
            insightUsed = 1, // 4/10 = 40%
            hasBundledKey = true,
            dailyAllowance = 10
        )
        val healthyBanner = resolveQuotaBannerModel(healthy, resetCountdown = "4h 10m")
        assertEquals(QuotaBannerTone.BLUE, healthyBanner.tone)
        assertEquals("6/10 AI credits left", healthyBanner.title)
        assertFalse(healthyBanner.showQuickEcoLiteAction)

        val nudge = healthy.copy(consultationUsed = 5) // 8/10 = 80%
        val nudgeBanner = resolveQuotaBannerModel(nudge, resetCountdown = "4h 10m")
        assertEquals(QuotaBannerTone.AMBER, nudgeBanner.tone)
        assertTrue(nudgeBanner.title.contains("2 of 10 AI credits left"))
        assertTrue(nudgeBanner.showQuickEcoLiteAction)

        val ecoActive = healthy.copy(ecoLiteMode = true)
        val ecoBanner = resolveQuotaBannerModel(ecoActive, resetCountdown = "4h 10m")
        assertEquals(QuotaBannerTone.AMBER, ecoBanner.tone)
        assertEquals("Eco Lite", ecoBanner.badgeLabel)
        assertFalse(ecoBanner.showQuickEcoLiteAction)

        val exhausted = healthy.copy(consultationUsed = 7) // 10/10
        val exhaustedBanner = resolveQuotaBannerModel(exhausted, resetCountdown = "4h 10m")
        assertEquals(QuotaBannerTone.AMBER, exhaustedBanner.tone)
        assertTrue(exhaustedBanner.title.startsWith("0 of 10"))

        val byok = exhausted.copy(hasByokKey = true)
        val byokBanner = resolveQuotaBannerModel(byok, resetCountdown = "4h 10m")
        assertEquals(QuotaBannerTone.BLUE, byokBanner.tone)
        assertEquals("BYOK", byokBanner.badgeLabel)

        val localOnly = healthy.copy(hasBundledKey = false, hasByokKey = false)
        val localBanner = resolveQuotaBannerModel(localOnly, resetCountdown = "4h 10m")
        assertEquals(QuotaBannerTone.BLUE, localBanner.tone)
        assertEquals("Local AI", localBanner.badgeLabel)
    }

    @Test
    fun `thirty day mood energy series filters trailing 30 days and computes chronological stats`() {
        val entries = listOf(
            // Outside 30-day window ending 2026-11-25 (window starts 2026-10-27)
            CycleSymptom.validated(date = "2026-10-20", mood = 1, energy = 1, sleepQuality = 2, notes = "Too old"),
            // Unsorted entries inside 30-day window
            CycleSymptom.validated(date = "2026-11-25", mood = 5, energy = 4, sleepQuality = 5, notes = "Peak day"),
            CycleSymptom.validated(date = "2026-10-27", mood = 2, energy = 3, sleepQuality = 3, notes = "Window start"),
            CycleSymptom.validated(date = "2026-11-10", mood = 4, energy = 5, sleepQuality = 4, notes = "Mid-cycle")
        )

        val result = buildThirtyDayMoodEnergySeries(entries, referenceDateIso = "2026-11-25")

        assertEquals("2026-10-27", result.windowStartDate)
        assertEquals("2026-11-25", result.windowEndDate)
        assertEquals(3, result.points.size)
        assertEquals(listOf("2026-10-27", "2026-11-10", "2026-11-25"), result.points.map { it.date })
        assertEquals(0, result.points.first().dayIndexFromStart)
        assertEquals(29, result.points.last().dayIndexFromStart)
        assertEquals(11f / 3f, result.averageMood ?: 0f, 0.01f)
        assertEquals(4.0f, result.averageEnergy ?: 0f, 0.01f)
        assertEquals(3, result.moodDelta)   // 5 - 2
        assertEquals(1, result.energyDelta) // 4 - 3
    }

    @Test
    fun `local cycle prediction engine returns baseline forecast on empty history with zero tokens`() {
        val result = CyclePredictionEngine.predict(
            symptoms = emptyList(),
            periods = emptyList(),
            referenceDateIso = "2026-11-25"
        )

        assertEquals(PredictionConfidence.BASELINE, result.confidenceTier)
        assertEquals(35, result.confidencePercent)
        assertEquals(28, result.estimatedCycleLengthDays)
        assertEquals(0, result.cloudTokensUsed)
        assertFalse(result.isPeriodAnchored)
    }

    @Test
    fun `local cycle prediction engine infers cycle length and next phase from cycle symptoms alone`() {
        val symptoms = listOf(
            // Trough cluster 1 (menstrual onset signature on 2026-10-16)
            CycleSymptom.validated(date = "2026-10-16", mood = 2, energy = 1, sleepQuality = 2, notes = "Cramps and low energy"),
            CycleSymptom.validated(date = "2026-10-17", mood = 2, energy = 2, sleepQuality = 2, notes = "Heavy flow day 2"),
            // Mid-cycle bounce
            CycleSymptom.validated(date = "2026-10-29", mood = 5, energy = 5, sleepQuality = 5, notes = "Radiant peak energy"),
            // Trough cluster 2 (29 days later on 2026-11-14)
            CycleSymptom.validated(date = "2026-11-14", mood = 2, energy = 2, sleepQuality = 2, notes = "Menstrual cramps"),
            // Rising follicular trajectory approaching ovulation
            CycleSymptom.validated(date = "2026-11-23", mood = 4, energy = 4, sleepQuality = 4, notes = "Steady focus"),
            CycleSymptom.validated(date = "2026-11-24", mood = 4, energy = 4, sleepQuality = 4, notes = "Strong morning"),
            CycleSymptom.validated(date = "2026-11-25", mood = 4, energy = 5, sleepQuality = 5, notes = "High vitality")
        )

        val prediction = CyclePredictionEngine.predict(
            symptoms = symptoms,
            periods = emptyList(),
            referenceDateIso = "2026-11-25"
        )

        assertFalse(prediction.isPeriodAnchored)
        assertEquals(29, prediction.estimatedCycleLengthDays)
        assertEquals(12, prediction.currentCycleDay)
        assertEquals(CyclePhase.FOLLICULAR, prediction.predictedCurrentPhase)
        assertEquals(CyclePhase.OVULATORY, prediction.nextPhase)
        assertEquals(2, prediction.daysUntilNextPhase)
        assertEquals("2026-11-27", prediction.nextPhaseDateIso)
        assertEquals(0, prediction.cloudTokensUsed)
        assertNotEquals(PredictionConfidence.BASELINE, prediction.confidenceTier)
        assertEquals(7, prediction.symptomRecordsAnalyzed)
    }

    @Test
    fun `local cycle prediction engine applies late luteal symptom dip acceleration and powers zero token forecast answer`() {
        val periods = listOf(
            CyclePeriodEntity(startDate = "2026-10-04", endDate = "2026-10-08", cycleLengthDays = 28, periodLengthDays = 5),
            CyclePeriodEntity(startDate = "2026-11-01", endDate = "2026-11-05", cycleLengthDays = 28, periodLengthDays = 5)
        )
        // Reference date 2026-11-25 is Cycle Day 25 of 28 (baseDaysToPeriod = 4); late-luteal PMS dip shifts onset -2d
        val symptoms = listOf(
            CycleSymptom.validated(date = "2026-11-23", mood = 2, energy = 2, sleepQuality = 2, notes = "Bloating and headache", customTags = "PMS"),
            CycleSymptom.validated(date = "2026-11-24", mood = 2, energy = 2, sleepQuality = 2, notes = "Fatigue and tender mood", customTags = "PMS"),
            CycleSymptom.validated(date = "2026-11-25", mood = 2, energy = 1, sleepQuality = 2, notes = "Anxious and drained", customTags = "PMS")
        )

        val prediction = CyclePredictionEngine.predict(
            symptoms = symptoms,
            periods = periods,
            referenceDateIso = "2026-11-25"
        )

        assertTrue(prediction.isPeriodAnchored)
        assertEquals(25, prediction.currentCycleDay)
        assertEquals(CyclePhase.LUTEAL, prediction.predictedCurrentPhase)
        assertEquals(CyclePhase.MENSTRUAL, prediction.nextPhase)
        assertEquals(2, prediction.daysUntilNextPeriod)
        assertEquals("2026-11-27", prediction.predictedNextPeriodDateIso)
        assertEquals(0, prediction.cloudTokensUsed)
        assertTrue(prediction.primarySignal.contains("-2d"))

        val localAnswer = GeminiClient.generateLocalAnswer(
            question = "When is my next period and next phase?",
            logs = emptyList(),
            periods = periods,
            cycleSymptoms = symptoms
        )
        assertTrue(localAnswer.contains("0 Cloud Tokens"))
        assertTrue(localAnswer.contains("Next Phase:"))
        assertTrue(localAnswer.contains("Next Period Window:"))
    }

    @Test
    fun `phase insight model builds tailored health fitness and nutrition guidance across phases`() {
        val periods = listOf(
            CyclePeriodEntity(startDate = "2026-11-01", endDate = "2026-11-05", cycleLengthDays = 28, periodLengthDays = 5)
        )

        // Day 2 -> MENSTRUAL
        val menstrualPred = CyclePredictionEngine.predict(emptyList(), periods, referenceDateIso = "2026-11-02")
        val menstrualModel = buildPhaseInsightModel(menstrualPred)
        assertEquals(CyclePhase.MENSTRUAL, menstrualModel.phase)
        assertEquals(0, menstrualModel.cloudTokensUsed)
        assertEquals(PhaseAdvicePillar.HEALTH, menstrualModel.health.pillar)
        assertTrue(menstrualModel.fitness.badge.contains("Low Impact"))
        assertTrue(menstrualModel.nutrition.actionItems.any { it.contains("iron", ignoreCase = true) })
        assertTrue(menstrualModel.nutrition.footerCallout.contains("Flax + Pumpkin"))

        // Day 9 -> FOLLICULAR with low energy symptom adaptation
        val follicularPred = CyclePredictionEngine.predict(emptyList(), periods, referenceDateIso = "2026-11-09")
        val lowEnergySymptoms = listOf(
            CycleSymptom.validated(date = "2026-11-08", mood = 3, energy = 2, sleepQuality = 2, notes = "Tired after late night"),
            CycleSymptom.validated(date = "2026-11-09", mood = 3, energy = 2, sleepQuality = 2, notes = "Still recovering")
        )
        val follicularLowEnergy = buildPhaseInsightModel(follicularPred, lowEnergySymptoms)
        assertEquals(CyclePhase.FOLLICULAR, follicularLowEnergy.phase)
        assertEquals("Measured Build", follicularLowEnergy.fitness.badge)
        assertTrue(follicularLowEnergy.fitness.summary.contains("2.0/5"))
        assertTrue(follicularLowEnergy.nutrition.actionItems.any { it.contains("fermented", ignoreCase = true) })

        // Day 14 -> OVULATORY (high energy default)
        val ovulatoryPred = CyclePredictionEngine.predict(emptyList(), periods, referenceDateIso = "2026-11-14")
        val ovulatoryModel = buildPhaseInsightModel(ovulatoryPred)
        assertEquals(CyclePhase.OVULATORY, ovulatoryModel.phase)
        assertEquals("Peak Output", ovulatoryModel.fitness.badge)
        assertTrue(ovulatoryModel.nutrition.actionItems.any { it.contains("broccoli", ignoreCase = true) })

        // Day 27 -> LUTEAL with imminent transition (daysUntilNextPhase <= 2)
        val lutealPred = CyclePredictionEngine.predict(emptyList(), periods, referenceDateIso = "2026-11-27")
        val lutealModel = buildPhaseInsightModel(lutealPred)
        assertEquals(CyclePhase.LUTEAL, lutealModel.phase)
        assertTrue(lutealModel.transitionBanner.contains("begin phase prep"))
        assertTrue(lutealModel.fitness.actionItems.any { it.contains("Zone 2", ignoreCase = true) })
        assertTrue(lutealModel.nutrition.footerCallout.contains("Sesame + Sunflower"))
    }

    @Test
    fun `daysBetweenMidnightMillis handles spring forward and fall back DST transitions without drift`() {
        val base = 1_700_000_000_000L
        val springForward23Hours = base + (23L * 60L * 60L * 1000L)
        val fallBack25Hours = base + (25L * 60L * 60L * 1000L)
        val exactDay = base + (24L * 60L * 60L * 1000L)

        assertEquals(1, CycleCalculator.daysBetweenMidnightMillis(base, springForward23Hours))
        assertEquals(1, CycleCalculator.daysBetweenMidnightMillis(base, fallBack25Hours))
        assertEquals(1, CycleCalculator.daysBetweenMidnightMillis(base, exactDay))
        assertEquals(0, CycleCalculator.daysBetweenMidnightMillis(base, base))
    }

    @Test
    fun `cycleDayAndPhaseForDate accurately computes retrospective dates and ignores future period anchors`() {
        val periods = listOf(
            CyclePeriodEntity(startDate = "2026-11-01", endDate = "2026-11-05", cycleLengthDays = 28, periodLengthDays = 5),
            CyclePeriodEntity(startDate = "2099-01-01", endDate = "2099-01-05", cycleLengthDays = 28, periodLengthDays = 5)
        )

        val (day3, phase3) = CycleCalculator.cycleDayAndPhaseForDate("2026-11-03", periods)
        assertEquals(3, day3)
        assertEquals(CyclePhase.MENSTRUAL, phase3)

        val (day10, phase10) = CycleCalculator.cycleDayAndPhaseForDate("2026-11-10", periods)
        assertEquals(10, day10)
        assertEquals(CyclePhase.FOLLICULAR, phase10)

        val (day14, phase14) = CycleCalculator.cycleDayAndPhaseForDate("2026-11-14", periods)
        assertEquals(14, day14)
        assertEquals(CyclePhase.OVULATORY, phase14)

        val (day22, phase22) = CycleCalculator.cycleDayAndPhaseForDate("2026-11-22", periods)
        assertEquals(22, day22)
        assertEquals(CyclePhase.LUTEAL, phase22)

        // Prediction engine must anchor on 2026-11-01 rather than the future 2099-01-01 entry
        val pred = CyclePredictionEngine.predict(emptyList(), periods, referenceDateIso = "2026-11-14")
        assertTrue(pred.isPeriodAnchored)
        assertEquals(14, pred.currentCycleDay)
        assertEquals(CyclePhase.OVULATORY, pred.predictedCurrentPhase)
    }

    @Test
    fun `wellness service parser keeps body sentences mentioning sleep or nutrition and rounds sleep quality`() {
        val service = HormonalWellnessService()
        val aiResponse = """
            ### 1. Hormonal Status & Neurotransmitter Profile
            Progesterone rises gently while supporting calm mood and deeper sleep continuity.
            **2. Phase-Specific Nutrition:** Focus on magnesium-rich foods and complex carbs.
            • Add sweet potatoes and oats for steady energy.
            3. Adaptive Exercise & Adrenal Load
            Moderate Zone 2 cardio complements your nutrition plan without spiking cortisol.
            4. Sleep Architecture & Restorative Recovery
            Keep the bedroom cool below 19°C to protect REM sleep.
            5. Key Biomarker Correlation
            Your BBT shift confirms healthy post-ovulatory thermogenesis.
        """.trimIndent()

        val parsed = service.parseAiInsight(aiResponse, CyclePhase.LUTEAL, emptyList())
        assertTrue(parsed.hormonalStatus.contains("deeper sleep continuity"))
        assertTrue(parsed.nutritionGuidance.contains("magnesium-rich foods"))
        assertTrue(parsed.nutritionGuidance.contains("sweet potatoes"))
        assertTrue(parsed.fitnessRecommendation.contains("complements your nutrition plan"))
        assertTrue(parsed.sleepOptimization.contains("19°C"))
        assertTrue(parsed.keyBiomarkerAnalysis.contains("thermogenesis"))

        // Average sleep quality 4.8 should round to 5 (Restorative), not truncate to 4 (Good)
        val logs = listOf(
            CycleLogEntity(date = "2026-11-20", sleepQuality = 5),
            CycleLogEntity(date = "2026-11-21", sleepQuality = 5),
            CycleLogEntity(date = "2026-11-22", sleepQuality = 5),
            CycleLogEntity(date = "2026-11-23", sleepQuality = 5),
            CycleLogEntity(date = "2026-11-24", sleepQuality = 4)
        )
        val offline = service.getOfflineInsight(CyclePhase.FOLLICULAR, logs)
        assertTrue(offline.keyBiomarkerAnalysis.contains("4.8/5 (Restorative)"))
    }

    @Test
    fun `personalized health marker validation is locale safe and sanitizes invalid phase`() {
        val originalLocale = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("tr-TR"))
            val marker = com.example.data.local.entities.PersonalizedHealthMarkerEntity.validated(
                markerKey = "VITAMIN_D_LEVEL",
                displayName = "Vitamin D",
                category = com.example.data.local.entities.HealthMarkerCategory.NUTRIENT,
                numericValue = 45.2f,
                unit = "ng/mL",
                targetMin = 60f,
                targetMax = 30f,
                recordedDate = "2026-11-27",
                phase = "INVALID_PHASE"
            )
            assertEquals("vitamin_d_level", marker.markerKey)
            assertEquals(30f, marker.targetMin ?: 0f, 0.01f)
            assertEquals(60f, marker.targetMax ?: 0f, 0.01f)
            assertEquals(CyclePhase.FOLLICULAR.name, marker.phase)
        } finally {
            java.util.Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun `vault backup roundtrips personalized health markers and handles legacy payload without markers field`() {
        val phrase = SeedPhraseGenerator.generate24Words()
        val marker = com.example.data.local.entities.PersonalizedHealthMarkerEntity.validated(
            markerKey = "serum_ferritin",
            displayName = "Ferritin",
            category = com.example.data.local.entities.HealthMarkerCategory.NUTRIENT,
            numericValue = 52.5f,
            unit = "ng/mL",
            targetMin = 30f,
            targetMax = 100f,
            recordedDate = "2026-11-27",
            phase = CyclePhase.FOLLICULAR.name,
            isBaseline = true
        )
        val encrypted = VaultCryptoUtil.encryptBackup(
            VaultBackupPayload(personalizedHealthMarkers = listOf(marker)),
            phrase
        )
        val restored = VaultCryptoUtil.decryptBackup(encrypted, phrase).getOrThrow()
        assertEquals(1, restored.personalizedHealthMarkers.size)
        assertEquals("serum_ferritin", restored.personalizedHealthMarkers.first().markerKey)
        assertEquals(52.5f, restored.personalizedHealthMarkers.first().numericValue, 0.01f)

        // Legacy v2 payload omitting personalizedHealthMarkers must still decrypt cleanly
        val legacyJson = """{"version":2,"exportedAtMillis":1700000000,"logs":[],"periods":[],"cycleSymptoms":[],"customTags":["Magnesium"]}"""
        val legacyEncrypted = VaultCryptoUtil.encryptRawJson(legacyJson, phrase)
        val legacyRestored = VaultCryptoUtil.decryptBackup(legacyEncrypted, phrase).getOrThrow()
        assertTrue(legacyRestored.personalizedHealthMarkers.isEmpty())
        assertEquals(listOf("Magnesium"), legacyRestored.customTags)
    }
}
