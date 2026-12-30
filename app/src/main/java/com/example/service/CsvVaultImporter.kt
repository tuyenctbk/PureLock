package com.example.service

import android.content.Context
import android.net.Uri
import com.example.data.model.EncryptedVaultEntity
import java.nio.charset.StandardCharsets

enum class CsvSourceFormat {
    CHROME,
    BITWARDEN,
    ONE_PASSWORD,
    GENERIC
}

data class CsvImportPreview(
    val sourceFormat: CsvSourceFormat,
    val totalRowsParsed: Int,
    val newLoginItems: List<EncryptedVaultEntity>,
    val newTotpItems: List<EncryptedVaultEntity>,
    val duplicateCount: Int,
    val skippedInvalidCount: Int
) {
    val totalNewItems: Int get() = newLoginItems.size + newTotpItems.size
    val allNewEntities: List<EncryptedVaultEntity> get() = newLoginItems + newTotpItems
}

/**
 * 100% offline, zero-permission RFC 4180 CSV parser & deduplicating vault importer.
 * Supports Google Chrome / Edge / Brave, Bitwarden (including login_totp live 2FA extraction),
 * 1Password / KeePass, and generic password CSV exports.
 */
object CsvVaultImporter {

    private const val MAX_CSV_BYTES = 8 * 1024 * 1024 // 8 MB safety cap

    fun readCsvFromUri(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > MAX_CSV_BYTES) return null
                String(bytes, StandardCharsets.UTF_8)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Parses CSV text into a preview of deduplicated [EncryptedVaultEntity] items ready for Room insertion.
     */
    fun parseAndPreview(
        csvText: String,
        existingItems: List<EncryptedVaultEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): CsvImportPreview? {
        val rows = parseCsvRows(csvText)
        if (rows.size < 2) return null

        val headers = rows.first().map { normalizeHeader(it) }
        if (headers.all { it.isBlank() }) return null

        val format = detectFormat(headers)

        val titleIdx = findColumn(headers, "name", "title", "service", "account", "site")
        val urlIdx = findColumn(headers, "login_uri", "url", "uri", "website", "hostname", "origin")
        val userIdx = findColumn(headers, "login_username", "username", "user", "email", "login", "account_name")
        val passIdx = findColumn(headers, "login_password", "password", "pass", "secret", "pwd")
        val notesIdx = findColumn(headers, "notes", "note", "extra", "comment", "comments")
        val totpIdx = findColumn(headers, "login_totp", "totp", "otp", "otpauth", "2fa", "two_factor")
        val typeIdx = findColumn(headers, "type", "category")
        val favoriteIdx = findColumn(headers, "favorite", "favourite", "starred")

        if (passIdx < 0 && notesIdx < 0 && totpIdx < 0) return null

        val existingKeys = existingItems
            .asSequence()
            .filterNot { it.isDeleted }
            .map { dedupeKey(it) }
            .toMutableSet()

        val newLogins = mutableListOf<EncryptedVaultEntity>()
        val newTotps = mutableListOf<EncryptedVaultEntity>()
        var duplicateCount = 0
        var skippedInvalid = 0
        var parsedRows = 0

        for (rowIndex in 1 until rows.size) {
            val row = rows[rowIndex]
            if (row.all { it.isBlank() }) continue
            parsedRows++

            val rawTitle = row.cell(titleIdx)
            val rawUrl = row.cell(urlIdx)
            val rawUser = row.cell(userIdx)
            val rawPass = row.cell(passIdx)
            val rawNotes = row.cell(notesIdx)
            val rawTotp = row.cell(totpIdx)
            val rawType = row.cell(typeIdx).lowercase()
            val isFav = row.cell(favoriteIdx).let {
                it == "1" || it.equals("true", ignoreCase = true) || it.equals("yes", ignoreCase = true)
            }

            val resolvedTitle = rawTitle.ifBlank {
                extractHostTitle(rawUrl).ifBlank {
                    rawUser.ifBlank { "Imported Item #$parsedRows" }
                }
            }

            var rowProducedAnything = false

            val isSecureNote = rawType == "note" || rawType == "secure note" ||
                (rawPass.isBlank() && rawNotes.isNotBlank() && rawTotp.isBlank())

            if (isSecureNote && rawNotes.isNotBlank()) {
                val entity = EncryptedVaultEntity(
                    id = 0L,
                    title = resolvedTitle,
                    secretContent = rawNotes,
                    category = "NOTE",
                    username = rawUser,
                    websiteOrApp = rawUrl,
                    notes = "",
                    isFavorite = isFav,
                    timestamp = nowMillis,
                    updatedTimestamp = nowMillis
                )
                rowProducedAnything = true
                if (existingKeys.add(dedupeKey(entity))) {
                    newLogins.add(entity)
                } else {
                    duplicateCount++
                }
            } else if (rawPass.isNotBlank()) {
                val entity = EncryptedVaultEntity(
                    id = 0L,
                    title = resolvedTitle,
                    secretContent = rawPass,
                    category = "PASSWORD",
                    username = rawUser,
                    websiteOrApp = rawUrl,
                    notes = rawNotes,
                    isFavorite = isFav,
                    timestamp = nowMillis,
                    updatedTimestamp = nowMillis
                )
                rowProducedAnything = true
                if (existingKeys.add(dedupeKey(entity))) {
                    newLogins.add(entity)
                } else {
                    duplicateCount++
                }
            }

            // Extract embedded Bitwarden / 1Password TOTP secret as a live 2FA entry
            if (rawTotp.isNotBlank() && TotpAuthenticatorService.parse(rawTotp) != null) {
                val totpTitle = if (resolvedTitle.contains("2FA", ignoreCase = true)) {
                    resolvedTitle
                } else {
                    "$resolvedTitle (2FA)"
                }
                val totpEntity = EncryptedVaultEntity(
                    id = 0L,
                    title = totpTitle,
                    secretContent = rawTotp.trim(),
                    category = "CODE_2FA",
                    username = rawUser,
                    websiteOrApp = rawUrl,
                    notes = "",
                    isFavorite = isFav,
                    timestamp = nowMillis,
                    updatedTimestamp = nowMillis
                )
                rowProducedAnything = true
                if (existingKeys.add(dedupeKey(totpEntity))) {
                    newTotps.add(totpEntity)
                } else {
                    duplicateCount++
                }
            }

            if (!rowProducedAnything) {
                skippedInvalid++
            }
        }

        if (parsedRows == 0) return null

        return CsvImportPreview(
            sourceFormat = format,
            totalRowsParsed = parsedRows,
            newLoginItems = newLogins,
            newTotpItems = newTotps,
            duplicateCount = duplicateCount,
            skippedInvalidCount = skippedInvalid
        )
    }

