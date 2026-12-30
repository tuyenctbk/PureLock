package com.example

import com.example.service.GeneratedSecretEntry
import com.example.service.GeneratorHistoryBuffer
import com.example.service.GeneratorMode
import com.example.service.PassphraseConfig
import com.example.service.PasswordGeneratorConfig
import com.example.service.PasswordGeneratorService
import com.example.service.PasswordStrength
import com.example.service.PinGeneratorConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorServiceTest {

    private val service = PasswordGeneratorService()

    @Test
    fun dicewareWordList_hasUniqueLowercaseAlphaWords() {
        val list = PasswordGeneratorService.DICEWARE_WORDLIST
        assertTrue("Expected at least 512 words, got ${list.size}", list.size >= 512)
        assertEquals("Word list must not contain duplicates", list.size, list.toSet().size)
        assertTrue(list.all { word -> word.isNotBlank() && word.all { it in 'a'..'z' } })
    }

    @Test
    fun generatePassphrase_respectsWordCountSeparatorCapitalizeAndNumber() {
        val config = PassphraseConfig(
            wordCount = 5,
            separator = "-",
            capitalizeWords = true,
            appendNumber = true
        )
        val phrase = service.generatePassphrase(config)
        val parts = phrase.split("-")
        assertEquals(6, parts.size) // 5 words + 2-digit number
        assertTrue(parts.take(5).all { it.first().isUpperCase() && it.drop(1).all(Char::isLowerCase) })
        assertTrue(parts.last().all(Char::isDigit) && parts.last().length == 2)

        val entropy = service.calculatePassphraseEntropyBits(config)
        assertTrue("5 words + 2-digit number should exceed 50 bits, got $entropy", entropy >= 50.0)
        assertEquals(PasswordStrength.STRONG, service.calculateStrengthForEntropy(entropy))

        val plainConfig = PassphraseConfig(
            wordCount = 4,
            separator = " ",
            capitalizeWords = false,
            appendNumber = false
        )
        val plainPhrase = service.generatePassphrase(plainConfig)
        val plainParts = plainPhrase.split(" ")
        assertEquals(4, plainParts.size)
        assertTrue(plainParts.all { word -> word.all(Char::isLowerCase) })
    }

    @Test
    fun generatePassword_respectsLengthAndExcludeAmbiguous() {
        val ambiguousChars = setOf('0', 'O', 'o', '1', 'l', 'I', '|')
        val pw = service.generatePassword(
            PasswordGeneratorConfig(
                length = 24,
                includeUppercase = true,
                includeLowercase = true,
                includeNumbers = true,
                includeSymbols = true,
                excludeAmbiguous = true
            )
        )
        assertEquals(24, pw.length)
        assertTrue(pw.none { it in ambiguousChars })
        assertTrue(pw.any(Char::isUpperCase))
        assertTrue(pw.any(Char::isLowerCase))
        assertTrue(pw.any(Char::isDigit))
        assertTrue(pw.any { !it.isLetterOrDigit() })
    }

    @Test
    fun generateConfiguredPin_avoidsSimpleRepeatingAndSequentialDigits() {
        assertTrue(service.isSimplePin("1111"))
        assertTrue(service.isSimplePin("123456"))
        assertTrue(service.isSimplePin("9876"))
        assertTrue(service.isSimplePin("51112"))
        assertFalse(service.isSimplePin("492817"))

        repeat(25) {
            val pin = service.generateConfiguredPin(PinGeneratorConfig(length = 6, avoidSimplePatterns = true))
            assertEquals(6, pin.length)
            assertTrue(pin.all(Char::isDigit))
            assertFalse("Generated simple PIN: $pin", service.isSimplePin(pin))
        }
    }

    @Test
    fun generatorHistoryBuffer_deduplicatesCapsAtMaxAndClearsCleanly() {
        val buffer = GeneratorHistoryBuffer(maxSize = 3)
        buffer.record(GeneratedSecretEntry("first", GeneratorMode.PASSWORD, 80.0, 1L))
        buffer.record(GeneratedSecretEntry("second", GeneratorMode.PASSPHRASE, 55.0, 2L))
        buffer.record(GeneratedSecretEntry("third", GeneratorMode.PIN, 20.0, 3L))
        buffer.record(GeneratedSecretEntry("fourth", GeneratorMode.PASSWORD, 90.0, 4L))

        val snap1 = buffer.snapshot()
        assertEquals(3, snap1.size)
        assertEquals(listOf("fourth", "third", "second"), snap1.map { it.value })

        // Re-recording an existing value promotes it to newest without duplicating
        buffer.record(GeneratedSecretEntry("second", GeneratorMode.PASSPHRASE, 55.0, 5L))
        val snap2 = buffer.snapshot()
        assertEquals(3, snap2.size)
        assertEquals(listOf("second", "fourth", "third"), snap2.map { it.value })

        buffer.clear()
        assertTrue(buffer.snapshot().isEmpty())
    }
}
