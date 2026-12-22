package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.SharedExpenseEntity
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RecurrenceRules
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.testing.FakeSessionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class SharedExpenseRecurrenceTest {
    private lateinit var database: AppDatabase
    private lateinit var families: FamilyRepositoryImpl
    private lateinit var expenses: SharedExpenseRepositoryImpl

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        families = FamilyRepositoryImpl(database, database.familyDao(), database.familyMemberDao())
        expenses =
            SharedExpenseRepositoryImpl(
                database,
                database.sharedExpenseDao(),
                database.sharedExpenseCycleDao(),
                database.shareDao(),
                database.paymentDao(),
                database.familyMemberDao(),
                database.familyDao(),
                database.sharedExpenseRecorderDao(),
                NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager()),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `upcoming cycle is created once and a missed month is not backfilled`() =
        runBlocking {
            val familyId = familyWithMember()
            val expense = monthly(familyId)
            expenses.saveExpense(expense, now = at(2026, 3, 1))

            val created = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 11))
            val again = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 11))
            val cycles = expenses.observeCycles(expense.id).first()

            assertEquals(1, created.created)
            assertNull(created.errorMessage)
            assertEquals(0, again.created)
            assertEquals(listOf(4), cycles.map { it.competenceMonth })
            assertEquals(2026, cycles.single().competenceYear)
        }

    @Test
    fun `the next month keeps the previous cycle and copies pending shares`() =
        runBlocking {
            val familyId = familyWithMember()
            val payer = member(familyId, "user-2")
            val expense = monthly(familyId)
            val march =
                SharedExpenseCycle(
                    sharedExpenseId = expense.id,
                    competenceYear = 2026,
                    competenceMonth = 3,
                    dueAt = RecurrenceRules.dueAtMillis(2026, 3, 10),
                )
            expenses.saveExpenseWithCycle(expense, march, "user-1", now = at(2026, 3, 1))
            expenses.replaceShares(
                march.id,
                listOf(Share(cycleId = march.id, memberId = payer.id, amountCents = 1_000)),
                now = at(2026, 3, 1),
            )

            expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 11))
            val cycles = expenses.observeCycles(expense.id).first().sortedBy { it.competenceMonth }
            val aprilShares = expenses.observeShares(cycles.last().id).first()

            assertEquals(listOf(3, 4), cycles.map { it.competenceMonth })
            assertEquals(ShareStatus.PENDING, aprilShares.single().status)
            assertEquals(payer.id, aprilShares.single().memberId)
            assertEquals(1_000L, aprilShares.single().amountCents)
        }

    @Test
    fun `pause keeps cycles and resume creates the next one`() =
        runBlocking {
            val familyId = familyWithMember()
            val expense = monthly(familyId)
            expenses.saveExpense(expense, now = at(2026, 3, 1))
            expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 5))
            expenses.updateRecurrenceStatus(expense.id, "user-1", RecurrenceStatus.PAUSED, now = at(2026, 3, 5))

            val paused = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 11))
            assertEquals(0, paused.created)
            assertEquals(1, expenses.observeCycles(expense.id).first().size)

            expenses.updateRecurrenceStatus(expense.id, "user-1", RecurrenceStatus.ACTIVE, now = at(2026, 3, 11))
            val resumed = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 11))
            assertEquals(1, resumed.created)
            assertEquals(listOf(3, 4), expenses.observeCycles(expense.id).first().map { it.competenceMonth })
        }

    @Test
    fun `ending keeps history and refuses to resume`() =
        runBlocking {
            val familyId = familyWithMember()
            val expense = monthly(familyId)
            expenses.saveExpense(expense, now = at(2026, 3, 1))
            expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 5))
            expenses.updateRecurrenceStatus(expense.id, "user-1", RecurrenceStatus.ENDED, now = at(2026, 3, 11))

            val generated = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 4, 11))
            assertEquals(0, generated.created)
            assertEquals(1, expenses.observeCycles(expense.id).first().size)
            val error =
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking {
                        expenses.updateRecurrenceStatus(
                            expense.id,
                            "user-1",
                            RecurrenceStatus.ACTIVE,
                            now = at(2026, 4, 11),
                        )
                    }
                }
            assertEquals("Recorrência encerrada não volta.", error.message)
        }

    @Test
    fun `only the creator changes permission and an outsider cannot record`() =
        runBlocking {
            val familyId = familyWithMember()
            val creator = member(familyId, "user-1")
            val other = member(familyId, "user-2")
            val expense =
                monthly(familyId).copy(recordingPermission = RecordingPermission.CREATOR_ONLY)
            val cycle =
                SharedExpenseCycle(
                    sharedExpenseId = expense.id,
                    competenceYear = 2026,
                    competenceMonth = 3,
                    dueAt = RecurrenceRules.dueAtMillis(2026, 3, 10),
                )
            expenses.saveExpenseWithCycle(expense, cycle, "user-1", now = at(2026, 3, 1))
            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = creator.id, amountCents = 500),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 500),
                ),
                now = at(2026, 3, 1),
            )

            val denied =
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking {
                        expenses.recordOnePaysForAllPayment(
                            cycleId = cycle.id,
                            actorUserId = "user-2",
                            payerMemberId = other.id,
                            paidAt = at(2026, 3, 6),
                            receiptPhotoPath = null,
                            payerDisplayName = "Outro",
                            now = at(2026, 3, 6),
                        )
                    }
                }
            assertEquals("Você não pode registrar este pagamento.", denied.message)

            val outsider =
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking {
                        expenses.updateRecordingPermission(
                            expense.id,
                            "user-2",
                            RecordingPermission.ALL_MEMBERS,
                            emptySet(),
                            now = at(2026, 3, 6),
                        )
                    }
                }
            assertEquals("Só o criador altera quem pode registrar.", outsider.message)

            expenses.updateRecordingPermission(
                expense.id,
                "user-1",
                RecordingPermission.SPECIFIC_MEMBERS,
                setOf(other.id),
                now = at(2026, 3, 6),
            )
            assertEquals(
                setOf(other.id),
                expenses
                    .observeRecorders(expense.id)
                    .first()
                    .map { it.memberId }
                    .toSet(),
            )
            assertEquals(
                RecordingPermission.SPECIFIC_MEMBERS,
                expenses.observeExpense(expense.id).first()?.recordingPermission,
            )
        }

    @Test
    fun `a missing due day is reported and the next run recovers`() =
        runBlocking {
            val familyId = familyWithMember()
            val expense = monthly(familyId).copy(dueDay = null)
            database.sharedExpenseDao().insert(SharedExpenseEntity.fromDomain(expense, at(2026, 3, 1)))

            val failed = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 5))
            assertEquals("Informe um dia de vencimento entre 1 e 31.", failed.errorMessage)
            assertEquals(0, expenses.observeCycles(expense.id).first().size)

            val stored = database.sharedExpenseDao().findById(expense.id)!!
            database.sharedExpenseDao().update(stored.copy(dueDay = 10))
            val recovered = expenses.ensureUpcomingCycle(expense.id, now = at(2026, 3, 5))
            assertNull(recovered.errorMessage)
            assertEquals(1, recovered.created)
        }

    private suspend fun familyWithMember(): String {
        val family = families.createFamily("Casa", "user-1")
        families.saveMember(FamilyMember(familyId = family.id, userId = "user-2", role = FamilyRole.MEMBER))
        return family.id
    }

    private suspend fun member(
        familyId: String,
        userId: String,
    ) = families.observeMembers(familyId).first().first { it.userId == userId }

    private fun monthly(familyId: String) =
        SharedExpense(
            familyId = familyId,
            title = "Aluguel",
            amountCents = 1_000,
            recurrence = Recurrence.MONTHLY,
            dueDay = 10,
            registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
            recordingPermission = RecordingPermission.ALL_MEMBERS,
            createdBy = "user-1",
        )

    private fun at(
        year: Int,
        month: Int,
        day: Int,
    ): Long =
        LocalDate
            .of(year, month, day)
            .atTime(LocalTime.NOON)
            .atZone(RecurrenceRules.ZONE)
            .toInstant()
            .toEpochMilli()
}
