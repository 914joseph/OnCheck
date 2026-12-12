package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseWrite
import io.github.jan.supabase.postgrest.from
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabasePostgrestDataSource
    @Inject
    constructor(
        private val provider: SupabaseClientProvider,
    ) : RemoteDataSource {
        private val client get() = provider.client

        override suspend fun fetchCategories(): List<RemoteCategory> =
            remoteCall { client.from(CATEGORIES).select().decodeList<RemoteCategory>() }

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

        override suspend fun fetchExpenses(): List<RemoteExpense> =
            remoteCall { client.from(EXPENSES).select().decodeList<RemoteExpense>() }

        override suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>) {
            if (rows.isEmpty()) return
            remoteCall {
                client.from(EXPENSES).upsert(rows) {
                    onConflict = "id"
                }
            }
        }

        private companion object {
            const val CATEGORIES = "categories"
            const val EXPENSES = "expenses"
        }
    }
