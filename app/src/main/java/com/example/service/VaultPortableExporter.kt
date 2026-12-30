package com.example.service

import com.example.data.model.EncryptedVaultEntity
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class VaultExportFormat(
    val mimeType: String,
    val extension: String,
    val idTag: String
) {
    CHROME_CSV("text/csv", "csv", "chrome_csv"),
    BITWARDEN_CSV("text/csv", "csv", "bitwarden_csv"),
    JSON("application/json", "json", "json")
}

data class VaultExportResult(
    val format: VaultExportFormat,
    val content: String,
    val exportedCount: Int
)

/**
 * Pure-Kotlin offline vault exporter supporting Chrome CSV, Bitwarden CSV, and portable JSON.
 * Never logs plaintext secrets and excludes trashed entries.
 */
object VaultPortableExporter {

    private val PASSWORD_CATEGORIES = setOf("PASSWORD", "CREDENTIAL")

    /**
     * Constant-time Master PIN verification before unlocking plaintext export.
     */
    fun verifyExportPin(enteredPin: String, expectedPin: String): Boolean {
        if (expectedPin.isBlank()) return true
        val entered = enteredPin.trim()
        if (entered.isEmpty()) return false
        return MessageDigest.isEqual(
            entered.toByteArray(StandardCharsets.UTF_8),
            expectedPin.trim().toByteArray(StandardCharsets.UTF_8)
        )
    }

    fun countExportableItems(
        items: List<EncryptedVaultEntity>,
        format: VaultExportFormat
    ): Int {
        val active = items.filter { !it.isDeleted }
        return when (format) {
            VaultExportFormat.CHROME_CSV -> active.count { it.category.uppercase(Locale.ROOT) in PASSWORD_CATEGORIES }
            VaultExportFormat.BITWARDEN_CSV -> active.size
            VaultExportFormat.JSON -> active.size
        }
    }

    fun defaultFileName(
        format: VaultExportFormat,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
        val slug = when (format) {
            VaultExportFormat.CHROME_CSV -> "chrome-passwords"
            VaultExportFormat.BITWARDEN_CSV -> "bitwarden-vault"
            VaultExportFormat.JSON -> "vault-export"
        }
        return "purelock-$slug-$dateStamp.${format.extension}"
    }

    fun exportVault(
        items: List<EncryptedVaultEntity>,
        format: VaultExportFormat,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): VaultExportResult {
        val active = items.filter { !it.isDeleted }
        return when (format) {
            VaultExportFormat.CHROME_CSV -> exportChromeCsv(active)
            VaultExportFormat.BITWARDEN_CSV -> exportBitwardenCsv(active)
            VaultExportFormat.JSON -> exportPortableJson(active, exportedAtMillis)
        }
    }

    internal fun escapeCsvField(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    internal fun escapeJsonString(value: String): String {
        val sb = StringBuilder(value.length + 16)
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000c' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
        return sb.toString()
    }

    private fun exportChromeCsv(activeItems: List<EncryptedVaultEntity>): VaultExportResult {
        val rows = activeItems.filter { it.category.uppercase(Locale.ROOT) in PASSWORD_CATEGORIES }
        val sb = StringBuilder()
        sb.append("name,url,username,password,note\n")
        for (item in rows) {
            val fields = listOf(
                item.title,
                item.websiteOrApp,
                item.username,
                item.secretContent,
                item.notes
            )
            sb.append(fields.joinToString(",") { escapeCsvField(it) })
            sb.append('\n')
        }
        return VaultExportResult(VaultExportFormat.CHROME_CSV, sb.toString(), rows.size)
    }

    private fun exportBitwardenCsv(activeItems: List<EncryptedVaultEntity>): VaultExportResult {
        val sb = StringBuilder()
        sb.append("folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n")
        for (item in activeItems) {
            val catUpper = item.category.uppercase(Locale.ROOT)
            val isNote = catUpper == "NOTE"
            val isTotp = catUpper == "CODE_2FA"
            val type = if (isNote) "note" else "login"
            val folder = item.category
            val favorite = if (item.isFavorite) "1" else "0"
            val notes = if (isNote) item.secretContent else item.notes
            val loginPassword = if (isNote || isTotp) "" else item.secretContent
            val loginTotp = if (isTotp) {
                val parsed = TotpAuthenticatorService.parse(item.secretContent)
                if (parsed != null) {
                    TotpAuthenticatorService.buildOtpAuthUri(
                        config = parsed,
                        fallbackIssuer = item.title,
                        fallbackAccount = item.username
                    )
                } else {
                    item.secretContent
                }
            } else {
                ""
            }
            val fields = listOf(
                folder,
                favorite,
                type,
                item.title,
                notes,
                "",
                "0",
                item.websiteOrApp,
                item.username,
                loginPassword,
                loginTotp
            )
            sb.append(fields.joinToString(",") { escapeCsvField(it) })
            sb.append('\n')
        }
        return VaultExportResult(VaultExportFormat.BITWARDEN_CSV, sb.toString(), activeItems.size)
    }

    private fun exportPortableJson(
        activeItems: List<EncryptedVaultEntity>,
        exportedAtMillis: Long
    ): VaultExportResult {
        val sb = StringBuilder()
        sb.append("{\n")
        sb.append("  \"format\": \"purelock-portable-v1\",\n")
        sb.append("  \"exportedAt\": ").append(exportedAtMillis).append(",\n")
        sb.append("  \"itemCount\": ").append(activeItems.size).append(",\n")
        sb.append("  \"items\": [")
        if (activeItems.isNotEmpty()) {
            sb.append('\n')
            activeItems.forEachIndexed { index, item ->
                sb.append("    {\n")
                sb.append("      \"title\": ").append(escapeJsonString(item.title)).append(",\n")
                sb.append("      \"category\": ").append(escapeJsonString(item.category)).append(",\n")
                sb.append("      \"username\": ").append(escapeJsonString(item.username)).append(",\n")
                sb.append("      \"websiteOrApp\": ").append(escapeJsonString(item.websiteOrApp)).append(",\n")
                sb.append("      \"secretContent\": ").append(escapeJsonString(item.secretContent)).append(",\n")
                sb.append("      \"notes\": ").append(escapeJsonString(item.notes)).append(",\n")
                sb.append("      \"isPinned\": ").append(item.isPinned).append(",\n")
                sb.append("      \"isFavorite\": ").append(item.isFavorite).append(",\n")
                sb.append("      \"timestamp\": ").append(item.timestamp).append(",\n")
                sb.append("      \"updatedTimestamp\": ").append(item.updatedTimestamp).append('\n')
                sb.append("    }")
                if (index < activeItems.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("  ")
        }
        sb.append("]\n")
        sb.append("}\n")
        return VaultExportResult(VaultExportFormat.JSON, sb.toString(), activeItems.size)
    }
}
