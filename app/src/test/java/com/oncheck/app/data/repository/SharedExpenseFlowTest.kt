package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.domain.model.AppNotification
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareSplit
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedExpenseFlowTest {
    private lateinit var database: AppDatabase
    private lateinit var families: FamilyRepositoryImpl
    private lateinit var expenses: SharedExpenseRepositoryImpl
    private lateinit var notifications: NotificationRepositoryImpl
    private val session = FakeSessionManager()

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
        notifications = NotificationRepositoryImpl(database.notificationDao(), session)
        expenses = repository(notifications)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `creating an expense also stores the initial cycle`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val expense = expense(family.id, "Mercado", 100)
            val cycle = cycle(expense.id, dueAt = 5_000)

            expenses.saveExpenseWithCycle(expense, cycle, "user-1", now = 1_000)

            assertEquals("Mercado", expenses.observeExpense(expense.id).first()?.title)
            assertEquals(
                cycle.id,
                expenses
                    .observeCycles(expense.id)
                    .first()
                    .single()
                    .id,
            )
        }

    @Test
    fun `an empty title does not store the expense or the cycle`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val expense = expense(family.id, " ", 100)

            assertMessage("Informe o título da despesa.") {
                expenses.saveExpenseWithCycle(expense, cycle(expense.id), "user-1")
            }
            assertTrue(expenses.observeExpenses(family.id).first().isEmpty())
            assertTrue(expenses.observeCycles(expense.id).first().isEmpty())
        }

    @Test
    fun `equal split leftover cents stay with the first participants`() =
        runBlocking {
            val family = familyWithTwoMembers()
            val owner = member(family, "user-1")
            val other = member(family, "user-2")
            val expense = expense(family, "Conta", 100)
            val cycle = cycle(expense.id)
            expenses.saveExpenseWithCycle(expense, cycle, "user-1")
            val parts = ShareSplit.divideEqually(100, listOf(owner.id, other.id))

            expenses.replaceShares(
                cycle.id,
                parts.map { part ->
                    Share(cycleId = cycle.id, memberId = part.participantId, amountCents = part.amountCents)
                },
            )

            val shares = expenses.observeShares(cycle.id).first().sortedBy { it.memberId }
            assertEquals(100, shares.sumOf { it.amountCents })
            assertEquals(listOf(50L, 50L), ShareSplit.divideEqually(100, listOf("a", "b")).map { it.amountCents })
            assertEquals(
                listOf(34L, 33L, 33L),
                ShareSplit.divideEqually(100, listOf("a", "b", "c")).map { it.amountCents },
            )
        }

    @Test
    fun `payment marks the payer share paid and notifies the others`() =
        runBlocking {
            val family = familyWithTwoMembers()
            val owner = member(family, "user-1")
            val other = member(family, "user-2")
            val expense = expense(family, "Mercado", 100)
            val cycle = cycle(expense.id, dueAt = 9_000)
            expenses.saveExpenseWithCycle(expense, cycle, "user-1")
            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = owner.id, amountCents = 50),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 50),
                ),
            )

            val payment =
                expenses.recordOnePaysForAllPayment(
                    cycleId = cycle.id,
                    actorUserId = "user-1",
                    payerMemberId = owner.id,
                    paidAt = 2_000,
                    receiptPhotoPath = "/tmp/comprovante.jpg",
                    payerDisplayName = "Ana",
                    paymentId = "pay-1",
                    now = 2_000,
                )

            assertEquals(owner.id, payment.memberId)
            assertEquals(100, payment.amountCents)
            assertEquals("/tmp/comprovante.jpg", payment.receiptPhotoPath)
            val shares = expenses.observeShares(cycle.id).first().associateBy { it.memberId }
            assertEquals(ShareStatus.PAID, shares.getValue(owner.id).status)
            assertEquals(ShareStatus.PENDING, shares.getValue(other.id).status)

            session.show(authenticatedSession("user-1"))
            assertTrue(notifications.observeNotifications().first().isEmpty())
            session.show(authenticatedSession("user-2"))
            val notice = notifications.observeNotifications().first().single()
            assertEquals(NotificationReferenceType.SHARED_EXPENSE, notice.reference.type)
            assertEquals(expense.id, notice.reference.id)
            assertTrue(notice.body.contains("Ana registrou Mercado"))
            assertTrue(notice.body.contains("R$ 0,50"))
            assertTrue(notice.body.contains("Vence em"))
        }

    @Test
    fun `a failed notification rolls the payment back`() =
        runBlocking {
            expenses = repository(ThrowingNotifications())
            val family = familyWithTwoMembers()
            val owner = member(family, "user-1")
            val other = member(family, "user-2")
            val expense = expense(family, "Mercado", 100)
            val cycle = cycle(expense.id)
            expenses.saveExpenseWithCycle(expense, cycle, "user-1")
            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = owner.id, amountCents = 50),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 50),
                ),
            )

            val error =
                runCatching {
                    expenses.recordOnePaysForAllPayment(
                        cycleId = cycle.id,
                        actorUserId = "user-1",
                        payerMemberId = owner.id,
                        paidAt = 2_000,
                        receiptPhotoPath = null,
                        payerDisplayName = "Ana",
                        paymentId = "pay-1",
                    )
                }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertTrue(expenses.observePayments(cycle.id).first().isEmpty())
            assertTrue(expenses.observeShares(cycle.id).first().all { it.status == ShareStatus.PENDING })
        }

    @Test
    fun `payment without a split is rejected`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val owner = member(family.id, "user-1")
            val expense = expense(family.id, "Mercado", 100)
            val cycle = cycle(expense.id)
            expenses.saveExpenseWithCycle(expense, cycle, "user-1")

            assertMessage("Divida a despesa antes de registrar o pagamento.") {
                expenses.recordOnePaysForAllPayment(
                    cycleId = cycle.id,
                    actorUserId = "user-1",
                    payerMemberId = owner.id,
                    paidAt = 2_000,
                    receiptPhotoPath = null,
                    payerDisplayName = "Ana",
                )
            }
            assertTrue(expenses.observePayments(cycle.id).first().isEmpty())
        }

    @Test
    fun `a cycle is born open and becomes overdue or paid without going backwards`() =
        runBlocking {
            val familyId = familyWithTwoMembers()
            val owner = member(familyId, "user-1")
            val other = member(familyId, "user-2")
            val expense = expense(familyId, "Aluguel", 100)
            val dueAt = 10_000L
            val cycle = cycle(expense.id, dueAt)

            expenses.saveExpenseWithCycle(expense, cycle, "user-1", now = 1_000)

            assertEquals(CycleStatus.OPEN, storedCycle(cycle.id).status)

            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = owner.id, amountCents = 40),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 60),
                ),
                now = 1_100,
            )
            val before = storedCycle(cycle.id).updatedAt
            expenses.refreshCycleStatuses(now = dueAt)
            assertEquals(CycleStatus.OPEN, storedCycle(cycle.id).status)
            assertEquals(before, storedCycle(cycle.id).updatedAt)

            expenses.refreshCycleStatuses(now = dueAt + 1)
            assertEquals(CycleStatus.OVERDUE, storedCycle(cycle.id).status)
            val overdueUpdatedAt = storedCycle(cycle.id).updatedAt
            expenses.refreshCycleStatuses(now = dueAt + 2)
            assertEquals(overdueUpdatedAt, storedCycle(cycle.id).updatedAt)

            expenses.updateCycle(cycle.copy(status = CycleStatus.PAID, dueAt = dueAt), now = dueAt + 3)
            assertEquals(CycleStatus.OVERDUE, storedCycle(cycle.id).status)

            expenses.updateCycle(cycle.copy(dueAt = dueAt + 10_000), now = dueAt + 4)
            assertEquals(CycleStatus.OPEN, storedCycle(cycle.id).status)

            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = owner.id, amountCents = 40, status = ShareStatus.PAID),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 60, status = ShareStatus.PAID),
                ),
                now = dueAt + 5,
            )
            expenses.refreshCycleStatuses(now = dueAt + 6)
            assertEquals(CycleStatus.PAID, storedCycle(cycle.id).status)
            expenses.refreshCycleStatuses(now = dueAt + 50_000)
            assertEquals(CycleStatus.PAID, storedCycle(cycle.id).status)
        }

    private suspend fun storedCycle(id: String) = database.sharedExpenseCycleDao().findById(id)!!

    private fun repository(notificationRepository: NotificationRepository) =
        SharedExpenseRepositoryImpl(
            database,
            database.sharedExpenseDao(),
            database.sharedExpenseCycleDao(),
            database.shareDao(),
            database.paymentDao(),
            database.familyMemberDao(),
            database.familyDao(),
            database.sharedExpenseRecorderDao(),
            notificationRepository,
        )

    private suspend fun familyWithTwoMembers(): String {
        val family = families.createFamily("Casa", "user-1")
        families.saveMember(FamilyMember(familyId = family.id, userId = "user-2", role = FamilyRole.MEMBER))
        return family.id
    }

    private suspend fun member(
        familyId: String,
        userId: String,
    ) = families.observeMembers(familyId).first().first { it.userId == userId }

    private fun expense(
        familyId: String,
        title: String,
        amountCents: Long,
    ) = SharedExpense(
        familyId = familyId,
        title = title,
        amountCents = amountCents,
        recurrence = Recurrence.ONCE,
        registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
        createdBy = "user-1",
    )

    private fun cycle(
        expenseId: String,
        dueAt: Long = 5_000,
    ) = SharedExpenseCycle(
        sharedExpenseId = expenseId,
        competenceYear = 2026,
        competenceMonth = 12,
        dueAt = dueAt,
    )

    private fun assertMessage(
        message: String,
        block: suspend () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java) { runBlocking { block() } }
        assertEquals(message, error.message)
    }
}

