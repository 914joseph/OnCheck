# Segurança

Não abra issue pública com detalhe de exploração, chave, token, recibo real ou dado pessoal.

## Como relatar uma vulnerabilidade

Use o relatório privado do GitHub:

1. Abra [Security Advisories](https://github.com/914joseph/OnCheck/security/advisories/new).
2. Descreva o impacto, o caminho para reproduzir e a versão do app ou o commit.
3. Não anexe keystore, `local.properties`, debug token do App Check, senha de banco ou chave `service_role`.

O private vulnerability reporting precisa estar ativo no repositório. Se o formulário não abrir, avise em uma issue pública **sem** o detalhe da falha e peça o canal privado.

## O que esperamos

- Confirmação de recebimento em até 7 dias.
- Correção ou mitigação antes de qualquer divulgação pública, quando o risco for real.
- Crédito no advisory, se você quiser.

## Versões

A versão suportada é a release mais recente em [GitHub Releases](https://github.com/914joseph/OnCheck/releases). Builds de debug e branches de feature não entram nesse compromisso.

## O que já é público de propósito

A chave de API do Firebase em `app/google-services.json`, a URL do Supabase e a publishable key são identificadores do cliente. Elas não autorizam acesso administrativo. A chave Firebase precisa estar restrita ao app Android; o passo a passo está em [`docs/REPOSITORIO-PUBLICO.md`](docs/REPOSITORIO-PUBLICO.md).

Nunca versione keystore, `local.properties`, debug token, senha do banco ou `service_role`.
