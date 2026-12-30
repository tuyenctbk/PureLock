package com.example.service

import com.example.data.model.EncryptedVaultEntity
import java.util.Locale

sealed interface AutofillSaveAction {
    data class Insert(val entity: EncryptedVaultEntity) : AutofillSaveAction
    data class Update(val entity: EncryptedVaultEntity, val previousTitle: String) : AutofillSaveAction
    data class SkipDuplicate(val existingId: Long) : AutofillSaveAction
    data class Ignore(val reason: String) : AutofillSaveAction
}

/**
 * Pure-Kotlin planner for Android Autofill save and update requests.
 * Handles domain/package normalization, display title derivation,
 * duplicate detection, and insert-vs-update decisions without Android framework dependencies.
 */
object AutofillSavePlanner {

    private val SAVEABLE_CATEGORIES = setOf("PASSWORD", "CREDENTIAL")
    private val GENERIC_PACKAGE_PREFIXES = setOf("com", "org", "net", "io", "app", "co", "me", "dev", "android")
    private val MULTI_PART_TLDS = setOf("co.uk", "org.uk", "com.au", "com.br", "co.jp", "co.in", "com.mx", "co.kr")

    fun shouldPromptSave(
        passwordFieldCount: Int,
        targetPackage: String,
        ownPackage: String
    ): Boolean {
        if (passwordFieldCount <= 0) return false
        val target = targetPackage.trim().lowercase(Locale.ROOT)
        val own = ownPackage.trim().lowercase(Locale.ROOT)
        if (own.isNotBlank() && target == own) return false
        return true
    }

    fun normalizeDomain(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.ROOT)
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .removePrefix("www.")
            .removePrefix("m.")
        return cleaned
    }

    fun normalizeWebsiteOrApp(webDomains: Set<String>, targetPackage: String): String {
        val bestDomain = webDomains
            .map { normalizeDomain(it) }
            .firstOrNull { it.isNotBlank() }
        if (bestDomain != null) return bestDomain
        return targetPackage.trim().lowercase(Locale.ROOT)
    }

    fun extractBaseDomain(host: String): String {
        val normalized = normalizeDomain(host)
        val parts = normalized.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return normalized
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        return if (lastTwo in MULTI_PART_TLDS && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    fun deriveDisplayTitle(webDomains: Set<String>, targetPackage: String): String {
        val primaryDomain = webDomains
            .map { normalizeDomain(it) }
            .firstOrNull { it.isNotBlank() }

        val rawToken = if (primaryDomain != null) {
            val base = extractBaseDomain(primaryDomain)
            base.substringBefore('.')
        } else {
            val parts = targetPackage.trim().lowercase(Locale.ROOT)
                .split('.')
                .filter { it.isNotBlank() }
            parts.firstOrNull { it !in GENERIC_PACKAGE_PREFIXES && it.length >= 2 }
                ?: parts.lastOrNull()
                ?: "Account"
        }

        return rawToken
            .replace('-', ' ')
            .replace('_', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { segment ->
                segment.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
                }
            }
            .ifBlank { "Account" }
    }

    fun sitesMatch(existingSiteOrApp: String, candidateSite: String, targetPackage: String): Boolean {
        val existingNorm = normalizeDomain(existingSiteOrApp)
        val candidateNorm = normalizeDomain(candidateSite)
        val pkgNorm = targetPackage.trim().lowercase(Locale.ROOT)

        if (existingNorm.isBlank()) return false

        if (candidateNorm.isNotBlank()) {
            if (existingNorm == candidateNorm) return true
            if (existingNorm.contains('.') && candidateNorm.contains('.') &&
                extractBaseDomain(existingNorm) == extractBaseDomain(candidateNorm)
            ) {
                return true
            }
        }

        if (pkgNorm.isNotBlank() && existingSiteOrApp.trim().lowercase(Locale.ROOT) == pkgNorm) {
            return true
        }
        return false
    }

    /**
     * Decides whether a captured Autofill login should insert a new encrypted vault entry,
     * update an existing matching entry's password/username, skip as duplicate, or be ignored.
     */
    fun planSave(
        existingItems: List<EncryptedVaultEntity>,
        username: String,
        password: String,
        webDomains: Set<String>,
        targetPackage: String,
        nowMs: Long = System.currentTimeMillis()
    ): AutofillSaveAction {
        val cleanPassword = password
        if (cleanPassword.isBlank()) {
            return AutofillSaveAction.Ignore("empty_password")
        }

        val cleanUsername = username.trim()
        val normalizedSite = normalizeWebsiteOrApp(webDomains, targetPackage)
        if (normalizedSite.isBlank()) {
            return AutofillSaveAction.Ignore("missing_origin")
        }

        val matchingSiteItems = existingItems.filter { item ->
            !item.isDeleted &&
                item.category.uppercase(Locale.ROOT) in SAVEABLE_CATEGORIES &&
                sitesMatch(item.websiteOrApp, normalizedSite, targetPackage)
        }

        // Exact username match takes priority; otherwise match an entry with blank username
        val existingMatch = matchingSiteItems.firstOrNull { item ->
            cleanUsername.isNotBlank() && item.username.trim().equals(cleanUsername, ignoreCase = true)
        } ?: matchingSiteItems.firstOrNull { item ->
            cleanUsername.isBlank() && item.username.isBlank()
        } ?: matchingSiteItems.firstOrNull { item ->
            item.username.isBlank() && cleanUsername.isNotBlank() && matchingSiteItems.size == 1
        }

        if (existingMatch != null) {
            val passwordUnchanged = existingMatch.secretContent == cleanPassword
            val usernameUnchanged = existingMatch.username.trim().equals(cleanUsername, ignoreCase = true) ||
                cleanUsername.isBlank()

            if (passwordUnchanged && usernameUnchanged) {
                return AutofillSaveAction.SkipDuplicate(existingMatch.id)
            }

            val updatedEntity = existingMatch.copy(
                secretContent = cleanPassword,
                username = existingMatch.username.ifBlank { cleanUsername },
                websiteOrApp = existingMatch.websiteOrApp.ifBlank { normalizedSite },
                updatedTimestamp = nowMs
            )
            return AutofillSaveAction.Update(
                entity = updatedEntity,
                previousTitle = existingMatch.title
            )
        }

        val derivedTitle = deriveDisplayTitle(webDomains, targetPackage)
        val newEntity = EncryptedVaultEntity(
            title = derivedTitle,
            secretContent = cleanPassword,
            category = "PASSWORD",
            username = cleanUsername,
            websiteOrApp = normalizedSite,
            notes = "",
            isPinned = false,
            isFavorite = false,
            timestamp = nowMs,
            updatedTimestamp = nowMs
        )
        return AutofillSaveAction.Insert(newEntity)
    }
}
