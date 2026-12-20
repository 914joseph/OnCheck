# Spec — `feat/familia/despesa-cada-um-registra`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho M |
| Depende de | `feat/familia/comprovantes-nuvem` (já na `main`) |
| Épico | Família |
| Issues | M6.19 (#199), M6.20 (#200), M6.21 (#201) |
| Adequado para | ZCode com a pessoa no loop. O pagamento com duas contas, o indicador e os avisos de prazo pedem conferência no emulador. |

## 1. Resultado esperado

Um membro ativo cria a despesa "cada um paga a sua" com valor por pessoa, participantes e prazo. Cada participante registra só o próprio pagamento, com comprovante opcional. O detalhe mostra "3 de 5 pagaram" e quem falta. O criador é avisado a cada pagamento; quem ainda deve recebe lembrete antes do prazo e aviso quando o prazo encerra, sem duplicar.

## 2. Contexto

O modelo já distingue `EACH_PAYS_OWN`: `amountCents` é o valor por pessoa e `replaceShares` exige que cada cota tenha esse valor. A tela de criar despesa ainda grava só `ONE_PAYS_FOR_ALL` e abre a divisão igual, por valores ou percentual. O pagamento atual aceita um pagador escolhido e um comprovante por ciclo. O centro já deduplica por `eventKey`. Recorrência, WorkManager de prazo e selo na aba ficam nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/familia/despesa-cada-um-registra` e a seção 2.3.
2. `docs/specs/M6/feat-familia-modelo-de-dados.md`: valor por pessoa, cota e permissão de registro.
3. `docs/specs/M6/feat-familia-despesa-um-paga-por-todos.md`: criar, pagar, detalhe e aviso.
4. `docs/specs/M6/feat-familia-comprovantes-nuvem.md`: comprovante local, upload e exclusão.
5. `domain/model/FamilyRules.kt`, `CycleRules.kt`, `SharedExpense.kt` e `domain/repository/SharedExpenseRepository.kt`.
6. `data/repository/SharedExpenseRepositoryImpl.kt`: `saveExpenseWithCycle`, `replaceShares` e `recordOnePaysForAllPayment`.
7. `ui/screens/family/expense/` e `domain/repository/NotificationRepository.kt`.
8. `domain/model/ReminderPolicy.kt`: antecedência padrão de 1 dia. O agendador em si é M6.23.

**Estado atual:** `saveExpenseWithCycle` já aceita o modo. `FamilyExpenseCreateViewModel` fixa `ONE_PAYS_FOR_ALL`. Depois de salvar, a navegação abre `FamilyExpenseSplitRoute`. O detalhe trata um pagamento por despesa e mostra "Pago por". `recordOnePaysForAllPayment` recusa outro modo. `notifyDeadline` aponta para despesa pessoal. O schema local está na versão 11.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Só despesa única neste branch.** `recurrence = ONCE`, `dueDay` nulo, `recordingPermission = ALL_MEMBERS`, `splitMethod = EQUAL`. Recorrência e permissão de registro ficam em `feat/familia/recorrencia`.
- **Modo na criação.** O formulário escolhe "Um paga por todos" ou "Cada um paga a sua". O padrão continua o primeiro, para o fluxo da M6.14 não mudar. Na revisão, "Dividir com a família" abre o mesmo formulário; o valor extraído vira valor por pessoa se o modo for o segundo.
- **Valor.** Em "cada um paga a sua", o campo é o valor por pessoa. Zero é permitido, como no outro modo. Negativo e texto inválido são recusados.
- **Data e prazo.** Iguais à M6.14: a data vira a competência do ciclo; o prazo é o fim desse dia no fuso do aparelho. Despesa e ciclo entram na mesma `withTransaction`.
- **Participantes, sem divisão automática.** Depois de salvar neste modo, abre a escolha de participantes, não `ShareSplit`. Padrão: todos os `ACTIVE`, na ordem Dono, Admin, Membro e o id. Dá para incluir e tirar. O último não sai. Participante repetido é recusado. Cada cota nasce `PENDING` com o valor por pessoa. A tela mostra o resumo: nome, valor e situação.
- **Quem paga.** Só o próprio membro `ACTIVE` registra a própria cota (`FamilyRules.canRecordPayment`). Um membro não paga pela cota de outro. Quem não participa não registra.
- **Pagamento.** Valor = valor por pessoa. Data = agora. Confirmar é obrigatório. Um pagamento por membro no ciclo. Segundo pagamento do mesmo membro: "Você já registrou o seu pagamento." Não atualiza o pagamento anterior.
- **Comprovante.** Opcional, como na M6.16. "Foto ou nota" é a foto do comprovante já usada no outro modo. Sem campo novo de texto e sem migration. Cópia local, upload e falha de rede seguem a M6.18. Sem comprovante, o pagamento ainda é gravado.
- **Detalhe.** Mostra o modo, o valor por pessoa, o prazo, o indicador "N de M pagaram", a lista de quem pagou e de quem falta, e o comprovante de cada pagamento. O botão de pagar só aparece se a cota do membro atual estiver `PENDING`. Total e saldo usam as mesmas regras da M6.12. Outra família não aparece.
- **Ciclo.** Quando todas as cotas ficam `PAID`, `CycleRules` marca `PAID`. Transição persistida para `OVERDUE` ao abrir a tela fica em M6.22. Este branch não agenda WorkManager.
- **Aviso ao criar.** Cada participante, inclusive o criador, recebe no centro tipo `EXPENSE_ACTIVITY`, audiência = `userId`, texto com título, valor da parte e prazo. `eventKey` `share-charge:<cycleId>:<userId>`. Sem nome de quem criou, "Alguém". Referência `SHARED_EXPENSE`. O toque abre o detalhe.
- **Aviso de pagamento.** Depois do pagamento, o criador recebe `EXPENSE_ACTIVITY` se não for quem pagou. `eventKey` `share-paid:<paymentId>`. Quem pagou não recebe o próprio aviso.
- **Lembrete e prazo encerrado.** Ao abrir o detalhe da família ou da despesa, e ao gravar um pagamento, o repositório confere os ciclos `EACH_PAYS_OWN` ainda não `PAID`. Cota `PENDING` e `now` no intervalo `[dueAt - 1 dia, dueAt]` gera `DEADLINE` de lembrete. Cota `PENDING` e `now > dueAt` gera `DEADLINE` de prazo encerrado. Quem já pagou não recebe. `eventKey` distintos: `share-reminder:<cycleId>:<userId>:<dueAt>` e `share-overdue:<cycleId>:<userId>:<dueAt>`. A mesma chave de novo não duplica. Referência `SHARED_EXPENSE`; o toque abre a despesa. Canal do sistema e WorkManager ficam em M6.23.
- **Sem migration.** O schema não muda. Os avisos novos reutilizam tipos e referência já gravados como texto.
- **Duas contas no mesmo aparelho** compartilham o Room. Sem `SyncTrigger`.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M6.19 — Criar despesa "cada um paga a sua"

- **O que:** grave valor por pessoa, participantes e prazo, e mostre o resumo por membro.
- **Arquivos:** alterar `FamilyExpenseCreateViewModel`, `FamilyExpenseCreateScreen`, `FamilyExpenseSplitViewModel`, `FamilyExpenseSplitScreen`, `SharedExpenseRepository`, `SharedExpenseRepositoryImpl`, `FakeSharedExpenseRepository`, `NavGraph.kt`, `strings.xml`; testes do repositório, da criação e da escolha de participantes.
- **Como:**
  1. O formulário ganha o modo. Em "cada um paga a sua", o rótulo do valor passa a "Valor por pessoa".
  2. `saveExpenseWithCycle` continua validando família, membro ativo, título, valor, data e prazo.
  3. A escolha de participantes grava as cotas com `replaceShares`. Sem `ShareSplit`.
  4. Título vazio, valor inválido, prazo ausente ou nenhum participante mostram a mensagem em português e não gravam.
  5. Depois de salvar as cotas, o detalhe mostra o resumo por membro.
- **Critérios de aceitação:**
  - [ ] A despesa define valor por pessoa e participantes.
  - [ ] O ciclo inicial é criado com prazo.
  - [ ] A tela mostra o resumo por membro.
  - [ ] Valores e prazos inválidos são rejeitados.
- **Verificação:** testes do repositório, de `FamilyExpenseCreateViewModel` e da escolha de participantes. Na tela: criar, escolher participantes, conferir o resumo. Título vazio, valor inválido e prazo inválido.
- **Não fazer:** pagamento (M6.20), notificação (M6.21), divisão automática do outro modo, participante duplicado.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

| Caso | Entrada | Saída |
|---|---|---|
| válida | título, 1500 por pessoa, dois membros, prazo | despesa `EACH_PAYS_OWN` + ciclo + duas cotas de 1500 |
| título vazio | `" "` | "Informe o título da despesa." |
| valor negativo | `-1` | "O valor não pode ser negativo." |
| cota diferente | cota 1400 com valor 1500 | "Cada cota deve ter o valor definido por pessoa." |
| participante repetido | o mesmo membro duas vezes | "Participante repetido na divisão." |
| último participante | tirar o único | "Informe ao menos um participante." |

### M6.20 — Registrar pagamento individual

- **O que:** cada membro registra o próprio pagamento com comprovante opcional; o detalhe mostra o indicador e quem falta.
- **Arquivos:** `recordEachPaysOwnPayment` no repositório; tela de pagamento; detalhe; `PaymentReceiptRepository`; testes do repositório e do detalhe.
- **Como:**
  1. Sem cotas, o pagamento é recusado: "Escolha os participantes antes de registrar o pagamento."
  2. O pagador é o membro da sessão. Confirmar grava o pagamento, marca só a cota dele como `PAID` e atualiza o ciclo com `CycleRules`.
  3. Pagamento de outro membro, membro `LEFT` ou segundo pagamento do mesmo membro são recusados.
  4. Comprovante opcional. Falha na cópia não grava o pagamento. Falha no upload não desfaz o pagamento.
  5. O detalhe calcula "N de M pagaram" a partir das cotas `PAID` e lista quem pagou e quem falta. Cada comprovante abre pela regra da M6.18.
- **Critérios de aceitação:**
  - [ ] Cada membro registra o próprio pagamento com comprovante.
  - [ ] O indicador e a lista refletem o estado real.
  - [ ] Pagamento duplicado é bloqueado.
  - [ ] Erros são tratados.
- **Verificação:** teste do repositório com dois membros, comprovante, duplicata, pagamento alheio e falha no meio. Na tela: cada conta paga a sua parte; o indicador passa de "0 de 2 pagaram" para "1 de 2" e "2 de 2".
- **Não fazer:** notificações (M6.21), pagar pela cota de outro, exigir comprovante.
- **Ponto de verificação:** o teste do pagamento passa antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| próprio | membro A paga a cota de A | pagamento de A; cota A `PAID`; cota B `PENDING`; "1 de 2 pagaram" |
| alheio | membro A tenta pagar a cota de B | "Você só pode registrar o próprio pagamento." |
| duplicata | A paga de novo | "Você já registrou o seu pagamento." |
| todos pagaram | A e B pagaram | ciclo `PAID`; "2 de 2 pagaram" |
| falha no meio | erro depois do insert | nenhuma linha parcial |

### M6.21 — Notificar cobranças, pagamentos e prazos

- **O que:** avise a cobrança ao criar, o criador a cada pagamento, e quem falta no lembrete e no prazo encerrado, sem duplicar.
- **Arquivos:** `NotificationRepository` e implementação; `SharedExpenseRepositoryImpl`; `NotificationNavigation` se a referência ainda não abrir despesa compartilhada; `FamilyManageViewModel` e `FamilyExpenseDetailViewModel` para conferir prazos ao abrir; `docs/AVALIACAO.md`; testes de notificação e do repositório.
- **Como:**
  1. Ao gravar as cotas, cada participante recebe a cobrança. A mesma chave de novo não insere outra linha.
  2. No pagamento, o criador recebe o aviso, salvo se ele mesmo pagou.
  3. `refreshEachPaysOwnDeadlines(now)` percorre ciclos deste modo. Lembrete e prazo encerrado usam chaves diferentes. Quem pagou não entra.
  4. Abrir o detalhe da família ou da despesa chama essa conferência. Sem WorkManager.
- **Critérios de aceitação:**
  - [ ] Quem falta recebe lembrete antes do prazo.
  - [ ] O criador é avisado a cada pagamento.
  - [ ] O prazo encerrado gera aviso.
  - [ ] Não há notificação duplicada.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. Testes com `now` fixo: lembrete dentro da véspera, silêncio fora dela, aviso depois do prazo, segunda chamada sem linha nova, quem pagou sem lembrete. No emulador com duas contas: criar, pagar e conferir o sino; prazo de ontem gera o aviso de encerrado ao reabrir o detalhe.
- **Não fazer:** transições persistidas de ciclo (M6.22), WorkManager (M6.23), selo na aba (M6.24), push.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| cobrança | cotas gravadas | um aviso por participante; repetir não duplica |
| pagamento | B paga; criador é A | A recebe; B não recebe o próprio aviso |
| criador paga | A paga a própria cota | A não recebe aviso de pagamento |
| lembrete | `now` na véspera; B pendente | B recebe `share-reminder:...`; A pago não recebe |
| encerrado | `now > dueAt`; B pendente | B recebe `share-overdue:...`, chave diferente do lembrete |
| de novo | mesma conferência | nenhuma linha nova |

## 5. Fora do escopo

- Recorrência, permissão de registro e lista de membros específicos: `feat/familia/recorrencia`.
- Transição persistida `ABERTA` / `ATRASADA` / `PAGA` ao longo do tempo: `feat/familia/prazos-notificacoes` (M6.22).
- Lembrete local com WorkManager e selo na aba Família: M6.23 e M6.24.
- Sync da família. Outro aparelho só vê a despesa quando esse motor existir.
- Campo de texto "nota" no pagamento. O comprovante continua sendo a foto.

## 6. Pegadinhas

- Não reutilize `ShareSplit` neste modo. Cada cota é o valor por pessoa, não uma fatia do total.
- `replaceShares` já recusa cota diferente do valor por pessoa e participante repetido. A tela não inventa outra regra.
- O detalhe da M6.17 assume um pagamento. Neste modo há um pagamento por membro; a miniatura e o retry de upload percorrem todos.
- `notifyDeadline` aponta para despesa pessoal (`EXPENSE`). Prazo da família usa referência `SHARED_EXPENSE` e outra `eventKey`.
- Não use a mesma `eventKey` para lembrete e prazo encerrado. O índice único ignora a segunda inserção.
- DatePicker do Material devolve meia-noite UTC. Converta para o dia civil, como a revisão já faz.
- `IN ()` vazio não entra. Lista de membros vazia não consulta cota.
- A revisão não observa a sessão: `ArchitectureTest` só libera `/screens/family/`. O formulário da família é que pede conta.
- Não use `fallbackToDestructiveMigration` nem mude a versão do Room.
- Duas contas no mesmo aparelho: saia com **Sair e manter os dados** para o Room continuar compartilhado.

## 7. Commits sugeridos

```text
docs(familia): spec da despesa cada um paga a sua     refs #199 #200 #201
feat(familia): criar despesa cada um paga a sua       refs #199
feat(familia): registrar pagamento individual         refs #200
feat(familia): avisar cobrança, pagamento e prazo     refs #201
docs(avaliacao): casos da despesa cada um paga a sua  refs #199 #200 #201
```

## 8. Para a pessoa revisar

- Formulário: escolher "Cada um paga a sua", valor por pessoa, validação em português, ciclo com prazo.
- Participantes: tirar e recolocar; o último não sai; o resumo mostra o mesmo valor para cada um.
- Duas contas: cada uma registra só a própria parte; o indicador e as listas acompanham; um membro não paga pelo outro.
- Comprovante opcional; falha de upload não apaga o pagamento.
- Sino: cobrança ao criar, aviso ao criador quando o outro paga, lembrete na véspera, aviso depois do prazo, sem linha duplicada ao reabrir.
- O fluxo "um paga por todos" continua igual.
