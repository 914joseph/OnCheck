package com.oncheck.app.domain.model

enum class ReceiptError(
    val userMessage: String,
) {
    SEM_CONEXAO("Sem internet. Conecte-se e tente de novo, ou preencha manualmente."),
    LIMITE_DE_USO("A IA atingiu o limite de uso. Tente mais tarde ou preencha manualmente."),
    CONTEUDO_BLOQUEADO("A IA não conseguiu analisar esta imagem. Tente outra foto."),
    TEMPO_ESGOTADO("A análise demorou demais. Tente de novo."),
    DESCONHECIDO("Não foi possível analisar o recibo."),
}
