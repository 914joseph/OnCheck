package com.oncheck.app.domain.repository

/**
 * Manual é o consentimento para subir o que ainda não tem dono (botão e puxar para atualizar).
 * Automático só completa uma conta que já sincronizou neste aparelho, e baixa nos dois casos.
 */
enum class SyncMode { MANUAL, AUTOMATIC }
