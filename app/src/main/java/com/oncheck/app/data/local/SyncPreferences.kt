package com.oncheck.app.data.local

import android.content.Context
import com.oncheck.app.domain.model.SyncConflict
import com.oncheck.app.domain.model.SyncWinner
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Guarda apenas o horário da última sincronização; os dados em si ficam no Room. */
@Singleton
class SyncPreferences
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) {
        private val preferences =
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

        fun lastSyncAt(): Long? = preferences.getLong(KEY_LAST_SYNC_AT, 0L).takeIf { it > 0L }

        fun setLastSyncAt(value: Long) {
            preferences.edit().putLong(KEY_LAST_SYNC_AT, value).apply()
        }

        /** Categorias que existiam na última sincronização concluída. */
        fun syncedCategoryIds(): Set<String> =
            preferences.getStringSet(KEY_SYNCED_CATEGORY_IDS, emptySet()).orEmpty().toSet()

        fun setSyncedCategoryIds(ids: Set<String>) {
            preferences.edit().putStringSet(KEY_SYNCED_CATEGORY_IDS, ids).apply()
        }

        /** A pessoa já autorizou subir os dados deste aparelho (sync manual concluído). */
        fun uploadsEnabled(): Boolean = preferences.getBoolean(KEY_UPLOADS_ENABLED, false)

        fun setUploadsEnabled() {
            preferences.edit().putBoolean(KEY_UPLOADS_ENABLED, true).apply()
        }

        fun categoryCursor(): String? = preferences.getString(KEY_CATEGORY_CURSOR, null)

        fun setCategoryCursor(value: String?) {
            preferences.edit().putString(KEY_CATEGORY_CURSOR, value).apply()
        }

        fun expenseCursor(): String? = preferences.getString(KEY_EXPENSE_CURSOR, null)

        fun setExpenseCursor(value: String?) {
            preferences.edit().putString(KEY_EXPENSE_CURSOR, value).apply()
        }

        fun conflicts(): List<SyncConflict> {
            val raw = preferences.getString(KEY_CONFLICTS, null) ?: return emptyList()
            return raw.lineSequence().mapNotNull(::parseConflict).toList()
        }

        fun addConflicts(items: List<SyncConflict>) {
            if (items.isEmpty()) return
            val kept = (conflicts() + items).takeLast(MAX_CONFLICTS)
            preferences.edit().putString(KEY_CONFLICTS, kept.joinToString("\n", transform = ::formatConflict)).apply()
        }

        fun clear() {
            preferences.edit().clear().apply()
        }

        private fun formatConflict(conflict: SyncConflict): String =
            listOf(
                conflict.entity,
                conflict.id,
                conflict.localUpdatedAt.toString(),
                conflict.remoteUpdatedAt.toString(),
                conflict.winner.name,
            ).joinToString("\t")

        private fun parseConflict(line: String): SyncConflict? {
            val parts = line.split('\t')
            if (parts.size != 5) return null
            val localUpdatedAt = parts[2].toLongOrNull() ?: return null
            val remoteUpdatedAt = parts[3].toLongOrNull() ?: return null
            val winner = runCatching { SyncWinner.valueOf(parts[4]) }.getOrNull() ?: return null
            return SyncConflict(parts[0], parts[1], localUpdatedAt, remoteUpdatedAt, winner)
        }

        private companion object {
            const val PREFERENCES_NAME = "oncheck_sync"
            const val KEY_LAST_SYNC_AT = "last_sync_at"
            const val KEY_SYNCED_CATEGORY_IDS = "synced_category_ids"
            const val KEY_UPLOADS_ENABLED = "uploads_enabled"
            const val KEY_CATEGORY_CURSOR = "category_cursor"
            const val KEY_EXPENSE_CURSOR = "expense_cursor"
            const val KEY_CONFLICTS = "conflicts"
            const val MAX_CONFLICTS = 50
        }
    }
