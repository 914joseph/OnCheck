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
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.OpenEvent
import kotlinx.coroutines.flow.Flow

interface EventRepository {
    fun observePersonalSeries(): Flow<List<EventSeries>>

    fun observeFamilySeries(familyId: String): Flow<List<EventSeries>>

    /**
     * Eventos com edição aberta, prontos para receber uma nota: os pessoais e, quando [userId] é
     * membro ativo, os das famílias dele. Quem saiu não vê mais o evento da família.
     */
    fun observeOpenEvents(userId: String?): Flow<List<OpenEvent>>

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

    /** Grava a série da família e a primeira edição na mesma transação. Exige membro ativo. */
    suspend fun createFamilySeries(
        familyId: String,
        actorUserId: String,
        name: String,
        recurrence: EventRecurrence,
        startsAt: Long,
        endsAt: Long,
        now: Long = System.currentTimeMillis(),
    ): EventSeries

    suspend fun requireActiveMember(
        familyId: String,
        actorUserId: String,
    )

    /** Papel de quem é membro ativo da família, para decidir o que a tela oferece. */
    suspend fun familyRole(
        familyId: String,
        userId: String,
    ): FamilyRole?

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

    /**
     * Evento pessoal encerra sem conta. Evento da família exige [actorUserId] dono ou admin
     * ativo da família; os outros recebem recusa e nada muda.
     */
    suspend fun closeEdition(
        id: String,
        now: Long = System.currentTimeMillis(),
        actorUserId: String? = null,
    ): EventEdition

    /** Mesma regra de papel de [closeEdition]. */
    suspend fun cancelEdition(
        id: String,
        now: Long = System.currentTimeMillis(),
        actorUserId: String? = null,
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

    /**
     * Faz a etapa do evento da família apontar para a despesa compartilhada. Não copia valor:
     * a despesa é a fonte. Recusa etapa pessoal e despesa de outra família.
     */
    suspend fun attachSharedExpense(
        stageId: String,
        sharedExpenseId: String,
        now: Long = System.currentTimeMillis(),
    ): EventStage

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

    /**
     * [actorUserId] é quem inclui a nota. Em evento da família é ele quem publica a foto do
     * recibo; sem usuário (visitante) o evento da família nem aceita a nota.
     */
    suspend fun linkExpense(
        expenseId: String,
        editionId: String,
        stageId: String? = null,
        amountCents: Long? = null,
        now: Long = System.currentTimeMillis(),
        actorUserId: String? = null,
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

    /**
     * Desfaz todos os vínculos das edições da família, para quando a família inteira deixa de
     * valer. Na saída de um membro use [unlinkMember], senão o evento some para quem ficou.
     */
    suspend fun unlinkFamily(familyId: String)

    /**
     * Desfaz, nas edições da família, só os vínculos das despesas de [userId] que estão neste
     * aparelho, e retira da nuvem as fotos delas. As despesas ficam. Os outros membros continuam
     * vendo o evento e as fotos que ainda estão vinculadas.
     */
    suspend fun unlinkMember(
        familyId: String,
        userId: String,
    )
}
