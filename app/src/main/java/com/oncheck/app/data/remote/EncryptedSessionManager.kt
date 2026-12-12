package com.oncheck.app.data.remote

import android.content.SharedPreferences
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.Base64
import io.github.jan.supabase.auth.SessionManager as SdkSessionManager

/**
 * Guarda a sessão do SDK cifrada. O padrão do SDK grava o JSON com `access_token` e
 * `refresh_token` em texto puro nas `SharedPreferences`; aqui o arquivo só tem o texto cifrado.
 *
 * [legacyPreferences] é onde o SDK guardava a sessão antes desta classe existir: se houver uma
 * sessão lá, ela é migrada para o formato cifrado e apagada, para a pessoa não ser deslogada e para
 * o token em texto puro não ficar no aparelho.
 */
class EncryptedSessionManager(
    private val preferences: SharedPreferences,
    private val cipher: SessionCipher,
    private val legacyPreferences: SharedPreferences? = null,
) : SdkSessionManager {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

    override suspend fun saveSession(session: UserSession) {
        withContext(Dispatchers.IO) {
            store(session)
            legacyPreferences?.edit()?.remove(LEGACY_KEY)?.commit()
        }
    }

    override suspend fun loadSession(): UserSession =
        loadSessionOrNull() ?: throw IllegalStateException("Nenhuma sessão guardada.")

    override suspend fun loadSessionOrNull(): UserSession? =
        withContext(Dispatchers.IO) {
            val stored = preferences.getString(KEY_SESSION, null)
            if (stored != null) {
                readEncrypted(stored)
            } else {
                migrateLegacy()
            }
        }

    override suspend fun deleteSession() {
        withContext(Dispatchers.IO) {
            preferences.edit().remove(KEY_SESSION).commit()
            legacyPreferences?.edit()?.remove(LEGACY_KEY)?.commit()
        }
    }

    private fun store(session: UserSession) {
        val plain = json.encodeToString(UserSession.serializer(), session).encodeToByteArray()
        val encoded = Base64.getEncoder().encodeToString(cipher.encrypt(plain))
        // commit() e não apply(): a sessão precisa estar em disco se o processo for morto logo depois.
        check(preferences.edit().putString(KEY_SESSION, encoded).commit()) {
            "Não foi possível gravar a sessão."
        }
    }

    private fun readEncrypted(stored: String): UserSession? =
        try {
            val plain = cipher.decrypt(Base64.getDecoder().decode(stored))
            json.decodeFromString(UserSession.serializer(), plain.decodeToString())
        } catch (e: Exception) {
            // Chave invalidada ou dado corrompido: a pessoa volta a ser visitante e entra de novo.
            preferences.edit().remove(KEY_SESSION).commit()
            null
        }

    private fun migrateLegacy(): UserSession? {
        val legacy = legacyPreferences?.getString(LEGACY_KEY, null) ?: return null
        val session =
            try {
                json.decodeFromString(UserSession.serializer(), legacy)
            } catch (e: Exception) {
                null
            }
        if (session != null) store(session)
        legacyPreferences.edit().remove(LEGACY_KEY).commit()
        return session
    }

    companion object {
        const val PREFERENCES_NAME = "oncheck_session"
        const val KEY_SESSION = "session"

        /** Chave que o `SettingsSessionManager` do SDK usa nas preferências padrão do app. */
        const val LEGACY_KEY = "session"
    }
}
