package com.example.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.InputStream
import java.nio.ByteBuffer

data class ScannedQrResult(
    val rawPayload: String,
    val totpConfig: TotpConfig?,
    val isTotp: Boolean,
    val suggestedTitle: String,
    val suggestedAccount: String,
    val suggestedSecret: String,
    val suggestedCategory: String
)

/**
 * 100% offline, privacy-first QR code decoder engine utilizing ZXing core.
 * Supports decoding CameraX ImageAnalysis frames, imported Gallery Bitmaps/URIs,
 * and automated parsing of RFC 6238 otpauth:// provisioning URIs.
 */
object TotpQrCodeDecoder {

    private val readerHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to java.lang.Boolean.TRUE,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    /**
     * Decodes a QR code payload from an in-memory Android [Bitmap].
     * Tries standard binarization followed by luminance inversion fallback for dark-mode QR codes.
     */
    fun decodeFromBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val reader = MultiFormatReader().apply { setHints(readerHints) }

        return try {
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            reader.decodeWithState(binaryBitmap).text
        } catch (_: Exception) {
            // Fallback: Invert luminance for light-on-dark QR codes
            try {
                val inverted = BinaryBitmap(HybridBinarizer(source.invert()))
                reader.decodeWithState(inverted).text
            } catch (_: Exception) {
                null
            }
        } finally {
            reader.reset()
        }
    }

    /**
     * Decodes a QR code from a gallery image [Uri] with memory-safe downsampling.
     */
    fun decodeFromUri(context: Context, uri: Uri): String? {
        return try {
            // Step 1: Read bounds to check dimensions
            var options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openInputStream(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null

            if (options.outWidth <= 0 || options.outHeight <= 0) return null

            val maxDimension = maxOf(options.outWidth, options.outHeight)
            var sampleSize = 1
            if (maxDimension > 1600) {
                sampleSize = 2
                while (maxDimension / sampleSize > 1600) {
                    sampleSize *= 2
                }
            }

            // Step 2: Decode bitmap with computed sample size
            options = BitmapFactory.Options().apply {
                inJustDecodeBounds = false
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            val bitmap = openInputStream(context, uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null

            try {
                decodeFromBitmap(bitmap)
            } finally {
                bitmap.recycle()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun openInputStream(context: Context, uri: Uri): InputStream? {
        return context.contentResolver.openInputStream(uri)
    }

    /**
     * Decodes a CameraX [ImageProxy] frame by extracting the Y-plane (luminance) and
     * applying the appropriate hardware rotation.
     */
    fun decodeImageProxy(imageProxy: ImageProxy): String? {
        val plane = imageProxy.planes[0]
        val buffer: ByteBuffer = plane.buffer
        buffer.rewind()
        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        // Extract tightly-packed Y luminance bytes
        val data = if (rowStride == width && pixelStride == 1) {
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)
            bytes
        } else {
            val bytes = ByteArray(width * height)
            val rowBytes = ByteArray(rowStride)
            for (y in 0 until height) {
                buffer.position(y * rowStride)
                buffer.get(rowBytes, 0, minOf(rowStride, buffer.remaining()))
                for (x in 0 until width) {
                    bytes[y * width + x] = rowBytes[x * pixelStride]
                }
            }
            bytes
        }

        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        val (rotatedData, finalWidth, finalHeight) = rotateYuvLuminance(data, width, height, rotationDegrees)

        val source = PlanarYUVLuminanceSource(
            rotatedData,
            finalWidth,
            finalHeight,
            0,
            0,
            finalWidth,
            finalHeight,
            false
        )
        val qrReader = QRCodeReader()
        return try {
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            qrReader.decode(binaryBitmap, readerHints).text
        } catch (_: Exception) {
            // Fallback: Invert luminance for light-on-dark QR codes in live preview
            try {
                val inverted = BinaryBitmap(HybridBinarizer(source.invert()))
                qrReader.decode(inverted, readerHints).text
            } catch (_: Exception) {
                null
            }
        } finally {
            qrReader.reset()
        }
    }

    /**
     * Rotates grayscale Y-plane byte array by the given rotation degrees (0, 90, 180, 270).
     */
    internal fun rotateYuvLuminance(
        data: ByteArray,
        width: Int,
        height: Int,
        rotationDegrees: Int
    ): Triple<ByteArray, Int, Int> {
        return when (rotationDegrees) {
            90 -> {
                val rotated = ByteArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        rotated[x * height + (height - y - 1)] = data[y * width + x]
                    }
                }
                Triple(rotated, height, width)
            }
            180 -> {
                val rotated = ByteArray(width * height)
                val total = width * height
                for (i in 0 until total) {
                    rotated[total - 1 - i] = data[i]
                }
                Triple(rotated, width, height)
            }
            270 -> {
                val rotated = ByteArray(width * height)
                for (y in 0 until height) {
                    for (x in 0 until width) {
                        rotated[(width - x - 1) * height + y] = data[y * width + x]
                    }
                }
                Triple(rotated, height, width)
            }
            else -> Triple(data, width, height)
        }
    }

    /**
     * Parses any scanned raw QR string into a structured [ScannedQrResult].
     * Detects standard `otpauth://totp/...` or `otpauth://hotp/...` URIs, raw Base32 keys,
     * or general secret passwords.
     */
    fun parseQrPayload(rawPayload: String): ScannedQrResult {
        val trimmed = rawPayload.trim()

        // Case 1: Standard otpauth:// URI
        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            val config = TotpAuthenticatorService.parseOtpAuthUri(trimmed)
            if (config != null) {
                return ScannedQrResult(
                    rawPayload = trimmed,
                    totpConfig = config,
                    isTotp = true,
                    suggestedTitle = config.issuer.ifBlank { "2FA Account" },
                    suggestedAccount = config.accountName,
                    suggestedSecret = trimmed,
                    suggestedCategory = "CODE_2FA"
                )
            }
        }

        // Case 2: Raw Base32 Secret Key (e.g., JBSWY3DPEHPK3PXP)
        val directTotp = TotpAuthenticatorService.parse(trimmed)
        if (directTotp != null) {
            return ScannedQrResult(
                rawPayload = trimmed,
                totpConfig = directTotp,
                isTotp = true,
                suggestedTitle = "2FA Authenticator",
                suggestedAccount = "",
                suggestedSecret = directTotp.secretBase32,
                suggestedCategory = "CODE_2FA"
            )
        }

        // Case 3: Generic secret/password/text QR
        val firstLine = trimmed.lines().firstOrNull().orEmpty()
        val title = if (firstLine.length in 1..40 && !firstLine.contains(" ")) {
            firstLine
        } else {
            "Scanned Secret"
        }

        return ScannedQrResult(
            rawPayload = trimmed,
            totpConfig = null,
            isTotp = false,
            suggestedTitle = title,
            suggestedAccount = "",
            suggestedSecret = trimmed,
            suggestedCategory = "PASSWORD"
        )
    }
}
