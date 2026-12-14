package com.oncheck.app.domain.model

/**
 * Recorte quadrado dentro da imagem já decodificada.
 * [panX] e [panY] vão de 0 (início) a 1 (fim) no lado que sobra. Imagem quadrada ignora o pan.
 * O mesmo intervalo alimenta o alinhamento da prévia (0,5 é o centro).
 */
object AvatarCrop {
    fun square(
        width: Int,
        height: Int,
        panX: Float,
        panY: Float,
    ): AvatarCropRect {
        require(width > 0 && height > 0) { "A imagem não tem tamanho válido." }
        val side = minOf(width, height)
        val x = ((width - side) * panX.coerceIn(0f, 1f)).toInt().coerceIn(0, width - side)
        val y = ((height - side) * panY.coerceIn(0f, 1f)).toInt().coerceIn(0, height - side)
        return AvatarCropRect(x = x, y = y, side = side)
    }
}

data class AvatarCropRect(
    val x: Int,
    val y: Int,
    val side: Int,
)
