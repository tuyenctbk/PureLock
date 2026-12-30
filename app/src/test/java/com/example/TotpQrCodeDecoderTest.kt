package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.service.TotpQrCodeDecoder
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TotpQrCodeDecoderTest {

    private fun generateQrBitmap(payload: String, size: Int = 200, inverted: Boolean = false): Bitmap {
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val fgColor = if (inverted) Color.WHITE else Color.BLACK
        val bgColor = if (inverted) Color.BLACK else Color.WHITE

        for (y in 0 until size) {
            for (x in 0 until size) {
                bitmap.setPixel(x, y, if (matrix.get(x, y)) fgColor else bgColor)
            }
        }
        return bitmap
    }

    @Test
    fun decodeFromBitmap_standardOtpAuthUri_succeedsAndParses() {
        val payload = "otpauth://totp/GitHub:alice@github.com?secret=JBSWY3DPEHPK3PXP&issuer=GitHub"
        val bitmap = generateQrBitmap(payload)

        val decoded = TotpQrCodeDecoder.decodeFromBitmap(bitmap)
        assertNotNull("Decoded QR string must not be null", decoded)
        assertEquals(payload, decoded)

        val result = TotpQrCodeDecoder.parseQrPayload(decoded!!)
        assertTrue(result.isTotp)
        assertEquals("CODE_2FA", result.suggestedCategory)
        assertEquals("GitHub", result.suggestedTitle)
        assertEquals("alice@github.com", result.suggestedAccount)
        assertNotNull(result.totpConfig)
        assertEquals("JBSWY3DPEHPK3PXP", result.totpConfig?.secretBase32)
    }

    @Test
    fun decodeFromBitmap_invertedDarkModeQr_decodesViaFallback() {
        val payload = "otpauth://totp/PureLock?secret=HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ"
        // Generate light-on-dark QR code
        val invertedBitmap = generateQrBitmap(payload, inverted = true)

        val decoded = TotpQrCodeDecoder.decodeFromBitmap(invertedBitmap)
        assertNotNull("Inverted QR code must decode via luminance inversion fallback", decoded)
        assertEquals(payload, decoded)

        val parsed = TotpQrCodeDecoder.parseQrPayload(decoded!!)
        assertTrue(parsed.isTotp)
        assertEquals("CODE_2FA", parsed.suggestedCategory)
        assertEquals("HXDMVJECJJWSRB3HWIZR4IFUGFTMXBOZ", parsed.totpConfig?.secretBase32)
    }

    @Test
    fun parseQrPayload_rawBase32Secret_detectedAs2Fa() {
        val rawBase32 = "JBSWY3DPEHPK3PXP"
        val result = TotpQrCodeDecoder.parseQrPayload(rawBase32)

        assertTrue(result.isTotp)
        assertEquals("CODE_2FA", result.suggestedCategory)
        assertEquals("2FA Authenticator", result.suggestedTitle)
        assertEquals("JBSWY3DPEHPK3PXP", result.suggestedSecret)
        assertNotNull(result.totpConfig)
    }

    @Test
    fun parseQrPayload_plainPassword_detectedAsPasswordCategory() {
        val plainSecret = "SuperStr0ngP@ssw0rd!"
        val result = TotpQrCodeDecoder.parseQrPayload(plainSecret)

        assertFalse(result.isTotp)
        assertEquals("PASSWORD", result.suggestedCategory)
        assertEquals(plainSecret, result.suggestedSecret)
        assertEquals("SuperStr0ngP@ssw0rd!", result.suggestedTitle)
        assertNull(result.totpConfig)
    }

    @Test
    fun rotateYuvLuminance_preservesPixelCountAndRotatesDimensions() {
        val width = 4
        val height = 2
        val data = byteArrayOf(
            1, 2, 3, 4,
            5, 6, 7, 8
        )

        // 90 degrees: width and height swap
        val (rot90, w90, h90) = TotpQrCodeDecoder.rotateYuvLuminance(data, width, height, 90)
        assertEquals(height, w90)
        assertEquals(width, h90)
        assertEquals(8, rot90.size)

        // 180 degrees: dimensions unchanged, array reversed
        val (rot180, w180, h180) = TotpQrCodeDecoder.rotateYuvLuminance(data, width, height, 180)
        assertEquals(width, w180)
        assertEquals(height, h180)
        assertEquals(8.toByte(), rot180[0])
        assertEquals(1.toByte(), rot180[7])

        // 270 degrees: width and height swap
        val (rot270, w270, h270) = TotpQrCodeDecoder.rotateYuvLuminance(data, width, height, 270)
        assertEquals(height, w270)
        assertEquals(width, h270)
        assertEquals(8, rot270.size)

        // 0 degrees: identity
        val (rot0, w0, h0) = TotpQrCodeDecoder.rotateYuvLuminance(data, width, height, 0)
        assertEquals(width, w0)
        assertEquals(height, h0)
        assertArrayEquals(data, rot0)
    }

    @Test
    fun decodeFromBitmap_blankBitmap_returnsNullGracefully() {
        val blank = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        blank.eraseColor(Color.WHITE)
        val result = TotpQrCodeDecoder.decodeFromBitmap(blank)
        assertNull(result)
    }
}
