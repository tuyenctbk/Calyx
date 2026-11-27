package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.CalyxDao
import com.example.data.local.dao.CycleSymptomDao
import com.example.data.local.dao.DailySymptomDao
import com.example.data.local.dao.PersonalizedHealthMarkerDao
import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CycleSymptom
import com.example.data.local.entities.DailySymptomLogEntity
import com.example.data.local.entities.PersonalizedHealthMarkerEntity
import com.example.data.local.entities.SecurityEntity

@Database(
    entities = [
        CycleLogEntity::class,
        CyclePeriodEntity::class,
        SecurityEntity::class,
        DailySymptomLogEntity::class,
        CycleSymptom::class,
        PersonalizedHealthMarkerEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class CalyxDatabase : RoomDatabase() {
    abstract fun calyxDao(): CalyxDao
    abstract fun dailySymptomDao(): DailySymptomDao
    abstract fun cycleSymptomDao(): CycleSymptomDao
    abstract fun personalizedHealthMarkerDao(): PersonalizedHealthMarkerDao

    companion object {
        @Volatile
        private var INSTANCE: CalyxDatabase? = null

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_symptom_logs ADD COLUMN sleepQuality INTEGER NOT NULL DEFAULT 3")
                db.execSQL("ALTER TABLE cycle_logs ADD COLUMN sleepQuality INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE security_settings ADD COLUMN biometricEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cycle_symptoms` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `date` TEXT NOT NULL,
                        `mood` INTEGER NOT NULL,
                        `energy` INTEGER NOT NULL,
                        `sleep_quality` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `custom_tags` TEXT NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_cycle_symptoms_date` ON `cycle_symptoms` (`date`)"
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `personalized_health_markers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `marker_key` TEXT NOT NULL,
                        `display_name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `numeric_value` REAL NOT NULL,
                        `unit` TEXT NOT NULL,
                        `target_min` REAL,
                        `target_max` REAL,
                        `recorded_date` TEXT NOT NULL,
                        `phase` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `is_baseline` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_personalized_health_markers_category` ON `personalized_health_markers` (`category`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_personalized_health_markers_marker_key` ON `personalized_health_markers` (`marker_key`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_personalized_health_markers_recorded_date` ON `personalized_health_markers` (`recorded_date`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_personalized_health_markers_marker_key_recorded_date` ON `personalized_health_markers` (`marker_key`, `recorded_date`)"
                )
            }
        }

        fun getDatabase(context: Context): CalyxDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CalyxDatabase::class.java,
                    "calyx_zero_knowledge_db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

