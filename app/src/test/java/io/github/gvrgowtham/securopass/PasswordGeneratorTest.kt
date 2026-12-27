package io.github.gvrgowtham.securopass

import io.github.gvrgowtham.securopass.security.PassphraseGenOptions
import io.github.gvrgowtham.securopass.security.PassphraseSeparator
import io.github.gvrgowtham.securopass.security.PassphraseWordList
import io.github.gvrgowtham.securopass.security.PasswordGenOptions
import io.github.gvrgowtham.securopass.security.PasswordGenerator
import io.github.gvrgowtham.securopass.security.PasswordStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {

    @Test
    fun generate_respectsLengthPoolsAndAmbiguityExclusion() {
        val options = PasswordGenOptions(
            length = 24,
            includeUppercase = true,
            includeLowercase = true,
            includeDigits = true,
            includeSymbols = true,
            excludeAmbiguous = true
        )
        val pw = PasswordGenerator.generate(options)
        assertEquals(24, pw.length)
        assertTrue(pw.any { it.isUpperCase() })
        assertTrue(pw.any { it.isLowerCase() })
        assertTrue(pw.any { it.isDigit() })
        assertTrue(pw.any { !it.isLetterOrDigit() })
        assertFalse(pw.any { it in setOf('0', 'O', 'o', '1', 'l', 'I') })
        assertEquals(PasswordStrength.VERY_STRONG, PasswordGenerator.classifyStrength(pw))
    }

    @Test
    fun classifyStrength_detectsWeakAndRepetitivePasswords() {
        assertEquals(PasswordStrength.WEAK, PasswordGenerator.classifyStrength("123456"))
        assertEquals(PasswordStrength.WEAK, PasswordGenerator.classifyStrength("aaaaaaaaaaaa"))
    }

    @Test
    fun passphraseWordList_isLargeDistinctAndClean() {
        val words = PassphraseWordList.words
        assertTrue("Expected at least 1000 words, got ${words.size}", words.size >= 1000)
        assertEquals(words.size, words.toSet().size)
        assertTrue(words.all { word -> word.length >= 3 && word.all { it in 'a'..'z' } })
    }

    @Test
    fun generatePassphrase_respectsWordCountSeparatorCapitalizationAndNumber() {
        val phrase = PasswordGenerator.generatePassphrase(
            PassphraseGenOptions(
                wordCount = 4,
                separator = PassphraseSeparator.DOT,
                capitalize = true,
                includeNumber = true
            )
        )
        val parts = phrase.split(".")
        assertEquals(5, parts.size)
        val words = parts.take(4)
        val numberPart = parts.last()
        assertTrue(words.all { it.first().isUpperCase() && it.drop(1).all { ch -> ch.isLowerCase() } })
        assertTrue(numberPart.toInt() in 10..99)

        val noNumber = PasswordGenerator.generatePassphrase(
            PassphraseGenOptions(
                wordCount = 5,
                separator = PassphraseSeparator.HYPHEN,
                capitalize = false,
                includeNumber = false
            )
        )
        val plainParts = noNumber.split("-")
        assertEquals(5, plainParts.size)
        assertTrue(plainParts.all { it.all { ch -> ch.isLowerCase() } })
    }
}
