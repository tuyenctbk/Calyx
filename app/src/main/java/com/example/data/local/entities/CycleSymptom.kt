package com.example.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room Entity storing daily menstrual cycle symptom check-ins with normalized 1–5 ratings
 * for mood, energy, and sleep quality alongside personal notes and custom trigger tags.
 */
@Entity(
    tableName = "cycle_symptoms",
    indices = [Index(value = ["date"], unique = true)]
)
data class CycleSymptom(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "date")
    val date: String, // ISO-8601 YYYY-MM-DD

    @ColumnInfo(name = "mood")
    val mood: Int = 3, // Scale 1–5

    @ColumnInfo(name = "energy")
    val energy: Int = 3, // Scale 1–5

    @ColumnInfo(name = "sleep_quality")
    val sleepQuality: Int = 3, // Scale 1–5

    @ColumnInfo(name = "notes")
    val notes: String = "",

    @ColumnInfo(name = "custom_tags")
    val customTags: String = "",

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun validated(
            date: String,
            mood: Int,
            energy: Int,
            sleepQuality: Int,
            notes: String = "",
            customTags: String = "",
            id: Long = 0L
        ): CycleSymptom = CycleSymptom(
            id = id,
            date = date.trim(),
            mood = mood.coerceIn(1, 5),
            energy = energy.coerceIn(1, 5),
            sleepQuality = sleepQuality.coerceIn(1, 5),
            notes = notes.trim(),
            customTags = customTags.trim(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
