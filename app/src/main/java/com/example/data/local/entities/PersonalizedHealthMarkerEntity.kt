package com.example.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.Locale

enum class HealthMarkerCategory {
    HORMONAL,
    METABOLIC,
    AUTONOMIC,
    NUTRIENT,
    CUSTOM
}

/**
 * Room Entity storing personalized cycle health markers (e.g., Ferritin, LH Surge,
 * Resting Heart Rate, Vitamin D, Cortisol, or custom user biomarkers) with target ranges
 * and cycle-phase context.
 */
@Entity(
    tableName = "personalized_health_markers",
    indices = [
        Index(value = ["category"]),
        Index(value = ["marker_key"]),
        Index(value = ["recorded_date"]),
        Index(value = ["marker_key", "recorded_date"], unique = true)
    ]
)
data class PersonalizedHealthMarkerEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    @ColumnInfo(name = "marker_key")
    val markerKey: String,

    @ColumnInfo(name = "display_name")
    val displayName: String,

    @ColumnInfo(name = "category")
    val category: String = HealthMarkerCategory.CUSTOM.name,

    @ColumnInfo(name = "numeric_value")
    val numericValue: Float,

    @ColumnInfo(name = "unit")
    val unit: String = "",

    @ColumnInfo(name = "target_min")
    val targetMin: Float? = null,

    @ColumnInfo(name = "target_max")
    val targetMax: Float? = null,

    @ColumnInfo(name = "recorded_date")
    val recordedDate: String, // ISO-8601 YYYY-MM-DD

    @ColumnInfo(name = "phase")
    val phase: String = CyclePhase.FOLLICULAR.name,

    @ColumnInfo(name = "notes")
    val notes: String = "",

    @ColumnInfo(name = "is_baseline")
    val isBaseline: Boolean = false,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        fun validated(
            markerKey: String,
            displayName: String,
            category: HealthMarkerCategory = HealthMarkerCategory.CUSTOM,
            numericValue: Float,
            unit: String = "",
            targetMin: Float? = null,
            targetMax: Float? = null,
            recordedDate: String,
            phase: String = CyclePhase.FOLLICULAR.name,
            notes: String = "",
            isBaseline: Boolean = false,
            id: Long = 0L
        ): PersonalizedHealthMarkerEntity {
            val normalizedKey = markerKey.trim().lowercase(Locale.US)
                .replace(Regex("[^a-z0-9_]+"), "_")
                .trim('_')
                .ifEmpty { "custom_marker" }
            val safeValue = if (numericValue.isFinite()) numericValue else 0f
            val safeMin = targetMin?.takeIf { it.isFinite() }
            val safeMax = targetMax?.takeIf { it.isFinite() }
            val orderedMin = if (safeMin != null && safeMax != null) minOf(safeMin, safeMax) else safeMin
            val orderedMax = if (safeMin != null && safeMax != null) maxOf(safeMin, safeMax) else safeMax
            val safePhase = CyclePhase.entries
                .firstOrNull { it.name.equals(phase.trim(), ignoreCase = true) }
                ?.name
                ?: CyclePhase.FOLLICULAR.name
            return PersonalizedHealthMarkerEntity(
                id = id,
                markerKey = normalizedKey,
                displayName = displayName.trim().take(60).ifEmpty { normalizedKey },
                category = category.name,
                numericValue = safeValue,
                unit = unit.trim().take(24),
                targetMin = orderedMin,
                targetMax = orderedMax,
                recordedDate = recordedDate.trim(),
                phase = safePhase,
                notes = notes.trim().take(500),
                isBaseline = isBaseline,
                updatedAt = System.currentTimeMillis()
            )
        }
    }
}
