# Plano de corte — core para a entrega de 12/12/2026

**Criado em:** 11/12/2026
**Objetivo:** entregar um app instalável, com o fluxo principal funcionando, conta na nuvem e APK publicado,
sem tentar fechar as 104 issues abertas.

> Este documento é um plano de guerra, não uma promessa de escopo. Se uma etapa não passar na
> verificação, ela não entra no APK. O que ficar de fora vai para a seção 9 e para o guia do avaliador.

## 0. Status em 11/12/2026

- Release fallback assinado: **pronto** e instalado no emulador (`0.1.0`, commit `ebcb5bc`).
- Conta e sincronização: **implementadas** no branch `chore/release-core`; falta o teste de
  cadastro/login com a confirmação de e-mail desligada no painel do Supabase.
- Migrations remotas: **aplicadas**; as tabelas respondem com RLS e negam o papel anônimo.
- Pendências externas: desligar **Confirm email**, configurar os secrets do Environment
  `release`, testar o APK em aparelho real e publicar a release.

---

## 1. Diagnóstico do estado atual

### 1.1 O que já está pronto e funcionando

- M0, M1, M2 e M3 estão na `main` (commit `af6c0a9`), incluindo:
  - CRUD de despesas, categorias personalizadas, lixeira lógica e desfazer;
  - scanner com câmera/galeria, OCR no aparelho, Gemini via Firebase AI Logic e revisão;
  - foto do recibo, itens da nota, localização, dashboard, histórico, busca, filtros e CSV;
  - tema Material 3, ícone, splash, navegação inferior e strings em recursos.
- `./gradlew :app:assembleDebug` passa no estado atual.
- O schema remoto do Supabase existe em `supabase/migrations/`, com RLS, índices, gatilho de
  `updated_at` e testes pgTAP. **O app Android ainda não usa nada disso.**

### 1.2 O que falta para uma entrega apresentável

| Área | Situação hoje | Impacto |
|---|---|---|
| Conta na nuvem | Não há cliente Supabase, tela de login nem sessão | O backend criado não serve para nada no APK |
| Sincronização | Tudo é local; reinstalar perde os dados | Sem backup e sem uso real do Supabase |
| Release | Não há `signingConfig`, workflow de release nem tag | O avaliador não tem APK assinado para instalar |
| App Check no release | O release instala Play Integrity e o debug usa Debug provider (0.2.1) | Falta a prova da IA em aparelho real |
| Guia de avaliação | `docs/AVALIACAO.md` ainda não reflete o corte | O avaliador não sabe o que testar nem o que ficou de fora |

### 1.3 Issues abertas (104)

| Milestone | Issues abertas | Decisão neste plano |
|---|---:|---|
| M4 — Contas e sincronização | 28 | Implementar só o vertical slice de auth + sync manual |
| M5 — Notificações | 7 | Corte total |
| M6 — Família | 28 | Corte total |
| M7 — Compartilhamento/configurações | 10 | Corte total |
| M8 — Qualidade e release | 29 | Só release, backend mínimo e guia; o resto fica pendente |
| IA restante | 2 | Não bloqueia; o modelo atual já funciona em debug |

### 1.4 Bloqueios externos que precisam da pessoa

1. **CLI do Supabase sem login:** `npx supabase@3.5.0 projects list` retorna
   `AccessTokenRequiredError`.
2. **Senha do banco não fornecida:** a string veio com `[YOUR-DATABASE-PASSWORD]`. Sem ela
   `supabase link`/`db push` não aplicam as migrations.
3. **Keystore de release inexistente:** não há `.jks` no projeto nem variáveis `ANDROID_KEYSTORE_*`.
4. **App Check de release:** Play Console, Play Integrity e SHA-256 do certificado cadastrados
   pelo responsável. Falta a prova da IA em aparelho real; o emulador não serve para validar.

---

## 2. Decisão de escopo

**Core da entrega = app instala + fluxo principal funciona + conta/sincronização + APK publicado.**

### 2.1 P0 — entra no APK

