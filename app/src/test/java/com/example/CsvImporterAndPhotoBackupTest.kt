package com.example

import com.example.data.model.EncryptedVaultEntity
import com.example.service.CsvSourceFormat
import com.example.service.CsvVaultImporter
import com.example.service.EncryptedPhotoVaultManager
import com.example.service.SoftwareAesGcmVaultCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CsvImporterAndPhotoBackupTest {

    @Test
    fun csvImporter_parsesChromeExportWithBomQuotesMultilineNotesAndUrlFallback() {
        val chromeCsv = "\uFEFFname,url,username,password,note\r\n" +
            "\"GitHub, Inc.\",https://github.com/login,alice@example.com,\"P@ss, \"\"quoted\"\"!\",\"Line 1\nLine 2\"\r\n" +
            ",https://www.banking.example.com/auth,alice_bank,SuperSecret99!,\r\n"

        val preview = CsvVaultImporter.parseAndPreview(
            csvText = chromeCsv,
            existingItems = emptyList(),
            nowMillis = 1_750_000_000_000L
        )
        assertNotNull(preview)
        val result = preview!!

        assertEquals(CsvSourceFormat.CHROME, result.sourceFormat)
        assertEquals(2, result.newLoginItems.size)
        assertEquals(0, result.newTotpItems.size)
        assertEquals(0, result.duplicateCount)

        val first = result.newLoginItems[0]
        assertEquals("GitHub, Inc.", first.title)
        assertEquals("alice@example.com", first.username)
        assertEquals("P@ss, \"quoted\"!", first.secretContent)
        assertEquals("Line 1\nLine 2", first.notes)
        assertEquals("PASSWORD", first.category)

        val second = result.newLoginItems[1]
        assertEquals("banking.example.com", second.title)
        assertEquals("SuperSecret99!", second.secretContent)
    }

    @Test
    fun csvImporter_parsesBitwardenExportWithLiveTotpAndSecureNotesAndDeduplicates() {
        val bitwardenCsv = """
            folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp
            Work,1,login,AWS Console,Production root,,0,https://aws.amazon.com,admin@corp.io,Str0ng#Pass99,otpauth://totp/AWS:admin@corp.io?secret=JBSWY3DPEHPK3PXP&issuer=AWS
            Personal,0,note,Wi-Fi Recovery,SSID=HomeNet Pass=991122,,0,,,,
            Work,0,login,Existing App,,,0,https://existing.io,bob@corp.io,AlreadySaved123!,
        """.trimIndent()

        val existing = listOf(
            EncryptedVaultEntity(
                id = 10L,
                title = "Existing App",
                secretContent = "AlreadySaved123!",
                category = "PASSWORD",
                username = "bob@corp.io"
            )
        )

        val preview = CsvVaultImporter.parseAndPreview(
            csvText = bitwardenCsv,
            existingItems = existing,
            nowMillis = 1_750_000_000_000L
        )
        assertNotNull(preview)
        val result = preview!!

        assertEquals(CsvSourceFormat.BITWARDEN, result.sourceFormat)
        assertEquals(2, result.newLoginItems.size) // AWS login + Wi-Fi secure note
        assertEquals(1, result.newTotpItems.size)  // AWS live 2FA extracted
        assertEquals(1, result.duplicateCount)     // Existing App skipped

        val awsLogin = result.newLoginItems.first { it.title == "AWS Console" }
        assertTrue(awsLogin.isFavorite)
        assertEquals("PASSWORD", awsLogin.category)

        val wifiNote = result.newLoginItems.first { it.title == "Wi-Fi Recovery" }
        assertEquals("NOTE", wifiNote.category)
        assertEquals("SSID=HomeNet Pass=991122", wifiNote.secretContent)

        val awsTotp = result.newTotpItems.first()
        assertEquals("CODE_2FA", awsTotp.category)
        assertEquals("AWS Console (2FA)", awsTotp.title)
        assertTrue(awsTotp.secretContent.startsWith("otpauth://totp/"))
    }

    @Test
    fun portablePhotoBackup_exportsAndRestoresAcrossDistinctKeystoreCiphersWithoutDuplicates() {
        val dirDeviceA = Files.createTempDirectory("purelock_device_a").toFile()
        val dirDeviceB = Files.createTempDirectory("purelock_device_b").toFile()
        try {
            val vaultA = EncryptedPhotoVaultManager(dirDeviceA, SoftwareAesGcmVaultCipher())
            val vaultB = EncryptedPhotoVaultManager(dirDeviceB, SoftwareAesGcmVaultCipher())

            val photo1Bytes = "JPEG_BINARY_DATA_ID_CARD_001".toByteArray(Charsets.UTF_8)
            val thumb1Bytes = "JPEG_THUMB_001".toByteArray(Charsets.UTF_8)
            val photo2Bytes = "JPEG_BINARY_DATA_RECEIPT_002".toByteArray(Charsets.UTF_8)

            vaultA.importEncodedBytes("ID_Card.jpg", photo1Bytes, thumb1Bytes, width = 1200, height = 800, addedTimestamp = 1_000L)
            vaultA.importEncodedBytes("Receipt.jpg", photo2Bytes, photo2Bytes, width = 800, height = 1000, addedTimestamp = 2_000L)

            val portableItems = vaultA.exportPortablePhotos()
            assertEquals(2, portableItems.size)

            // Restore onto Device B (encrypted under Device B's independent AES-256-GCM key)
            val importedFirstPass = vaultB.importPortablePhotos(portableItems)
            assertEquals(2, importedFirstPass)

            val restoredEntries = vaultB.listPhotos()
            assertEquals(2, restoredEntries.size)
            val restoredIdCard = restoredEntries.first { it.displayName == "ID_Card.jpg" }
            assertArrayEquals(photo1Bytes, vaultB.decryptFullImageBytes(restoredIdCard.id))
            assertArrayEquals(thumb1Bytes, vaultB.decryptThumbnailBytes(restoredIdCard.id))

            // Re-importing the same backup archive must deduplicate (0 new photos added)
            val importedSecondPass = vaultB.importPortablePhotos(portableItems)
            assertEquals(0, importedSecondPass)
            assertEquals(2, vaultB.listPhotos().size)
        } finally {
            dirDeviceA.deleteRecursively()
            dirDeviceB.deleteRecursively()
        }
    }
}
