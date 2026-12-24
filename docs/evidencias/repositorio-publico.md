# Evidência — repositório público

Auditoria de 24/12/2026 no repositório [914joseph/OnCheck](https://github.com/914joseph/OnCheck), já público. Este arquivo não contém o valor de nenhuma chave.

## Varredura

| Comando | Resultado |
|---|---|
| `gitleaks detect --source . --log-opts="--all"` (Docker, `--redact`) | 398 commits. Únicos achados: a chave Firebase em `app/google-services.json`, identificador público do cliente. |
| `trufflehog git file://. --only-verified` (Docker) | 0 segredo verificado. |
| `git log --all --name-only` | Sem `local.properties`, keystore, `.env`, `capturas/` ou `fotos_recibos/` no histórico publicado. |
| `git grep` de `AIza`, `ghp_`, `sk-`, `sb_secret_`, chave privada, JWT e `service_role` | A chave Firebase aparece só no `google-services.json`. `service_role` só em texto que proíbe versioná-la. |
| Issues, PRs, logs e artifacts do Actions | Sem token, senha, debug token ou dado pessoal. Secrets da release e do keep-alive aparecem mascarados. |

`google-services.json` permanece versionado: o CI e o app Android precisam dele. Em 24/12/2026, depois da restrição no Google Cloud, a Firebase Installations API passou a recusar a chave sem cabeçalho Android e com pacote/SHA-1 falsos (HTTP 403). Antes da restrição, a mesma chamada respondia HTTP 200. O passo a passo está em [`REPOSITORIO-PUBLICO.md`](../REPOSITORIO-PUBLICO.md).

No App Check, a pessoa conferiu **Firebase AI Logic** com **Básico: aplicado** e **Proteções contra repetição: desativado**. Esse é o estado esperado: o app não pede token de uso único.

## Dados pessoais

- Recibos em `app/src/androidTest/assets/receipts/` são sintéticos.
- Exemplos de e-mail usam `exemplo.com` ou `example.test`.
- O e-mail institucional do autor permanece no histórico de commits. A remoção exigiria reescrever o histórico, o que não foi feito.

## GitHub, em 24/12/2026

| Item | Estado |
|---|---|
| Secret scanning | Ativo |
| Push protection | Ativo |
| Dependabot alerts e security updates | Ativos |
| Private vulnerability reporting | Ativo |
| CodeQL default setup | Configurado |
| GitHub Pages (`main`, pasta `/docs`) | Ativado |
| Validity checks e non-provider patterns do secret scanning | A API manteve desligado |

## Pendências da pessoa

1. Revisar o texto de [`privacidade.md`](../privacidade.md).
2. Testar o build de debug e o APK de release depois da restrição da chave, para confirmar que o SHA-1 cadastrado é o certo.
