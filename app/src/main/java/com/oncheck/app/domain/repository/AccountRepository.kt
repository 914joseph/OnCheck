package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ReauthenticationProof

enum class DeleteAccountResult {
    /** Conta apagada no servidor e dados locais apagados; a sessão já está no modo visitante. */
    DELETED,

    /** A conta sumiu no servidor, mas a limpeza local ou a saída falhou. Não é sucesso completo. */
    SERVER_DELETED_LOCAL_FAILED,
}

interface AccountRepository {
    /**
     * Reautentica, apaga os objetos do usuário no Storage, exclui a conta no servidor, apaga os
     * dados locais e encerra a sessão. Falhas antes da exclusão remota não apagam nada no aparelho
     * e mantêm a sessão; falhas depois dela devolvem [DeleteAccountResult.SERVER_DELETED_LOCAL_FAILED].
     */
    suspend fun deleteAccount(proof: ReauthenticationProof): DeleteAccountResult
}
