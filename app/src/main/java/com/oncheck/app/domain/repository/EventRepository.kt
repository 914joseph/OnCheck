package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.EventContribution
import com.oncheck.app.domain.model.EventEdition
import com.oncheck.app.domain.model.EventLimit
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.model.EventStage
import com.oncheck.app.domain.model.EventTotals
import com.oncheck.app.domain.model.Expense
import kotlinx.coroutines.flow.Flow

interface EventRepository {
    fun observePersonalSeries(): Flow<List<EventSeries>>

    fun observeSeries(id: String): Flow<EventSeries?>

    fun observeEditions(seriesId: String): Flow<List<EventEdition>>

    fun observeEdition(id: String): Flow<EventEdition?>

    fun observeStages(editionId: String): Flow<List<EventStage>>

    fun observeLimits(editionId: String): Flow<List<EventLimit>>

    fun observeLinks(editionId: String): Flow<List<EventLink>>

    fun observeLinkByExpenseId(expenseId: String): Flow<EventLink?>

    fun observeContributions(editionId: String): Flow<List<EventContribution>>

    suspend fun getTotals(editionId: String): EventTotals

    suspend fun getLinkedExpenses(editionId: String): List<Expense>

    /** Grava a série pessoal e a primeira edição na mesma transação. Visitante não precisa de conta. */
    suspend fun createPersonalSeries(
        name: String,
        recurrence: EventRecurrence,
        startsAt: Long,
        endsAt: Long,
        now: Long = System.currentTimeMillis(),
    ): EventSeries

    suspend fun updateSeries(
        series: EventSeries,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteSeries(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun createEdition(
        edition: EventEdition,
        now: Long = System.currentTimeMillis(),
    ): EventEdition

    suspend fun updateEdition(
        edition: EventEdition,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun closeEdition(
        id: String,
        now: Long = System.currentTimeMillis(),
    ): EventEdition

    suspend fun cancelEdition(
        id: String,
        now: Long = System.currentTimeMillis(),
    ): EventEdition

    suspend fun deleteEdition(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun openNextEdition(
        seriesId: String,
        now: Long = System.currentTimeMillis(),
    ): EventEdition

    suspend fun saveStage(
        stage: EventStage,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateStage(
        stage: EventStage,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteStage(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun saveLimit(
        editionId: String,
        kind: EventLimitKind,
        amountCents: Long,
        categoryId: String? = null,
        now: Long = System.currentTimeMillis(),
    ): EventLimit

    suspend fun updateLimit(
        limit: EventLimit,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteLimit(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun linkExpense(
        expenseId: String,
        editionId: String,
        stageId: String? = null,
        amountCents: Long? = null,
        now: Long = System.currentTimeMillis(),
    ): EventLink

    suspend fun unlinkExpense(expenseId: String)

    suspend fun saveContribution(
        contribution: EventContribution,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateContribution(
        contribution: EventContribution,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteContribution(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    /** Sair da família só desfaz o vínculo. A despesa permanece. */
    suspend fun unlinkFamily(familyId: String)
}
