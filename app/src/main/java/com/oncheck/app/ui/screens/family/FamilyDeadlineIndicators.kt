package com.oncheck.app.ui.screens.family

import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.Family
import com.oncheck.app.domain.model.FamilyMember
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class FamilyDeadlineIndicators(
    val pendingCount: Int,
    val overdueFamilyIds: Set<String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
fun observeFamilyDeadlineIndicators(
    userId: String,
    families: List<Family>,
    membersOf: (String) -> Flow<List<FamilyMember>>,
    expensesOf: (String) -> Flow<List<SharedExpense>>,
    cyclesOf: (String) -> Flow<List<SharedExpenseCycle>>,
    sharesOf: (String) -> Flow<List<Share>>,
): Flow<FamilyDeadlineIndicators> {
    if (families.isEmpty()) return flowOf(FamilyDeadlineIndicators(0, emptySet()))
    return combine(
        families.map { family ->
            familyIndicator(userId, family, membersOf, expensesOf, cyclesOf, sharesOf)
        },
    ) { rows ->
        FamilyDeadlineIndicators(
            pendingCount = rows.sumOf { it.pending },
            overdueFamilyIds = rows.filter { it.overdue }.map { it.familyId }.toSet(),
        )
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
private fun familyIndicator(
    userId: String,
    family: Family,
    membersOf: (String) -> Flow<List<FamilyMember>>,
    expensesOf: (String) -> Flow<List<SharedExpense>>,
    cyclesOf: (String) -> Flow<List<SharedExpenseCycle>>,
    sharesOf: (String) -> Flow<List<Share>>,
): Flow<FamilyIndicator> =
    membersOf(family.id).flatMapLatest { members ->
        val memberId = members.find { it.userId == userId && it.status == MemberStatus.ACTIVE }?.id
        expensesOf(family.id).flatMapLatest { expenses ->
            if (expenses.isEmpty()) {
                flowOf(FamilyIndicator(family.id, 0, false))
            } else {
                combine(expenses.map { expense -> cycleIndicator(expense.id, memberId, cyclesOf, sharesOf) }) { parts ->
                    FamilyIndicator(
                        familyId = family.id,
                        pending = parts.sumOf { it.first },
                        overdue = parts.any { it.second },
                    )
                }
            }
        }
    }

@OptIn(ExperimentalCoroutinesApi::class)
private fun cycleIndicator(
    expenseId: String,
    memberId: String?,
    cyclesOf: (String) -> Flow<List<SharedExpenseCycle>>,
    sharesOf: (String) -> Flow<List<Share>>,
): Flow<Pair<Int, Boolean>> =
    cyclesOf(expenseId).flatMapLatest { cycles ->
        if (cycles.isEmpty()) {
            flowOf(0 to false)
        } else {
            combine(cycles.map { cycle -> shareIndicator(cycle, memberId, sharesOf) }) { parts ->
                parts.sumOf { it.first } to parts.any { it.second }
            }
        }
    }

private fun shareIndicator(
    cycle: SharedExpenseCycle,
    memberId: String?,
    sharesOf: (String) -> Flow<List<Share>>,
): Flow<Pair<Int, Boolean>> =
    sharesOf(cycle.id).map { shares ->
        val pending =
            if (cycle.status == CycleStatus.PAID || memberId == null) {
                0
            } else {
                shares.count { share -> share.memberId == memberId && share.status == ShareStatus.PENDING }
            }
        pending to (cycle.status == CycleStatus.OVERDUE)
    }

private data class FamilyIndicator(
    val familyId: String,
    val pending: Int,
    val overdue: Boolean,
)
