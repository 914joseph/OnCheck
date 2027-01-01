package com.oncheck.app.testing

import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeEventExpensePhotoRepository : EventExpensePhotoRepository {
    val published = mutableListOf<Expense>()
    val retracted = mutableListOf<String>()
    val syncedWith = mutableListOf<Pair<String, String>>()
    val downloads = mutableListOf<EventExpenseSnapshot>()
    val cachedPhotos = mutableMapOf<String, String>()
    val downloadedPhotos = mutableMapOf<String, String>()
    var failPublish: Exception? = null

    private val foreign = MutableStateFlow<Map<String, List<EventExpenseSnapshot>>>(emptyMap())

    /** Nota de outro membro incluída na edição: este aparelho só conhece o instantâneo. */
    fun seedForeign(
        editionId: String,
        vararg snapshots: EventExpenseSnapshot,
    ) {
        foreign.value = foreign.value + (editionId to snapshots.toList())
    }

    override suspend fun publish(
        link: EventLink,
        expense: Expense,
        familyId: String,
        actorUserId: String,
    ) {
        failPublish?.let { throw it }
        published += expense
    }

    override suspend fun retract(
        expenseId: String,
        familyId: String,
    ) {
        retracted += expenseId
    }

    override suspend fun sync(
        familyId: String,
        actorUserId: String,
    ) {
        syncedWith += familyId to actorUserId
    }

    override suspend fun foreignCents(editionId: String): List<Long> =
        foreign.value[editionId].orEmpty().map { it.amountCents }

    override fun observeForeign(editionId: String) = foreign.map { it[editionId].orEmpty() }

    override suspend fun cachedPhotoPath(snapshot: EventExpenseSnapshot): String? = cachedPhotos[snapshot.expenseId]

    override suspend fun downloadPhoto(snapshot: EventExpenseSnapshot): String? {
        downloads += snapshot
        return downloadedPhotos[snapshot.expenseId]
    }
}
