package com.oncheck.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyRulesTest {
    private val creator = actor("creator", FamilyRole.MEMBER)
    private val admin = actor("admin", FamilyRole.ADMIN)
    private val member = actor("member", FamilyRole.MEMBER)
    private val left = actor("member", FamilyRole.MEMBER, MemberStatus.LEFT)

    @Test
    fun `name title code and schedule are normalized`() {
        assertEquals("Casa", FamilyRules.normalizeName("  Casa  "))
        assertEquals("Aluguel", FamilyRules.normalizeTitle(" Aluguel "))
        assertEquals("Casa12", FamilyRules.normalizeInviteCode(" Casa12 "))
        FamilyRules.validateSchedule(Recurrence.MONTHLY, 31)
        FamilyRules.validateSchedule(Recurrence.ONCE, null)
    }

    @Test
    fun `invalid name title code and schedule explain the problem`() {
        assertMessage("Informe o nome da família.") { FamilyRules.normalizeName("  ") }
        assertMessage(
            "O nome da família deve ter no máximo 60 caracteres.",
        ) { FamilyRules.normalizeName("a".repeat(61)) }
        assertMessage("O título da despesa deve ter no máximo 80 caracteres.") {
            FamilyRules.normalizeTitle("a".repeat(81))
        }
        assertMessage("Informe o código do convite.") { FamilyRules.normalizeInviteCode(" ") }
        assertMessage("O código do convite deve ter só letras e números.") { FamilyRules.normalizeInviteCode("ab cd") }
        assertMessage("Despesa única não tem dia de vencimento.") { FamilyRules.validateSchedule(Recurrence.ONCE, 10) }
        assertMessage(
            "Informe um dia de vencimento entre 1 e 31.",
        ) { FamilyRules.validateSchedule(Recurrence.MONTHLY, null) }
    }

    @Test
    fun `roles decide who edits, deletes, invites, removes and leaves`() {
        assertTrue(FamilyRules.canEditFamily(FamilyRole.OWNER))
        assertTrue(FamilyRules.canEditFamily(FamilyRole.ADMIN))
        assertFalse(FamilyRules.canEditFamily(FamilyRole.MEMBER))
        assertTrue(FamilyRules.canDeleteFamily(FamilyRole.OWNER))
        assertFalse(FamilyRules.canDeleteFamily(FamilyRole.ADMIN))
        assertTrue(FamilyRules.canDeleteSharedExpense(FamilyRole.MEMBER, isCreator = true))
        assertTrue(FamilyRules.canDeleteSharedExpense(FamilyRole.ADMIN, isCreator = false))
        assertFalse(FamilyRules.canDeleteSharedExpense(FamilyRole.MEMBER, isCreator = false))
        assertTrue(FamilyRules.canManageInvites(FamilyRole.ADMIN))
        assertFalse(FamilyRules.canManageInvites(FamilyRole.MEMBER))

        assertTrue(FamilyRules.canRemoveMember(FamilyRole.OWNER, FamilyRole.ADMIN, targetHasPendingShares = false))
        assertTrue(FamilyRules.canRemoveMember(FamilyRole.ADMIN, FamilyRole.MEMBER, targetHasPendingShares = false))
        assertFalse(FamilyRules.canRemoveMember(FamilyRole.ADMIN, FamilyRole.ADMIN, targetHasPendingShares = false))
        assertFalse(FamilyRules.canRemoveMember(FamilyRole.MEMBER, FamilyRole.MEMBER, targetHasPendingShares = false))
        assertFalse(FamilyRules.canRemoveMember(FamilyRole.OWNER, FamilyRole.OWNER, targetHasPendingShares = false))
        assertFalse(FamilyRules.canRemoveMember(FamilyRole.OWNER, FamilyRole.MEMBER, targetHasPendingShares = true))

        assertTrue(FamilyRules.canChangeRole(FamilyRole.OWNER, FamilyRole.MEMBER, FamilyRole.ADMIN))
        assertTrue(FamilyRules.canChangeRole(FamilyRole.OWNER, FamilyRole.ADMIN, FamilyRole.MEMBER))
        assertFalse(FamilyRules.canChangeRole(FamilyRole.ADMIN, FamilyRole.MEMBER, FamilyRole.ADMIN))
        assertFalse(FamilyRules.canChangeRole(FamilyRole.OWNER, FamilyRole.MEMBER, FamilyRole.OWNER))
        assertFalse(FamilyRules.canChangeRole(FamilyRole.OWNER, FamilyRole.OWNER, FamilyRole.ADMIN))

        assertFalse(FamilyRules.canLeave(FamilyRole.OWNER, soleOwner = true))
        assertTrue(FamilyRules.canLeave(FamilyRole.OWNER, soleOwner = false))
        assertTrue(FamilyRules.canLeave(FamilyRole.MEMBER, soleOwner = true))
        assertTrue(FamilyRules.leaveNeedsWarning(hasPendingShares = true))
        assertFalse(FamilyRules.leaveNeedsWarning(hasPendingShares = false))
    }

    @Test
    fun `recording permission depends on mode, recurrence and who is active`() {
        assertTrue(record(RegistrationMode.EACH_PAYS_OWN, Recurrence.ONCE, member, payer = "member"))
        assertFalse(record(RegistrationMode.EACH_PAYS_OWN, Recurrence.MONTHLY, member, payer = "creator"))
        assertFalse(record(RegistrationMode.EACH_PAYS_OWN, Recurrence.ONCE, left, payer = "member"))

        assertTrue(
            record(
                RegistrationMode.ONE_PAYS_FOR_ALL,
                Recurrence.ONCE,
                member,
                permission = RecordingPermission.CREATOR_ONLY,
            ),
        )
        assertTrue(
            record(RegistrationMode.ONE_PAYS_FOR_ALL, Recurrence.MONTHLY, creator, RecordingPermission.CREATOR_ONLY),
        )
        assertFalse(
            record(RegistrationMode.ONE_PAYS_FOR_ALL, Recurrence.MONTHLY, admin, RecordingPermission.CREATOR_ONLY),
        )
        assertTrue(
            record(RegistrationMode.ONE_PAYS_FOR_ALL, Recurrence.MONTHLY, member, RecordingPermission.ALL_MEMBERS),
        )
        assertTrue(
            record(
                RegistrationMode.ONE_PAYS_FOR_ALL,
                Recurrence.MONTHLY,
                member,
                RecordingPermission.SPECIFIC_MEMBERS,
                allowed = setOf("member"),
            ),
        )
        assertFalse(
            record(
                RegistrationMode.ONE_PAYS_FOR_ALL,
                Recurrence.MONTHLY,
                creator,
                RecordingPermission.SPECIFIC_MEMBERS,
                allowed = setOf("member"),
            ),
        )
        assertFalse(
            record(RegistrationMode.ONE_PAYS_FOR_ALL, Recurrence.MONTHLY, left, RecordingPermission.ALL_MEMBERS),
        )
    }

    @Test
    fun `specific recorders need at least one member and the other modes need none`() {
        FamilyRules.validateRecorders(RecordingPermission.SPECIFIC_MEMBERS, setOf("member"))
        FamilyRules.validateRecorders(RecordingPermission.ALL_MEMBERS, emptySet())
        assertMessage("Escolha ao menos um membro.") {
            FamilyRules.validateRecorders(RecordingPermission.SPECIFIC_MEMBERS, emptySet())
        }
        assertMessage("Essa permissão não usa uma lista de membros.") {
            FamilyRules.validateRecorders(RecordingPermission.CREATOR_ONLY, setOf("member"))
        }
        assertMessage("Membro repetido na permissão.") {
            FamilyRules.validateRecorders(RecordingPermission.SPECIFIC_MEMBERS, listOf("member", "member"))
        }
    }

    @Test
    fun `only the creator pauses resumes or ends a monthly expense`() {
        assertTrue(
            FamilyRules.canChangeRecurrenceStatus(
                creator,
                "creator",
                Recurrence.MONTHLY,
                RecurrenceStatus.ACTIVE,
                RecurrenceStatus.PAUSED,
            ),
        )
        assertTrue(
            FamilyRules.canChangeRecurrenceStatus(
                creator,
                "creator",
                Recurrence.MONTHLY,
                RecurrenceStatus.PAUSED,
                RecurrenceStatus.ACTIVE,
            ),
        )
        assertFalse(
            FamilyRules.canChangeRecurrenceStatus(
                creator,
                "creator",
                Recurrence.MONTHLY,
                RecurrenceStatus.ENDED,
                RecurrenceStatus.ACTIVE,
            ),
        )
        assertFalse(
            FamilyRules.canChangeRecurrenceStatus(
                admin,
                "creator",
                Recurrence.MONTHLY,
                RecurrenceStatus.ACTIVE,
                RecurrenceStatus.PAUSED,
            ),
        )
        assertFalse(
            FamilyRules.canChangeRecurrenceStatus(
                creator,
                "creator",
                Recurrence.ONCE,
                RecurrenceStatus.ACTIVE,
                RecurrenceStatus.PAUSED,
            ),
        )
    }

    @Test
    fun `only the active creator changes the recording permission`() {
        assertTrue(FamilyRules.canEditRecordingPermission(creator, expenseCreatorMemberId = "creator"))
        assertFalse(FamilyRules.canEditRecordingPermission(admin, expenseCreatorMemberId = "creator"))
        assertFalse(
            FamilyRules.canEditRecordingPermission(left.copy(memberId = "creator"), expenseCreatorMemberId = "creator"),
        )
    }

    private fun record(
        mode: RegistrationMode,
        recurrence: Recurrence,
        actor: FamilyActor,
        permission: RecordingPermission = RecordingPermission.ALL_MEMBERS,
        payer: String = actor.memberId,
        allowed: Set<String> = emptySet(),
    ) = FamilyRules.canRecordPayment(
        recurrence = recurrence,
        mode = mode,
        permission = permission,
        actor = actor,
        payerMemberId = payer,
        expenseCreatorMemberId = "creator",
        allowedMemberIds = allowed,
    )

    private fun actor(
        memberId: String,
        role: FamilyRole,
        status: MemberStatus = MemberStatus.ACTIVE,
    ) = FamilyActor(memberId, role, status)

    private fun assertMessage(
        message: String,
        block: () -> Unit,
    ) {
        val error = assertThrows(IllegalArgumentException::class.java, block)
        assertEquals(message, error.message)
    }
}
