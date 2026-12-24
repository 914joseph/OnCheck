package com.oncheck.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SplitMethod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedExpenseDaoTest {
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
    fun `shared expenses hide deleted rows keep active monthly ones and markDeleted leaves the list`() =
        runBlocking {
            seedFamily()
            val dao = database.sharedExpenseDao()
            dao.insert(shared("live", "Aluguel", Recurrence.ONCE, RecurrenceStatus.ACTIVE))
            dao.insert(shared("month", "Luz", Recurrence.MONTHLY, RecurrenceStatus.ACTIVE))
            dao.insert(shared("paused", "Água", Recurrence.MONTHLY, RecurrenceStatus.PAUSED))
            dao.insert(shared("gone", "Gás", Recurrence.ONCE, RecurrenceStatus.ACTIVE, deletedAt = 4))

            assertEquals(
                setOf("live", "paused", "month"),
                dao
                    .observeByFamily(FAMILY_ID)
                    .first()
                    .map { it.id }
                    .toSet(),
            )
            assertEquals(listOf("month"), dao.findActiveMonthly().map { it.id })

            dao.markDeleted("live", 10)
            assertEquals(
                setOf("paused", "month"),
                dao
                    .observeByFamily(FAMILY_ID)
                    .first()
                    .map { it.id }
                    .toSet(),
            )
        }

    @Test
    fun `cycles find unsettled rows and the competence month`() =
        runBlocking {
            seedFamily()
            database.sharedExpenseDao().insert(shared("exp", "Aluguel", Recurrence.ONCE, RecurrenceStatus.ACTIVE))
            val cycles = database.sharedExpenseCycleDao()
            cycles.insert(cycle("open", "exp", 2026, 11, CycleStatus.OPEN))
            cycles.insert(cycle("paid", "exp", 2026, 10, CycleStatus.PAID))
            cycles.insert(cycle("gone", "exp", 2026, 9, CycleStatus.OPEN, deletedAt = 2))

            assertEquals(listOf("open"), cycles.findUnsettled().map { it.id })
            assertEquals("open", cycles.findByCompetence("exp", 2026, 11)?.id)
            assertNull(cycles.findByCompetence("exp", 2025, 11))
        }

    @Test
    fun `shares payments recorders and note links follow the screen queries`() =
        runBlocking {
            seedFamily()
            database.familyMemberDao().insert(
                FamilyMemberEntity(
                    id = "member-b",
                    familyId = FAMILY_ID,
                    userId = "user-2",
                    role = com.oncheck.app.domain.model.FamilyRole.MEMBER,
                    status = com.oncheck.app.domain.model.MemberStatus.ACTIVE,
                ),
            )
            database.familyMemberDao().insert(
                FamilyMemberEntity(
                    id = "member-a",
                    familyId = FAMILY_ID,
                    userId = "user-1",
                    role = com.oncheck.app.domain.model.FamilyRole.OWNER,
                    status = com.oncheck.app.domain.model.MemberStatus.ACTIVE,
                ),
            )
            database.sharedExpenseDao().insert(shared("exp", "Aluguel", Recurrence.ONCE, RecurrenceStatus.ACTIVE))
            database.sharedExpenseCycleDao().insert(cycle("cycle", "exp", 2026, 12, CycleStatus.OPEN))
            database.expenseDao().insert(
                ExpenseEntity(
                    id = "note",
                    merchantName = "Padaria",
                    amountCents = 100,
                    date = 1L,
                    categoryId = "ALIMENTACAO",
                    notes = null,
                ),
            )

            val shares = database.shareDao()
            database.familyMemberDao().insert(
                FamilyMemberEntity(
                    id = "member-c",
                    familyId = FAMILY_ID,
                    userId = "user-3",
                    role = com.oncheck.app.domain.model.FamilyRole.MEMBER,
                    status = com.oncheck.app.domain.model.MemberStatus.ACTIVE,
                ),
            )
            shares.insert(share("s-b", "cycle", "member-b", ShareStatus.PENDING))
            shares.insert(share("s-a", "cycle", "member-a", ShareStatus.PAID))
            shares.insert(share("s-gone", "cycle", "member-c", ShareStatus.PENDING, deletedAt = 1))
            assertTrue(shares.findPendingByMember("member-a").isEmpty())
            assertEquals(listOf("s-b"), shares.findPendingByMember("member-b").map { it.id })
            assertEquals(listOf("member-a", "member-b"), shares.observeByCycle("cycle").first().map { it.memberId })

            val payments = database.paymentDao()
            payments.insert(payment("p-late", "cycle", "member-a", paidAt = 20))
            payments.insert(payment("p-early", "cycle", "member-b", paidAt = 10))
            payments.insert(payment("p-gone", "cycle", "member-a", paidAt = 5, deletedAt = 1))
            assertEquals(listOf("p-early", "p-late"), payments.observeByCycle("cycle").first().map { it.id })

            val recorders = database.sharedExpenseRecorderDao()
            recorders.insert(recorder("r-live", "exp", "member-a"))
            recorders.insert(recorder("r-gone", "exp", "member-b", deletedAt = 3))
            assertEquals(listOf("r-live"), recorders.observeByExpense("exp").first().map { it.id })

            val links = database.expenseShareLinkDao()
            links.upsert(ExpenseShareLinkEntity("note", "token-a", expiresAt = 10, createdAt = 1))
            links.upsert(ExpenseShareLinkEntity("note", "token-b", expiresAt = 20, createdAt = 2))
            assertEquals("token-b", links.findByExpense("note")?.token)
            links.deleteByExpense("note")
            assertNull(links.findByExpense("note"))
        }

    private suspend fun seedFamily() {
        database.familyDao().insert(
            FamilyEntity(id = FAMILY_ID, name = "Casa", photoPath = null, creatorId = "user-1"),
        )
    }

    private fun shared(
        id: String,
        title: String,
        recurrence: Recurrence,
        status: RecurrenceStatus,
        deletedAt: Long? = null,
    ) = SharedExpenseEntity(
        id = id,
        familyId = FAMILY_ID,
        title = title,
        amountCents = 1_000,
        recurrence = recurrence,
        dueDay = null,
        registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
        recordingPermission = RecordingPermission.ALL_MEMBERS,
        splitMethod = SplitMethod.EQUAL,
        createdBy = "user-1",
        deletedAt = deletedAt,
        recurrenceStatus = status,
    )

    private fun cycle(
        id: String,
        expenseId: String,
        year: Int,
        month: Int,
        status: CycleStatus,
        deletedAt: Long? = null,
    ) = SharedExpenseCycleEntity(
        id = id,
        sharedExpenseId = expenseId,
        competenceYear = year,
        competenceMonth = month,
        dueAt = 1L,
        status = status,
        deletedAt = deletedAt,
    )

    private fun share(
        id: String,
        cycleId: String,
        memberId: String,
        status: ShareStatus,
        deletedAt: Long? = null,
    ) = ShareEntity(
        id = id,
        cycleId = cycleId,
        memberId = memberId,
        amountCents = 500,
        status = status,
        deletedAt = deletedAt,
    )

    private fun payment(
        id: String,
        cycleId: String,
        memberId: String,
        paidAt: Long,
        deletedAt: Long? = null,
    ) = PaymentEntity(
        id = id,
        cycleId = cycleId,
        memberId = memberId,
        amountCents = 500,
        paidAt = paidAt,
        receiptPhotoPath = null,
        deletedAt = deletedAt,
    )

    private fun recorder(
        id: String,
        expenseId: String,
        memberId: String,
        deletedAt: Long? = null,
    ) = SharedExpenseRecorderEntity(
        id = id,
        sharedExpenseId = expenseId,
        memberId = memberId,
        deletedAt = deletedAt,
    )

    private companion object {
        const val FAMILY_ID = "family-1"
    }
}
