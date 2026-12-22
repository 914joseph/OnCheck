package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.RecurrenceStatus
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.model.SharedExpenseRecorder
import kotlinx.coroutines.flow.Flow

data class CycleGenerationReport(
    val created: Int,
    val errorMessage: String?,
)

interface SharedExpenseRepository {
    fun observeExpenses(familyId: String): Flow<List<SharedExpense>>

    fun observeExpense(id: String): Flow<SharedExpense?>

    suspend fun saveExpense(
        expense: SharedExpense,
        now: Long = System.currentTimeMillis(),
    )

    /** Grava a despesa e o ciclo inicial na mesma transação. Sem ciclo, nada fica gravado. */
    suspend fun saveExpenseWithCycle(
        expense: SharedExpense,
        cycle: SharedExpenseCycle,
        actorUserId: String,
        now: Long = System.currentTimeMillis(),
        recorderMemberIds: Set<String> = emptySet(),
    )

    suspend fun updateExpense(
        expense: SharedExpense,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteExpense(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    fun observeCycles(expenseId: String): Flow<List<SharedExpenseCycle>>

    suspend fun saveCycle(
        cycle: SharedExpenseCycle,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateCycle(
        cycle: SharedExpenseCycle,
        now: Long = System.currentTimeMillis(),
    )

    /**
     * Grava `OPEN`, `OVERDUE` ou `PAID` com as regras do ciclo.
     * Só escreve quando o status muda. Ciclo pago não reabre.
     */
    suspend fun refreshCycleStatuses(now: Long = System.currentTimeMillis())

    /**
     * Cria o ciclo da competência que ainda não venceu, se a despesa mensal estiver ativa.
     * A segunda chamada não duplica. Falha volta na mensagem, sem apagar o que já existe.
     */
    suspend fun ensureUpcomingCycle(
        expenseId: String,
        now: Long = System.currentTimeMillis(),
    ): CycleGenerationReport

    /** Percorre as despesas mensais ativas. Uma falha não impede as outras. */
    suspend fun ensureUpcomingCycles(now: Long = System.currentTimeMillis()): CycleGenerationReport

    fun observeRecorders(expenseId: String): Flow<List<SharedExpenseRecorder>>

    /** Só o criador ativo, em despesa mensal de um paga por todos. */
    suspend fun updateRecordingPermission(
        expenseId: String,
        actorUserId: String,
        permission: RecordingPermission,
        memberIds: Set<String>,
        now: Long = System.currentTimeMillis(),
    )

    /** Pausar, retomar ou encerrar. Encerrada não volta. */
    suspend fun updateRecurrenceStatus(
        expenseId: String,
        actorUserId: String,
        status: RecurrenceStatus,
        now: Long = System.currentTimeMillis(),
    )

    fun observeShares(cycleId: String): Flow<List<Share>>

    /**
     * Dentre [memberIds], quem tem cota `PENDING` ainda não excluída.
     * Lista vazia não consulta o banco.
     */
    suspend fun memberIdsWithPendingShares(memberIds: Collection<String>): Set<String>

    /** Substitui as cotas do ciclo. A soma (ou o valor por pessoa) tem de fechar com a despesa. */
    suspend fun replaceShares(
        cycleId: String,
        shares: List<Share>,
        now: Long = System.currentTimeMillis(),
        creatorDisplayName: String = "",
    )

    fun observePayments(cycleId: String): Flow<List<Payment>>

    suspend fun savePayment(
        payment: Payment,
        now: Long = System.currentTimeMillis(),
    )

    /**
     * Um paga por todos: grava o pagamento, marca a cota de quem pagou como `PAID` e avisa os demais.
     * Falha desfaz pagamento, cotas, ciclo e notificação.
     */
    suspend fun recordOnePaysForAllPayment(
        cycleId: String,
        actorUserId: String,
        payerMemberId: String,
        paidAt: Long,
        receiptPhotoPath: String?,
        payerDisplayName: String,
        paymentId: String =
            java.util.UUID
                .randomUUID()
                .toString(),
        now: Long = System.currentTimeMillis(),
    ): Payment

    /**
     * Cada um paga a sua: o membro da sessão registra só a própria cota.
     * Falha desfaz pagamento, cota, ciclo e notificação.
     */
    suspend fun recordEachPaysOwnPayment(
        cycleId: String,
        actorUserId: String,
        paidAt: Long,
        receiptPhotoPath: String?,
        payerDisplayName: String,
        paymentId: String =
            java.util.UUID
                .randomUUID()
                .toString(),
        now: Long = System.currentTimeMillis(),
    ): Payment

    /**
     * Confere lembrete e prazo encerrado das despesas "cada um paga a sua".
     * Informe [familyId], [expenseId] ou os dois. Sem os dois, não consulta.
     */
    suspend fun refreshEachPaysOwnDeadlines(
        familyId: String? = null,
        expenseId: String? = null,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updatePayment(
        payment: Payment,
        now: Long = System.currentTimeMillis(),
    )
}
