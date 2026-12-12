package com.oncheck.app.data.local

import android.content.Context
import com.oncheck.app.domain.repository.GuestModeStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Fica fora de [SyncPreferences]: apagar os dados locais não pode desfazer a escolha de visitante. */
@Singleton
class GuestModePreferences
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : GuestModeStore {
        private val preferences =
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        private val state = MutableStateFlow(preferences.getBoolean(KEY_CHOSEN, false))

        override val chosen: Flow<Boolean> = state

        override suspend fun markChosen() {
            if (state.value) return
            withContext(Dispatchers.IO) {
                // commit() e não apply(): a escolha não pode se perder num force-stop logo em seguida.
                preferences.edit().putBoolean(KEY_CHOSEN, true).commit()
            }
            state.value = true
        }

        private companion object {
            const val PREFERENCES_NAME = "oncheck_guest_mode"
            const val KEY_CHOSEN = "chosen"
        }
    }
