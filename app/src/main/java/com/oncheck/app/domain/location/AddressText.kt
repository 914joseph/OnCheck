package com.oncheck.app.domain.location

/** Monta o texto de um local a partir do que o Geocoder devolve. */
object AddressText {
    /**
     * A primeira linha do Geocoder; sem ela, as partes que não estão vazias, sem repetição, separadas
     * por vírgula. Nulo quando não há o que mostrar.
     */
    fun from(
        line: String?,
        vararg parts: String?,
    ): String? {
        line?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
        val filled = parts.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.distinct()
        return filled.takeIf(List<String>::isNotEmpty)?.joinToString(", ")
    }
}
