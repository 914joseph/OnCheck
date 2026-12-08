package com.oncheck.app.domain.repository

/** Grava texto CSV em um destino escolhido pelo usuário (como um URI do Storage Access Framework). */
interface CsvWriter {
    suspend fun write(
        destinationUri: String,
        content: String,
    )
}
