package com.example.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.service.PostureCheckId
import com.example.service.PostureFixTarget
import com.example.service.SecurityPostureCheck
import com.example.service.SecurityPostureReport
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

/**
 * Interactive Security Posture Checklist displayed on the Audit screen.
 * Evaluates 6 offline hardening layers and exposes 1-tap quick-fix actions.
 */
@Composable
fun SecurityPostureChecklistCard(
    report: SecurityPostureReport,
    onQuickFix: (PostureFixTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = (report.scorePercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450),
        label = "PostureProgress"
    )
    val targetAccentColor = when {
        report.scorePercent >= 85 -> StatusSuccess
        report.scorePercent >= 50 -> StatusWarning
        else -> MaterialTheme.colorScheme.error
    }
    val accentColor by animateColorAsState(
        targetValue = targetAccentColor,
        animationSpec = tween(durationMillis = 320),
        label = "PostureAccentColor"
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag("card_security_posture_checklist")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header with Hardened Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (report.attentionCount == 0) Icons.Default.VerifiedUser else Icons.Default.Shield,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.posture_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (report.attentionCount == 0) {
                                stringResource(R.string.posture_all_hardened_subtitle)
                            } else {
                                stringResource(R.string.posture_attention_subtitle_format, report.attentionCount)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = stringResource(R.string.posture_score_format, report.passedCount, report.totalCount),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Animated Hardening Progress Bar
            LinearProgressIndicator(
                progress = { progress },
                color = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            // Individual Actionable Check Rows (unfinished items sorted to top for faster scanning)
            val orderedChecks = report.checks.sortedBy { it.passed }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                orderedChecks.forEachIndexed { idx, check ->
                    PostureCheckRow(
                        check = check,
                        onFixClick = { onQuickFix(check.fixTarget) }
                    )
                    if (idx < orderedChecks.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PostureCheckRow(
    check: SecurityPostureCheck,
    onFixClick: () -> Unit
) {
    val (titleRes, descRes) = when (check.id) {
        PostureCheckId.CORE_PERMISSIONS -> R.string.posture_check_core_title to R.string.posture_check_core_desc
        PostureCheckId.PASSWORD_HEALTH -> R.string.posture_check_passwords_title to R.string.posture_check_passwords_desc
        PostureCheckId.LIVE_2FA_COVERAGE -> R.string.posture_check_2fa_title to R.string.posture_check_2fa_desc
        PostureCheckId.STEALTH_OR_DURESS -> R.string.posture_check_stealth_title to R.string.posture_check_stealth_desc
        PostureCheckId.OFFLINE_BACKUP -> R.string.posture_check_backup_title to R.string.posture_check_backup_desc
        PostureCheckId.STRICT_AUTOLOCK -> R.string.posture_check_autolock_title to R.string.posture_check_autolock_desc
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("posture_check_${check.id.name.lowercase()}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (check.passed) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = if (check.passed) StatusSuccess else StatusWarning,
                modifier = Modifier.size(20.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(titleRes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (check.passed) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StatusSuccess.copy(alpha = 0.14f)
            ) {
                Text(
                    text = stringResource(R.string.posture_done_badge),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = StatusSuccess,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        } else {
            FilledTonalButton(
                onClick = onFixClick,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("btn_posture_fix_${check.id.name.lowercase()}")
            ) {
                Text(stringResource(R.string.posture_fix_action), fontSize = 12.sp)
            }
        }
    }
}
