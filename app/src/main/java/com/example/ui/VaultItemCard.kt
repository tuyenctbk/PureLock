package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpConfig
import com.example.ui.theme.StatusPurpleAccent
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.util.Locale

/**
 * Minimalist Encrypted Vault Item Card with default masking, live 2FA TOTP display,
 * overflow actions (Pin, Show 2FA QR, Edit, Trash), and multi-select mode support.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultItemCard(
    item: EncryptedVaultEntity,
    isRevealed: Boolean,
    isRecentlyCopied: Boolean,
    isInTrash: Boolean,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isDetailSelected: Boolean = false,
    totpConfig: TotpConfig? = null,
    totpClockMillis: Long = 0L,
    passwordHistoryCount: Int = 0,
    onToggleSelect: () -> Unit = {},
    onEnterSelection: () -> Unit = {},
    onClickItem: () -> Unit = {},
    onToggleReveal: () -> Unit,
    onCopySecret: () -> Unit,
    onCopyLiveTotp: (String) -> Unit = {},
    onShowTotpQr: () -> Unit = {},
    onShowPasswordHistory: () -> Unit = {},
    onToggleFavorite: () -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onMoveToTrash: () -> Unit,
    onRestore: () -> Unit,
    onPermanentDelete: () -> Unit
) {
    val totpSnapshot = remember(totpConfig, totpClockMillis) {
        if (totpConfig != null && totpClockMillis > 0L) {
            TotpAuthenticatorService.generateCode(totpConfig, totpClockMillis)
        } else null
    }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val categoryIcon = when (item.category.uppercase()) {
        "PASSWORD" -> Icons.Default.Key
        "NOTE" -> Icons.Default.Description
        "CARD" -> Icons.Default.CreditCard
        "CODE_2FA" -> Icons.Default.QrCode
        "PIN" -> Icons.Default.Pin
        else -> Icons.Default.Lock
    }

    val categoryColor = when (item.category.uppercase()) {
        "PASSWORD" -> MaterialTheme.colorScheme.primary
        "NOTE" -> MaterialTheme.colorScheme.secondary
        "CARD" -> StatusSuccess
        "CODE_2FA" -> StatusPurpleAccent
        "PIN" -> StatusWarning
        else -> MaterialTheme.colorScheme.tertiary
    }

    val cardContainerColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            isDetailSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            else -> MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(durationMillis = 220),
        label = "VaultCardContainerColor"
    )
    val cardBorderColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primary
            isDetailSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
            item.isPinned -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
        },
        animationSpec = tween(durationMillis = 220),
        label = "VaultCardBorderColor"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onClickItem()
                },
                onLongClick = {
                    if (isSelectionMode) onToggleSelect() else onEnterSelection()
                }
            )
            .testTag("card_vault_item_${item.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = BorderStroke(
            width = if (isSelected || isDetailSelected) 2.dp else 1.dp,
            color = cardBorderColor
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row (Icon / Checkbox, Title, Action Menu)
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
                    if (isSelectionMode) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Default.Check else Icons.Default.RadioButtonUnchecked,
                                contentDescription = stringResource(
                                    if (isSelected) R.string.vault_bulk_selected_cd else R.string.vault_bulk_unselected_cd
                                ),
                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(categoryColor.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIcon,
                                contentDescription = null,
                                tint = categoryColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (item.isPinned) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = stringResource(R.string.cd_pinned),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        if (item.username.isNotBlank()) {
                            Text(
                                text = item.username,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else if (item.websiteOrApp.isNotBlank()) {
                            Text(
                                text = item.websiteOrApp,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Top Actions with compliant 48.dp touch targets & clean overflow hierarchy
                if (!isInTrash) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val favScale by animateFloatAsState(
                            targetValue = if (item.isFavorite) 1.18f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "FavStarScale"
                        )
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.testTag("btn_fav_${item.id}")
                        ) {
                            Icon(
                                imageVector = if (item.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = stringResource(R.string.cd_favorite),
                                tint = if (item.isFavorite) StatusWarning else MaterialTheme.colorScheme.outline,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = favScale
                                        scaleY = favScale
                                    }
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("btn_more_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_actions),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (item.isPinned) R.string.vault_action_unpin else R.string.vault_action_pin
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (item.isPinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onTogglePin()
                                    },
                                    modifier = Modifier.testTag("btn_pin_${item.id}")
                                )
                                if (totpConfig != null) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.totp_qr_menu_action)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.QrCode2,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            onShowTotpQr()
                                        },
                                        modifier = Modifier.testTag("btn_qr_${item.id}")
                                    )
                                }
                                if (passwordHistoryCount > 0 || item.category.equals("PASSWORD", ignoreCase = true) || item.category.equals("PIN", ignoreCase = true)) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (passwordHistoryCount > 0) {
                                                    stringResource(R.string.pw_history_menu_action_count, passwordHistoryCount)
                                                } else {
                                                    stringResource(R.string.pw_history_menu_action)
                                                }
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.History,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            onShowPasswordHistory()
                                        },
                                        modifier = Modifier.testTag("btn_history_${item.id}")
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.cd_edit)) },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onEdit()
                                    },
                                    modifier = Modifier.testTag("btn_edit_${item.id}")
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.cd_trash),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onMoveToTrash()
                                    },
                                    modifier = Modifier.testTag("btn_trash_${item.id}")
                                )
                            }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRestore,
                            modifier = Modifier.testTag("btn_restore_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.RestoreFromTrash,
                                contentDescription = stringResource(R.string.cd_restore),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onPermanentDelete,
                            modifier = Modifier.testTag("btn_perm_del_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = stringResource(R.string.cd_delete_permanently),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // Live 30s TOTP 2FA Code Block OR Standard Masked Secret Field
            if (totpSnapshot != null) {
                TotpLiveCodeBlock(
                    itemId = item.id,
                    snapshot = totpSnapshot,
                    rawSecret = item.secretContent,
                    isSecretRevealed = isRevealed,
                    isRecentlyCopied = isRecentlyCopied,
                    onCopyLiveCode = onCopyLiveTotp,
                    onToggleRevealRawSecret = onToggleReveal
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            AnimatedContent(
                                targetState = isRevealed,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(180)) + slideInVertically { if (targetState) it / 4 else -it / 4 }) togetherWith
                                        (fadeOut(animationSpec = tween(140)) + slideOutVertically { if (targetState) -it / 4 else it / 4 })
                                },
                                label = "SecretRevealTransition"
                            ) { revealed ->
                                Text(
                                    text = if (revealed) item.secretContent else "••••••••••••••••",
                                    fontFamily = com.example.ui.theme.MonoFontFamily,
                                    fontWeight = if (revealed) FontWeight.Medium else FontWeight.Bold,
                                    fontSize = if (revealed) 13.sp else 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = if (revealed) 0.sp else 2.sp,
                                    maxLines = if (revealed) 4 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleReveal,
                                modifier = Modifier.testTag("btn_reveal_${item.id}")
                            ) {
                                Icon(
                                    imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = stringResource(if (isRevealed) R.string.cd_mask_secret else R.string.cd_reveal_secret),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = onCopySecret,
                                modifier = Modifier.testTag("btn_copy_${item.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (isRecentlyCopied) MaterialTheme.colorScheme.primaryContainer else Color.Transparent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AnimatedContent(
                                        targetState = isRecentlyCopied,
                                        transitionSpec = {
                                            (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(tween(150))) togetherWith
                                                (scaleOut(tween(120)) + fadeOut(tween(120)))
                                        },
                                        label = "CopyIconTransition"
                                    ) { copied ->
                                        Icon(
                                            imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = stringResource(R.string.cd_copy_to_clipboard),
                                            tint = if (copied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Notes metadata snippet if present
            if (item.notes.isNotBlank() && isRevealed) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}
