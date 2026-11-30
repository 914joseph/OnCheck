package com.oncheck.app.domain.model

object CategoryRules {
    const val MAX_LABEL_LENGTH = 40

    /** Remove os espaços das pontas e valida. Lança IllegalArgumentException com mensagem para o usuário. */
    fun normalizeLabel(
        label: String,
        isDuplicate: Boolean,
    ): String {
        val normalizedLabel = label.trim()
        require(normalizedLabel.isNotEmpty()) { "Informe o nome da categoria." }
        require(normalizedLabel.length <= MAX_LABEL_LENGTH) {
            "O nome da categoria deve ter no máximo $MAX_LABEL_LENGTH caracteres."
        }
        require(!isDuplicate) { "Já existe uma categoria com esse nome." }
        return normalizedLabel
    }

    /** Categoria que recebe as despesas de [deletedId]: "Outros" se restar, senão a primeira diferente. */
    fun fallbackCategory(
        categories: List<ExpenseCategory>,
        deletedId: String,
    ): ExpenseCategory? =
        categories.firstOrNull { it.id == ExpenseCategory.OUTROS.id && it.id != deletedId }
            ?: categories.firstOrNull { it.id != deletedId }

    /** Só pode excluir se a categoria existe e não é a única. */
    fun canDelete(
        categories: List<ExpenseCategory>,
        deletedId: String,
    ): Boolean = categories.any { it.id == deletedId } && categories.size > 1

    /** Só pode editar as categorias criadas pelo usuário; as padrão têm o mesmo nome para todos. */
    fun canEdit(category: ExpenseCategory): Boolean = !category.isDefault
}
