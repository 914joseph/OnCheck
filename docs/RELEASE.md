# Release para avaliadores

Este é o runbook de quem publica o APK de avaliação do OnCheck. Ele pressupõe que o
repositório ainda está privado durante o desenvolvimento e que a abertura pública é o último
passo, descrito em [`REPOSITORIO-PUBLICO.md`](REPOSITORIO-PUBLICO.md).

O objetivo é simples: qualquer avaliador baixa o APK em GitHub Releases, instala no celular e
testa as features sem clonar o repositório, abrir o Android Studio ou configurar Firebase e
Supabase.

## 1. Pré-requisitos de uma release

Antes de criar a tag, confirme:

- [ ] A `main` está verde no CI (`assembleDebug`, `testDebugUnitTest`, `lintDebug` e
      `ktlintCheck`).
- [ ] As features que entram na release estão cobertas por casos de teste em
      [`AVALIACAO.md`](AVALIACAO.md), com o estado atualizado.
- [ ] O App Check de release está configurado com Play Integrity e o SHA-256 do certificado de
      assinatura está registrado no Firebase (ver `feat/ia/app-check-producao`). O passo a passo, a
      digital do certificado e o que já foi comprovado estão em
      [`evidencias/app-check-release.md`](evidencias/app-check-release.md).
- [ ] O backend de avaliação, se houver contas/família, está no ar, com RLS testado e dados de
      demonstração (ver `chore/backend-avaliacao`).
- [ ] O guia do avaliador e as notas desta versão estão atualizados, e os links abrem.
- [ ] A política de privacidade e o `SECURITY.md` estão publicados.
- [ ] O APK de release foi instalado em um celular real e a leitura com IA funcionou.
- [ ] As notas da versão listam o que entrou, o que ficou de fora e as limitações conhecidas.

## 2. Versionamento

O APK usa SemVer em `versionName` e um `versionCode` inteiro crescente:

| Tag | versionName | versionCode |
|---|---|---|
| `v1.0.0` | `1.0.0` | `10000` |
| `v1.0.1` | `1.0.1` | `10001` |
| `v1.1.0` | `1.1.0` | `10100` |
| `v2.0.0` | `2.0.0` | `20000` |

O `versionCode` é calculado como `major * 10000 + minor * 100 + patch`. Se algum componente
passar de 99, o esquema precisa ser revisto antes da tag. O valor real é conferido no APK
publicado; não confie apenas no arquivo de build.

A tag é criada a partir da `main` e protegida. Não publique release a partir de branch local sem
PR revisado. O workflow lê a tag para preencher `versionName` e `versionCode`; a mesma tag nunca
deve ser reaproveitada para outro commit.

## 3. Assinatura

O keystore de release é criado uma única vez e guardado fora do repositório, em local com
backup e acesso restrito. Ele **não** entra no Git, em artifact do GitHub Actions nem em pasta
compartilhada sem controle.

Secrets necessários no GitHub (Environment `release`; revisão obrigatória é recomendada, mas depende
do plano do GitHub):

| Secret | Conteúdo |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Keystore `.jks` codificado em base64 |
| `ANDROID_KEYSTORE_PASSWORD` | Senha do keystore |
| `ANDROID_KEY_ALIAS` | Alias da chave de release |
| `ANDROID_KEY_PASSWORD` | Senha da chave |

Configuração de referência em `app/build.gradle.kts`:

```kotlin
val releaseSigning = signingConfigs.create("release") {
    storeFile = file(System.getenv("ANDROID_KEYSTORE_PATH") ?: "release.jks")
    storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
    keyAlias = System.getenv("ANDROID_KEY_ALIAS")
    keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
}
```

O workflow decodifica `ANDROID_KEYSTORE_BASE64` para um arquivo temporário e aponta
`ANDROID_KEYSTORE_PATH` para ele. O arquivo é apagado no fim do job, inclusive em falha.

**Nunca troque o keystore no meio da avaliação.** A assinatura é a identidade do app para o
Android e para o App Check. Trocar a chave:

