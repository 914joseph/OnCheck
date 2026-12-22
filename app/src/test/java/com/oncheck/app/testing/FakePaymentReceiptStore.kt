package com.oncheck.app.testing

import com.oncheck.app.domain.repository.PaymentReceiptStore

class FakePaymentReceiptStore : PaymentReceiptStore {
    private val files = linkedMapOf<String, ByteArray>()

    override suspend fun save(
        sourceUri: String,
        paymentId: String,
    ): String {
        files[paymentId] = sourceUri.encodeToByteArray()
        return localPath(paymentId)
    }

    override suspend fun delete(paymentId: String) {
        files.remove(paymentId)
    }

    override suspend fun deleteAll() {
        files.clear()
    }

    override fun localPath(paymentId: String): String = "/tmp/payments/$paymentId.jpg"

    override suspend fun exists(paymentId: String): Boolean = files.containsKey(paymentId)

    override suspend fun read(paymentId: String): ByteArray? = files[paymentId]?.copyOf()

    override suspend fun write(
        paymentId: String,
        bytes: ByteArray,
    ) {
        files[paymentId] = bytes.copyOf()
    }
}
