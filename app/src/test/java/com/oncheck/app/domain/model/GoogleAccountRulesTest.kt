package com.oncheck.app.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleAccountRulesTest {
    @Test
    fun `unlinking requires both e-mail and google`() {
        assertTrue(GoogleAccountRules.canUnlink(setOf(AuthProvider.EMAIL, AuthProvider.GOOGLE)))
        assertFalse(GoogleAccountRules.canUnlink(setOf(AuthProvider.GOOGLE)))
        assertFalse(GoogleAccountRules.canUnlink(setOf(AuthProvider.EMAIL)))
        assertFalse(GoogleAccountRules.canUnlink(emptySet()))
    }
}
