package com.oncheck.app.domain.validation

import com.oncheck.app.domain.validation.PasswordRequirement.DIGIT
import com.oncheck.app.domain.validation.PasswordRequirement.LOWERCASE
import com.oncheck.app.domain.validation.PasswordRequirement.MIN_LENGTH
import com.oncheck.app.domain.validation.PasswordRequirement.SYMBOL
import com.oncheck.app.domain.validation.PasswordRequirement.UPPERCASE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordPolicyTest {
    private val all = PasswordRequirement.entries.toSet()

    @Test
    fun `the policy asks for 8 characters and the checklist has five items`() {
        assertEquals(8, PasswordPolicy.MIN_LENGTH)
        assertEquals(
            listOf(MIN_LENGTH, UPPERCASE, LOWERCASE, DIGIT, SYMBOL),
            PasswordRequirement.entries,
        )
    }

    @Test
    fun `an empty password meets nothing`() {
        val check = PasswordPolicy.evaluate("")

        assertEquals(emptySet<PasswordRequirement>(), check.met)
        assertFalse(check.isValid)
        assertFalse(check.tooLong)
        assertEquals(PasswordStrength.NONE, check.strength)
    }

    @Test
    fun `each requirement is detected on its own`() {
        assertEquals(setOf(LOWERCASE), PasswordPolicy.evaluate("abc").met)
        assertEquals(setOf(UPPERCASE), PasswordPolicy.evaluate("ABC").met)
        assertEquals(setOf(DIGIT), PasswordPolicy.evaluate("123").met)
        assertEquals(setOf(SYMBOL), PasswordPolicy.evaluate("!@#").met)
        assertEquals(setOf(MIN_LENGTH, LOWERCASE), PasswordPolicy.evaluate("abcdefgh").met)
    }

    @Test
    fun `a password missing only the length is rejected`() {
        val check = PasswordPolicy.evaluate("Abc1!ef")

        assertEquals(7, "Abc1!ef".length)
        assertEquals(all - MIN_LENGTH, check.met)
        assertFalse(check.isValid)
    }

    @Test
    fun `a password with exactly 8 characters meets the length`() {
        assertTrue(MIN_LENGTH in PasswordPolicy.evaluate("Abcdef1!").met)
        assertFalse(MIN_LENGTH in PasswordPolicy.evaluate("Abcde1!").met)
    }

    @Test
    fun `a password missing only the upper case letter is rejected`() {
        val check = PasswordPolicy.evaluate("abcdef1!")

        assertEquals(all - UPPERCASE, check.met)
        assertFalse(check.isValid)
    }

    @Test
    fun `a password missing only the lower case letter is rejected`() {
        val check = PasswordPolicy.evaluate("ABCDEF1!")

        assertEquals(all - LOWERCASE, check.met)
        assertFalse(check.isValid)
    }

    @Test
    fun `a password missing only the digit is rejected`() {
        val check = PasswordPolicy.evaluate("Abcdefg!")

        assertEquals(all - DIGIT, check.met)
        assertFalse(check.isValid)
    }

    @Test
    fun `a password missing only the symbol is rejected`() {
        val check = PasswordPolicy.evaluate("Abcdefg1")

        assertEquals(all - SYMBOL, check.met)
        assertFalse(check.isValid)
    }

    @Test
    fun `a password missing several requirements lists every one that is met`() {
        assertEquals(setOf(MIN_LENGTH, LOWERCASE, DIGIT), PasswordPolicy.evaluate("abcdefg1").met)
        assertEquals(setOf(UPPERCASE, DIGIT), PasswordPolicy.evaluate("A1").met)
        assertEquals(setOf(LOWERCASE, SYMBOL), PasswordPolicy.evaluate("a!").met)
    }

    @Test
    fun `a password that meets everything is valid`() {
        listOf("Abcdef1!", "Senha@123", "X9\$yz@Abc", "Zz9_zzzz", "Abcdef1!Abcdef1!").forEach {
            val check = PasswordPolicy.evaluate(it)
            assertEquals(it, all, check.met)
            assertTrue(it, check.isValid)
        }
    }

    @Test
    fun `a space is not a symbol`() {
        val check = PasswordPolicy.evaluate("Abcdef1 ")

        assertEquals(all - SYMBOL, check.met)
        assertFalse(check.isValid)
    }

    @Test
    fun `a space inside the password is allowed`() {
        val check = PasswordPolicy.evaluate("Abcde 1!")

        assertTrue(check.isValid)
    }

    @Test
    fun `the password is evaluated as typed without trimming`() {
        val padded = PasswordPolicy.evaluate("  Abcdef1!  ")
        val plain = PasswordPolicy.evaluate("Abcdef1!")

        assertEquals(plain.met, padded.met)
        assertTrue(padded.isValid)
        // Os espaços contam no tamanho: sem eles esta senha não chegaria a 8 caracteres.
        assertTrue(MIN_LENGTH in PasswordPolicy.evaluate("  Ab1!  ").met)
        assertFalse(MIN_LENGTH in PasswordPolicy.evaluate("Ab1!").met)
    }

    @Test
    fun `accented letters count as letters`() {
        val check = PasswordPolicy.evaluate("Ábcdef1!")
        assertTrue(check.isValid)

        assertTrue(UPPERCASE in PasswordPolicy.evaluate("Éa").met)
        assertTrue(LOWERCASE in PasswordPolicy.evaluate("çA").met)
    }

    @Test
    fun `an emoji is a symbol and counts as one character`() {
        val check = PasswordPolicy.evaluate("Abcdef1\uD83D\uDE00")

        assertEquals(all, check.met)
        assertTrue(check.isValid)
        assertEquals(setOf(UPPERCASE, LOWERCASE, DIGIT, SYMBOL), PasswordPolicy.evaluate("Abc1\uD83D\uDE00").met)
    }

    @Test
    fun `an emoji does not make a short password long`() {
        val check = PasswordPolicy.evaluate("\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00")

        assertFalse(MIN_LENGTH in check.met)
    }

    @Test
    fun `the strength follows the number of requirements`() {
        assertEquals(PasswordStrength.NONE, PasswordPolicy.evaluate("").strength)
        assertEquals(PasswordStrength.WEAK, PasswordPolicy.evaluate("abc").strength)
        assertEquals(PasswordStrength.WEAK, PasswordPolicy.evaluate("abcdefgh").strength)
        assertEquals(PasswordStrength.WEAK, PasswordPolicy.evaluate("12345678").strength)
        assertEquals(PasswordStrength.FAIR, PasswordPolicy.evaluate("Abcdefgh").strength)
        assertEquals(PasswordStrength.FAIR, PasswordPolicy.evaluate("Abcdefg1").strength)
        assertEquals(PasswordStrength.FAIR, PasswordPolicy.evaluate("abcdefg1!").strength)
        assertEquals(PasswordStrength.FAIR, PasswordPolicy.evaluate("Ab1!").strength)
        assertEquals(PasswordStrength.GOOD, PasswordPolicy.evaluate("Abcdef1!").strength)
        assertEquals(PasswordStrength.GOOD, PasswordPolicy.evaluate("Abcdef1!Abc").strength)
        assertEquals(PasswordStrength.STRONG, PasswordPolicy.evaluate("Abcdef1!Abcd").strength)
        assertEquals(PasswordStrength.STRONG, PasswordPolicy.evaluate("Abcdef1!Abcdef1!").strength)
    }

    @Test
    fun `a valid password is never weak or fair`() {
        listOf("Abcdef1!", "Zz9_zzzz", "Senha@123", "X9\$yz@Abc", "Abcde 1!").forEach {
            val check = PasswordPolicy.evaluate(it)
            assertTrue(it, check.isValid)
            assertTrue(it, check.strength == PasswordStrength.GOOD || check.strength == PasswordStrength.STRONG)
        }
    }

    @Test
    fun `an invalid password is never good or strong`() {
        listOf("Abcdefg1", "abcdef1!", "ABCDEF1!", "Abcdefg!", "Ab1!", "abcdefghijklmnopqrstuvwxyz").forEach {
            val check = PasswordPolicy.evaluate(it)
            assertFalse(it, check.isValid)
            assertTrue(it, check.strength == PasswordStrength.WEAK || check.strength == PasswordStrength.FAIR)
        }
    }

    @Test
    fun `the limit is 72 bytes`() {
        val atLimit = "Aa1!" + "x".repeat(68)
        val overLimit = atLimit + "x"

        assertEquals(72, atLimit.toByteArray().size)
        assertEquals(all, PasswordPolicy.evaluate(atLimit).met)
        assertFalse(PasswordPolicy.evaluate(atLimit).tooLong)
        assertTrue(PasswordPolicy.evaluate(atLimit).isValid)

        assertTrue(PasswordPolicy.evaluate(overLimit).tooLong)
        assertFalse(PasswordPolicy.evaluate(overLimit).isValid)
        assertEquals(all, PasswordPolicy.evaluate(overLimit).met)
    }

    @Test
    fun `the limit counts bytes and not characters`() {
        // 4 + 34 caracteres acentuados de 2 bytes = 72 bytes; um a mais passa do limite.
        val atLimit = "Aa1!" + "é".repeat(34)
        val overLimit = atLimit + "é"

        assertEquals(72, atLimit.toByteArray().size)
        assertTrue(PasswordPolicy.evaluate(atLimit).isValid)
        assertFalse(PasswordPolicy.evaluate(overLimit).isValid)
        assertTrue(PasswordPolicy.evaluate(overLimit).tooLong)
    }

    @Test
    fun `adding characters never removes a requirement already met`() {
        val steps = listOf("a", "aB", "aB1", "aB1!", "aB1!x", "aB1!xy", "aB1!xyz", "aB1!xyzw")
        var previous = emptySet<PasswordRequirement>()
        steps.forEach {
            val met = PasswordPolicy.evaluate(it).met
            assertTrue(it, met.containsAll(previous))
            previous = met
        }
        assertEquals(all, previous)
    }
}