    /**
     * Strict RFC 4180 CSV parser supporting UTF-8 BOM, quoted fields, escaped quotes (""),
     * commas inside quotes, and multiline quoted values.
     */
    fun parseCsvRows(rawText: String): List<List<String>> {
        val text = rawText.removePrefix("\uFEFF")
        if (text.isBlank()) return emptyList()

        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        field.append('"')
                        i += 2
                        continue
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < len && text[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow)
                        currentRow = mutableListOf()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow)
        }
        return rows
    }

    private fun normalizeHeader(raw: String): String =
        raw.trim().lowercase().replace('-', '_').replace(' ', '_')

    private fun detectFormat(headers: List<String>): CsvSourceFormat {
        val set = headers.toSet()
        return when {
            set.contains("login_username") || set.contains("login_password") || set.contains("login_totp") ->
                CsvSourceFormat.BITWARDEN
            set.contains("name") && set.contains("url") && set.contains("username") && set.contains("password") ->
                CsvSourceFormat.CHROME
            set.contains("title") && (set.contains("website") || set.contains("otpauth") || set.contains("notes")) ->
                CsvSourceFormat.ONE_PASSWORD
            else -> CsvSourceFormat.GENERIC
        }
    }

    private fun findColumn(headers: List<String>, vararg candidates: String): Int {
        for (candidate in candidates) {
            val idx = headers.indexOf(candidate)
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun List<String>.cell(index: Int): String =
        if (index in indices) this[index].trim() else ""

    private fun extractHostTitle(url: String): String {
        if (url.isBlank()) return ""
        val stripped = url.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        return stripped.substringBefore('/').substringBefore('?').substringBefore(':')
    }

    private fun dedupeKey(item: EncryptedVaultEntity): String {
        return if (item.category == "CODE_2FA") {
            "2FA|${item.title.trim().lowercase()}|${item.secretContent.trim()}"
        } else {
            "${item.category}|${item.title.trim().lowercase()}|${item.username.trim().lowercase()}|${item.secretContent}"
        }
    }
}
