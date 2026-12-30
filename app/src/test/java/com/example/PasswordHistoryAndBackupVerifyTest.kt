package com.example

import com.example.service.BackupVerificationStatus
import com.example.service.PasswordChangeSource
import com.example.service.PasswordHistoryEntry
import com.example.service.VaultPasswordHistoryStore
import com.example.service.classifyBackupVerificationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException

class PasswordHistoryAndBackupVerifyTest {

    @Test
    fun recordChange_tracksManualAutofillAndRollbackInNewestFirstOrder() {
        var map: Map<Long, List<PasswordHistoryEntry>> = emptyMap()
        map = VaultPasswordHistoryStore.recordChange(
            currentMap = map,
            itemId = 42L,
            oldSecret = "alpha-pass-1",
            newSecret = "beta-pass-2",
            source = PasswordChangeSource.MANUAL_EDIT,
            changedAtMs = 1_000L
        )
        map = VaultPasswordHistoryStore.recordChange(
            currentMap = map,
            itemId = 42L,
            oldSecret = "beta-pass-2",
            newSecret = "gamma-pass-3",
            source = PasswordChangeSource.AUTOFILL_UPDATE,
            changedAtMs = 2_000L
        )
        map = VaultPasswordHistoryStore.recordChange(
            currentMap = map,
            itemId = 42L,
            oldSecret = "gamma-pass-3",
            newSecret = "alpha-pass-1",
            source = PasswordChangeSource.ROLLBACK,
            changedAtMs = 3_000L
        )

        val entries = map[42L].orEmpty()
        assertEquals(3, entries.size)
        assertEquals("gamma-pass-3", entries[0].previousSecret)
        assertEquals(PasswordChangeSource.ROLLBACK, entries[0].source)
        assertEquals("beta-pass-2", entries[1].previousSecret)
        assertEquals(PasswordChangeSource.AUTOFILL_UPDATE, entries[1].source)
        assertEquals("alpha-pass-1", entries[2].previousSecret)
        assertEquals(PasswordChangeSource.MANUAL_EDIT, entries[2].source)
    }

    @Test
    fun recordChange_skipsUnchangedBlankOrDuplicateHead() {
        var map: Map<Long, List<PasswordHistoryEntry>> = emptyMap()
        map = VaultPasswordHistoryStore.recordChange(map, 1L, "", "new", PasswordChangeSource.MANUAL_EDIT, 1L)
        map = VaultPasswordHistoryStore.recordChange(map, 1L, "same", "same", PasswordChangeSource.MANUAL_EDIT, 2L)
        assertTrue(map.isEmpty())

        map = VaultPasswordHistoryStore.recordChange(map, 1L, "old", "new1", PasswordChangeSource.MANUAL_EDIT, 10L)
        map = VaultPasswordHistoryStore.recordChange(map, 1L, "old", "new2", PasswordChangeSource.MANUAL_EDIT, 20L)
        assertEquals(1, map[1L]?.size)
    }

    @Test
    fun recordChange_enforcesMaxEntriesCapPerItem() {
        var map: Map<Long, List<PasswordHistoryEntry>> = emptyMap()
        for (i in 1..15) {
            map = VaultPasswordHistoryStore.recordChange(
                currentMap = map,
                itemId = 7L,
                oldSecret = "secret-$i",
                newSecret = "secret-${i + 1}",
                source = PasswordChangeSource.MANUAL_EDIT,
                changedAtMs = i * 100L
            )
        }
        val entries = map[7L].orEmpty()
        assertEquals(VaultPasswordHistoryStore.MAX_ENTRIES_PER_ITEM, entries.size)
        assertEquals("secret-15", entries.first().previousSecret)
        assertEquals("secret-6", entries.last().previousSecret)
    }

    @Test
    fun encodeDecode_roundTripsSpecialCharactersUnicodeAndTabs() {
        val tricky = "p@ss\tword\nwith \"quotes\" + %20 & khóa bảo mật 🔐"
        val map = mapOf(
            99L to listOf(
                PasswordHistoryEntry(tricky, 1_700_000_000_000L, PasswordChangeSource.AUTOFILL_UPDATE),
                PasswordHistoryEntry("second-secret!", 1_600_000_000_000L, PasswordChangeSource.MANUAL_EDIT)
            )
        )
        val encoded = VaultPasswordHistoryStore.encode(map)
        val decoded = VaultPasswordHistoryStore.decode(encoded)

        assertEquals(map, decoded)
        assertEquals(2, VaultPasswordHistoryStore.countTotalEntries(decoded))
    }

    @Test
    fun mergeMapsAndRemoveItemHistory_behavePredictably() {
        val base = mapOf(
            1L to listOf(PasswordHistoryEntry("old-1", 100L, PasswordChangeSource.MANUAL_EDIT)),
            2L to listOf(PasswordHistoryEntry("old-2", 200L, PasswordChangeSource.MANUAL_EDIT))
        )
        val incoming = mapOf(
            1L to listOf(
                PasswordHistoryEntry("old-1", 100L, PasswordChangeSource.MANUAL_EDIT),
                PasswordHistoryEntry("newer-1", 300L, PasswordChangeSource.AUTOFILL_UPDATE)
            )
        )
        val merged = VaultPasswordHistoryStore.mergeMaps(base, incoming)
        assertEquals(2, merged[1L]?.size)
        assertEquals("newer-1", merged[1L]?.first()?.previousSecret)
        assertEquals(1, merged[2L]?.size)

        val pruned = VaultPasswordHistoryStore.removeItemHistory(merged, setOf(1L))
        assertEquals(setOf(2L), pruned.keys)
    }

    @Test
    fun classifyBackupVerificationException_mapsAuthFailureVsCorruption() {
        assertEquals(
            BackupVerificationStatus.WRONG_PASSPHRASE,
            classifyBackupVerificationException(AEADBadTagException("tag mismatch"))
        )
        assertEquals(
            BackupVerificationStatus.WRONG_PASSPHRASE,
            classifyBackupVerificationException(BadPaddingException("bad pad"))
        )
        assertEquals(
            BackupVerificationStatus.CORRUPTED,
            classifyBackupVerificationException(IllegalArgumentException("bad base64"))
        )
        assertEquals(
            BackupVerificationStatus.CORRUPTED,
            classifyBackupVerificationException(RuntimeException("malformed json"))
        )
    }
}
