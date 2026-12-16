package com.oncheck.app.domain.remote

/** Tabelas do usuário no backend. O RLS limita as leituras às linhas do próprio dono. */
interface RemoteDataSource {
    suspend fun fetchCategories(): List<RemoteCategory>

    suspend fun upsertCategories(rows: List<RemoteCategoryWrite>)

    /** [deletedAt] é um instante ISO-8601 em UTC. */
    suspend fun markCategoryDeleted(
        ownerId: String,
        id: String,
        deletedAt: String,
    )

    suspend fun fetchExpenses(): List<RemoteExpense>

    suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>)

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
}
