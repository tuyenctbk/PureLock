package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class PrivatePhotoEntry(
    val id: String,
    val displayName: String,
    val addedTimestamp: Long,
    val width: Int,
    val height: Int,
    val encryptedSizeBytes: Long
)

data class PortablePhotoBackupItem(
    val displayName: String,
    val addedTimestamp: Long,
    val width: Int,
    val height: Int,
    val fullBytes: ByteArray,
    val thumbnailBytes: ByteArray
)

/**
 * Encryption backend abstraction allowing AndroidKeyStore hardware-backed AES-256-GCM in production
 * and deterministic in-memory AES-256-GCM during local JVM unit testing.
 */
interface VaultByteCipher {
    fun encrypt(plainBytes: ByteArray): ByteArray?
    fun decrypt(blob: ByteArray): ByteArray?
}

/**
 * Hardware-backed AES-256-GCM cipher delegating to [KeystoreHardwareSecurityManager].
 * Packs output as: MAGIC("PLPH", 4B) | VERSION(1B) | IV_LEN(4B) | IV | CIPHERTEXT.
 */
class KeystoreVaultByteCipher(context: Context) : VaultByteCipher {
    private val keystore = KeystoreHardwareSecurityManager(context.applicationContext)

    override fun encrypt(plainBytes: ByteArray): ByteArray? {
        val (cipherB64, ivB64) = keystore.encryptBytes(plainBytes) ?: return null
        val cipherBytes = Base64.decode(cipherB64, Base64.NO_WRAP)
        val ivBytes = Base64.decode(ivB64, Base64.NO_WRAP)
        return packBlob(ivBytes, cipherBytes)
    }

    override fun decrypt(blob: ByteArray): ByteArray? {
        val (ivBytes, cipherBytes) = unpackBlob(blob) ?: return null
        val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        return keystore.decryptBytes(cipherB64, ivB64)
    }

    companion object {
        private val MAGIC = byteArrayOf('P'.code.toByte(), 'L'.code.toByte(), 'P'.code.toByte(), 'H'.code.toByte())
        private const val FORMAT_VERSION: Byte = 1

        fun packBlob(iv: ByteArray, cipherBytes: ByteArray): ByteArray {
            val buffer = ByteBuffer.allocate(MAGIC.size + 1 + 4 + iv.size + cipherBytes.size)
            buffer.put(MAGIC)
            buffer.put(FORMAT_VERSION)
            buffer.putInt(iv.size)
            buffer.put(iv)
            buffer.put(cipherBytes)
            return buffer.array()
        }

        fun unpackBlob(blob: ByteArray): Pair<ByteArray, ByteArray>? {
            if (blob.size < MAGIC.size + 1 + 4 + 12) return null
            for (i in MAGIC.indices) {
                if (blob[i] != MAGIC[i]) return null
            }
            if (blob[MAGIC.size] != FORMAT_VERSION) return null
            val buffer = ByteBuffer.wrap(blob, MAGIC.size + 1, blob.size - MAGIC.size - 1)
            val ivLen = buffer.int
            if (ivLen !in 12..32 || ivLen > buffer.remaining()) return null
            val iv = ByteArray(ivLen)
            buffer.get(iv)
            val cipherBytes = ByteArray(buffer.remaining())
            buffer.get(cipherBytes)
            return iv to cipherBytes
        }
    }
}

/**
 * Pure JVM AES-256-GCM cipher used for local JVM tests (or fallback if Keystore is unavailable).
 */
class SoftwareAesGcmVaultCipher(
    private val secretKey: SecretKey = generateKey()
) : VaultByteCipher {
    private val secureRandom = SecureRandom()

    override fun encrypt(plainBytes: ByteArray): ByteArray? {
        return try {
            val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plainBytes)
            KeystoreVaultByteCipher.packBlob(iv, encrypted)
        } catch (_: Exception) {
            null
        }
    }

    override fun decrypt(blob: ByteArray): ByteArray? {
        return try {
            val (iv, cipherBytes) = KeystoreVaultByteCipher.unpackBlob(blob) ?: return null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            cipher.doFinal(cipherBytes)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun generateKey(): SecretKey {
            val gen = KeyGenerator.getInstance("AES")
            gen.init(256)
            return gen.generateKey()
        }
    }
}

