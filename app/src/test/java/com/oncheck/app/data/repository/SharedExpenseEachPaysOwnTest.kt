package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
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
class SharedExpenseEachPaysOwnTest {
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
                notifications,
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `each pays own stores one share per participant with the person amount`() =
        runBlocking {
            val env = familyWithExpense()

            expenses.replaceShares(
                env.cycle.id,
                listOf(
                    Share(cycleId = env.cycle.id, memberId = env.owner.id, amountCents = 1_500),
                    Share(cycleId = env.cycle.id, memberId = env.other.id, amountCents = 1_500),
                ),
                creatorDisplayName = "Ana",
            )

            val shares = expenses.observeShares(env.cycle.id).first()
            assertEquals(2, shares.size)
            assertTrue(shares.all { it.amountCents == 1_500L && it.status == ShareStatus.PENDING })
            session.show(authenticatedSession("user-2"))
            val charge = notifications.observeNotifications().first().single()
            assertEquals("share-charge:${env.cycle.id}:user-2", charge.eventKey)
            expenses.replaceShares(
                env.cycle.id,
                listOf(
                    Share(cycleId = env.cycle.id, memberId = env.owner.id, amountCents = 1_500),
                    Share(cycleId = env.cycle.id, memberId = env.other.id, amountCents = 1_500),
                ),
                creatorDisplayName = "Ana",
            )
            assertEquals(1, notifications.observeNotifications().first().size)
        }

    @Test
    fun `a negative amount and an invalid due date are rejected`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val negative =
                SharedExpense(
                    familyId = family.id,
                    title = "Internet",
                    amountCents = -1,
                    recurrence = Recurrence.ONCE,
                    registrationMode = RegistrationMode.EACH_PAYS_OWN,
                    createdBy = "user-1",
                )
            val cycle =
                SharedExpenseCycle(
                    sharedExpenseId = negative.id,
                    competenceYear = 2026,
                    competenceMonth = 12,
                    dueAt = 5_000,
                )
            assertMessage("O valor não pode ser negativo.") {
                expenses.saveExpenseWithCycle(negative, cycle, "user-1")
            }

