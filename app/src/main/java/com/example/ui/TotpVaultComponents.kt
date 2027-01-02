package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpCodeSnapshot
import com.example.service.TotpConfig
import com.example.service.VaultHealthReport
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay

/**
 * Emits the current epoch milliseconds once per second only while [enabled] is true.
 * Automatically stops when no TOTP entries are present to avoid unnecessary recompositions.
 */
@Composable
fun rememberTotpClockMillis(enabled: Boolean): Long {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        while (true) {
            val current = System.currentTimeMillis()
            nowMillis = current
            val delayToNextSecond = 1000L - (current % 1000L)
            delay(delayToNextSecond.coerceIn(100L, 1000L))
        }
    }
    return nowMillis
}

/**
 * Animated circular countdown ring for RFC 6238 TOTP codes.
 * Transitions to the theme's error color when <= 5 seconds remain.
 */
@Composable
fun TotpCountdownRing(
    remainingSeconds: Int,
    periodSeconds: Int,
    modifier: Modifier = Modifier
) {
    val isUrgent = remainingSeconds <= 5
    val targetFraction = (remainingSeconds.toFloat() / periodSeconds.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 350),
        label = "TotpProgress"
    )
    val activeColor by animateColorAsState(
        targetValue = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        animationSpec = tween(durationMillis = 250),
        label = "TotpRingColor"
    )
    val urgentPulse by if (isUrgent) {
        rememberInfiniteTransition(label = "TotpUrgentPulse").animateFloat(
            initialValue = 1.0f,
            targetValue = 0.55f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "TotpUrgentAlpha"
        )
    } else {
        rememberUpdatedState(1.0f)
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)

    Box(
        modifier = modifier
            .size(40.dp)
            .graphicsLayer { alpha = urgentPulse },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 3.5.dp.toPx()
            val diameter = size.minDimension - strokePx
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedFraction,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Text(
            text = stringResource(R.string.totp_refreshing_in_format, remainingSeconds),
            style = MaterialTheme.typography.labelSmall,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = activeColor
        )
    }
}

/**
 * Interactive Live 2FA Authenticator code block rendered inside a Vault card
 * whenever a CODE_2FA entry contains a valid Base32 secret or otpauth:// URI.
 */