1. **Release fallback do estado atual.** Antes de mexer em auth/sync, gerar um APK assinado do
   que já funciona. Se o resto atrasar, esse APK é a entrega.
2. **Supabase Auth com e-mail e senha.** Visitante continua funcionando; Perfil ganha
   entrar/criar conta, sair e restaurar sessão.
3. **Sincronização manual.** Botão "Sincronizar agora" no Perfil: envia categorias e despesas
   locais, puxa o que existe no servidor e resolve conflito pelo `updatedAt` mais recente.
4. **Pipeline de release.** `signingConfig` por variáveis de ambiente, R8, workflow por tag,
   APK universal + SHA-256 e rascunho de release.
5. **Documentação mínima.** README, `docs/AVALIACAO.md` e `docs/RELEASE.md` com o caminho do
   avaliador, contas de teste e limitações.

### 2.2 P1 — só se sobrar tempo

- Indicador visual de sincronização (pendente/sincronizado/erro).
- Recuperação de senha.
- Sincronizar automaticamente ao abrir o app.
- Contas de demonstração via seed/admin.
- Itens da nota e foto no servidor (hoje ficam só no aparelho).

### 2.3 Corte explícito

Não entram nesta entrega:

- Google Sign-In, edição de perfil, troca de e-mail/senha, exclusão de conta;
- família (M6), notificações (M5), compartilhamento por link, tema em DataStore;
- onboarding, acessibilidade completa, testes de UI, matriz de aparelhos, virada pública completa;
- benchmark de modelos LLM e qualquer refatoração fora do caminho crítico.

**As issues não serão fechadas em massa.** Só fecha o que for realmente entregue e verificado. As
demais recebem um comentário curto de "fora do corte de 12/12" quando o PR for aberto.

---

## 3. Configuração do Supabase

Projeto já criado:

```text
URL:  https://grzyxcxwljulkysjdpez.supabase.co
Ref:  grzyxcxwljulkysjdpez
Key:  sb_publishable_... (a chave pública fornecida)
```

### 3.1 O que é seguro

- **Publishable/anon key:** pode ir no APK e no repositório. É a chave pública do cliente.
- **URL do projeto:** pública.
- **Database password / service_role key:** nunca vão para o APK, para o Git ou para logs.

### 3.2 Passos que a pessoa precisa executar

```shell
npx --yes supabase@3.5.0 login
npx --yes supabase@3.5.0 link --project-ref grzyxcxwljulkysjdpez
npx --yes supabase@3.5.0 db push
npx --yes supabase@3.5.0 migration list
```

**Status em 12/12/2026:** schema aplicado, **Confirm email** desligado e cadastro, login, sync,
RLS e saída testados no APK 0.2.0 no emulador. Os secrets `SUPABASE_URL`/`SUPABASE_ANON_KEY`
foram configurados e o workflow `.github/workflows/supabase-keep-alive.yml` pinga o projeto a
cada 3 dias para evitar a pausa do plano gratuito.

- O `link` pede a senha do banco. Ela não deve ser colada no chat nem no repositório.
- No painel do Supabase, em **Authentication > Providers > Email**, desligar **Confirm email**
  para a demo. Sem isso, o cadastro cria o usuário mas não abre sessão.
- Em **Authentication > URL Configuration**, manter a URL do app/`localhost` conforme o caso.
- O workflow de keep-alive usa os secrets `SUPABASE_URL` e `SUPABASE_ANON_KEY`, já configurados
  (`.github/workflows/supabase-keep-alive.yml`).

### 3.3 O que o app vai usar

- Auth: `signUpWith(Email)`, `signInWith(Email)`, `signOut()`, sessão persistida pelo SDK.
- PostgREST: `categories` e `expenses` com `owner_id = auth.uid()` garantido por RLS.
- O `profiles` não é necessário para o core; pode ficar para depois.

---

## 4. Integração no Android

### 4.1 Dependências

No `app/build.gradle.kts`:

```kotlin
implementation(platform("io.github.jan-tennert.supabase:bom:3.9.0"))
implementation("io.github.jan-tennert.supabase:auth-kt")
implementation("io.github.jan-tennert.supabase:postgrest-kt")
implementation("io.ktor:ktor-client-okhttp:3.6.0")
```