- impede a atualização por cima da versão instalada;
- exige cadastrar o novo SHA-256 no App Check e no Play Console;
- pode exigir desinstalar e perder os dados locais.

Se o keystore for perdido, a release seguinte precisa de um novo aplicativo/assinatura e de uma
comunicação clara aos avaliadores. Guarde o backup antes da primeira publicação.

## 4. Workflow de release

O workflow fica em `.github/workflows/android-release.yml` e roda em tag `v*` ou por
`workflow_dispatch` com uma tag existente:

1. Checkout da tag.
2. JDK 25 e Android SDK, iguais ao CI.
3. `:app:testDebugUnitTest`, `:app:lintDebug` e `ktlintCheck`.
4. `:app:assembleRelease` com as propriedades de versão e o keystore temporário.
5. Verificação da assinatura e do `versionCode` com `apksigner`/`apkanalyzer`.
6. Geração do checksum SHA-256 do APK.
7. Criação de um **rascunho** de GitHub Release com o APK, o `.sha256` e as notas.
8. Publicação manual somente depois do smoke test em aparelho real.

O job precisa de `permissions: contents: write` apenas para criar a release. O Environment
`release` restringe os secrets ao job; se o plano do GitHub permitir, configure revisão
obrigatória antes da publicação. Não use `pull_request_target` com secrets; uma tag criada por
fork ou por pessoa sem permissão não pode publicar.

Comandos de verificação local, antes de confiar no workflow:

```shell
./gradlew :app:assembleRelease
"$ANDROID_HOME/build-tools/<versão>/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
"$ANDROID_HOME/cmdline-tools/latest/bin/apkanalyzer" manifest version-name app/build/outputs/apk/release/app-release.apk
sha256sum app/build/outputs/apk/release/app-release.apk
```

No Windows, use os equivalentes `.bat`/`.exe` e `Get-FileHash`. O caminho do build-tools muda
com a versão do SDK; confira antes de colar o comando no PR.

## 5. Conteúdo da GitHub Release

Cada release publicada tem:

- **Título:** `OnCheck <versão> — avaliação`.
- **APK:** `OnCheck-<versão>.apk`.
- **Checksum:** `OnCheck-<versão>.apk.sha256`.
- **Notas:** o que mudou, features disponíveis, limitações conhecidas, requisitos do aparelho,
  link para [`AVALIACAO.md`](AVALIACAO.md) e aviso de que emulador não serve para a IA.
- **Versão mínima do Android:** 8.0 (API 26).
- **Contas/dados de demonstração:** quando existirem, sem dados pessoais.
- **Política de privacidade:** [`docs/privacidade.md`](privacidade.md).
- **Suporte:** template **Feedback da avaliação** e o canal privado em [`SECURITY.md`](../SECURITY.md).

O nome do arquivo não deve ter espaços nem acentos. Não anexe o keystore, `local.properties`,
debug tokens, `google-services.json` com dados privados, capturas com dados reais ou logs com
tokens. Se o APK for dividido por ABI, publique o APK universal ou deixe explícito qual arquivo
cada aparelho deve baixar; para a avaliação, prefira um único APK universal.

## 6. Smoke test antes de publicar

Com o APK baixado do rascunho da release, em um celular Android real com Google Play Services:

1. Instale por cima da versão anterior, se existir.
2. Abra o app e confirme a versão exibida.
3. Faça o primeiro uso como visitante.
4. Cadastre uma despesa manual com vírgula decimal.
5. Escaneie um recibo fictício pela câmera e pela galeria.
6. Confirme que a chamada ao Gemini funciona com App Check enforced.
7. Desligue a internet e confirme o comportamento offline/manual.
8. Teste as features de conta e família, se estiverem na release.
9. Reporte a versão no Firebase App Check e confira as requisições verificadas.
10. Só então publique o rascunho.

O roteiro completo está em [`AVALIACAO.md`](AVALIACAO.md). O smoke test é o mínimo; não publique
uma release com item P0 quebrado, mesmo que o CI esteja verde.

