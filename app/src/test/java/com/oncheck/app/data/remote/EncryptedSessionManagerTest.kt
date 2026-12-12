package com.oncheck.app.data.remote

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jan.supabase.auth.user.UserInfo
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EncryptedSessionManagerTest {
    private lateinit var preferences: SharedPreferences
    private lateinit var legacyPreferences: SharedPreferences

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        preferences = context.getSharedPreferences("test_session", Context.MODE_PRIVATE)
        legacyPreferences = context.getSharedPreferences("test_legacy", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        legacyPreferences.edit().clear().commit()
    }

    @Test
    fun `a saved session is loaded back`() =
        runBlocking {
            val manager = newManager()

            manager.saveSession(sample)

            assertEquals(sample, newManager().loadSessionOrNull())
        }

    @Test
    fun `the stored text has no token nor e-mail in plain text`() =
        runBlocking {
            newManager().saveSession(sample)

            val stored = preferences.all.values.joinToString { it.toString() }
            assertTrue(stored.isNotBlank())
            listOf(ACCESS_TOKEN, REFRESH_TOKEN, EMAIL, "access_token", "refresh_token").forEach {
                assertFalse("o arquivo não pode conter \"$it\"", stored.contains(it))
            }
        }

    @Test
    fun `loading without a stored session fails the strict call`() =
        runBlocking {
            try {
                newManager().loadSession()
                fail("esperava exceção")
            } catch (expected: IllegalStateException) {
                assertNull(newManager().loadSessionOrNull())
            }
        }

    @Test
    fun `nothing stored means no session`() =
        runBlocking {
            assertNull(newManager().loadSessionOrNull())
        }

    @Test
    fun `deleting the session clears it`() =
        runBlocking {
            val manager = newManager()
            manager.saveSession(sample)

            manager.deleteSession()

            assertNull(manager.loadSessionOrNull())
            assertTrue(preferences.all.isEmpty())
        }

    @Test
    fun `a corrupted entry is discarded and reads as no session`() =
        runBlocking {
            preferences.edit().putString(EncryptedSessionManager.KEY_SESSION, "lixo!!").commit()

            assertNull(newManager().loadSessionOrNull())
            assertFalse(preferences.contains(EncryptedSessionManager.KEY_SESSION))
        }

    @Test
    fun `an entry the cipher cannot decrypt is discarded`() =
        runBlocking {
            newManager().saveSession(sample)

            val loaded = newManager(cipher = ReversingCipher(failOnDecrypt = true)).loadSessionOrNull()

            assertNull(loaded)
            assertFalse(preferences.contains(EncryptedSessionManager.KEY_SESSION))
        }

    @Test
    fun `a legacy plain text session is migrated and removed`() =
        runBlocking {
            legacyPreferences
                .edit()
                .putString(EncryptedSessionManager.LEGACY_KEY, Json.encodeToString(UserSession.serializer(), sample))
                .commit()
            val manager = newManager(withLegacy = true)

            val loaded = manager.loadSessionOrNull()

            assertEquals(sample, loaded)
            assertFalse(legacyPreferences.contains(EncryptedSessionManager.LEGACY_KEY))
            assertNotNull(preferences.getString(EncryptedSessionManager.KEY_SESSION, null))
            assertEquals(sample, newManager(withLegacy = true).loadSessionOrNull())
        }

    @Test
    fun `an unreadable legacy session is dropped`() =
        runBlocking {
            legacyPreferences.edit().putString(EncryptedSessionManager.LEGACY_KEY, "{nao e json").commit()

            assertNull(newManager(withLegacy = true).loadSessionOrNull())
            assertFalse(legacyPreferences.contains(EncryptedSessionManager.LEGACY_KEY))
        }

    @Test
    fun `saving removes any legacy plain text copy`() =
        runBlocking {
            legacyPreferences.edit().putString(EncryptedSessionManager.LEGACY_KEY, "antigo").commit()

            newManager(withLegacy = true).saveSession(sample)

            assertFalse(legacyPreferences.contains(EncryptedSessionManager.LEGACY_KEY))
        }

    private fun newManager(
        cipher: SessionCipher = ReversingCipher(),
        withLegacy: Boolean = false,
    ) = EncryptedSessionManager(
        preferences = preferences,
        cipher = cipher,
        legacyPreferences = legacyPreferences.takeIf { withLegacy },
    )

    private val sample =
        UserSession(
            accessToken = ACCESS_TOKEN,
            refreshToken = REFRESH_TOKEN,
            expiresIn = 3_600,
            tokenType = "bearer",
            user = UserInfo(aud = "authenticated", id = "user-1", email = EMAIL),
        )

    /** Não é criptografia: só garante que o texto gravado não é o JSON da sessão. */
    private class ReversingCipher(
        private val failOnDecrypt: Boolean = false,
    ) : SessionCipher {
        override fun encrypt(plain: ByteArray): ByteArray = MAGIC + plain.reversedArray()

        override fun decrypt(encrypted: ByteArray): ByteArray {
            check(!failOnDecrypt) { "chave invalidada" }
            check(encrypted.size > MAGIC.size && encrypted.take(MAGIC.size) == MAGIC.toList()) { "dado inválido" }
            return encrypted.copyOfRange(MAGIC.size, encrypted.size).reversedArray()
        }
    }

    private companion object {
        val MAGIC = "ENC".encodeToByteArray()
        const val ACCESS_TOKEN = "access-secret-123"
        const val REFRESH_TOKEN = "refresh-secret-456"
        const val EMAIL = "pessoa@example.test"
    }
}
