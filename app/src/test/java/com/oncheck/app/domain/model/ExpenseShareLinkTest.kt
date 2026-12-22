package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpenseShareLinkTest {
    private val token = "A".repeat(ExpenseShareRules.TOKEN_LENGTH)

    @Test
    fun `https and app links carry only the token`() {
        assertEquals(
            "https://914joseph.github.io/OnCheck/n/?t=$token",
            ExpenseShareLinks.httpsUrl(token),
        )
        assertEquals("oncheck://nota?token=$token", ExpenseShareLinks.appUrl(token))
        assertEquals(ExpenseShareLink.Token(token), ExpenseShareLinks.parse(ExpenseShareLinks.httpsUrl(token)))
        assertEquals(ExpenseShareLink.Token(token), ExpenseShareLinks.parse(ExpenseShareLinks.appUrl(token)))
    }

    @Test
    fun `other hosts are not a share link`() {
        assertEquals(
            ExpenseShareLink.NotShare,
            ExpenseShareLinks.parse("oncheck://convite?code=AB23CD45"),
        )
        assertEquals(
            ExpenseShareLink.NotShare,
            ExpenseShareLinks.parse("oncheck://redefinir-senha?code=abc"),
        )
    }

    @Test
    fun `empty or invalid token is rejected`() {
        assertEquals(ExpenseShareLink.Invalid, ExpenseShareLinks.parse("oncheck://nota"))
        assertEquals(ExpenseShareLink.Invalid, ExpenseShareLinks.parse("oncheck://nota?token="))
        assertEquals(ExpenseShareLink.Invalid, ExpenseShareLinks.parse("oncheck://nota?token=abc def"))
        assertEquals(
            ExpenseShareLink.Invalid,
            ExpenseShareLinks.parse("https://914joseph.github.io/OnCheck/n/?t="),
        )
    }
}
