package com.example.service

import java.net.URLDecoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

enum class TotpAlgorithm(val hmacName: String, val label: String) {
    SHA1("HmacSHA1", "SHA1"),
    SHA256("HmacSHA256", "SHA256"),
    SHA512("HmacSHA512", "SHA512");

    companion object {
        fun fromString(raw: String?): TotpAlgorithm {
            return when (raw?.trim()?.uppercase()?.replace("-", "")) {
                "SHA256", "HMACSHA256" -> SHA256
                "SHA512", "HMACSHA512" -> SHA512
                else -> SHA1
            }
        }
    }
}

data class TotpConfig(
    val secretBase32: String,
    val issuer: String = "",
    val accountName: String = "",
    val algorithm: TotpAlgorithm = TotpAlgorithm.SHA1,
    val digits: Int = 6,
    val periodSeconds: Int = 30
)

data class TotpCodeSnapshot(
    val code: String,
    val formattedCode: String,
    val remainingSeconds: Int,
    val periodSeconds: Int,
    val progressFraction: Float,
    val algorithm: TotpAlgorithm,
    val digits: Int
)

/**
 * 100% offline RFC 6238 TOTP authenticator engine using standard JVM javax.crypto.Mac.
 * Supports both raw Base32 keys and standard otpauth://totp/... provisioning URIs.
 */
object TotpAuthenticatorService {

    private const val MIN_RAW_BASE32_CHARS = 8

