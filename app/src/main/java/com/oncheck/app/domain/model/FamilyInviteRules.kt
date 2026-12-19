package com.oncheck.app.domain.model

enum class InviteClosedReason {
    NOT_FOUND,
    EXPIRED,
    USED,
    DECLINED,
    REVOKED,
    FAMILY_GONE,
    ALREADY_MEMBER,
}

data class IssuedFamilyInvite(
    val invite: FamilyInvite,
    val link: String,
)

data class InvitePreview(
    val code: String,
    val familyId: String,
    val familyName: String,
    val inviterName: String,
)

sealed interface InviteLookup {
    data class Open(
        val preview: InvitePreview,
    ) : InviteLookup

    data class Closed(
        val reason: InviteClosedReason,
    ) : InviteLookup

    data class Unavailable(
        val message: String,
    ) : InviteLookup
}

sealed interface InviteActionResult {
    data class Joined(
        val familyId: String,
    ) : InviteActionResult

    data object Declined : InviteActionResult

    data class Closed(
        val reason: InviteClosedReason,
    ) : InviteActionResult

    data class Unavailable(
        val message: String,
    ) : InviteActionResult
}

/**
 * Validade, código e o desfecho de um convite. Sem Android: o teste cobre a tabela de casos.
 * O status só muda na hora de aceitar, recusar ou constatar que venceu.
 */
object FamilyInviteRules {
    const val CODE_LENGTH = 8
    const val CODE_ATTEMPTS = 5
    const val VALIDITY_MILLIS = 7L * 24 * 60 * 60 * 1000
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun expiresAt(now: Long): Long = now + VALIDITY_MILLIS

    fun isExpired(
        expiresAt: Long,
        now: Long,
    ): Boolean = now >= expiresAt

    /** [randomInt] devolve um índice em `0` até `bound` exclusivo. */
    fun generateCode(randomInt: (Int) -> Int): String =
        buildString(CODE_LENGTH) {
            repeat(CODE_LENGTH) { append(ALPHABET[randomInt(ALPHABET.length)]) }
        }

    fun normalizeInviterName(raw: String): String = raw.trim().take(MAX_INVITER_NAME_LENGTH)

    /**
     * `null` quando o convite ainda pode ser aceito ou recusado. Vencido conta como [InviteClosedReason.EXPIRED]
     * mesmo que o status gravado ainda seja [InviteStatus.PENDING].
     */
    fun closedReason(
        status: InviteStatus,
        expiresAt: Long,
        now: Long,
    ): InviteClosedReason? {
        if (status == InviteStatus.PENDING && isExpired(expiresAt, now)) return InviteClosedReason.EXPIRED
        return when (status) {
            InviteStatus.PENDING -> null
            InviteStatus.ACCEPTED -> InviteClosedReason.USED
            InviteStatus.DECLINED -> InviteClosedReason.DECLINED
            InviteStatus.EXPIRED -> InviteClosedReason.EXPIRED
            InviteStatus.REVOKED -> InviteClosedReason.REVOKED
        }
    }

    private const val MAX_INVITER_NAME_LENGTH = 60
}
