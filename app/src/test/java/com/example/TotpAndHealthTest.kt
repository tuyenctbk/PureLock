package com.example

import com.example.data.model.EncryptedVaultEntity
import com.example.service.HealthIssueType
import com.example.service.TotpAlgorithm
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpConfig
import com.example.service.VaultHealthAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TotpAndHealthTest {

    // RFC 6238 official ASCII test secret "12345678901234567890" encoded in Base32
    private val rfcSha1SecretBase32 = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"

    @Test
    fun `totp matches official RFC 6238 SHA1 8-digit test vectors`() {
        val config = TotpConfig(
            secretBase32 = rfcSha1SecretBase32,
            algorithm = TotpAlgorithm.SHA1,
            digits = 8,
            periodSeconds = 30
        )

        // T = 59s -> 94287082
        val snap59 = TotpAuthenticatorService.generateCode(config, 59_000L)
        assertNotNull(snap59)
        assertEquals("94287082", snap59!!.code)
        assertEquals("9428 7082", snap59.formattedCode)
        assertEquals(1, snap59.remainingSeconds)

        // T = 1111111109s -> 07081804
        val snap1111 = TotpAuthenticatorService.generateCode(config, 1_111_111_109_000L)
        assertNotNull(snap1111)
        assertEquals("07081804", snap1111!!.code)

        // T = 1234567890s -> 89005924
        val snap1234 = TotpAuthenticatorService.generateCode(config, 1_234_567_890_000L)
        assertNotNull(snap1234)
        assertEquals("89005924", snap1234!!.code)
    }

    @Test
    fun `parse extracts issuer account algorithm digits and period from otpauth URI`() {
        val uri = "otpauth://totp/GitHub:alice%40example.com?secret=JBSWY3DPEHPK3PXP&issuer=GitHub&algorithm=SHA256&digits=6&period=30"
        val config = TotpAuthenticatorService.parse(uri)
        assertNotNull(config)
        assertEquals("JBSWY3DPEHPK3PXP", config!!.secretBase32)
        assertEquals("GitHub", config.issuer)
        assertEquals("alice@example.com", config.accountName)
        assertEquals(TotpAlgorithm.SHA256, config.algorithm)
        assertEquals(6, config.digits)
        assertEquals(30, config.periodSeconds)

        val snap = TotpAuthenticatorService.generateCode(config, 1_700_000_000_000L)
        assertNotNull(snap)
        assertEquals(6, snap!!.code.length)
        assertTrue(snap.formattedCode.contains(" "))
    }

    @Test
    fun `parse handles spaced raw Base32 and rejects static non-Base32 backup codes`() {
        val raw = TotpAuthenticatorService.parse("jbsw y3dp-ehpk 3pxp")
        assertNotNull(raw)
        assertEquals("JBSWY3DPEHPK3PXP", raw!!.secretBase32)

        val invalid = TotpAuthenticatorService.parse("backup-code-0198-9999!")
        assertNull(invalid)
    }

    @Test
    fun `health analyzer detects weak reused stale passwords and counts live 2FA items`() {
        val now = 1_750_000_000_000L
        val oldTimestamp = now - (200L * 24L * 60L * 60L * 1000L)

        val items = listOf(
            EncryptedVaultEntity(
                id = 1L,
                title = "Old Shared Login",
                secretContent = "pass123",
                category = "PASSWORD",
                timestamp = oldTimestamp,
                updatedTimestamp = oldTimestamp
            ),
            EncryptedVaultEntity(
                id = 2L,
                title = "Duplicate Login",
                secretContent = "pass123",
                category = "PASSWORD",
                timestamp = now,
                updatedTimestamp = now
            ),
            EncryptedVaultEntity(
                id = 3L,
                title = "Strong Unique",
                secretContent = "K9#mP2!vX8@qL5\$zR1&w",
                category = "PASSWORD",
                timestamp = now,
                updatedTimestamp = now
            ),
            EncryptedVaultEntity(
                id = 4L,
                title = "GitHub 2FA",
                secretContent = "JBSWY3DPEHPK3PXP",
                category = "CODE_2FA",
                timestamp = now,
                updatedTimestamp = now
            ),
            EncryptedVaultEntity(
                id = 5L,
                title = "Private Note",
                secretContent = "short",
                category = "NOTE",
                timestamp = now,
                updatedTimestamp = now
            )
        )

        val report = VaultHealthAnalyzer.analyze(items, nowMillis = now)
        assertEquals(3, report.totalAuditedPasswords)
        assertEquals(1, report.activeTotpCount)
        assertEquals(2, report.weakCount)
        assertEquals(2, report.reusedCount)
        assertEquals(1, report.staleCount)
        assertEquals(2, report.totalIssuesCount)

        // Most severe item (weak + reused + stale) sorted first
        val firstIssue = report.issues.first()
        assertEquals(1L, firstIssue.item.id)
        assertTrue(firstIssue.reasons.contains(HealthIssueType.WEAK))
        assertTrue(firstIssue.reasons.contains(HealthIssueType.REUSED))
        assertTrue(firstIssue.reasons.contains(HealthIssueType.STALE))
        assertEquals(2, firstIssue.reuseCount)
    }
}
