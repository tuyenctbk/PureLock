package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.Base64
import com.example.R
import com.example.service.BiometricPromptManager
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Locale
import java.util.Random

internal val STANDARD_PIN_KEYPAD_DIGITS: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0)

/**
 * Returns the 10 PIN keypad digits ordered either as the standard phone layout (1..9, 0)
 * or as a randomized permutation to reduce shoulder surfing and smudge-pattern deduction.
 * When [scrambled] is true, guarantees the output differs from [STANDARD_PIN_KEYPAD_DIGITS].
 */
internal fun buildPinKeypadDigits(
    scrambled: Boolean,
    random: Random = SecureRandom()
): List<Int> {
    if (!scrambled) return STANDARD_PIN_KEYPAD_DIGITS
    val digits = STANDARD_PIN_KEYPAD_DIGITS.toMutableList()
    // Fisher-Yates shuffle; retry if it happens to reproduce the standard phone layout
    var attempts = 0
    do {
        for (i in digits.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = digits[i]
            digits[i] = digits[j]
            digits[j] = tmp
        }
        attempts++
    } while (digits == STANDARD_PIN_KEYPAD_DIGITS && attempts < 8)
    return digits.toList()
}

/**
 * Progressive brute-force cooldown (seconds) after consecutive failed unlock attempts.
 */
internal fun computeLockoutCooldownSeconds(failedAttempts: Int): Int = when {
    failedAttempts >= 10 -> 60
    failedAttempts >= 8 -> 30
    failedAttempts >= 5 -> 15
    else -> 0
}

/**
 * Returns the intermediate node (1..9) when a 3x3 pattern segment passes collinearly through it,
 * matching standard Android pattern lock behavior (e.g., 1->3 passes through 2, 1->9 passes through 5).
 */
internal fun findCollinearMidpoint(from: Int, to: Int): Int? {
    if (from !in 1..9 || to !in 1..9 || from == to) return null
    val r1 = (from - 1) / 3
    val c1 = (from - 1) % 3
    val r2 = (to - 1) / 3
    val c2 = (to - 1) % 3
    val dr = r2 - r1
    val dc = c2 - c1
    return if (dr % 2 == 0 && dc % 2 == 0) {
        val midR = (r1 + r2) / 2
        val midC = (c1 + c2) / 2
        midR * 3 + midC + 1
    } else {
        null
    }
}

/**
 * Appends [node] to [currentNodes] while automatically inserting any unvisited collinear midpoint
 * so Onboarding, Settings, and LockOverlay evaluate 3x3 patterns identically.
 */
internal fun appendPatternNodeWithMidpoint(currentNodes: List<Int>, node: Int): List<Int> {
    if (node !in 1..9 || node in currentNodes) return currentNodes
    val prev = currentNodes.lastOrNull()
    val mid = if (prev != null) findCollinearMidpoint(prev, node) else null
    return buildList(currentNodes.size + 2) {
        addAll(currentNodes)
        if (mid != null && mid !in currentNodes) add(mid)
        add(node)
    }
}

internal fun evaluateCalculatorExpression(expr: String): String {
    return try {
        val sanitized = expr.replace("×", "*").replace("÷", "/").replace(" ", "")
        if (sanitized.isEmpty()) return "0"

        // Tokenize numbers (including leading unary minus) and binary operators (+, -, *, /, %)
        val tokens = mutableListOf<String>()
        val numBuf = StringBuilder()
        for (idx in sanitized.indices) {
            val ch = sanitized[idx]
            val isUnaryMinus = ch == '-' && (idx == 0 || sanitized[idx - 1] in listOf('+', '-', '*', '/', '%'))
            if (ch.isDigit() || ch == '.' || isUnaryMinus) {
                numBuf.append(ch)
            } else if (ch in listOf('+', '-', '*', '/', '%')) {
                if (numBuf.isNotEmpty()) {
                    tokens.add(numBuf.toString())
                    numBuf.clear()
                }
                tokens.add(ch.toString())
            }
        }
        if (numBuf.isNotEmpty()) tokens.add(numBuf.toString())

        if (tokens.isEmpty()) return "0"
        // Handle trailing single percent like "50%" -> 0.5
        if (tokens.size == 2 && tokens[1] == "%") {
            val v = tokens[0].toDoubleOrNull() ?: return "0"
            val pct = v / 100.0
            return if (pct % 1.0 == 0.0) {
                pct.toLong().toString()
            } else {
                String.format(Locale.US, "%.4f", pct).trimEnd('0').trimEnd('.')
            }
        }

        if (tokens.size >= 3) {
            var res = tokens[0].toDoubleOrNull() ?: return "0"
            var i = 1
            while (i < tokens.size - 1) {
                val op = tokens[i]
                val nextVal = tokens[i + 1].toDoubleOrNull() ?: return "0"
                when (op) {
                    "+" -> res += nextVal
                    "-" -> res -= nextVal
                    "*" -> res *= nextVal
                    "/" -> if (nextVal != 0.0) res /= nextVal else return "Error"
                    "%" -> if (nextVal != 0.0) res %= nextVal else return "Error"
                }
                i += 2
            }
            if (!res.isFinite()) return "Error"
            if (res % 1.0 == 0.0) res.toLong().toString() else String.format(Locale.US, "%.2f", res)
        } else {
            val single = tokens[0].toDoubleOrNull()
            if (single != null) {
                if (single % 1.0 == 0.0) single.toLong().toString() else single.toString()
            } else {
                "0"
            }
        }
    } catch (_: Exception) {
        "0"
    }
}

internal fun createIntruderSnapshotBitmap(context: Context, appName: String): String {
    val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.DKGRAY)

    val paint = Paint().apply {
        color = Color.RED
        textSize = 18f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText(context.getString(R.string.intruder_capture_badge), 120f, 100f, paint)

    paint.color = Color.WHITE
    paint.textSize = 14f
    canvas.drawText(context.getString(R.string.intruder_capture_app_format, appName), 120f, 140f, paint)

    val outputStream = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 80, outputStream)
    val byteArray = outputStream.toByteArray()
    return Base64.encodeToString(byteArray, Base64.DEFAULT)
}

fun launchBiometricPrompt(
    context: Context,
    title: String = context.getString(R.string.biometric_prompt_title),
    subtitle: String = context.getString(R.string.lock_biometric_subtitle),
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit = {}
) {
    val manager = BiometricPromptManager(context)
    manager.authenticate(
        context = context,
        title = title,
        subtitle = subtitle,
        negativeButtonText = context.getString(R.string.biometric_prompt_negative_btn),
        onSuccess = onSuccess,
        onError = onError,
        onDismiss = onDismiss
    )
}

fun drawableToBitmap(drawable: Drawable, maxSizePx: Int = 192): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        val src = drawable.bitmap
        if (src.width <= maxSizePx && src.height <= maxSizePx) return src
        return Bitmap.createScaledBitmap(src, maxSizePx, maxSizePx, true)
    }
    val rawW = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 96
    val rawH = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 96
    val width = rawW.coerceAtMost(maxSizePx)
    val height = rawH.coerceAtMost(maxSizePx)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}
