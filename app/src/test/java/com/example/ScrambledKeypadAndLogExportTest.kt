package com.example

import com.example.data.model.SecurityLogEntity
import com.example.service.SecurityLogCsvExporter
import com.example.ui.STANDARD_PIN_KEYPAD_DIGITS
import com.example.ui.buildPinKeypadDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ScrambledKeypadAndLogExportTest {

    @Test
    fun buildPinKeypadDigits_standardMode_returnsPhoneOrder() {
        val digits = buildPinKeypadDigits(scrambled = false, random = Random(42L))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 0), digits)
    }

    @Test
    fun buildPinKeypadDigits_scrambledMode_returnsValidDistinctPermutation() {
        val digitsA = buildPinKeypadDigits(scrambled = true, random = Random(101L))
        val digitsB = buildPinKeypadDigits(scrambled = true, random = Random(202L))

        assertEquals(10, digitsA.size)
        assertEquals((0..9).toSet(), digitsA.toSet())
        assertNotEquals(STANDARD_PIN_KEYPAD_DIGITS, digitsA)

        assertEquals(10, digitsB.size)
        assertEquals((0..9).toSet(), digitsB.toSet())
        assertNotEquals(STANDARD_PIN_KEYPAD_DIGITS, digitsB)
        assertNotEquals(digitsA, digitsB)
    }

    @Test
    fun securityLogCsvExporter_emptyList_writesHeaderOnly() {
        val csv = SecurityLogCsvExporter.exportLogs(emptyList())
        assertEquals("timestamp_iso,timestamp_epoch_ms,action,details\n", csv)
    }

    @Test
    fun securityLogCsvExporter_escapesQuotesNewlinesAndFormulaInjection() {
        assertEquals("\"'=SUM(A1:A2)\"", SecurityLogCsvExporter.escapeCsvCell("=SUM(A1:A2)"))
        assertEquals("\"'+1234\"", SecurityLogCsvExporter.escapeCsvCell("+1234"))
        assertEquals("\"'-cmd\"", SecurityLogCsvExporter.escapeCsvCell("-cmd"))
        assertEquals("\"'@eval\"", SecurityLogCsvExporter.escapeCsvCell("@eval"))
        assertEquals("\"Line 1 \"\"quoted\"\" Line 2\"", SecurityLogCsvExporter.escapeCsvCell("Line 1 \"quoted\"\nLine 2"))
    }

    @Test
    fun securityLogCsvExporter_exportsIsoUtcTimestampAndPreservesRowData() {
        val sampleTime = 1_700_000_000_000L // 2023-11-14T22:13:20Z
        val logs = listOf(
            SecurityLogEntity(
                id = 1,
                timestamp = sampleTime,
                action = "FAILED_PIN",
                details = "Wrong PIN entered, attempt #3 on \"Bank\""
            ),
            SecurityLogEntity(
                id = 2,
                timestamp = sampleTime + 5_000L,
                action = "@INJECT",
                details = "Line1\r\nLine2"
            )
        )

        val csv = SecurityLogCsvExporter.exportLogs(logs)
        val lines = csv.trimEnd('\n').split('\n')

        assertEquals(3, lines.size)
        assertEquals("timestamp_iso,timestamp_epoch_ms,action,details", lines[0])
        assertEquals(
            "\"2023-11-14T22:13:20Z\",1700000000000,\"FAILED_PIN\",\"Wrong PIN entered, attempt #3 on \"\"Bank\"\"\"",
            lines[1]
        )
        assertEquals(
            "\"2023-11-14T22:13:25Z\",1700000005000,\"'@INJECT\",\"Line1 Line2\"",
            lines[2]
        )
    }

    @Test
    fun securityLogCsvExporter_defaultFileName_hasUtcTimestampAndCsvExtension() {
        val name = SecurityLogCsvExporter.defaultFileName(1_700_000_000_000L)
        assertEquals("purelock-security-audit-20231114-221320.csv", name)
        assertTrue(name.endsWith(".csv"))
    }
}
