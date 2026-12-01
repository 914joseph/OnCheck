package com.oncheck.app.domain.model

open class ReceiptAnalysisFailure(
    val receiptError: ReceiptError,
    cause: Throwable? = null,
) : Exception(cause)
