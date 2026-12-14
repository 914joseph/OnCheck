package com.oncheck.app.domain.model

/** Caminho `<uid>/<arquivo>` do bucket de avatares. Recusa pasta extra e vazio. */
object AvatarPath {
    fun create(
        userId: String,
        fileName: String,
    ): String {
        val path = "$userId/$fileName"
        require(belongsTo(userId, path)) { "O caminho da foto é inválido." }
        return path
    }

    fun belongsTo(
        userId: String,
        path: String,
    ): Boolean {
        if (userId.isBlank() || userId.contains('/') || userId.contains('\\')) return false
        val prefix = "$userId/"
        if (!path.startsWith(prefix)) return false
        val fileName = path.removePrefix(prefix)
        return fileName.isNotEmpty() &&
            fileName != "." &&
            fileName != ".." &&
            !fileName.contains('/') &&
            !fileName.contains('\\')
    }
}
