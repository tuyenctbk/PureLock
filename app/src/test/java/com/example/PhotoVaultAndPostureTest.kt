package com.example

import com.example.data.model.EncryptedVaultEntity
import com.example.service.EncryptedPhotoVaultManager
import com.example.service.PostureCheckId
import com.example.service.PostureFixTarget
import com.example.service.SecurityPostureAnalyzer
import com.example.service.SoftwareAesGcmVaultCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PhotoVaultAndPostureTest {

    @Test
    fun encryptedPhotoVault_encryptsOnDisk_andRoundTripsSuccessfully() {
        val tempDir = Files.createTempDirectory("purelock_photo_vault_test").toFile()
        try {
            val cipher = SoftwareAesGcmVaultCipher()
            val manager = EncryptedPhotoVaultManager(tempDir, cipher)

            val fullPlain = "FAKE_JPEG_FULL_PAYLOAD_SENSITIVE_PHOTO_1234567890".toByteArray(Charsets.UTF_8)
            val thumbPlain = "FAKE_JPEG_THUMB_PAYLOAD_0987654321".toByteArray(Charsets.UTF_8)

            val imported = manager.importEncodedBytes(
                displayName = "Passport_Scan.jpg",
                fullBytes = fullPlain,
                thumbnailBytes = thumbPlain,
                width = 1600,
                height = 1200,
                addedTimestamp = 1_700_000_000_000L
            )
            assertNotNull(imported)
            val entry = imported!!

            // Verify .nomedia marker exists to hide directory from gallery/MediaStore
            assertTrue(File(tempDir, ".nomedia").exists())

            // Verify encrypted file on disk does NOT contain plaintext payload
            val onDiskFull = File(tempDir, "img_${entry.id}.plph")
            assertTrue(onDiskFull.exists())
            val diskContent = onDiskFull.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(diskContent.contains("FAKE_JPEG_FULL_PAYLOAD"))

            // Verify listing & decryption round-trip
            val listed = manager.listPhotos()
            assertEquals(1, listed.size)
            assertEquals("Passport_Scan.jpg", listed.first().displayName)
            assertEquals(1600, listed.first().width)
            assertEquals(1200, listed.first().height)

            assertArrayEquals(fullPlain, manager.decryptFullImageBytes(entry.id))
            assertArrayEquals(thumbPlain, manager.decryptThumbnailBytes(entry.id))

            // Verify single delete removes files and index entry
            assertTrue(manager.deletePhoto(entry.id))
            assertTrue(manager.listPhotos().isEmpty())
            assertFalse(onDiskFull.exists())
            assertNull(manager.decryptFullImageBytes(entry.id))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun encryptedPhotoVault_clearAllRemovesAllEntriesAndBlobs() {
        val tempDir = Files.createTempDirectory("purelock_photo_vault_clear_test").toFile()
        try {
            val manager = EncryptedPhotoVaultManager(tempDir, SoftwareAesGcmVaultCipher())
            val e1 = manager.importEncodedBytes("PhotoA.jpg", "BYTES_A".toByteArray(), addedTimestamp = 100L)
            val e2 = manager.importEncodedBytes("PhotoB.jpg", "BYTES_B".toByteArray(), addedTimestamp = 200L)
            assertNotNull(e1)
            assertNotNull(e2)

            val listBefore = manager.listPhotos()
            assertEquals(2, listBefore.size)
            // Most recently added appears first
            assertEquals("PhotoB.jpg", listBefore.first().displayName)

            assertTrue(manager.clearAllPhotos())
            assertTrue(manager.listPhotos().isEmpty())
            assertFalse(File(tempDir, "img_${e1!!.id}.plph").exists())
            assertFalse(File(tempDir, "img_${e2!!.id}.plph").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun securityPostureAnalyzer_fullyHardenedReturns100Percent() {
        val now = 1_750_000_000_000L
        val strongPassword = EncryptedVaultEntity(
            id = 1L,
            title = "GitHub",
            secretContent = "X9#kL2!mQ8@pR4&vT7",
            category = "PASSWORD",
            username = "dev@example.com",
            timestamp = now - 86_400_000L,
            updatedTimestamp = now - 86_400_000L
        )
        val live2fa = EncryptedVaultEntity(
            id = 2L,
            title = "GitHub 2FA",
            secretContent = "JBSWY3DPEHPK3PXP",
            category = "CODE_2FA",
            username = "dev@example.com",
            timestamp = now - 86_400_000L,
            updatedTimestamp = now - 86_400_000L
        )

        val report = SecurityPostureAnalyzer.evaluate(
            isAccessibilityGranted = true,
            isOverlayGranted = true,
            vaultItems = listOf(strongPassword, live2fa),
            duressPinSet = true,
            decoyType = "CALCULATOR",
            stealthDecoy = false,
            lastBackupTimestamp = now - (5L * 86_400_000L),
            inactivityTimeoutSec = 30,
            nowMillis = now
        )

        assertEquals(6, report.totalCount)
        assertEquals(6, report.passedCount)
        assertEquals(0, report.attentionCount)
        assertEquals(100, report.scorePercent)
        assertTrue(report.checks.all { it.passed })
    }

    @Test
    fun securityPostureAnalyzer_detectsGapsAndRoutesFixTargetsCorrectly() {
        val now = 1_750_000_000_000L
        val weakItem = EncryptedVaultEntity(
            id = 3L,
            title = "Old Portal",
            secretContent = "123456",
            category = "PASSWORD",
            username = "user",
            timestamp = now - 86_400_000L,
            updatedTimestamp = now - 86_400_000L
        )

        // Accessibility granted, Overlay missing -> fix target should be OVERLAY_PERMISSION
        val report = SecurityPostureAnalyzer.evaluate(
            isAccessibilityGranted = true,
            isOverlayGranted = false,
            vaultItems = listOf(weakItem),
            duressPinSet = false,
            decoyType = "NONE",
            stealthDecoy = false,
            lastBackupTimestamp = now - (45L * 86_400_000L), // Stale > 30 days
            inactivityTimeoutSec = 300, // > 60s
            nowMillis = now
        )

        assertEquals(0, report.passedCount)
        assertEquals(6, report.attentionCount)
        assertEquals(0, report.scorePercent)

        val coreCheck = report.checks.first { it.id == PostureCheckId.CORE_PERMISSIONS }
        assertFalse(coreCheck.passed)
        assertEquals(PostureFixTarget.OVERLAY_PERMISSION, coreCheck.fixTarget)

        val backupCheck = report.checks.first { it.id == PostureCheckId.OFFLINE_BACKUP }
        assertFalse(backupCheck.passed)
        assertEquals(PostureFixTarget.SETTINGS_BACKUP, backupCheck.fixTarget)

        // Accessibility missing -> fix target prioritizes ACCESSIBILITY_PERMISSION
        val accMissingReport = SecurityPostureAnalyzer.evaluate(
            isAccessibilityGranted = false,
            isOverlayGranted = false,
            vaultItems = emptyList(),
            duressPinSet = false,
            decoyType = "NONE",
            stealthDecoy = false,
            lastBackupTimestamp = 0L,
            inactivityTimeoutSec = 60,
            nowMillis = now
        )
        val accCoreCheck = accMissingReport.checks.first { it.id == PostureCheckId.CORE_PERMISSIONS }
        assertEquals(PostureFixTarget.ACCESSIBILITY_PERMISSION, accCoreCheck.fixTarget)
        assertTrue(accMissingReport.checks.first { it.id == PostureCheckId.STRICT_AUTOLOCK }.passed)
    }
}
