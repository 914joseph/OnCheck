package com.oncheck.app.testing

import com.oncheck.app.domain.model.ExpenseShareCard
import com.oncheck.app.domain.repository.ExpenseImageShareStore

class FakeExpenseImageShareStore : ExpenseImageShareStore {
    var photoPath: String = "/cache/share/share-photo.jpg"
    var cardPath: String = "/cache/share/share-card.jpg"
    var photoError: String? = null
    var cardError: String? = null
    var lastPhotoSource: String? = null
    var lastCard: ExpenseShareCard? = null
    var clearStaleCount = 0

    override suspend fun preparePhoto(sourcePath: String): String {
        lastPhotoSource = sourcePath
        photoError?.let { throw IllegalStateException(it) }
        return photoPath
    }

    override suspend fun prepareCard(card: ExpenseShareCard): String {
        lastCard = card
        cardError?.let { throw IllegalStateException(it) }
        return cardPath
    }

    override suspend fun clearStale(now: Long) {
        clearStaleCount++
    }
}
