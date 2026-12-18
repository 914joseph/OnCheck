# Spec — `feat/notificacoes/centro`

| | |
|---|---|
| Fase | M5 · Prioridade P1 · Tamanho M |
| Depende de | `feat/navegacao-inferior` (já na `main`) |
| Épico | Central de notificações |
| Issues | M5.1 (#180), M5.2 (#181), M5.3 (#182), M5.4 (#183) |
| Adequado para | ZCode com a pessoa no loop. A migration mexe no banco local e a integração com o sync precisa de revisão. |

## 1. Resultado esperado

O app passa a guardar notificações locais em uma tabela própria, mostrar o sino com o contador de
não lidas na Home e oferecer um centro para filtrar, abrir, remover com desfazer e limpar tudo,
alimentado por falhas de sincronização e pela API de prazos que a Família vai usar.

## 2. Contexto

O roadmap (M5, seção 5.7 do guia do avaliador) coloca a central de notificações antes da Família
porque convites e prazos precisam de um lugar para aparecer. Sem push, o centro lê eventos locais
do Room. A falha de sincronização já é detectada em `SyncRepositoryImpl` (M4.28), mas hoje só
aparece no indicador da Home e do Perfil; os prazos da Família entram depois, em M6.23.

**Leia antes de começar** (nesta ordem):

1. `data/local/AppDatabase.kt` e `di/DatabaseModule.kt`: versão 8, migrations e registro de DAOs.
2. `data/repository/ExpenseRepositoryImpl.kt` e `domain/repository/ExpenseRepository.kt`: padrão de
   repositório, `Flow`, `@Inject` e validação com `require`.
3. `data/repository/SyncRepositoryImpl.kt`: onde a falha e o sucesso do sync são tratados.
4. `ui/navigation/NavGraph.kt`, `ui/navigation/Routes.kt` e `ui/screens/home/HomeScreen.kt`: abas,
   rotas tipadas e `TopAppBar` da Home.
5. `ui/screens/trash/TrashScreen.kt` e `TrashViewModel.kt`: estados `UiState`, diálogo de
   confirmação e erro em português.
6. `data/local/MigrationTest.kt` e `data/repository/ExpenseRepositoryImplTest.kt`: padrão dos
   testes com Room em memória.
7. `docs/AVALIACAO.md`, seção 5.7: AV-32, AV-33 e AV-34.

**Estado atual:** o banco está na versão 8, sem tabela de notificações. A Home tem `TopAppBar`
com os botões de Lixeira e Histórico, e nenhum sino. `SyncRepositoryImpl` guarda a última falha
em memória (`RunState.Failed`) e não persiste evento nenhum. Não há rotas nem telas de
notificações.

## 3. Decisões já tomadas

- Notificação é local, no Room. Nada de push, canal ou permissão neste branch (M5.5).
- O tipo da notificação é um enum fechado. Além dos tipos pedidos na lista (convite, prazo e
  atividade de nota), entra `SYNC_FAILURE`, porque M5.4 exige a falha de sync no centro.
- Toda notificação tem um tipo de referência explícito (`EXPENSE`, `FAMILY`, `INVITE` ou `SYNC`).
  O id da referência só pode faltar quando o tipo é `SYNC`. A navegação consulta o par
  tipo + id; nunca guarda id solto.
- Cada evento tem uma chave de deduplicação (`eventKey`) com índice único. Inserir o mesmo evento
  duas vezes não cria outra linha; eventos diferentes sempre recebem ids novos.
- O contador de não lidas vem de `COUNT(*) WHERE readAt IS NULL` no Room. Nunca é subtraído em
  memória, então não fica negativo.
- O sino fica no `TopAppBar` da Home, à direita dos botões existentes, para não sobrepor o título.
- O sino não abre a lista direto. Ele abre um painel lateral, à direita, com as cinco notificações
  mais recentes. No painel há **Marcar tudo como lido** e, no rodapé, **Ver todas as notificações**,
  que abre a tela completa. Tocar num item marca só ele como lido (a bolinha some) e abre o destino
  da referência: a despesa, a aba Família (convite e família) ou, na falha de sincronização, a lista
  completa, onde fica **Tentar novamente**.
- Textos de interface novos ficam em `strings.xml`. Título e corpo das notificações são dados
  gravados no banco; os eventos locais criam esses textos em português no repositório.
- O sino é um `NotificationBellViewModel` próprio, para não mudar a assinatura de `HomeViewModel`.
- A tela de notificações pode depender de `SyncRepository` porque a ação de tentar sincronizar de
  novo é dela; a exceção entra em `ArchitectureTest` com comentário.

## 4. Tarefas

### M5.1 — Criar a tabela e o repositório de notificações

- **O que:** criar modelo, entidade, DAO, repositório e migration da tabela `notifications`.
- **Arquivos:** criar `domain/model/AppNotification.kt`,
  `domain/repository/NotificationRepository.kt`, `data/local/NotificationEntity.kt`,
  `data/local/NotificationDao.kt`, `data/repository/NotificationRepositoryImpl.kt`; alterar
  `data/local/AppDatabase.kt`, `di/DatabaseModule.kt` e o schema exportado em `app/schemas/`.
- **Como:**
  1. Em `domain/model/AppNotification.kt`, definir:
     - `enum class NotificationType { INVITE, DEADLINE, EXPENSE_ACTIVITY, SYNC_FAILURE }`.
     - `enum class NotificationReferenceType { EXPENSE, FAMILY, INVITE, SYNC }`.
     - `data class NotificationReference(val type: NotificationReferenceType, val id: String?)`.
     - `data class AppNotification(id, type, title, body, createdAt, readAt, reference, eventKey)`
       com `val isRead get() = readAt != null`.
  2. `NotificationEntity` mapeia a tabela `notifications` com colunas `id`, `type`, `title`,
     `body`, `readAt`, `createdAt`, `referenceType`, `referenceId` e `eventKey`. Índices únicos em
     `eventKey` e comum em `createdAt`. `referenceType` é `NOT NULL`; `referenceId` é anulável.
  3. `NotificationDao` expõe:
     - `observeAll(): Flow<List<NotificationEntity>>` em `createdAt DESC`;
     - `observeUnreadCount(): Flow<Int>` contando `readAt IS NULL`;
     - `insert` com `OnConflictStrategy.IGNORE` (a chave única de `eventKey` deduplica);
     - `markRead(id, at)` atualizando só quando `readAt IS NULL`;
     - `deleteById(id)`, `clearAll()`, `deleteByEventKey(eventKey)` e `findById(id)`.
  4. `NotificationRepository` expõe `observeNotifications()`, `observeUnreadCount()`,
     `markAsRead(id, at = System.currentTimeMillis())`, `remove(id)`, `restore(notification)`,
     `clearAll()`, `notifySyncFailure(error)`, `resolveSyncFailure()` e
     `notifyDeadline(expenseId, dueAt, title, body)`. Valida com `require` mensagens em português:
     referência com id obrigatório fora de `SYNC`, título/corpo não vazios e prazo com despesa e
     instante válidos.
  5. `NotificationRepositoryImpl` usa `UUID.randomUUID()` para ids novos. `restore` reinsere a
     mesma notificação (preservando `readAt`, `createdAt` e `eventKey`).
  6. Subir `AppDatabase` para versão 9, adicionar `NotificationEntity` e `notificationDao()`, criar
     `MIGRATION_8_9` com `CREATE TABLE` e os dois índices, e registrar a migration no
     `DatabaseModule`. Exportar o schema 9.
- **Critérios de aceitação:**
  - [ ] Entidade, DAO e repositório existem, com migration e schema exportado.
  - [ ] Operações de listar, marcar lida, remover e limpar tudo funcionam.
  - [ ] Os tipos de notificação são um enum fechado.
  - [ ] Testes de DAO cobrem as operações.
- **Verificação:** `./gradlew :app:testDebugUnitTest`; testes `NotificationDaoTest` e
  `NotificationRepositoryImplTest` passam e `MigrationTest` valida a 8 → 9.
- **Não fazer:** UI do centro, canais, permissão ou agendamento de prazos.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` sem falhas.

### M5.2 — Adicionar o sino e a lista de notificações

- **O que:** colocar o sino com contador na Home e abrir a tela de notificações com filtro por
  tipo, estado vazio e erro.
- **Arquivos:** criar `ui/screens/notifications/NotificationBellViewModel.kt`,
  `ui/screens/notifications/NotificationsViewModel.kt`,
  `ui/screens/notifications/NotificationsScreen.kt`,
  `ui/screens/notifications/NotificationDrawer.kt`,
  `ui/screens/notifications/NotificationVisuals.kt`; alterar `ui/screens/home/HomeScreen.kt`,
  `ui/navigation/Routes.kt`, `ui/navigation/NavGraph.kt`, `ui/common/Formatters.kt`,
  `res/values/strings.xml` e `ArchitectureTest.kt`.
- **Como:**
  1. `NotificationBellViewModel` observa `observeUnreadCount()` e expõe `StateFlow<Int>`, caindo
     para 0 em erro de leitura.
  2. Na `TopAppBar` da Home, adicionar `IconButton` com `Icons.Outlined.Notifications` e
     `BadgedBox`. O badge só aparece com contador maior que zero. A descrição de acessibilidade
     informa o número de não lidas. Tocar no sino abre o painel lateral com as cinco mais recentes,
     **Marcar tudo como lido** e, no rodapé, **Ver todas as notificações**.
  3. `NotificationsRoute` entra no grafo externo. **Ver todas as notificações** navega para ela;
     voltar usa `popBackStack()`. Tocar numa notificação marca só ela como lida e abre o destino:
     `EXPENSE` vai para `ExpenseDetailRoute(id)`, `FAMILY` e `INVITE` abrem a aba Família, e
     `SYNC` abre a lista completa.
  4. `NotificationsViewModel` combina `observeNotifications()` com o filtro selecionado
     (`NotificationFilter`: todas, convite, prazo, atividade e sincronização) em `UiState`.
     O estado de sucesso carrega também `hasAny` para distinguir lista vazia de filtro vazio.
  5. A tela mostra chips horizontais de filtro, lista em `LazyColumn` com chave por id, título,
     corpo, data/hora (`formatDateTime`), ícone por tipo e indicador de não lida. Tocar no cartão
     marca como lida (M5.3).
  6. Estado vazio sem notificações e estado vazio do filtro usam mensagens diferentes. Erro de
     carregamento mostra a mensagem em português vinda do `UiState.Error`.
  7. Textos novos em `strings.xml`; nenhum literal de interface em composable.
- **Critérios de aceitação:**
  - [ ] O sino mostra o contador de não lidas, abre o painel lateral e, por **Ver todas as notificações**, a lista.
  - [ ] A lista agrupa ou filtra por tipo.
  - [ ] Estado vazio e erro têm conteúdo.
  - [ ] O contador atualiza ao marcar como lida.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e, no
  emulador, abrir o sino, filtrar e navegar de volta.
- **Não fazer:** remover, desfazer ou limpar tudo (M5.3); notificações do sistema (M5.5).
- **Ponto de verificação:** testes e build passam antes de seguir.

### M5.3 — Marcar como lida, remover e limpar tudo

- **O que:** completar as ações do centro e refletir cada uma na lista e no contador.
- **Arquivos:** alterar `NotificationsViewModel.kt`, `NotificationsScreen.kt`,
  `HomeScreen.kt` (via observação do contador) e `strings.xml`; criar
  `NotificationsViewModelTest.kt`.
- **Como:**
  1. Tocar em uma notificação chama `markAsRead(id)` antes de navegar para a referência, quando
     houver. O contador da Home diminui porque observa o mesmo banco.
  2. Cada linha fica dentro de `SwipeToDismissBox` com deslizar da direita para a esquerda. Ao
     concluir o gesto, o ViewModel remove pelo repositório e emite um evento com a notificação
     removida. A tela mostra Snackbar "Notificação removida" com ação "Desfazer", que chama
     `restore(notification)`.
  3. "Limpar tudo" fica na `TopAppBar`, habilitado só com notificações. Pede confirmação em
     `AlertDialog`; cancelar não altera nada; confirmar chama `clearAll()`.
  4. Falhas de ação viram `actionError` e aparecem em diálogo com mensagem em português. O contador
     é sempre a contagem do Room, então nunca fica negativo.
  5. Testes do ViewModel cobrem filtro, marcar lida, remover/restaurar, limpar tudo e erro.
- **Critérios de aceitação:**
  - [ ] Abrir uma notificação marca como lida.
  - [ ] Deslizar remove com possibilidade de desfazer.
  - [ ] "Limpar tudo" pede confirmação e remove todas.
  - [ ] A lista e o contador refletem as ações.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e, no
  emulador, testar cada ação com capturas em `capturas/feat-notificacoes-centro/`.
- **Não fazer:** alimentar o centro com eventos (M5.4).
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` sem falhas.

### M5.4 — Alimentar o centro com eventos locais

- **O que:** gerar a notificação de falha de sincronização e expor a inserção de prazo, sem
  duplicar eventos e sem transformar confirmações do próprio usuário em notificação.
- **Arquivos:** alterar `NotificationRepositoryImpl.kt`, `SyncRepositoryImpl.kt`,
  `SyncRepositoryImplTest.kt`, `NotificationsViewModel.kt` e `NotificationsScreen.kt`; criar
  testes de prazo com dados fictícios.
- **Como:**
  1. `SyncRepositoryImpl` recebe `NotificationRepository`. Quando o sync falha com sessão ativa,
     chama `notifySyncFailure(error)` sem mascarar a exceção original. A notificação tem tipo
     `SYNC_FAILURE`, referência `SYNC` sem id, `eventKey = "sync-failure"`, título e corpo em
     português com a mensagem do erro. Tentativas seguintes enquanto a anterior existe são
     ignoradas pela chave única (agrupadas, não uma por tentativa).
  2. Quando o sync conclui com sucesso, `resolveSyncFailure()` apaga a notificação de falha
     pendente. Assim a ação de tentar de novo, ao dar certo, também limpa o contador.
  3. Sem sessão, o sync não gera notificação.
  4. `notifyDeadline(expenseId, dueAt, title, body)` cria notificação `DEADLINE`, referência
     `EXPENSE` com o id e `eventKey = "deadline:$expenseId:$dueAt"`. O mesmo prazo inserido duas
     vezes não duplica; o mesmo gasto com outro `dueAt` gera uma notificação nova com outro id.
     É a API que M6.21/M6.23 vão chamar.
  5. Na linha de notificação `SYNC_FAILURE`, o botão "Tentar novamente" chama `SyncRepository.syncNow()`;
     enquanto roda, fica desabilitado. Se falhar, o erro aparece no diálogo do centro.
  6. Não criar notificações para salvar, editar ou excluir despesas, categorias ou perfil:
     confirmações dessas ações continuam em Snackbar.
- **Critérios de aceitação:**
  - [ ] Falha de sync gera notificação com ação de tentar de novo.
  - [ ] O tipo de evento de prazo e a inserção de notificação de prazo existem e são testados com
        dados fictícios.
  - [ ] Ações do próprio usuário continuam em Snackbar.
  - [ ] Não duplica notificação para o mesmo evento.
- **Verificação:** `./gradlew :app:testDebugUnitTest`; no emulador, simular falha de sync (modo
  avião com sessão) e inserir uma notificação de prazo de teste no banco pelo `adb`.
- **Não fazer:** canais/permissão (M5.5), agendamento real (M6.23), push remoto.
- **Ponto de verificação:** testes de sync, notificação e ViewModel verdes.

## 5. Fora do escopo

- Canais "Prazos", "Família" e "Atividade" e permissão `POST_NOTIFICATIONS` (M5.5,
  `feat/notificacoes/canais-e-permissoes`).
- Preferências de antecedência de lembrete (M5.6).
- Agendamento real dos prazos e navegação para família/convite (M6.21, M6.23 e M6).
- Push via FCM e notificações com o app fechado.

## 6. Pegadinhas

- Room sem `fallbackToDestructiveMigration`: a migration 8 → 9 precisa casar exatamente com o
  schema exportado, inclusive os nomes e a unicidade dos índices.
- Room já converte enums para texto; não criar `TypeConverter` desnecessário. Conferir que a
  migration usa `TEXT NOT NULL` para `type` e `referenceType`.
- Referência sem tipo quebra a navegação. `referenceId` só pode ser nulo em `SYNC`, e o
  repositório deve validar isso.
- A chave única `eventKey` precisa usar `OnConflictStrategy.IGNORE`: `REPLACE` apagaria uma linha
  existente e ressuscitaria a notificação como não lida a cada tentativa de sync.
- Capturar falha do próprio repositório de notificações dentro do `catch` do sync não pode trocar
  a exceção original nem engolir `CancellationException`.
- `HomeViewModel` não deve ganhar dependência nova só pelo sino; o contador tem ViewModel próprio.
- No `SwipeToDismissBox`, o gesto só deve disparar uma remoção por linha; o desfazer reinsere a
  cópia guardada no evento, não uma notificação recriada.
- O `ArchitectureTest` bloqueia `SyncRepository` fora das telas de conta; incluir
  `screens/notifications/` na lista com justificativa.

## 7. Commits sugeridos

```text
docs(notificacoes): spec do centro de notificações          refs #180
feat(notificacoes): tabela, DAO e repositório               refs #180
feat(notificacoes): sino e lista por tipo                   refs #181
feat(notificacoes): ler, remover com desfazer e limpar tudo refs #182
feat(notificacoes): falha de sync e inserção de prazo       refs #183
docs(avaliacao): roteiro do centro de notificações         refs #180
```

## 8. Para a pessoa revisar

- Home: o sino fica no canto direito sem cobrir o título; com uma notificação não lida o badge
  mostra `1`. Tocar no sino abre o painel pela direita. **Marcar tudo como lido** tira as bolinhas
  e zera o badge. **Ver todas as notificações** abre a lista. Tocar num prazo tira a bolinha
  daquele item e abre a despesa; ao voltar, o badge reflete a leitura.
- Centro: filtrar por convite, prazo, atividade e sincronização; lista vazia e filtro vazio têm
  textos distintos; deslizar da direita para a esquerda remove e o Snackbar permite desfazer;
  "Limpar tudo" só apaga depois de confirmar e não apaga nada ao cancelar.
- Sync: com a conta logada e o aparelho em modo avião, tocar em tentar sincronizar gera **uma**
  notificação de falha, não uma por tentativa. Ao voltar a rede e sincronizar com sucesso, a
  notificação de falha some.
- Banco: atualizar da versão 8 para 9 mantém despesas, categorias e itens; a tabela nova nasce
  vazia.
