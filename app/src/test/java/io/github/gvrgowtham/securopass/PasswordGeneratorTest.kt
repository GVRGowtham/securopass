package io.github.gvrgowtham.securopass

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
    fun classifyStrength_detectsWeakPasswords() {
        assertEquals(PasswordStrength.WEAK, PasswordGenerator.classifyStrength("123456"))
    }
}
