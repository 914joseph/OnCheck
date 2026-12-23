# Spec — `feat/eventos/etapas`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho M |
| Depende de | `feat/eventos/tela` (já na `main`) |
| Épico | Eventos |
| Issues | M9.6 (#269), M9.7 (#270) |
| Adequado para | ZCode com a pessoa no loop. A criação, a edição, a remoção e a soma só se conferem no emulador. |

## 1. Resultado esperado

No detalhe do evento pessoal, a pessoa cria, edita e remove etapas com nome, valor previsto, prazo e situação. A soma da edição usa o previsto onde a etapa não tem nota e o valor da nota onde tem. A diferença entre previsto e nota aparece, para mais ou para menos. Encerrado e cancelado não aceitam etapa nova.

## 2. Contexto

A seção 2.6 trata a etapa como o plano antes do recibo. `feat/eventos/modelo` já grava etapa, vínculo e totais. `feat/eventos/tela` mostra o detalhe com previsto, arrecadado e gasto, ainda sem etapa na interface. Este branch coloca o CRUD da etapa e a conta previsto versus nota. Ligar a nota na revisão fica em M9.8; aqui a conta já funciona quando o vínculo existe.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/etapas`.
2. `docs/specs/M9/feat-eventos-modelo.md` e `docs/specs/M9/feat-eventos-tela.md`.
3. `domain/model/EventRules.kt`, `domain/repository/EventRepository.kt` e `data/repository/EventRepositoryImpl.kt`.
4. `ui/screens/eventos/EventDetailScreen.kt`, `EventDetailViewModel.kt`, `EventCreateScreen.kt` e `EventDates.kt`.
5. `ui/screens/family/expense/FamilyExpenseCreateViewModel.kt`: valor com `MoneyFormatter.maskAmountInput` e `parseToCents`.
6. `domain/model/MoneyFormatter.kt`.
7. `ui/navigation/NavGraph.kt` e `Routes.kt`.
8. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
9. `docs/AVALIACAO.md`: seção 5.11, AV-104.

**Estado atual:** o detalhe mostra os três números via `getTotals`. `EventRules.totals` soma o previsto das etapas, os aportes e o `amountCents` das despesas ligadas, sem olhar se a etapa tem nota. `saveStage`, `updateStage` e `deleteStage` já existem. `deleteStage` marca exclusão lógica e não mexe no vínculo nem na despesa. Não há tela de etapa. O banco está na versão 14.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, das issues e do código que já está na `main`.

- **Entrada.** No detalhe do evento, lista de etapas e o botão **Adicionar etapa**. Sem aba nova.
- **Visitante e offline.** As telas de etapa não importam `SessionManager`, `AuthRepository` nem `SyncRepository`. Só o Room local.
- **Rotas tipadas.** `EventStageCreateRoute(seriesId)` e `EventStageEditRoute(seriesId, stageId)`.
- **Formulário.** Nome, valor previsto, prazo e, na edição, situação. Criar grava `PLANEJADA`. A situação pode ir a `COM_NOTA` ou `PAGA`. Prazo no `DatePicker` do Material 3, gravado no fim do dia local (`ZoneId.systemDefault()`).
- **Valor.** A entrada passa por `MoneyFormatter.maskAmountInput` e `parseToCents`. Centavos em `Long`. Vírgula decimal aceita. Valor vazio ou inválido: `"Informe o valor previsto da etapa."`. Negativo: `"O valor não pode ser negativo."`. Zero é aceito.
- **Validação.** O ViewModel chama `EventRules.normalizeStageName` e `EventRules.requireNonNegative`. Nome vazio: `"Informe o nome da etapa."`. Nome com 61 caracteres: `"O nome da etapa deve ter no máximo 60 caracteres."`. Prazo ausente: `"Informe o prazo da etapa."`. A tela só mostra a mensagem.
- **Gravação.** Criar chama `saveStage`. Editar chama `updateStage`. Toque duplo não grava duas vezes. Depois de salvar, volta ao detalhe.
- **Remover.** Pede confirmação. `deleteStage` tira a etapa da lista, zera `stageId` dos vínculos dessa etapa e não apaga a despesa. A nota continua na edição.
- **Encerrado e cancelado.** Escondem **Adicionar etapa**, editar e remover. `saveStage`, `updateStage` e `deleteStage` continuam recusando com `"Este evento não aceita nota nova."`.
- **Etapa com nota.** Há nota quando existe vínculo da edição com `stageId` igual ao da etapa e a despesa não está excluída. A situação `COM_NOTA` sozinha não troca o previsto pelo valor da nota.
- **Soma.** `EventRules.editionSum`: etapa sem nota entra pelo `plannedAmountCents`; etapa com nota entra pela soma do `amountCents` das notas ligadas a ela; nota da edição sem etapa entra pelo valor da nota. Sem etapa e sem nota, a soma é zero.
- **Diferença.** Por etapa com nota: `valor da nota − previsto`. Positiva gastou mais; negativa gastou menos. Sem nota, a diferença não aparece. A diferença da edição é a soma das diferenças das etapas com nota. A diferença é informação e não bloqueia gravar.
- **Previsto, arrecadado e gasto.** Continuam vindo de `getTotals`. Previsto segue a soma dos previstos. Gasto segue as notas. Os dois, a soma e a diferença saem da mesma regra pura. Encerrada devolve os três congelados.
- **Detalhe.** Lista cada etapa com nome, prazo, situação, previsto e, se houver nota, o valor da nota e a diferença. Mostra a soma da edição e a diferença. Sem etapa: `"Você ainda não tem uma etapa."`. Vazio não é erro.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. Identificador de código em inglês.
- **Sem migration e sem dependência nova.** O banco continua na versão 14. `deleteStage` passa a limpar o `stageId` do vínculo na mesma transação.
- **Avaliação.** AV-104 cobre adicionar etapa com previsto e prazo. Ligar a despesa continua em M9.8; neste branch a soma com nota é conferida por teste.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M9.6 — Criar, editar e remover etapas

- **O que:** no detalhe do evento, permita criar, editar e remover etapa com nome, valor previsto, prazo e situação.
- **Arquivos:** criar `EventStageFormScreen.kt`, `EventStageFormViewModel.kt` e `EventStageFormViewModelTest.kt`; alterar `EventDetailScreen.kt`, `EventDetailViewModel.kt`, `EventDetailViewModelTest.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml`, `EventRepositoryImpl.kt`, `EventLinkDao.kt`, `FakeEventRepository.kt` e `EventRepositoryImplTest.kt`.
- **Como:**
  1. O detalhe observa as etapas da edição atual e mostra a lista. **Adicionar etapa** abre `EventStageCreateRoute`. O toque na etapa abre `EventStageEditRoute` enquanto a edição aceita mudança.
  2. `EventStageFormViewModel` guarda nome, valor, prazo e situação. `save()` valida, converte o valor com `MoneyFormatter` e chama `saveStage` ou `updateStage`.
  3. Remover confirma e chama `deleteStage`. O repositório, em `withTransaction`, marca a etapa excluída e zera `stageId` dos vínculos. A despesa permanece.
  4. Encerrado e cancelado não mostram as ações de etapa.
  5. Textos em `strings.xml`. Sem regra de nome, valor ou situação no composable.
- **Critérios de aceitação:**
  - [ ] Dá para criar, editar e remover etapa com nome, valor previsto e prazo.
  - [ ] A situação começa em planejada e pode ir a com nota ou paga.
  - [ ] Valor previsto aceita vírgula decimal e é guardado em centavos.
  - [ ] Remover a etapa não apaga a despesa que estava ligada a ela.
  - [ ] Edição encerrada ou cancelada não aceita etapa nova nem nota nova.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.eventos.EventStageFormViewModelTest"`. No emulador: abrir o detalhe; adicionar etapa com `50,00` e um prazo; editar o nome; mudar a situação para paga; remover outra etapa; encerrar um evento e conferir que **Adicionar etapa** some.
- **Não fazer:** ligar a nota (M9.8); a soma com a diferença (M9.7); lembrete do prazo (M9.13); `Double` no valor.
- **Ponto de verificação:** o teste do `EventStageFormViewModel` passa antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| nome vazio | `"   "` | `"Informe o nome da etapa."`; nada gravado |
| nome longo | 61 caracteres | `"O nome da etapa deve ter no máximo 60 caracteres."` |
| valor vazio | `""` | `"Informe o valor previsto da etapa."` |
| vírgula | `"50,00"` | `plannedAmountCents = 5000` |
| prazo ausente | data nula | `"Informe o prazo da etapa."` |
| criar | nome `Buffet`, `50,00`, prazo | etapa `PLANEJADA`, 5000 centavos |
| editar situação | `PAGA` | situação `PAGA` |
| toque duplo | `save` em andamento | uma chamada a `saveStage` |
| remover | confirma | etapa some; despesa ligada permanece |
| encerrado | edição `ENCERRADO` | `saveStage` lança `"Este evento não aceita nota nova."` |
| falha | repositório lança | mensagem em português |

### M9.7 — Somar previsto e valor da nota

- **O que:** calcule a soma da edição com previsto ou valor da nota e mostre a diferença no detalhe.
- **Arquivos:** alterar `Event.kt`, `EventRules.kt`, `EventRulesTest.kt`, `EventRepository.kt`, `EventRepositoryImpl.kt`, `FakeEventRepository.kt`, `EventDetailViewModel.kt`, `EventDetailViewModelTest.kt`, `EventDetailScreen.kt`, `strings.xml` e `docs/AVALIACAO.md`.
- **Como:**
  1. `EventRules.editionSum`, `stageNoteCents` e `stageDifferenceCents` ficam em `EventRules`, sem Android.
  2. `getTotals` continua devolvendo previsto, arrecadado e gasto. O detalhe chama a regra pura com etapas, vínculos e despesas ligadas.
  3. `EventRepository` expõe as despesas ligadas da edição, sem a tela falar com o DAO.
  4. O detalhe mostra a soma, a diferença da edição e, em cada etapa com nota, o valor da nota e a diferença.
  5. Atualize AV-104 com o caminho do detalhe e a etapa. O vínculo da nota permanece para M9.8.
- **Critérios de aceitação:**
  - [ ] Etapa sem nota entra na soma pelo valor previsto.
  - [ ] Etapa com nota entra pelo valor da nota.
  - [ ] A diferença entre previsto e nota aparece, para mais ou para menos.
  - [ ] Previsto, arrecadado e gasto do detalhe usam essa conta.
  - [ ] Há teste que falha se a soma usar sempre o previsto.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: detalhe sem etapa com soma R$ 0,00; etapa de R$ 50,00 sem nota com soma R$ 50,00 e previsto R$ 50,00. A troca pelo valor da nota fica no teste, porque ligar a nota é M9.8.
- **Não fazer:** o vínculo na revisão ou no detalhe da despesa (M9.8); bloquear gravação pela diferença; conta dentro do composable.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| sem etapa | nenhuma etapa, nenhum vínculo | soma `0`; diferença `0` |
| sem nota | etapas 100 e 50 | soma `150`; diferença `0` |
| com nota | etapa 100 com nota 70; etapa 50 sem nota | soma `120`; diferença da primeira `-30` |
| nota maior | etapa 100 com nota 130 | diferença `+30` |
| sempre o previsto | mesma entrada com nota 70 | soma `120`, nunca `150` |
| nota sem etapa | vínculo da edição sem `stageId`, despesa 40, etapa 50 sem nota | soma `90` |
| detalhe | etapa 5000 sem nota | previsto `5000`, soma `5000`, gasto `0` |
| diferença não bloqueia | nota acima do previsto | `saveStage` e `linkExpense` continuam gravando |

## 5. Fora do escopo

- Ligar a nota na revisão e no detalhe da despesa: `feat/eventos/vincular-despesa`.
- Teto, meta e aporte: `feat/eventos/tetos-e-metas`.
- Abrir a próxima edição: `feat/eventos/recorrencia`.
- Lembrete do prazo: `feat/eventos/lembretes`.
- Evento da família e `sharedExpenseId`.
- Editar nome ou datas do evento.
- Apagar o evento.

## 6. Pegadinhas

- Usar `Double` no valor previsto. A conversão passa por `MoneyFormatter`.
- Tratar situação `COM_NOTA` como se houvesse recibo. Sem vínculo, a soma usa o previsto.
- Somar sempre o previsto. O teste de M9.7 falha nesse caso.
- Deixar a conta da soma ou da diferença no composable.
- Apagar a despesa ao remover a etapa.
- Recusar gravar porque a nota passou do previsto. A diferença só informa.
- Pedir login. O `ArchitectureTest` falha.
- Gravar o `DatePicker` em UTC e mostrar o dia anterior no fuso do Brasil.
- Literal de tela fora de `strings.xml`.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec das etapas do evento           refs #269 #270
feat(eventos): criar, editar e remover etapas      refs #269
feat(eventos): soma previsto e valor da nota       refs #270
docs(avaliacao): caso da etapa do evento           refs #269 #270
```

## 8. Para a pessoa revisar

- Detalhe → **Adicionar etapa**: nome, `50,00` e prazo gravam. A etapa aparece como Planejada. Editar troca nome, valor, prazo e situação. Remover pede confirmação e tira só a etapa.
- Encerrar o evento esconde as ações de etapa.
- Sem nota, a soma acompanha o previsto. Com nota no teste, a soma usa o valor da nota e a diferença aparece para mais ou para menos.
- Onde um erro passaria despercebido: valor com ponto em vez de vírgula; data um dia antes por fuso; remover etapa apagando a despesa; soma que ignora a nota; diferença bloqueando o salvar.
