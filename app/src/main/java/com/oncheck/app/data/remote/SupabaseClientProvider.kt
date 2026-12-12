package com.oncheck.app.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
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
    ) {
        val client: SupabaseClient by lazy {
            createSupabaseClient(
                supabaseUrl = config.url,
                supabaseKey = config.publishableKey,
            ) {
                // Os logs do SDK podem trazer o cabeçalho Authorization; ficam desligados.
                defaultLogLevel = LogLevel.NONE
                install(Auth)
                install(Postgrest)
                install(Storage)
            }
        }
    }
