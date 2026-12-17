package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.GoogleAccountProfile
import com.oncheck.app.domain.model.GoogleProfileClaims
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * O GoTrue grava o claim `name` em `name` e `full_name`, e o claim `picture` em `picture` e
 * `avatar_url`, na `identity_data` da identidade Google. `user_metadata` não serve: numa conta
 * que nasceu com e-mail, o nome do vínculo fica na identidade, e a pessoa pode editar o metadata.
 */
internal fun JsonObject.toGoogleAccountProfile(): GoogleAccountProfile =
    GoogleProfileClaims.parse(
        name = stringOrNull("name"),
        fullName = stringOrNull("full_name"),
        picture = stringOrNull("picture"),
        avatarUrl = stringOrNull("avatar_url"),
    )

private fun JsonObject.stringOrNull(key: String): String? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (!primitive.isString) return null
    return primitive.content
}
