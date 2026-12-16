package com.oncheck.app.data.remote

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.storage.Storage
import javax.inject.Inject
import javax.inject.Singleton

/** Único lugar que cria o [SupabaseClient]. As fontes remotas pedem o cliente por aqui. */
@Singleton
class SupabaseClientProvider
    @Inject
    constructor(
        private val config: SupabaseConfig,
        @ApplicationContext private val context: Context,
    ) {
        val client: SupabaseClient by lazy {
            createSupabaseClient(
                supabaseUrl = config.url,
                supabaseKey = config.publishableKey,
            ) {
                // Os logs do SDK podem trazer o cabeçalho Authorization; ficam desligados.
                defaultLogLevel = LogLevel.NONE
                install(Auth) {
                    sessionManager = createSessionManager()
                    // O link de redefinição chega com ?code= na query. O fluxo implícito usa
                    // fragmento, e o Android descarta esse fragmento antes de abrir o app.
                    // Cadastro, login e reenvio passam redirect nulo para continuar na Site URL.
                    flowType = FlowType.PKCE
                    scheme = "oncheck"
                    host = "redefinir-senha"
                }
                install(Postgrest)
                install(Storage)
            }
        }

        private fun createSessionManager() =
            EncryptedSessionManager(
                preferences =
                    context.getSharedPreferences(EncryptedSessionManager.PREFERENCES_NAME, Context.MODE_PRIVATE),
                cipher = KeystoreSessionCipher(),
                legacyPreferences =
                    context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE),
            )
    }
