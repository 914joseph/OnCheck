package com.oncheck.app.domain.remote

/** Falhas que o app sabe explicar. [message] é o texto padrão em português para cada uma. */
enum class RemoteError(
    val message: String,
) {
    INVALID_CREDENTIALS("E-mail ou senha incorretos."),
    EMAIL_ALREADY_USED("Este e-mail já está cadastrado."),
    WEAK_PASSWORD("A senha é muito fraca. Use uma senha mais forte."),
    EMAIL_NOT_CONFIRMED("Confirme seu e-mail antes de entrar."),
    INVALID_EMAIL("O servidor não aceitou este e-mail. Confira o endereço."),
    EMAIL_NOT_AUTHORIZED("O servidor não pode enviar e-mail para este endereço."),
    RATE_LIMITED("Muitas tentativas. Aguarde um pouco e tente de novo."),
    SIGNUP_DISABLED("O cadastro de novas contas está desativado no momento."),
    SESSION_EXPIRED("Sua sessão expirou. Entre novamente."),
    NOT_AUTHENTICATED("Entre na sua conta para continuar."),
    PERMISSION_DENIED("Você não tem permissão para esta operação."),
    NOT_FOUND("Não encontramos o item solicitado."),
    CONFLICT("Os dados conflitam com o que já existe na nuvem."),
    NETWORK("Sem conexão com o servidor. Verifique a internet e tente de novo."),
    SERVER_UNAVAILABLE("O servidor está indisponível no momento. Tente de novo em instantes."),
    GOOGLE_NOT_CONFIGURED("O login com Google não está configurado neste aplicativo."),
    GOOGLE_NO_ACCOUNT("Nenhuma conta Google disponível neste aparelho."),
    GOOGLE_UNAVAILABLE("Não foi possível entrar com o Google. Tente de novo."),
    IDENTITY_ALREADY_LINKED("Esta conta Google já está vinculada a outro usuário."),
    MANUAL_LINKING_DISABLED("Vincular o Google não está habilitado no servidor."),
    CANNOT_UNLINK_ONLY_LOGIN("Para desvincular o Google, a conta precisa de outra forma de entrar."),
    SAME_PASSWORD("A nova senha precisa ser diferente da atual."),
    RECOVERY_LINK_INVALID("Este link expirou ou não é mais válido. Peça um novo e-mail."),
    EMAIL_PROVIDER_REQUIRED("Esta ação está disponível só para contas com e-mail e senha."),
    GOOGLE_WRONG_ACCOUNT("A conta Google escolhida não é a desta conta. Nada foi excluído."),
    UNKNOWN("Não foi possível concluir a operação. Tente de novo."),
}

/**
 * Única exceção que as interfaces remotas deixam escapar (fora o cancelamento de coroutines).
 *
 * Não carrega a causa nem o texto original do SDK: eles podem conter URL, cabeçalhos ou tokens.
 */
class RemoteException(
    val error: RemoteError,
) : Exception(error.message)
