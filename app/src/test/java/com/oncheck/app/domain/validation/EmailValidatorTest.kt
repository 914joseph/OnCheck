package com.oncheck.app.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class EmailValidatorTest {
    @Test
    fun `blank e-mail is empty`() {
        listOf("", " ", "   ", "\t", "\n  ").forEach {
            assertEquals("'$it'", EmailError.EMPTY, EmailValidator.validate(it))
        }
    }

    @Test
    fun `well formed e-mails are accepted`() {
        listOf(
            "ana@exemplo.com",
            "ana.silva@exemplo.com.br",
            "a.b+tag@sub.exemplo.com.br",
            "a_b-c@x-y.io",
            "ana'o@exemplo.com",
            "x@a.co",
            "1234@exemplo.org",
            "ana@exemplo.museum",
        ).forEach {
            assertNull(it, EmailValidator.validate(it))
        }
    }

    @Test
    fun `surrounding spaces and upper case are accepted`() {
        assertNull(EmailValidator.validate("  Ana@Exemplo.COM  "))
        assertNull(EmailValidator.validate("ANA@EXEMPLO.COM"))
    }

    @Test
    fun `e-mails without the right shape are invalid`() {
        listOf(
            "ana",
            "ana@",
            "@exemplo.com",
            "@",
            "ana@exemplo",
            "ana@@exemplo.com",
            "a@b@c.com",
            "ana.exemplo.com",
            "ana@exemplo.com@",
        ).forEach {
            assertEquals(it, EmailError.INVALID, EmailValidator.validate(it))
        }
    }

    @Test
    fun `spaces inside the e-mail are invalid`() {
        listOf(
            "ana @exemplo.com",
            "ana@ exemplo.com",
            "ana@exem plo.com",
            "an a@exemplo.com",
            "ana\t@exemplo.com",
            "ana@exemplo.com ana@exemplo.com",
            "ana\u00A0@exemplo.com",
        ).forEach {
            assertEquals("'$it'", EmailError.INVALID, EmailValidator.validate(it))
        }
    }

    @Test
    fun `dots in the local part must separate words`() {
        listOf(".ana@exemplo.com", "ana.@exemplo.com", "a..na@exemplo.com", ".@exemplo.com").forEach {
            assertEquals(it, EmailError.INVALID, EmailValidator.validate(it))
        }
    }

    @Test
    fun `domain labels follow the dns rules`() {
        listOf(
            "ana@-exemplo.com",
            "ana@exemplo-.com",
            "ana@exemplo..com",
            "ana@.exemplo.com",
            "ana@exemplo.com.",
            "ana@exemplo.c",
            "ana@exemplo.123",
            "ana@exem_plo.com",
            "ana@exemplo.c_m",
        ).forEach {
            assertEquals(it, EmailError.INVALID, EmailValidator.validate(it))
        }
    }

    @Test
    fun `emoji and accents are invalid`() {
        listOf(
            "ana😀@exemplo.com",
            "ana@exemplo😀.com",
            "ana@exemplo.com😀",
            "😀@exemplo.com",
            "joão@exemplo.com",
            "ana@exemplo.cóm",
            "ana@exêmplo.com",
        ).forEach {
            assertEquals(it, EmailError.INVALID, EmailValidator.validate(it))
        }
    }

    @Test
    fun `characters outside the allowed set are invalid`() {
        listOf(
            "an(a)@exemplo.com",
            "ana<x>@exemplo.com",
            "ana,x@exemplo.com",
            "ana;x@exemplo.com",
            "ana\"x@exemplo.com",
        ).forEach { assertEquals(it, EmailError.INVALID, EmailValidator.validate(it)) }
    }

    @Test
    fun `length limits are enforced`() {
        val local64 = "a".repeat(64)
        val local65 = "a".repeat(65)
        assertNull(EmailValidator.validate("$local64@exemplo.com"))
        assertEquals(EmailError.INVALID, EmailValidator.validate("$local65@exemplo.com"))

        val label63 = "b".repeat(63)
        val label64 = "b".repeat(64)
        assertNull(EmailValidator.validate("ana@$label63.com"))
        assertEquals(EmailError.INVALID, EmailValidator.validate("ana@$label64.com"))
    }

    @Test
    fun `an e-mail of exactly 254 characters is accepted and 255 is not`() {
        val local = "a".repeat(64)
        val atLimit = "$local@${"d".repeat(63)}.${"d".repeat(63)}.${"d".repeat(57)}.com"
        val overLimit = "$local@${"d".repeat(63)}.${"d".repeat(63)}.${"d".repeat(58)}.com"

        assertEquals(MAX_LENGTH, atLimit.length)
        assertEquals(MAX_LENGTH + 1, overLimit.length)
        assertNull(EmailValidator.validate(atLimit))
        assertEquals(EmailError.INVALID, EmailValidator.validate(overLimit))
    }

    @Test
    fun `normalize trims and lower cases without touching the inside`() {
        assertEquals("ana@exemplo.com", EmailValidator.normalize("  Ana@Exemplo.COM \n"))
        assertEquals("a b@x.com", EmailValidator.normalize(" A B@X.com "))
    }

    @Test
    fun `normalize does not depend on the device language`() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("info@exemplo.com", EmailValidator.normalize("INFO@EXEMPLO.COM"))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun `confirmation matches ignoring case and surrounding spaces`() {
        assertNull(EmailValidator.validateConfirmation("ana@exemplo.com", "ana@exemplo.com"))
        assertNull(EmailValidator.validateConfirmation("Ana@Exemplo.com", "  ana@EXEMPLO.com "))
    }

    @Test
    fun `blank confirmation is empty`() {
        assertEquals(EmailConfirmationError.EMPTY, EmailValidator.validateConfirmation("ana@exemplo.com", ""))
        assertEquals(EmailConfirmationError.EMPTY, EmailValidator.validateConfirmation("ana@exemplo.com", "   "))
        assertEquals(EmailConfirmationError.EMPTY, EmailValidator.validateConfirmation("", ""))
    }

    @Test
    fun `different confirmation is a mismatch`() {
        assertEquals(
            EmailConfirmationError.MISMATCH,
            EmailValidator.validateConfirmation("ana@exemplo.com", "ana@exemplo.com.br"),
        )
        assertEquals(
            EmailConfirmationError.MISMATCH,
            EmailValidator.validateConfirmation("ana@exemplo.com", "anna@exemplo.com"),
        )
        assertEquals(
            EmailConfirmationError.MISMATCH,
            EmailValidator.validateConfirmation("", "ana@exemplo.com"),
        )
    }

    private companion object {
        const val MAX_LENGTH = EmailValidator.MAX_LENGTH
    }
}
