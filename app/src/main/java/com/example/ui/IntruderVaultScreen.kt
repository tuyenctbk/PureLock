package com.example.ui

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.IntruderSelfieEntity
import com.example.service.PrivatePhotoEntry
import com.example.util.LocaleDateFormatter
import com.example.util.PermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntruderVaultScreen(
    viewModel: PureLockViewModel
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val intruderSelfies by viewModel.intruderSelfies.collectAsState()
    val privatePhotos by viewModel.privatePhotos.collectAsState()
    val isImportingPhotos by viewModel.isImportingPhotos.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Intruder Photos, 1: Private Photos
    var showVaultInfoDialog by remember { mutableStateOf(false) }
    var selectedSelfie by remember { mutableStateOf<IntruderSelfieEntity?>(null) }
    var selectedPrivatePhoto by remember { mutableStateOf<PrivatePhotoEntry?>(null) }
    var pendingExportPhoto by remember { mutableStateOf<PrivatePhotoEntry?>(null) }
    var showClearAllSelfiesConfirm by remember { mutableStateOf(false) }
    var showClearAllPhotosConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshPrivatePhotos()
    }

    // Zero-permission Android Photo Picker launcher (Google Play policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPrivatePhotos(uris) { importedCount ->
                val msg = if (importedCount > 0) {
                    context.getString(R.string.private_photos_imported_toast, importedCount)
                } else {
                    context.getString(R.string.private_photos_import_failed_toast)
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Zero-permission Storage Access Framework launcher for exporting a decrypted copy on demand
    val exportPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/jpeg")
    ) { destinationUri ->
        val target = pendingExportPhoto
        pendingExportPhoto = null
        if (destinationUri != null && target != null) {
            coroutineScope.launch {
                val ok = viewModel.exportPrivatePhotoToUri(target.id, destinationUri)
                val msg = context.getString(
                    if (ok) R.string.private_photos_exported_toast else R.string.private_photos_export_failed_toast
                )
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val launchPhotoPicker: () -> Unit = {
        PermissionManager.recordSettingsOpened()
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            AnimatedVisibility(
                visible = selectedTab == 1 && privatePhotos.isNotEmpty(),
                enter = scaleIn(
                    animationSpec = androidx.compose.animation.core.spring(
                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
                    )
                ) + fadeIn(),
                exit = scaleOut() + fadeOut()
            ) {
                FloatingActionButton(
                    onClick = launchPhotoPicker,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_import_private_photos")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.cd_import_private_photos)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header Bar with compliant 48.dp touch targets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp),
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
                        Column {
                            Text(
                                text = if (selectedTab == 0) {
                                    stringResource(R.string.intruder_title)
                                } else {
                                    stringResource(R.string.private_photos_title)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (selectedTab == 0) {
                                    stringResource(R.string.tab_intruder_photos, intruderSelfies.size)
                                } else {
                                    stringResource(R.string.private_photos_subtitle)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedTab == 0 && intruderSelfies.isNotEmpty()) {
                            IconButton(
                                onClick = { showClearAllSelfiesConfirm = true },
                                modifier = Modifier.testTag("btn_clear_all_selfies")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = stringResource(R.string.cd_clear_all),
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (selectedTab == 1 && privatePhotos.isNotEmpty()) {
                            IconButton(
                                onClick = { showClearAllPhotosConfirm = true },
                                modifier = Modifier.testTag("btn_clear_all_private_photos")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = stringResource(R.string.cd_clear_all),
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { showVaultInfoDialog = true },
                            modifier = Modifier.testTag("btn_vault_info")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = stringResource(R.string.cd_vault_info),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Media Vault Tab Switcher (Intruder Photos vs Encrypted Private Photos)
                SecondaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Text(
                                stringResource(R.string.tab_intruder_photos, intruderSelfies.size),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        },
                        icon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("tab_intruder_photos")
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Text(
                                stringResource(R.string.tab_private_photos, privatePhotos.size),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        },
                        icon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("tab_private_photos")
                    )
                }

                // Animated Tab Content
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (fadeIn(androidx.compose.animation.core.tween(220)) +
                            slideInHorizontally(androidx.compose.animation.core.tween(240)) { if (forward) it / 8 else -it / 8 }) togetherWith
                            (fadeOut(androidx.compose.animation.core.tween(160)) +
                                slideOutHorizontally(androidx.compose.animation.core.tween(200)) { if (forward) -it / 8 else it / 8 })
                    },
                    label = "IntruderTabTransition",
                    modifier = Modifier.weight(1f)
                ) { tabIndex ->
                    if (tabIndex == 0) {
                        // Intruder Selfies Grid
                        if (intruderSelfies.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                EmptyIntruderIllustration()
                            }
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 140.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(intruderSelfies, key = { it.id }) { selfie ->
                                    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                                        initialValue = null,
                                        key1 = selfie.photoData
                                    ) {
                                        value = withContext(Dispatchers.IO) {
                                            decodeSampledBase64Bitmap(selfie.photoData, maxDimPx = 480)
                                        }
                                    }

                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { selectedSelfie = selfie }
                                            .testTag("card_selfie_${selfie.id}")
                                    ) {
                                        Column {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(130.dp)
                                                    .background(MaterialTheme.colorScheme.surface)
                                            ) {
                                                val currentBitmap = bitmap
                                                if (currentBitmap != null) {
                                                    Image(
                                                        bitmap = currentBitmap,
                                                        contentDescription = stringResource(R.string.snapshots),
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.BrokenImage,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.outline,
                                                        modifier = Modifier.align(Alignment.Center)
                                                    )
                                                }
                                            }

                                            Column(modifier = Modifier.padding(8.dp)) {
                                                Text(
                                                    text = selfie.attemptedAppName.ifEmpty { stringResource(R.string.app_name) },
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = remember(selfie.timestamp) {
                                                        LocaleDateFormatter.formatShortDateTime(selfie.timestamp)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontSize = 10.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Encrypted Private Photos Gallery Tab
                        PrivatePhotoVaultTab(
                            photos = privatePhotos,
                            isImporting = isImportingPhotos,
                            loadThumbnailBytes = { photoId -> viewModel.loadDecryptedPhotoThumbnail(photoId) },
                            onImportPhotosClick = launchPhotoPicker,
                            onSelectPhoto = { photo -> selectedPrivatePhoto = photo }
                        )
                    }
                }
            }
        }
    }

    // Vault Security Details Dialog
    if (showVaultInfoDialog) {
        AlertDialog(
            onDismissRequest = { showVaultInfoDialog = false },
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(stringResource(R.string.vault_security_details_title), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.vault_security_details_bullet1), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.private_photos_security_bullet), style = MaterialTheme.typography.bodySmall)
                    Text(stringResource(R.string.vault_security_details_bullet2), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { showVaultInfoDialog = false }) { Text(stringResource(R.string.ok)) }
            }
        )
    }

    // Inspect Intruder Selfie Dialog
    selectedSelfie?.let { selfie ->
        AlertDialog(
            onDismissRequest = { selectedSelfie = null },
            title = {
                Text(
                    text = stringResource(R.string.intruder_attempt_app, selfie.attemptedAppName.ifEmpty { stringResource(R.string.app_name) }),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                        initialValue = null,
                        key1 = selfie.photoData
                    ) {
                        value = withContext(Dispatchers.IO) {
                            decodeSampledBase64Bitmap(selfie.photoData, maxDimPx = 960)
                        }
                    }

                    val detailBitmap = bitmap
                    if (detailBitmap != null) {
                        Image(
                            bitmap = detailBitmap,
                            contentDescription = stringResource(R.string.snapshots),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }

                    Text(
                        text = stringResource(
                            R.string.intruder_attempt_at,
                            remember(selfie.timestamp) { LocaleDateFormatter.formatShortDateTime(selfie.timestamp) }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedSelfie = null }) { Text(stringResource(R.string.btn_close)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteIntruderSelfie(selfie.id)
                        selectedSelfie = null
                    }
                ) {
                    Text(stringResource(R.string.btn_delete_snapshot), color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    // Full-Screen Pinch-to-Zoom & Swipe Encrypted Private Photo Lightbox
    selectedPrivatePhoto?.let { initialPhoto ->
        PrivatePhotoLightboxDialog(
            photos = privatePhotos,
            initialPhotoId = initialPhoto.id,
            loadFullBytes = { photoId -> viewModel.loadDecryptedPhotoFull(photoId) },
            onExportPhoto = { activePhoto ->
                pendingExportPhoto = activePhoto
                val suggestedName = if (activePhoto.displayName.endsWith(".jpg", ignoreCase = true) ||
                    activePhoto.displayName.endsWith(".jpeg", ignoreCase = true)
                ) {
                    activePhoto.displayName
                } else {
                    "${activePhoto.displayName}.jpg"
                }
                PermissionManager.recordSettingsOpened()
                exportPhotoLauncher.launch(suggestedName)
            },
            onDeletePhoto = { activePhoto ->
                evictPrivatePhotoThumbnail(activePhoto.id)
                viewModel.deletePrivatePhoto(activePhoto.id) {
                    Toast.makeText(context, context.getString(R.string.private_photos_deleted_toast), Toast.LENGTH_SHORT).show()
                }
                if (privatePhotos.size <= 1) {
                    selectedPrivatePhoto = null
                }
            },
            onDismiss = { selectedPrivatePhoto = null }
        )
    }

    // Clear All Selfies Confirmation
    if (showClearAllSelfiesConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllSelfiesConfirm = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.clear_all_snapshots_title)) },
            text = { Text(stringResource(R.string.clear_all_snapshots_desc)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllIntruders()
                        showClearAllSelfiesConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllSelfiesConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Clear All Private Photos Confirmation
    if (showClearAllPhotosConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllPhotosConfirm = false },
            icon = { Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text(stringResource(R.string.private_photos_clear_all_title)) },
            text = { Text(stringResource(R.string.private_photos_clear_all_desc, privatePhotos.size)) },
            confirmButton = {
                Button(
                    onClick = {
                        clearPrivatePhotoThumbnails()
                        viewModel.clearAllPrivatePhotos()
                        showClearAllPhotosConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearAllPhotosConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private fun decodeSampledBase64Bitmap(
    base64Data: String,
    maxDimPx: Int
): androidx.compose.ui.graphics.ImageBitmap? {
    return try {
        val bytes = Base64.decode(base64Data, Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sampleSize = 1
        val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSide > 0 && maxSide / sampleSize > maxDimPx) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
