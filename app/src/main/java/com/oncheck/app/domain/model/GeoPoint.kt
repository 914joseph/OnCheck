package com.oncheck.app.domain.model

/** Um ponto na superfície da Terra, em graus. `Double` é o que o Location e o Address do Android entregam. */
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
) {
    init {
        require(latitude in -90.0..90.0) { "A latitude está fora do intervalo válido." }
        require(longitude in -180.0..180.0) { "A longitude está fora do intervalo válido." }
    }
}
