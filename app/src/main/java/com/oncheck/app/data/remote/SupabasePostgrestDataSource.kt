package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseShareCreated
import com.oncheck.app.domain.remote.RemoteExpenseShareCurrent
import com.oncheck.app.domain.remote.RemoteExpenseShareResolution
import com.oncheck.app.domain.remote.RemoteExpenseShareRevoked
import com.oncheck.app.domain.remote.RemoteExpenseShareSnapshot
import com.oncheck.app.domain.remote.RemoteExpenseWrite
import com.oncheck.app.domain.remote.RemoteFamilyInviteResolution
import com.oncheck.app.domain.remote.RemoteFamilyMemberWrite
import com.oncheck.app.domain.remote.RemoteFamilyWrite
import com.oncheck.app.domain.remote.RemoteProfile
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabasePostgrestDataSource
    @Inject
    constructor(
        private val provider: SupabaseClientProvider,
    ) : RemoteDataSource {
        private val client get() = provider.client

        override suspend fun fetchCategories(updatedAfter: String?): List<RemoteCategory> =
            remoteCall {
                client
                    .from(CATEGORIES)
                    .select {
                        filter {
                            if (updatedAfter != null) gt("updated_at", updatedAfter)
                        }
                    }.decodeList()
            }

        override suspend fun upsertCategories(rows: List<RemoteCategoryWrite>) {
            if (rows.isEmpty()) return
            remoteCall {
                client.from(CATEGORIES).upsert(rows) {
                    onConflict = "owner_id,id"
                }
            }
        }

        override suspend fun markCategoryDeleted(
            ownerId: String,
            id: String,
            deletedAt: String,
        ) {
            remoteCall {
                client.from(CATEGORIES).update({ set("deleted_at", deletedAt) }) {
                    filter {
                        eq("owner_id", ownerId)
                        eq("id", id)
                    }
                }
            }
        }

        override suspend fun fetchExpenses(updatedAfter: String?): List<RemoteExpense> =
            remoteCall {
                client
                    .from(EXPENSES)
                    .select {
                        filter {
                            if (updatedAfter != null) gt("updated_at", updatedAfter)
                        }
                    }.decodeList()
            }

        override suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>): List<RemoteExpense> {
            if (rows.isEmpty()) return emptyList()
            return remoteCall {
                client
                    .from(EXPENSES)
                    .upsert(rows) {
                        onConflict = "id"
                    }.decodeList()
            }
        }

        override suspend fun fetchProfile(userId: String): RemoteProfile? =
            remoteCall {
                client
                    .from(PROFILES)
                    .select(Columns.list("id", "display_name", "avatar_path")) {
                        filter { eq("id", userId) }
                    }.decodeList<RemoteProfile>()
                    .firstOrNull()
            }

        override suspend fun insertProfile(profile: RemoteProfile) {
            remoteCall { client.from(PROFILES).insert(profile) }
        }

        override suspend fun updateProfileDisplayName(
            userId: String,
            displayName: String,
        ) {
            remoteCall {
                client.from(PROFILES).update({ set("display_name", displayName) }) {
                    filter { eq("id", userId) }
                }
            }
        }

        override suspend fun updateProfileAvatarPath(
            userId: String,
            avatarPath: String,
        ) {
            remoteCall {
                client.from(PROFILES).update({ set("avatar_path", avatarPath) }) {
                    filter { eq("id", userId) }
                }
            }
        }

        override suspend fun deleteAccount() =
            remoteCall {
                client.postgrest.rpc(DELETE_ACCOUNT)
                Unit
            }

        override suspend fun resolveFamilyInvite(
            code: String,
            action: String,
        ): RemoteFamilyInviteResolution =
            remoteCall {
                client.postgrest
                    .rpc(
                        RESOLVE_FAMILY_INVITE,
                        buildJsonObject {
                            put("invite_code", code)
                            put("action", action)
                        },
                    ).decodeList<RemoteFamilyInviteResolution>()
                    .firstOrNull()
                    ?: RemoteFamilyInviteResolution(outcome = "NOT_FOUND")
            }

        override suspend fun upsertFamilies(rows: List<RemoteFamilyWrite>) {
            if (rows.isEmpty()) return
            remoteCall { client.from(FAMILIES).upsert(rows) }
        }

        override suspend fun upsertFamilyMembers(rows: List<RemoteFamilyMemberWrite>) {
            if (rows.isEmpty()) return
            remoteCall { client.from(FAMILY_MEMBERS).upsert(rows) }
        }

        override suspend fun createExpenseShare(
            expenseId: String,
            token: String,
            snapshot: RemoteExpenseShareSnapshot,
        ): RemoteExpenseShareCreated =
            remoteCall {
                client.postgrest
                    .rpc(
                        CREATE_EXPENSE_SHARE,
                        buildJsonObject {
                            put("p_expense_id", expenseId)
                            put("p_token", token)
                            put(
                                "p_snapshot",
                                Json.encodeToJsonElement(RemoteExpenseShareSnapshot.serializer(), snapshot),
                            )
                        },
                    ).decodeList<RemoteExpenseShareCreated>()
                    .first()
            }

        override suspend fun revokeExpenseShare(expenseId: String): String? =
            remoteCall {
                client.postgrest
                    .rpc(
                        REVOKE_EXPENSE_SHARE,
                        buildJsonObject { put("p_expense_id", expenseId) },
                    ).decodeList<RemoteExpenseShareRevoked>()
                    .firstOrNull()
                    ?.token
            }

        override suspend fun currentExpenseShare(expenseId: String): RemoteExpenseShareCurrent? =
            remoteCall {
                client.postgrest
                    .rpc(
                        CURRENT_EXPENSE_SHARE,
                        buildJsonObject { put("p_expense_id", expenseId) },
                    ).decodeList<RemoteExpenseShareCurrent>()
                    .firstOrNull()
                    ?.takeIf { !it.token.isNullOrBlank() }
            }

        override suspend fun resolveExpenseShare(token: String): RemoteExpenseShareResolution =
            remoteCall {
                client.postgrest
                    .rpc(
                        RESOLVE_EXPENSE_SHARE,
                        buildJsonObject { put("p_token", token) },
                    ).decodeList<RemoteExpenseShareResolution>()
                    .firstOrNull()
                    ?: RemoteExpenseShareResolution(outcome = "NOT_FOUND")
            }

        private companion object {
            const val DELETE_ACCOUNT = "delete_account"
            const val RESOLVE_FAMILY_INVITE = "resolve_family_invite"
            const val CREATE_EXPENSE_SHARE = "create_expense_share"
            const val REVOKE_EXPENSE_SHARE = "revoke_expense_share"
            const val CURRENT_EXPENSE_SHARE = "current_expense_share"
            const val RESOLVE_EXPENSE_SHARE = "resolve_expense_share"
            const val CATEGORIES = "categories"
            const val EXPENSES = "expenses"
            const val PROFILES = "profiles"
            const val FAMILIES = "families"
            const val FAMILY_MEMBERS = "family_members"
        }
    }
