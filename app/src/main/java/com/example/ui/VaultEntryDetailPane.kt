package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.service.PasswordGeneratorService
import com.example.service.PasswordStrength
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpConfig
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusPurpleAccent
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.util.LocaleDateFormatter

/**
 * Rich Detail Inspector Pane for tablets, foldables, and wide desktop screens.
 * Displays live TOTP countdowns, revealed/masked secrets, password strength indicators,
 * credential copy actions, password history inspection, and item management.
 */
@Composable
fun VaultEntryDetailPane(
    item: EncryptedVaultEntity?,
    isInTrash: Boolean,
    totpConfig: TotpConfig?,
    totpClockMillis: Long,
    passwordHistoryCount: Int,
    isRecentlyCopied: Boolean,
    isSecretRevealed: Boolean = false,
    onToggleRevealSecret: () -> Unit = {},
    onCopySecret: () -> Unit,
    onCopyUsername: () -> Unit,
    onCopyWebsite: () -> Unit,
    onCopyLiveTotp: (String) -> Unit,
    onShowTotpQr: () -> Unit,
    onShowPasswordHistory: () -> Unit,
    onToggleFavorite: () -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit,
    onAddNewItem: () -> Unit,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (item == null) {
        // Empty selection placeholder hero card
        Surface(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp)
                .testTag("pane_detail_empty"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.vault_detail_empty_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.vault_detail_empty_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.widthIn(max = 340.dp)
                )
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAddNewItem,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_detail_empty_add")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_add_new_title))
                    }
                    OutlinedButton(
                        onClick = onScanQr,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_detail_empty_scan")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.qr_scanner_btn_scan_or_import))
                    }
                }
            }
        }
        return
    }

    val categoryColor = when (item.category.uppercase()) {
        "PASSWORD" -> MaterialTheme.colorScheme.primary
        "NOTE" -> MaterialTheme.colorScheme.secondary
        "CARD" -> StatusSuccess
        "CODE_2FA" -> StatusPurpleAccent
        "PIN" -> StatusWarning
        else -> MaterialTheme.colorScheme.tertiary
    }

    val categoryIcon = when (item.category.uppercase()) {
        "PASSWORD" -> Icons.Default.Key
        "NOTE" -> Icons.Default.Description
        "CARD" -> Icons.Default.CreditCard
        "CODE_2FA" -> Icons.Default.QrCode
        "PIN" -> Icons.Default.Pin
        else -> Icons.Default.Lock
    }

    val totpSnapshot = remember(totpConfig, totpClockMillis) {
        if (totpConfig != null && totpClockMillis > 0L) {
            TotpAuthenticatorService.generateCode(totpConfig, totpClockMillis)
        } else null
    }

    val strength = remember(item.secretContent, item.category) {
        if (item.category == "PASSWORD" && item.secretContent.isNotBlank()) {
            PasswordGeneratorService().calculateStrength(item.secretContent)
        } else null
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp)
            .testTag("pane_vault_entry_detail_${item.id}"),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
    ) {
        AnimatedContent(
            targetState = item,
            contentKey = { it.id },
            transitionSpec = {
                fadeIn(tween(200)) togetherWith fadeOut(tween(140))
            },
            label = "DetailPaneItemTransition"
        ) { displayItem ->
            val detailCategoryColor = when (displayItem.category.uppercase()) {
                "PASSWORD" -> MaterialTheme.colorScheme.primary
                "NOTE" -> MaterialTheme.colorScheme.secondary
                "CARD" -> StatusSuccess
                "CODE_2FA" -> StatusPurpleAccent
                "PIN" -> StatusWarning
                else -> MaterialTheme.colorScheme.tertiary
            }
            val detailCategoryIcon = when (displayItem.category.uppercase()) {
                "PASSWORD" -> Icons.Default.Key
                "NOTE" -> Icons.Default.Description
                "CARD" -> Icons.Default.CreditCard
                "CODE_2FA" -> Icons.Default.QrCode
                "PIN" -> Icons.Default.Pin
                else -> Icons.Default.Lock
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header: Category, Title, Pin/Favorite Toggles & Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(detailCategoryColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = detailCategoryIcon,
                                contentDescription = null,
                                tint = detailCategoryColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = detailCategoryColor.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = displayItem.category.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = detailCategoryColor,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (displayItem.isPinned) {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = stringResource(R.string.cd_pinned),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = displayItem.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Action Bar (Favorite, Pin, Edit, Trash/Restore)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!isInTrash) {
                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier.testTag("btn_detail_fav")
                            ) {
                                Icon(
                                    imageVector = if (displayItem.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = stringResource(R.string.cd_favorite),
                                    tint = if (displayItem.isFavorite) StatusWarning else MaterialTheme.colorScheme.outline
                                )
                            }
                            IconButton(
                                onClick = onTogglePin,
                                modifier = Modifier.testTag("btn_detail_pin")
                            ) {
                                Icon(
                                    imageVector = if (displayItem.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = stringResource(
                                        if (displayItem.isPinned) R.string.vault_action_unpin else R.string.vault_action_pin
                                    ),
                                    tint = if (displayItem.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            }
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.testTag("btn_detail_edit")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.cd_edit),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onMoveToTrash,
                                modifier = Modifier.testTag("btn_detail_trash")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_trash),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onRestore,
                                modifier = Modifier.testTag("btn_detail_restore")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestoreFromTrash,
                                    contentDescription = stringResource(R.string.cd_restore),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onPermanentDelete,
                                modifier = Modifier.testTag("btn_detail_delete_forever")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = stringResource(R.string.cd_delete_permanently),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

                // Live 2FA Authenticator Block if applicable
                if (totpSnapshot != null && displayItem.id == item.id) {
                    Text(
                        text = stringResource(R.string.vault_filter_2fa),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    TotpLiveCodeBlock(
                        itemId = displayItem.id,
                        snapshot = totpSnapshot,
                        rawSecret = displayItem.secretContent,
                        isSecretRevealed = isSecretRevealed,
                        isRecentlyCopied = isRecentlyCopied,
                        onCopyLiveCode = onCopyLiveTotp,
                        onToggleRevealRawSecret = onToggleRevealSecret
                    )

                    // 2FA Actions (Show QR Code)
                    OutlinedButton(
                        onClick = onShowTotpQr,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_detail_show_totp_qr")
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.totp_qr_menu_action))
                    }
                }

                // Secret / Password Card (for non-2FA entries; TotpLiveCodeBlock already displays raw secret for 2FA)
                if (!(totpSnapshot != null && displayItem.id == item.id)) {
                    Text(
                        text = when (displayItem.category.uppercase()) {
                            "NOTE" -> stringResource(R.string.vault_field_note_content_label)
                            else -> stringResource(R.string.vault_field_secret_label)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val shownSecret = isSecretRevealed || displayItem.category == "NOTE"
                                AnimatedContent(
                                    targetState = shownSecret,
                                    transitionSpec = {
                                        (fadeIn(tween(180)) + slideInVertically { if (targetState) it / 4 else -it / 4 }) togetherWith
                                            (fadeOut(tween(140)) + slideOutVertically { if (targetState) -it / 4 else it / 4 })
                                    },
                                    label = "DetailSecretRevealTransition",
                                    modifier = Modifier.weight(1f)
                                ) { revealed ->
                                    Text(
                                        text = if (revealed) displayItem.secretContent else "••••••••••••••••••••",
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (revealed) 14.sp else 16.sp,
                                        letterSpacing = if (revealed) 0.sp else 2.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (displayItem.category != "NOTE") {
                                        IconButton(
                                            onClick = onToggleRevealSecret,
                                            modifier = Modifier.testTag("btn_detail_reveal_secret")
                                        ) {
                                            Icon(
                                                imageVector = if (isSecretRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = stringResource(
                                                    if (isSecretRevealed) R.string.cd_mask_secret else R.string.cd_reveal_secret
                                                ),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onCopySecret,
                                        modifier = Modifier.testTag("btn_detail_copy_secret")
                                    ) {
                                        AnimatedContent(
                                            targetState = isRecentlyCopied,
                                            transitionSpec = {
                                                (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(tween(150))) togetherWith
                                                    (scaleOut(tween(120)) + fadeOut(tween(120)))
                                            },
                                            label = "DetailCopyIconTransition"
                                        ) { copied ->
                                            Icon(
                                                imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                                contentDescription = stringResource(R.string.cd_copy_to_clipboard),
                                                tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Password strength indicator
                            if (strength != null && displayItem.id == item.id) {
                                val (strengthLabel, strengthColor) = when (strength) {
                                    PasswordStrength.WEAK -> stringResource(R.string.insights_strength_weak) to MaterialTheme.colorScheme.error
                                    PasswordStrength.MEDIUM -> stringResource(R.string.insights_strength_fair) to StatusWarning
                                    PasswordStrength.STRONG -> stringResource(R.string.insights_strength_strong) to StatusSuccess
                                    PasswordStrength.VERY_STRONG -> stringResource(R.string.insights_strength_very_strong) to StatusSuccess
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(strengthColor)
                                    )
                                    Text(
                                        text = strengthLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = strengthColor,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Username / Account Row
                if (displayItem.username.isNotBlank()) {
                    DetailAttributeRow(
                        label = stringResource(R.string.vault_field_username_label),
                        value = displayItem.username,
                        icon = Icons.Default.Person,
                        onCopy = onCopyUsername,
                        testTag = "detail_attr_username"
                    )
                }

                // Website / App URL Row
                if (displayItem.websiteOrApp.isNotBlank()) {
                    DetailAttributeRow(
                        label = stringResource(R.string.vault_field_website_label),
                        value = displayItem.websiteOrApp,
                        icon = Icons.Default.Language,
                        onCopy = onCopyWebsite,
                        testTag = "detail_attr_website"
                    )
                }

                // Notes Section
                if (displayItem.notes.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.vault_field_notes_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = displayItem.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Password History Section
                if (passwordHistoryCount > 0 || displayItem.category.equals("PASSWORD", ignoreCase = true) || displayItem.category.equals("PIN", ignoreCase = true)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.pw_history_dialog_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (passwordHistoryCount > 0) {
                                            stringResource(R.string.pw_history_menu_action_count, passwordHistoryCount)
                                        } else {
                                            stringResource(R.string.pw_history_empty_state)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (passwordHistoryCount > 0) {
                                TextButton(
                                    onClick = onShowPasswordHistory,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_detail_inspect_history")
                                ) {
                                    Text(stringResource(R.string.vault_detail_view_history_btn))
                                }
                            }
                        }
                    }
                }

                // Timestamps Metadata
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.vault_detail_created_format, LocaleDateFormatter.formatMediumDateTime(displayItem.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (displayItem.updatedTimestamp > displayItem.timestamp) {
                        Text(
                            text = stringResource(R.string.vault_detail_updated_format, LocaleDateFormatter.formatMediumDateTime(displayItem.updatedTimestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailAttributeRow(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onCopy: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_to_clipboard),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
