# Spec — `test/viewmodels-e-repositorios`

| | |
|---|---|
| Fase | M8 · Prioridade P1 · Tamanho M |
| Depende de | Features de M0–M7 (já na `main`) |
| Épico | Entrega |
| Issues | M8.1 (#217), M8.2 (#218) |
| Adequado para | ZCode com a pessoa no loop. O Copilot cabe no recorte, mas o inventário do que já existe e o Room em memória com Robolectric pedem conferência local. |

## 1. Resultado esperado

Os ViewModels, os repositórios que ainda não tinham teste próprio e as consultas principais do
Room têm teste de unidade que falha se o comportamento quebrar; as 14 migrations continuam
cobertas pelo `MigrationTestHelper` e o `testDebugUnitTest` do CI executa tudo isso sem banco
real e sem rede.

## 2. Contexto

M8 pede cobertura de unidade antes da release. Os ViewModels e repositórios já existem, e
várias features de M3–M9 já deixaram testes. O que falta é fechar o critério da issue: cada
ViewModel existente com sucesso, erro e carregando; fakes no lugar de Room e rede; consultas
principais dos DAOs; migrations no `testDebugUnitTest`.

**Leia antes de começar** (nesta ordem):

1. `app/src/test/java/com/oncheck/app/ui/screens/home/HomeViewModelTest.kt`: `StandardTestDispatcher`,
   `Dispatchers.setMain`, fake privado de `ExpenseRepository` e asserção de `UiState`.
2. `app/src/test/java/com/oncheck/app/ui/screens/family/FamilyListViewModelTest.kt`: coleta de
   `uiState` com `backgroundScope` para o `stateIn` emitir, e o caso de `UiState.Loading`.
3. `app/src/test/java/com/oncheck/app/testing/FakeFamilyRepository.kt`,
   `FakeSessionManager.kt`, `FakeEventRepository.kt`, `FakeRemoteDataSource.kt`: fakes já
   compartilhados.
4. `app/src/test/java/com/oncheck/app/data/local/EventDaoTest.kt` e `NotificationDaoTest.kt`:
   Room em memória com Robolectric, `database.close()` no `@After`.
5. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`: `MigrationTestHelper` com
   `AndroidSQLiteDriver`, schemas em `app/schemas/`.
6. `app/src/main/java/com/oncheck/app/data/local/AppDatabase.kt` e `di/DatabaseModule.kt`:
   versão 15 e as migrations `MIGRATION_1_2` … `MIGRATION_14_15`.
7. `app/build.gradle.kts`: `kotlinx-coroutines-test`, Robolectric, `room-testing`; ainda não há
   Turbine.
8. `docs/ROADMAP.md`: seção `test/viewmodels-e-repositorios` e a decisão de testes de unidade.

**Estado atual:**

- 44 `*ViewModel`. 37 já têm `*ViewModelTest`. Sem teste: `ScannerViewModel`,
  `ExpenseEditViewModel`, `ThemeViewModel`, `PendingExpenseShareViewModel`,
  `RecoveryDeepLinkViewModel`, `FamilyExpenseDetailViewModel`, `FamilyExpensePayViewModel`.
- Vários testes existentes cobrem sucesso e erro, mas não o carregando inicial (`HomeViewModel`,
  `HistoryViewModel`, `ExpenseDetailViewModel`, `EventListViewModel`, `SettingsViewModel`,
  `TrashViewModel`, entre outros). `FamilyListViewModelTest` já testa `UiState.Loading`.
- `FakeExpenseRepository` está copiado dentro de vários testes de ViewModel. Não há Turbine no
  Gradle.
- Repositórios com teste: `ExpenseRepositoryImpl`, `AuthRepositoryImpl`, `AccountRepositoryImpl`,
  `ProfileRepositoryImpl`, `SyncRepositoryImpl`, `NotificationRepositoryImpl`,
  `FamilyRepositoryImpl` (inclui convite), `PaymentReceiptRepositoryImpl`, `EventRepositoryImpl`,
  `MonthlyLimitRepositoryImpl`, e os fluxos de `SharedExpenseRepositoryImpl`. Sem teste próprio:
  `ExpenseShareRepositoryImpl`.
- DAOs com teste: `EventDao` (ida e volta, unicidade do vínculo, exclusão do vínculo) e
  `NotificationDao` (lista, não lidas, `markRead`, `clearAll`, `eventKey`). Os outros 18 DAOs
  não têm `*DaoTest`. `ExpenseRepositoryImplTest` exercita o filtro de despesas pelo repositório,
  não substitui o teste do DAO.
- `MigrationTest` já cobre 1→2 até 14→15 e o banco novo na versão 2. As conexões de
  `runMigrationsAndValidate` não são fechadas. Não há teste da cadeia 1→15.

## 3. Decisões já tomadas

- Os testes novos de ViewModel usam `kotlinx-coroutines-test` (`runTest`, `StandardTestDispatcher`,
  `Dispatchers.setMain`) e Turbine (`app.cash.turbine:turbine:1.2.1`) para ler `StateFlow`. Sem
  `runBlocking` em teste de ViewModel.
- Fakes substituem Room e rede nos testes de ViewModel. Teste de DAO e de repositório que já usa
  Room em memória continua em memória; nenhum teste abre `oncheck.db`.
- Não reescrever teste que já cobre o comportamento. Acrescentar só o caso que falta. Não extrair
  os fakes privados dos testes antigos, salvo o `FakeExpenseRepository` compartilhado que os
  testes novos de M8.1 precisam.
- `stateIn(..., SharingStarted.WhileSubscribed(5_000), UiState.Loading)` só emite depois de um
  coletor. O teste coleta com Turbine (`uiState.test { ... }`) ou com `backgroundScope`.
- Carregando, para a issue, é o estado inicial (`UiState.Loading`, `isLoading`, `isWorking`,
  `isSubmitting` ou `Session.Loading`). ViewModel sem estado de carregamento (navegação, tema)
  testa o valor inicial e a mudança seguinte.
- Consulta principal do DAO: leitura observável ou por id, filtro que a tela usa, escrita que
  muda o que a leitura devolve, e exclusão lógica quando o DAO a tem. Não é obrigatório um teste
  por método.
- Migration: manter os testes passo a passo já existentes; fechar a conexão; acrescentar a
  cadeia 1→15. Sem `fallbackToDestructiveMigration`.
- Robolectric já está no `testDebugUnitTest` (`isIncludeAndroidResources = true`). Não criar
  teste instrumentado novo.
- Texto de erro em português, o mesmo que o ViewModel já emite. Não mudar produção para o teste
  passar, salvo se um teste novo revelar um bug: aí o conserto entra no mesmo branch, com o
  teste que o pegou.

## 4. Tarefas

### M8.1 — Testar ViewModels e repositórios

- **O que:** configurar Turbine, criar o fake compartilhado de despesas, completar sucesso/erro/
  carregando nos ViewModels e testar `ExpenseShareRepositoryImpl`.
- **Arquivos:** alterar `app/build.gradle.kts`; criar
  `app/src/test/java/com/oncheck/app/testing/FakeExpenseRepository.kt`; criar os
  `*ViewModelTest` que faltam; alterar os testes de ViewModel que ainda não cobrem carregando;
  criar `app/src/test/java/com/oncheck/app/data/repository/ExpenseShareRepositoryImplTest.kt`.
- **Como:**
  1. Em `app/build.gradle.kts`, acrescente
     `testImplementation("app.cash.turbine:turbine:1.2.1")` junto das outras `testImplementation`.
  2. Crie `FakeExpenseRepository` em `testing/`, no mesmo estilo de `FakeFamilyRepository`:
     `MutableStateFlow` de despesas e categorias, falha configurável (`observeError`,
     `saveError`, `updateError`, `deleteError`), e registro das escritas. Os testes novos usam
     este fake. Os testes antigos que já têm fake privado ficam como estão.
  3. Para cada ViewModel da tabela abaixo, o teste novo ou o caso acrescentado cobre a linha.
     Use Turbine no `uiState` (ou no `StateFlow` equivalente). `StandardTestDispatcher` +
     `runCurrent()` / `advanceUntilIdle()`. Sem `runBlocking`.

     | ViewModel | Carregando | Sucesso | Erro |
     |---|---|---|---|
     | `HomeViewModel` | `uiState` começa em `Loading` antes do fake emitir | lista do mês em `Success` | fake com `observeError` vira `UiState.Error` |
     | `HistoryViewModel` | `uiState` começa em `Loading` | histórico em `Success` | falha da observação vira `Error` em português |
     | `ExpenseDetailViewModel` | `uiState` começa em `Loading` | despesa existente em `Success` | id inexistente: `Error` "A despesa não existe mais." |
     | `ExpenseEditViewModel` | `uiState` começa em `Loading` | formulário preenchido e `Success(false)`; salvar vira `Success(true)` | id inexistente ou falha ao salvar: `Error` |
     | `ReviewExpenseViewModel` | salvar põe `Loading` (o toque duplo já existe) | salvar vira `Success(true)` (já existe) | falha ao salvar (já existe) |
     | `ScannerViewModel` | `analyzeReceipt` põe `Loading` e `analysisStep` | análise ok vira `Success` com `imagePath` | falha do coordenador vira `Error` com texto de `strings.xml` |
     | `TrashViewModel` | `uiState` começa em `Loading` | lixeira em `Success` | falha da observação vira `Error` |
     | `SettingsViewModel` | `uiState` começa em `Loading` | conteúdo em `Success` (já existe) | falha de aparência (já existe) |
     | `SettingsDataViewModel` | `uiState` começa em `Loading` | conteúdo em `Success` | falha ao carregar vira `Error` |
     | `AppearanceViewModel` | `uiState` começa em `Loading` | conteúdo em `Success` | falha da observação vira `Error` |
     | `ThemeViewModel` | valor inicial `AppearanceSettings()` | preferência emitida aparece em `settings` | falha da observação emite o padrão, sem derrubar o fluxo |
     | `NotificationsViewModel` | `uiState` começa em `Loading` | lista em `Success` | falha (já existe) |
     | `NotificationBellViewModel` | contagem começa em 0 até a primeira emissão | não lidas visíveis | falha não derruba o processo; o valor permanece o último válido ou 0 |
     | `ReminderPreferencesViewModel` | `uiState` começa em `Loading` | conteúdo em `Success` | falha vira `Error` |
     | `EventListViewModel` | `uiState` começa em `Loading` | lista (já existe) | falha (já existe) |
     | `EventDetailViewModel` | `uiState` começa em `Loading` | detalhe em `Success` | falha (já existe) |
     | `EventCreateViewModel` | `isSubmitting` verdadeiro durante o save | cria e zera `isSubmitting` | falha preenche `errorMessage` |
     | `EventLimitsViewModel`, `EventCategoryLimitViewModel`, `EventContributionViewModel`, `EventStageFormViewModel` | `isLoading` inicial verdadeiro | carga termina com `isLoading` falso | falha de carga preenche `errorMessage` |
     | `FamilyListViewModel` | já existe | já existe | exclusão recusada (já existe) |
     | `FamilyManageViewModel` | `uiState` começa em `Loading` ou permanece `Loading` com `Session.Loading` | detalhe em `Success` | falha (já existe) |
     | `FamilyFormViewModel` | edição começa com `isLoading` | carga preenche o nome | id inexistente preenche `errorMessage` |
     | `FamilyInviteViewModel` | aceite/geração em andamento (`isSubmitting` ou equivalente) | já existe | já existe |
     | `FamilyExpenseCreateViewModel` | `isLoading` com `Session.Loading` | famílias carregadas | falha preenche `errorMessage` |
     | `FamilyExpenseDetailViewModel` | `Session.Loading` → `UiState.Loading` | despesa autenticada em `Success` | visitante: `Error` pedindo conta; id inexistente: `Error` |
     | `FamilyExpensePayViewModel` | `uiState` começa em `Loading` | carga em `Success`; `confirm` marca `completed` | falha ao gravar pagamento preenche `errorMessage` e não marca `completed` |
     | `FamilyExpenseSplitViewModel` | `uiState` começa em `Loading` | rateio em `Success` | falha vira `Error` |
     | `WelcomeViewModel` | `isWorking` durante `continueAsGuest` | já existe | já existe |
     | `AppStartViewModel` | espera com sessão `Loading` (já existe) | já existe | timeout abre a Home (já existe) |
     | `SignInViewModel`, `SignUpViewModel` | `isSubmitting` no envio (o toque duplo já existe) | já existe | já existe |
     | `ForgotPasswordViewModel`, `ResetPasswordViewModel`, `ChangePasswordViewModel`, `ChangeEmailViewModel`, `DeleteAccountViewModel`, `AccountSettingsViewModel`, `GuestMigrationViewModel`, `ProfileViewModel` | flag de envio ou carga (`isSubmitting` / equivalente) | já existe | já existe |
     | `SharedNoteViewModel` | `uiState` começa em `Loading` | link aberto (já existe) | link inválido (já existe) |
     | `PendingExpenseShareViewModel` | `link` começa nulo | `offer` publica o link; `consume` devolve e zera | URL que não é de nota não altera `link` |
     | `RecoveryDeepLinkViewModel` | `link` começa nulo | `offer` de recuperação publica o link | URL que não é de recuperação não altera `link` |

  4. `ScannerViewModel` precisa de `Context` (Robolectric, `@RunWith(AndroidJUnit4::class)`),
     `ReceiptAnalysisCoordinator` com fakes de `ReceiptAnalyzer` e `ReceiptTextRecognizer` no
     estilo de `ReceiptAnalysisCoordinatorTest`, `DebugExtractionMode`, `FakeExpenseRepository` e
     `ReceiptPhotoStore` real com o `Context` do Robolectric. `Bitmap.createBitmap(8, 8, ARGB_8888)`.
  5. `ExpenseEditViewModel` e os de família usam `SavedStateHandle(mapOf("id" to ...))` ou
     `mapOf("expenseId" to ...)`. Localização: fakes de `LocationProvider` e `AddressSearch` já
     usados em `ExpenseLocationControllerTest`.
  6. `ExpenseShareRepositoryImplTest`: Room em memória + `FakeSessionManager` +
     `FakeRemoteDataSource` + `FakeRemoteStorageDataSource`. Casos:

     | Entrada | Saída |
     |---|---|
     | visitante chama `createShare` | `IllegalArgumentException` "Entre para compartilhar esta nota." |
     | dono autenticado, despesa sincronizada, `createShare` | token gravado em `expense_share_links`; `currentShare` devolve o mesmo token |
     | `revokeShare` | linha local some; `currentShare` devolve nulo |
     | `resolveShare` com token aberto no fake remoto | `ExpenseShareLookup` aberto com o instantâneo |
     | `resolveShare` com token revogado/expirado | lookup fechado, sem gravar despesa |
     | `importShare` autenticado | nova despesa local; segunda importação do mesmo token não duplica (o fake remoto / a regra já existente de `ExpenseShareRules`) |

     Sem rede real. Sem `fallbackToDestructiveMigration`. Feche o banco no fim de cada teste.

- **Critérios de aceitação:**
  - [ ] Os ViewModels existentes têm testes de sucesso, erro e carregando, na acepção da seção 3.
  - [ ] Fakes substituem Room e rede nos testes de ViewModel.
  - [ ] `ExpenseShareRepositoryImpl` tem teste de criar, revogar, resolver e importar.
  - [ ] Os testes falham se a lógica quebrar (asserção no estado observável, não só "não lançou").
  - [ ] Executam no `testDebugUnitTest`. Nenhum teste novo de ViewModel usa `runBlocking`.
- **Verificação:** `./gradlew :app:testDebugUnitTest`. Sem conferência no emulador: não há tela nova.
- **Não fazer:** testes de Compose (M8.3); reescrever testes que já passam; extrair todos os fakes
  privados; instrumentar Hilt; mudar `uiState` de produção.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M8.2 — Testar DAOs e migrations com Room

- **O que:** testes de DAO com Room em memória para as consultas principais; migrations já
  existentes fechando conexão; cadeia 1→15.
- **Arquivos:** criar `ExpenseDaoTest`, `CategoryDaoTest`, `ExpenseItemDaoTest`,
  `FamilyDaoTest`, `SharedExpenseDaoTest`, `MonthlyCategoryLimitDaoTest` em
  `app/src/test/java/com/oncheck/app/data/local/`; alterar `EventDaoTest.kt`,
  `NotificationDaoTest.kt` e `MigrationTest.kt`.
- **Como:**
  1. Cada `*DaoTest` novo segue `NotificationDaoTest`: `@RunWith(AndroidJUnit4::class)`,
     `Room.inMemoryDatabaseBuilder(...).allowMainThreadQueries().build()`, `database.close()` no
     `@After`. `runBlocking` é aceitável aqui, como nos DAOs já testados. Sem arquivo
     `oncheck.db`. Sem `fallbackToDestructiveMigration`.
  2. Casos mínimos:

     | DAO | O que o teste prova |
     |---|---|
     | `ExpenseDao` | `observeAll` omite `deletedAt`; `observeFiltered` acha por `merchantName`, `notes` e `locationAddress` e respeita categoria e intervalo `[startAt, endAt)`; `markDeleted` some da lista e aparece em `observeTrashed`; `restore` devolve; `findExpiredIds` só pega `deletedAt <= cutoff` e `purgedAt` nulo; `getPendingForSync` lista `LOCAL` e `PENDING` |
     | `CategoryDao` | `insert` + `observeAll` ordena padrão primeiro e rótulo sem distinguir maiúsculas; `findByLabel` ignora caixa; `reassignExpenses` troca a categoria das despesas; `deleteById` remove |
     | `ExpenseItemDao` | `insertAll` + `observeByExpense` devolve na ordem de `position`; `deleteByExpense` esvazia só aquela despesa |
     | `FamilyDao` | `observeByMember` só famílias em que o membro está `ACTIVE` e nenhum dos dois tem `deletedAt`; `markDeleted` some da observação |
     | `FamilyMemberDao` | `observeByFamily` omite `deletedAt`; `findActiveByUser` só `ACTIVE` |
     | `FamilyInviteDao` | `observeByFamily` omite `deletedAt`; `findActiveByCode` ignora convite excluído; `findByCode` ainda acha |
     | `SharedExpenseDao` | `observeByFamily` omite `deletedAt`; `findActiveMonthly` só `MONTHLY` + `ACTIVE` + não excluída; `markDeleted` some da observação |
     | `SharedExpenseCycleDao` | `findUnsettled` omite `PAID` e excluído; `findByCompetence` acha ano/mês |
     | `ShareDao` | `findPendingByMember` só `PENDING` não excluído; `observeByCycle` ordena por `memberId` |
     | `PaymentDao` | `observeByCycle` omite `deletedAt` e ordena por `paidAt` |
     | `SharedExpenseRecorderDao` | `observeByExpense` omite `deletedAt` |
     | `ExpenseShareLinkDao` | `upsert` substitui o token da mesma despesa; `deleteByExpense` remove |
     | `MonthlyCategoryLimitDao` | `observeActive` omite `deletedAt`; `findActiveByCategory` ignora excluído; `findByCategoryIncludingDeleted` ainda acha; `markDeleted` some de `observeActive` |
     | `NotificationDao` (acrescentar) | `observeVisible` / `observeUnreadCountVisible` / `markAllReadVisible` / `clearVisible`: `audienceUserId` nulo aparece para qualquer usuário; id de outra conta não aparece |
     | DAOs de evento (acrescentar em `EventDaoTest`) | `observePersonal` omite série excluída e série de família; `findLiveRemindable` só etapa pessoal, edição `PLANEJANDO`/`EM_ANDAMENTO`, status diferente de `PAGA`, sem `deletedAt`; `markDeleted` some da observação |

     `FamilyDaoTest` pode concentrar família, membro e convite. `SharedExpenseDaoTest` pode
     concentrar despesa compartilhada, ciclo, cota, pagamento, registrador e link da nota.
  3. Em `MigrationTest`, feche cada conexão de `createDatabase` (já está em `.use`) e cada
     conexão devolvida por `runMigrationsAndValidate` (`connection.close()` num `try/finally`,
     ou `use` se o tipo for `Closeable`; se não for, `close()` explícito). Não mude as
     asserções dos passos 1→2 … 14→15.
  4. Acrescente `migrate 1 para 15 preserva a despesa e chega na versao atual`: cria na versão 1
     com a linha de `Padaria` já usada no teste 1→2, roda a lista
     `MIGRATION_1_2` … `MIGRATION_14_15` (a mesma ordem de `DatabaseModule`),
     `runMigrationsAndValidate(15, ...)`, confere `merchantName` e `amountCents = 4590` (o valor
     45.9 da v1 vira centavos na 2→3) e `SELECT COUNT(*) FROM monthly_category_limits` = 0.
  5. Confirme que `app/schemas/.../1.json` … `15.json` existem; o helper lê esses schemas. Não
     gere schema novo: a versão do banco não muda.

- **Critérios de aceitação:**
  - [ ] As consultas principais da tabela têm teste.
  - [ ] Todas as migrations 1→2 … 14→15 continuam testadas com `MigrationTestHelper`, e a cadeia
        1→15 também.
  - [ ] Os testes rodam no `testDebugUnitTest` (o CI já executa essa tarefa).
  - [ ] Nenhum teste usa banco real (`oncheck.db` ou arquivo em disco do app).
  - [ ] Todo banco em memória é fechado; nenhuma migration de teste usa
        `fallbackToDestructiveMigration`.
- **Verificação:** `./gradlew :app:testDebugUnitTest`. Sem conferência no emulador.
- **Não fazer:** testes de UI (M8.3); subir a versão do Room; alterar SQL de migration; teste
  instrumentado novo.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Testes de Compose dos fluxos críticos: `test/ui-compose` (M8.3).
- Onboarding, estados vazios, acessibilidade: branches seguintes de M8.
- Mudança de regra de negócio, tela ou schema, salvo bug revelado por teste novo.
- Teste em API 26/27 no aparelho: continua sendo da pessoa (`AGENTS.md`).

## 6. Pegadinhas

- `stateIn` com `WhileSubscribed` permanece no valor inicial se ninguém coleta. Sem Turbine ou
  `backgroundScope`, o teste de `Loading` passa por acidente e o de `Success` falha.
- `HomeViewModel.uiState` mapeia direto para `Success` depois da primeira emissão; o `Loading` só
  aparece se o teste ler o valor antes de `runCurrent()`, ou com Turbine no primeiro item.
- `ScannerViewModel` chama `context.getString` e `Log`; teste JVM puro sem Robolectric quebra.
- `ReceiptAnalysisCoordinator` não é interface: monte-o com fakes, não mocke a classe.
- `MigrationTestHelper` no Windows já usa o construtor com `AndroidSQLiteDriver`; não volte ao
  construtor padrão.
- `ExpenseDao.observeFiltered`: `endAt` é exclusivo (`date < :endAt`). O padrão `LIKE` usa
  `ESCAPE '\'`.
- Valores em centavos (`Long`). A migration 2→3 converte `45.9` em `4590`.
- Não use `runBlocking` em teste de ViewModel. DAO e migration já usam, e podem continuar.
- ktlint: 120 colunas, vírgula no último argumento. `ktlintFormat` reindenta raw strings.

## 7. Commits sugeridos

```text
docs(testes): spec de ViewModels, repositórios, DAOs e migrations     refs #217 #218
test(deps): Turbine e fake compartilhado de despesas                 refs #217
test(viewmodels): sucesso, erro e carregando dos ViewModels          refs #217
test(repositorios): ExpenseShareRepositoryImpl                      refs #217
test(dao): consultas principais com Room em memória                  refs #218
test(room): fechar conexões e migrar da versão 1 à 15                refs #218
```

## 8. Para a pessoa revisar

Não há tela nova. O risco é teste que passa sem observar o fluxo (`stateIn` sem coletor) ou
DAO que só faz ida e volta e não prova o filtro (`deletedAt`, `LIKE`, intervalo de datas).
Confira no relatório `app/build/reports/tests/testDebugUnitTest/index.html` se os `*DaoTest`
novos e os `*ViewModelTest` que faltavam aparecem como executados.
