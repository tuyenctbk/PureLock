package com.example.ui

import android.graphics.BitmapFactory
import android.util.LruCache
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.service.PrivatePhotoEntry
import com.example.util.LocaleDateFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object PrivatePhotoThumbCache {
    private val cache = LruCache<String, ImageBitmap>(48)

    fun get(id: String): ImageBitmap? = synchronized(cache) { cache.get(id) }
    fun put(id: String, bitmap: ImageBitmap) = synchronized(cache) { cache.put(id, bitmap) }
    fun remove(id: String) = synchronized(cache) { cache.remove(id) }
    fun clear() = synchronized(cache) { cache.evictAll() }
}

fun evictPrivatePhotoThumbnail(id: String) {
    PrivatePhotoThumbCache.remove(id)
}

fun clearPrivatePhotoThumbnails() {
    PrivatePhotoThumbCache.clear()
}

@Composable
fun PrivatePhotoVaultTab(
    photos: List<PrivatePhotoEntry>,
    isImporting: Boolean,
    loadThumbnailBytes: suspend (String) -> ByteArray?,
    onImportPhotosClick: () -> Unit,
    onSelectPhoto: (PrivatePhotoEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (photos.isEmpty() && !isImporting) {
            // Crisp Empty State explaining Zero-Permission AES-256-GCM encryption
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.private_photos_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.private_photos_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = onImportPhotosClick,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .testTag("btn_import_first_private_photo")
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.private_photos_import_btn))
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isImporting) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 140.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 76.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(photos, key = { it.id }) { photo ->
                        val cachedThumb = remember(photo.id) { PrivatePhotoThumbCache.get(photo.id) }
                        val loadState by produceState<Pair<ImageBitmap?, Boolean>>(
                            initialValue = cachedThumb to false,
                            key1 = photo.id
                        ) {
                            if (value.first == null) {
                                val decoded = withContext(Dispatchers.IO) {
                                    val bytes = loadThumbnailBytes(photo.id) ?: return@withContext null
                                    decodeSampledBytes(bytes, maxDimPx = 420)
                                }
                                if (decoded != null) {
                                    PrivatePhotoThumbCache.put(photo.id, decoded)
                                    value = decoded to false
                                } else {
                                    value = null to true
                                }
                            }
                        }
                        val currentBitmap = loadState.first
                        val loadFailed = loadState.second

                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectPhoto(photo) }
                                .testTag("card_private_photo_${photo.id}")
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(136.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                ) {
                                    if (currentBitmap != null) {
                                        Image(
                                            bitmap = currentBitmap,
                                            contentDescription = stringResource(R.string.cd_private_photo_preview),
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else if (loadFailed) {
                                        Icon(
                                            imageVector = Icons.Default.BrokenImage,
                                            contentDescription = stringResource(R.string.private_photos_load_failed),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .align(Alignment.Center)
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .align(Alignment.Center)
                                        )
                                    }

                                    // Subtle AES-256 Lock Badge
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .size(13.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = photo.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = remember(photo.addedTimestamp) {
                                            LocaleDateFormatter.formatShortDateTime(photo.addedTimestamp)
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
        }
    }
}

private fun decodeSampledBytes(bytes: ByteArray, maxDimPx: Int): ImageBitmap? {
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
