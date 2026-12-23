# Spec — `feat/eventos/tetos-e-metas`

| | |
|---|---|
| Fase | M9 · Prioridade P1 · Tamanho M |
| Depende de | `feat/eventos/vincular-despesa` (já na `main`) |
| Épico | Eventos |
| Issues | M9.10 (#273), M9.11 (#274) |
| Adequado para | ZCode com a pessoa no loop. O teto, o aviso e o aporte só se conferem no emulador. |

## 1. Resultado esperado

No detalhe do evento pessoal, a pessoa define ou remove teto e meta, inclusive os dois juntos, e teto de uma categoria. Passar do teto avisa em português, mostra quanto passou e salva a despesa. Um aporte com foto ou valor sobe o arrecadado e a meta, e não entra no total do mês nem na lista de despesas.

## 2. Contexto

A seção 2.6 trata teto como quanto se pretende gastar e meta como quanto se pretende arrecadar. `feat/eventos/modelo` já grava `event_limits` e `event_contributions`. `EventRules.ceilingOverage` devolve quanto passou; `canSaveDespiteCeiling` é verdadeiro; `linkExpense` grava mesmo com teto estourado. `feat/eventos/vincular-despesa` liga a nota na revisão e no detalhe. Este branch coloca o limite na tela, o aviso e o aporte. Lembrete de estouro, limite mensal da Home e evento da família ficam nos branches seguintes.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.6 e o bloco `feat/eventos/tetos-e-metas`.
2. `docs/specs/M9/feat-eventos-modelo.md`, `docs/specs/M9/feat-eventos-tela.md`, `docs/specs/M9/feat-eventos-etapas.md` e `docs/specs/M9/feat-eventos-vincular-despesa.md`.
3. `domain/model/Event.kt`, `domain/model/EventRules.kt`, `domain/repository/EventRepository.kt` e `data/repository/EventRepositoryImpl.kt`: `saveLimit`, `updateLimit`, `deleteLimit`, `saveContribution`, `ceilingOverage`.
4. `data/local/EventLimitDao.kt` e `data/local/EventLimitEntity.kt`: índice único `(editionId, kind, categoryId)` e exclusão lógica.
5. `ui/screens/eventos/EventDetailScreen.kt`, `EventDetailViewModel.kt`, `EventStageFormScreen.kt` e `EventStageFormViewModel.kt`.
6. `ui/screens/review/ReviewExpenseScreen.kt` e `ReviewExpenseViewModel.kt`.
7. `ui/screens/scanner/ScannerScreen.kt` e `ui/screens/family/FamilyFormScreen.kt`: câmera, galeria e `PickVisualMedia`.
8. `data/local/ReceiptPhotoStore.kt`: a foto do recibo fica em `filesDir/receipts/`.
9. `domain/model/MoneyFormatter.kt` e `domain/repository/ExpenseRepository.kt` (`observeCategories`).
10. `ui/navigation/NavGraph.kt` e `Routes.kt`.
11. `app/src/test/java/com/oncheck/app/ArchitectureTest.kt`.
12. `docs/AVALIACAO.md`: seção 5.11, AV-106.

**Estado atual:** o banco está na versão 14. O detalhe mostra previsto, arrecadado, gasto, soma e etapas, sem teto, meta nem aporte. `saveLimit` recusa o segundo limite do mesmo tipo; `deleteLimit` marca exclusão lógica. `saveContribution` grava valor e `photoPath` opcional. A revisão inclui a nota no evento e não olha teto. `ReceiptPhotoStore` só grava foto de despesa. O total do mês soma despesa pela data dela e ignora aporte. Não há tela de limite nem de aporte.

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, das issues e do código que já está na `main`.

- **Onde.** Teto, meta, teto de categoria e a lista de aportes ficam no detalhe do evento. Sem aba nova.
- **Visitante e offline.** As telas novas não importam `SessionManager`, `AuthRepository` nem `SyncRepository`. Só o Room local.
- **Rotas tipadas.** `EventLimitsRoute(seriesId)`, `EventCategoryLimitRoute(seriesId)` e `EventContributionRoute(seriesId)`.
- **Opcionais e juntos.** Teto e meta do evento inteiro são independentes. Os dois podem existir ao mesmo tempo. Teto de categoria convive com o teto geral. Meta por categoria fica de fora: a issue pede teto de categoria.
- **Vazio não é zero.** Campo vazio significa sem limite. Se o limite existia, salvar vazio chama `deleteLimit`. `"0,00"` é teto ou meta de verdade e grava `0`.
- **Valor.** A entrada passa por `MoneyFormatter.maskAmountInput` e `parseToCents`. Centavos em `Long`. Vírgula decimal aceita. Valor inválido: `"Informe o valor do limite."` no limite e `"Informe o valor do aporte."` no aporte. Negativo: `"O valor não pode ser negativo."`.
- **Gravação do limite.** Sem linha: `saveLimit`. Com linha: `updateLimit`. Remover: `deleteLimit`, com confirmação. Toque duplo não grava duas vezes. Encerrado e cancelado escondem definir, alterar e remover; o repositório continua recusando com `"Este evento não aceita nota nova."`.
- **Recriar depois de remover.** `deleteLimit` continua lógico. O índice único impede inserir de novo o mesmo `(editionId, kind, categoryId)`, inclusive com `categoryId` preenchido. `saveLimit`, se achar linha excluída com essa chave, reativa a linha e grava o valor novo, sem inserir outra.
- **Gasto do teto.** Teto do evento compara com o gasto da edição (soma das notas ligadas). Teto de categoria compara com a soma das notas ligadas cuja `category.id` é a daquele teto. Meta não gera aviso de estouro.
- **Aviso.** Sem teto, não há aviso. Com estouro, a mensagem é em português e mostra quanto passou, formatado por `MoneyFormatter`. Teto do evento: `"O teto do evento foi ultrapassado em %1$s."`. Teto de categoria: `"O teto de %1$s foi ultrapassado em %2$s."`, com o nome da categoria. Os dois avisos podem aparecer juntos.
- **Onde avisar.** Na revisão, assim que um evento está escolhido e o valor da nota faria o gasto passar do teto (gasto atual + valor da nota). No detalhe do evento, quando o gasto já passou. A despesa é salva mesmo assim. `linkExpense` não passa a recusar.
- **Aporte.** **Registrar aporte** abre o formulário com valor e foto opcional. Foto pela câmera ou pela galeria, no mesmo cuidado de permissão e leitura de imagem do scanner. A foto não passa pela revisão da despesa e não chama `saveExpense`. Sem foto, o valor basta. Sem valor, recusa.
- **Foto do aporte.** Cópia para `filesDir/contributions/<contributionId>.jpg`, fora de `receipts/`. Falha ao guardar a foto não apaga o aporte já gravado; a tela mostra `"Não foi possível guardar a foto do aporte."`.
- **Aporte não é despesa.** Não aparece na lista de despesas nem no total do mês. Entra em arrecadado. Encerrado e cancelado não aceitam aporte novo.
- **Detalhe.** Mostra teto e meta quando existem; sem limite, `"Sem teto."` e `"Sem meta."`. Lista cada teto de categoria. Lista cada aporte com o valor e, se houver, a foto. Sem aporte: `"Você ainda não tem um aporte."`. Vazio não é erro.
- **Texto.** Tudo o que a pessoa lê vem de `strings.xml`. Identificador de código em inglês.
- **Sem migration e sem dependência nova.** O banco continua na versão 14.
- **Avaliação.** AV-106 cobre definir teto e meta, estourar o teto, salvar a despesa, registrar aporte e conferir o total do mês.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M9.10 — Definir teto e meta do evento

- **O que:** no detalhe do evento, permita definir, alterar e remover teto e meta do evento, inclusive os dois juntos, e teto de uma categoria.
- **Arquivos:** criar `EventLimitsScreen.kt`, `EventLimitsViewModel.kt`, `EventLimitsViewModelTest.kt`, `EventCategoryLimitScreen.kt`, `EventCategoryLimitViewModel.kt` e `EventCategoryLimitViewModelTest.kt`; alterar `EventDetailScreen.kt`, `EventDetailViewModel.kt`, `EventDetailViewModelTest.kt`, `EventRepository.kt`, `EventRepositoryImpl.kt`, `EventLimitDao.kt`, `FakeEventRepository.kt`, `EventRepositoryImplTest.kt`, `NavGraph.kt`, `Routes.kt` e `strings.xml`.
- **Como:**
  1. O detalhe observa `observeLimits` e mostra teto, meta e tetos de categoria. **Definir limites** abre `EventLimitsRoute`. **Adicionar teto de categoria** abre `EventCategoryLimitRoute`. Encerrado e cancelado escondem as ações e continuam mostrando os valores.
  2. `EventLimitsViewModel` carrega o teto e a meta atuais. Campo vazio remove o limite que existia. Campo preenchido cria ou atualiza. Os dois campos podem ser salvos juntos.
  3. `EventCategoryLimitViewModel` lista as categorias de `observeCategories`, grava `TETO` com `categoryId` e recusa categoria já limitada com `"Já existe um limite deste tipo neste evento."`. Remover no detalhe chama `deleteLimit`.
  4. `saveLimit` reativa limite excluído da mesma chave. `EventLimitDao` ganha a busca que inclui `deletedAt`.
  5. Textos em `strings.xml`. Sem regra de valor no composable.
- **Critérios de aceitação:**
  - [ ] Teto e meta são opcionais. Os dois podem estar ligados ao mesmo tempo.
  - [ ] Dá para definir teto de uma categoria dentro do evento, além do teto geral.
  - [ ] Valor vazio significa "sem limite", não zero.
  - [ ] Valor aceita vírgula decimal e é guardado em centavos.
  - [ ] Dá para remover o limite sem apagar o evento.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.ui.screens.eventos.EventLimitsViewModelTest"`. No emulador: detalhe sem limite; definir teto `100,00` e meta `50,00`; conferir os dois no detalhe; adicionar teto de Alimentação `30,00`; limpar o teto e salvar; conferir `"Sem teto."` e que o evento continua; gravar teto `0,00` e conferir que não virou "sem teto".
- **Não fazer:** aviso de estouro e aporte (M9.11); meta por categoria; limite mensal da Home (M9.14); `Double` no valor.
- **Ponto de verificação:** o teste do `EventLimitsViewModel` passa antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| vazio | teto `""`, meta `""` | nenhum limite gravado |
| juntos | teto `"100,00"`, meta `"50,00"` | `TETO` 10000 e `META` 5000, `categoryId` nulo |
| vírgula | `"80,50"` | `8050` |
| zero | teto `"0,00"` | `amountCents = 0`, limite existe |
| limpar | teto existente, campo `""` | `deleteLimit`; evento permanece |
| categoria | Alimentação `"30,00"` | `TETO` com `categoryId = ALIMENTACAO` |
| duplicata | segundo teto de Alimentação | `"Já existe um limite deste tipo neste evento."` |
| recriar | remove teto de Alimentação e grava de novo | um limite ativo; sem falha de índice |
| inválido | `"abc"` | `"Informe o valor do limite."` |
| toque duplo | `save` em andamento | uma gravação |
| encerrado | edição `ENCERRADO` | ações ocultas; `saveLimit` lança `"Este evento não aceita nota nova."` |
| falha | repositório lança | mensagem em português |

### M9.11 — Avisar teto estourado e registrar aporte

- **O que:** avise quando a nota passa do teto do evento ou da categoria, salve a despesa mesmo assim e permita registrar aporte com foto ou valor.
- **Arquivos:** alterar `Event.kt`, `EventRules.kt`, `EventRulesTest.kt`, `EventDetailViewModel.kt`, `EventDetailViewModelTest.kt`, `EventDetailScreen.kt`, `ReviewExpenseViewModel.kt`, `ReviewExpenseViewModelTest.kt`, `ReviewExpenseScreen.kt`, `FakeEventRepository.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml` e `docs/AVALIACAO.md`; criar `EventContributionScreen.kt`, `EventContributionViewModel.kt`, `EventContributionViewModelTest.kt` e `ContributionPhotoStore.kt`.
- **Como:**
  1. `EventRules.ceilingWarnings` recebe limites, despesas ligadas e, na revisão, a nota ainda não gravada. Sem teto, lista vazia. Estouro devolve quanto passou. Sem Android.
  2. A revisão observa limites e despesas da edição escolhida e mostra os avisos. Confirmar salva a despesa e o vínculo como hoje.
  3. O detalhe mostra os avisos do gasto já ligado. **Registrar aporte** abre `EventContributionRoute`. O formulário pede o valor e aceita foto da câmera ou da galeria. Salvar chama `saveContribution`. A foto vai para `ContributionPhotoStore`.
  4. O detalhe lista os aportes. Arrecadado sobe. Aporte não entra em `observeExpenses` nem no total da Home.
  5. Atualize AV-106 com o caminho do detalhe, da revisão e do aporte.
- **Critérios de aceitação:**
  - [ ] Passar do teto do evento, ou do teto da categoria, avisa em português e mostra quanto passou.
  - [ ] A despesa é salva mesmo assim.
  - [ ] Aporte com foto ou valor conta em arrecadado e na meta.
  - [ ] Aporte não aparece no total do mês nem na lista de despesas.
  - [ ] Sem teto, não há aviso.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: evento sem teto, revisar nota e conferir que não há aviso; definir teto abaixo da nota; na revisão, incluir no evento e ver o aviso com o valor que passou; confirmar e conferir que a despesa está na lista e no total do mês; abrir o detalhe e ver o mesmo aviso; registrar aporte `20,00` sem foto e outro com foto da galeria; conferir arrecadado; conferir o total do mês antes e depois do aporte.
- **Não fazer:** bloquear o salvar; gravar aporte como despesa; aviso no canal Prazos (M9.13); limite mensal da Home (M9.14); extração por IA obrigatória no aporte.
- **Ponto de verificação:** os três comandos passam.

| Caso | Entrada | Saída |
|---|---|---|
| sem teto | gasto 150, nenhum `TETO` | nenhum aviso |
| abaixo | gasto 80, teto 100 | nenhum aviso |
| evento | gasto 150, teto 100 | passou `50` |
| igual | gasto 100, teto 100 | nenhum aviso |
| zero | gasto 1, teto 0 | passou `1` |
| categoria | Alimentação 40, teto 30; Transporte 10, teto 30 | só Alimentação passou `10` |
| revisão | gasto 80, nota 50, teto 100 | passou `30`; salvar grava |
| os dois | teto geral e de categoria estourados | os dois avisos |
| salvar | estouro na revisão | despesa na lista; vínculo gravado |
| aporte valor | `20,00`, sem foto | arrecadado +2000; `photoPath` nulo |
| aporte foto | `20,00` e foto | arrecadado +2000; foto em `contributions/` |
| aporte vazio | valor `""` | `"Informe o valor do aporte."`; nada gravado |
| mês | aporte 2000, despesas 150 | total do mês `150`; aporte fora da lista |
| meta | meta 5000, aportes 2000 | arrecadado `2000`; meta continua `5000` |
| encerrado | edição `ENCERRADO` | `saveContribution` lança `"Este evento não aceita nota nova."` |

## 5. Fora do escopo

- Lembrete da etapa e aviso único de estouro no canal Prazos: `feat/eventos/lembretes`.
- Limite mensal por categoria na Home: `feat/eventos/orcamento-mensal`.
- Abrir a próxima edição: `feat/eventos/recorrencia`.
- Evento da família, foto compartilhada e sync do aporte.
- Meta por categoria.
- Editar ou apagar aporte depois de gravado.
- Apagar o evento na tela.
- Tornar a leitura por IA obrigatória no aporte.

## 6. Pegadinhas

- Tratar campo vazio como zero. Zero é limite de verdade; vazio remove o limite.
- Usar `Double` no valor. A conversão passa por `MoneyFormatter`.
- Recusar `linkExpense` ou o salvar da revisão porque o teto estourou. `canSaveDespiteCeiling` já é verdadeiro.
- Gravar o aporte com `saveExpense` para aparecer em alguma lista.
- Mandar a foto do aporte para `ReviewRoute`. O destino é `event_contributions`.
- Recriar teto de categoria depois de `deleteLimit` e bater no índice único. `saveLimit` reativa a linha excluída.
- Somar aporte no total do mês. `DashboardCalculator` e `monthTotalCents` já ignoram aporte; a tela nova não pode gravar despesa.
- Avisar estouro de meta. Meta compara arrecadado; o aviso desta issue é só de teto.
- Pedir login. O `ArchitectureTest` falha.
- Literal de tela fora de `strings.xml`.
- Deixar a conta do quanto passou no composable.
- `connectedDebugAndroidTest` desinstala o app. A conferência desta spec é manual, no emulador.
- Antes do primeiro `install`, copiar `databases/` e o APK instalado, com o app parado.

## 7. Commits sugeridos

```text
docs(eventos): spec de teto, meta e aporte     refs #273 #274
feat(eventos): definir teto e meta do evento   refs #273
feat(eventos): avisar teto e registrar aporte  refs #274
docs(avaliacao): caso do teto e do aporte      refs #273 #274
```

## 8. Para a pessoa revisar

- Detalhe → **Definir limites**: teto `100,00` e meta `50,00` aparecem juntos. Campo vazio tira o limite e o evento continua. `0,00` permanece como teto. Teto de Alimentação convive com o teto geral.
- Revisão com teto abaixo da nota: o aviso diz quanto passou e **Confirmar** salva a despesa. Sem teto, não há aviso. O detalhe do evento repete o aviso.
- **Registrar aporte** com `20,00` e, noutro, com foto: arrecadado sobe. A lista de despesas e o total do mês não mudam por causa do aporte.
- Encerrar o evento esconde definir limite e registrar aporte.
- Onde um erro passaria despercebido: vazio gravado como zero; aporte virando despesa; total do mês subindo com o aporte; salvar bloqueado no estouro; teto de categoria recriado falhando no índice.