@Composable
fun TotpLiveCodeBlock(
    itemId: Long,
    snapshot: TotpCodeSnapshot,
    rawSecret: String,
    isSecretRevealed: Boolean,
    isRecentlyCopied: Boolean,
    onCopyLiveCode: (String) -> Unit,
    onToggleRevealRawSecret: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isUrgent = snapshot.remainingSeconds <= 5
    val codeColor by animateColorAsState(
        targetValue = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 250),
        label = "TotpCodeColor"
    )
    val containerColor = if (isUrgent) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
    }
    val borderColor = if (isUrgent) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onCopyLiveCode(snapshot.code) }
                .testTag("totp_live_block_$itemId")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    TotpCountdownRing(
                        remainingSeconds = snapshot.remainingSeconds,
                        periodSeconds = snapshot.periodSeconds
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = stringResource(R.string.totp_live_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "${snapshot.algorithm.label} • ${snapshot.periodSeconds}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                        AnimatedContent(
                            targetState = snapshot.formattedCode,
                            transitionSpec = {
                                (fadeIn(tween(200)) + slideInVertically { it / 3 }) togetherWith
                                    (fadeOut(tween(150)) + slideOutVertically { -it / 3 })
                            },
                            label = "TotpCodeRotation"
                        ) { formattedCode ->
                            Text(
                                text = formattedCode,
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 24.sp,
                                letterSpacing = 2.sp,
                                color = codeColor,
                                modifier = Modifier.testTag("totp_code_text_$itemId")
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleRevealRawSecret,
                        modifier = Modifier.testTag("btn_reveal_$itemId")
                    ) {
                        Icon(
                            imageVector = if (isSecretRevealed) Icons.Default.VisibilityOff else Icons.Default.Key,
                            contentDescription = stringResource(
                                if (isSecretRevealed) R.string.totp_hide_raw_secret else R.string.totp_show_raw_secret
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = { onCopyLiveCode(snapshot.code) },
                        modifier = Modifier.testTag("btn_copy_$itemId")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isRecentlyCopied) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isRecentlyCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = stringResource(R.string.totp_copy_live_code),
                                tint = if (isRecentlyCopied) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }

        if (isSecretRevealed) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = rawSecret,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * Live TOTP code verification strip rendered inside Add/Edit dialog for CODE_2FA items.
 */
@Composable
fun TotpLivePreviewStrip(
    config: TotpConfig?,
    hasInput: Boolean,
    modifier: Modifier = Modifier
) {
    val nowMillis = rememberTotpClockMillis(enabled = config != null)
    val snapshot = remember(config, nowMillis) {
        config?.let { TotpAuthenticatorService.generateCode(it, nowMillis) }
    }

    if (snapshot != null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            modifier = modifier
                .fillMaxWidth()
                .testTag("totp_dialog_live_preview")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.totp_live_preview_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = snapshot.formattedCode,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                TotpCountdownRing(
                    remainingSeconds = snapshot.remainingSeconds,
                    periodSeconds = snapshot.periodSeconds
                )
            }
        }
    } else if (hasInput) {
        Text(
            text = stringResource(R.string.totp_static_backup_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(horizontal = 4.dp)
        )
    } else {
        Text(
            text = stringResource(R.string.totp_invalid_secret_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(horizontal = 4.dp)
        )
    }
}

/**
 * Compact, glanceable Vault Summary Strip for clean visual hierarchy:
 * Total Encrypted Items • Live 2FA Authenticators • Offline Password Health Score.
 */
@Composable
fun VaultQuickSummaryStrip(
    totalItems: Int,
    healthReport: VaultHealthReport,
    onOpenTotpFilter: () -> Unit,
    onOpenHealthAudit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val healthTint = when {
        healthReport.totalIssuesCount == 0 -> StatusSuccess
        healthReport.overallScore >= 70 -> StatusWarning
        else -> MaterialTheme.colorScheme.error
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("vault_quick_summary_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Metric 1: Total Protected Items
        SummaryMetricPill(
            icon = Icons.Default.Lock,
            iconTint = MaterialTheme.colorScheme.primary,
            value = totalItems.toString(),
            label = stringResource(R.string.vault_summary_items_label),
            onClick = null,
            modifier = Modifier.weight(1f)
        )

        // Metric 2: Live 2FA Authenticators
        SummaryMetricPill(
            icon = Icons.Default.QrCode,
            iconTint = MaterialTheme.colorScheme.tertiary,
            value = healthReport.activeTotpCount.toString(),
            label = stringResource(R.string.vault_summary_totp_label),
            onClick = onOpenTotpFilter,
            modifier = Modifier
                .weight(1f)
                .testTag("pill_summary_totp")
        )

        // Metric 3: Password Health Score / Issues
        SummaryMetricPill(
            icon = if (healthReport.totalIssuesCount == 0) Icons.Default.VerifiedUser else Icons.Default.HealthAndSafety,
            iconTint = healthTint,
            value = "${healthReport.overallScore}%",
            label = if (healthReport.totalIssuesCount > 0) {
                stringResource(R.string.vault_summary_issues_format, healthReport.totalIssuesCount)
            } else {
                stringResource(R.string.vault_summary_all_clear)
            },
            onClick = onOpenHealthAudit,
            highlightBorder = healthReport.totalIssuesCount > 0,
            highlightColor = healthTint,
            modifier = Modifier
                .weight(1.15f)
                .testTag("pill_summary_health")
        )
    }
}

@Composable
private fun SummaryMetricPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    value: String,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    highlightColor: Color = iconTint
) {
    val shape = RoundedCornerShape(14.dp)
    val baseModifier = modifier
        .heightIn(min = 56.dp)
        .clip(shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        border = BorderStroke(
            width = 1.dp,
            color = if (highlightBorder) highlightColor.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
        ),
        modifier = baseModifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlightBorder) highlightColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (highlightBorder) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
