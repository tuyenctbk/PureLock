package com.example.util

import android.text.format.DateFormat as AndroidDateFormat
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Locale-aware date & time formatting utilities that adapt month/day order and
 * conventions across all supported languages, with a safe JVM fallback.
 */
object LocaleDateFormatter {

    fun formatShortDateTime(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        return formatWithSkeleton(timestampMs, "MMMddHHmm", DateFormat.SHORT, DateFormat.SHORT, locale)
    }

    fun formatMediumDateTime(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        return formatWithSkeleton(timestampMs, "MMMddyyyyHHmm", DateFormat.MEDIUM, DateFormat.SHORT, locale)
    }

    fun formatCompactTimeDate(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        return formatWithSkeleton(timestampMs, "HHmmMMMdd", DateFormat.SHORT, DateFormat.SHORT, locale)
    }

    fun formatFullDateTime(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        return formatWithSkeleton(timestampMs, "EEEEMMMddyyyyHHmmss", DateFormat.FULL, DateFormat.MEDIUM, locale)
    }

    private fun formatWithSkeleton(
        timestampMs: Long,
        skeleton: String,
        fallbackDateStyle: Int,
        fallbackTimeStyle: Int,
        locale: Locale
    ): String {
        val date = Date(timestampMs)
        return try {
            val pattern = AndroidDateFormat.getBestDateTimePattern(locale, skeleton)
            if (pattern.isNullOrBlank()) {
                DateFormat.getDateTimeInstance(fallbackDateStyle, fallbackTimeStyle, locale).format(date)
            } else {
                SimpleDateFormat(pattern, locale).format(date)
            }
        } catch (_: Throwable) {
            DateFormat.getDateTimeInstance(fallbackDateStyle, fallbackTimeStyle, locale).format(date)
        }
    }
}
