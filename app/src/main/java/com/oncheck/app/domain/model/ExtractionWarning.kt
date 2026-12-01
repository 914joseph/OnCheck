package com.oncheck.app.domain.model

enum class ExtractionWarning {
    OFFLINE_MODE,
    AMOUNT_NOT_IN_TEXT,
    DATE_IN_FUTURE,
    DATE_TOO_OLD,
    OCR_UNAVAILABLE,
}