O SDK 3.9.0 usa Kotlin 2.4.21, a mesma versão do projeto, e aceita `sb_publishable_...`.

### 4.2 Configuração

- `gradle.properties` ou `app/build.gradle.kts` com `SUPABASE_URL` e
  `SUPABASE_PUBLISHABLE_KEY` em `buildConfigField`. A chave é pública; ainda assim, não misturar
  com senha do banco nem com `service_role`.
- `data/remote/SupabaseClientProvider` (ou módulo Hilt) com `install(Auth)` e `install(Postgrest)`.
- `domain/repository/AuthRepository` + implementação `SupabaseAuthRepository`.
- `SessionManager` expondo `Flow<SessionState>` e `currentUserId`.
- Erros do SDK traduzidos para mensagens em português.

### 4.3 Tela de Perfil (mínima)

Estados:

1. **Visitante:** texto "Modo visitante", campos e-mail/senha, botões "Entrar" e "Criar conta",
   aviso de que os dados continuam no aparelho.
2. **Carregando:** progresso e botões desabilitados.
3. **Logado:** e-mail, botão "Sincronizar agora", último horário e "Sair".
4. **Erro:** mensagem em português e "Tentar novamente".

Nada de Google, foto, nome ou edição de conta nesta entrega.

**Decisão de privacidade para esta versão:** ao sair da conta, o app mostra um aviso e **apaga os
dados locais** depois da confirmação (o que já foi sincronizado continua na conta). Sem separação
de dados por conta no Room, essa é a forma mais simples de evitar que outra pessoa veja as despesas
de quem usou o aparelho antes. O usuário que quer manter os dados locais simplesmente não sai da
conta. A escolha "manter ou apagar" da M4.12 fica para depois.

O primeiro push de dados de visitante só acontece quando a pessoa toca em **"Sincronizar agora"**.
Não há envio automático no login: o botão é o consentimento explícito para subir os dados deste
aparelho.

### 4.4 Sincronização mínima

**Escopo:** categorias + despesas. Itens e foto do recibo ficam locais nesta versão.

Fluxo do `syncNow()`:

1. Exigir sessão ativa.
2. Enviar todas as categorias locais com `upsert` em `onConflict = "owner_id,id"`.
3. Buscar as categorias remotas do usuário e mesclar no Room por `id`. Uma categoria que existia
   na sincronização anterior e não existe mais localmente é marcada como excluída no servidor
   (`deleted_at`); uma categoria remota nova é inserida no aparelho.
4. Enviar as despesas locais pendentes (inclusive excluídas, via `deleted_at`), em
   `onConflict = "id"`.
5. Buscar as despesas remotas do usuário e aplicar no Room:
   - se não existe local, inserir;
   - se existe, vencer o `updatedAt` mais recente;
   - `syncStatus = SYNCED` depois de aplicar.
6. Gravar o horário da última sincronização e a lista de categorias sincronizadas.

O `owner_id` do insert é o `auth.uid()`: incluir o valor no payload só se ele vier da sessão, e
nunca de um campo editável pelo usuário. A categoria precisa existir no remoto antes da despesa
por causa da FK composta `(owner_id, category_id)`.

Mudanças necessárias no repositório local:

- `saveExpense`, `updateExpense`, `deleteExpense`, `restoreExpense` e `updateReceiptPhoto` passam a
  marcar `syncStatus = PENDING` (e `updatedAt` já é atualizado).
- `ownerId` é preenchido no momento do sync, não no formulário.
- `CategoryEntity` não tem campos de sync; por isso a categoria é sempre enviada inteira no push.
  Isso é aceitável para o core.

**Limitações assumidas:**

- conflito é last-write-wins pelo `updatedAt` local/servidor;
- sem sincronização automática nem WorkManager;
- itens da nota e foto não sobem para a nuvem;
- exclusão de categoria feita em outro aparelho não é propagada para este.

### 4.5 Mapeamento remoto

