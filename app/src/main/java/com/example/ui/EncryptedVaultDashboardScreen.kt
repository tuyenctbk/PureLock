package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EncryptedVaultEntity
import com.example.service.PasswordGeneratorService
import com.example.service.TotpAuthenticatorService
import com.example.service.TotpConfig
import com.example.service.VaultHealthAnalyzer
import java.text.SimpleDateFormat
import java.util.*

enum class VaultFilterCategory(val labelRes: Int, val categoryKey: String, val icon: ImageVector) {
    ALL(R.string.vault_filter_all, "ALL", Icons.Default.Folder),
    PASSWORD(R.string.vault_filter_passwords, "PASSWORD", Icons.Default.Key),
    NOTE(R.string.vault_filter_notes, "NOTE", Icons.Default.Description),
    CARD(R.string.vault_filter_cards, "CARD", Icons.Default.CreditCard),
    CODE_2FA(R.string.vault_filter_2fa, "CODE_2FA", Icons.Default.QrCode),
    PIN(R.string.vault_filter_pins, "PIN", Icons.Default.Pin),
    FAVORITES(R.string.vault_filter_favorites, "FAVORITES", Icons.Default.Star),
    TRASH(R.string.vault_filter_trash, "TRASH", Icons.Default.DeleteOutline)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncryptedVaultDashboardScreen(
    viewModel: PureLockViewModel,
    openGeneratorOnLaunch: Boolean = false,
    onGeneratorLaunchConsumed: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val encryptedVaultItems by viewModel.encryptedVaultItems.collectAsState()
    val trashVaultItems by viewModel.trashVaultItems.collectAsState()
    val trashPurgeDays by viewModel.trashPurgeDays.collectAsState()
    val activeCopiedItemId by viewModel.activeCopiedItemId.collectAsState()
    val clipboardCountdown by viewModel.clipboardCountdown.collectAsState()
    val isSensitiveClipActive by viewModel.isSensitiveClipActive.collectAsState()
    val donationEngagementState by viewModel.donationEngagementState.collectAsState()
    val shouldShowHomeDonationBanner by viewModel.shouldShowHomeDonationBanner.collectAsState()
    val donationBillingState by viewModel.donationBillingState.collectAsState()
    val pendingPostOpMilestone by viewModel.pendingPostOpSupportMilestone.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(VaultFilterCategory.ALL) }
    var sortOption by remember { mutableStateOf(VaultSortOption.PINNED_RECENT) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedItemIds by remember { mutableStateOf(setOf<Long>()) }
    var showBulkDeleteDialog by remember { mutableStateOf(false) }
    var revealedItemIds by remember { mutableStateOf(setOf<Long>()) }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedItemIds = emptySet()
    }

