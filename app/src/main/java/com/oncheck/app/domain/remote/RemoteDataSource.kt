package com.oncheck.app.domain.remote

/** Tabelas do usuário no backend. O RLS limita as leituras às linhas do próprio dono. */
interface RemoteDataSource {
    /** Todas as linhas visíveis. Atalho de [fetchCategories] sem cursor. */
    suspend fun fetchCategories(): List<RemoteCategory> = fetchCategories(updatedAfter = null)

    /**
     * [updatedAfter] é um `timestamptz` ISO-8601 devolvido pelo servidor.
     * `null` lê todas as linhas visíveis; senão, só `updated_at` estritamente maior.
     */
    suspend fun fetchCategories(updatedAfter: String?): List<RemoteCategory>

    suspend fun upsertCategories(rows: List<RemoteCategoryWrite>)

    /** [deletedAt] é um instante ISO-8601 em UTC. */
    suspend fun markCategoryDeleted(
        ownerId: String,
        id: String,
        deletedAt: String,
    )

    /** Todas as linhas visíveis. Atalho de [fetchExpenses] sem cursor. */
    suspend fun fetchExpenses(): List<RemoteExpense> = fetchExpenses(updatedAfter = null)

    /** Mesma regra de [fetchCategories]. */
    suspend fun fetchExpenses(updatedAfter: String?): List<RemoteExpense>

    /**
     * Grava as despesas e devolve as linhas como o servidor as persistiu, inclusive o
     * `updated_at` carimbado lá. Lista vazia quando [rows] é vazia.
     */
    suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>): List<RemoteExpense>

    /** `null` quando a pessoa ainda não tem linha em `profiles`. */
    suspend fun fetchProfile(userId: String): RemoteProfile?

    suspend fun insertProfile(profile: RemoteProfile)

    /** Não mexe em `avatar_path`. */
    suspend fun updateProfileDisplayName(
        userId: String,
        displayName: String,
    )

    /** Não mexe em `display_name`. */
    suspend fun updateProfileAvatarPath(
        userId: String,
        avatarPath: String,
    )

    /**
     * Exclui a conta aberta e as linhas dela no servidor. A RPC usa o `auth.uid()` da sessão;
     * não recebe id de usuário. Os objetos do Storage precisam ser apagados antes.
     */
    suspend fun deleteAccount()

    /**
     * Lê ou responde um convite sem `select` em `family_invites`. O padrão devolve convite
     * inexistente, para um fake que ainda não simula a RPC.
     */
    suspend fun resolveFamilyInvite(
        code: String,
        action: String,
    ): RemoteFamilyInviteResolution = RemoteFamilyInviteResolution(outcome = "NOT_FOUND")

    /**
     * Publica a família para o RLS do Storage. O padrão ignora, para um fake que ainda não
     * simula essas tabelas. Não substitui o motor de sync.
     */
    suspend fun upsertFamilies(rows: List<RemoteFamilyWrite>) = Unit

    suspend fun upsertFamilyMembers(rows: List<RemoteFamilyMemberWrite>) = Unit

    /**
     * Mudança de situação de um membro que já existe no servidor: sair ou ser removido. Vai como
     * UPDATE, e não como upsert, porque a policy de insert só aceita membro ativo.
     */
    suspend fun updateFamilyMemberStatus(
        memberId: String,
        status: String,
        updatedAt: String,
    ) = Unit

    suspend fun createExpenseShare(
        expenseId: String,
        token: String,
        snapshot: RemoteExpenseShareSnapshot,
    ): RemoteExpenseShareCreated = throw RemoteException(RemoteError.UNKNOWN)

    suspend fun revokeExpenseShare(expenseId: String): String? = null

    suspend fun currentExpenseShare(expenseId: String): RemoteExpenseShareCurrent? = null

    suspend fun resolveExpenseShare(token: String): RemoteExpenseShareResolution =
        RemoteExpenseShareResolution(outcome = "NOT_FOUND")

    /** Séries da família visíveis pelo RLS. O padrão devolve lista vazia. */
    suspend fun fetchEventSeries(familyId: String): List<RemoteEventSeries> = emptyList()

    suspend fun upsertEventSeries(rows: List<RemoteEventSeriesWrite>) = Unit

    /** Edições das séries informadas. Lista vazia não consulta o servidor. */
    suspend fun fetchEventEditions(seriesIds: List<String>): List<RemoteEventEdition> = emptyList()

    suspend fun upsertEventEditions(rows: List<RemoteEventEditionWrite>) = Unit

    suspend fun fetchEventStages(editionIds: List<String>): List<RemoteEventStage> = emptyList()

    suspend fun upsertEventStages(rows: List<RemoteEventStageWrite>) = Unit

    suspend fun fetchEventLimits(editionIds: List<String>): List<RemoteEventLimit> = emptyList()

    suspend fun upsertEventLimits(rows: List<RemoteEventLimitWrite>) = Unit

    suspend fun fetchEventLinks(editionIds: List<String>): List<RemoteEventLink> = emptyList()

    suspend fun upsertEventLinks(rows: List<RemoteEventLinkWrite>) = Unit

    suspend fun fetchEventContributions(editionIds: List<String>): List<RemoteEventContribution> = emptyList()

    suspend fun upsertEventContributions(rows: List<RemoteEventContributionWrite>) = Unit

    /** Instantâneos das despesas incluídas nos eventos da família, inclusive os já desfeitos. */
    suspend fun fetchEventExpensePhotos(familyId: String): List<RemoteEventExpensePhoto> = emptyList()

    suspend fun upsertEventExpensePhotos(rows: List<RemoteEventExpensePhotoWrite>) = Unit

    suspend fun deleteEventExpensePhoto(expenseId: String) = Unit
}
