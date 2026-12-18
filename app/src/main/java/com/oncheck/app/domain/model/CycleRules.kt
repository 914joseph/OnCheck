package com.oncheck.app.domain.model

object CycleRules {
    fun validateCompetence(
        year: Int,
        month: Int,
    ) {
        require(year in 2000..2100 && month in 1..12) { "Informe a competência." }
    }

    fun canTransition(
        from: CycleStatus,
        to: CycleStatus,
    ): Boolean =
        when (from) {
            CycleStatus.OPEN -> to == CycleStatus.OPEN || to == CycleStatus.OVERDUE || to == CycleStatus.PAID
            CycleStatus.OVERDUE -> to == CycleStatus.OVERDUE || to == CycleStatus.OPEN || to == CycleStatus.PAID
            CycleStatus.PAID -> to == CycleStatus.PAID
        }

    /** Pago não reabre. Sem cota, o ciclo não está quitado. */
    fun nextStatus(
        current: CycleStatus,
        now: Long,
        dueAt: Long,
        shareStatuses: List<ShareStatus>,
    ): CycleStatus {
        val settled = shareStatuses.isNotEmpty() && shareStatuses.all { it == ShareStatus.PAID }
        val target =
            when {
                current == CycleStatus.PAID -> CycleStatus.PAID
                settled -> CycleStatus.PAID
                now > dueAt -> CycleStatus.OVERDUE
                else -> CycleStatus.OPEN
            }
        check(canTransition(current, target))
        return target
    }
}
