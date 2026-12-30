package com.example

import com.example.data.model.EncryptedVaultEntity
import com.example.service.TotpAlgorithm
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpConfig
import com.example.service.VaultExportFormat
import com.example.service.VaultPortableExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultExportAndTotpQrTest {

    private val sampleItems = listOf(
        EncryptedVaultEntity(
            id = 1L,
            title = "GitHub, Inc.",
            secretContent = "S3cr\"et,Pass\nLine2",
            category = "PASSWORD",
            username = "dev@example.com",
            websiteOrApp = "https://github.com",
            notes = "Main \"work\" repo",
            isPinned = true,
            isFavorite = true,
            timestamp = 1_000L,
            updatedTimestamp = 2_000L
        ),
        EncryptedVaultEntity(
            id = 2L,
            title = "Google 2FA",
            secretContent = "JBSWY3DPEHPK3PXP",
            category = "CODE_2FA",
            username = "alice@gmail.com",
            isFavorite = true,
            timestamp = 1_100L,
            updatedTimestamp = 2_100L
        ),
        EncryptedVaultEntity(
            id = 3L,
            title = "Safe Note",
            secretContent = "Door code is 9911",
            category = "NOTE",
            timestamp = 1_200L,
            updatedTimestamp = 2_200L
        ),
        EncryptedVaultEntity(
            id = 4L,
            title = "Deleted Account",
            secretContent = "ShouldNotExport",
            category = "PASSWORD",
            isDeleted = true
        )
    )

    @Test
    fun verifyExportPin_usesConstantTimeCheckAndRejectsBlankMismatch() {
        assertTrue(VaultPortableExporter.verifyExportPin("1234", "1234"))
        assertTrue(VaultPortableExporter.verifyExportPin(" 1234 ", "1234"))
        assertFalse(VaultPortableExporter.verifyExportPin("1235", "1234"))
        assertFalse(VaultPortableExporter.verifyExportPin("", "1234"))
        assertTrue(VaultPortableExporter.verifyExportPin("", ""))
    }

    @Test
    fun escapeCsvField_handlesCommasQuotesAndNewlines() {
        assertEquals("plain", VaultPortableExporter.escapeCsvField("plain"))
        assertEquals("\"a,b\"", VaultPortableExporter.escapeCsvField("a,b"))
        assertEquals("\"a\"\"b\"", VaultPortableExporter.escapeCsvField("a\"b"))
        assertEquals("\"line1\nline2\"", VaultPortableExporter.escapeCsvField("line1\nline2"))
    }

    @Test
    fun exportChromeCsv_exportsOnlyActivePasswordsWithRfc4180Escaping() {
        val result = VaultPortableExporter.exportVault(sampleItems, VaultExportFormat.CHROME_CSV)
        assertEquals(1, result.exportedCount)
        assertTrue(result.content.startsWith("name,url,username,password,note\n"))
        assertTrue(result.content.contains("\"GitHub, Inc.\""))
        assertTrue(result.content.contains("\"S3cr\"\"et,Pass\nLine2\""))
        assertFalse(result.content.contains("ShouldNotExport"))
        assertFalse(result.content.contains("Door code is 9911"))
    }

    @Test
    fun exportBitwardenCsv_includesAllActiveItemsAndOtpAuthUriForTotp() {
        val result = VaultPortableExporter.exportVault(sampleItems, VaultExportFormat.BITWARDEN_CSV)
        assertEquals(3, result.exportedCount)
        assertTrue(
            result.content.startsWith(
                "folder,favorite,type,name,notes,fields,reprompt,login_uri,login_username,login_password,login_totp\n"
            )
        )
        assertTrue(result.content.contains("otpauth://totp/"))
        assertTrue(result.content.contains("secret=JBSWY3DPEHPK3PXP"))
        assertTrue(result.content.contains("CODE_2FA,1,login,Google 2FA"))
        assertTrue(result.content.contains("NOTE,0,note,Safe Note,Door code is 9911"))
        assertFalse(result.content.contains("ShouldNotExport"))
    }

    @Test
    fun exportPortableJson_escapesControlCharsAndExcludesTrash() {
        val result = VaultPortableExporter.exportVault(sampleItems, VaultExportFormat.JSON, exportedAtMillis = 9999L)
        assertEquals(3, result.exportedCount)
        assertTrue(result.content.contains("\"format\": \"purelock-portable-v1\""))
        assertTrue(result.content.contains("\"exportedAt\": 9999"))
        assertTrue(result.content.contains("\"itemCount\": 3"))
        assertTrue(result.content.contains("S3cr\\\"et,Pass\\nLine2"))
        assertFalse(result.content.contains("ShouldNotExport"))
    }

    @Test
    fun buildOtpAuthUri_roundTripsThroughParseOtpAuthUri() {
        val config = TotpConfig(
            secretBase32 = "JBSWY3DPEHPK3PXP",
            issuer = "PureLock Vault",
            accountName = "alice@example.com",
            algorithm = TotpAlgorithm.SHA256,
            digits = 8,
            periodSeconds = 60
        )

        val uri = TotpAuthenticatorService.buildOtpAuthUri(config)
        assertTrue(uri.startsWith("otpauth://totp/"))
        assertTrue(uri.contains("secret=JBSWY3DPEHPK3PXP"))
        assertTrue(uri.contains("algorithm=SHA256"))
        assertTrue(uri.contains("digits=8"))
        assertTrue(uri.contains("period=60"))

        val parsed = TotpAuthenticatorService.parseOtpAuthUri(uri)
        assertNotNull(parsed)
        assertEquals("JBSWY3DPEHPK3PXP", parsed!!.secretBase32)
        assertEquals("PureLock Vault", parsed.issuer)
        assertEquals("alice@example.com", parsed.accountName)
        assertEquals(TotpAlgorithm.SHA256, parsed.algorithm)
        assertEquals(8, parsed.digits)
        assertEquals(60, parsed.periodSeconds)
    }

    @Test
    fun defaultFileName_usesFormatSlugAndExtension() {
        val fixedMillis = 1_767_225_600_000L // 2026-01-01 UTC
        assertTrue(VaultPortableExporter.defaultFileName(VaultExportFormat.CHROME_CSV, fixedMillis).endsWith(".csv"))
        assertTrue(VaultPortableExporter.defaultFileName(VaultExportFormat.BITWARDEN_CSV, fixedMillis).endsWith(".csv"))
        assertTrue(VaultPortableExporter.defaultFileName(VaultExportFormat.JSON, fixedMillis).endsWith(".json"))
    }
}
