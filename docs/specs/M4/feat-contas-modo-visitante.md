# Spec — `feat/contas/modo-visitante`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho M |
| Depende de | `feat/contas/cliente-supabase` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.10 (#157), M4.11 (#158), M4.12 (#159) |
| Adequado para | ZCode com a pessoa no loop. A navegação inicial e o diálogo de saída precisam de conferência visual no emulador, e a saída apaga dados do aparelho. |

## 1. Resultado esperado

O app abre numa tela "Bem-vindo" quando a pessoa ainda não escolheu entre entrar e usar como
visitante; a escolha fica gravada e o app passa a abrir direto na Home. O Perfil mostra o selo
"Modo visitante" com o atalho "Entrar ou criar conta", e sair da conta devolve ao modo visitante
depois de a pessoa escolher, de forma explícita, entre manter ou apagar as despesas e categorias
deste aparelho.

## 2. Contexto

A seção M4 do roadmap diz que o app já se comporta como visitante, mas não formaliza a escolha.
O branch anterior (`feat/contas/cliente-supabase`) deixou o `SessionManager` com
`Session.Loading`, `Guest` e `Authenticated`, onde `Guest` significa apenas "sem sessão no
Supabase". Hoje o app sempre abre na Home, o Perfil tem o formulário de e-mail e senha embutido, e
sair da conta **apaga** os dados locais sem perguntar nada além de uma confirmação (decisão
temporária do `PLANO-CORE-FINAL.md`, §4.3, que deixou a escolha "manter ou apagar" para este branch).

**Leia antes de começar** (nesta ordem):

1. `domain/model/Session.kt`, `domain/repository/SessionManager.kt` e
   `data/remote/SessionManagerImpl.kt`: de onde vem o estado de sessão e quem o consome.
2. `ui/navigation/NavGraph.kt` e `ui/navigation/Routes.kt`: rotas tipadas, o `NavHost` raiz e o
   `NavHost` interno das abas.
3. `ui/screens/profile/ProfileViewModel.kt` e `ProfileScreen.kt`: o formulário de login, o
   `Throwable.toMessageRes()`, o diálogo de saída e o `ProfileViewModelTest`.
4. `data/repository/SyncRepositoryImpl.kt` (`clearLocalData`), `data/local/SyncPreferences.kt`,
   `ExpenseDao.kt`: o que "dados locais" inclui e como o `ownerId` e o `syncStatus` funcionam.
5. `MainActivity.kt`: o `setKeepOnScreenCondition { false }` deixado pela splash para este branch.
6. `docs/AVALIACAO.md`, seção 5.1 e 5.6: casos que mudam.

**Estado atual:** `OnCheckNavGraph` começa sempre em `MainRoute`. O Perfil com `Session.Guest`
mostra o formulário; com `Authenticated`, o botão "Sair" abre um diálogo cujo único destino é
`profile_sign_out_confirm` = "Sair e apagar", que chama `authRepository.signOut()` e depois
`syncRepository.clearLocalData()`.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Estado explícito `Session.Undecided`** ("sem conta e sem escolha"), ao lado de `Guest`
  (visitante escolhido). A rota inicial é uma função pura da sessão: `Loading` espera,
  `Undecided` → Bem-vindo, `Guest` e `Authenticated` → Home. Um único lugar (o `SessionManagerImpl`)
  junta a fonte remota com a escolha local.
- **A escolha é local e persistente:** um `GuestModeStore` (interface no `domain/repository`,
  `GuestModePreferences` em `data/local`, `SharedPreferences` privado `oncheck_guest_mode`). Não
  é a sessão do Supabase: o visitante **não** é usuário anônimo do Supabase e nunca tem sessão
  remota.
- **Quando a escolha é gravada:** ao tocar "Continuar como visitante" e ao **sair da conta**
  (`SessionManager.signOut()` grava antes de pedir o logout, para não passar por `Undecided`). Entrar
  numa conta não grava nada; quem entra e depois sai cai em `Guest`.
- **Rota inicial decidida uma vez por abertura do app** (`AppStartViewModel`), porque trocar o
  `startDestination` de um `NavHost` já criado recria o grafo. A splash fica na tela enquanto a
  sessão está `Loading`, com teto de 5 s; passado o teto, abre a Home (quem tem sessão guardada
  e está sem rede é o único caso em que a sessão demora).
- **Tela de entrar separada do Perfil:** o formulário de e-mail e senha atual sai do Perfil e vira
  a rota `SignInRoute` (`ui/screens/signin/`), com o mesmo comportamento de hoje. É o destino de
  "Entrar" e "Criar conta" do Bem-vindo e do atalho do Perfil. As telas definitivas de login e
  cadastro (validação, checklist de senha, mostrar/ocultar) são da M4.13 a M4.15: aqui só muda de lugar.
  A `SignInRoute` vira a única tela com o formulário; o `Throwable.toMessageRes()` sobe para
  `ui/common/RemoteErrorMessages.kt` para o Perfil e a tela de entrar usarem a mesma tradução.
- **Sair com duas escolhas e uma confirmação extra para apagar:** o diálogo oferece "Sair e manter
  os dados", "Sair e apagar os dados" e "Cancelar". Apagar abre um segundo diálogo de confirmação
  ("não pode ser desfeito"). Nada é gravado ou apagado antes da confirmação final.
- **Ordem na saída:** primeiro a operação nos dados locais, depois `signOut()`. Se o app morrer no
  meio, o pior caso é continuar logado com os dados já tratados, nunca deslogado com dados que a
  pessoa mandou apagar.
- **"Manter" transforma os dados da conta em dados de visitante** (`ownerId = NULL`,
  `syncStatus = LOCAL`), apaga as despesas já excluídas que pertenciam à conta (tombstones, que
  seriam enviados como linhas excluídas para a próxima conta) e zera `SyncPreferences`. Sem isso,
  entrar com **outra** conta depois faria uma edição subir despesas da conta anterior para a nova, e as
  categorias "removidas desde a última sincronização" seriam marcadas como excluídas na conta nova.
  O envio continua exigindo o toque em "Sincronizar agora" (o consentimento explícito do `PLANO-CORE-FINAL.md`, §4.3).
- **"Apagar" reaproveita `SyncRepository.clearLocalData()`** (já apaga o Room, as fotos e as
  preferências de sync e recria as categorias padrão). Não toca na nuvem.
- **Sem migração de schema:** nenhuma `@Entity` muda; só consultas novas nos DAOs.

## 4. Tarefas

Uma issue por tarefa, nesta ordem. Ao fim de cada uma, rode a verificação dela antes de seguir.

### M4.10 — Criar a tela inicial e a rota por sessão

- **O que:** criar a tela "Bem-vindo", a tela de entrar, e escolher a rota inicial conforme a
  sessão.
- **Arquivos:**
  - criar `domain/repository/GuestModeStore.kt` e `data/local/GuestModePreferences.kt`; ligar em
    `di/DatabaseModule.kt` (`RepositoryModule`);
  - alterar `domain/model/Session.kt` (`Undecided`), `domain/repository/SessionManager.kt`
    (`continueAsGuest()`), `data/remote/SessionManagerImpl.kt`;
  - criar `ui/navigation/AppStart.kt` (função pura `Session.toAppStart()`) e
    `ui/navigation/AppStartViewModel.kt`;
  - criar `ui/screens/welcome/WelcomeScreen.kt` e `WelcomeViewModel.kt`;
  - criar `ui/screens/signin/SignInScreen.kt` e `SignInViewModel.kt`; criar
    `ui/common/RemoteErrorMessages.kt`; alterar `ProfileViewModel` e `ProfileScreen` (saem os
    campos e `signIn`/`signUp`);
  - alterar `ui/navigation/Routes.kt` (`WelcomeRoute`, `SignInRoute`), `ui/navigation/NavGraph.kt`
    e `MainActivity.kt`;
  - `res/values/strings.xml`;
  - testes: `data/remote/SessionManagerImplTest.kt` (atualizar),
    `data/local/GuestModePreferencesTest.kt`, `ui/navigation/AppStartViewModelTest.kt`,
    `ui/screens/welcome/WelcomeViewModelTest.kt`, `ui/screens/signin/SignInViewModelTest.kt`,
    `testing/FakeGuestModeStore.kt`; ajustar os testes que constroem `SessionManagerImpl`.
- **Como:**
  1. `Session` ganha `data object Undecided`. `SessionManagerImpl` recebe o `GuestModeStore` e
     faz `combine(auth.status, guestMode.chosen)`:

     | Fonte remota | Escolha gravada | `Session` |
     |---|---|---|
     | `Initializing` | qualquer | `Loading` |
     | `NotAuthenticated` | não | `Undecided` |
     | `NotAuthenticated` | sim | `Guest` |
     | `Authenticated` | qualquer | `Authenticated(userId, email)` |

  2. `AppStart` (`Welcome` ou `Main`): `Loading` → `null` (ainda não sabe), `Undecided` →
     `Welcome`, `Guest` e `Authenticated` → `Main`. O `AppStartViewModel` expõe
     `StateFlow<UiState<AppStart>>` calculado **uma vez**: `withTimeoutOrNull(5_000)` sobre a
     primeira sessão que não é `Loading`; estourou o teto, `Main`. Começa com
     `SharingStarted.Eagerly` para a splash poder ler o `value`.
  3. `MainActivity` guarda o `AppStartViewModel` (`by viewModels()`) e troca o `false` por
     `{ viewModel.start.value is UiState.Loading }`.
  4. `OnCheckNavGraph` só cria o `NavHost` quando o `start` é `Success`, com `startDestination`
     `WelcomeRoute` ou `MainRoute`. O resultado fica num `remember` para não mudar depois.
  5. `WelcomeScreen`: logo e texto curto, botões "Entrar" e "Criar conta" (ambos abrem
     `SignInRoute`) e "Continuar como visitante" (chama `WelcomeViewModel.continueAsGuest()` e,
     ao terminar, navega para `MainRoute` com `popUpTo<WelcomeRoute> { inclusive = true }`). Sem
     Scaffold com barra inferior.
  6. `SignInScreen` com seta de voltar: o formulário atual, sem mudança de comportamento. Ao ver
     `Session.Authenticated`, chama `onSignedIn`. No grafo: `popBackStack<MainRoute>(inclusive =
     false)`; se `MainRoute` não está na pilha (veio do Bem-vindo), `navigate(MainRoute)` com
     `popUpTo<WelcomeRoute> { inclusive = true }`. A tela não oferece ação que dependa de conta.
  7. Voltar na Home não retorna ao Bem-vindo: `WelcomeRoute` sai da pilha em toda entrada.
- **Critérios de aceitação:**
  - [ ] Sem sessão e sem modo visitante escolhido, a rota inicial é a tela Bem-vindo.
  - [ ] Com sessão ou com modo visitante já escolhido, a rota inicial é a Home.
  - [ ] Visitante entra sem conta e vê o app local.
  - [ ] A navegação não permite voltar para a tela de boas-vindas depois de entrar.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `SessionManagerImplTest` | status `Initializing`, `NotAuthenticated` sem escolha, `NotAuthenticated` com escolha, `Authenticated` | `Loading`, `Undecided`, `Guest`, `Authenticated` |
  | `SessionManagerImplTest` | `continueAsGuest()` com `Undecided` | `Guest`, e a fonte remota recebe 0 chamadas |
  | `AppStartViewModelTest` | sessões `Undecided` / `Guest` / `Authenticated` | `Welcome` / `Main` / `Main` |
  | `AppStartViewModelTest` | `Loading` e depois `Undecided` | `Loading`, depois `Welcome` |
  | `AppStartViewModelTest` | `Loading` para sempre | após 5 s, `Main` |
  | `AppStartViewModelTest` | decide `Welcome` e a sessão muda para `Guest` | continua `Welcome` |
  | `GuestModePreferencesTest` | `markChosen()` e nova instância sobre o mesmo contexto | `chosen` é `true` |
  | `WelcomeViewModelTest` | `continueAsGuest()` | sessão vira `Guest`, `navigate` avisado |
  | `SignInViewModelTest` | os cenários de entrar/cadastrar que hoje estão no `ProfileViewModelTest` | iguais |
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`. No
  emulador, com `pm clear` antes: (a) abrir → Bem-vindo; "Continuar como visitante" → Home;
  voltar do sistema sai do app em vez de voltar ao Bem-vindo; `force-stop` e reabrir → Home;
  (b) `pm clear`, "Entrar" → tela de entrar, voltar → Bem-vindo; entrar numa conta → Home e voltar
  sai do app; reabrir → Home; (c) `pm clear`, "Criar conta" abre a mesma tela.
- **Não fazer:** validação de e-mail e senha novas, mostrar/ocultar senha, login Google, Perfil
  novo (M4.20), `popUpTo(0)` ou limpar a pilha toda (perderia o `MainRoute`).
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.11 — Formalizar a sessão de visitante

- **O que:** o Perfil de visitante mostra o selo "Modo visitante" e o atalho "Entrar ou criar
  conta", e fica provado por teste que o visitante não toca na nuvem.
- **Arquivos:** alterar `ui/screens/profile/ProfileScreen.kt`, `ui/navigation/NavGraph.kt`
  (`onSignIn` até o Perfil) e `strings.xml`; testes `ArchitectureTest.kt`,
  `SessionManagerImplTest.kt`, `ProfileViewModelTest.kt`.
- **Como:**
  1. Em `Guest` (e em `Undecided`, que só existe até a pessoa escolher), o Perfil mostra o selo
     `profile_guest_badge` ("Modo visitante"), o texto `profile_guest_description` e o botão
     `profile_guest_sign_in` ("Entrar ou criar conta"), que chama `onSignIn` e abre `SignInRoute`.
     O `profile_local_only` fica só na tela de entrar.
  2. `ArchitectureTest`: `ExpenseRepositoryImpl.kt` e os arquivos de `data/local` não importam
     `domain.remote` nem `data.remote`: o armazenamento local não pode depender da nuvem.
  3. `SessionManagerImplTest`: com `Guest`, `continueAsGuest()` e `currentUserId()` não fazem
     nenhuma chamada remota (`FakeRemoteAuthDataSource.callCount == 0`).
  4. Persistência: a escolha sobrevive a reiniciar o app por `GuestModePreferencesTest` (M4.10) e,
     no emulador, por `force-stop`.
- **Critérios de aceitação:**
  - [ ] Visitante não chama a nuvem e os dados ficam no Room.
  - [ ] O selo aparece no Perfil e o atalho leva ao login.
  - [ ] A sessão de visitante sobrevive a reiniciar o app.
  - [ ] Nenhuma tela exige conta para o fluxo local.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug`. No emulador, usar
  como visitante (criar despesa manual, abrir Histórico, Família e Perfil), `force-stop`, reabrir:
  a despesa continua e o Perfil mostra o selo; tocar no atalho abre a tela de entrar.
- **Não fazer:** migração de dados do visitante para a conta (M4.31), usuário anônimo do
  Supabase, mudar o merge ou o sync.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.12 — Sair da conta e escolher o destino dos dados locais

- **O que:** a saída da conta volta ao modo visitante e deixa a pessoa escolher entre manter e
  apagar os dados locais, sem apagar nada antes da confirmação.
- **Arquivos:** alterar `domain/repository/SyncRepository.kt` (`keepLocalData()`),
  `data/repository/SyncRepositoryImpl.kt`, `data/local/ExpenseDao.kt`,
  `data/remote/SessionManagerImpl.kt` (`signOut` grava a escolha), `ProfileViewModel.kt`,
  `ProfileScreen.kt` e `strings.xml`; testes `SyncRepositoryImplTest.kt`,
  `SessionManagerImplTest.kt`, `ProfileViewModelTest.kt`.
- **Como:**
  1. `ExpenseDao`: três consultas, executadas juntas em `database.withTransaction`:

     ```sql
     DELETE FROM expense_items WHERE expenseId IN
         (SELECT id FROM expenses WHERE ownerId IS NOT NULL AND deletedAt IS NOT NULL)
     DELETE FROM expenses WHERE ownerId IS NOT NULL AND deletedAt IS NOT NULL
     UPDATE expenses SET ownerId = NULL, syncStatus = 'LOCAL' WHERE ownerId IS NOT NULL
     ```

     Depois, `preferences.clear()`. As categorias não mudam (`categories` não tem dono).
  2. `ProfileViewModel.signOut(keepData: Boolean)`: ignora se já está enviando, sincronizando ou
     saindo; chama `syncRepository.keepLocalData()` ou `clearLocalData()`; depois
     `authRepository.signOut()`. Mensagem final: `profile_message_signed_out_kept` ou
     `profile_message_signed_out_erased`. Erro: o estado volta e a sessão não muda.
  3. `ProfileScreen`: o botão "Sair" abre o diálogo de escolha (`rememberSaveable`: `NONE`,
     `CHOOSE`, `CONFIRM_ERASE`). "Sair e apagar os dados" não chama o ViewModel: abre a confirmação
     com `profile_erase_title` e `profile_erase_message` ("não pode ser desfeito; o que ainda não
     foi sincronizado será perdido; a conta na nuvem não muda"). Cancelar em qualquer ponto fecha
     tudo sem chamar o ViewModel. O botão "Sair" fica desabilitado durante sincronização.
  4. `SessionManagerImpl.signOut()` grava a escolha de visitante antes de `auth.signOut()`.
- **Critérios de aceitação:**
  - [ ] Sair volta ao modo visitante.
  - [ ] A pessoa escolhe manter ou apagar; cancelar não altera nada.
  - [ ] Apagar remove os dados locais do usuário sem afetar a nuvem.
  - [ ] Manter preserva as despesas e permite novo login.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `ProfileViewModelTest` | `signOut(keepData = true)` | `Guest`, `kept = true`, `cleared = false` |
  | `ProfileViewModelTest` | `signOut(keepData = false)` | `Guest`, `cleared = true`, `kept = false` |
  | `ProfileViewModelTest` | sem chamar `signOut` | sessão continua `Authenticated`, nada tocado |
  | `ProfileViewModelTest` | `signOut` durante sync | ignorado |
  | `SyncRepositoryImplTest` | `keepLocalData()` com despesas `SYNCED` da conta A, uma excluída da conta A e uma de visitante | despesas vivas continuam, com `ownerId = null` e `LOCAL`; a excluída some; a de visitante intacta; `lastSyncAt` nulo; 0 chamadas remotas |
  | `SyncRepositoryImplTest` | `keepLocalData()` e depois entrar na conta B e sincronizar | as despesas sobem com o dono B só no `syncNow` |
  | `SyncRepositoryImplTest` | `clearLocalData()` com a nuvem populada | Room sem despesas, categorias padrão, nuvem intacta, 0 chamadas remotas |
  | `SessionManagerImplTest` | `signOut()` offline estando `Authenticated` | `Guest`, não `Undecided` |
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug`, `ktlintCheck`. No
  emulador: entrar, criar despesas, sincronizar; (a) Sair → Cancelar: nada muda; (b) Sair → Sair e
  manter: Perfil de visitante, despesas na Home, entrar de novo funciona; (c) Sair → Sair e
  apagar → Cancelar na confirmação: nada muda; (d) Sair e apagar → confirmar: Home vazia, entrar
  e sincronizar traz as despesas de volta.
- **Não fazer:** exclusão de conta (M4.25), apagar a conta ou dados da nuvem, migração de dados
  (M4.31), separação de dados por conta no Room, contagem de pendências no diálogo.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e
  `ktlintCheck`.

## 5. Fora do escopo

- Validação de e-mail e senha, checklist, mostrar/ocultar, verificação de e-mail: `feat/contas/cadastro-email-senha` (M4.13 a M4.17).
- Login com Google: `feat/contas/login-google`.
- Perfil completo (foto, nome, editar conta): `feat/contas/perfil` (M4.20).
- Exclusão de conta: `feat/contas/gerenciar-conta` (M4.25).
- Levar os dados do visitante para a conta: `feat/contas/migrar-dados-visitante` (M4.31).
- Aviso, no diálogo de saída, de quantas despesas ainda não foram sincronizadas.

## 6. Pegadinhas

- `startDestination` de um `NavHost` é parte da chave do grafo: se mudar depois de criado, a
  navegação recomeça. Por isso a decisão é congelada no `AppStartViewModel`, e o `NavHost` só
  nasce depois dela.
- `navigate(MainRoute) { popUpTo<WelcomeRoute> { inclusive = true } }` remove o Bem-vindo; um
  `popUpTo(0)` ou `popUpTo<MainRoute> { inclusive = true }` perderia a Home.
- `setKeepOnScreenCondition` roda a cada quadro, na thread principal: leia só `StateFlow.value`.
- O visitante não é usuário anônimo do Supabase. Nenhum código do visitante chama
  `signInAnonymously`.
- O `SessionManager` precisa ser `@Singleton` (já é). A escolha de visitante é lida pelo mesmo
  estado que o resto do app observa.
- `SharedPreferences.apply()` pode perder a escrita num `force-stop`: use `commit()` em
  `Dispatchers.IO`.
- `Session.Undecided` quebra os `when` exaustivos: o compilador aponta todos.
- `clearAllTables()` não pode rodar na thread principal; o `SyncRepositoryImpl` já usa
  `Dispatchers.IO`.
- Sair com sync em andamento: o sync ainda pode gravar depois de apagar. Por isso o botão e o
  ViewModel bloqueiam a saída durante `isSyncing`.
- O texto de "manter" não promete que os dados serão apagados em lugar nenhum; o de "apagar" diz
  que a nuvem não muda.
- O `ktlint` reformata raw strings; confira o diff depois do `ktlintFormat`.

## 7. Commits sugeridos

```text
docs(spec): especificar modo visitante                                refs #157 #158 #159
feat(contas): criar tela Bem-vindo e rota inicial por sessao          refs #157
feat(contas): marcar o modo visitante no Perfil                       refs #158
feat(contas): escolher manter ou apagar os dados ao sair da conta     refs #159
docs(avaliacao): atualizar roteiro de primeiro uso e saida da conta   refs #157 #159
```

## 8. Para a pessoa revisar

- No emulador, com `pm clear`: Bem-vindo aparece; os três caminhos levam aonde dizem; voltar do
  sistema na Home sai do app.
- O diálogo de saída: o botão de apagar não deve parecer o principal, e cancelar em qualquer
  ponto não pode mudar nada.
- `SessionManagerImpl`: a tabela de estados é o contrato que os próximos branches usam.
- A decisão de "manter" reclassificar os dados como de visitante: confira se é isso que você quer
  antes da M4.31.
