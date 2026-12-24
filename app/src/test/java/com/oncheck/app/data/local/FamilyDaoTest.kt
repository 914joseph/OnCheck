package com.oncheck.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.InviteStatus
import com.oncheck.app.domain.model.MemberStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FamilyDaoTest {
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `observeByMember keeps active memberships and markDeleted hides the family`() =
        runBlocking {
            val families = database.familyDao()
            val members = database.familyMemberDao()
            families.insert(family("casa", "Casa"))
            families.insert(family("outra", "Outra"))
            families.insert(family("saiu", "Saiu"))
            members.insert(member("m1", "casa", "user-1", MemberStatus.ACTIVE))
            members.insert(member("m2", "outra", "user-1", MemberStatus.LEFT))
            members.insert(member("m3", "saiu", "user-1", MemberStatus.ACTIVE, deletedAt = 5))
            members.insert(member("m4", "casa", "user-2", MemberStatus.ACTIVE))

            assertEquals(listOf("casa"), families.observeByMember("user-1").first().map { it.id })

            families.markDeleted("casa", 20)
            assertTrue(families.observeByMember("user-1").first().isEmpty())
        }

    @Test
    fun `observeByFamily omits deleted members and findActiveByUser keeps only active ones`() =
        runBlocking {
            val families = database.familyDao()
            val members = database.familyMemberDao()
            families.insert(family("casa", "Casa"))
            members.insert(member("live", "casa", "user-1", MemberStatus.ACTIVE))
            members.insert(member("left", "casa", "user-2", MemberStatus.LEFT))
            members.insert(member("gone", "casa", "user-3", MemberStatus.ACTIVE, deletedAt = 9))

            assertEquals(listOf("live", "left"), members.observeByFamily("casa").first().map { it.id })
            assertEquals(listOf("live"), members.findActiveByUser("user-1").map { it.id })
            assertTrue(members.findActiveByUser("user-2").isEmpty())
        }

    @Test
    fun `invites hide deleted rows from observation and active lookup but findByCode still finds them`() =
        runBlocking {
            database.familyDao().insert(family("casa", "Casa"))
            val invites = database.familyInviteDao()
            invites.insert(invite("open", "casa", "ABERTO12", deletedAt = null))
            invites.insert(invite("gone", "casa", "FECHADO1", deletedAt = 3))

            assertEquals(listOf("open"), invites.observeByFamily("casa").first().map { it.id })
            assertEquals("open", invites.findActiveByCode("ABERTO12")?.id)
            assertNull(invites.findActiveByCode("FECHADO1"))
            assertNotNull(invites.findByCode("FECHADO1"))
        }

    private fun family(
        id: String,
        name: String,
    ) = FamilyEntity(id = id, name = name, photoPath = null, creatorId = "user-1")

    private fun member(
        id: String,
        familyId: String,
        userId: String,
        status: MemberStatus,
        deletedAt: Long? = null,
    ) = FamilyMemberEntity(
        id = id,
        familyId = familyId,
        userId = userId,
        role = FamilyRole.MEMBER,
        status = status,
        deletedAt = deletedAt,
    )

    private fun invite(
        id: String,
        familyId: String,
        code: String,
        deletedAt: Long?,
    ) = FamilyInviteEntity(
        id = id,
        familyId = familyId,
        code = code,
        expiresAt = 100,
        createdBy = "user-1",
        status = InviteStatus.PENDING,
        acceptedBy = null,
        deletedAt = deletedAt,
    )
}