/**
 * Zero-permission, 100% offline AES-256-GCM Private Photo Vault stored exclusively inside
 * app-private internal storage (invisible to Android Gallery/MediaStore and excluded from cloud backup).
 */
class EncryptedPhotoVaultManager(
    private val vaultDir: File,
    private val cipher: VaultByteCipher
) {
    constructor(context: Context) : this(
        vaultDir = File(context.applicationContext.filesDir, VAULT_DIR_NAME),
        cipher = KeystoreVaultByteCipher(context.applicationContext)
    )

    private val indexFile: File get() = File(vaultDir, INDEX_FILE_NAME)
    private val lock = Any()

    private fun ensureDir() {
        if (!vaultDir.exists()) {
            vaultDir.mkdirs()
        }
        val nomedia = File(vaultDir, ".nomedia")
        if (!nomedia.exists()) {
            try {
                nomedia.createNewFile()
            } catch (_: Exception) {
            }
        }
    }

    private fun fullPhotoFile(id: String): File = File(vaultDir, "img_$id.plph")
    private fun thumbPhotoFile(id: String): File = File(vaultDir, "thm_$id.plph")

    fun listPhotos(): List<PrivatePhotoEntry> = synchronized(lock) {
        readIndexLocked().sortedByDescending { it.addedTimestamp }
    }

    /**
     * Imports an image selected through the zero-permission Android Photo Picker,
     * normalizes/compresses it safely to avoid OOM, encrypts both full image and thumbnail
     * with AES-256-GCM, and saves them in private internal storage.
     */
    fun importFromUri(context: Context, uri: Uri): PrivatePhotoEntry? {
        return try {
            val resolver = context.contentResolver
            val displayName = queryDisplayName(context, uri)
                ?: "Photo_${System.currentTimeMillis()}"

            // Step 1: Decode bounds first to safely sample huge camera photos
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxSide / sampleSize > MAX_FULL_DIM_PX) {
                sampleSize *= 2
            }

            val rawDecoded = resolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: return null

            val decoded = applyExifOrientation(resolver, uri, rawDecoded)
            val actualWidth = decoded.width
            val actualHeight = decoded.height

            val fullJpeg = compressBitmap(decoded, quality = 88)
            val thumbBitmap = createScaledThumbnail(decoded, MAX_THUMB_DIM_PX)
            val thumbJpeg = try {
                compressBitmap(thumbBitmap, quality = 78)
            } finally {
                if (thumbBitmap !== decoded) thumbBitmap.recycle()
                decoded.recycle()
            }

            importEncodedBytes(
                displayName = displayName,
                fullBytes = fullJpeg,
                thumbnailBytes = thumbJpeg,
                width = actualWidth,
                height = actualHeight
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Encrypts and stores raw full + thumbnail image bytes. Cleanly testable on JVM without Android Bitmap.
     */
    fun importEncodedBytes(
        displayName: String,
        fullBytes: ByteArray,
        thumbnailBytes: ByteArray = fullBytes,
        width: Int = 0,
        height: Int = 0,
        addedTimestamp: Long = System.currentTimeMillis()
    ): PrivatePhotoEntry? = synchronized(lock) {
        if (fullBytes.isEmpty()) return@synchronized null
        ensureDir()

        val encryptedFull = cipher.encrypt(fullBytes) ?: return@synchronized null
        val encryptedThumb = cipher.encrypt(thumbnailBytes) ?: return@synchronized null

        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        val fullFile = fullPhotoFile(id)
        val thumbFile = thumbPhotoFile(id)

        return@synchronized try {
            fullFile.writeBytes(encryptedFull)
            thumbFile.writeBytes(encryptedThumb)

            val entry = PrivatePhotoEntry(
                id = id,
                displayName = displayName.ifBlank { "Private Photo" },
                addedTimestamp = addedTimestamp,
                width = width,
                height = height,
                encryptedSizeBytes = encryptedFull.size.toLong()
            )
            val updated = readIndexLocked().toMutableList().apply { add(0, entry) }
            if (!writeIndexLocked(updated)) {
                fullFile.delete()
                thumbFile.delete()
                return@synchronized null
            }
            entry
        } catch (e: Exception) {
            fullFile.delete()
            thumbFile.delete()
            e.printStackTrace()
            null
        }
    }

    fun decryptThumbnailBytes(photoId: String): ByteArray? {
        val file = thumbPhotoFile(photoId)
        if (!file.exists()) return decryptFullImageBytes(photoId)
        return try {
            cipher.decrypt(file.readBytes())
        } catch (_: Exception) {
            null
        }
    }

    fun decryptFullImageBytes(photoId: String): ByteArray? {
        val file = fullPhotoFile(photoId)
        if (!file.exists()) return null
        return try {
            cipher.decrypt(file.readBytes())
        } catch (_: Exception) {
            null
        }
    }

    fun exportPhotoToUri(context: Context, photoId: String, destinationUri: Uri): Boolean {
        val plainBytes = decryptFullImageBytes(photoId) ?: return false
        return try {
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                out.write(plainBytes)
                out.flush()
            } != null
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun deletePhoto(photoId: String): Boolean = synchronized(lock) {
        val fullDeleted = !fullPhotoFile(photoId).exists() || fullPhotoFile(photoId).delete()
        val thumbDeleted = !thumbPhotoFile(photoId).exists() || thumbPhotoFile(photoId).delete()
        val remaining = readIndexLocked().filterNot { it.id == photoId }
        val indexSaved = writeIndexLocked(remaining)
        fullDeleted && thumbDeleted && indexSaved
    }

    fun clearAllPhotos(): Boolean = synchronized(lock) {
        val entries = readIndexLocked()
        entries.forEach { entry ->
            fullPhotoFile(entry.id).delete()
            thumbPhotoFile(entry.id).delete()
        }
        writeIndexLocked(emptyList())
    }

    /**
     * Decrypts stored private photos into portable payloads for embedding inside an
     * AES-256-GCM encrypted .plk backup archive, enforcing safe memory bounds.
     */
    fun exportPortablePhotos(
        maxPhotos: Int = MAX_BACKUP_PHOTOS,
        maxTotalBytes: Long = MAX_BACKUP_TOTAL_BYTES
    ): List<PortablePhotoBackupItem> = synchronized(lock) {
        val entries = readIndexLocked().sortedByDescending { it.addedTimestamp }.take(maxPhotos)
        val result = mutableListOf<PortablePhotoBackupItem>()
        var accumulated = 0L
        for (entry in entries) {
            val full = decryptFullImageBytes(entry.id) ?: continue
            val thumb = decryptThumbnailBytes(entry.id) ?: full
            val itemBytes = full.size.toLong() + thumb.size.toLong()
            if (accumulated + itemBytes > maxTotalBytes) break
            accumulated += itemBytes
            result.add(
                PortablePhotoBackupItem(
                    displayName = entry.displayName,
                    addedTimestamp = entry.addedTimestamp,
                    width = entry.width,
                    height = entry.height,
                    fullBytes = full,
                    thumbnailBytes = thumb
                )
            )
        }
        result
    }

    /**
     * Restores portable photo payloads from a decrypted .plk backup archive,
     * deduplicating by (displayName, addedTimestamp, width, height) and re-encrypting
     * each photo under this device's Keystore cipher.
     */
    fun importPortablePhotos(items: List<PortablePhotoBackupItem>): Int {
        if (items.isEmpty()) return 0
        val existingKeys = listPhotos()
            .map { "${it.displayName}|${it.addedTimestamp}|${it.width}x${it.height}" }
            .toMutableSet()
        var imported = 0
        for (item in items) {
            if (item.fullBytes.isEmpty()) continue
            val key = "${item.displayName}|${item.addedTimestamp}|${item.width}x${item.height}"
            if (!existingKeys.add(key)) continue
            val created = importEncodedBytes(
                displayName = item.displayName,
                fullBytes = item.fullBytes,
                thumbnailBytes = if (item.thumbnailBytes.isNotEmpty()) item.thumbnailBytes else item.fullBytes,
                width = item.width,
                height = item.height,
                addedTimestamp = item.addedTimestamp
            )
            if (created != null) imported++
        }
        return imported
    }

    private fun readIndexLocked(): List<PrivatePhotoEntry> {
        if (!indexFile.exists()) return emptyList()
        return try {
            val decrypted = cipher.decrypt(indexFile.readBytes()) ?: return emptyList()
            DataInputStream(ByteArrayInputStream(decrypted)).use { input ->
                val version = input.readInt()
                if (version != INDEX_FORMAT_VERSION) return emptyList()
                val count = input.readInt().coerceIn(0, MAX_INDEX_ENTRIES)
                buildList(count) {
                    repeat(count) {
                        val id = input.readUTF()
                        val displayName = input.readUTF()
                        val addedTimestamp = input.readLong()
                        val width = input.readInt()
                        val height = input.readInt()
                        val encryptedSizeBytes = input.readLong()
                        if (id.isNotBlank() && fullPhotoFile(id).exists()) {
                            add(
                                PrivatePhotoEntry(
                                    id = id,
                                    displayName = displayName.ifBlank { "Private Photo" },
                                    addedTimestamp = addedTimestamp,
                                    width = width,
                                    height = height,
                                    encryptedSizeBytes = encryptedSizeBytes.takeIf { it > 0L }
                                        ?: fullPhotoFile(id).length()
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeIndexLocked(entries: List<PrivatePhotoEntry>): Boolean {
        ensureDir()
        val raw = ByteArrayOutputStream().use { baos ->
            DataOutputStream(baos).use { out ->
                out.writeInt(INDEX_FORMAT_VERSION)
                out.writeInt(entries.size)
                entries.forEach { entry ->
                    out.writeUTF(entry.id)
                    out.writeUTF(entry.displayName.take(256))
                    out.writeLong(entry.addedTimestamp)
                    out.writeInt(entry.width)
                    out.writeInt(entry.height)
                    out.writeLong(entry.encryptedSizeBytes)
                }
                out.flush()
            }
            baos.toByteArray()
        }
        val encrypted = cipher.encrypt(raw) ?: return false
        return try {
            val tmp = File(vaultDir, "$INDEX_FILE_NAME.tmp")
            tmp.writeBytes(encrypted)
            if (!tmp.renameTo(indexFile)) {
                indexFile.writeBytes(encrypted)
                tmp.delete()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun applyExifOrientation(
        resolver: android.content.ContentResolver,
        uri: Uri,
        source: Bitmap
    ): Bitmap {
        return try {
            val orientation = resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                else -> return source
            }
            val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (rotated !== source) source.recycle()
            rotated
        } catch (_: Exception) {
            source
        }
    }

    private fun compressBitmap(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    private fun createScaledThumbnail(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val targetW = (w * scale).toInt().coerceAtLeast(1)
        val targetH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val VAULT_DIR_NAME = "private_photo_vault"
        private const val INDEX_FILE_NAME = "vault_index.plph"
        private const val INDEX_FORMAT_VERSION = 1
        private const val MAX_INDEX_ENTRIES = 10_000
        private const val MAX_FULL_DIM_PX = 2048
        private const val MAX_THUMB_DIM_PX = 420
        private const val MAX_BACKUP_PHOTOS = 40
        private const val MAX_BACKUP_TOTAL_BYTES = 20L * 1024L * 1024L
    }
}
