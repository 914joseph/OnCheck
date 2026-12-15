package com.oncheck.app.domain.validation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountValidationTest {
    @Test
    fun `an empty new e-mail is empty`() {
        assertEquals(
            NewEmailError.EMPTY,
            AccountValidation.validateNewEmail("a@example.test", "   "),
        )
    }

    @Test
    fun `a malformed new e-mail is invalid`() {
        assertEquals(
            NewEmailError.INVALID,
            AccountValidation.validateNewEmail("a@example.test", "sem-arroba"),
        )
    }

    @Test
    fun `the current e-mail in another case or with spaces is still the same`() {
        assertEquals(
            NewEmailError.SAME_AS_CURRENT,
            AccountValidation.validateNewEmail("A@Example.test", "  a@example.TEST "),
        )
    }

    @Test
    fun `a different valid e-mail passes`() {
        assertNull(AccountValidation.validateNewEmail("a@example.test", "b@example.test"))
    }

    @Test
    fun `a weak new password fails the policy`() {
        assertEquals(
            NewPasswordError.POLICY,
            AccountValidation.validateNewPassword("Senha@123", "curta"),
        )
    }

    @Test
    fun `a new password above 72 bytes is too long`() {
        assertEquals(
            NewPasswordError.TOO_LONG,
            AccountValidation.validateNewPassword("Senha@123", "Aa1!" + "x".repeat(69)),
        )
    }

    @Test
    fun `the new password equal to the current one is refused`() {
        assertEquals(
            NewPasswordError.SAME_AS_CURRENT,
            AccountValidation.validateNewPassword("Senha@123", "Senha@123"),
        )
    }

    @Test
    fun `a strong password different from the current one passes`() {
        assertNull(AccountValidation.validateNewPassword("Senha@123", "Outra@Senha1"))
    }
}
