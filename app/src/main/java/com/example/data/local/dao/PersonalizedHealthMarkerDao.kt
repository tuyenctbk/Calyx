package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entities.PersonalizedHealthMarkerEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object (DAO) for storing and querying personalized cycle health markers,
 * hormonal/metabolic labs, and personal baselines.
 */
@Dao
interface PersonalizedHealthMarkerDao {

    @Query("SELECT * FROM personalized_health_markers ORDER BY recorded_date DESC, updated_at DESC")
    fun getAllMarkers(): Flow<List<PersonalizedHealthMarkerEntity>>

    @Query("SELECT * FROM personalized_health_markers WHERE category = :category ORDER BY recorded_date DESC, updated_at DESC")
    fun getMarkersByCategory(category: String): Flow<List<PersonalizedHealthMarkerEntity>>

    @Query("SELECT * FROM personalized_health_markers WHERE recorded_date BETWEEN :startDate AND :endDate ORDER BY recorded_date ASC")
    fun getMarkersInRange(startDate: String, endDate: String): Flow<List<PersonalizedHealthMarkerEntity>>

    @Query("SELECT * FROM personalized_health_markers WHERE marker_key = :markerKey ORDER BY recorded_date DESC")
    fun getMarkerHistory(markerKey: String): Flow<List<PersonalizedHealthMarkerEntity>>

    @Query("SELECT * FROM personalized_health_markers WHERE is_baseline = 1 ORDER BY updated_at DESC")
    fun getLatestBaselines(): Flow<List<PersonalizedHealthMarkerEntity>>

    @Query("SELECT * FROM personalized_health_markers WHERE marker_key = :markerKey AND recorded_date = :recordedDate LIMIT 1")
    suspend fun getMarkerForDateDirect(markerKey: String, recordedDate: String): PersonalizedHealthMarkerEntity?

    @Query("SELECT COUNT(*) FROM personalized_health_markers")
    fun getMarkerCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarker(marker: PersonalizedHealthMarkerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMarkers(markers: List<PersonalizedHealthMarkerEntity>)

    @Update
    suspend fun updateMarker(marker: PersonalizedHealthMarkerEntity)

    @Delete
    suspend fun deleteMarker(marker: PersonalizedHealthMarkerEntity)

    @Query("DELETE FROM personalized_health_markers WHERE id = :id")
    suspend fun deleteMarkerById(id: Long)

    @Query("DELETE FROM personalized_health_markers")
    suspend fun clearAllMarkers()
}
