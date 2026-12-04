# Spec — `chore/release`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho M |
| Depende de | `feat/ia/app-check-producao`, keystore de release e conta do Play Console |
| Épico | Entrega para avaliadores |
| Issues | M8.14 (#119), M8.15 (#120), M8.16 (#121) |
| Adequado para | Só com a pessoa no loop. O workflow e o build são do ZCode; criar o keystore, guardar os secrets e aprovar o Environment `release` são da pessoa. |

## 1. Resultado esperado

Uma tag `vX.Y.Z` na `main` produz um APK de release assinado, com checksum e notas, publicado em
GitHub Releases. O avaliador baixa, instala por cima da versão anterior e abre o app sem
configurar nada.

## 2. Contexto

O `app/build.gradle.kts` atual não tem `buildTypes` de release nem `signingConfigs`. O
`versionCode` é fixo em 1 e o `versionName` em `"1.0"`. O workflow
`.github/workflows/android-ci.yml` só roda `assembleDebug`, testes, lint e ktlint; não existe
workflow de release, tag, APK assinado ou release no GitHub.

O runbook de operação está em `docs/RELEASE.md` e a decisão de distribuição em
`docs/adr/0003-entrega-apk-avaliadores.md`.

**Leia antes de começar**

1. `app/build.gradle.kts`: `defaultConfig`, `buildFeatures`, `dependencies`.
2. `.github/workflows/android-ci.yml`: versões de actions, JDK, SDK e cache.
3. `.gitignore`: assinatura já é ignorada.
4. `docs/RELEASE.md`: versionamento, secrets, smoke test e rollback.
5. `docs/AVALIACAO.md`: requisitos da release.
6. `docs/adr/0003-entrega-apk-avaliadores.md`: App Check e distribuição fora da Play Store.

**Estado atual:** `assembleRelease` compila um APK não assinado; `versionCode`/`versionName`
são fixos; não há release. O `google-services.json` está versionado e o build usa o plugin
`com.google.gms.google-services`.

## 3. Decisões já tomadas

- O artifact da avaliação é um APK universal. AAB/Play Store fica fora do escopo.
- A tag é SemVer e o `versionCode` é `major * 10000 + minor * 100 + patch`.
- O workflow cria um **rascunho**; a publicação é manual depois do smoke test em aparelho real.
- O keystore e as senhas ficam em secrets do Environment `release`, com revisão obrigatória.
- O APK de release usa R8/minificação e o App Check de produção da spec anterior.
- O repositório pode continuar privado durante o primeiro teste de release; a virada pública é
  o último passo de M8.

## 4. Tarefas

### M8.14 — Build de release assinado e minificado

- **O que:** configurar `versionCode`/`versionName`, assinatura por secrets e R8 no release.
- **Arquivos:** alterar `app/build.gradle.kts`, `app/proguard-rules.pro` (criar se não existir);
  alterar `.gitignore` se necessário; atualizar `README.md` e `docs/RELEASE.md`.
- **Como:**
  1. Leia as propriedades `oncheck.versionName` e `oncheck.versionCode` com
     `providers.gradleProperty(...)`, com padrão seguro para build local (`0.0.0-dev` e `1`).
     O workflow passa os valores derivados da tag. Não deixe `versionCode` fixo.
  2. Crie `signingConfigs` de release lendo `ANDROID_KEYSTORE_PATH`,
     `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` e `ANDROID_KEY_PASSWORD`. Se as variáveis
     não existirem em uma tarefa de release, falhe com mensagem clara em vez de gerar APK sem
     assinatura.
  3. Em `buildTypes.release`, use a assinatura, `isMinifyEnabled = true`,
     `isShrinkResources = true` e `proguardFiles` com as regras do projeto. Mantenha o debug
     como está.
  4. Adicione as regras de R8 necessárias para Room, Hilt, Firebase, kotlinx.serialization,
     Compose e ML Kit somente se o build ou o teste em release exigirem. Não copie regras sem
     verificar.
  5. Confirme que o `google-services.json` continua disponível no build e que nenhum segredo
     foi adicionado ao repositório.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleRelease` gera um APK assinado com as variáveis de ambiente.
  - [ ] Sem as variáveis, a tarefa falha com mensagem clara, sem publicar APK não assinado.
  - [ ] `apksigner verify --print-certs` mostra o certificado de release esperado.
  - [ ] `apkanalyzer manifest version-name` e `version-code` mostram os valores da tag.
  - [ ] O APK de release abre, cadastra despesa manual e escaneia um recibo com IA.
  - [ ] Debug e testes continuam passando; nenhum keystore ou senha entrou no Git.
- **Verificação:** comandos acima com um keystore de teste local; `./gradlew :app:testDebugUnitTest`,
  `./gradlew ktlintCheck`; conferir `git status`.
- **Não fazer:** usar `fallbackToDestructiveMigration`, assinar com a chave de debug, versionar
  `keystore.properties` ou desativar minificação para esconder erro de R8.
- **Ponto de verificação:** rode os testes e o ktlint antes de seguir.

### M8.15 — Workflow de release e rascunho no GitHub

- **O que:** criar o workflow de tag que testa, assina, verifica e cria o rascunho da Release.
- **Arquivos:** criar `.github/workflows/android-release.yml`; alterar `docs/RELEASE.md` e
  `docs/AVALIACAO.md` se os comandos mudarem.
- **Como:**
  1. Gatilhos: `push` de tag `v*` e `workflow_dispatch` com input de tag existente.
  2. Permissões: `contents: read` no topo e `contents: write` somente no job de release;
     `environment: release` com revisão obrigatória.
  3. Passos: checkout da tag, JDK 25, Android SDK, cache do Gradle, testes, lint, ktlint,
     `assembleRelease` com as propriedades e o keystore decodificado de
     `ANDROID_KEYSTORE_BASE64` para um arquivo temporário.
  4. Verifique a assinatura e o `versionCode` antes de publicar. Gere
     `OnCheck-<versão>.apk` e `OnCheck-<versão>.apk.sha256`.
  5. Use `gh release create --draft` com as notas em `docs/RELEASE.md` ou um arquivo de notas
     versionado. Não publique automaticamente.
  6. Apague o keystore temporário com `if: always()` e não imprima variáveis de ambiente.
  7. Garanta que o job não roda em `pull_request` nem em fork.
- **Critérios de aceitação:**
  - [ ] Uma tag de teste cria um rascunho de Release com APK, checksum e notas.
  - [ ] O APK do rascunho é assinado e tem o `versionCode` esperado.
  - [ ] O checksum publicado confere com o APK.
  - [ ] O workflow não expõe secrets nos logs e apaga o keystore temporário.
  - [ ] Uma tag inválida ou sem permissão falha sem publicar release pública.
  - [ ] O rascunho só vira release pública depois do smoke test de M8.21, do guia de M8.22-M8.24
        e da aprovação do Environment.
- **Verificação:** criar uma tag `v0.1.0-rc.1` em um branch de teste, rodar o workflow e conferir
  o rascunho; baixar o APK, verificar assinatura/checksum e instalar. Apagar a tag/release de
  teste depois.
- **Não fazer:** publicar direto, usar `pull_request_target`, colocar secrets em `env` global,
  usar action sem versão ou anexar keystore/log.
- **Ponto de verificação:** rode o workflow completo antes de seguir.

### M8.16 — Publicação após o smoke test e rollback

- **O que:** fechar o processo de publicação depois do smoke test e do guia, e documentar
  atualização e hotfix. Esta tarefa é executada por último, mesmo que o workflow já esteja pronto
  em M8.15.
- **Arquivos:** alterar `docs/RELEASE.md` e `docs/AVALIACAO.md`; criar
  `docs/evidencias/release-<versão>.md` com data, aparelho, versão, checksum e resultado.
- **Como:**
  1. Baixe o APK do rascunho em um computador diferente (ou por link direto) e confira o
     checksum.
  2. Instale em um celular real por cima da versão anterior; confirme que os dados locais
     continuam e que a versão exibida é a nova.
  3. Rode o smoke test da seção 6 de `docs/RELEASE.md`: visitante, cadastro manual, IA pela
     câmera e galeria, offline, permissões e features de conta/família disponíveis.
  4. Antes de publicar, confirme que o guia (M8.22-M8.24), as notas e o checksum estão
     atualizados, e que o smoke test de M8.21 passou.
  5. Publique o rascunho e confirme que o link da release abre. O download anônimo só pode ser
     conferido depois da virada pública; registre essa pendência se o repositório ainda estiver
     privado.
  6. Documente o processo de hotfix: tag nova, `versionCode` maior, release notes e comunicação.
  7. Depois de publicar, atualize o README e o guia com a versão e as limitações, e confira os
     links.
- **Critérios de aceitação:**
  - [ ] O APK baixado da Release instala e atualiza por cima sem perder dados.
  - [ ] O smoke test passa em celular real, incluindo a IA com App Check.
  - [ ] O checksum publicado confere.
  - [ ] O guia do avaliador aponta para a release correta.
  - [ ] O processo de rollback/hotfix está escrito e testado em ensaio, não só prometido.
- **Verificação:** download real, `adb install -r`, smoke test, link da release e arquivo de
  evidência. A pessoa confere a Release no navegador.
- **Não fazer:** publicar com item P0 quebrado, apagar a release anterior ou reutilizar a tag.
- **Ponto de verificação:** confirme o smoke test antes de publicar.

## 5. Fora do escopo

- Publicar na Google Play Store ou gerar AAB.
- Configurar o App Check: pertence a `feat/ia/app-check-producao`.
- Backend de avaliação: pertence a `chore/backend-avaliacao`.
- Abrir o repositório: pertence a `chore/repositorio-publico`.
- Divulgar a release em redes sociais.

## 6. Pegadinhas

- `versionCode` que não aumenta impede a atualização por cima; confira no APK, não no Gradle.
- O keystore de debug não serve para release; a assinatura muda e o App Check recusa.
- O workflow pode não ter as tags se o checkout usar `fetch-depth: 1`; ajuste quando precisar do
  histórico.
- GitHub Actions em repositório público exige cuidado com fork; não use `pull_request_target`.
- R8 pode remover classes usadas por reflexão (serialização, Room, Hilt); teste o release, não só
  o debug.
- O `google-services.json` é configuração pública, mas não pode conter dados de outro projeto.

## 7. Commits sugeridos

```text
chore(release): assinar e minificar o build de release        refs #n
ci(release): publicar rascunho de apk por tag                  refs #n
docs(release): documentar smoke test, atualizacao e hotfix     refs #n
```

## 8. Para a pessoa revisar

- Criar o keystore, guardar o backup e cadastrar os secrets no Environment `release`.
- Aprovar o workflow e conferir o rascunho da Release.
- Instalar o APK baixado em um celular real e rodar o smoke test.
- Conferir o link público do APK depois da virada do repositório.
