package com.oncheck.app.testing

import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.MemberStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class FakeFamilyRepositoryTest {
    @Test
    fun `fake creates a family and the owner without a database`() =
        runBlocking {
            val repository = FakeFamilyRepository()

            val family = repository.createFamily("  Casa  ", creatorUserId = "user-1")

            assertEquals("Casa", family.name)
            val owner = repository.observeMembers(family.id).first().single()
            assertEquals(FamilyRole.OWNER, owner.role)
            assertEquals(MemberStatus.ACTIVE, owner.status)
            assertEquals("user-1", owner.userId)
            assertEquals(listOf(family.id), repository.observeFamilies("user-1").first().map { it.id })
        }
}
