package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.service.HealthIssueType
import com.example.service.VaultHealthIssue
import com.example.service.VaultHealthReport
import java.util.Locale

enum class VaultSortOption(val labelRes: Int) {
    PINNED_RECENT(R.string.vault_sort_pinned_recent),
    NAME_ASC(R.string.vault_sort_name_asc),
    CATEGORY(R.string.vault_sort_category),
    HEALTH_ISSUES(R.string.vault_sort_health_issues)
}

/**
 * Pure-Kotlin severity ranking for Health-first sorting.
 * Higher score means more urgent issue to fix.
 */
internal fun healthIssueSeverityScore(issue: VaultHealthIssue?): Int {
    if (issue == null) return 0
    var score = 0
    if (HealthIssueType.REUSED in issue.reasons) score += 200
    if (HealthIssueType.WEAK in issue.reasons) score += 100
    if (HealthIssueType.STALE in issue.reasons) score += 40
    return score + issue.reasons.size * 10
}

/**
 * Pure-Kotlin deterministic sorting for active or trashed vault entries.
 */
internal fun sortVaultItems(
    items: List<EncryptedVaultEntity>,
    sortOption: VaultSortOption,
    isInTrash: Boolean,
    healthReport: VaultHealthReport? = null
): List<EncryptedVaultEntity> {
    if (items.size <= 1) return items
    if (isInTrash) {
        return when (sortOption) {
            VaultSortOption.NAME_ASC -> items.sortedBy { it.title.lowercase(Locale.ROOT) }
            VaultSortOption.CATEGORY -> items.sortedWith(
                compareBy<EncryptedVaultEntity> { it.category.uppercase(Locale.ROOT) }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            VaultSortOption.PINNED_RECENT,
            VaultSortOption.HEALTH_ISSUES -> items.sortedByDescending { it.deletedTimestamp }
        }
    }

    return when (sortOption) {
        VaultSortOption.PINNED_RECENT -> items.sortedWith(
            compareByDescending<EncryptedVaultEntity> { it.isPinned }
                .thenByDescending { it.isFavorite }
                .thenByDescending { it.updatedTimestamp }
        )

        VaultSortOption.NAME_ASC -> items.sortedWith(
            compareByDescending<EncryptedVaultEntity> { it.isPinned }
                .thenBy { it.title.lowercase(Locale.ROOT) }
                .thenByDescending { it.updatedTimestamp }
        )

        VaultSortOption.CATEGORY -> items.sortedWith(
            compareByDescending<EncryptedVaultEntity> { it.isPinned }
                .thenBy { it.category.uppercase(Locale.ROOT) }
                .thenBy { it.title.lowercase(Locale.ROOT) }
        )

        VaultSortOption.HEALTH_ISSUES -> {
            val issueById = healthReport?.issues?.associateBy { it.item.id }.orEmpty()
            items.sortedWith(
                compareByDescending<EncryptedVaultEntity> { healthIssueSeverityScore(issueById[it.id]) }
                    .thenByDescending { it.isPinned }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
        }
    }
}

/**
 * Returns true if clicking bulk Pin should pin all selected items (at least one currently unpinned),
 * or false if every selected item is already pinned (so the button should unpin all).
 */
internal fun computeBulkTargetPinState(selectedItems: List<EncryptedVaultEntity>): Boolean {
    return selectedItems.any { !it.isPinned }
}

/**
 * Returns true if clicking bulk Favorite should favorite all selected items,
 * or false if every selected item is already favorited.
 */
internal fun computeBulkTargetFavoriteState(selectedItems: List<EncryptedVaultEntity>): Boolean {
    return selectedItems.any { !it.isFavorite }
}

@Composable
fun VaultSortAndSelectBar(
    sortOption: VaultSortOption,
    isInTrash: Boolean,
    itemCount: Int,
    onSortChange: (VaultSortOption) -> Unit,
    onEnterSelectionMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            Surface(
                onClick = { sortMenuExpanded = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_vault_sort")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Sort,
                        contentDescription = stringResource(R.string.vault_sort_cd),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(sortOption.labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = sortMenuExpanded,
                onDismissRequest = { sortMenuExpanded = false }
            ) {
                val availableOptions = if (isInTrash) {
                    listOf(
                        VaultSortOption.PINNED_RECENT,
                        VaultSortOption.NAME_ASC,
                        VaultSortOption.CATEGORY
                    )
                } else {
                    VaultSortOption.entries
                }
                availableOptions.forEach { option ->
                    val selected = option == sortOption
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(option.labelRes),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = when (option) {
                                    VaultSortOption.PINNED_RECENT -> Icons.Default.Schedule
                                    VaultSortOption.NAME_ASC -> Icons.Default.SortByAlpha
                                    VaultSortOption.CATEGORY -> Icons.Default.Category
                                    VaultSortOption.HEALTH_ISSUES -> Icons.Default.HealthAndSafety
                                },
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            )
                        },
                        trailingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        } else null,
                        onClick = {
                            sortMenuExpanded = false
                            onSortChange(option)
                        },
                        modifier = Modifier.testTag("menu_sort_${option.name.lowercase(Locale.ROOT)}")
                    )
                }
            }
        }

        if (itemCount > 0) {
            TextButton(
                onClick = onEnterSelectionMode,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_vault_select_mode")
            ) {
                Icon(
                    imageVector = Icons.Default.Checklist,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.vault_bulk_select_btn),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
fun VaultBulkActionBar(
    selectedCount: Int,
    allSelected: Boolean,
    isInTrash: Boolean,
    targetPinState: Boolean,
    targetFavoriteState: Boolean,
    onCloseSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onBulkPin: () -> Unit,
    onBulkFavorite: () -> Unit,
    onBulkTrash: () -> Unit,
    onBulkRestore: () -> Unit,
    onBulkPermanentDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bar_vault_bulk_actions"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onCloseSelection,
                        modifier = Modifier.testTag("btn_bulk_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.vault_bulk_cancel_cd),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = stringResource(R.string.vault_bulk_selected_count, selectedCount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                TextButton(
                    onClick = onToggleSelectAll,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_bulk_select_all")
                ) {
                    Text(
                        text = stringResource(
                            if (allSelected) R.string.vault_bulk_clear_all else R.string.vault_bulk_select_all
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isInTrash) {
                    FilledTonalButton(
                        onClick = onBulkPin,
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_bulk_pin")
                    ) {
                        Icon(
                            imageVector = if (targetPinState) Icons.Default.PushPin else Icons.Outlined.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (targetPinState) R.string.vault_bulk_pin else R.string.vault_bulk_unpin
                            ),
                            fontSize = 12.sp
                        )
                    }

                    FilledTonalButton(
                        onClick = onBulkFavorite,
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_bulk_favorite")
                    ) {
                        Icon(
                            imageVector = if (targetFavoriteState) Icons.Default.Star else Icons.Outlined.StarBorder,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (targetFavoriteState) R.string.vault_bulk_favorite else R.string.vault_bulk_unfavorite
                            ),
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = onBulkTrash,
                        enabled = selectedCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_bulk_trash")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vault_bulk_trash),
                            fontSize = 12.sp
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = onBulkRestore,
                        enabled = selectedCount > 0,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_bulk_restore")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestoreFromTrash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vault_bulk_restore),
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = onBulkPermanentDelete,
                        enabled = selectedCount > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_bulk_delete_forever")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.vault_bulk_delete),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
