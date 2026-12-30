package com.example.service

import com.example.data.model.EncryptedVaultEntity

enum class HealthIssueType {
    WEAK,
    REUSED,
    STALE
}

data class VaultHealthIssue(
    val item: EncryptedVaultEntity,
    val reasons: List<HealthIssueType>,
    val reuseCount: Int = 1,
    val entropyBits: Double = 0.0,
    val ageDays: Int = 0
)

data class VaultHealthReport(
    val overallScore: Int,
    val totalAuditedPasswords: Int,
    val activeTotpCount: Int,
    val weakCount: Int,
    val reusedCount: Int,
    val staleCount: Int,
    val issues: List<VaultHealthIssue>
) {
    val totalIssuesCount: Int get() = issues.size
}

/**
 * 100% offline password hygiene & vault health analyzer.
 * Flags weak, reused, and stale credentials without penalizing notes or TOTP secrets.
 */
object VaultHealthAnalyzer {

    private const val WEAK_ENTROPY_THRESHOLD = 45.0
    private const val MIN_SAFE_PASSWORD_LENGTH = 8
    private const val STALE_THRESHOLD_DAYS = 180
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    private val PASSWORD_CATEGORIES = setOf("PASSWORD", "CREDENTIAL")

    fun analyze(
        items: List<EncryptedVaultEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        passwordService: PasswordGeneratorService = PasswordGeneratorService()
    ): VaultHealthReport {
        val activeItems = items.filter { !it.isDeleted }

        val activeTotpCount = activeItems.count {
            it.category.equals("CODE_2FA", ignoreCase = true) &&
                TotpAuthenticatorService.parse(it.secretContent) != null
        }

        val auditedPasswords = activeItems.filter { item ->
            PASSWORD_CATEGORIES.contains(item.category.uppercase()) && item.secretContent.isNotBlank()
        }

        if (auditedPasswords.isEmpty()) {
            return VaultHealthReport(
                overallScore = 100,
                totalAuditedPasswords = 0,
                activeTotpCount = activeTotpCount,
                weakCount = 0,
                reusedCount = 0,
                staleCount = 0,
                issues = emptyList()
            )
        }

        // Count exact duplicates across audited password entries
        val secretFrequency = auditedPasswords.groupingBy { it.secretContent }.eachCount()

        val issues = mutableListOf<VaultHealthIssue>()
        var weakCount = 0
        var reusedCount = 0
        var staleCount = 0

        for (item in auditedPasswords) {
            val reasons = mutableListOf<HealthIssueType>()
            val entropy = passwordService.calculateEntropyBits(item.secretContent)
            val isWeak = item.secretContent.length < MIN_SAFE_PASSWORD_LENGTH || entropy < WEAK_ENTROPY_THRESHOLD
            val copies = secretFrequency[item.secretContent] ?: 1
            val isReused = copies > 1
            val referenceTs = if (item.updatedTimestamp > 0L) item.updatedTimestamp else item.timestamp
            val ageDays = ((nowMillis - referenceTs).coerceAtLeast(0L) / DAY_MS).toInt()
            val isStale = ageDays >= STALE_THRESHOLD_DAYS

            if (isWeak) {
                weakCount++
                reasons.add(HealthIssueType.WEAK)
            }
            if (isReused) {
                reusedCount++
                reasons.add(HealthIssueType.REUSED)
            }
            if (isStale) {
                staleCount++
                reasons.add(HealthIssueType.STALE)
            }

            if (reasons.isNotEmpty()) {
                issues.add(
                    VaultHealthIssue(
                        item = item,
                        reasons = reasons,
                        reuseCount = copies,
                        entropyBits = entropy,
                        ageDays = ageDays
                    )
                )
            }
        }

        // Sort highest-severity issues first (reused + weak first, then weak, then reused, then stale)
        val sortedIssues = issues.sortedWith(
            compareByDescending<VaultHealthIssue> { it.reasons.size }
                .thenByDescending { it.reasons.contains(HealthIssueType.REUSED) }
                .thenByDescending { it.reasons.contains(HealthIssueType.WEAK) }
                .thenBy { it.entropyBits }
        )

        val total = auditedPasswords.size.toDouble()
        val weakPenalty = (weakCount / total) * 45.0
        val reusedPenalty = (reusedCount / total) * 40.0
        val stalePenalty = (staleCount / total) * 15.0
        val score = (100.0 - weakPenalty - reusedPenalty - stalePenalty).toInt().coerceIn(0, 100)

        return VaultHealthReport(
            overallScore = score,
            totalAuditedPasswords = auditedPasswords.size,
            activeTotpCount = activeTotpCount,
            weakCount = weakCount,
            reusedCount = reusedCount,
            staleCount = staleCount,
            issues = sortedIssues
        )
    }
}
