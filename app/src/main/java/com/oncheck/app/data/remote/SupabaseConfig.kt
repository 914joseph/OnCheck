package com.oncheck.app.data.remote

/** Endereço e chave pública do projeto. Nunca coloque aqui a senha do banco nem a `service_role`. */
data class SupabaseConfig(
    val url: String,
    val publishableKey: String,
)
