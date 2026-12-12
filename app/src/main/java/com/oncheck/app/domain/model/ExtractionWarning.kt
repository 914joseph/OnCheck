package com.oncheck.app.domain.model

enum class ExtractionWarning {
    LOCAL_FALLBACK,
    AMOUNT_NOT_IN_TEXT,
    DATE_IN_FUTURE,
    DATE_TOO_OLD,
    OCR_UNAVAILABLE,
}
