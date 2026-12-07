package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ExpenseLocation

interface MapOpener {
    /** Abre o local no app de mapas do aparelho. */
    fun open(location: ExpenseLocation): MapOpenResult
}

enum class MapOpenResult {
    OPENED,
    NO_MAP_APP,
}
