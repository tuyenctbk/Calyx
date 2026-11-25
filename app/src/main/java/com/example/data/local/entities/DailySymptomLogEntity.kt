package com.example.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room database entity for securely storing daily menstrual cycle symptom logs
 * and health metrics including energy levels, mood, sleep quality, pain severity,
 * physical symptoms, and physiological biomarkers (BBT, HRV, cervical fluid).
 */
@Entity(
    tableName = "daily_symptom_logs",
    indices = [Index(value = ["date"], unique = true)]
)
data class DailySymptomLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "date")
    val date: String, // ISO-8601 format: YYYY-MM-DD
    @ColumnInfo(name = "timestamp")
    val timestamp: Long = System.currentTimeMillis(),
    @ColumnInfo(name = "cycleDay")
    val cycleDay: Int = 1,
    @ColumnInfo(name = "phase")
    val phase: String = CyclePhase.FOLLICULAR.name,
    @ColumnInfo(name = "mood")
    val mood: String = "Calm & Grounded",
    @ColumnInfo(name = "moodScore")
    val moodScore: Int = 3, // 1 (Low) to 5 (Radiant)
    @ColumnInfo(name = "energyLevel")
    val energyLevel: Int = 7, // 1 (Exhausted) to 10 (Peak Vitality)
    @ColumnInfo(name = "sleepQuality")
    val sleepQuality: Int = 3, // 1 (Restless) to 5 (Deep & Restorative)
    @ColumnInfo(name = "sleepHours")
    val sleepHours: Float = 0f, // Sleep duration in hours (0f if unlogged)
    @ColumnInfo(name = "physicalSymptoms")
    val physicalSymptoms: String = "", // Comma-separated symptom tags
    @ColumnInfo(name = "painLevel")
    val painLevel: Int = 0, // 0 (None) to 10 (Severe)
    @ColumnInfo(name = "flowIntensity")
    val flowIntensity: String = FlowIntensity.NONE.name,
    @ColumnInfo(name = "bbt")
    val bbt: Float = 0f, // Basal Body Temperature (°C, 0f if unlogged)
    @ColumnInfo(name = "hrv")
    val hrv: Int = 0, // Heart Rate Variability (ms, 0 if unlogged)
    @ColumnInfo(name = "cervicalMucus")
    val cervicalMucus: String = "", // Cervical fluid consistency
    @ColumnInfo(name = "digestiveSymptoms")
    val digestiveSymptoms: String = "", // Digestive sensations
    @ColumnInfo(name = "stressLevel")
    val stressLevel: Int = 2, // 1 (Calm) to 5 (High Stress)
    @ColumnInfo(name = "notes")
    val notes: String = "",
    @ColumnInfo(name = "isEncrypted")
    val isEncrypted: Boolean = true
)
