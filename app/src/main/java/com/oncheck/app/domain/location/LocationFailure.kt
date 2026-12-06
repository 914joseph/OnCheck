package com.oncheck.app.domain.location

/** O que impediu obter um local. Cada valor tem a própria mensagem em strings.xml. */
enum class LocationFailure {
    PERMISSION_DENIED,
    LOCATION_DISABLED,
    LOCATION_TIMEOUT,
    ADDRESS_UNAVAILABLE,
    ADDRESS_NOT_FOUND,
    UNKNOWN,
}

/** Falha que a seção de local sabe explicar para a pessoa. */
class LocationException(
    val failure: LocationFailure,
) : Exception(failure.name)
