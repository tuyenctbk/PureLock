package com.example

import com.example.data.model.EncryptedVaultEntity
import com.example.service.AutofillSaveAction
import com.example.service.AutofillSavePlanner
import com.example.service.VaultHealthAnalyzer
import com.example.ui.VaultSortOption
import com.example.ui.computeBulkTargetFavoriteState
import com.example.ui.computeBulkTargetPinState
import com.example.ui.sortVaultItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutofillSaveAndVaultSortTest {

    @Test
    fun shouldPromptSave_blocksOwnPackageAndZeroPasswordFields() {
        assertFalse(AutofillSavePlanner.shouldPromptSave(0, "com.example.browser", "com.soloprono.purelock"))
        assertFalse(AutofillSavePlanner.shouldPromptSave(1, "com.soloprono.purelock", "com.soloprono.purelock"))
        assertFalse(AutofillSavePlanner.shouldPromptSave(1, "COM.SOLOPRONO.PURELOCK", "com.soloprono.purelock"))
        assertTrue(AutofillSavePlanner.shouldPromptSave(1, "com.android.chrome", "com.soloprono.purelock"))
    }

    @Test
    fun domainNormalizationAndTitleDerivation_handleSubdomainsAndPackages() {
        assertEquals("google.com", AutofillSavePlanner.extractBaseDomain("https://accounts.google.com/signin"))
        assertEquals("bbc.co.uk", AutofillSavePlanner.extractBaseDomain("www.news.bbc.co.uk"))
        assertEquals("Google", AutofillSavePlanner.deriveDisplayTitle(setOf("accounts.google.com"), "com.android.chrome"))
        assertEquals("Spotify", AutofillSavePlanner.deriveDisplayTitle(emptySet(), "com.spotify.music"))
        assertTrue(AutofillSavePlanner.sitesMatch("github.com", "gist.github.com", "com.android.chrome"))
        assertTrue(AutofillSavePlanner.sitesMatch("com.spotify.music", "com.spotify.music", "com.spotify.music"))
        assertFalse(AutofillSavePlanner.sitesMatch("github.com", "gitlab.com", "com.android.chrome"))
    }

    @Test
    fun planSave_insertsNewLoginWhenNoMatchExists() {
        val action = AutofillSavePlanner.planSave(
            existingItems = emptyList(),
            username = "alice@example.com",
            password = "Strong!Password99",
            webDomains = setOf("login.example.com"),
            targetPackage = "com.android.chrome",
            nowMs = 1_000L
        )
        assertTrue(action is AutofillSaveAction.Insert)
        val inserted = (action as AutofillSaveAction.Insert).entity
        assertEquals("Example", inserted.title)
        assertEquals("PASSWORD", inserted.category)
        assertEquals("alice@example.com", inserted.username)
        assertEquals("login.example.com", inserted.websiteOrApp)
        assertEquals("Strong!Password99", inserted.secretContent)
        assertEquals(1_000L, inserted.updatedTimestamp)
    }

    @Test
    fun planSave_updatesChangedPasswordAndPreservesMetadata() {
        val existing = EncryptedVaultEntity(
            id = 42L,
            title = "GitHub Work",
            secretContent = "OldPass#123",
            category = "PASSWORD",
            username = "dev@company.com",
            websiteOrApp = "github.com",
            notes = "Hardware key backup",
            isPinned = true,
            isFavorite = true,
            timestamp = 500L,
            updatedTimestamp = 600L
        )

        val action = AutofillSavePlanner.planSave(
            existingItems = listOf(existing),
            username = "DEV@company.com",
            password = "NewUltraStrong!Pass2026",
            webDomains = setOf("github.com"),
            targetPackage = "com.github.android",
            nowMs = 2_000L
        )

        assertTrue(action is AutofillSaveAction.Update)
        val updated = (action as AutofillSaveAction.Update).entity
        assertEquals(42L, updated.id)
        assertEquals("GitHub Work", updated.title)
        assertEquals("NewUltraStrong!Pass2026", updated.secretContent)
        assertEquals("Hardware key backup", updated.notes)
        assertTrue(updated.isPinned)
        assertTrue(updated.isFavorite)
        assertEquals(500L, updated.timestamp)
        assertEquals(2_000L, updated.updatedTimestamp)
    }

    @Test
    fun planSave_skipsExactDuplicateAndIgnoresBlankPassword() {
        val existing = EncryptedVaultEntity(
            id = 7L,
            title = "Example",
            secretContent = "SameSecret#12",
            category = "PASSWORD",
            username = "alice@example.com",
            websiteOrApp = "example.com"
        )

        val duplicate = AutofillSavePlanner.planSave(
            existingItems = listOf(existing),
            username = "alice@example.com",
            password = "SameSecret#12",
            webDomains = setOf("www.example.com"),
            targetPackage = "com.android.chrome"
        )
        assertEquals(AutofillSaveAction.SkipDuplicate(7L), duplicate)

        val ignored = AutofillSavePlanner.planSave(
            existingItems = listOf(existing),
            username = "alice@example.com",
            password = "   ",
            webDomains = setOf("www.example.com"),
            targetPackage = "com.android.chrome"
        )
        assertTrue(ignored is AutofillSaveAction.Ignore)
    }

    @Test
    fun planSave_fillsBlankUsernameWhenSingleSiteMatchExists() {
        val existing = EncryptedVaultEntity(
            id = 11L,
            title = "Dropbox",
            secretContent = "Drop!Secret9",
            category = "PASSWORD",
            username = "",
            websiteOrApp = "dropbox.com"
        )

        val action = AutofillSavePlanner.planSave(
            existingItems = listOf(existing),
            username = "user@dropbox.com",
            password = "Drop!Secret9",
            webDomains = setOf("dropbox.com"),
            targetPackage = "com.dropbox.android",
            nowMs = 3_000L
        )
        assertTrue(action is AutofillSaveAction.Update)
        val updated = (action as AutofillSaveAction.Update).entity
        assertEquals("user@dropbox.com", updated.username)
    }

    @Test
    fun sortVaultItems_handlesPinnedRecentNameCategoryAndHealthIssues() {
        val now = 300L * 24L * 60L * 60L * 1000L
        val strongPinned = EncryptedVaultEntity(
            id = 1L,
            title = "Zebra Strong",
            secretContent = "X9%vL2!pQ8@mK4#zR",
            category = "PASSWORD",
            isPinned = true,
            updatedTimestamp = now
        )
        val weakEntry = EncryptedVaultEntity(
            id = 2L,
            title = "Alpha Weak",
            secretContent = "1234",
            category = "PASSWORD",
            isFavorite = false,
            updatedTimestamp = now - 10_000L
        )
        val reusedA = EncryptedVaultEntity(
            id = 3L,
            title = "Charlie Reused",
            secretContent = "SharedPass99!",
            category = "PASSWORD",
            updatedTimestamp = now - 5_000L
        )
        val reusedB = EncryptedVaultEntity(
            id = 4L,
            title = "Bravo Reused",
            secretContent = "SharedPass99!",
            category = "PASSWORD",
            updatedTimestamp = now - 2_000L
        )
        val cardNote = EncryptedVaultEntity(
            id = 5L,
            title = "Delta Card",
            secretContent = "4111-1111",
            category = "CARD",
            isFavorite = true,
            updatedTimestamp = now - 1_000L
        )

        val all = listOf(strongPinned, weakEntry, reusedA, reusedB, cardNote)
        val health = VaultHealthAnalyzer.analyze(all, nowMillis = now)

        val pinnedRecent = sortVaultItems(all, VaultSortOption.PINNED_RECENT, isInTrash = false, healthReport = health)
        assertEquals(listOf(1L, 5L, 4L, 3L, 2L), pinnedRecent.map { it.id })

        val nameAsc = sortVaultItems(all, VaultSortOption.NAME_ASC, isInTrash = false, healthReport = health)
        assertEquals(listOf(1L, 2L, 4L, 3L, 5L), nameAsc.map { it.id })

        val byCategory = sortVaultItems(all, VaultSortOption.CATEGORY, isInTrash = false, healthReport = health)
        assertEquals(listOf(1L, 5L, 2L, 4L, 3L), byCategory.map { it.id })

        val healthFirst = sortVaultItems(all, VaultSortOption.HEALTH_ISSUES, isInTrash = false, healthReport = health)
        // Reused (4, 3) first, then Weak (2), then Healthy Pinned (1), then Card (5)
        assertEquals(listOf(4L, 3L, 2L, 1L, 5L), healthFirst.map { it.id })
    }

    @Test
    fun bulkTargetStateHelpers_flipToFalseOnlyWhenAllSelectedAreAlreadySet() {
        val a = EncryptedVaultEntity(id = 1L, title = "A", secretContent = "s", isPinned = true, isFavorite = true)
        val b = EncryptedVaultEntity(id = 2L, title = "B", secretContent = "s", isPinned = false, isFavorite = true)

        assertTrue(computeBulkTargetPinState(listOf(a, b)))
        assertFalse(computeBulkTargetPinState(listOf(a)))
        assertFalse(computeBulkTargetFavoriteState(listOf(a, b)))
        assertTrue(computeBulkTargetFavoriteState(listOf(a.copy(isFavorite = false))))
    }
}
