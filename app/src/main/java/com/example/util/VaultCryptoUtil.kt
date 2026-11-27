package com.example.util

import com.example.data.local.entities.CycleLogEntity
import com.example.data.local.entities.CyclePeriodEntity
import com.example.data.local.entities.CycleSymptom
import com.example.data.local.entities.HealthMarkerCategory
import com.example.data.local.entities.PersonalizedHealthMarkerEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class VaultBackupPayload(
    val schemaVersion: Int = 2,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val logs: List<CycleLogEntity> = emptyList(),
    val periods: List<CyclePeriodEntity> = emptyList(),
    val cycleSymptoms: List<CycleSymptom> = emptyList(),
    val customTags: List<String> = emptyList(),
    val personalizedHealthMarkers: List<PersonalizedHealthMarkerEntity> = emptyList()
)

/**
 * Zero-knowledge authenticated encryption utility for Calyx vault backups.
 * Uses PBKDF2WithHmacSHA256 (100,000 iterations) + random 16-byte salt + random 12-byte IV
 * + AES-256-GCM (128-bit auth tag) bound to the user's 24-word recovery phrase.
 */
object VaultCryptoUtil {

    private const val PAYLOAD_PREFIX = "CALYX-VAULT-V2:"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val MAX_PAYLOAD_CHARS = 2_000_000

    private val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val backupAdapter = moshi.adapter(VaultBackupPayload::class.java)

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val normalized = passphrase.trim().lowercase().replace(Regex("\\s+"), " ")
        val spec = PBEKeySpec(normalized.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun encryptBackup(payload: VaultBackupPayload, recoveryPhrase: String): String {
        require(recoveryPhrase.isNotBlank()) { "Recovery phrase cannot be empty" }
        val json = backupAdapter.toJson(payload)
        return encryptRawJson(json, recoveryPhrase)
    }

    fun encryptRawJson(plaintextJson: String, recoveryPhrase: String): String {
        require(recoveryPhrase.isNotBlank()) { "Recovery phrase cannot be empty" }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }

        val key = deriveAesKey(recoveryPhrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintextJson.toByteArray(StandardCharsets.UTF_8))

        return buildString {
            append(PAYLOAD_PREFIX)
            append(base64UrlEncode(salt))
            append('.')
            append(base64UrlEncode(iv))
            append('.')
            append(base64UrlEncode(ciphertext))
        }
    }

    fun decryptBackup(encryptedPayload: String, recoveryPhrase: String): Result<VaultBackupPayload> {
        return decryptRawJson(encryptedPayload, recoveryPhrase).mapCatching { json ->
            val parsed = backupAdapter.fromJson(json)
                ?: throw IllegalArgumentException("Backup structure is unreadable")
            sanitizeRestoredPayload(parsed)
        }
    }

    fun decryptRawJson(encryptedPayload: String, recoveryPhrase: String): Result<String> {
        return runCatching {
            val trimmed = encryptedPayload.trim()
            require(trimmed.length <= MAX_PAYLOAD_CHARS) { "Backup payload exceeds maximum supported size" }
            require(trimmed.startsWith(PAYLOAD_PREFIX)) { "Unsupported backup format. Expected CALYX-VAULT-V2." }
            require(recoveryPhrase.isNotBlank()) { "Recovery phrase is required to unlock this backup" }

            val parts = trimmed.removePrefix(PAYLOAD_PREFIX).split(".")
            require(parts.size == 3) { "Malformed encrypted backup envelope" }

            val salt = base64UrlDecode(parts[0])
            val iv = base64UrlDecode(parts[1])
            val ciphertext = base64UrlDecode(parts[2])

            require(salt.size == SALT_BYTES && iv.size == IV_BYTES && ciphertext.size > 16) {
                "Invalid cryptographic parameters"
            }

            val key = deriveAesKey(recoveryPhrase, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintextBytes = cipher.doFinal(ciphertext)
            String(plaintextBytes, StandardCharsets.UTF_8)
        }
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun base64UrlEncode(data: ByteArray): String {
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val hasB1 = i + 1 < data.size
            val hasB2 = i + 2 < data.size
            val b1 = if (hasB1) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) data[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            sb.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            if (hasB1) sb.append(B64_ALPHABET[(triple ushr 6) and 0x3F])
            if (hasB2) sb.append(B64_ALPHABET[triple and 0x3F])
            i += 3
        }
        return sb.toString()
    }

    private fun base64UrlDecode(encoded: String): ByteArray {
        val clean = encoded.trimEnd('=')
        require(clean.length % 4 != 1) { "Invalid base64 length" }
        val outLen = (clean.length * 3) / 4
        val out = ByteArray(outLen)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (i + 2 < clean.length) decodeChar(clean[i + 2]) else -1
            val c3 = if (i + 3 < clean.length) decodeChar(clean[i + 3]) else -1

            out[outIdx++] = ((c0 shl 2) or (c1 ushr 4)).toByte()
            if (c2 >= 0 && outIdx < outLen) {
                out[outIdx++] = (((c1 and 0x0F) shl 4) or (c2 ushr 2)).toByte()
            }
            if (c3 >= 0 && outIdx < outLen) {
                out[outIdx++] = (((c2 and 0x03) shl 6) or c3).toByte()
            }
            i += 4
        }
        return out
    }

