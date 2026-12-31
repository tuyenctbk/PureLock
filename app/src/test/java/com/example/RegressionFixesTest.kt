package com.example

import android.text.InputType
import com.example.service.PasswordChangeSource
import com.example.service.PasswordHistoryEntry
import com.example.service.PureLockAutofillService
import com.example.service.VaultPasswordHistoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RegressionFixesTest {

    @Test
    fun autofill_isPasswordInputType_doesNotFalsePositiveOnUriOrDate() {
        val service = PureLockAutofillService()

        // Must reject URI & Date fields that share bitmask 0x10 with TYPE_NUMBER_VARIATION_PASSWORD
        assertFalse(service.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI))
        assertFalse(service.isPasswordInputType(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_DATE))
        assertFalse(service.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(service.isPasswordInputType(InputType.TYPE_CLASS_NUMBER))

        // Must accept actual password input types
        assertTrue(service.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(service.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(service.isPasswordInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertTrue(service.isPasswordInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun passwordHistory_remappingPreventsOrphanedOrCrossWiredIds() {
        val backupHistory = mapOf(
            10L to listOf(PasswordHistoryEntry("oldA", 1_000L, PasswordChangeSource.MANUAL_EDIT)),
            20L to listOf(PasswordHistoryEntry("oldB", 2_000L, PasswordChangeSource.AUTOFILL_UPDATE)),
            99L to listOf(PasswordHistoryEntry("orphan", 3_000L, PasswordChangeSource.MANUAL_EDIT))
        )
        val oldIdToNewId = mapOf(10L to 101L, 20L to 102L)
        val remapped = backupHistory.mapNotNull { (oldId, history) ->
            oldIdToNewId[oldId]?.let { newId -> newId to history }
        }.toMap()

        val existing = mapOf(
            10L to listOf(PasswordHistoryEntry("existingItem10", 500L, PasswordChangeSource.MANUAL_EDIT))
        )
        val merged = VaultPasswordHistoryStore.mergeMaps(existing, remapped)

        assertEquals(listOf("existingItem10"), merged[10L]?.map { it.previousSecret })
        assertEquals(listOf("oldA"), merged[101L]?.map { it.previousSecret })
        assertEquals(listOf("oldB"), merged[102L]?.map { it.previousSecret })
        assertFalse(merged.containsKey(99L))
    }
}