            val valid = negative.copy(amountCents = 1_500)
            assertMessage("Informe um prazo válido.") {
                expenses.saveExpenseWithCycle(valid, cycle.copy(sharedExpenseId = valid.id, dueAt = 0), "user-1")
            }
            assertTrue(expenses.observeExpenses(family.id).first().isEmpty())
        }

    @Test
    fun `a share different from the person amount is rejected`() =
        runBlocking {
            val env = familyWithExpense()
            assertMessage("Cada cota deve ter o valor definido por pessoa.") {
                expenses.replaceShares(
                    env.cycle.id,
                    listOf(Share(cycleId = env.cycle.id, memberId = env.owner.id, amountCents = 1_400)),
                )
            }
        }

    @Test
    fun `each member pays only their own share`() =
        runBlocking {
            val env = familyWithExpense(dueAt = 9_000)
            expenses.replaceShares(
                env.cycle.id,
                listOf(
                    Share(cycleId = env.cycle.id, memberId = env.owner.id, amountCents = 1_500),
                    Share(cycleId = env.cycle.id, memberId = env.other.id, amountCents = 1_500),
                ),
            )

            val payment =
                expenses.recordEachPaysOwnPayment(
                    cycleId = env.cycle.id,
                    actorUserId = "user-2",
                    paidAt = 2_000,
                    receiptPhotoPath = "/tmp/bia.jpg",
                    payerDisplayName = "Bia",
                    paymentId = "pay-bia",
                    now = 2_000,
                )

            assertEquals(env.other.id, payment.memberId)
            assertEquals(1_500L, payment.amountCents)
            val shares = expenses.observeShares(env.cycle.id).first().associateBy { it.memberId }
            assertEquals(ShareStatus.PENDING, shares.getValue(env.owner.id).status)
            assertEquals(ShareStatus.PAID, shares.getValue(env.other.id).status)

            session.show(authenticatedSession("user-1"))
            val notice = notifications.observeNotifications().first().single { it.eventKey.startsWith("share-paid:") }
            assertEquals(NotificationType.EXPENSE_ACTIVITY, notice.type)
            assertTrue(notice.body.contains("Bia registrou o pagamento de Internet"))

            assertMessage("Você já registrou o seu pagamento.") {
                expenses.recordEachPaysOwnPayment(
                    cycleId = env.cycle.id,
                    actorUserId = "user-2",
                    paidAt = 3_000,
                    receiptPhotoPath = null,
                    payerDisplayName = "Bia",
                )
            }

            expenses.recordEachPaysOwnPayment(
                cycleId = env.cycle.id,
                actorUserId = "user-1",
                paidAt = 3_000,
                receiptPhotoPath = null,
                payerDisplayName = "Ana",
                paymentId = "pay-ana",
                now = 3_000,
            )
            assertEquals(
                CycleStatus.PAID,
                expenses
                    .observeCycles(env.expense.id)
                    .first()
                    .single()
                    .status,
            )
            session.show(authenticatedSession("user-1"))
            assertTrue(notifications.observeNotifications().first().none { it.eventKey == "share-paid:pay-ana" })
        }

    @Test
    fun `payment without participants is rejected`() =
        runBlocking {
            val env = familyWithExpense()
            assertMessage("Escolha os participantes antes de registrar o pagamento.") {
                expenses.recordEachPaysOwnPayment(
                    cycleId = env.cycle.id,
                    actorUserId = "user-1",
                    paidAt = 2_000,
                    receiptPhotoPath = null,
                    payerDisplayName = "Ana",
                )
            }
        }

    @Test
    fun `reminder and overdue notices use different keys and skip who paid`() =
        runBlocking {
            val dueAt = 10_000L
            val env = familyWithExpense(dueAt = dueAt)
            expenses.replaceShares(
                env.cycle.id,
                listOf(
                    Share(cycleId = env.cycle.id, memberId = env.owner.id, amountCents = 1_500),
                    Share(cycleId = env.cycle.id, memberId = env.other.id, amountCents = 1_500),
                ),
            )
            expenses.recordEachPaysOwnPayment(
                cycleId = env.cycle.id,
                actorUserId = "user-1",
                paidAt = 2_000,
                receiptPhotoPath = null,
                payerDisplayName = "Ana",
                paymentId = "pay-ana",
                now = 2_000,
            )

            expenses.refreshEachPaysOwnDeadlines(expenseId = env.expense.id, now = dueAt - 1_000)
            session.show(authenticatedSession("user-1"))
            assertTrue(notifications.observeNotifications().first().none { it.eventKey.startsWith("share-reminder:") })
            session.show(authenticatedSession("user-2"))
            val reminder =
                notifications.observeNotifications().first().single {
                    it.eventKey.startsWith(
                        "share-reminder:",
                    )
                }
            assertEquals(NotificationType.DEADLINE, reminder.type)
            assertEquals("share-reminder:${env.cycle.id}:user-2:$dueAt", reminder.eventKey)

            expenses.refreshEachPaysOwnDeadlines(expenseId = env.expense.id, now = dueAt - 1_000)
            assertEquals(
                1,
                notifications.observeNotifications().first().count { it.eventKey.startsWith("share-reminder:") },
            )

            expenses.refreshEachPaysOwnDeadlines(expenseId = env.expense.id, now = dueAt + 1)
            val overdue =
                notifications.observeNotifications().first().single {
                    it.eventKey.startsWith(
                        "share-overdue:",
                    )
                }
            assertEquals("share-overdue:${env.cycle.id}:user-2:$dueAt", overdue.eventKey)
            expenses.refreshEachPaysOwnDeadlines(expenseId = env.expense.id, now = dueAt + 1)
            assertEquals(
                1,
                notifications.observeNotifications().first().count { it.eventKey.startsWith("share-overdue:") },
            )
        }

    private suspend fun familyWithExpense(dueAt: Long = 5_000): Env {
        val family = families.createFamily("Casa", "user-1")
        families.saveMember(FamilyMember(familyId = family.id, userId = "user-2", role = FamilyRole.MEMBER))
        val owner = member(family.id, "user-1")
        val other = member(family.id, "user-2")
        val expense =
            SharedExpense(
                familyId = family.id,
                title = "Internet",
                amountCents = 1_500,
                recurrence = Recurrence.ONCE,
                registrationMode = RegistrationMode.EACH_PAYS_OWN,
                createdBy = "user-1",
            )
        val cycle =
            SharedExpenseCycle(
                sharedExpenseId = expense.id,
                competenceYear = 2026,
                competenceMonth = 12,
                dueAt = dueAt,
            )
        expenses.saveExpenseWithCycle(expense, cycle, "user-1")
        return Env(expense, cycle, owner, other)
    }

    private suspend fun member(
        familyId: String,
        userId: String,
    ) = families.observeMembers(familyId).first().first { it.userId == userId }

    private fun assertMessage(
        message: String,
        block: suspend () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java) { runBlocking { block() } }
        assertEquals(message, error.message)
    }

    private data class Env(
        val expense: SharedExpense,
        val cycle: SharedExpenseCycle,
        val owner: FamilyMember,
        val other: FamilyMember,
    )
}
