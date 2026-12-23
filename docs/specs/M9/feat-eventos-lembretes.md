# Spec — `feat/eventos/lembretes`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho P |
| Depende de | `feat/eventos/etapas`, `feat/eventos/tetos-e-metas` e `feat/notificacoes/canais-e-permissoes` (já na `main`) |
| Épico | Eventos |
| Issues | M9.13 (#276) |
| Adequado para | ZCode com a pessoa no loop. O lembrete precisa de conferência no emulador com Android 13+. |

## 1. Resultado esperado

A etapa com prazo ganha um lembrete local no canal Prazos, na antecedência já salva em Lembretes. Estouro de teto gera um aviso só. Canal desligado ou sem permissão não mostra nada no sistema; a central do app continua recebendo o aviso.

## 2. Contexto

A seção 2.6 manda o prazo da etapa usar o canal Prazos e a antecedência de M5.6. M6.23 já agenda o prazo da família com WorkManager, `ReminderPolicy.leadDaysBefore` e `SystemNotifier`. O evento pessoal ainda não agenda nada. O aviso de teto de M9.11 aparece na revisão e no detalhe, sem ir ao centro nem ao sistema. Este branch agenda o lembrete da etapa e o aviso único de teto. Não pede permissão de novo e não espera o evento da família.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/lembretes`.
2. `docs/specs/M5/feat-notificacoes-canais-e-permissoes.md`: `ReminderPolicy.leadDaysBefore`, canais e `SystemNotifier`.
3. `docs/specs/M6/feat-familia-prazos-notificacoes.md`: WorkManager, nome único, reagendar e o worker.
4. `docs/specs/M9/feat-eventos-etapas.md` e `docs/specs/M9/feat-eventos-tetos-e-metas.md`: prazo da etapa e aviso de teto na tela.
5. `domain/model/ReminderSettings.kt`, `DeadlineReminderPlanner.kt`, `domain/repository/DeadlineReminderScheduler.kt` e `SystemNotifier.kt`.
6. `data/notification/WorkManagerDeadlineReminderScheduler.kt`, `DeadlineReminderWorker.kt`, `DeadlineReminderRunner.kt` e `AndroidSystemNotifier.kt`.
7. `data/repository/EventRepositoryImpl.kt`: `saveStage`, `updateStage`, `deleteStage`, `closeEdition`, `cancelEdition`, `openNextEdition`, `saveLimit`, `updateLimit` e `linkExpense`.
8. `data/repository/NotificationRepositoryImpl.kt` e `NotificationDao.kt`: `eventKey` único e `audienceUserId` nulo visível ao visitante.
9. `ui/screens/notifications/ReminderPreferencesViewModel.kt`, `data/sync/SyncStartup.kt` e `SyncWorkerRunner.kt`: quem já chama `rescheduleAll`.
10. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
11. `docs/AVALIACAO.md`: seção 5.11.

**Estado atual:** o banco está na versão 14. `saveStage` grava o prazo. Encerrar e cancelar recusam etapa nova. `EventRules.ceilingWarnings` calcula o estouro; a revisão e o detalhe mostram o texto e salvam a nota. `WorkManagerDeadlineReminderScheduler.rescheduleAll` só olha cota da família e exige sessão. Canal Prazos desligado faz `leadDaysBefore` devolver nulo. `SystemNotifier.post` publica `DEADLINE` no canal `oncheck_deadlines` e, sem `sharedExpenseId`, o toque só abre o app. Não há trabalho de etapa nem aviso de teto no centro.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, da issue e do código que já está na `main`.

- **Canal.** Usa o canal Prazos que M5.5 já cria (`oncheck_deadlines`). Sem canal novo. Sem pedir `POST_NOTIFICATIONS` de novo.
- **Antecedência.** `ReminderPolicy.leadDaysBefore(settings, DEADLINES)`. Nulo: não agenda lembrete de etapa. Valor fora de 1, 3 e 7 vira 1.
- **Instante.** O lembrete dispara em `dueAt - leadDays * 24 h`. Sem `Double`. Se esse instante já passou e o prazo ainda não venceu (`now <= dueAt`), o trabalho entra com atraso zero. Prazo já vencido (`now > dueAt`) não agenda.
- **Quem agenda.** Etapa viva, situação diferente de `PAGA`, edição `PLANEJANDO` ou `EM_ANDAMENTO`. Etapa `PAGA`, removida, ou edição encerrada ou cancelada cancela o trabalho. `COM_NOTA` continua agendada.
- **Visitante.** Evento pessoal não exige conta. O agendador da etapa não lê `SessionManager`. A linha do centro nasce com `audienceUserId` nulo, visível ao visitante.
- **WorkManager.** `OneTimeWorkRequest` com `setInitialDelay`. Sem `AlarmManager`. Nome único `event-stage-reminder:<stageId>`. Reagendar usa `ExistingWorkPolicy.REPLACE`. Tag própria, separada de `oncheck-deadline`, para o reagendamento da família não cancelar a etapa.
- **Agendador próprio.** Não misturar o plano da etapa no `DeadlineReminderPlanner` da família. Um `EventStageReminderScheduler.rescheduleAll()` novo. `DeadlineReminderScheduler.rescheduleAll` da família continua igual.
- **Quando reagendar a etapa.** Depois de gravar, editar ou remover etapa; encerrar, cancelar ou abrir a próxima edição; mudar a antecedência; ligar ou desligar Prazos; abrir o app; fim do passe de sync. Os ganchos que já chamam o agendador da família passam a chamar também o da etapa.
- **Worker da etapa.** Relê a etapa, a edição e a preferência. Se não deve mais avisar, termina com sucesso e sem aviso. Grava o centro com `eventKey` `event-stage-reminder:<stageId>:<dueAt>:<leadDays>` e chama `SystemNotifier.post` com `NotificationType.DEADLINE` e sem `sharedExpenseId`. A mesma chave de novo não duplica.
- **Teto.** Depois de `linkExpense`, `saveLimit` ou `updateLimit`, se `EventRules.ceilingWarnings` não estiver vazio, grava um aviso por limite estourado. Chave `event-ceiling:<limitId>`. A mesma chave de novo não grava outra linha e não publica de novo. Sem worker diário. Sem teto, não há aviso. Meta não gera aviso.
- **Canal desligado ou sem permissão.** O centro ainda recebe a linha. O sistema não publica. O worker termina com sucesso. Desligar Prazos continua cancelando as notificações de sistema já visíveis desse canal.
- **Toque.** A notificação de sistema abre o app. Não inventar deep link de evento nem de despesa. No centro, a referência é `EVENT` com o `seriesId`; o toque marca como lida e não abre rota nova neste branch.
- **Texto.** Título e corpo em português, em `strings.xml` quando a tela ou o worker os lê pelo contexto. O worker da família hoje monta o texto no runner; o da etapa segue o mesmo padrão, em português.
- **Sem migration e sem dependência nova.** O banco continua na versão 14. `NotificationReferenceType` ganha `EVENT`; o Room já grava o enum como texto.
- **Avaliação.** AV-125 cobre o lembrete da etapa, o canal desligado e o aviso único de teto.

## 4. Tarefas

Uma issue por tarefa.

### M9.13 — Lembrar o prazo da etapa

- **O que:** agende o lembrete local da etapa no canal Prazos e grave um aviso único quando o teto estoura.
- **Arquivos:** criar `domain/model/EventStageReminderPlanner.kt`, `domain/repository/EventStageReminderScheduler.kt`, `data/notification/WorkManagerEventStageReminderScheduler.kt`, `EventStageReminderWorker.kt`, `EventStageReminderRunner.kt`, testes do planner, do agendador e do runner; alterar `EventRepositoryImpl.kt`, `NotificationRepository.kt`, `NotificationRepositoryImpl.kt`, `AppNotification.kt`, `ReminderPreferencesViewModel.kt`, `SyncStartup.kt`, `SyncWorkerRunner.kt`, `DatabaseModule.kt`, `strings.xml` se o worker ler recurso, e `docs/AVALIACAO.md`.
- **Como:**
  1. `EventStageReminderPlanner.plan` recebe `now`, `leadDays` anulável e as etapas candidatas. Nulo devolve lista vazia. Cada plano tem `uniqueName`, `signature` (`dueAt` + `leadDays`) e `delayMillis`.
  2. O agendador lê etapas vivas de edições abertas, séries pessoais, e enfileira ou cancela pelo nome único. Não consulta sessão.
  3. O worker chama o runner. Sem permissão ou canal desligado: centro gravado, sistema quieto, sucesso.
  4. `EventRepositoryImpl` chama o reagendamento da etapa depois das escritas de etapa, edição e, na abertura da próxima, das etapas copiadas. Depois de ligar nota ou gravar teto, dispara o aviso único de estouro.
  5. `NotificationRepository` ganha `notifyEventStageReminder` e `notifyEventCeiling`. Inserção com `OnConflictStrategy.IGNORE` na `eventKey`.
  6. Preferência, abertura do app e sync chamam os dois `rescheduleAll`.
- **Critérios de aceitação:**
  - [ ] O lembrete da etapa sai no canal Prazos, com a antecedência de 1, 3 ou 7 dias salva em Lembretes.
  - [ ] Canal Prazos desligado, ou sem permissão, não mostra nada no sistema.
  - [ ] A central do app continua recebendo o aviso.
  - [ ] Estouro de teto gera um aviso único, sem repetir todo dia.
  - [ ] Mudar a antecedência, o prazo ou desligar o canal reagenda ou cancela.
  - [ ] Tocar na notificação abre o app. Abrir a despesa fica para quando o deep link existir; não invente um aqui.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.EventStageReminderPlannerTest"`, os testes do agendador e do runner, depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador API 37: ligar **Prazos**, criar etapa com prazo de hoje para o atraso ser zero, forçar o worker, conferir a notificação, o centro e o toque. Desligar **Prazos**, repetir, conferir que o sistema não mostra e o centro mostra. Definir teto abaixo da nota, ligar a nota, conferir um aviso; ligar outra nota no mesmo teto e conferir que não nasce segundo aviso.
- **Não fazer:** pedir `POST_NOTIFICATIONS` de novo; canal novo; lembrete de ciclo da família (M6.23); push; deep link de evento; aviso diário de teto; evento da família (M9.15); mudar a versão do banco.
- **Ponto de verificação:** os testes do planner, do agendador e do runner passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| 7 dias | Prazos ligado, antecedência 7, etapa aberta | trabalho em `dueAt - 7 dias` |
| 1 dia | antecedência 1 | trabalho em `dueAt - 1 dia` |
| canal off | Prazos desligado | nenhum trabalho de etapa |
| janela aberta | `now` depois do instante do lembrete e `now <= dueAt` | atraso zero |
| prazo vencido | `now > dueAt` | não agenda |
| paga | etapa `PAGA` | trabalho cancelado |
| encerrada | edição `ENCERRADO` | trabalho cancelado |
| de novo | `rescheduleAll` duas vezes | um trabalho por nome único |
| prazo novo | `dueAt` muda | trabalho substituído |
| sem permissão | `post` devolve `SkippedPermission` | centro gravado; worker sucesso |
| teto | nota faz o gasto passar do teto | uma linha `event-ceiling:<limitId>` |
| teto de novo | segunda nota no mesmo teto | continua uma linha |
| toque | notificação de sistema | abre o app |

## 5. Fora do escopo

- Lembretes de ciclo da família: já estão em `feat/familia/prazos-notificacoes`.
- Pedir `POST_NOTIFICATIONS` fora da tela de Lembretes.
- Push remoto.
- Deep link para o detalhe do evento ou da despesa.
- Evento da família: `feat/eventos/familia`.
- Limite mensal da Home: `feat/eventos/orcamento-mensal`.
- Aviso de teto na revisão e no detalhe: já está em `feat/eventos/tetos-e-metas`.

## 6. Pegadinhas

- Reusar `DeadlineReminderScheduler.rescheduleAll` da família e o visitante ficar sem lembrete, porque aquele plano exige sessão.
- A tag `oncheck-deadline` cancelar o trabalho da etapa no reagendamento da família.
- Agendar com canal desligado, contra `leadDaysBefore` nulo.
- Pedir permissão na abertura ou criar outro canal.
- Aviso de teto repetir a cada nota ou a cada dia.
- `eventKey` sem o prazo: mudar o prazo e o centro recusar o aviso novo, ou o contrário, duplicar.
- Toque abrir uma rota inventada.
- `ArchitectureTest` falhar se a tela de evento passar a depender de sessão.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec dos lembretes da etapa     refs #276
feat(eventos): lembrar o prazo da etapa        refs #276
docs(avaliacao): caso do lembrete da etapa     refs #276
```

## 8. Para a pessoa revisar

- Lembretes com **Prazos** ligado: etapa com prazo de hoje, worker forçado, notificação no canal Prazos, linha no centro, toque abre o app.
- **Prazos** desligado ou permissão negada: o sistema não mostra; o centro ainda mostra.
- Teto estourado: um aviso. Segunda nota no mesmo teto não cria outro.
- Mudar o prazo da etapa ou a antecedência: o trabalho antigo some e o novo entra.
- Onde um erro passaria despercebido: visitante sem lembrete; trabalho da família cancelando o da etapa; teto avisando de novo no dia seguinte.
