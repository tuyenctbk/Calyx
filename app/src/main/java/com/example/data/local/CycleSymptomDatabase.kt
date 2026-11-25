package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.CycleSymptomDao
import com.example.data.local.entities.CycleSymptom

/**
 * Standalone Room Database class dedicated to [CycleSymptom] records.
 */
@Database(
    entities = [CycleSymptom::class],
    version = 1,
    exportSchema = false
)
abstract class CycleSymptomDatabase : RoomDatabase() {

    abstract fun cycleSymptomDao(): CycleSymptomDao

    companion object {
        @Volatile
        private var INSTANCE: CycleSymptomDatabase? = null

        fun getDatabase(context: Context): CycleSymptomDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CycleSymptomDatabase::class.java,
                    "calyx_cycle_symptoms_db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
