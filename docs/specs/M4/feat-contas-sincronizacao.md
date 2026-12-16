# Spec — `feat/contas/sincronizacao`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho G |
| Depende de | `feat/contas/gerenciar-conta` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.26 (#173), M4.27 (#174), M4.28 (#175), M4.29 (#176), M4.30 (#177) |
| Adequado para | ZCode com a pessoa no loop. O motor mexe em dados que não podem se perder. |

## 1. Resultado esperado

Com sessão já sincronizada uma vez, o app envia pendências e baixa só o que mudou, resolve
conflito pelo `updatedAt` mais recente, propaga exclusão lógica e mostra se está sincronizado,
pendente ou em erro — sem bloquear o uso local.

## 2. Contexto

O roadmap (seção 2.2 e M4.26–M4.30) pede sync incremental com o Room: consulta por `updated_at`,
RLS no servidor, last-write-wins e gatilhos econômicos. O PR #244 já entregou o sync manual em
`SyncRepositoryImpl`: pendentes sobem, o pull completo mescla despesas pelo `updatedAt`, e a
exclusão de categoria local vira `deleted_at` remoto. Ficou de fora o cursor, a exclusão vinda de
outro aparelho, o registro do conflito, o WorkManager e o indicador de pendência.

**Leia antes de começar** (nesta ordem):

1. `data/repository/SyncRepositoryImpl.kt`: o fluxo manual que este branch estende.
2. `domain/remote/RemoteDataSource.kt` e `data/remote/SupabasePostgrestDataSource.kt`: leituras e upserts.
3. `data/local/ExpenseDao.kt`, `SyncStatus.kt` e `data/sync/ExpenseSyncMapping.kt`: pendência, tombstone e relógio.
4. `supabase/migrations/20261209120200_keys_indexes_updated_at.sql`: o trigger que grava `updated_at` com `now()`.
5. `docs/PLANO-CORE-FINAL.md` seção 4.4: o que o núcleo já assumiu, inclusive o consentimento do primeiro envio.
6. `docs/RELEASE.md`: onde entra o passo de `supabase db push`.

**Estado atual:** `syncNow()` exige sessão, marca categorias sumidas, faz upsert de todas as
categorias, baixa todas as linhas, envia despesas `LOCAL`/`PENDING` e só então aplica o remoto se
`updatedAt` for maior. `lastSyncAt` é o relógio do aparelho. Não há WorkManager. O Perfil tem
"Sincronizar agora", horário e erro; não diz "pendente" nem troca o botão para "Tentar novamente".

## 3. Decisões já tomadas

- O servidor é a fonte do `updated_at` (trigger `set_updated_at`). O cursor guarda a string
  devolvida pelo servidor, nunca `System.currentTimeMillis()`.
- Conflito de despesa é last-write-wins pelo `updatedAt`. Empate fica com o local.
- Exclusão é lógica (`deleted_at`). A linha local só sai da lista; não é apagada antes do upsert
  confirmar.
- O primeiro envio de dados sem dono continua explícito (botão ou puxar para atualizar). Login e
  abertura não sobem despesa de visitante. Isso preserva o AV-65 até `feat/contas/migrar-dados-visitante`.
- Itens da nota e foto do recibo não sobem. Perfil (nome e foto) não entra neste motor.
- Gatilhos automáticos usam um unique work do WorkManager. Nada de `GlobalScope` nem um worker por escrita.
- Texto de interface vem de `strings.xml`.

## 4. Tarefas

### M4.26 — Implementar o motor de sincronização

- **O que:** fazer o pull incremental, propagar exclusão lógica e registrar o conflito.
- **Arquivos:** alterar `RemoteDataSource`, `SupabasePostgrestDataSource`, `FakeRemoteDataSource`,
  `RemoteCategory` (campo `updated_at`), `SyncRepository`, `SyncRepositoryImpl`, `SyncPreferences`,
  `ExpenseDao` e `data/sync/SyncCursor.kt`. Criar `SyncConflict` e `SyncMode`.
- **Como:**
  1. `fetchCategories` e `fetchExpenses` ganham `updatedAfter: String?`. `null` lê tudo; senão
     `updated_at` estritamente maior. O fake aplica a mesma regra.
  2. `upsertExpenses` devolve as linhas com o `updated_at` do servidor. O fake preenche com
     `serverNowMillis`, como o trigger.
  3. Ordem do `syncNow`: exigir sessão; pull de despesas; pull de categorias; avançar cada cursor
     para o maior `updated_at` **recebido**; empurrar categorias e despesas; gravar `lastSyncAt`.
     O cursor não salta para o horário do push, senão uma escrita alheia entre o pull e o push
     some.
  4. Despesa remota mais nova substitui a local (incluindo `deleted_at`). Mais antiga ou igual não
     mexe. Sem linha local, insere mesmo tombstone. `deleted_at` mais antigo não ressuscita.
  5. Categoria remota com `deleted_at` some no aparelho se nenhuma despesa viva a usa. Categoria
     apagada neste aparelho e ainda viva no pull não é reinserida. O push da exclusão continua.
  6. Conflito: despesa local não `SYNCED` e `updatedAt` diferente do remoto. Registrar entidade,
     id, os dois horários e quem venceu (`LOCAL` ou `REMOTE`). Guardar os últimos 50 em
     `SyncPreferences`. `conflicts()` lê essa lista.
  7. `SyncMode.AUTOMATIC` não envia despesa com `ownerId` nulo nem categoria enquanto
     `uploadsEnabled` for falso. `MANUAL` (botão e pull-to-refresh) envia tudo e liga
     `uploadsEnabled`. Os dois modos puxam.
- **Critérios de aceitação:**
  - [ ] Escritas locais pendentes sobem no modo manual e ficam `SYNCED`, com a linha ainda no Room.
  - [ ] A coleta seguinte não aplica linha com `updated_at` menor ou igual ao cursor.
  - [ ] Exclusão lógica remota tira a despesa da lista e um pull antigo não a restaura.
  - [ ] Conflito fica registrado com o vencedor do `updatedAt` mais recente.
- **Verificação:** `./gradlew :app:testDebugUnitTest`.
- **Não fazer:** WorkManager, indicador, foto, itens.
- **Ponto de verificação:** os testes do repositório de sync passam antes de seguir.

### M4.27 — Disparar a sincronização nos momentos certos

- **O que:** agendar o modo automático nos gatilhos, e o manual no gesto.
- **Arquivos:** criar `data/sync/SyncScheduler.kt`, `WorkManagerSyncScheduler`, `SyncWorker`,
  `SyncWorkerRunner`, `SyncGate`, `SyncCoordinator`, `SyncStartup` e `SyncTrigger`. Alterar
  `ExpenseRepositoryImpl`, `OnCheckApplication` e `app/build.gradle.kts`.
- **Como:**
  1. `SyncTrigger.onLocalChange()` no fim de cada escrita de despesa ou categoria que commitou.
     Sem sessão, não agenda.
  2. `ProcessLifecycleOwner.onStart` e a sessão autenticada chamam o mesmo agendamento e garantem
     o periódico. O login não usa o modo manual.
  3. Unique work `oncheck-sync`, `ExistingWorkPolicy.KEEP`, rede `CONNECTED`, backoff exponencial.
     Periódico `oncheck-sync-periodic` de 6 horas, `KEEP`, mesma rede. Os dois chamam
     `syncNow(AUTOMATIC)`.
  4. `SyncGate` pede outro passe se chegou escrita enquanto o worker rodava, para o KEEP não
     engolir a pendência. Sem um worker novo por escrita.
  5. Sem sessão o worker termina em sucesso e não chama o servidor. Erro de sync devolve
     `Result.retry()`. `CancellationException` segue.
  6. Puxar para atualizar na Home chama `syncNow()` manual na coroutine do `ViewModel`.
- **Critérios de aceitação:**
  - [ ] Abrir o app com sessão agenda sync automático.
  - [ ] Escrita local com sessão agenda o mesmo unique work.
  - [ ] Puxar para atualizar usa o modo manual.
  - [ ] Dois agendamentos seguidos deixam um único work, com restrição de rede.
- **Verificação:** `./gradlew :app:testDebugUnitTest`.
- **Não fazer:** indicador visual (M4.28) além do gancho do gesto.
- **Ponto de verificação:** testes do coordenador, do runner e do agendador passam.

### M4.28 — Mostrar o estado da sincronização

- **O que:** indicador ao vivo na Home e no Perfil.
- **Arquivos:** `SyncSnapshot`, `SyncRepository.observeStatus`, `HomeViewModel`, `HomeScreen`,
  `ProfileViewModel`, `ProfileScreen`, `strings.xml`.
- **Como:**
  1. `observeStatus()` combina sessão, corrida do motor, `lastSyncAt` e a contagem de despesas
     `LOCAL`/`PENDING`.
  2. Fase, nesta ordem: oculto sem sessão; sincronizando; erro; pendente se a contagem for maior
     que zero; sincronizado só com `lastSyncAt` e sem pendência; senão "ainda não sincronizado".
  3. Erro mostra a frase em português e a ação "Tentar novamente". Pendente não desabilita a lista.
  4. O Perfil continua com o horário. O botão diz "Tentar novamente" quando a fase é erro.
- **Critérios de aceitação:**
  - [ ] O texto muda quando o `StateFlow` muda, sem recriar a Activity.
  - [ ] Erro tem "Tentar novamente".
  - [ ] Pendente não bloqueia o uso local.
  - [ ] Nenhum texto novo fica hardcoded no composable.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e, no
  emulador, Home e Perfil com pendência e com falha.
- **Não fazer:** centro de notificações.
- **Ponto de verificação:** unitários e assemble passam; captura descrita no PR.

### M4.29 — Testar o motor de sync com API falsa

- **O que:** cobrir envio, coleta incremental, conflito, offline e exclusão no fake, sem rede.
- **Arquivos:** `SyncRepositoryImplTest`, `SyncCursorTest`, `FakeRemoteDataSourcesTest`,
  `SyncCoordinatorTest`, `SyncWorkerRunnerTest`, `WorkManagerSyncSchedulerTest`.
- **Como:** API falsa já usada pelos testes. Sem `delay`. Sem Supabase. O teste de conflito
  afirma o vencedor e o estabelecimento que ficou; se a regra inverter, falha.
- **Critérios de aceitação:**
  - [ ] Há casos de envio, coleta, conflito, offline e exclusão lógica.
  - [ ] O fake filtra por `updatedAfter` e simula rede e erro.
  - [ ] Nenhum teste fala com o Supabase.
- **Verificação:** `./gradlew :app:testDebugUnitTest`.
- **Não fazer:** teste de UI instrumentado.
- **Ponto de verificação:** a tarefa inteira de testes fica verde.

### M4.30 — Aplicar migrations em paralelo ao lançamento

- **O que:** documentar e encaixar `supabase db push` antes do APK novo.
- **Arquivos:** `docs/RELEASE.md`, `.github/workflows/android-release.yml`, `docs/AVALIACAO.md`.
- **Como:**
  1. A migration entra no Git, é aditiva e roda com `supabase db push` **antes** de publicar o
     rascunho. A versão antiga continua no ar durante a janela.
  2. Proibido, sem plano escrito no PR: `DROP COLUMN`, `DROP TABLE`, `NOT NULL` sem default em
     tabela que já tem linha, renomear coluna que o app antigo lê.
  3. Rollback é uma migration nova para a frente. Não se edita migration já aplicada.
  4. O workflow, antes do `assembleRelease`, executa `supabase db push` quando o Environment
     `release` tem `SUPABASE_ACCESS_TOKEN`, `SUPABASE_DB_PASSWORD` e `SUPABASE_PROJECT_REF`.
     Sem esses secrets o job avisa e segue, e a pessoa aplica o comando antes de publicar o
     rascunho — o APK do workflow ainda é rascunho.
- **Critérios de aceitação:**
  - [ ] O processo está em `docs/RELEASE.md` e o workflow tem o passo.
  - [ ] A janela com o app antigo está descrita.
  - [ ] Rollback está descrito.
  - [ ] Não há migration destrutiva nova neste branch.
- **Verificação:** releitura do documento e do YAML. Não há banco remoto para simular duas versões
  daqui; o teste de compatibilidade é a regra aditiva e o schema atual.
- **Não fazer:** backend de avaliação (M8.17) nem `db push` contra o projeto real nesta máquina.

## 5. Fora do escopo

- Levar dados do visitante com pergunta (M4.31, `feat/contas/migrar-dados-visitante`).
- Lixeira de 30 dias (M4.33).
- Itens da nota, foto do recibo e notificação de falha (M5.4).
- Recuperar senha (M4.32).

## 6. Pegadinhas

- O trigger do Postgres ignora o `updated_at` enviado pelo cliente. Comparar o valor devolvido.
- Avançar o cursor com o relógio do push perde escrita de outro aparelho feita no meio.
- Upsert antes do pull faz a versão velha vencer, porque o trigger carimba `now()`.
- `ExistingWorkPolicy.KEEP` não enfileira de novo enquanto o worker roda: o `SyncGate` existe por isso.
- `WorkManager` no `onCreate` quebra o init de teste do Robolectric. O app não agenda quando
  `Build.FINGERPRINT` é `robolectric`.
- Categoria apagada no remoto e ainda referenciada por despesa local não pode sumir antes do
  pull da despesa reatribuir a categoria.

## 7. Commits sugeridos

```text
docs(sync): spec do motor offline-first          refs #173
feat(sync): pull incremental e conflito por updatedAt   refs #173
feat(sync): agenda sync com WorkManager          refs #174
feat(sync): indicador de pendente e erro         refs #175
test(sync): motor com API falsa                  refs #176
docs(release): migrations antes do app novo      refs #177
```

## 8. Para a pessoa revisar

- Home logada: puxar a lista sincroniza; o texto não pode dizer "Sincronizado" com despesa
  pendente ou antes do servidor responder.
- Perfil: erro de rede mostra frase completa e "Tentar novamente". Dá para cadastrar despesa
  enquanto está pendente.
- Visitante que entra e **não** toca em sincronizar: a despesa local não aparece no Supabase.
  Abrir o app pode trazer o que já estava na conta.
- Dois aparelhos: apagar num some no outro; editar os dois fica com a edição de `updated_at` maior.