## 7. Atualização e rollback

- **Atualização:** mantenha o mesmo keystore e aumente o `versionCode`. O Android instala por
  cima e preserva os dados locais. Avise nas notas se houver migration de Room.
- **Falha em uma release:** não apague a tag nem o artifact imediatamente. Marque a release como
  problemática nas notas, publique uma correção com `versionCode` maior e comunique os
  avaliadores. A release anterior continua disponível para quem precisar.
- **Hotfix de segurança:** trate pelo canal privado, gere a release com a maior urgência
  possível e descreva o impacto depois que a correção estiver disponível.
- **Backend:** migrations do Supabase são compatíveis para trás durante a janela de avaliação.
  Se uma migration quebrar o app antigo, publique primeiro o app compatível e só depois remova o
  caminho antigo. O passo a passo está na seção 7.1.

## 7.1 Migrations do Supabase em paralelo à versão

O app novo e o app que ainda está instalado falam com o **mesmo** projeto. A migration entra no
Git, é aplicada no banco e só então o APK novo é publicado. Durante a janela, a versão antiga
continua funcionando.

Ordem:

1. A migration nova fica em `supabase/migrations/`, só com mudança aditiva.
2. Na máquina de quem publica, com o CLI já autenticado (`supabase link` no projeto de avaliação):

   ```shell
   npx --yes supabase@3.5.0 db push
   ```

3. Confira `npx --yes supabase@3.5.0 migration list`: toda migration local aparece aplicada no remoto.
4. Só depois disso publique o rascunho do APK. O workflow de release tenta o mesmo `db push`
   antes do `assembleRelease` quando o Environment `release` tem os três secrets
   `SUPABASE_ACCESS_TOKEN`, `SUPABASE_DB_PASSWORD` e `SUPABASE_PROJECT_REF`. Sem eles, o job
   avisa e segue: o artifact ainda é rascunho, e quem publica roda o comando do passo 2 antes
   de tirar o rascunho do draft.
5. Instale o APK novo por cima e, se der, abra também um aparelho que ficou na versão anterior.
   Os dois leem e gravam. A versão antiga ignora coluna nova; a nova não depende de coluna que
   a antiga ainda não preenche sem default.

Não faça, sem um plano escrito no PR da migration:

- `DROP COLUMN`, `DROP TABLE` ou renomear coluna que a versão antiga lê ou grava.
- `NOT NULL` sem `DEFAULT` em tabela que já tem linha.
- Mudar o tipo de uma coluna no lugar. Acrescente outra e migre os dados.
- Editar um arquivo de migration que já foi aplicado. O remoto não reexecuta. A correção é um
  arquivo novo.

**Rollback.** Não há down migration. Se o `db push` quebrou o app antigo, publique uma migration
nova que devolve o comportamento (coluna de volta, default, ou função compatível) e um APK com
`versionCode` maior se o cliente também precisou mudar. A release anterior do APK continua
disponível. Não apague a tag.

**Este branch** não adiciona migration SQL. O schema atual já é o que o motor de sync lê.

## 8. Depois da publicação

- [ ] O download funciona sem login (depois que o repositório estiver público).
- [ ] O checksum publicado corresponde ao APK.
- [ ] O link para o guia do avaliador abre.
- [ ] O template de feedback aparece na aba Issues.
- [ ] O Firebase App Check mostra requisições verificadas e nenhuma taxa anormal de erros.
- [ ] O Supabase não está pausado e o check de disponibilidade está ativo.
- [ ] As cotas do Gemini e do Supabase estão dentro do esperado.
- [ ] As notas da release estão em português e sem promessa de feature que não existe.

## 9. Referências

- [App Check com Play Integrity](https://firebase.google.com/docs/app-check/android/play-integrity-provider)
- [App Check no Firebase AI Logic](https://firebase.google.com/docs/ai-logic/app-check)
- [GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/about-releases)
- [GitHub Actions: segurança em repositórios públicos](https://docs.github.com/en/actions/security-for-github-actions/security-guides/security-hardening-for-github-actions)
