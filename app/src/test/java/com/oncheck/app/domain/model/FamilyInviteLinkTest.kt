package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class FamilyInviteLinkTest {
    @Test
    fun `the share link is the deep link the manifest opens`() {
        assertEquals("oncheck://convite?code=AB23CD45", FamilyInviteLinks.url("AB23CD45"))
        assertEquals(
            FamilyInviteLink.Code("AB23CD45"),
            FamilyInviteLinks.parse("oncheck://convite?code=AB23CD45"),
        )
        assertEquals(
            FamilyInviteLink.Code("AB23CD45"),
            FamilyInviteLinks.parse("ONCHECK://Convite?code=%41B23CD45"),
        )
    }

    @Test
    fun `a password link and a broken code are not an open invite`() {
        assertEquals(
            FamilyInviteLink.NotInvite,
            FamilyInviteLinks.parse("oncheck://redefinir-senha?code=AB23CD45"),
        )
        assertEquals(FamilyInviteLink.NotInvite, FamilyInviteLinks.parse("https://oncheck.app/convite?code=AB23"))
        assertEquals(FamilyInviteLink.Invalid, FamilyInviteLinks.parse("oncheck://convite"))
        assertEquals(FamilyInviteLink.Invalid, FamilyInviteLinks.parse("oncheck://convite?code="))
        assertEquals(FamilyInviteLink.Invalid, FamilyInviteLinks.parse("oncheck://convite?code=casa-12"))
    }
}
