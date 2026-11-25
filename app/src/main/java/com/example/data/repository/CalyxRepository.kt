package com.example.data.repository

import com.example.data.local.dao.CalyxDao
import com.example.data.local.dao.CycleSymptomDao
import com.example.data.local.dao.DailySymptomDao
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CycleSymptom
import com.example.data.local.entities.DailySymptomLogEntity
import com.example.data.local.entities.SecurityEntity
import com.example.util.CycleCalculator
import com.example.util.SeedPhraseGenerator
import com.example.util.VaultBackupPayload
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class CalyxRepository(
    private val dao: CalyxDao,
    private val symptomDao: DailySymptomDao? = null,
    private val cycleSymptomDao: CycleSymptomDao? = null
) {

    val allLogs: Flow<List<CycleLogEntity>> = dao.getAllLogs()
    val allPeriods: Flow<List<CyclePeriodEntity>> = dao.getAllPeriods()
    val securitySettings: Flow<SecurityEntity?> = dao.getSecuritySettings()
    val allSymptomLogs: Flow<List<DailySymptomLogEntity>> =
        symptomDao?.getAllSymptomLogs() ?: flowOf(emptyList())
    val allCycleSymptoms: Flow<List<CycleSymptom>> =
        cycleSymptomDao?.getAllCycleSymptoms() ?: flowOf(emptyList())
    val averageSleepQuality: Flow<Float?> =
        symptomDao?.getAverageSleepQuality() ?: flowOf(null)

    suspend fun getLogForDate(date: String): CycleLogEntity? = dao.getLogForDate(date)

    fun getLogsInRange(startDate: String, endDate: String): Flow<List<CycleLogEntity>> =
        dao.getLogsInRange(startDate, endDate)

    fun getLogsWithSymptom(symptom: String): Flow<List<CycleLogEntity>> =
        dao.getLogsWithSymptom(symptom)

    suspend fun insertLog(
        log: CycleLogEntity,
        cycleDay: Int = 1,
        cervicalMucus: String = "",
        customTags: String = ""
    ) {
        dao.insertLog(log)
        val moodScore = CycleCalculator.moodToScore(log.mood)
        val normalizedEnergy = ((log.energyLevel + 1) / 2).coerceIn(1, 5)
        val normalizedSleepQuality = if (log.sleepQuality in 1..5) log.sleepQuality else 3

        symptomDao?.let { sDao ->
            val existing = sDao.getSymptomLogForDateDirect(log.date)
            val symptomEntity = DailySymptomLogEntity(
                id = existing?.id ?: 0L,
                date = log.date,
                timestamp = log.timestamp,
                cycleDay = cycleDay,
                phase = log.phase,
                mood = log.mood,
                moodScore = moodScore,
                energyLevel = log.energyLevel,
                sleepQuality = if (log.sleepQuality > 0) log.sleepQuality else (existing?.sleepQuality ?: 3),
                sleepHours = log.sleepHours,
                physicalSymptoms = log.symptoms,
                painLevel = log.painLevel,
                flowIntensity = log.flow,
                bbt = log.bbt,
                hrv = log.hrv,
                cervicalMucus = cervicalMucus.ifEmpty { existing?.cervicalMucus ?: "" },
                digestiveSymptoms = existing?.digestiveSymptoms ?: "",
                stressLevel = existing?.stressLevel ?: 2,
                notes = log.notes,
                isEncrypted = true
            )
            sDao.insertSymptomLog(symptomEntity)
        }

        cycleSymptomDao?.let { csDao ->
            val existing = csDao.getCycleSymptomByDateDirect(log.date)
            val entry = CycleSymptom.validated(
                id = existing?.id ?: 0L,
                date = log.date,
                mood = moodScore,
                energy = normalizedEnergy,
                sleepQuality = if (log.sleepQuality in 1..5) normalizedSleepQuality else (existing?.sleepQuality ?: 3),
                notes = log.notes,
                customTags = customTags.ifEmpty { existing?.customTags ?: "" }
            )
            csDao.insertCycleSymptom(entry)
        }
    }

    suspend fun insertSymptomLog(symptomLog: DailySymptomLogEntity) {
        symptomDao?.insertSymptomLog(symptomLog)
    }

    suspend fun upsertCycleSymptom(
        symptom: CycleSymptom,
        defaultPhase: String = "FOLLICULAR",
        cycleDay: Int = 1
    ): Long {
        val existing = cycleSymptomDao?.getCycleSymptomByDateDirect(symptom.date)
        val validated = CycleSymptom.validated(
            id = existing?.id ?: symptom.id,
            date = symptom.date,
            mood = symptom.mood,
            energy = symptom.energy,
            sleepQuality = symptom.sleepQuality,
            notes = symptom.notes,
            customTags = symptom.customTags
        )
        val rowId = cycleSymptomDao?.insertCycleSymptom(validated) ?: -1L

        val moodLabel = when (validated.mood) {
            1 -> "Anxious"
            2 -> "Fatigued"
            3 -> "Sensitive"
            4 -> "Calm & Grounded"
            else -> "Radiant"
        }
        val mappedEnergy10 = (validated.energy * 2).coerceIn(1, 10)

        val existingCycleLog = dao.getLogForDate(validated.date)
        val mergedLog = (existingCycleLog ?: CycleLogEntity(
            date = validated.date,
            phase = defaultPhase
        )).copy(
            timestamp = validated.updatedAt,
            mood = moodLabel,
            energyLevel = mappedEnergy10,
            sleepQuality = validated.sleepQuality,
            symptoms = if (validated.customTags.isNotBlank()) {
                val existingParts = existingCycleLog?.symptoms.orEmpty()
                    .split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val newParts = validated.customTags
                    .split(",").map { it.trim() }.filter { it.isNotEmpty() }
                (existingParts + newParts).distinct().joinToString(", ")
            } else {
                existingCycleLog?.symptoms.orEmpty()
            },
            notes = validated.notes
        )
        dao.insertLog(mergedLog)

        symptomDao?.let { sDao ->
            val existingDaily = sDao.getSymptomLogForDateDirect(validated.date)
            val dailyEntity = DailySymptomLogEntity(
                id = existingDaily?.id ?: 0L,
                date = validated.date,
                timestamp = validated.updatedAt,
                cycleDay = existingDaily?.cycleDay ?: cycleDay,
                phase = mergedLog.phase,
                mood = moodLabel,
                moodScore = validated.mood,
                energyLevel = mappedEnergy10,
                sleepQuality = validated.sleepQuality,
                sleepHours = existingDaily?.sleepHours ?: mergedLog.sleepHours,
                physicalSymptoms = mergedLog.symptoms,
                painLevel = existingDaily?.painLevel ?: mergedLog.painLevel,
                flowIntensity = existingDaily?.flowIntensity ?: mergedLog.flow,
                bbt = existingDaily?.bbt ?: mergedLog.bbt,
                hrv = existingDaily?.hrv ?: mergedLog.hrv,
                cervicalMucus = existingDaily?.cervicalMucus ?: "",
                digestiveSymptoms = existingDaily?.digestiveSymptoms ?: "",
                stressLevel = existingDaily?.stressLevel ?: 2,
                notes = validated.notes,
                isEncrypted = true
            )
            sDao.insertSymptomLog(dailyEntity)
        }

        return rowId
    }

    fun getSymptomLogsInRange(startDate: String, endDate: String): Flow<List<DailySymptomLogEntity>> =
        symptomDao?.getSymptomLogsInRange(startDate, endDate) ?: flowOf(emptyList())

    suspend fun insertPeriod(period: CyclePeriodEntity) = dao.insertPeriod(period)

    suspend fun deletePeriod(id: Long) = dao.deletePeriodById(id)

    suspend fun getRecentPeriods(): List<CyclePeriodEntity> = dao.getRecentPeriodsDirect()

    suspend fun deleteLog(date: String) {
        dao.deleteLogForDate(date)
        symptomDao?.deleteSymptomLogForDate(date)
        cycleSymptomDao?.deleteCycleSymptomByDate(date)
    }

    suspend fun saveSecuritySettings(settings: SecurityEntity) = dao.saveSecuritySettings(settings)

    suspend fun restoreBackup(payload: VaultBackupPayload): Int {
        var restoredCount = 0
        payload.periods.forEach { period ->
            dao.insertPeriod(period.copy(id = 0L))
            restoredCount++
        }
        payload.logs.forEach { log ->
            insertLog(log)
            restoredCount++
        }
        payload.cycleSymptoms.forEach { symptom ->
            upsertCycleSymptom(symptom)
            restoredCount++
        }
        return restoredCount
    }

    suspend fun clearAllData() {
        dao.clearLogs()
        dao.clearPeriods()
        symptomDao?.clearAllSymptomLogs()
        cycleSymptomDao?.clearAllCycleSymptoms()
    }

    suspend fun seedInitialDataIfNeeded() {
        val currentSecurity = dao.getSecuritySettingsDirect()
        if (currentSecurity == null) {
            dao.saveSecuritySettings(
                SecurityEntity(
                    id = 1,
                    pinHash = SeedPhraseGenerator.hashPin("1234"),
                    decoyPinHash = SeedPhraseGenerator.hashPin("0000"),
                    recoverySeedPhrase = SeedPhraseGenerator.generate24Words(),
                    isSetupCompleted = true,
                    lockTimeoutMinutes = 5,
                    biometricEnabled = true
                )
            )
        }
    }
}
