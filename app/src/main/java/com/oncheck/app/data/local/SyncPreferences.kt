package com.oncheck.app.data.local

import android.content.Context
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

        fun clear() {
            preferences.edit().clear().apply()
        }

        private companion object {
            const val PREFERENCES_NAME = "oncheck_sync"
            const val KEY_LAST_SYNC_AT = "last_sync_at"
            const val KEY_SYNCED_CATEGORY_IDS = "synced_category_ids"
        }
    }
