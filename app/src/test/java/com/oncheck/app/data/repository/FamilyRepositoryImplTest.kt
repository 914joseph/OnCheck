package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.domain.model.FamilyInvite
import com.oncheck.app.domain.model.FamilyInviteRules
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.InviteActionResult
import com.oncheck.app.domain.model.InviteClosedReason
import com.oncheck.app.domain.model.InviteStatus
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeSessionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FamilyRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var families: FamilyRepositoryImpl
    private lateinit var invites: FamilyInviteRepositoryImpl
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
        invites =
            FamilyInviteRepositoryImpl(
                database,
                database.familyDao(),
                database.familyMemberDao(),
                database.familyInviteDao(),
                FakeRemoteDataSource(),
                NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager()),
            )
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
    fun `creating a family stores the creator as owner and hides a logical delete`() =
        runBlocking {
            val family = families.createFamily("  Casa  ", creatorUserId = "user-1", now = 50)

            assertEquals("Casa", family.name)
            val owner = families.observeMembers(family.id).first().single()
            assertEquals(FamilyRole.OWNER, owner.role)
            assertEquals(MemberStatus.ACTIVE, owner.status)
            assertEquals("user-1", owner.userId)
            assertEquals(listOf(family.id), families.observeFamilies("user-1").first().map { it.id })

            families.updateFamily(family.copy(name = " Casa Azul "), now = 60)
            assertEquals("Casa Azul", families.observeFamily(family.id).first()?.name)

            families.deleteFamily(family.id, now = 70)
            assertNull(families.observeFamily(family.id).first())
        }

    @Test
    fun `validation messages stay in portuguese`() =
        runBlocking {
            assertMessage("Informe o nome da família.") { families.createFamily(" ", "user-1") }
            assertMessage("Informe o criador da família.") { families.createFamily("Casa", " ") }

            val family = families.createFamily("Casa", "user-1")
            val member = FamilyMember(familyId = family.id, userId = "user-2", role = FamilyRole.MEMBER)
            families.saveMember(member)
            assertMessage("Este usuário já faz parte da família.") { families.saveMember(member.copy(id = "outro")) }

            families.updateMember(member.copy(status = MemberStatus.LEFT))
            assertEquals(emptyList<String>(), families.observeFamilies("user-2").first().map { it.id })
            assertEquals(
                MemberStatus.LEFT,
                families
                    .observeMembers(family.id)
                    .first()
                    .first { it.userId == "user-2" }
                    .status,
            )
        }

    @Test
    fun `invite expense cycle share and payment round trip`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1", now = 10)
            val owner = families.observeMembers(family.id).first().single()
            val other = FamilyMember(familyId = family.id, userId = "user-2", role = FamilyRole.MEMBER)
            families.saveMember(other, now = 11)

            val invite = FamilyInvite(familyId = family.id, code = "Casa12", expiresAt = 9_000, createdBy = "user-1")
            invites.saveInvite(invite, now = 12)
            assertEquals(invite.id, invites.findByCode("Casa12")?.id)
            assertMessage("Já existe um convite com esse código.") {
                invites.saveInvite(invite.copy(id = "outro", code = "Casa12"))
            }

            val expense =
                SharedExpense(
                    familyId = family.id,
                    title = " Aluguel ",
                    amountCents = 100,
                    recurrence = Recurrence.ONCE,
                    registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
                    createdBy = "user-1",
                )
            expenses.saveExpense(expense, now = 13)
            assertEquals("Aluguel", expenses.observeExpense(expense.id).first()?.title)

            val cycle =
                SharedExpenseCycle(
                    sharedExpenseId = expense.id,
                    competenceYear = 2026,
                    competenceMonth = 12,
                    dueAt = 2_000,
                )
            expenses.saveCycle(cycle, now = 14)
            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = owner.id, amountCents = 40),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 60),
                ),
                now = 15,
            )
            val first = expenses.observeShares(cycle.id).first().associateBy { it.memberId }
            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(cycleId = cycle.id, memberId = owner.id, amountCents = 25),
                    Share(cycleId = cycle.id, memberId = other.id, amountCents = 75),
                ),
                now = 16,
            )
            val second = expenses.observeShares(cycle.id).first().associateBy { it.memberId }
            assertEquals(first.getValue(owner.id).id, second.getValue(owner.id).id)
            assertEquals(25, second.getValue(owner.id).amountCents)
            assertMessage("A soma das cotas deve ser igual ao total.") {
                expenses.replaceShares(
                    cycle.id,
                    listOf(
                        Share(cycleId = cycle.id, memberId = owner.id, amountCents = 10),
                        Share(cycleId = cycle.id, memberId = other.id, amountCents = 10),
                    ),
                )
            }

            expenses.savePayment(
                Payment(
                    cycleId = cycle.id,
                    memberId = owner.id,
                    amountCents = 100,
                    paidAt = 80,
                    receiptPhotoPath = "foto.jpg",
                ),
                now = 17,
            )
            val payment = expenses.observePayments(cycle.id).first().single()
            assertEquals(100, payment.amountCents)
            assertEquals("foto.jpg", payment.receiptPhotoPath)
        }

    @Test
    fun `each person pays the amount defined for one person`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val owner = families.observeMembers(family.id).first().single()
            val expense =
                SharedExpense(
                    familyId = family.id,
                    title = "Internet",
                    amountCents = 1_500,
                    recurrence = Recurrence.MONTHLY,
                    dueDay = 10,
                    registrationMode = RegistrationMode.EACH_PAYS_OWN,
                    createdBy = "user-1",
                )
            expenses.saveExpense(expense)
            val cycle =
                SharedExpenseCycle(
                    sharedExpenseId = expense.id,
                    competenceYear = 2026,
                    competenceMonth = 1,
                    dueAt = 3_000,
                )
            expenses.saveCycle(cycle)
            expenses.replaceShares(
                cycle.id,
                listOf(Share(cycleId = cycle.id, memberId = owner.id, amountCents = 1_500)),
            )
            assertEquals(
                1_500,
                expenses
                    .observeShares(cycle.id)
                    .first()
                    .single()
                    .amountCents,
            )
            assertMessage("Cada cota deve ter o valor definido por pessoa.") {
                expenses.replaceShares(
                    cycle.id,
                    listOf(Share(cycleId = cycle.id, memberId = owner.id, amountCents = 1_000)),
                )
            }
            assertMessage("Despesa única não tem dia de vencimento.") {
                expenses.saveExpense(expense.copy(id = "outra", recurrence = Recurrence.ONCE, dueDay = 10))
            }
        }

    @Test
    fun `pending shares are the only ones that block a member`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val owner = families.observeMembers(family.id).first().single()
            val expense =
                SharedExpense(
                    familyId = family.id,
                    title = "Aluguel",
                    amountCents = 100,
                    recurrence = Recurrence.ONCE,
                    registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
                    createdBy = "user-1",
                )
            expenses.saveExpense(expense)
            val cycle =
                SharedExpenseCycle(
                    sharedExpenseId = expense.id,
                    competenceYear = 2026,
                    competenceMonth = 12,
                    dueAt = 2_000,
                )
            expenses.saveCycle(cycle)
            assertEquals(emptySet<String>(), expenses.memberIdsWithPendingShares(emptyList()))

            expenses.replaceShares(
                cycle.id,
                listOf(Share(cycleId = cycle.id, memberId = owner.id, amountCents = 100)),
            )
            assertEquals(setOf(owner.id), expenses.memberIdsWithPendingShares(listOf(owner.id)))

            expenses.replaceShares(
                cycle.id,
                listOf(
                    Share(
                        cycleId = cycle.id,
                        memberId = owner.id,
                        amountCents = 100,
                        status = ShareStatus.PAID,
                    ),
                ),
            )
            assertEquals(emptySet<String>(), expenses.memberIdsWithPendingShares(listOf(owner.id)))

            expenses.replaceShares(cycle.id, emptyList())
            assertEquals(emptySet<String>(), expenses.memberIdsWithPendingShares(listOf(owner.id)))
        }

    @Test
    fun `accept adds the member once and tells the creator`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1", now = 1_000)
            val issued = invites.issueInvite(family.id, "user-1", "Ana", now = 1_000) { "Casa12ab" }

            val joined = invites.accept(issued.invite.code, "user-2", "Bia", now = 1_000)

            assertEquals(family.id, (joined as InviteActionResult.Joined).familyId)
            assertEquals(InviteStatus.ACCEPTED, invites.findByCode("Casa12ab")?.status)
            assertEquals(
                setOf("user-1", "user-2"),
                families
                    .observeMembers(family.id)
                    .first()
                    .map { it.userId }
                    .toSet(),
            )
            val again = invites.accept("Casa12ab", "user-3", "Caio", now = 1_000)
            assertEquals(InviteClosedReason.USED, (again as InviteActionResult.Closed).reason)
            assertEquals(2, families.observeMembers(family.id).first().size)
            val notice =
                database
                    .notificationDao()
                    .observeAll()
                    .first()
                    .single()
            assertEquals("user-1", notice.audienceUserId)
            assertEquals("Bia entrou na família Casa.", notice.body)
            assertEquals("family-join:${issued.invite.id}", notice.eventKey)
        }

    @Test
    fun `someone who already belongs does not spend the invite`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1", now = 1_000)
            invites.issueInvite(family.id, "user-1", "Ana", now = 1_000) { "Casa12ab" }

            val result = invites.accept("Casa12ab", "user-1", "Ana", now = 1_000)

            assertEquals(InviteClosedReason.ALREADY_MEMBER, (result as InviteActionResult.Closed).reason)
            assertEquals(InviteStatus.PENDING, invites.findByCode("Casa12ab")?.status)
            assertTrue(
                database
                    .notificationDao()
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `decline does not add a member and blocks a later accept`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1", now = 1_000)
            invites.issueInvite(family.id, "user-1", "Ana", now = 1_000) { "Casa12ab" }

            assertTrue(invites.decline("Casa12ab", "user-2", now = 1_000) is InviteActionResult.Declined)

            assertEquals(listOf("user-1"), families.observeMembers(family.id).first().map { it.userId })
            val again = invites.accept("Casa12ab", "user-2", "Bia", now = 1_000)
            assertEquals(InviteClosedReason.DECLINED, (again as InviteActionResult.Closed).reason)
        }

    @Test
    fun `an expired invite is rejected and marked expired`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1", now = 1_000)
            val issued = invites.issueInvite(family.id, "user-1", "Ana", now = 1_000) { "Casa12ab" }

            val result = invites.accept("Casa12ab", "user-2", "Bia", now = issued.invite.expiresAt)

            assertEquals(InviteClosedReason.EXPIRED, (result as InviteActionResult.Closed).reason)
            assertEquals(InviteStatus.EXPIRED, invites.findByCode("Casa12ab")?.status)
            assertEquals(listOf("user-1"), families.observeMembers(family.id).first().map { it.userId })
            assertEquals(1_000 + FamilyInviteRules.VALIDITY_MILLIS, issued.invite.expiresAt)
        }

    @Test
    fun `a member cannot issue an invite`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1", now = 1_000)
            families.saveMember(FamilyMember(familyId = family.id, userId = "user-2", role = FamilyRole.MEMBER))

            assertMessage("Só o dono ou um admin pode convidar.") {
                invites.issueInvite(family.id, "user-2", "Bia") { "Casa12ab" }
            }
        }

    private fun assertMessage(
        message: String,
        block: suspend () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java) { runBlocking { block() } }
        assertEquals(message, error.message)
    }
}