    /**
     * Parses either an `otpauth://totp/...` URI or a raw Base32 secret string.
     * Returns null if the input does not represent a valid TOTP secret (e.g., static recovery codes).
     */
    fun parse(rawInput: String): TotpConfig? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            return parseOtpAuthUri(trimmed)
        }

        val normalized = normalizeBase32(trimmed)
        if (normalized.length < MIN_RAW_BASE32_CHARS) return null
        val decoded = decodeBase32(normalized) ?: return null
        if (decoded.size < 5) return null

        return TotpConfig(
            secretBase32 = normalized,
            algorithm = TotpAlgorithm.SHA1,
            digits = 6,
            periodSeconds = 30
        )
    }

    /**
     * Parses a standard `otpauth://totp/Issuer:account?secret=...&issuer=...&digits=6&period=30&algorithm=SHA1` URI.
     */
    fun parseOtpAuthUri(uriString: String): TotpConfig? {
        val trimmed = uriString.trim()
        val prefix = "otpauth://"
        if (!trimmed.startsWith(prefix, ignoreCase = true)) return null

        val withoutScheme = trimmed.substring(prefix.length)
        val slashIndex = withoutScheme.indexOf('/')
        if (slashIndex <= 0) return null

        val otpType = withoutScheme.substring(0, slashIndex).lowercase()
        if (otpType != "totp") return null

        val pathAndQuery = withoutScheme.substring(slashIndex + 1)
        val queryIndex = pathAndQuery.indexOf('?')
        val rawLabel = if (queryIndex >= 0) pathAndQuery.substring(0, queryIndex) else pathAndQuery
        val rawQuery = if (queryIndex >= 0) pathAndQuery.substring(queryIndex + 1) else ""

        val params = mutableMapOf<String, String>()
        if (rawQuery.isNotEmpty()) {
            rawQuery.split('&').forEach { pair ->
                val eqIdx = pair.indexOf('=')
                if (eqIdx > 0) {
                    val key = urlDecode(pair.substring(0, eqIdx)).lowercase()
                    val value = urlDecode(pair.substring(eqIdx + 1))
                    params[key] = value
                }
            }
        }

        val rawSecret = params["secret"] ?: return null
        val normalizedSecret = normalizeBase32(rawSecret)
        val decoded = decodeBase32(normalizedSecret) ?: return null
        if (decoded.isEmpty()) return null

        val decodedLabel = urlDecode(rawLabel)
        val colonIdx = decodedLabel.indexOf(':')
        val labelIssuer = if (colonIdx >= 0) decodedLabel.substring(0, colonIdx).trim() else ""
        val labelAccount = if (colonIdx >= 0) decodedLabel.substring(colonIdx + 1).trim() else decodedLabel.trim()

        val issuer = params["issuer"]?.trim().takeUnless { it.isNullOrEmpty() } ?: labelIssuer
        val digits = params["digits"]?.toIntOrNull()?.takeIf { it in 6..8 } ?: 6
        val period = params["period"]?.toIntOrNull()?.takeIf { it in 10..300 } ?: 30
        val algorithm = TotpAlgorithm.fromString(params["algorithm"])

        return TotpConfig(
            secretBase32 = normalizedSecret,
            issuer = issuer,
            accountName = labelAccount,
            algorithm = algorithm,
            digits = digits,
            periodSeconds = period
        )
    }

    /**
     * Builds a KeyURI-compliant `otpauth://totp/...` provisioning URI for offline QR transfer or Bitwarden export.
     */
    fun buildOtpAuthUri(
        config: TotpConfig,
        fallbackIssuer: String = "",
        fallbackAccount: String = ""
    ): String {
        val secret = normalizeBase32(config.secretBase32)
        val issuer = config.issuer.trim().ifBlank { fallbackIssuer.trim() }
        val account = config.accountName.trim().ifBlank { fallbackAccount.trim() }.ifBlank { "Account" }
        val label = if (issuer.isNotBlank()) "$issuer:$account" else account

        val params = mutableListOf("secret=${urlEncode(secret)}")
        if (issuer.isNotBlank()) {
            params.add("issuer=${urlEncode(issuer)}")
        }
        params.add("algorithm=${config.algorithm.label}")
        params.add("digits=${config.digits.coerceIn(6, 8)}")
        params.add("period=${config.periodSeconds.coerceIn(10, 300)}")

        return "otpauth://totp/${urlEncode(label)}?${params.joinToString("&")}"
    }

    private fun urlEncode(raw: String): String {
        return java.net.URLEncoder.encode(raw, StandardCharsets.UTF_8.name()).replace("+", "%20")
    }

    /**
     * Generates the current RFC 6238 TOTP code and countdown metadata for the given timestamp.
     */
    fun generateCode(
        config: TotpConfig,
        epochMillis: Long = System.currentTimeMillis()
    ): TotpCodeSnapshot? {
        val keyBytes = decodeBase32(config.secretBase32) ?: return null
        if (keyBytes.isEmpty()) return null

        val period = config.periodSeconds.coerceIn(10, 300)
        val digits = config.digits.coerceIn(6, 8)
        val epochSeconds = epochMillis / 1000L
        val counter = epochSeconds / period.toLong()
        val elapsedInPeriod = (epochSeconds % period.toLong()).toInt()
        val remaining = (period - elapsedInPeriod).coerceIn(1, period)

        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
        val mac = Mac.getInstance(config.algorithm.hmacName)
        mac.init(SecretKeySpec(keyBytes, config.algorithm.hmacName))
        val hash = mac.doFinal(counterBytes)

        val offset = hash[hash.size - 1].toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        val modulus = 10.0.pow(digits.toDouble()).toInt()
        val otp = (binary % modulus).toString().padStart(digits, '0')
        val formatted = formatCode(otp)

        val millisIntoPeriod = (epochMillis % (period * 1000L)).coerceAtLeast(0L)
        val progressFraction = (1f - (millisIntoPeriod.toFloat() / (period * 1000f))).coerceIn(0f, 1f)

        return TotpCodeSnapshot(
            code = otp,
            formattedCode = formatted,
            remainingSeconds = remaining,
            periodSeconds = period,
            progressFraction = progressFraction,
            algorithm = config.algorithm,
            digits = digits
        )
    }

    fun formatCode(code: String): String {
        return when (code.length) {
            6 -> "${code.substring(0, 3)} ${code.substring(3)}"
            8 -> "${code.substring(0, 4)} ${code.substring(4)}"
            else -> code
        }
    }

    fun normalizeBase32(input: String): String {
        return input
            .uppercase()
            .replace(" ", "")
            .replace("-", "")
            .replace("\n", "")
            .replace("\r", "")
            .replace("\t", "")
            .trimEnd('=')
    }

    /**
     * Strict RFC 4648 Base32 decoder (A-Z, 2-7). Returns null if any invalid character is present.
     */
    fun decodeBase32(input: String): ByteArray? {
        val cleaned = normalizeBase32(input)
        if (cleaned.isEmpty()) return null

        val out = ByteArray((cleaned.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0

        for (ch in cleaned) {
            val value = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in '2'..'7' -> (ch - '2') + 26
                else -> return null
            }
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIndex < out.size) {
                    out[outIndex++] = ((buffer shr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return if (outIndex == out.size) out else out.copyOf(outIndex)
    }

    private fun urlDecode(raw: String): String {
        return try {
            URLDecoder.decode(raw, StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            raw
        }
    }
}
