package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entities.CycleSymptom
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) for persisting and querying [CycleSymptom] daily entries.
 * Read queries return reactive [Flow] streams; write mutations are suspending.
 */
@Dao
interface CycleSymptomDao {

    @Query("SELECT * FROM cycle_symptoms ORDER BY date DESC")
    fun getAllCycleSymptoms(): Flow<List<CycleSymptom>>

    @Query("SELECT * FROM cycle_symptoms WHERE date = :date LIMIT 1")
    fun getCycleSymptomByDate(date: String): Flow<CycleSymptom?>

    @Query("SELECT * FROM cycle_symptoms WHERE date = :date LIMIT 1")
    suspend fun getCycleSymptomByDateDirect(date: String): CycleSymptom?

    @Query("SELECT * FROM cycle_symptoms WHERE date BETWEEN :startDate AND :endDate ORDER BY date ASC")
    fun getCycleSymptomsInRange(startDate: String, endDate: String): Flow<List<CycleSymptom>>

    @Query("SELECT AVG(mood) FROM cycle_symptoms")
    fun getAverageMood(): Flow<Float?>

    @Query("SELECT AVG(energy) FROM cycle_symptoms")
    fun getAverageEnergy(): Flow<Float?>

    @Query("SELECT AVG(sleep_quality) FROM cycle_symptoms")
    fun getAverageSleepQuality(): Flow<Float?>

    @Query("SELECT COUNT(*) FROM cycle_symptoms")
    fun getSymptomCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycleSymptom(symptom: CycleSymptom): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCycleSymptoms(symptoms: List<CycleSymptom>)

    @Update
    suspend fun updateCycleSymptom(symptom: CycleSymptom)

    @Delete
    suspend fun deleteCycleSymptom(symptom: CycleSymptom)

    @Query("DELETE FROM cycle_symptoms WHERE date = :date")
    suspend fun deleteCycleSymptomByDate(date: String)

    @Query("DELETE FROM cycle_symptoms")
    suspend fun clearAllCycleSymptoms()
}
