package com.example.service

import com.example.data.model.SecurityLogEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure-Kotlin, offline-only exporter for PureLock security audit logs.
 * Produces RFC 4180 CSV with UTC ISO-8601 timestamps and spreadsheet formula-injection protection.
 */
object SecurityLogCsvExporter {

    private const val CSV_HEADER = "timestamp_iso,timestamp_epoch_ms,action,details"
    private val FORMULA_PREFIXES = charArrayOf('=', '+', '-', '@', '\t', '\r')

    fun defaultFileName(nowMs: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return "purelock-security-audit-${formatter.format(Date(nowMs))}.csv"
    }

    fun formatIsoTimestampUtc(epochMs: Long): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(epochMs))
    }

    fun escapeCsvCell(raw: String): String {
        val normalized = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        val safe = if (normalized.isNotEmpty() && normalized[0] in FORMULA_PREFIXES) {
            "'$normalized"
        } else {
            normalized
        }
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportLogs(logs: List<SecurityLogEntity>): String {
        val sb = StringBuilder(CSV_HEADER.length + 1 + logs.size * 96)
        sb.append(CSV_HEADER).append('\n')
        for (log in logs) {
            sb.append(escapeCsvCell(formatIsoTimestampUtc(log.timestamp)))
                .append(',')
                .append(log.timestamp)
                .append(',')
                .append(escapeCsvCell(log.action))
                .append(',')
                .append(escapeCsvCell(log.details))
                .append('\n')
        }
        return sb.toString()
    }
}
