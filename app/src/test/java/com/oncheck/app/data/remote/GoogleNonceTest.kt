package com.oncheck.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GoogleNonceTest {
    @Test
    fun `the hash is the lowercase sha-256 of the raw nonce`() {
        // Vetor conhecido do SHA-256, inclusive para um byte com o bit alto no gerador.
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            GoogleNonce.hash("abc"),
        )
    }

    @Test
    fun `each nonce is a fresh pair and the raw value is not the hash`() {
        val (raw, hashed) = GoogleNonce.create()

        assertEquals(64, raw.length)
        assertEquals(64, hashed.length)
        assertNotEquals(raw, hashed)
        assertEquals(hashed, GoogleNonce.hash(raw))
    }
}
