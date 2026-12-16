package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RecoveryLinkParserTest {
    @Test
    fun `a code in the query is the recovery code`() {
        assertEquals(
            RecoveryLink.Code("abc"),
            RecoveryLinkParser.parse("oncheck://redefinir-senha?code=abc"),
        )
    }

    @Test
    fun `a code in the fragment is the recovery code`() {
        assertEquals(
            RecoveryLink.Code("abc+1"),
            RecoveryLinkParser.parse("oncheck://redefinir-senha#code=abc%2B1"),
        )
    }

    @Test
    fun `an error wins over a code in the query or the fragment`() {
        assertEquals(
            RecoveryLink.Invalid,
            RecoveryLinkParser.parse("oncheck://redefinir-senha?code=abc&error_code=otp_expired"),
        )
        assertEquals(
            RecoveryLink.Invalid,
            RecoveryLinkParser.parse("oncheck://redefinir-senha?code=abc#error=access_denied"),
        )
        assertEquals(
            RecoveryLink.Invalid,
            RecoveryLinkParser.parse("oncheck://redefinir-senha#error_description=expired"),
        )
    }

    @Test
    fun `a link of this app without a code is invalid`() {
        assertEquals(RecoveryLink.Invalid, RecoveryLinkParser.parse("oncheck://redefinir-senha"))
        assertEquals(RecoveryLink.Invalid, RecoveryLinkParser.parse("oncheck://redefinir-senha?code="))
    }

    @Test
    fun `other urls are not a recovery link`() {
        assertEquals(RecoveryLink.NotRecovery, RecoveryLinkParser.parse(null))
        assertEquals(RecoveryLink.NotRecovery, RecoveryLinkParser.parse("  "))
        assertEquals(RecoveryLink.NotRecovery, RecoveryLinkParser.parse("https://example.test?code=abc"))
        assertEquals(RecoveryLink.NotRecovery, RecoveryLinkParser.parse("oncheck://outro?code=abc"))
    }

    @Test
    fun `the redirect url is the deep link the manifest opens`() {
        assertEquals("oncheck://redefinir-senha", RecoveryLinkParser.REDIRECT_URL)
    }
}