    private fun decodeChar(c: Char): Int = when (c) {
        in 'A'..'Z' -> c.code - 'A'.code
        in 'a'..'z' -> c.code - 'a'.code + 26
        in '0'..'9' -> c.code - '0'.code + 52
        '-', '+' -> 62
        '_', '/' -> 63
        else -> throw IllegalArgumentException("Invalid base64 character")
    }

    private fun sanitizeRestoredPayload(raw: VaultBackupPayload): VaultBackupPayload {
        val dateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        val cleanLogs = raw.logs.filter { dateRegex.matches(it.date) }.map { log ->
            log.copy(
                bbt = if (log.bbt in 35.0f..38.5f) log.bbt else 0f,
                hrv = log.hrv.coerceIn(0, 220),
                sleepHours = log.sleepHours.coerceIn(0f, 18f),
                sleepQuality = log.sleepQuality.coerceIn(0, 5),
                energyLevel = log.energyLevel.coerceIn(1, 10),
                painLevel = log.painLevel.coerceIn(0, 10)
            )
        }
        val cleanPeriods = raw.periods.filter { dateRegex.matches(it.startDate) && dateRegex.matches(it.endDate) }.map { p ->
            p.copy(
                id = 0L,
                cycleLengthDays = p.cycleLengthDays.coerceIn(21, 45),
                periodLengthDays = p.periodLengthDays.coerceIn(1, 12)
            )
        }
        val cleanSymptoms = raw.cycleSymptoms.filter { dateRegex.matches(it.date) }.map { s ->
            CycleSymptom.validated(
                date = s.date,
                mood = s.mood,
                energy = s.energy,
                sleepQuality = s.sleepQuality,
                notes = s.notes.take(1000),
                customTags = s.customTags.take(300)
            )
        }
        val cleanTags = raw.customTags
            .map { it.trim().take(28) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(30)
        val cleanMarkers = raw.personalizedHealthMarkers.filter { dateRegex.matches(it.recordedDate) }.map { m ->
            val category = HealthMarkerCategory.entries.firstOrNull { it.name == m.category }
                ?: HealthMarkerCategory.CUSTOM
            PersonalizedHealthMarkerEntity.validated(
                markerKey = m.markerKey,
                displayName = m.displayName,
                category = category,
                numericValue = m.numericValue,
                unit = m.unit,
                targetMin = m.targetMin,
                targetMax = m.targetMax,
                recordedDate = m.recordedDate,
                phase = m.phase,
                notes = m.notes,
                isBaseline = m.isBaseline
            )
        }

        return raw.copy(
            logs = cleanLogs,
            periods = cleanPeriods,
            cycleSymptoms = cleanSymptoms,
            customTags = cleanTags,
            personalizedHealthMarkers = cleanMarkers
        )
    }
}
