package com.example.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.service.PrivatePhotoEntry
import com.example.ui.theme.StatusCoralAlert
import com.example.ui.theme.StatusSuccess
import com.example.util.LocaleDateFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Full-screen immersive encrypted Private Photo viewer supporting:
 * - Horizontal swipe browsing across all encrypted vault photos
 * - Pinch-to-zoom (1x..4x) + smooth bounded pan
 * - Double-tap zoom toggle (1x <-> 2.5x)
 * - Direct SAF Export & Permanent Delete for the currently viewed photo
 */
@Composable
fun PrivatePhotoLightboxDialog(
    photos: List<PrivatePhotoEntry>,
    initialPhotoId: String,
    loadFullBytes: suspend (String) -> ByteArray?,
    onExportPhoto: (PrivatePhotoEntry) -> Unit,
    onDeletePhoto: (PrivatePhotoEntry) -> Unit,
    onDismiss: () -> Unit
) {
    if (photos.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val initialIndex = remember(initialPhotoId, photos) {
        photos.indexOfFirst { it.id == initialPhotoId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { photos.size })
    val activePhoto = photos.getOrNull(pagerState.currentPage) ?: photos.first()

    var currentScale by remember { mutableFloatStateOf(1f) }
    var currentOffset by remember { mutableStateOf(Offset.Zero) }
    var pendingDeletePhoto by remember { mutableStateOf<PrivatePhotoEntry?>(null) }

    // Reset zoom & pan automatically whenever the user swipes to another photo
    LaunchedEffect(pagerState.currentPage) {
        currentScale = 1f
        currentOffset = Offset.Zero
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .systemBarsPadding()
                .testTag("dialog_private_photo_lightbox")
        ) {
            // Swipeable Full-Screen Photo Pager (locks horizontal paging while zoomed in)
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = currentScale <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { pageIndex ->
                val pagePhoto = photos[pageIndex]
                val isCurrentPage = pageIndex == pagerState.currentPage

                val loadState by produceState<Pair<ImageBitmap?, Boolean>>(
                    initialValue = null to false,
                    key1 = pagePhoto.id
                ) {
                    val decoded = withContext(Dispatchers.IO) {
                        val bytes = loadFullBytes(pagePhoto.id) ?: return@withContext null
                        decodeLightboxBitmap(bytes, maxDimPx = 1920)
                    }
                    value = decoded to (decoded == null)
                }
                val fullBitmap = loadState.first
                val loadFailed = loadState.second

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pagePhoto.id, isCurrentPage) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (!isCurrentPage) return@detectTapGestures
                                    if (currentScale > 1.1f) {
                                        currentScale = 1f
                                        currentOffset = Offset.Zero
                                    } else {
                                        currentScale = 2.5f
                                        currentOffset = Offset.Zero
                                    }
                                }
                            )
                        }
                        .pointerInput(pagePhoto.id, isCurrentPage) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    if (!isCurrentPage) continue
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val pointerCount = event.changes.count { it.pressed }
                                    if (pointerCount >= 2 || currentScale > 1.02f) {
                                        val nextScale = (currentScale * zoomChange).coerceIn(1f, 4f)
                                        currentScale = nextScale
                                        if (nextScale <= 1.02f) {
                                            currentOffset = Offset.Zero
                                        } else {
                                            val maxX = (size.width * (nextScale - 1f)) / 2f
                                            val maxY = (size.height * (nextScale - 1f)) / 2f
                                            currentOffset = Offset(
                                                x = (currentOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                                y = (currentOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                        event.changes.forEach { change ->
                                            if (change.pressed) change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (fullBitmap != null) {
                        Image(
                            bitmap = fullBitmap,
                            contentDescription = stringResource(R.string.cd_private_photo_preview),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (isCurrentPage) {
                                        scaleX = currentScale
                                        scaleY = currentScale
                                        translationX = currentOffset.x
                                        translationY = currentOffset.y
                                    }
                                }
                        )
                    } else if (loadFailed) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BrokenImage,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = stringResource(R.string.private_photos_load_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    } else {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            // Top Chrome Bar (Close, Title, Page Counter, Zoom Reset)
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_photo_lightbox")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_close_lightbox),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = activePhoto.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.photo_lightbox_counter_format,
                                pagerState.currentPage + 1,
                                photos.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }

                    if (currentScale > 1.05f) {
                        FilledTonalButton(
                            onClick = {
                                currentScale = 1f
                                currentOffset = Offset.Zero
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("btn_reset_photo_zoom")
                        ) {
                            Icon(Icons.Default.ZoomOutMap, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.photo_lightbox_zoom_reset, currentScale),
                                fontSize = 11.sp
                            )
                        }
                    } else {
                        // Balanced visual spacer matching Close button width
                        Spacer(modifier = Modifier.width(48.dp))
                    }
                }
            }

            // Bottom Metadata & Actions Bar
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        val sizeKb = (activePhoto.encryptedSizeBytes / 1024L).coerceAtLeast(1L)
                        val formattedDate = remember(activePhoto.addedTimestamp) {
                            LocaleDateFormatter.formatMediumDateTime(activePhoto.addedTimestamp)
                        }
                        Text(
                            text = "$formattedDate • ${sizeKb} KB • AES-256-GCM",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }

                    Text(
                        text = stringResource(R.string.photo_lightbox_gesture_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.55f)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 460.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onExportPhoto(activePhoto) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_export_private_photo")
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.private_photos_btn_export), fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { pendingDeletePhoto = activePhoto },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusCoralAlert),
                            border = BorderStroke(1.dp, StatusCoralAlert.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_delete_private_photo")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.private_photos_btn_delete), fontSize = 13.sp)
                        }
                    }
                }
            }
            val photoToConfirmDelete = pendingDeletePhoto
            if (photoToConfirmDelete != null) {
                AlertDialog(
                    onDismissRequest = { pendingDeletePhoto = null },
                    title = { Text(stringResource(R.string.private_photos_delete_confirm_title), fontWeight = FontWeight.Bold) },
                    text = { Text(stringResource(R.string.private_photos_delete_confirm_desc, photoToConfirmDelete.displayName)) },
                    confirmButton = {
                        Button(
                            onClick = {
                                pendingDeletePhoto = null
                                onDeletePhoto(photoToConfirmDelete)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text(stringResource(R.string.private_photos_btn_delete))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { pendingDeletePhoto = null }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                )
            }
        }
    }
}

private fun decodeLightboxBitmap(bytes: ByteArray, maxDimPx: Int): ImageBitmap? {
    return try {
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
