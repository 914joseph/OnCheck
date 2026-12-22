# Spec — `feat/familia/prazos-notificacoes`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho M |
| Depende de | `feat/familia/despesa-cada-um-registra` (já na `main`) |
| Épico | Família |
| Issues | M6.22 (#202), M6.23 (#203), M6.24 (#204) |
| Adequado para | ZCode com a pessoa no loop. O agendamento, a permissão e o selo pedem conferência no emulador. |

## 1. Resultado esperado

O ciclo guarda o prazo e o status `OPEN`, `OVERDUE` ou `PAID`, persistido pelas regras de `CycleRules`. Lembretes locais com WorkManager disparam na antecedência escolhida (1, 3 ou 7 dias) e no vencimento; o toque abre a despesa compartilhada. A aba Família mostra a contagem de pendências e o selo **Atrasada** nos ciclos vencidos; os dois somem quando tudo está pago.

## 2. Contexto

`CycleRules.nextStatus` já calcula o status, e o pagamento já grava `PAID` quando todas as cotas fecham. O ciclo ainda nasce com o status que o chamador mandar em `saveCycle`, e abrir a tela não persiste `OVERDUE`. A M6.21 grava lembrete e prazo encerrado no centro só ao abrir o detalhe, com antecedência fixa de 1 dia. O canal Prazos, a preferência 1/3/7 e `SystemNotifier.post` existem; o toque da notificação de sistema só abre o app. Recorrência fica no branch seguinte.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/familia/prazos-notificacoes` e as seções 2.3 e 2.4.
2. `docs/specs/M6/feat-familia-modelo-de-dados.md`: status do ciclo.
3. `docs/specs/M6/feat-familia-despesa-cada-um-registra.md`: lembrete no centro, chaves e o que ficou para este branch.
4. `docs/specs/M5/feat-notificacoes-canais-e-permissoes.md`: `ReminderPolicy.leadDaysBefore`, canais e `SystemNotifier`.
5. `domain/model/CycleRules.kt`, `SharedExpense.kt`, `ReminderSettings.kt` e `domain/repository/SharedExpenseRepository.kt`.
6. `data/repository/SharedExpenseRepositoryImpl.kt`: `saveExpenseWithCycle`, `saveCycle`, `updateCycle`, pagamentos e `refreshEachPaysOwnDeadlines`.
7. `data/notification/AndroidSystemNotifier.kt`, `data/sync/WorkManagerSyncScheduler.kt`, `SyncWorker.kt` e `SyncWorkerRunner.kt`.
8. `ui/navigation/OnCheckBottomBar.kt`, `FamilyListViewModel.kt`, `FamilyManageScreen.kt` e `MainActivity.kt`.

**Estado atual:** `saveExpenseWithCycle` já aplica `CycleRules` com cotas vazias. `saveCycle` insere o status recebido. `updateCycle` grava o status do chamador. `refreshEachPaysOwnDeadlines` não atualiza o ciclo. A lista da família mostra **Aberta** / **Atrasada** / **Paga** a partir do status gravado. A barra inferior não tem selo. O schema local está na versão 11. O sync da família ainda não existe; o reagendamento “a cada sync” cobre o passe do `SyncWorker` e as escritas locais.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Status no ciclo.** Prazo e status ficam em `shared_expense_cycles`. A despesa não ganha esses campos. Sem migration.
- **Nascimento.** Com prazo ainda no futuro e sem cota quitada, o ciclo nasce `OPEN`. `saveExpenseWithCycle` e `saveCycle` ignoram o status enviado e gravam `CycleRules.nextStatus(OPEN, now, dueAt, cotas atuais)`. Prazo já vencido na criação grava `OVERDUE`, porque `now > dueAt`.
- **Transições.** As de `CycleRules`: todas as cotas `PAID` (e ao menos uma) → `PAID`; senão `now > dueAt` → `OVERDUE`; senão `OPEN`. `PAID` não reabre. `OVERDUE` volta a `OPEN` se o prazo passar a ser futuro. `updateCycle` recalcula o status; não aceita `PAID` com cota em aberto.
- **Persistir ao longo do tempo.** `refreshCycleStatuses(now)` percorre ciclos não excluídos ainda não `PAID` e grava o `nextStatus`. Roda ao abrir a lista da família, o detalhe da família, o detalhe da despesa, depois de gravar cotas ou pagamento, no worker de prazo e no fim do `SyncWorker`. A UI lê o status gravado; não calcula atraso só na tela.
- **Um paga por todos.** Depois do pagamento, a cota de quem pagou fica `PAID` e as demais `PENDING`. O ciclo só vai a `PAID` quando não restar cota `PENDING`. Isso já é o código da M6.16; este branch não muda a regra de cota.
- **Quem recebe lembrete.** Membro `ACTIVE` com cota `PENDING` no ciclo, nos dois modos. Sem cota, ninguém é agendado. Quem já pagou não recebe. Ciclo `PAID` ou despesa excluída cancela o trabalho.
- **Antecedência.** `ReminderPolicy.leadDaysBefore(settings, DEADLINES)`. Canal Prazos desligado devolve nulo: não agenda lembrete nem vencimento. Valor fora de 1, 3 e 7 vira 1. O instante do lembrete é `dueAt - leadDays * 24 h`. O do vencimento é `dueAt`. Se o instante já passou e a cota continua `PENDING`, o trabalho entra com atraso zero.
- **WorkManager, não alarme exato.** `OneTimeWorkRequest` com `setInitialDelay`. Sem `AlarmManager` e sem `SCHEDULE_EXACT_ALARM`. Nome único por ciclo, usuário e tipo: `deadline-reminder:<cycleId>:<userId>` e `deadline-overdue:<cycleId>:<userId>`. Reagendar usa `ExistingWorkPolicy.REPLACE`, então o sync não duplica.
- **O worker.** Recalcula o status do ciclo, grava no centro com as mesmas `eventKey` da M6.21 (`share-reminder:...` e `share-overdue:...`) e chama `SystemNotifier.post`. Permissão negada ou canal desligado: o centro ainda recebe a linha; o sistema não publica; o worker termina com sucesso. Sem sessão, sucesso e sem aviso.
- **Centro na abertura.** `refreshEachPaysOwnDeadlines` continua, e passa a valer também para `ONE_PAYS_FOR_ALL`. A antecedência deixa de ser 1 dia fixo e lê `leadDaysBefore`. A mesma chave de novo não duplica.
- **Toque.** `SystemNotifier.post` ganha o id da despesa compartilhada. O `PendingIntent` leva `EXTRA_SHARED_EXPENSE_ID`. `MainActivity` oferece esse extra a um `PendingSharedExpense`; o grafo abre `FamilyExpenseDetailRoute`. Sem o extra, o toque só abre o app, como hoje. Não perder o id no `PendingIntent`.
- **Reagendar.** Depois de criar despesa com ciclo, gravar cotas, registrar pagamento, mudar prazo, ligar/desligar Prazos, mudar a antecedência, abrir o app (depois do retorno do Robolectric) e no fim de cada passe do `SyncWorker`. Sem sessão, cancela os trabalhos de prazo.
- **Pendência.** Cota `PENDING` do membro atual em ciclo não `PAID`. Ciclo pago não entra. A contagem na aba Família é o número dessas cotas, em todas as famílias da pessoa. Zero esconde o selo. Visitante não mostra selo.
- **Selo de atraso.** No detalhe da família, ciclo `OVERDUE` mostra o texto **Atrasada** (já existe) e um selo com o mesmo texto. Na lista, a família com algum ciclo `OVERDUE` mostra o selo **Atrasada**. Cor sozinha não indica atraso. Textos em `strings.xml`.
- **Sem `SyncTrigger` da família e sem push.** Duas contas no mesmo aparelho compartilham o Room.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M6.22 — Controlar o prazo e o status do ciclo

- **O que:** grave o prazo no ciclo, faça-o nascer `OPEN` quando o prazo ainda vale, persista `OVERDUE` depois do vencimento e `PAID` só com todas as cotas pagas.
- **Arquivos:** alterar `SharedExpenseRepository`, `SharedExpenseRepositoryImpl`, `FakeSharedExpenseRepository`, `SharedExpenseCycleDao` (consulta dos ciclos ainda não pagos), `FamilyListViewModel`, `FamilyManageViewModel`, `FamilyExpenseDetailViewModel`; testes de `CycleRules` (já existem), do repositório e dos ViewModels que passam a chamar a conferência.
- **Como:**
  1. `saveExpenseWithCycle` e `saveCycle` calculam o status com `CycleRules` e as cotas atuais.
  2. `updateCycle` recusa transição que `canTransition` nega e recalcula com as cotas e o `dueAt` novo. `PAID` com cota `PENDING` é recusado: o status gravado continua o de `nextStatus`.
  3. `refreshCycleStatuses` atualiza só quando o status muda. Ciclo `PAID` não é reaberto.
  4. Abrir lista, detalhe da família e detalhe da despesa chama a conferência. Falha na conferência não esconde a tela.
- **Critérios de aceitação:**
  - [ ] O ciclo nasce `ABERTA` com prazo.
  - [ ] Vencido sem pagamento vira `ATRASADA`.
  - [ ] Com todas as cotas pagas vira `PAGA`.
  - [ ] As transições são testadas e não regridem.
- **Verificação:** testes do repositório com `now` fixo: nascimento `OPEN`, conferência depois do prazo grava `OVERDUE`, pagamento de todas as cotas grava `PAID`, `PAID` com cota pendente não grava, segunda conferência não muda `updatedAt` à toa se o status já é o certo. `CycleRulesTest` continua passando.
- **Não fazer:** WorkManager (M6.23), selo na aba (M6.24), recorrência.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

| Caso | Entrada | Saída |
|---|---|---|
| nasce | prazo futuro, sem cota paga | ciclo `OPEN` com o `dueAt` |
| vence | `now > dueAt`, cota `PENDING` | `OVERDUE` gravado |
| quita | todas as cotas `PAID` | `PAID` |
| `PAID` aberto | `updateCycle` pede `PAID` com cota `PENDING` | status continua `OPEN` ou `OVERDUE` |
| reabre prazo | `OVERDUE` e `dueAt` no futuro, cota pendente | `OPEN` |
| pago | ciclo `PAID`, `now > dueAt` | continua `PAID` |

### M6.23 — Agendar lembretes locais de prazo

- **O que:** agende lembrete e vencimento com WorkManager conforme a preferência, reagende sem duplicar, abra a despesa no toque e não quebre o app se a permissão for negada.
- **Arquivos:** criar `domain/repository/DeadlineReminderScheduler.kt`, `data/notification/WorkManagerDeadlineReminderScheduler.kt`, `DeadlineReminderWorker.kt`, `DeadlineReminderRunner.kt`, `ui/navigation/PendingSharedExpense.kt`; alterar `SystemNotifier`, `AndroidSystemNotifier`, `MainActivity`, `NavGraph`, `OnCheckApplication` ou o startup já existente, `SyncWorkerRunner`, `ReminderPreferencesViewModel`, `SharedExpenseRepositoryImpl`, `RepositoryModule`/`DatabaseModule`, `FakeSharedExpenseRepository`, `docs/AVALIACAO.md`; testes do agendador, do runner e do `PendingIntent`/extra.
- **Como:**
  1. `DeadlineReminderScheduler.rescheduleAll()` cancela o que não vale mais e enfileira lembrete e vencimento de cada cota `PENDING` do usuário da sessão.
  2. Canal Prazos desligado ou sem sessão: cancela os trabalhos de prazo e não enfileira.
  3. O worker chama o runner: confere status, grava o centro, publica no sistema se `post` devolver `Posted`.
  4. `post` recebe `sharedExpenseId` opcional. Com id, o intent leva o extra. `PendingSharedExpense` entrega o id ao grafo, no mesmo estilo de `PendingInviteLink`.
  5. Permissão negada: `SkippedPermission`, worker com sucesso, app segue.
- **Critérios de aceitação:**
  - [ ] Os lembretes são agendados conforme a preferência (1/3/7 dias).
  - [ ] O sync reagenda sem duplicar.
  - [ ] Tocar na notificação abre a despesa correta.
  - [ ] Permissão negada não quebra o app.
- **Verificação:** testes com WorkManager de teste: 7 dias gera atraso de 7 dias; 1 dia gera 1 dia; canal desligado não enfileira; dois `rescheduleAll` deixam um trabalho por nome único; runner sem permissão não lança; extra do intent é o id da despesa. No emulador: ligar **Prazos**, criar despesa com prazo próximo, forçar o worker, conferir a notificação e o toque. Negar a permissão e abrir o app.
- **Não fazer:** indicadores da aba (M6.24), alarme exato, push, pedir permissão na abertura.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

| Caso | Entrada | Saída |
|---|---|---|
| 7 dias | Prazos ligado, antecedência 7, cota pendente | trabalho de lembrete em `dueAt - 7 dias` e de vencimento em `dueAt` |
| canal off | Prazos desligado | nenhum trabalho de prazo |
| sync de novo | `rescheduleAll` duas vezes | um trabalho por nome único |
| já pagou | cota `PAID` | trabalho cancelado |
| sem permissão | `post` devolve `SkippedPermission` | centro gravado; worker sucesso |
| toque | extra com o id | abre o detalhe dessa despesa |

### M6.24 — Mostrar atraso e pendências na aba Família

- **O que:** mostre o selo **Atrasada** nos ciclos vencidos e a contagem de pendências na aba Família; os dois somem quando tudo é pago.
- **Arquivos:** alterar `OnCheckBottomBar`, `NavGraph`, `FamilyListViewModel`, `FamilyScreen`, `FamilyManageViewModel`, `FamilyManageScreen`, `strings.xml`, `docs/AVALIACAO.md`; testes da lista, da gestão e da contagem.
- **Como:**
  1. A conferência da M6.22 roda ao abrir a aba, para o selo ler `OVERDUE` gravado.
  2. `FamilyHome` ganha `pendingCount` e cada `FamilySummary` ganha `hasOverdue`.
  3. A aba Família usa `BadgedBox` com a contagem. Zero não mostra selo. O texto de acessibilidade vem de plurals.
  4. Ciclo atrasado no detalhe e família com atraso na lista mostram o selo com o texto **Atrasada**, além da cor.
- **Critérios de aceitação:**
  - [ ] O selo aparece nos ciclos atrasados.
  - [ ] A contagem na aba reflete as pendências.
  - [ ] Os indicadores somem quando tudo é pago.
  - [ ] Textos vêm de `strings.xml`.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. Testes: ciclo `OVERDUE` marca o selo; cota `PENDING` entra na contagem; ciclo `PAID` não entra; depois de pagar, contagem zero. No emulador: criar ciclo com prazo de ontem, abrir a aba, conferir selo e contagem; pagar e conferir que somem. Capturas em `capturas/feat-familia-prazos-notificacoes/`.
- **Não fazer:** recorrência (M6.25), contar ciclo pago, usar só cor.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| atrasado | ciclo `OVERDUE` | selo **Atrasada** no detalhe e na família |
| pendência | duas cotas `PENDING` do membro | contagem 2 na aba |
| pago | ciclo `PAID` | não entra na contagem; selo some |
| visitante | sem conta | sem selo e sem contagem |

## 5. Fora do escopo

- Recorrência, permissão de registro e próximo ciclo: `feat/familia/recorrencia`.
- Sync da família. Outro aparelho só vê a despesa quando esse motor existir.
- Push via FCM.
- Pedir `POST_NOTIFICATIONS` fora da tela de Lembretes.

## 6. Pegadinhas

- Não calcule `OVERDUE` só no composable. Sem gravar, a lista continua **Aberta** depois do prazo.
- `PAID` com cota `PENDING` quebra o saldo da M6.12. `CycleRules` já exige todas as cotas pagas.
- `now > dueAt` é o corte. No instante igual a `dueAt` o ciclo ainda está `OPEN`; o aviso de encerrado da M6.21 também usa `now > dueAt`.
- Antecedência em milissegundos: `leadDays * 24L * 60L * 60L * 1_000L`. Sem `Double`.
- Nome único do WorkManager. Sem ele, cada sync empilha outro lembrete.
- `PendingIntent` com `FLAG_IMMUTABLE`. O request code precisa distinguir notificações; o id da despesa vai no extra, não só no request code.
- `OnCheckApplication` não agenda no Robolectric. O reagendamento de prazo segue o mesmo retorno.
- `IN ()` vazio não entra. Sem família, a contagem é zero e não consulta cota.
- Não use `fallbackToDestructiveMigration` nem mude a versão do Room.
- Duas contas no mesmo aparelho: saia com **Sair e manter os dados**.

## 7. Commits sugeridos

```text
docs(familia): spec de prazos e notificações locais     refs #202 #203 #204
feat(familia): persistir prazo e status do ciclo        refs #202
feat(familia): agendar lembretes locais de prazo        refs #203
feat(familia): selo de atraso e pendências na aba       refs #204
docs(avaliacao): casos de prazo, lembrete e selo        refs #202 #203 #204
```

## 8. Para a pessoa revisar

- Criar despesa com prazo futuro: o detalhe mostra **Aberta**. Prazo de ontem, reabrir a família: **Atrasada**.
- Pagar todas as cotas: **Paga**. Tentar deixar **Paga** com alguém pendente não cola.
- Lembretes: **Prazos** ligado, antecedência 1/3/7, worker forçado, notificação de sistema, toque abre a despesa. Permissão negada: o app abre e o centro ainda pode mostrar o aviso.
- Aba Família: número das cotas pendentes; some ao pagar. Selo **Atrasada** com o texto visível, não só a cor.
- Visitante: aba sem selo.
