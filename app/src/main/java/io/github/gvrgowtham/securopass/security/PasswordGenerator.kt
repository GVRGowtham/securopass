package io.github.gvrgowtham.securopass.security

import java.security.SecureRandom
import kotlin.math.log2

enum class GeneratorMode(val label: String) {
    RANDOM("Random"),
    PASSPHRASE("Passphrase")
}

enum class PassphraseSeparator(val label: String, val value: String) {
    HYPHEN("-", "-"),
    DOT(".", "."),
    UNDERSCORE("_", "_"),
    SPACE("Space", " ")
}

data class PasswordGenOptions(
    val length: Int = 20,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = false
)

data class PassphraseGenOptions(
    val wordCount: Int = 4,
    val separator: PassphraseSeparator = PassphraseSeparator.HYPHEN,
    val capitalize: Boolean = false,
    val includeNumber: Boolean = true
)

enum class PasswordStrength(val label: String) {
    WEAK("Weak"),
    FAIR("Fair"),
    STRONG("Strong"),
    VERY_STRONG("Very Strong")
}

object PasswordGenerator {
    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}|;:,.<>?"
    private val AMBIGUOUS = setOf('0', 'O', 'o', '1', 'l', 'I')

    private val random = SecureRandom()

    fun generate(options: PasswordGenOptions = PasswordGenOptions()): String {
        val safeLength = options.length.coerceIn(8, 64)
        val pools = mutableListOf<String>()

        fun filterPool(raw: String): String =
            if (options.excludeAmbiguous) raw.filterNot { it in AMBIGUOUS } else raw

        if (options.includeUppercase) pools += filterPool(UPPER)
        if (options.includeLowercase) pools += filterPool(LOWER)
        if (options.includeDigits) pools += filterPool(DIGITS)
        if (options.includeSymbols) pools += filterPool(SYMBOLS)

        if (pools.isEmpty()) {
            pools += filterPool(LOWER)
            pools += filterPool(DIGITS)
        }

        val combined = pools.joinToString("")
        val chars = CharArray(safeLength)

        // Guarantee at least one character from each enabled pool
        pools.forEachIndexed { idx, pool ->
            if (idx < safeLength) {
                chars[idx] = pool[random.nextInt(pool.length)]
            }
        }
        for (i in pools.size until safeLength) {
            chars[i] = combined[random.nextInt(combined.length)]
        }

        // Fisher-Yates shuffle with SecureRandom
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }

        return String(chars)
    }

    /**
     * Generates a Diceware-style memorable passphrase using [SecureRandom] draws from the
     * offline [PassphraseWordList] dictionary.
     */
    fun generatePassphrase(options: PassphraseGenOptions = PassphraseGenOptions()): String {
        val count = options.wordCount.coerceIn(3, 6)
        val dictionary = PassphraseWordList.words
        val parts = MutableList(count) {
            val word = dictionary[random.nextInt(dictionary.size)]
            if (options.capitalize) {
                word.replaceFirstChar { it.uppercaseChar() }
            } else {
                word
            }
        }
        if (options.includeNumber) {
            val suffix = 10 + random.nextInt(90) // 10..99
            parts += suffix.toString()
        }
        return parts.joinToString(options.separator.value)
    }

    fun estimatePassphraseEntropyBits(options: PassphraseGenOptions): Double {
        val count = options.wordCount.coerceIn(3, 6)
        val wordBits = count * log2(PassphraseWordList.words.size.toDouble())
        val numberBits = if (options.includeNumber) log2(90.0) else 0.0
        return wordBits + numberBits
    }

    fun estimateEntropyBits(password: String): Double {
        if (password.isEmpty()) return 0.0
        var alphabetSize = 0
        if (password.any { it.isLowerCase() }) alphabetSize += 26
        if (password.any { it.isUpperCase() }) alphabetSize += 26
        if (password.any { it.isDigit() }) alphabetSize += 10
        if (password.any { !it.isLetterOrDigit() }) alphabetSize += 32
        if (alphabetSize == 0) return 0.0

        val rawBits = password.length * log2(alphabetSize.toDouble())
        // Penalize severely repetitive passwords (e.g. "aaaaaaaaaaaa", "1212121212")
        val uniqueChars = password.toSet().size
        return when {
            uniqueChars <= 2 -> rawBits * 0.25
            uniqueChars <= 4 && password.length >= 8 -> rawBits * 0.45
            else -> rawBits
        }
    }

    fun classifyStrength(password: String): PasswordStrength {
        val bits = estimateEntropyBits(password)
        return when {
            bits < 40.0 -> PasswordStrength.WEAK
            bits < 60.0 -> PasswordStrength.FAIR
            bits < 85.0 -> PasswordStrength.STRONG
            else -> PasswordStrength.VERY_STRONG
        }
    }
}