    // Automatically re-mask revealed secrets whenever app transitions to background
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                revealedItemIds = emptySet()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showAddEditDialog by remember { mutableStateOf(false) }
    var expandGeneratorOnOpen by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<EncryptedVaultEntity?>(null) }
    var showGeneratorStudioDialog by remember { mutableStateOf(false) }
    var showScanQrFlow by remember { mutableStateOf(false) }
    var scannedPrefill by remember { mutableStateOf<com.example.service.ScannedQrResult?>(null) }
    var selectedDetailItemId by remember { mutableStateOf<Long?>(null) }
    val clipboardAutoClearSec by viewModel.clipboardAutoClearSec.collectAsState()

    LaunchedEffect(openGeneratorOnLaunch) {
        if (openGeneratorOnLaunch) {
            showGeneratorStudioDialog = true
            onGeneratorLaunchConsumed()
        }
    }
    var itemToDelete by remember { mutableStateOf<EncryptedVaultEntity?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }
    var showInsightsDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var totpQrEntry by remember { mutableStateOf<Pair<EncryptedVaultEntity, TotpConfig>?>(null) }
    var historyTargetItem by remember { mutableStateOf<EncryptedVaultEntity?>(null) }
    val passwordHistoryMap by viewModel.vaultPasswordHistory.collectAsState()

    val vaultHealthReport = remember(encryptedVaultItems) {
        VaultHealthAnalyzer.analyze(encryptedVaultItems)
    }

    // Pre-parse any CODE_2FA entries into TotpConfigs so the live ticker runs ONLY when needed
    val parsedTotpConfigs = remember(encryptedVaultItems) {
        encryptedVaultItems
            .asSequence()
            .filter { it.category.equals("CODE_2FA", ignoreCase = true) }
            .mapNotNull { item ->
                TotpAuthenticatorService.parse(item.secretContent)?.let { item.id to it }
            }
            .toMap()
    }
    val hasVisibleTotp = selectedCategory != VaultFilterCategory.TRASH && parsedTotpConfigs.isNotEmpty()
    val totpClockMillis = rememberTotpClockMillis(enabled = hasVisibleTotp)

    // Filter and sort items based on category, search query, and selected sort order
    val displayedItems = remember(
        encryptedVaultItems,
        trashVaultItems,
        selectedCategory,
        searchQuery,
        sortOption,
        vaultHealthReport
    ) {
        val isInTrash = selectedCategory == VaultFilterCategory.TRASH
        val baseList = if (isInTrash) {
            trashVaultItems
        } else {
            when (selectedCategory) {
                VaultFilterCategory.ALL -> encryptedVaultItems
                VaultFilterCategory.FAVORITES -> encryptedVaultItems.filter { it.isFavorite }
                else -> encryptedVaultItems.filter { it.category.equals(selectedCategory.categoryKey, ignoreCase = true) }
            }
        }

        val filteredList = if (searchQuery.isBlank()) {
            baseList
        } else {
            baseList.filter { item ->
                item.title.contains(searchQuery, ignoreCase = true) ||
                    item.username.contains(searchQuery, ignoreCase = true) ||
                    item.websiteOrApp.contains(searchQuery, ignoreCase = true) ||
                    item.notes.contains(searchQuery, ignoreCase = true)
            }
        }

        sortVaultItems(
            items = filteredList,
            sortOption = sortOption,
            isInTrash = isInTrash,
            healthReport = vaultHealthReport
        )
    }

    // Keep selection strictly scoped to currently visible items
    val validSelectedItems = remember(displayedItems, selectedItemIds) {
        displayedItems.filter { it.id in selectedItemIds }
    }
    val validSelectedIds = remember(validSelectedItems) {
        validSelectedItems.map { it.id }.toSet()
    }

    LaunchedEffect(selectedCategory) {
        if (isSelectionMode) {
            isSelectionMode = false
            selectedItemIds = emptySet()
        }
        if (selectedCategory == VaultFilterCategory.TRASH && sortOption == VaultSortOption.HEALTH_ISSUES) {
            sortOption = VaultSortOption.PINNED_RECENT
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            AnimatedVisibility(
                visible = selectedCategory != VaultFilterCategory.TRASH && !isSelectionMode,
                enter = scaleIn(
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    )
                ) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                FloatingActionButton(
                    onClick = {
                        editingItem = null
                        showAddEditDialog = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_add_vault_entry")
                ) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.cd_add_encrypted_entry))
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            val isWideScreen = maxWidth >= 720.dp
            val vaultListState = rememberLazyListState()
            val activeDetailItem = remember(displayedItems, selectedDetailItemId) {
                displayedItems.find { it.id == selectedDetailItemId } ?: displayedItems.firstOrNull()
            }

            @Composable
            fun VaultListColumn(columnModifier: Modifier = Modifier) {
                LazyColumn(
                    state = vaultListState,
                    modifier = columnModifier,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Bar OR Contextual Bulk Action Bar
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (isSelectionMode) {
                        val targetPin = computeBulkTargetPinState(validSelectedItems)
                        val targetFav = computeBulkTargetFavoriteState(validSelectedItems)
                        VaultBulkActionBar(
                            selectedCount = validSelectedIds.size,
                            allSelected = displayedItems.isNotEmpty() && validSelectedIds.size == displayedItems.size,
                            isInTrash = selectedCategory == VaultFilterCategory.TRASH,
                            targetPinState = targetPin,
                            targetFavoriteState = targetFav,
                            onCloseSelection = {
                                isSelectionMode = false
                                selectedItemIds = emptySet()
                            },
                            onToggleSelectAll = {
                                selectedItemIds = if (validSelectedIds.size == displayedItems.size) {
                                    emptySet()
                                } else {
                                    displayedItems.map { it.id }.toSet()
                                }
                            },
                            onBulkPin = {
                                viewModel.bulkSetVaultPinned(validSelectedIds, targetPin)
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (targetPin) R.string.vault_bulk_pinned_toast else R.string.vault_bulk_unpinned_toast,
                                        validSelectedIds.size
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                                isSelectionMode = false
                                selectedItemIds = emptySet()
                            },
                            onBulkFavorite = {
                                viewModel.bulkSetVaultFavorite(validSelectedIds, targetFav)
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        if (targetFav) R.string.vault_bulk_favorited_toast else R.string.vault_bulk_unfavorited_toast,
                                        validSelectedIds.size
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                                isSelectionMode = false
                                selectedItemIds = emptySet()
                            },
                            onBulkTrash = {
                                revealedItemIds = revealedItemIds - validSelectedIds
                                viewModel.bulkMoveVaultItemsToTrash(validSelectedIds)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.vault_bulk_trashed_toast, validSelectedIds.size),
                                    Toast.LENGTH_SHORT
                                ).show()
                                isSelectionMode = false
                                selectedItemIds = emptySet()
                            },
                            onBulkRestore = {
                                viewModel.bulkRestoreVaultItemsFromTrash(validSelectedIds)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.vault_bulk_restored_toast, validSelectedIds.size),
                                    Toast.LENGTH_SHORT
                                ).show()
                                isSelectionMode = false
                                selectedItemIds = emptySet()
                            },
                            onBulkPermanentDelete = {
                                showBulkDeleteDialog = true
                            }
                        )
                    } else {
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
                            PureLockLogoEmblem(
                                size = 38.dp,
                                showGlowRing = false,
                                badgeBackground = MaterialTheme.colorScheme.primaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.nav_vault),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.vault_dashboard_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(0.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (selectedCategory == VaultFilterCategory.TRASH && trashVaultItems.isNotEmpty()) {
                                TextButton(
                                    onClick = { showEmptyTrashDialog = true },
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.vault_empty_trash_button), fontSize = 12.sp)
                                }
                            } else if (selectedCategory != VaultFilterCategory.TRASH) {
                                if (donationEngagementState.isActiveSupporter) {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .heightIn(min = 36.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable { showSupportDialog = true }
                                            .testTag("badge_active_supporter")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Verified,
                                                contentDescription = stringResource(R.string.donation_supporter_badge),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.donation_supporter_badge),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(
                                        onClick = { showSupportDialog = true },
                                        modifier = Modifier.size(40.dp).testTag("btn_header_support")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.FavoriteBorder,
                                                contentDescription = stringResource(R.string.donation_dialog_title),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = { showScanQrFlow = true },
                                    modifier = Modifier.size(40.dp).testTag("btn_vault_scan_qr")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCodeScanner,
                                            contentDescription = stringResource(R.string.qr_scanner_dashboard_action_cd),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { showGeneratorStudioDialog = true },
                                    modifier = Modifier.size(40.dp).testTag("btn_vault_generator")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoFixHigh,
                                            contentDescription = stringResource(R.string.gen_studio_cd),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { showInsightsDialog = true },
                                    modifier = Modifier.size(40.dp).testTag("btn_vault_insights")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Analytics,
                                            contentDescription = stringResource(R.string.vault_insights_title),
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                }

                // Live Clipboard Auto-Clear Security Notification Banner
                item {
                    AnimatedVisibility(
                        visible = isSensitiveClipActive && clipboardCountdown > 0,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("banner_clipboard_security")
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
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "$clipboardCountdown",
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.vault_clipboard_protected),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = stringResource(R.string.vault_clipboard_wiping_in, clipboardCountdown),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                }

                                val wipedToastMsg = stringResource(R.string.vault_clipboard_wiped_toast)
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.clearClipboardNow()
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        Toast.makeText(context, wipedToastMsg, Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("btn_clear_clipboard_now")
                                ) {
                                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.clear_clipboard_now), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Non-Intrusive Compact Home Support Banner (only after >=2d install, >=3 launches, >=3 ops, not supporter, 14d dismiss cooldown)
                item {
                    AnimatedVisibility(
                        visible = shouldShowHomeDonationBanner && selectedCategory != VaultFilterCategory.TRASH,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("banner_home_donation")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocalCafe,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.donation_banner_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.donation_banner_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { showSupportDialog = true },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("btn_banner_support")
                                ) {
                                    Text(stringResource(R.string.donation_banner_cta), fontSize = 12.sp)
                                }
                                IconButton(
                                    onClick = { viewModel.dismissDonationBanner() },
                                    modifier = Modifier.testTag("btn_banner_dismiss")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.donation_banner_dismiss_cd),
                                        tint = MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Glanceable Vault Quick Summary Strip (Items • Live 2FA • Password Health)
                if (selectedCategory != VaultFilterCategory.TRASH && encryptedVaultItems.isNotEmpty()) {
                    item {
                        VaultQuickSummaryStrip(
                            totalItems = encryptedVaultItems.size,
                            healthReport = vaultHealthReport,
                            onOpenTotpFilter = {
                                selectedCategory = VaultFilterCategory.CODE_2FA
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onOpenHealthAudit = {
                                showInsightsDialog = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                }

                // Search Bar
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_search_vault"),
                        placeholder = { Text(stringResource(R.string.vault_search_placeholder), fontSize = 14.sp) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = stringResource(R.string.cd_search),
                                tint = MaterialTheme.colorScheme.outline
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = stringResource(R.string.cd_clear_search))
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }

                // Category Filter Chips
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(VaultFilterCategory.values()) { cat ->
                            val isSelected = selectedCategory == cat
                            val labelText = stringResource(cat.labelRes)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedCategory = cat
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                label = {
                                    val count = when (cat) {
                                        VaultFilterCategory.ALL -> encryptedVaultItems.size
                                        VaultFilterCategory.TRASH -> trashVaultItems.size
                                        VaultFilterCategory.FAVORITES -> encryptedVaultItems.count { it.isFavorite }
                                        else -> encryptedVaultItems.count { it.category.equals(cat.categoryKey, ignoreCase = true) }
                                    }
                                    Text(
                                        text = stringResource(R.string.label_with_count_format, labelText, count),
                                        fontSize = 12.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = cat.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("chip_category_${cat.name.lowercase()}")
                            )
                        }
                    }
                }

                // Sort Order & Multi-Select Mode Controls
                if (!isSelectionMode && (displayedItems.isNotEmpty() || encryptedVaultItems.isNotEmpty())) {
                    item {
                        VaultSortAndSelectBar(
                            sortOption = sortOption,
                            isInTrash = selectedCategory == VaultFilterCategory.TRASH,
                            itemCount = displayedItems.size,
                            onSortChange = { chosen ->
                                sortOption = chosen
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            },
                            onEnterSelectionMode = {
                                isSelectionMode = true
                                selectedItemIds = emptySet()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        )
                    }
                }

                // Rich Animated Empty States
                if (displayedItems.isEmpty()) {
                    item {
                        when {
                            selectedCategory == VaultFilterCategory.TRASH -> {
                                EmptyTrashIllustration(trashPurgeDays = trashPurgeDays)
                            }
                            searchQuery.isNotEmpty() -> {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SearchOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(44.dp),
                                            tint = MaterialTheme.colorScheme.outline
                                        )
                                        Text(
                                            text = stringResource(R.string.vault_empty_no_match, searchQuery),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                        )
                                        OutlinedButton(onClick = { searchQuery = "" }) {
                                            Text(stringResource(R.string.clear_search))
                                        }
                                    }
                                }
                            }
                            selectedCategory == VaultFilterCategory.ALL -> {
                                EmptyVaultIllustration(
                                    onAddFirstSecret = {
                                        editingItem = null
                                        showAddEditDialog = true
                                    }
                                )
                            }
                            else -> {
                                EmptyCategoryIllustration(
                                    categoryKey = selectedCategory.categoryKey,
                                    categoryLabel = stringResource(selectedCategory.labelRes),
                                    onAddSecret = {
                                        editingItem = null
                                        showAddEditDialog = true
                                    },
                                    onClearCategory = {
                                        selectedCategory = VaultFilterCategory.ALL
                                    }
                                )
                            }
                        }
                    }
                } else {
                    // Encrypted Entries List with smooth placement animation
                    items(displayedItems, key = { it.id }) { item ->
                        val isRevealed = revealedItemIds.contains(item.id)
                        val isRecentlyCopied = activeCopiedItemId == item.id
                        val totpConfig = if (selectedCategory != VaultFilterCategory.TRASH) parsedTotpConfigs[item.id] else null

                        Box(modifier = Modifier.animateItem()) {
                            VaultItemCard(
                                item = item,
                                isRevealed = isRevealed,
                                isRecentlyCopied = isRecentlyCopied,
                                isInTrash = selectedCategory == VaultFilterCategory.TRASH,
                                isSelectionMode = isSelectionMode,
                                isSelected = item.id in validSelectedIds,
                                isDetailSelected = isWideScreen && activeDetailItem?.id == item.id,
                                onClickItem = {
                                    if (isWideScreen) {
                                        selectedDetailItemId = item.id
                                    } else if (selectedCategory != VaultFilterCategory.TRASH) {
                                        revealedItemIds = if (isRevealed) revealedItemIds - item.id else revealedItemIds + item.id
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                totpConfig = totpConfig,
                                totpClockMillis = totpClockMillis,
                                onToggleSelect = {
                                    selectedItemIds = if (item.id in selectedItemIds) {
                                        selectedItemIds - item.id
                                    } else {
                                        selectedItemIds + item.id
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onEnterSelection = {
                                    isSelectionMode = true
                                    selectedItemIds = selectedItemIds + item.id
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onToggleReveal = {
                                    revealedItemIds = if (isRevealed) {
                                        revealedItemIds - item.id
                                    } else {
                                        revealedItemIds + item.id
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onCopySecret = {
                                    viewModel.copyVaultItemToClipboard(item)
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onCopyLiveTotp = { liveCode ->
                                    viewModel.copySensitiveTextToClipboard(
                                        itemId = item.id,
                                        label = item.title,
                                        sensitiveText = liveCode
                                    )
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.totp_code_copied_toast, TotpAuthenticatorService.formatCode(liveCode)),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onShowTotpQr = {
                                    if (totpConfig != null) {
                                        totpQrEntry = item to totpConfig
                                    }
                                },
                                passwordHistoryCount = passwordHistoryMap[item.id]?.size ?: 0,
                                onShowPasswordHistory = {
                                    historyTargetItem = item
                                },
                                onToggleFavorite = {
                                    viewModel.toggleVaultItemFavorite(item.id, !item.isFavorite)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onTogglePin = {
                                    viewModel.toggleVaultItemPin(item.id, !item.isPinned)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onEdit = {
                                    editingItem = item
                                    showAddEditDialog = true
                                },
                                onMoveToTrash = {
                                    revealedItemIds = revealedItemIds - item.id
                                    if (editingItem?.id == item.id) editingItem = null
                                    viewModel.moveVaultItemToTrash(item.id)
                                    Toast.makeText(context, context.getString(R.string.vault_item_moved_to_trash, item.title), Toast.LENGTH_SHORT).show()
                                },
                                onRestore = {
                                    viewModel.restoreVaultItemFromTrash(item.id)
                                    Toast.makeText(context, context.getString(R.string.vault_item_restored, item.title), Toast.LENGTH_SHORT).show()
                                },
                                onPermanentDelete = {
                                    itemToDelete = item
                                }
                            )
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(72.dp))
                }
            }
        }

        if (isWideScreen) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                ) {
                    VaultListColumn(columnModifier = Modifier.fillMaxSize())
                }
                Box(
                    modifier = Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                ) {
                    VaultEntryDetailPane(
                        item = activeDetailItem,
                        isInTrash = selectedCategory == VaultFilterCategory.TRASH,
                        totpConfig = if (activeDetailItem != null && selectedCategory != VaultFilterCategory.TRASH) parsedTotpConfigs[activeDetailItem.id] else null,
                        totpClockMillis = totpClockMillis,
                        passwordHistoryCount = activeDetailItem?.let { passwordHistoryMap[it.id]?.size } ?: 0,
                        isRecentlyCopied = activeCopiedItemId == activeDetailItem?.id,
                        isSecretRevealed = activeDetailItem?.id in revealedItemIds,
                        onToggleRevealSecret = {
                            activeDetailItem?.let { item ->
                                revealedItemIds = if (item.id in revealedItemIds) {
                                    revealedItemIds - item.id
                                } else {
                                    revealedItemIds + item.id
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onCopySecret = {
                            activeDetailItem?.let {
                                viewModel.copyVaultItemToClipboard(it)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onCopyUsername = {
                            activeDetailItem?.let {
                                viewModel.copySensitiveTextToClipboard(it.id, it.title, it.username)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onCopyWebsite = {
                            activeDetailItem?.let {
                                viewModel.copySensitiveTextToClipboard(it.id, it.title, it.websiteOrApp)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onCopyLiveTotp = { liveCode ->
                            activeDetailItem?.let {
                                viewModel.copySensitiveTextToClipboard(it.id, it.title, liveCode)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.totp_code_copied_toast, TotpAuthenticatorService.formatCode(liveCode)),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onShowTotpQr = {
                            activeDetailItem?.let { item ->
                                parsedTotpConfigs[item.id]?.let { cfg ->
                                    totpQrEntry = item to cfg
                                }
                            }
                        },
                        onShowPasswordHistory = {
                            activeDetailItem?.let { historyTargetItem = it }
                        },
                        onToggleFavorite = {
                            activeDetailItem?.let {
                                viewModel.toggleVaultItemFavorite(it.id, !it.isFavorite)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onTogglePin = {
                            activeDetailItem?.let {
                                viewModel.toggleVaultItemPin(it.id, !it.isPinned)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onEdit = {
                            activeDetailItem?.let {
                                editingItem = it
                                showAddEditDialog = true
                            }
                        },
                        onMoveToTrash = {
                            activeDetailItem?.let {
                                revealedItemIds = revealedItemIds - it.id
                                if (editingItem?.id == it.id) editingItem = null
                                viewModel.moveVaultItemToTrash(it.id)
                                Toast.makeText(context, context.getString(R.string.vault_item_moved_to_trash, it.title), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onRestore = {
                            activeDetailItem?.let {
                                viewModel.restoreVaultItemFromTrash(it.id)
                                Toast.makeText(context, context.getString(R.string.vault_item_restored, it.title), Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPermanentDelete = {
                            activeDetailItem?.let { itemToDelete = it }
                        },
                        onAddNewItem = {
                            editingItem = null
                            showAddEditDialog = true
                        },
                        onScanQr = {
                            showScanQrFlow = true
                        }
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                VaultListColumn(
                    columnModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .padding(horizontal = 16.dp)
                )
            }
        }
    }
    }

    // Add / Edit Entry Dialog Sheet
    if (showAddEditDialog) {
        val updatedToast = stringResource(R.string.vault_item_updated)
        val savedToast = stringResource(R.string.vault_item_saved_securely)
        AddEditVaultEntryDialog(
            initialItem = editingItem,
            initialShowPasswordGenerator = expandGeneratorOnOpen,
            initialCategory = scannedPrefill?.suggestedCategory ?: (if (selectedCategory != VaultFilterCategory.ALL && selectedCategory != VaultFilterCategory.TRASH && selectedCategory != VaultFilterCategory.FAVORITES) selectedCategory.categoryKey else "PASSWORD"),
            initialTitle = scannedPrefill?.suggestedTitle ?: "",
            initialSecret = scannedPrefill?.suggestedSecret ?: "",
            initialUsername = scannedPrefill?.suggestedAccount ?: "",
            onDismiss = {
                expandGeneratorOnOpen = false
                showAddEditDialog = false
                scannedPrefill = null
            },
            onSave = { title, secret, category, username, website, notes, isPinned, isFavorite ->
                expandGeneratorOnOpen = false
                scannedPrefill = null
                val currentItem = editingItem
                if (currentItem != null) {
                    viewModel.updateEncryptedVaultItem(
                        currentItem.copy(
                            title = title,
                            secretContent = secret,
                            category = category,
                            username = username,
                            websiteOrApp = website,
                            notes = notes,
                            isPinned = isPinned,
                            isFavorite = isFavorite,
                            updatedTimestamp = System.currentTimeMillis()
                        )
                    )
                    Toast.makeText(context, updatedToast, Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.saveEncryptedVaultItem(
                        title = title,
                        secretContent = secret,
                        category = category,
                        username = username,
                        websiteOrApp = website,
                        notes = notes,
                        isPinned = isPinned,
                        isFavorite = isFavorite
                    )
                    Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
                }
                showAddEditDialog = false
            }
        )
    }

    // Live 2FA QR Scanner & Gallery Image Import Dialog
    if (showScanQrFlow) {
        TotpQrScannerDialog(
            onDismiss = { showScanQrFlow = false },
            onQrScanned = { result ->
                showScanQrFlow = false
                scannedPrefill = result
                editingItem = null
                showAddEditDialog = true
            }
        )
    }

    if (showGeneratorStudioDialog) {
        PasswordGeneratorDialog(
            initialMode = com.example.service.GeneratorMode.PASSWORD,
            autoClearDurationSec = clipboardAutoClearSec,
            onDismiss = { showGeneratorStudioDialog = false }
        )
    }

    // Permanent Delete Confirmation Dialog
    if (itemToDelete != null) {
        val deleteToast = stringResource(R.string.vault_item_deleted_permanently)
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.vault_delete_dialog_title)) },
            text = {
                Text(
                    stringResource(R.string.vault_delete_dialog_message, itemToDelete?.title ?: ""),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        itemToDelete?.let {
                            revealedItemIds = revealedItemIds - it.id
                            if (editingItem?.id == it.id) editingItem = null
                            viewModel.deleteEncryptedVaultItem(it.id)
                        }
                        itemToDelete = null
                        Toast.makeText(context, deleteToast, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.vault_delete_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Empty Trash Confirmation Dialog
    if (showEmptyTrashDialog) {
        val trashEmptiedToast = stringResource(R.string.vault_trash_emptied)
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.vault_empty_trash_dialog_title)) },
            text = {
                Text(
                    stringResource(R.string.vault_empty_trash_dialog_message, trashVaultItems.size),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        revealedItemIds = emptySet()
                        editingItem = null
                        viewModel.emptyTrashVault()
                        showEmptyTrashDialog = false
                        Toast.makeText(context, trashEmptiedToast, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.vault_empty_trash_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Bulk Permanent Delete Confirmation Dialog (Trash multi-select)
    if (showBulkDeleteDialog && validSelectedIds.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBulkDeleteDialog = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.vault_bulk_delete_dialog_title, validSelectedIds.size)) },
            text = {
                Text(
                    stringResource(R.string.vault_bulk_delete_dialog_message, validSelectedIds.size),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val idsToDelete = validSelectedIds
                        revealedItemIds = revealedItemIds - idsToDelete
                        viewModel.bulkDeleteVaultItemsPermanently(idsToDelete)
                        Toast.makeText(
                            context,
                            context.getString(R.string.vault_bulk_deleted_toast, idsToDelete.size),
                            Toast.LENGTH_SHORT
                        ).show()
                        showBulkDeleteDialog = false
                        isSelectionMode = false
                        selectedItemIds = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.vault_delete_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // Vault Cryptographic Insights & Password Health Audit Dialog
    if (showInsightsDialog) {
        VaultInsightsDialog(
            vaultItems = encryptedVaultItems,
            onDismiss = { showInsightsDialog = false },
            onFixItem = { itemToFix ->
                showInsightsDialog = false
                editingItem = itemToFix
                expandGeneratorOnOpen = true
                showAddEditDialog = true
            }
        )
    }

    // Post-Operation Milestone Prompt (only shown right after a completed task when cooldown permits)
    val milestone = pendingPostOpMilestone
    if (milestone != null) {
        PostOperationSupportDialog(
            milestoneCount = milestone,
            onSupportClick = {
                viewModel.dismissPostOpSupportPrompt()
                showSupportDialog = true
            },
            onDismiss = { viewModel.dismissPostOpSupportPrompt() }
        )
    }

    // Offline otpauth:// QR Code Viewer for 2FA entries
    val qrTarget = totpQrEntry
    if (qrTarget != null) {
        TotpQrExportDialog(
            item = qrTarget.first,
            totpConfig = qrTarget.second,
            autoClearDurationSec = clipboardAutoClearSec,
            onDismiss = { totpQrEntry = null }
        )
    }

    // Per-entry Password History & Rollback Dialog
    val histTarget = historyTargetItem
    if (histTarget != null) {
        val currentHistEntries = passwordHistoryMap[histTarget.id].orEmpty()
        PasswordHistoryDialog(
            item = histTarget,
            entries = currentHistEntries,
            autoClearDurationSec = clipboardAutoClearSec,
            onRollback = { entry ->
                viewModel.rollbackVaultItemSecret(histTarget, entry)
                Toast.makeText(
                    context,
                    context.getString(R.string.pw_history_restored_toast, histTarget.title),
                    Toast.LENGTH_SHORT
                ).show()
                historyTargetItem = null
            },
            onClearHistory = {
                viewModel.clearVaultPasswordHistory(histTarget.id)
                Toast.makeText(
                    context,
                    context.getString(R.string.pw_history_cleared_toast),
                    Toast.LENGTH_SHORT
                ).show()
                historyTargetItem = null
            },
            onDismiss = { historyTargetItem = null }
        )
    }

    // Multi-Channel Support Dialog
    if (showSupportDialog) {
        SupportDevelopmentDialog(
            engagementState = donationEngagementState,
            billingState = donationBillingState,
            onLaunchGooglePlay = { launchContext, tier ->
                viewModel.launchGooglePlayDonation(launchContext, tier)
            },
            onClearBillingStatus = { viewModel.clearDonationBillingStatus() },
            onDismiss = { showSupportDialog = false }
        )
    }
}
