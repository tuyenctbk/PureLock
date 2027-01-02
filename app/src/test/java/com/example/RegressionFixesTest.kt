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

    @Test
    fun appIcon_monochromeUsesEvenOddCutoutWithoutOpaqueWhiteFill() {
        val monochromeFile = java.io.File("src/main/res/drawable/ic_launcher_monochrome.xml")
        assertTrue("ic_launcher_monochrome.xml must exist", monochromeFile.exists())
        val xml = monochromeFile.readText()
        assertFalse("Monochrome icon must not use opaque #FFFFFF fill for keyhole cutout", xml.contains("#FFFFFF", ignoreCase = true))
        assertTrue("Monochrome icon must use evenOdd fillType for true cutout", xml.contains("android:fillType=\"evenOdd\""))
    }

    @Test
    fun quickSettingsIcon_existsAndUsesTransparentWhiteVector() {
        val qsFile = java.io.File("src/main/res/drawable/ic_qs_shield_lock.xml")
        assertTrue("ic_qs_shield_lock.xml must exist", qsFile.exists())
        val xml = qsFile.readText()
        assertTrue("QS icon must use pure white vector fill", xml.contains("android:fillColor=\"#FFFFFF\""))
        assertTrue("QS icon must use evenOdd cutouts", xml.contains("android:fillType=\"evenOdd\""))

        val manifestXml = java.io.File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifestXml.contains("android:icon=\"@drawable/ic_qs_shield_lock\""))
    }

    @Test
    fun darkSplashTheme_usesLauncherForegroundAndBackgroundColor() {
        val darkSplashFile = java.io.File("src/main/res/values-night-v31/themes.xml")
        assertTrue("values-night-v31/themes.xml must exist", darkSplashFile.exists())
        val xml = darkSplashFile.readText()
        assertFalse("Dark splash theme must not use legacy splash_logo", xml.contains("splash_logo"))
        assertTrue(xml.contains("@drawable/ic_launcher_foreground"))
        assertTrue(xml.contains("android:windowSplashScreenIconBackgroundColor"))
    }

    @Test
    fun autofillService_doesNotReferenceLegacySplashLogo() {
        val autofillFile = java.io.File("src/main/java/com/example/service/PureLockAutofillService.kt")
        assertTrue("PureLockAutofillService.kt must exist", autofillFile.exists())
        val src = autofillFile.readText()
        assertFalse("AutofillService must not reference legacy R.drawable.splash_logo", src.contains("R.drawable.splash_logo"))
        assertTrue(src.contains("R.mipmap.ic_launcher_round"))
    }

    @Test
    fun storeAssets_haveValidPngHeadersAndExactDimensions() {
        fun readPngSize(file: java.io.File): Pair<Int, Int> {
            assertTrue("${file.path} must exist", file.exists())
            val bytes = file.readBytes()
            assertTrue("${file.path} must be a valid PNG", bytes.size >= 24)
            val sig = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            assertTrue("${file.path} must have PNG magic header", bytes.copyOfRange(0, 8).contentEquals(sig))
            val width = java.nio.ByteBuffer.wrap(bytes, 16, 4).int
            val height = java.nio.ByteBuffer.wrap(bytes, 20, 4).int
            return width to height
        }

        assertEquals(512 to 512, readPngSize(java.io.File("../store_assets/app_icon_512x512.png")))
        assertEquals(1024 to 500, readPngSize(java.io.File("../store_assets/feature_graphic_1024x500.png")))
        assertEquals(1024 to 500, readPngSize(java.io.File("../store_assets/feature_graphic_no_text_1024x500.png")))
        assertEquals(1280 to 720, readPngSize(java.io.File("../store_assets/tv_banner_1280x720.png")))
        assertEquals(320 to 180, readPngSize(java.io.File("src/main/res/drawable-xhdpi/tv_banner.png")))
    }
}
