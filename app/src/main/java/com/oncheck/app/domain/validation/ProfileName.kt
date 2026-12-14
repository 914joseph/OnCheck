package com.oncheck.app.domain.validation

enum class ProfileNameError {
    EMPTY,
    TOO_LONG,
}

/** Nome exibido no Perfil. A contagem é depois do trim, em caracteres UTF-16, como o restante do app. */
object ProfileName {
    const val MAX_LENGTH = 60

    fun normalize(raw: String): String = raw.trim()

    fun validate(raw: String): ProfileNameError? {
        val name = normalize(raw)
        return when {
            name.isEmpty() -> ProfileNameError.EMPTY
            name.length > MAX_LENGTH -> ProfileNameError.TOO_LONG
            else -> null
        }
    }
}
