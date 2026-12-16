package com.oncheck.app.domain.repository

/** Avisa que uma escrita local commitou. Quem implementa decide se agenda sync. */
fun interface SyncTrigger {
    fun onLocalChange()

    companion object {
        val None: SyncTrigger = SyncTrigger { }
    }
}
