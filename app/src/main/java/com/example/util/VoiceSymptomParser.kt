package com.example.util

/**
 * Zero-cost on-device deterministic NLP parser for spoken voice check-ins.
 * Extracts normalized 1–5 mood, energy, and sleep quality signals plus personal tags
 * directly from Android's built-in SpeechRecognizer transcript using 0 cloud tokens.
 */
data class ParsedVoiceCheckIn(
    val detectedMood: Int?,
    val detectedEnergy: Int?,
    val detectedSleepQuality: Int?,
    val detectedTags: List<String>,
    val cleanTranscript: String
)

object VoiceSymptomParser {

    fun parseTranscript(
        transcript: String,
        availableCustomTags: List<String> = emptyList()
    ): ParsedVoiceCheckIn {
        val clean = transcript.trim()
        val lower = clean.lowercase()

        val mood = when {
            listOf("radiant", "amazing", "great mood", "happy", "vibrant", "joyful", "awesome").any { lower.contains(it) } -> 5
            listOf("calm", "balanced", "good mood", "peaceful", "grounded", "steady", "fine").any { lower.contains(it) } -> 4
            listOf("sensitive", "emotional", "irritable", "moody", "okay").any { lower.contains(it) } -> 3
            listOf("sad", "down", "low mood", "blue", "tired mood", "burnt out").any { lower.contains(it) } -> 2
            listOf("anxious", "overwhelmed", "stressed", "panic", "awful", "terrible").any { lower.contains(it) } -> 1
            else -> null
        }

        val energy = when {
            listOf("peak energy", "super energetic", "high energy", "unstoppable", "crushed workout", "energized").any { lower.contains(it) } -> 5
            listOf("strong", "focused", "productive", "good energy", "active").any { lower.contains(it) } -> 4
            listOf("moderate energy", "normal energy", "steady energy", "average").any { lower.contains(it) } -> 3
            listOf("low energy", "sluggish", "fatigued", "sleepy", "drained", "tired").any { lower.contains(it) } -> 2
            listOf("exhausted", "depleted", "no energy", "zero energy", "wiped out").any { lower.contains(it) } -> 1
            else -> null
        }

        val sleepQuality = when {
            listOf("slept great", "deep sleep", "restorative sleep", "slept amazing", "slept like a baby", "well rested").any { lower.contains(it) } -> 5
            listOf("slept well", "good sleep", "solid sleep", "decent sleep").any { lower.contains(it) } -> 4
            listOf("okay sleep", "fair sleep", "woke up once").any { lower.contains(it) } -> 3
            listOf("light sleep", "poor sleep", "bad sleep", "tossed and turned", "groggy").any { lower.contains(it) } -> 2
            listOf("insomnia", "restless", "barely slept", "couldn't sleep", "no sleep", "terrible sleep").any { lower.contains(it) } -> 1
            else -> null
        }

        val matchedTags = mutableListOf<String>()
        availableCustomTags.forEach { tag ->
            if (lower.contains(tag.lowercase())) {
                matchedTags.add(tag)
            }
        }
        val builtinKeywords = mapOf(
            "coffee" to "Caffeine",
            "espresso" to "Caffeine",
            "matcha" to "Caffeine",
            "magnesium" to "Magnesium",
            "workout" to "Strength Training",
            "gym" to "Strength Training",
            "water" to "Hydration",
            "stress" to "High Stress"
        )
        builtinKeywords.forEach { (keyword, tag) ->
            if (lower.contains(keyword) && matchedTags.none { it.equals(tag, ignoreCase = true) }) {
                if (availableCustomTags.any { it.equals(tag, ignoreCase = true) }) {
                    matchedTags.add(tag)
                }
            }
        }

        return ParsedVoiceCheckIn(
            detectedMood = mood,
            detectedEnergy = energy,
            detectedSleepQuality = sleepQuality,
            detectedTags = matchedTags.distinct(),
            cleanTranscript = clean
        )
    }
}