| Local | Remoto |
|---|---|
| `ExpenseEntity.id` | `expenses.id` (uuid em texto) |
| `ownerId` | `owner_id` |
| `merchantName` | `merchant_name` |
| `amountCents` | `amount_cents` |
| `date` (epoch millis) | `date` (`timestamptz` ISO-8601) |
| `categoryId` | `category_id` |
| `notes` | `notes` |
| `source` | `source` |
| `location*` | `location_*` |
| `createdAt` / `updatedAt` | `created_at` / `updated_at` |
| `deletedAt` | `deleted_at` |
| `syncStatus` | `sync_status` |

`receipt_photo_path` não é sincronizado no core: é caminho de arquivo local. O campo remoto pode
ficar nulo.

---

## 5. Release e deploy

### 5.1 Keystore

Gerar **fora do repositório**:

```shell
keytool -genkeypair -v -keystore oncheck-release.jks -alias oncheck \
  -keyalg RSA -keysize 4096 -validity 10000
```

Guardar duas cópias do `.jks` e as senhas fora do Git. Cadastrar no GitHub, no Environment
`release`:

- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

### 5.2 Gradle

- `versionCode`/`versionName` lidos de propriedades (`oncheck.versionCode` e
  `oncheck.versionName`), com padrão de desenvolvimento.
- `signingConfigs.release` lendo as variáveis; falhar com mensagem clara se faltar alguma.
- `buildTypes.release`: `isMinifyEnabled = true`, `isShrinkResources = true`,
  `proguardFiles`.
- `proguard-rules.pro` só com regras necessárias para Room, Hilt, Firebase, serialização, Compose
  e ML Kit, testadas no APK.

### 5.3 Workflow

`.github/workflows/android-release.yml`:

- gatilho em tag `v*` e `workflow_dispatch`;
- testes, ktlint e `assembleRelease`;
- decodifica o keystore para um arquivo temporário e apaga com `if: always()`;
- verifica assinatura e `versionCode`;
- gera `OnCheck-<versao>.apk` e `.sha256`;
- `gh release create --draft`, sem publicar automaticamente.

**Fallback manual:** se o GitHub Actions ou os secrets não estiverem prontos, gerar o APK
localmente com as variáveis de ambiente e anexar à release pelo `gh release edit`.

### 5.4 App Check no release

**Status em 12/12/2026:** o build de release da 0.2.1 instala o provedor Play Integrity; o debug
continua com o provedor de debug. O console foi configurado pelo responsável. Falta a prova da
leitura com IA em aparelho real e o registro da evidência.

- **Caminho correto:** `playintegrity` no release e `debug` no debug (M8.11), com o SHA-256 do
  certificado de release registrado no App Check e a Play Integrity API vinculada ao Firebase.
- **Se não houver Play Console a tempo:** testar o release e registrar honestamente que a IA pode
  falhar fora do debug. Não publicar token de debug nem baixar a segurança do App Check sem
  registrar a decisão.
- **Plano B aceitável:** publicar o APK de release com o fluxo manual e o OCR offline funcionando;
  a IA continua testável no build de debug. O guia do avaliador registra a limitação.

### 5.5 Ordem de publicação

1. Release fallback do estado atual (sem Supabase) — garante algo instalável.
2. Se auth/sync passarem, nova tag/APK.
3. Publicar o rascunho somente depois de instalar o APK e rodar o smoke test.

### 5.6 Branches e commits (versão curta, por causa do prazo)

O ideal seria um PR por issue. Em 24 h, o custo de abrir/mergear cinco PRs não se paga. Proposta:

| Branch | Commits | Issues cobertas (parcial ou totalmente) |
|---|---|---|
| `chore/release-core` | signing, workflow, R8, docs de release | M8.14–M8.16 |
| `feat/contas/auth-supabase` | SDK, cliente, sessão, Perfil | M4.7, M4.8, M4.10, M4.11, M4.13–M4.15 (parcial) |
| `feat/contas/sync-core` | mapeamento, push/pull, botão | M4.26–M4.29 (parcial) |

