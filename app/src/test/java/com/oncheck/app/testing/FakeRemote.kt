package com.oncheck.app.testing

import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException

/**
 * Base dos fakes remotos. Todo fake cobre os três cenários dos testes: sucesso (padrão), erro do
 * servidor ([failNextWith]) e sem rede ([offline]).
 *
 * Os fakes ficam em `src/test`: nada daqui entra no APK.
 */
abstract class FakeRemote {
    /** Com `true`, toda chamada falha com [RemoteError.NETWORK]. */
    var offline: Boolean = false

    /** Quantas chamadas chegaram ao fake, inclusive as que falharam. */
    var callCount: Int = 0
        private set

    private var nextFailure: RemoteError? = null

    /** Faz só a próxima chamada falhar com [error]. */
    fun failNextWith(error: RemoteError) {
        nextFailure = error
    }

    protected fun beforeCall() {
        callCount++
        if (offline) throw RemoteException(RemoteError.NETWORK)
        nextFailure?.let {
            nextFailure = null
            throw RemoteException(it)
        }
    }
}
