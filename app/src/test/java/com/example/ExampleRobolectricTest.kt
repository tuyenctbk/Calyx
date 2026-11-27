package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.SeedPhraseGenerator
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Calyx", appName)
  }

  @Test
  fun `verify 24 word seed phrase generation`() {
    val seed = SeedPhraseGenerator.generate24Words()
    val words = seed.split(" ")
    assertEquals(24, words.size)
  }

  @Test
  fun `verify pin hashing is deterministic and irreversible`() {
    val hash1 = SeedPhraseGenerator.hashPin("1234")
    val hash2 = SeedPhraseGenerator.hashPin("1234")
    val hashDecoy = SeedPhraseGenerator.hashPin("0000")

    assertEquals(hash1, hash2)
    assertNotEquals(hash1, hashDecoy)
    assertTrue(hash1.length == 64) // SHA-256 hex length
  }

  @Test
  fun `verify onboarding string resources exist and are populated`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val slide1Title = context.getString(R.string.onboarding_slide1_title)
    val slide2Title = context.getString(R.string.onboarding_slide2_title)
    val slide3Title = context.getString(R.string.onboarding_slide3_title)
    val startBtn = context.getString(R.string.onboarding_start)

    assertTrue(slide1Title.isNotEmpty())
    assertTrue(slide2Title.isNotEmpty())
    assertTrue(slide3Title.isNotEmpty())
    assertTrue(startBtn.isNotEmpty())
  }

  @Test
  fun `verify daily symptom log entity storage and dao operations`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.CalyxDatabase::class.java
    ).allowMainThreadQueries().build()

    val dao = db.dailySymptomDao()
    val testLog1 = com.example.data.local.entities.DailySymptomLogEntity(
        date = "2026-10-12",
        mood = "Energetic & Focused",
        moodScore = 5,
        energyLevel = 8,
        sleepQuality = 5,
        sleepHours = 8.0f,
        physicalSymptoms = "Mild Cramps, Headaches",
        painLevel = 3,
        bbt = 36.65f,
        hrv = 72,
        stressLevel = 2,
        notes = "Felt great during morning workout"
    )
    val testLog2 = com.example.data.local.entities.DailySymptomLogEntity(
        date = "2026-10-13",
        mood = "Calm & Balanced",
        moodScore = 4,
        energyLevel = 6,
        sleepQuality = 3,
        sleepHours = 6.5f,
        physicalSymptoms = "Bloating",
        painLevel = 1,
        bbt = 36.72f,
        hrv = 64,
        stressLevel = 3,
        notes = "Steady focus"
    )

    dao.insertLog(testLog1)
    dao.insertLog(testLog2)
    val retrieved = dao.getLogForDate("2026-10-12")

    org.junit.Assert.assertNotNull(retrieved)
    assertEquals("2026-10-12", retrieved?.date)
    assertEquals("Energetic & Focused", retrieved?.mood)
    assertEquals(8, retrieved?.energyLevel)
    assertEquals(5, retrieved?.sleepQuality)
    assertEquals(8.0f, retrieved?.sleepHours ?: 0f, 0.01f)
    assertTrue(retrieved?.physicalSymptoms?.contains("Mild Cramps") == true)
    assertEquals(3, retrieved?.painLevel)

    assertEquals(2, dao.getLogCount().first())
    assertEquals(7.0f, dao.getAverageEnergyLevel().first() ?: 0f, 0.01f)
    assertEquals(4.5f, dao.getAverageMoodScore().first() ?: 0f, 0.01f)
    assertEquals(4.0f, dao.getAverageSleepQuality().first() ?: 0f, 0.01f)
    assertEquals(2.0f, dao.getAveragePainLevel().first() ?: 0f, 0.01f)

    db.close()
  }

  @Test
  fun `verify cycle calculator phases bbt shift and anomaly detection`() {
    assertEquals(
        com.example.data.local.entities.CyclePhase.MENSTRUAL,
        com.example.util.CycleCalculator.phaseForDay(3, totalCycleDays = 28, periodDays = 5)
    )
    assertEquals(
        com.example.data.local.entities.CyclePhase.OVULATORY,
        com.example.util.CycleCalculator.phaseForDay(14, totalCycleDays = 28, periodDays = 5)
    )
    assertEquals(
        com.example.data.local.entities.CyclePhase.FOLLICULAR,
        com.example.util.CycleCalculator.phaseForDay(14, totalCycleDays = 32, periodDays = 5)
    )
    assertEquals(
        com.example.data.local.entities.CyclePhase.LUTEAL,
        com.example.util.CycleCalculator.phaseForDay(26, totalCycleDays = 32, periodDays = 5)
    )

    val emptySnapshot = com.example.util.CycleCalculator.calculateSnapshot(emptyList(), emptyList())
    assertEquals(com.example.util.AnomalyStatus.INSUFFICIENT_DATA, emptySnapshot.anomalyStatus)
    assertEquals(null, emptySnapshot.bbtShiftCelsius)
    assertEquals(null, emptySnapshot.regularityScorePercent)

    val periods = listOf(
        com.example.data.local.entities.CyclePeriodEntity(
            startDate = "2026-10-01",
            endDate = "2026-10-05",
            cycleLengthDays = 28,
            periodLengthDays = 5
        ),
        com.example.data.local.entities.CyclePeriodEntity(
            startDate = "2026-09-03",
            endDate = "2026-09-07",
            cycleLengthDays = 29,
            periodLengthDays = 5
        )
    )
    val logs = listOf(
        com.example.data.local.entities.CycleLogEntity(
            date = "2026-10-08",
            phase = com.example.data.local.entities.CyclePhase.FOLLICULAR.name,
            bbt = 36.30f,
            sleepQuality = 4,
            painLevel = 2
        ),
        com.example.data.local.entities.CycleLogEntity(
            date = "2026-10-19",
            phase = com.example.data.local.entities.CyclePhase.LUTEAL.name,
            bbt = 36.70f,
            sleepQuality = 5,
            painLevel = 2
        )
    )

    val snapshot = com.example.util.CycleCalculator.calculateSnapshot(periods, logs)
    assertEquals(com.example.util.AnomalyStatus.NORMAL, snapshot.anomalyStatus)
    assertTrue(snapshot.hasConfirmedBiphasicShift)
    assertEquals(0.40f, snapshot.bbtShiftCelsius ?: 0f, 0.01f)
    assertEquals("Restorative", com.example.util.CycleCalculator.sleepQualityLabel(5))
    assertEquals(5, com.example.util.CycleCalculator.moodToScore("Radiant"))
  }

  @Test
  fun `verify repository backup restore deduplicates periods and preserves log precision`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.CalyxDatabase::class.java
    ).allowMainThreadQueries().build()

    val repo = com.example.data.repository.CalyxRepository(
        dao = db.calyxDao(),
        symptomDao = db.dailySymptomDao(),
        cycleSymptomDao = db.cycleSymptomDao(),
        healthMarkerDao = db.personalizedHealthMarkerDao()
    )

    val payload = com.example.util.VaultBackupPayload(
        logs = listOf(
            com.example.data.local.entities.CycleLogEntity(
                date = "2026-11-20",
                phase = com.example.data.local.entities.CyclePhase.FOLLICULAR.name,
                mood = "High Drive",
                energyLevel = 7,
                sleepQuality = 4,
                bbt = 36.44f,
                symptoms = "Peak Focus"
            )
        ),
        periods = listOf(
            com.example.data.local.entities.CyclePeriodEntity(
                startDate = "2026-11-01",
                endDate = "2026-11-05",
                cycleLengthDays = 28,
                periodLengthDays = 5
            )
        ),
        cycleSymptoms = listOf(
            com.example.data.local.entities.CycleSymptom.validated(
                date = "2026-11-20",
                mood = 5,
                energy = 4,
                sleepQuality = 4,
                notes = "Focused morning",
                customTags = "Caffeine"
            )
        )
    )

    // Restore twice to verify idempotency and no duplicate periods
    repo.restoreBackup(payload)
    repo.restoreBackup(payload)

    val restoredPeriods = repo.allPeriods.first()
    assertEquals(1, restoredPeriods.size)
    val restoredLog = repo.getLogForDate("2026-11-20")
    assertEquals("High Drive", restoredLog?.mood)
    assertEquals(7, restoredLog?.energyLevel)

    // Verify deselected custom tag is removed when updating CycleSymptom
    repo.upsertCycleSymptom(
        com.example.data.local.entities.CycleSymptom.validated(
            date = "2026-11-21",
            mood = 4,
            energy = 4,
            sleepQuality = 4,
            customTags = "Caffeine, Magnesium"
        )
    )
    repo.upsertCycleSymptom(
        com.example.data.local.entities.CycleSymptom.validated(
            date = "2026-11-21",
            mood = 4,
            energy = 4,
            sleepQuality = 4,
            customTags = "Magnesium"
        )
    )
    val updatedLog = repo.getLogForDate("2026-11-21")
    assertEquals("Magnesium", updatedLog?.symptoms)

    db.close()
  }

  @Test
  fun `verify offline viewmodel initializes safely without firebase config`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val vm = com.example.ui.CalyxViewModel.create(context, com.example.ui.CalyxViewModel.LOCAL_OFFLINE_USER_ID)
    assertTrue(vm.quotaUiState.value is com.example.ui.QuotaUiState.Success)
  }

  @Test
  fun `verify repository deduplicates periods and handles explicit vs omitted custom tag clearing`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.CalyxDatabase::class.java
    ).allowMainThreadQueries().build()

    val repo = com.example.data.repository.CalyxRepository(
        dao = db.calyxDao(),
        symptomDao = db.dailySymptomDao(),
        cycleSymptomDao = db.cycleSymptomDao(),
        healthMarkerDao = db.personalizedHealthMarkerDao()
    )

    // Inserting two periods with the same startDate updates in place rather than duplicating
    repo.insertPeriod(
        com.example.data.local.entities.CyclePeriodEntity(
            startDate = "2026-11-01",
            endDate = "2026-11-05",
            cycleLengthDays = 28,
            periodLengthDays = 5
        )
    )
    repo.insertPeriod(
        com.example.data.local.entities.CyclePeriodEntity(
            startDate = "2026-11-01",
            endDate = "2026-11-06",
            cycleLengthDays = 30,
            periodLengthDays = 6
        )
    )
    val periods = repo.allPeriods.first()
    assertEquals(1, periods.size)
    assertEquals(30, periods.first().cycleLengthDays)
    assertEquals(6, periods.first().periodLengthDays)

    // Save with tags & mucus, then update via quick check-in (null -> preserve), then clear explicitly ("")
    val baseLog = com.example.data.local.entities.CycleLogEntity(date = "2026-11-24", mood = "Radiant", energyLevel = 8)
    repo.insertLog(baseLog, cycleDay = 10, cervicalMucus = "Egg White / Clear", customTags = "Caffeine, Magnesium")
    repo.insertLog(baseLog.copy(energyLevel = 6), cycleDay = 10) // null preserves existing tags & mucus
    assertEquals("Egg White / Clear", db.dailySymptomDao().getSymptomLogForDateDirect("2026-11-24")?.cervicalMucus)
    assertEquals("Caffeine, Magnesium", db.cycleSymptomDao().getCycleSymptomByDateDirect("2026-11-24")?.customTags)

    repo.insertLog(baseLog.copy(energyLevel = 7), cycleDay = 10, cervicalMucus = "Dry / None", customTags = "")
    assertEquals("Dry / None", db.dailySymptomDao().getSymptomLogForDateDirect("2026-11-24")?.cervicalMucus)
    assertEquals("", db.cycleSymptomDao().getCycleSymptomByDateDirect("2026-11-24")?.customTags)

    db.close()
  }

  @Test
  fun `verify room v5 cycle history symptom logs and personalized health markers dao crud`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.CalyxDatabase::class.java
    ).allowMainThreadQueries().build()

    val calyxDao = db.calyxDao()
    val cycleSymptomDao = db.cycleSymptomDao()
    val markerDao = db.personalizedHealthMarkerDao()
    val repo = com.example.data.repository.CalyxRepository(
        dao = calyxDao,
        symptomDao = db.dailySymptomDao(),
        cycleSymptomDao = cycleSymptomDao,
        healthMarkerDao = markerDao
    )

    // 1. Menstrual cycle history CRUD
    val periodId1 = calyxDao.insertPeriod(
        com.example.data.local.entities.CyclePeriodEntity(
            startDate = "2026-09-01",
            endDate = "2026-09-05",
            cycleLengthDays = 29,
            periodLengthDays = 5
        )
    )
    calyxDao.insertPeriod(
        com.example.data.local.entities.CyclePeriodEntity(
            startDate = "2026-09-30",
            endDate = "2026-10-04",
            cycleLengthDays = 28,
            periodLengthDays = 5
        )
    )
    assertEquals(2, calyxDao.getPeriodCount().first())
    assertEquals("2026-09-01", calyxDao.getPeriodById(periodId1)?.startDate)
    calyxDao.deletePeriodById(periodId1)
    assertEquals(1, calyxDao.getPeriodCount().first())
    assertEquals(null, calyxDao.getPeriodById(periodId1))

    // 2. Symptom logs via CycleSymptomDao
    cycleSymptomDao.insertCycleSymptom(
        com.example.data.local.entities.CycleSymptom.validated(
            date = "2026-10-03",
            mood = 4,
            energy = 3,
            sleepQuality = 5,
            notes = "Rested well",
            customTags = "Magnesium"
        )
    )
    val symptomEntry = cycleSymptomDao.getCycleSymptomByDateDirect("2026-10-03")
    assertEquals(4, symptomEntry?.mood)
    assertEquals(5, symptomEntry?.sleepQuality)

    // 3. Personalized health markers CRUD, uniqueness on (marker_key, recorded_date), and category/range queries
    val ferritin1 = com.example.data.local.entities.PersonalizedHealthMarkerEntity.validated(
        markerKey = "Serum Ferritin!!",
        displayName = "Ferritin",
        category = com.example.data.local.entities.HealthMarkerCategory.NUTRIENT,
        numericValue = 48.5f,
        unit = "ng/mL",
        targetMin = 80f,
        targetMax = 30f, // intentionally inverted to verify auto-ordering
        recordedDate = "2026-10-03",
        phase = com.example.data.local.entities.CyclePhase.MENSTRUAL.name,
        notes = "Fasting morning lab",
        isBaseline = true
    )
    repo.upsertHealthMarker(ferritin1)
    repo.upsertHealthMarker(ferritin1.copy(numericValue = 54.0f)) // updates same date in place

    repo.upsertHealthMarker(
        com.example.data.local.entities.PersonalizedHealthMarkerEntity.validated(
            markerKey = "lh_surge",
            displayName = "LH Peak",
            category = com.example.data.local.entities.HealthMarkerCategory.HORMONAL,
            numericValue = 42.0f,
            unit = "mIU/mL",
            targetMin = 20f,
            targetMax = 80f,
            recordedDate = "2026-10-14",
            phase = com.example.data.local.entities.CyclePhase.OVULATORY.name,
            isBaseline = false
        )
    )

    assertEquals(2, markerDao.getMarkerCount().first())
    val storedFerritin = markerDao.getMarkerForDateDirect("serum_ferritin", "2026-10-03")
    assertEquals(54.0f, storedFerritin?.numericValue ?: 0f, 0.01f)
    assertEquals(30f, storedFerritin?.targetMin ?: 0f, 0.01f)
    assertEquals(80f, storedFerritin?.targetMax ?: 0f, 0.01f)

    assertEquals(1, markerDao.getMarkersByCategory("HORMONAL").first().size)
    assertEquals(1, markerDao.getLatestBaselines().first().size)
    assertEquals(1, markerDao.getMarkersInRange("2026-10-10", "2026-10-20").first().size)
    assertEquals(1, markerDao.getMarkerHistory("serum_ferritin").first().size)

    // Backup payload round-trip + clearAllData
    val payload = com.example.util.VaultBackupPayload(
        personalizedHealthMarkers = listOf(storedFerritin!!)
    )
    repo.clearAllData()
    assertEquals(0, markerDao.getMarkerCount().first())
    assertEquals(0, calyxDao.getPeriodCount().first())
    repo.restoreBackup(payload)
    assertEquals(1, markerDao.getMarkerCount().first())

    db.close()
  }

  @Test
  fun `verify migration 4 to 5 creates personalized health markers table and unique index`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = context.getDatabasePath("calyx_migration_4_5_test.db")
    if (dbFile.exists()) dbFile.delete()

    val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(4) {
            override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `cycle_logs` (`date` TEXT NOT NULL PRIMARY KEY)")
            }
            override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
        })
        .build()
    val helper = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory().create(config)
    val sqliteDb = helper.writableDatabase
    com.example.data.local.CalyxDatabase.MIGRATION_4_5.migrate(sqliteDb)

    sqliteDb.execSQL(
        """
        INSERT INTO personalized_health_markers
        (marker_key, display_name, category, numeric_value, unit, target_min, target_max, recorded_date, phase, notes, is_baseline, updated_at)
        VALUES ('resting_hr', 'Resting HR', 'AUTONOMIC', 58.0, 'bpm', 50.0, 70.0, '2026-11-26', 'FOLLICULAR', 'Morning wake', 1, 1700000000)
        """.trimIndent()
    )

    val cursor = sqliteDb.query("SELECT marker_key, numeric_value, is_baseline FROM personalized_health_markers")
    assertTrue(cursor.moveToFirst())
    assertEquals("resting_hr", cursor.getString(0))
    assertEquals(58.0f, cursor.getFloat(1), 0.01f)
    assertEquals(1, cursor.getInt(2))
    cursor.close()
    sqliteDb.close()
    helper.close()
    dbFile.delete()
  }

  @Test
  fun `verify backup restore does not overwrite unrelated local health markers on foreign id collision`() = kotlinx.coroutines.runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
        context,
        com.example.data.local.CalyxDatabase::class.java
    ).allowMainThreadQueries().build()

    val markerDao = db.personalizedHealthMarkerDao()
    val repo = com.example.data.repository.CalyxRepository(
        dao = db.calyxDao(),
        symptomDao = db.dailySymptomDao(),
        cycleSymptomDao = db.cycleSymptomDao(),
        healthMarkerDao = markerDao
    )

    val existingId = repo.upsertHealthMarker(
        com.example.data.local.entities.PersonalizedHealthMarkerEntity.validated(
            markerKey = "lh_surge",
            displayName = "LH Surge",
            category = com.example.data.local.entities.HealthMarkerCategory.HORMONAL,
            numericValue = 38.0f,
            unit = "mIU/mL",
            recordedDate = "2026-11-14",
            phase = com.example.data.local.entities.CyclePhase.OVULATORY.name
        )
    )

    // Restore a DIFFERENT marker that happens to carry the exact same foreign auto-increment ID
    val foreignMarker = com.example.data.local.entities.PersonalizedHealthMarkerEntity.validated(
        id = existingId,
        markerKey = "serum_ferritin",
        displayName = "Ferritin",
        category = com.example.data.local.entities.HealthMarkerCategory.NUTRIENT,
        numericValue = 61.0f,
        unit = "ng/mL",
        recordedDate = "2026-11-20",
        phase = com.example.data.local.entities.CyclePhase.LUTEAL.name
    )
    repo.restoreBackup(
        com.example.util.VaultBackupPayload(personalizedHealthMarkers = listOf(foreignMarker))
    )

    assertEquals(2, markerDao.getMarkerCount().first())
    assertEquals(38.0f, markerDao.getMarkerForDateDirect("lh_surge", "2026-11-14")?.numericValue ?: 0f, 0.01f)
    assertEquals(61.0f, markerDao.getMarkerForDateDirect("serum_ferritin", "2026-11-20")?.numericValue ?: 0f, 0.01f)

    db.close()
  }

  @Test
  fun `verify formatted forecast and onboarding resources resolve cleanly across locales`() {
    val baseContext = ApplicationProvider.getApplicationContext<Context>()
    val testLocales = listOf(
        java.util.Locale.US,
        java.util.Locale.FRENCH,
        java.util.Locale.forLanguageTag("nb"),
        java.util.Locale.forLanguageTag("he"),
        java.util.Locale.forLanguageTag("id"),
        java.util.Locale.forLanguageTag("tr")
    )
    testLocales.forEach { locale ->
      val cfg = android.content.res.Configuration(baseContext.resources.configuration)
      cfg.setLocale(locale)
      val localizedCtx = baseContext.createConfigurationContext(cfg)
      val forecast = localizedCtx.getString(R.string.next_period_forecast, "Dec 12", 14)
      assertTrue("Forecast empty for $locale", forecast.contains("Dec 12") && forecast.contains("14"))
      val fertile = localizedCtx.getString(R.string.fertile_window_range, 10, 15)
      assertTrue("Fertile empty for $locale", fertile.contains("10") && fertile.contains("15"))
      val pill = localizedCtx.getString(R.string.onboarding_slide1_pill1)
      assertTrue("Onboarding pill empty for $locale", pill.isNotBlank())
    }
  }
}


