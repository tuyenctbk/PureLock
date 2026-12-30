package com.example.service

import com.example.data.model.EncryptedVaultEntity

enum class PostureFixTarget {
    ACCESSIBILITY_PERMISSION,
    OVERLAY_PERMISSION,
    VAULT_HEALTH,
    VAULT_ADD_2FA,
    SETTINGS_STEALTH,
    SETTINGS_BACKUP,
    SETTINGS_AUTOLOCK
}

enum class PostureCheckId {
    CORE_PERMISSIONS,
    PASSWORD_HEALTH,
    LIVE_2FA_COVERAGE,
    STEALTH_OR_DURESS,
    OFFLINE_BACKUP,
    STRICT_AUTOLOCK
}

data class SecurityPostureCheck(
    val id: PostureCheckId,
    val passed: Boolean,
    val fixTarget: PostureFixTarget
)

data class SecurityPostureReport(
    val scorePercent: Int,
    val passedCount: Int,
    val totalCount: Int,
    val checks: List<SecurityPostureCheck>
) {
    val attentionCount: Int get() = (totalCount - passedCount).coerceAtLeast(0)
}

/**
 * 100% offline Security Posture evaluator producing an actionable checklist
 * with direct quick-fix destinations for PureLock's Audit screen.
 */
object SecurityPostureAnalyzer {

    private const val BACKUP_FRESH_DAYS_MS = 30L * 24L * 60L * 60L * 1000L
    private const val STRICT_AUTOLOCK_MAX_SEC = 60

    fun evaluate(
        isAccessibilityGranted: Boolean,
        isOverlayGranted: Boolean,
        vaultItems: List<EncryptedVaultEntity>,
        duressPinSet: Boolean,
        decoyType: String,
        stealthDecoy: Boolean,
        lastBackupTimestamp: Long,
        inactivityTimeoutSec: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): SecurityPostureReport {
        val healthReport = VaultHealthAnalyzer.analyze(vaultItems, nowMillis = nowMillis)

        val corePermissionsOk = isAccessibilityGranted && isOverlayGranted
        val coreFixTarget = if (!isAccessibilityGranted) {
            PostureFixTarget.ACCESSIBILITY_PERMISSION
        } else {
            PostureFixTarget.OVERLAY_PERMISSION
        }

        val passwordHealthOk = healthReport.totalIssuesCount == 0
        val live2faOk = healthReport.activeTotpCount > 0
        val stealthOrDuressOk = duressPinSet ||
            decoyType.equals("CALCULATOR", ignoreCase = true) ||
            decoyType.equals("FAKE_CRASH", ignoreCase = true) ||
            stealthDecoy
        val backupFreshOk = lastBackupTimestamp > 0L &&
            (nowMillis - lastBackupTimestamp).coerceAtLeast(0L) <= BACKUP_FRESH_DAYS_MS
        val strictAutoLockOk = inactivityTimeoutSec in 0..STRICT_AUTOLOCK_MAX_SEC

        val checks = listOf(
            SecurityPostureCheck(PostureCheckId.CORE_PERMISSIONS, corePermissionsOk, coreFixTarget),
            SecurityPostureCheck(PostureCheckId.PASSWORD_HEALTH, passwordHealthOk, PostureFixTarget.VAULT_HEALTH),
            SecurityPostureCheck(PostureCheckId.LIVE_2FA_COVERAGE, live2faOk, PostureFixTarget.VAULT_ADD_2FA),
            SecurityPostureCheck(PostureCheckId.STEALTH_OR_DURESS, stealthOrDuressOk, PostureFixTarget.SETTINGS_STEALTH),
            SecurityPostureCheck(PostureCheckId.OFFLINE_BACKUP, backupFreshOk, PostureFixTarget.SETTINGS_BACKUP),
            SecurityPostureCheck(PostureCheckId.STRICT_AUTOLOCK, strictAutoLockOk, PostureFixTarget.SETTINGS_AUTOLOCK)
        )

        val passed = checks.count { it.passed }
        val score = ((passed * 100.0) / checks.size).toInt().coerceIn(0, 100)

        return SecurityPostureReport(
            scorePercent = score,
            passedCount = passed,
            totalCount = checks.size,
            checks = checks
        )
    }
}
