# Spec — `feat/familia/recorrencia`

| | |
|---|---|
| Fase | M6 · Prioridade P2 · Tamanho G |
| Depende de | `feat/familia/prazos-notificacoes` (já na `main`) |
| Épico | Família |
| Issues | M6.25 (#205), M6.26 (#206), M6.27 (#207) |
| Adequado para | ZCode com a pessoa no loop. A geração no servidor pedia a escolha do agendador; ela está na seção 3. |

## 1. Resultado esperado

Uma despesa mensal tem dia de vencimento, gera o ciclo da competência que ainda não venceu sem duplicar e sem preencher meses passados, e deixa o criador escolher quem registra, pausar, retomar ou encerrar. O histórico de competências permanece.

## 2. Contexto

A seção 2.3 separa recorrência, quem registra o pagamento e quem pode registrar. O prazo e o status ficam no ciclo. A M6.3 já descreve `CREATOR_ONLY`, `ALL_MEMBERS` e `SPECIFIC_MEMBERS`, mas a lista de membros específicos não tinha tabela e a tela só criava despesa `ONCE`. A família continua offline-first: o Room é o que a pessoa vê; o Postgres gera o mesmo ciclo para quando a sincronização existir.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.3 e o bloco `feat/familia/recorrencia`.
2. `docs/specs/M6/feat-familia-modelo-de-dados.md`: ciclo, permissão e o que ficou para M6.26.
3. `domain/model/FamilyRules.kt`, `CycleRules.kt` e `SharedExpense.kt`.
4. `data/repository/SharedExpenseRepositoryImpl.kt`: `saveExpenseWithCycle` e os dois registros de pagamento.
5. `supabase/migrations/20261218120000_family_schema.sql` e `20261218120100_family_rls.sql`.
6. `ui/screens/family/expense/FamilyExpenseCreateScreen.kt`, `FamilyExpenseDetailScreen.kt` e `FamilyManageScreen.kt`.

**Estado atual:** o schema local está na versão 11. `recordingPermission` existe e o repositório já chama `canRecordPayment`, sem a lista de membros. Não há status de recorrência nem job no Postgres. A tela grava `ONCE` e `dueDay` nulo.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Agendador: `pg_cron` no Postgres, não Edge Function.** A geração é uma transação com a chave única `(shared_expense_id, competence_year, competence_month)`. A [documentação do pg_cron](https://supabase.com/docs/guides/database/extensions/pg_cron) inclui a extensão em todos os planos, também o gratuito. O cron do Supabase usa essa extensão. Uma Edge Function pediria chave de serviço e uma ida HTTP para fazer o mesmo `insert`. O job diário `generate-recurring-cycles` roda às 03:15 UTC (00:15 em `America/Sao_Paulo`, sem horário de verão desde 2019). O projeto gratuito pausa após 7 dias sem uso; o app gera o mesmo ciclo no Room ao abrir a lista, o detalhe da família e o detalhe da despesa, então o aparelho não depende do job.
- **Fuso.** A competência usa `America/Sao_Paulo`. `now()` do servidor fica em UTC e é convertido antes de virar data. O `dueAt` é o fim desse dia local.
- **Qual ciclo nasce.** O alvo é o mês cujo dia de vencimento (limitado ao último dia do mês) é hoje ou o próximo dia futuro. Dia 10 com hoje 5 cria março; com hoje 11 cria abril e não cria março. Não preenche buracos. A chave única e a segunda chamada não duplicam.
- **Cotas do ciclo novo.** Copiam os membros e os valores do ciclo mais recente, todas `PENDING`. Sem ciclo anterior, o ciclo nasce sem cota e a divisão continua manual.
- **Status da recorrência.** `ACTIVE`, `PAUSED`, `ENDED`, só em `MONTHLY`. Única permanece `ACTIVE`. Pausar e encerrar não apagam ciclo. Pausada e encerrada não geram. Pausada volta a `ACTIVE`. Encerrada não volta. Só o criador ativo muda o status.
- **Permissão.** Só em mensal com "um paga por todos". `SPECIFIC_MEMBERS` exige ao menos um membro ativo da família, na tabela `shared_expense_recorders`. Os outros modos gravam conjunto vazio. Só o criador altera. Membro não se inclui sozinho. Dono e admin que não são o criador não registram quando a permissão não os inclui. "Cada um paga a sua" e despesa única continuam com a regra que já estava em `FamilyRules`.
- **Quem paga o ciclo aberto.** O detalhe mostra o ciclo não pago mais antigo; o histórico lista todas as competências. Despesa mensal permanece na lista da família mesmo com o último ciclo pago, para a pessoa abrir o histórico.
- **Falha.** Cada despesa entra numa subtransação. A tabela `recurrence_generation_runs` guarda `SUCCESS` ou `FAILED` e a mensagem. A função não é concedida a `authenticated`. No app, a falha aparece no detalhe com **Tentar de novo**. Corrigida a causa, a mesma função cria o ciclo que faltava.

## 4. Tarefas

### M6.25 — Gerar ciclos de despesa recorrente

- **O que:** grave a despesa mensal com dia de vencimento e gere o próximo ciclo sem duplicar, no Room e no `pg_cron`.
- **Arquivos:** criar `RecurrenceRules`, a migration SQL, o teste pgTAP e o teste do repositório; alterar criação da despesa, repositório, lista e detalhe.
- **Como:**
  1. `RecurrenceRules.upcomingCompetence` e `dueAtMillis` seguem a tabela abaixo.
  2. `ensureUpcomingCycle` cria no máximo um ciclo, copia cotas e reagenda lembrete. `ONCE`, `PAUSED` e `ENDED` não geram.
  3. A função `generate_recurring_expense_cycles(timestamptz)` faz o mesmo no Postgres e grava a corrida. O job diário chama essa função.
  4. A tela oferece **Única** e **Mensal**. Mensal pede o dia 1–31 e esconde as datas da despesa única.
- **Critérios de aceitação:**
  - [ ] A recorrência cria o próximo ciclo na competência correta.
  - [ ] Não duplica ciclo existente.
  - [ ] A disponibilidade no plano gratuito é confirmada antes do branch.
  - [ ] Falha de geração é visível e recuperável.
- **Verificação:** `RecurrenceRulesTest`, `SharedExpenseRecurrenceTest` e `supabase/tests/recurrence_test.sql`. No emulador, criar mensal com dia futuro e conferir a competência; abrir de novo não duplica.
- **Não fazer:** permissão (M6.26), pausar (M6.27), sincronizar a família, Edge Function.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

| Hoje | Dia | Ciclos já gravados | Resultado |
|---|---|---|---|
| 5 mar | 10 | nenhum | março, vence 10 mar |
| 10 mar | 10 | nenhum | março |
| 11 mar | 10 | nenhum | abril; março não nasce |
| 11 mar | 10 | março | abril, março fica |
| 11 mar | 10 | março e abril | nada |
| 11 mar | 31 | nenhum | março, dia 31 |
| 1 abr | 31 | nenhum | abril, dia 30 |
| 5 fev (não bissexto) | 31 | nenhum | fevereiro, dia 28 |
| qualquer | 10 | despesa pausada ou encerrada | nada |
| qualquer | — | despesa única | nada |

### M6.26 — Definir permissões de registro na recorrência

- **O que:** deixe o criador escolher só ele, todos ou membros específicos, e impeça o registro de quem ficou de fora.
- **Arquivos:** tabela `shared_expense_recorders` no Room (versão 12) e no Postgres; RLS do pagamento e da lista; tela de criação e detalhe; testes de regra, repositório e pgTAP.
- **Como:**
  1. `updateRecordingPermission` só aceita o criador ativo, em despesa mensal de "um paga por todos".
  2. `recordOnePaysForAllPayment` recebe o conjunto gravado. A policy `payments_insert` também exige `private.respects_recording_permission`.
  3. Inserir na lista exige `created_by = auth.uid()`. Um membro não adiciona a própria linha.
  4. A tela mostra a escolha. Quem não pode registrar vê o aviso e não vê **Registrar pagamento**.
- **Critérios de aceitação:**
  - [ ] As três opções são configuráveis e persistidas.
  - [ ] Quem não tem permissão não registra pagamento.
  - [ ] Só o criador altera a configuração.
  - [ ] A UI reflete as permissões.
- **Verificação:** teste de repositório com criador e outro membro; pgTAP com dono, membro e admin. No emulador, trocar a permissão e abrir com a outra conta.
- **Não fazer:** pausar e encerrar (M6.27), mudar a regra de "cada um paga a sua".
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

| Permissão | Quem age | Registra |
|---|---|---|
| `CREATOR_ONLY` | criador | sim |
| `CREATOR_ONLY` | outro membro, dono ou admin | não |
| `ALL_MEMBERS` | membro ativo | sim |
| `SPECIFIC_MEMBERS` | membro da lista | sim |
| `SPECIFIC_MEMBERS` | membro fora da lista | não |
| qualquer | quem saiu | não |
| alteração | quem não criou | recusada |

### M6.27 — Pausar e encerrar a recorrência

- **O que:** permita pausar, retomar e encerrar sem apagar competências já geradas.
- **Arquivos:** `recurrenceStatus` na despesa, ações no repositório e no detalhe, selo na lista, gatilho no Postgres, `docs/AVALIACAO.md`.
- **Como:**
  1. `ACTIVE` pode ir a `PAUSED` ou `ENDED`. `PAUSED` pode voltar a `ACTIVE` ou ir a `ENDED`. `ENDED` não muda.
  2. A lista mostra **Mensal · dia N**, **Mensal · Pausada** ou **Mensal · Encerrada**.
  3. O detalhe lista as competências com o status de cada uma. Encerrar pede confirmação.
- **Critérios de aceitação:**
  - [ ] Pausar impede novos ciclos e mantém os existentes.
  - [ ] Encerrar não apaga o histórico.
  - [ ] A lista mostra o estado da recorrência.
  - [ ] Pausada pode ser retomada. Encerrada não.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador, pausar, conferir que um novo dia não cria ciclo, retomar, encerrar e ver o histórico. Capturas em `capturas/feat-familia-recorrencia/`.
- **Não fazer:** push, apagar ciclo ao encerrar, reabrir recorrência encerrada.
- **Ponto de verificação:** os três comandos passam.

| Estado | Ação | Ciclos |
|---|---|---|
| `ACTIVE` | pausar | os atuais ficam; o próximo não nasce |
| `PAUSED` | retomar | o próximo passa a nascer |
| `ACTIVE` ou `PAUSED` | encerrar | histórico fica; nada nasce |
| `ENDED` | retomar | recusado |

## 5. Fora do escopo

- Sincronizar a família com o Supabase. O mapper ganha o campo novo; o motor de sync não.
- Pagador rotativo: `feat/familia/pagador-rotativo`.
- Push e tempo real.
- Recorrência de evento: `feat/eventos/recorrencia`.

## 6. Pegadinhas

- Não use a data UTC do servidor como competência. Depois das 21h em São Paulo o dia UTC já virou.
- Dia 31 em fevereiro cai no último dia do mês, não no dia 31 do mês seguinte.
- A chave única inclui ciclo com exclusão lógica. Reative a linha em vez de inserir outra.
- `updateExpense` não muda permissão nem status da recorrência. Essas ações têm método próprio.
- O gatilho corre também para o dono do banco. Mudança sensível com `auth.uid()` nulo fica liberada para o job; com usuário autenticado, só o criador passa.
- Não conceda `generate_recurring_expense_cycles` a `authenticated`: a função escreve em todas as famílias.
- Subir a versão do Room para 12. A coluna nova é a última da entidade, para o `ALTER TABLE` bater com o schema exportado. Sem `fallbackToDestructiveMigration`.

## 7. Commits sugeridos

```text
docs(familia): spec de despesas recorrentes          refs #205 #206 #207
feat(familia): gerar o ciclo mensal sem duplicar    refs #205
feat(familia): permissão de registro na recorrência refs #206
feat(familia): pausar e encerrar a recorrência      refs #207
docs(avaliacao): roteiro da despesa recorrente      refs #205 #206 #207
```

## 8. Para a pessoa revisar

- Criar **Mensal** com dia ainda por vir: a competência é o mês atual. Com dia já passado: o mês seguinte, sem o mês que ficou para trás.
- Abrir a despesa de novo não cria outra linha da mesma competência.
- **Só o criador**, **Todos** e **Membros específicos**. A outra conta não registra quando fica de fora, e não consegue se colocar na lista.
- **Pausar** some com o próximo ciclo e mantém os antigos. **Retomar** volta a gerar. **Encerrar** deixa o histórico e não oferece retomada.
- A lista da família mostra Pausada ou Encerrada.