private class ThrowingNotifications : NotificationRepository {
    override fun observeNotifications(): Flow<List<AppNotification>> = throw UnsupportedOperationException()

    override fun observeUnreadCount(): Flow<Int> = throw UnsupportedOperationException()

    override suspend fun markAsRead(
        id: String,
        at: Long,
    ) = Unit

    override suspend fun markAllAsRead(at: Long) = Unit

    override suspend fun remove(id: String) = Unit

    override suspend fun restore(notification: AppNotification) = Unit

    override suspend fun clearAll() = Unit

    override suspend fun notifySyncFailure(error: RemoteError) = Unit

    override suspend fun resolveSyncFailure() = Unit

    override suspend fun notifyDeadline(
        expenseId: String,
        dueAt: Long,
        title: String,
        body: String,
    ) = Unit

    override suspend fun notifyMemberJoined(
        audienceUserId: String,
        familyId: String,
        familyName: String,
        memberName: String,
        inviteId: String,
    ) = Unit

    override suspend fun notifyShareDue(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        payerName: String,
        shareCents: Long,
        dueAt: Long,
        paymentId: String,
    ): Unit = throw IllegalStateException("falha ao notificar")

    override suspend fun notifyShareCharge(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        creatorName: String,
        shareCents: Long,
        dueAt: Long,
        cycleId: String,
    ) = Unit

    override suspend fun notifySharePaid(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        payerName: String,
        paymentId: String,
    ): Unit = throw IllegalStateException("falha ao notificar")

    override suspend fun notifyShareReminder(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        shareCents: Long,
        dueAt: Long,
        cycleId: String,
    ) = Unit

    override suspend fun notifyShareOverdue(
        audienceUserId: String,
        sharedExpenseId: String,
        expenseTitle: String,
        shareCents: Long,
        dueAt: Long,
        cycleId: String,
    ) = Unit

    override suspend fun notifyEventStageReminder(
        seriesId: String,
        stageId: String,
        stageName: String,
        seriesName: String,
        dueAt: Long,
        leadDays: Int,
    ): Boolean = true

    override suspend fun notifyEventCeiling(
        seriesId: String,
        limitId: String,
        title: String,
        body: String,
    ): Boolean = true
}
