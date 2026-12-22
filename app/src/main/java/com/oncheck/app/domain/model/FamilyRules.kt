package com.oncheck.app.domain.model

data class FamilyActor(
    val memberId: String,
    val role: FamilyRole,
    val status: MemberStatus,
)

object FamilyRules {
    const val MAX_NAME_LENGTH = 60
    const val MAX_TITLE_LENGTH = 80
    const val MAX_INVITE_CODE_LENGTH = 32

    fun normalizeName(name: String): String =
        normalize(name, MAX_NAME_LENGTH, "Informe o nome da família.", "O nome da família")

    fun normalizeTitle(title: String): String =
        normalize(title, MAX_TITLE_LENGTH, "Informe o título da despesa.", "O título da despesa")

    fun normalizeInviteCode(code: String): String {
        val normalized = code.trim()
        require(normalized.isNotEmpty()) { "Informe o código do convite." }
        require(normalized.length <= MAX_INVITE_CODE_LENGTH && normalized.all { it.isAsciiLetterOrDigit() }) {
            "O código do convite deve ter só letras e números."
        }
        return normalized
    }

    fun validateSchedule(
        recurrence: Recurrence,
        dueDay: Int?,
    ) {
        when (recurrence) {
            Recurrence.ONCE -> require(dueDay == null) { "Despesa única não tem dia de vencimento." }
            Recurrence.MONTHLY ->
                require(dueDay != null && dueDay in 1..31) {
                    "Informe um dia de vencimento entre 1 e 31."
                }
        }
    }

    fun canEditFamily(role: FamilyRole): Boolean = role == FamilyRole.OWNER || role == FamilyRole.ADMIN

    fun canDeleteFamily(role: FamilyRole): Boolean = role == FamilyRole.OWNER

    fun canDeleteSharedExpense(
        role: FamilyRole,
        isCreator: Boolean,
    ): Boolean = isCreator || role == FamilyRole.OWNER || role == FamilyRole.ADMIN

    fun canManageInvites(role: FamilyRole): Boolean = role == FamilyRole.OWNER || role == FamilyRole.ADMIN

    fun canRemoveMember(
        actor: FamilyRole,
        target: FamilyRole,
        targetHasPendingShares: Boolean,
    ): Boolean {
        if (targetHasPendingShares || target == FamilyRole.OWNER) return false
        return when (actor) {
            FamilyRole.OWNER -> true
            FamilyRole.ADMIN -> target == FamilyRole.MEMBER
            FamilyRole.MEMBER -> false
        }
    }

    fun canChangeRole(
        actor: FamilyRole,
        target: FamilyRole,
        newRole: FamilyRole,
    ): Boolean {
        if (actor != FamilyRole.OWNER) return false
        if (target == FamilyRole.OWNER || newRole == FamilyRole.OWNER || target == newRole) return false
        return newRole == FamilyRole.ADMIN || newRole == FamilyRole.MEMBER
    }

    fun canLeave(
        role: FamilyRole,
        soleOwner: Boolean,
    ): Boolean =
        when (role) {
            FamilyRole.OWNER -> !soleOwner
            FamilyRole.ADMIN, FamilyRole.MEMBER -> true
        }

    fun leaveNeedsWarning(hasPendingShares: Boolean): Boolean = hasPendingShares

    fun canEditRecordingPermission(
        actor: FamilyActor,
        expenseCreatorMemberId: String,
    ): Boolean = actor.status == MemberStatus.ACTIVE && actor.memberId == expenseCreatorMemberId

    fun validateRecorders(
        permission: RecordingPermission,
        memberIds: Collection<String>,
    ) {
        require(memberIds.distinct().size == memberIds.size) { "Membro repetido na permissão." }
        when (permission) {
            RecordingPermission.SPECIFIC_MEMBERS ->
                require(memberIds.isNotEmpty()) { "Escolha ao menos um membro." }
            RecordingPermission.CREATOR_ONLY, RecordingPermission.ALL_MEMBERS ->
                require(memberIds.isEmpty()) { "Essa permissão não usa uma lista de membros." }
        }
    }

    fun canChangeRecurrenceStatus(
        actor: FamilyActor,
        expenseCreatorMemberId: String,
        recurrence: Recurrence,
        from: RecurrenceStatus,
        to: RecurrenceStatus,
    ): Boolean {
        if (recurrence != Recurrence.MONTHLY) return false
        if (actor.status != MemberStatus.ACTIVE || actor.memberId != expenseCreatorMemberId) return false
        return when (from) {
            RecurrenceStatus.ACTIVE -> to == RecurrenceStatus.PAUSED || to == RecurrenceStatus.ENDED
            RecurrenceStatus.PAUSED -> to == RecurrenceStatus.ACTIVE || to == RecurrenceStatus.ENDED
            RecurrenceStatus.ENDED -> false
        }
    }

    fun canRecordPayment(
        recurrence: Recurrence,
        mode: RegistrationMode,
        permission: RecordingPermission,
        actor: FamilyActor,
        payerMemberId: String,
        expenseCreatorMemberId: String,
        allowedMemberIds: Set<String> = emptySet(),
    ): Boolean {
        if (actor.status != MemberStatus.ACTIVE) return false
        if (mode == RegistrationMode.EACH_PAYS_OWN) return actor.memberId == payerMemberId
        if (recurrence == Recurrence.ONCE) return true
        return when (permission) {
            RecordingPermission.CREATOR_ONLY -> actor.memberId == expenseCreatorMemberId
            RecordingPermission.ALL_MEMBERS -> true
            RecordingPermission.SPECIFIC_MEMBERS -> actor.memberId in allowedMemberIds
        }
    }

    private fun normalize(
        value: String,
        maxLength: Int,
        missingMessage: String,
        lengthSubject: String,
    ): String {
        val normalized = value.trim()
        require(normalized.isNotEmpty()) { missingMessage }
        require(normalized.length <= maxLength) {
            "$lengthSubject deve ter no máximo $maxLength caracteres."
        }
        return normalized
    }

    private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9'
}
