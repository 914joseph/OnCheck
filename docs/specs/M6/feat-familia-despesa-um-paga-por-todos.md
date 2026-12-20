# Spec — `feat/familia/despesa-um-paga-por-todos`

| | |
|---|---|
| Fase | M6 · Prioridade P1 · Tamanho G |
| Depende de | `feat/familia/tela-familia` (já na `main`) |
| Épico | Família |
| Issues | M6.14 (#194), M6.15 (#195), M6.16 (#196), M6.17 (#197) |
| Adequado para | ZCode com a pessoa no loop. O fluxo junta revisão da nota, divisão em centavos, pagamento e notificação no mesmo aparelho. |

## 1. Resultado esperado

Um membro ativo cria a despesa "um paga por todos" (título, valor, data e prazo), inclusive pelo botão "Dividir com a família" na revisão da nota. Escolhe participantes e divide igual, por valores ou por percentual, com o ajuste de centavos visível. Registra quem pagou, com comprovante opcional, e as cotas nascem na mesma transação. O detalhe mostra as cotas; os demais recebem no centro "Fulano registrou X, sua parte é R$ Y", e o toque abre essa despesa.

## 2. Contexto

O modelo, as regras de `ShareSplit` e o detalhe da família já existem. A lista de despesas ativas ainda não abre formulário. A revisão só grava despesa pessoal. O centro já filtra por audiência. Recorrência mensal, bucket do comprovante e "cada um paga a sua" ficam nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: bloco `feat/familia/despesa-um-paga-por-todos` e a seção 2.3.
2. `docs/specs/M6/feat-familia-modelo-de-dados.md`: ciclo, cota, pagamento e `ShareSplit`.
3. `docs/specs/M6/feat-familia-tela-familia.md`: despesas ativas e saldo no detalhe.
4. `domain/model/ShareSplit.kt`, `CycleRules.kt`, `FamilyRules.kt` e `domain/repository/SharedExpenseRepository.kt`.
5. `data/repository/SharedExpenseRepositoryImpl.kt`: `saveExpense`, `saveCycle`, `replaceShares` e `savePayment`.
6. `ui/screens/review/ReviewExpenseScreen.kt` e `ui/screens/family/FamilyManageScreen.kt`.
7. `domain/repository/NotificationRepository.kt` e `domain/model/AppNotification.kt`.

**Estado atual:** dá para gravar despesa, ciclo, cota e pagamento no Room, mas nenhuma tela cria despesa compartilhada. `replaceShares` exige que a soma feche o total. O detalhe da família lista título, valor e status, sem toque. A revisão não tem "Dividir com a família". O schema local está na versão 11.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Só despesa única neste branch.** `recurrence = ONCE`, `dueDay` nulo, `registrationMode = ONE_PAYS_FOR_ALL`, `recordingPermission = ALL_MEMBERS`. Recorrência e permissão de registro ficam em `feat/familia/recorrencia`.
- **Data e prazo.** A data da despesa vira a competência do ciclo (`competenceYear` / `competenceMonth`). O prazo é o fim desse dia no fuso do aparelho (`dueAt`). Sem ciclo, a despesa não é gravada. Os dois writes entram na mesma `withTransaction`.
- **Quem cria.** Membro `ACTIVE` da família. `createdBy` é o `userId` da sessão. Visitante vê que a Família exige conta.
- **Revisão.** "Dividir com a família" abre o formulário com o estabelecimento, o total e a data já preenchidos. Não grava a despesa pessoal. Voltar da revisão não cria segunda despesa.
- **Família de destino.** No detalhe, a família já está escolhida. Na revisão, se houver mais de uma, a pessoa escolhe. Sem família, a tela pede para criar uma.
- **Divisão.** Depois de criar, abre a divisão. Participantes padrão: todos os `ACTIVE`, na ordem Dono, Admin, Membro, e o id do membro. Dá para incluir e tirar. Os três modos usam `ShareSplit`. Centavos da divisão igual vão para os primeiros. Percentual em basis points; a tela aceita vírgula. A soma das cotas é o total. `splitMethod` fica na despesa. As cotas nascem `PENDING`.
- **Ajuste de centavos.** Na divisão igual, o texto diz quem ficou com o centavo a mais. Sem resto, o texto diz que a divisão fechou sem ajuste.
- **Pagamento.** Um pagamento por ciclo neste modo. Valor = total da despesa. Quem pagou precisa estar entre os participantes. A cota de quem pagou passa a `PAID`; as demais continuam `PENDING`. Sem isso, `replaceShares` não fecha o total e o saldo "a receber" da M6.12 deixa de funcionar. A issue pede para não gerar cota pendente para quem pagou. Confirmar o pagamento é obrigatório. Falha desfaz pagamento, cotas, status do ciclo e notificação.
- **Comprovante.** Opcional, copiado para `filesDir/payments/<paymentId>.jpg`. Sem upload: o bucket é M6.18. Se a cópia falhar, o pagamento não é gravado.
- **Detalhe.** Toque na despesa da família abre título, valor, data, prazo, status, quem pagou e cada cota com valor e situação. Outra família não aparece. Total e saldo usam as mesmas regras da M6.12.
- **Notificação.** Depois do pagamento, cada participante com cota `PENDING` recebe, no centro, tipo `EXPENSE_ACTIVITY`, audiência = `userId` desse membro. Quem pagou não recebe. Sem nome, "Alguém". O texto traz título, valor da parte e o prazo. Referência nova `SHARED_EXPENSE` com o id da despesa compartilhada; o toque abre o detalhe dela. Sem `SyncTrigger`. Duas contas no mesmo aparelho, saindo sem apagar os dados, compartilham o Room.
- **Sem migration.** O schema não muda. `SHARED_EXPENSE` é só um valor novo no enum já gravado como texto.

## 4. Tarefas

### M6.14 — Criar despesa "um paga por todos"

- **O que:** grave título, valor, data e prazo com o ciclo inicial, pelo detalhe da família e pela revisão.
- **Arquivos:** criar `ui/screens/family/expense/`; alterar `SharedExpenseRepository`, `SharedExpenseRepositoryImpl`, `FakeSharedExpenseRepository`, `FamilyManageScreen`, `FamilyManageViewModel`, `ReviewExpenseScreen`, `NavGraph.kt`, `Routes.kt`, `strings.xml`; testes do repositório e do formulário.
- **Como:**
  1. `saveExpenseWithCycle` valida família, membro ativo, título, valor, data e prazo, e grava os dois.
  2. O detalhe ganha "Nova despesa". A revisão ganha "Dividir com a família".
  3. Título vazio, valor inválido ou prazo ausente mostram a mensagem em português e não gravam.
  4. Depois de salvar, a despesa aparece em Despesas ativas e a divisão abre.
- **Critérios de aceitação:**
  - [ ] A despesa é criada com os campos e o ciclo inicial.
  - [ ] O botão na revisão abre o fluxo com o total extraído.
  - [ ] A despesa aparece no detalhe da família.
  - [ ] Erros de validação são claros.
- **Verificação:** testes do repositório e de `FamilyExpenseCreateViewModel`. Na tela: criar manualmente; na revisão, o botão leva o total.
- **Não fazer:** divisão (M6.15), pagamento, notificação, despesa mensal.
- **Ponto de verificação:** esses testes passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| válida | título, 1000, data, prazo | despesa + ciclo da competência |
| título vazio | `" "` | "Informe o título da despesa." |
| valor negativo | `-1` | "O valor não pode ser negativo." |
| sem ciclo | falha no meio | nenhuma das duas linhas |

### M6.15 — Dividir a despesa entre participantes

- **O que:** permita divisão igual, por valores ou por percentual, com escolha dos participantes e o ajuste de centavos explícito.
- **Arquivos:** tela e ViewModel da divisão; `updateExpense` para `splitMethod`; `replaceShares`; testes de `ShareSplit` já existentes e da divisão.
- **Como:**
  1. Os três modos calculam com `ShareSplit` e gravam as cotas `PENDING`.
  2. Tirar o último participante é recusado. Soma ou percentual que não fecha mostra a mensagem da regra.
  3. Sem `Double`. A tela só formata com `MoneyFormatter`.
- **Critérios de aceitação:**
  - [ ] Os três modos geram cotas que somam o total.
  - [ ] O ajuste de centavos fica explícito.
  - [ ] Participantes podem ser escolhidos e removidos.
  - [ ] A regra é testada com casos de arredondamento.
- **Verificação:** `ShareSplitTest` e o teste da divisão. Na tela: os três modos com 100 centavos e três pessoas, quando houver três membros; com um membro, 100 fica com essa pessoa.
- **Não fazer:** pagamento (M6.16).
- **Ponto de verificação:** os testes da divisão passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| igual | 100, três ids | 34, 33, 33 e texto do centavo |
| valores | 40 e 60 | as mesmas cotas |
| valores | 40 e 50 | "A soma das cotas deve ser igual ao total." |
| percentual | 3334 / 3333 / 3333 | 34, 33, 33 |
| percentual | soma ≠ 100% | "O percentual deve fechar 100%." |

### M6.16 — Registrar o pagamento e gerar as cotas

- **O que:** registre quem pagou e o comprovante opcional, e feche as cotas na mesma transação.
- **Arquivos:** `recordOnePaysForAllPayment` no repositório; `PaymentDao`; tela de pagamento; `PaymentReceiptStore`; testes do repositório.
- **Como:**
  1. Sem divisão, o pagamento é recusado: "Divida a despesa antes de registrar o pagamento."
  2. Confirmar grava o pagamento, marca a cota de quem pagou como `PAID` e atualiza o ciclo com `CycleRules`.
  3. Segundo pagamento no mesmo ciclo: "Este ciclo já tem um pagamento."
  4. Comprovante opcional. Falha na cópia não grava o pagamento.
- **Critérios de aceitação:**
  - [ ] O pagamento registra pagador, valor e data.
  - [ ] As cotas dos demais são criadas com o status correto.
  - [ ] O comprovante opcional é anexado.
  - [ ] Falha não deixa pagamento parcial.
- **Verificação:** teste do repositório com e sem comprovante, e com falha no meio. Na tela: registrar com e sem foto, cancelar a confirmação.
- **Não fazer:** detalhe e notificação (M6.17), upload.
- **Ponto de verificação:** o teste do pagamento passa antes de seguir.

### M6.17 — Mostrar as cotas e notificar os membros

- **O que:** no detalhe, liste cotas, status e quem pagou; avise os demais e abra a despesa pelo toque.
- **Arquivos:** detalhe da despesa; `NotificationRepository`; `NotificationNavigation`; `NavGraph`; `NotificationsScreen`; `docs/AVALIACAO.md`.
- **Como:**
  1. O detalhe observa só aquela despesa.
  2. A notificação nasce na mesma transação do pagamento. `eventKey` `share-due:<paymentId>:<userId>`.
  3. Toque abre `FamilyExpenseDetailRoute`.
- **Critérios de aceitação:**
  - [ ] O detalhe lista cotas, status e quem pagou.
  - [ ] Os demais recebem notificação com valor e prazo.
  - [ ] O total e o saldo são consistentes.
  - [ ] A notificação abre a despesa.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: criar, dividir, pagar; com segunda conta, conferir a notificação. Sem segunda conta, o teste do repositório cobre o aviso e o emulador cobre o detalhe.
- **Não fazer:** comprovante na nuvem (M6.18), push, lembrete de prazo.
- **Ponto de verificação:** os três comandos passam.

## 5. Fora do escopo

- Upload do comprovante: `feat/familia/comprovantes-nuvem`.
- Cada um paga a sua: `feat/familia/despesa-cada-um-registra`.
- Recorrência, permissão de registro e lista de membros específicos: `feat/familia/recorrencia`.
- Lembrete local de prazo e selo na aba: `feat/familia/prazos-notificacoes`.
- Sync da família. Outro aparelho só vê a despesa quando esse motor existir.

## 6. Pegadinhas

- Gravar a despesa sem o ciclo deixa a lista da família sem status. Os dois writes vão juntos.
- Voltar da revisão e tocar de novo em "Dividir com a família" não pode gravar a despesa pessoal nem duplicar a compartilhada: a compartilhada só nasce no Salvar do formulário.
- `replaceShares` exige soma igual ao total. Por isso a cota de quem pagou existe e fica `PAID`.
- `IN ()` vazio não entra. Lista de membros vazia não consulta cota.
- A revisão não observa a sessão: `ArchitectureTest` só libera `/screens/family/`. O formulário da família é que pede conta.
- Não use `Double` no percentual. A tela converte o texto para basis points e chama `ShareSplit`.
- DatePicker do Material devolve meia-noite UTC. Converta para o dia civil, como a revisão já faz.
- Não use `fallbackToDestructiveMigration` nem mude a versão do Room.

## 7. Commits sugeridos

```text
docs(familia): spec da despesa um paga por todos     refs #194 #195 #196 #197
feat(familia): criar despesa um paga por todos       refs #194
feat(familia): dividir despesa entre participantes   refs #195
feat(familia): registrar pagamento e gerar cotas     refs #196
feat(familia): detalhe das cotas e aviso aos membros refs #197
```

## 8. Para a pessoa revisar

- Detalhe da família: "Nova despesa", título, valor, data, prazo, validação em português, despesa na lista.
- Revisão: "Dividir com a família" leva o total; voltar não grava despesa pessoal.
- Divisão igual com resto de centavo, por valores e por percentual; tirar e recolocar participante.
- Pagamento com confirmação, com e sem comprovante; cancelar não grava.
- Detalhe: cotas, quem pagou, saldo da família. Segunda conta no mesmo aparelho: notificação e toque abrem a despesa. Quem pagou não recebe o aviso.
