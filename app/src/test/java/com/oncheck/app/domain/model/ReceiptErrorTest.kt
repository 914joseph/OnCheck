package com.oncheck.app.domain.model

import com.oncheck.app.data.remote.ReceiptAnalysisException
import com.oncheck.app.data.remote.toReceiptError
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class ReceiptErrorTest {
    @Test
    fun `maps io exception to no connection`() {
        assertEquals(ReceiptError.SEM_CONEXAO, IOException().toReceiptError())
    }

    @Test
    fun `maps wrapped io exception to no connection`() {
        val exception = IllegalStateException("Firebase request failed", IOException())

        assertEquals(ReceiptError.SEM_CONEXAO, exception.toReceiptError())
    }

    @Test
    fun `maps any other exception to unknown`() {
        assertEquals(ReceiptError.DESCONHECIDO, IllegalStateException("internal detail").toReceiptError())
    }

    @Test
    fun `maps receipt parsing failure to blocked content`() {
        val exception = ReceiptAnalysisException(ReceiptError.CONTEUDO_BLOQUEADO)

        assertEquals(ReceiptError.CONTEUDO_BLOQUEADO, exception.toReceiptError())
    }
}