Se o tempo apertar, `auth-supabase` e `sync-core` viram um único PR, com o corpo explicando o
corte. A `main` nunca fica quebrada: cada branch compila antes do merge.

---

## 6. Ordem de execução (timebox)

### Hoje, 11/12

| Tempo | Entrega |
|---|---|
| 30 min | Branch de release; `signingConfig` + workflow; build assinado local do estado atual |
| 2 h | Dependências Supabase, cliente, `AuthRepository`, `SessionManager` |
| 2 h | Tela de Perfil com visitante/login/cadastro/logout |
| 2 h | Repositório de sync, mapeamento, botão "Sincronizar agora" |
| 1 h | Testes unitários do essencial + ktlint |

### Amanhã, 12/12

| Tempo | Entrega |
|---|---|
| 1 h | Aplicar migrations no projeto remoto e criar duas contas de teste |
| 2 h | Testar login, logout, restauração de sessão e sync em dois aparelhos/emuladores |
| 1 h | Build de release, instalação por cima e smoke test |
| 1 h | README/AVALIACAO/RELEASE + limitações |
| 1 h | Publicar release e conferir download/checksum |

Se o sync atrasar, **não segurar a release**: publica-se o fallback com login ou sem login, e o
sync fica documentado como pendência.

---

## 7. Verificação

### 7.1 Comandos obrigatórios

```shell
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew ktlintCheck
./gradlew :app:lintDebug
```

### 7.2 Verificações manuais

- [ ] Instalar o APK de release no emulador e abrir pela primeira vez como visitante.
- [ ] Criar despesa manual, editar, excluir e desfazer.
- [ ] Abrir o Perfil, criar conta e ver o estado logado.
- [ ] Fechar e reabrir o app: a sessão continua.
- [ ] Criar uma despesa logado, sincronizar e conferir a linha no Supabase.
- [ ] Excluir a despesa, sincronizar e conferir `deleted_at` remoto.
- [ ] Entrar com outra conta e confirmar que o RLS não mostra os dados da primeira.
- [ ] Sair da conta e confirmar que o app volta ao modo visitante e apaga os dados locais.
- [ ] Instalar o APK de release por cima de uma versão anterior e conferir que os dados locais
      continuam.
- [ ] Testar a IA no release; se falhar por App Check, registrar a limitação e a evidência.

### 7.3 Critério de pronto

- APK assinado publicado (ou anexado a uma release) e instalável;
- login/cadastro/logout e sync manual funcionando contra o projeto Supabase;
- dados de duas contas isolados pelo RLS;
- documentação do avaliador atualizada com o que funciona e o que ficou de fora;
- nenhum segredo no Git (senha do banco, `service_role`, keystore, token de debug).

---

## 8. Riscos e respostas

| Risco | Resposta |
|---|---|
| App Check barra a IA no release | Testar cedo; se não houver Play Console, publicar sem IA no release e registrar |
| Confirmação de e-mail ligada no Supabase | Desligar no painel antes do teste de cadastro |
| Sem senha do banco para `db push` | Pessoa roda `link`/`db push`; o código Android fica pronto enquanto isso |
| Sem keystore/secrets | Gerar keystore local, assinar o APK e anexar manualmente; workflow fica para a próxima tag |
| Sync estourar o tempo | Publicar o fallback e deixar o sync como pendência documentada |
| SDK Supabase quebrar o build | Fazer a integração em branch separado; `main` continua compilando |
| 104 issues abertas assustarem o avaliador | README/guia explicam o corte e o roadmap continua no repositório |

---

## 9. O que fica de fora (e será dito no guia)

- Contas Google, recuperação de senha, exclusão de conta.
- Família, convites, cotas, comprovantes na nuvem.
- Notificações push/locais e prazos.
- Configurações de tema, compartilhamento por link, onboarding.
- Sincronização automática, itens/fotos na nuvem e resolução de conflito avançada.
- Testes de UI, acessibilidade completa, matriz de aparelhos e virada pública completa.

Essas features continuam no roadmap. O corte é de **prazo**, não de arquitetura: o schema, o RLS e
as interfaces foram feitos para receber o restante depois.
