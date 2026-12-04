# Spec — `feat/dashboard-home`

| | |
|---|---|
| Fase | M3 · Prioridade P0 · Tamanho M |
| Depende de | `feat/editar-excluir-despesa` (já na `main`) |
| Épico | Despesas e dashboard |
| Issues | M3.1 (#136), M3.2 (#135), M3.3 (#87), M3.4 (#137), M3.5 (#138) |
| Adequado para | Copilot sozinho na M3.3; ZCode com a pessoa nas demais. A M3.3 é uma tela de leitura; o restante mexe em navegação, gráfico e conferência visual. |

## 1. Resultado esperado

A aba Despesas vira um dashboard com total do mês, comparação com o mês anterior, seletor de mês
e gráfico por categoria. Um botão Histórico abre uma timeline de todas as notas, agrupada por
mês, semana e dia, com estado vazio quando não há despesas.

## 2. Contexto

O app já registra, edita, exclui e categoriza despesas, mas a Home só mostra o total do mês
corrente e uma lista sem agrupamento. O roadmap de M3 pede uma visão de dashboard e uma tela de
Histórico separada para consultar notas antigas. A base de dados já entrega as despesas em ordem
decrescente de data e já esconde as excluídas; este branch trabalha em cima desse fluxo, sem
migration.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt` e `HomeViewModel.kt`: a
   lista, o total do mês corrente, os chips de categoria e o `ExpenseRow` privado.
2. `app/src/main/java/com/oncheck/app/data/local/ExpenseDao.kt` e
   `data/repository/ExpenseRepositoryImpl.kt`: `observeAll` ordena por `date DESC` e filtra
   `deletedAt IS NULL`; `observeExpenses` já entrega o modelo de domínio com a categoria.
3. `app/src/main/java/com/oncheck/app/domain/model/Expense.kt`,
   `ExpenseCategory.kt`, `MoneyFormatter.kt` e `ui/common/Formatters.kt`: data em epoch millis,
   dinheiro em centavos e formatação em pt-BR.
4. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt` e `Routes.kt`: o grafo de fora
   (Scanner, Revisão, Detalhe) e o grafo de abas dentro de `MainRoute`.
5. `app/src/main/res/values/strings.xml`: todo texto exibido vem daqui.
6. `docs/ROADMAP.md`, seção M3 e a linha "Dashboard" da seção 2.4.
7. `docs/AVALIACAO.md`, casos AV-21 e AV-22.

**Estado atual:** a Home é a aba Despesas. Ela mostra o total do mês corrente, um botão de
cadastro manual, chips de categoria e a lista de todas as despesas não excluídas, filtrada apenas
por categoria. Não há comparação com o mês anterior, seletor de mês, gráfico nem rota de
Histórico. O `ExpenseRow` está declarado como privado dentro de `HomeScreen.kt` e o
`formatDate(Long)` fica em `ui/common/Formatters.kt`. Detalhe, edição e exclusão já existem.

## 3. Decisões já tomadas

- Sem migration e sem consulta nova no Room: o Histórico e o dashboard usam
  `repository.observeExpenses()` e agrupam/calculam em memória. O volume é de despesas pessoais.
- Dinheiro em centavos (`Long`); datas em epoch millis convertidas com `java.time` e
  `ZoneId.systemDefault()`.
- O Histórico abre o detalhe da despesa ao tocar em uma linha; editar e excluir continuam na tela
  de detalhe. Filtrar e buscar a partir do Histórico ficam para issues posteriores.
- Ordem do Histórico: mais recente primeiro, igual à lista atual e ao `ORDER BY date DESC` do
  DAO. Empate de data desempata pelo `id`.
- Semana é a semana ISO, de segunda a domingo, calculada com
  `TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)`. Não usar `WeekFields` dependente de
  locale, que começa no domingo nos EUA.
- O Histórico agrupa em três níveis: mês, semana e dia. Uma semana que cruza dois meses aparece
  nos dois grupos de mês. O cabeçalho de semana é numerado dentro de cada mês, na ordem em que
  aparece: a primeira semana exibida no grupo é a "Semana 1".
- O Histórico mostra todas as despesas não excluídas, independentemente do mês ou da categoria
  selecionados na Home. Filtros de período chegam em M3.11.
- O seletor de mês não avança para o futuro: no mês atual, a seta de avançar fica desabilitada.
- O filtro de categoria da Home passa a valer para o mês selecionado. O total e o gráfico do mês
  não mudam ao escolher uma categoria; só a lista é filtrada.
- O gráfico usa Compose Canvas, sem biblioteca, como manda o roadmap.
- `DashboardCalculator` e o agrupamento do Histórico são classes puras, sem dependência de
  Android, e recebem `ZoneId` para poderem ser testados.
- Todo texto de interface vem de `strings.xml`; mensagens de erro de ViewModel seguem o padrão
  atual do projeto.

## 4. Tarefas

A ordem abaixo é a do roadmap. A issue #87 cobre a M3.3; as demais serão implementadas nas
issues correspondentes do branch.

### M3.1 — Total do mês com comparação e seletor

- **O que:** trocar o total fixo do mês corrente por um card com o mês selecionado, o total, a
  diferença e a variação percentual em relação ao mês anterior, com setas para navegar.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/model/DashboardCalculator.kt`;
  alterar `ui/screens/home/HomeViewModel.kt`, `ui/screens/home/HomeScreen.kt`,
  `res/values/strings.xml`.
- **Como:**
  1. Em `DashboardCalculator`, criar:

     ```kotlin
     data class MonthSummary(
         val month: YearMonth,
         val totalCents: Long,
         val previousMonthTotalCents: Long,
     ) {
         val differenceCents: Long get() = totalCents - previousMonthTotalCents
         val changePercent: Double? get() = ...
     }

     object DashboardCalculator {
         fun summarize(
             expenses: List<Expense>,
             month: YearMonth,
             zoneId: ZoneId = ZoneId.systemDefault(),
         ): MonthSummary
     }
     ```

     `changePercent` devolve `null` quando o total do mês anterior é zero. Não dividir por zero.
  2. `HomeViewModel` mantém `selectedMonth`, inicializado com `YearMonth.now()`, e ganha as ações
     `previousMonth()` e `nextMonth()`. `nextMonth()` não passa do mês atual. `HomeContent` passa
     a carregar `summary` e `canGoNextMonth`.
  3. Na Home, o card do topo mostra o nome do mês (`summary.month`), as setas, o total e a
     comparação. Use `MoneyFormatter.format` e `stringResource`; o percentual usa
     `NumberFormat.getPercentInstance(Locale.forLanguageTag("pt-BR"))`.
- **Critérios de aceitação:**
  - [ ] O total exibido é o do mês selecionado, não o do mês corrente fixo.
  - [ ] As setas trocam o mês e o total acompanha.
  - [ ] A comparação mostra valor e percentual; com o mês anterior zerado, aparece o texto de
        "sem dados" em vez de infinito.
  - [ ] A seta de avançar fica desabilitada no mês atual.
  - [ ] Nenhum texto literal em composable.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`; no aparelho, trocar o mês e conferir o total e a comparação.
- **Não fazer:** gráfico, histórico e filtro de categoria no mês (M3.4).
- **Ponto de verificação:** rode os testes antes de seguir.

### M3.2 — Gráfico por categoria

- **O que:** mostrar um gráfico de rosca em Compose Canvas com a distribuição do mês selecionado
  e uma legenda com valor e percentual por categoria.
- **Arquivos:** criar `ui/screens/home/CategoryChart.kt`; alterar
  `domain/model/DashboardCalculator.kt`, `ui/screens/home/HomeScreen.kt`,
  `res/values/strings.xml`.
- **Como:**
  1. Em `DashboardCalculator`, criar:

     ```kotlin
     data class CategoryTotal(
         val category: ExpenseCategory,
         val amountCents: Long,
         val percentage: Double,
     )

     fun categoryTotals(
         expenses: List<Expense>,
         month: YearMonth,
         zoneId: ZoneId = ZoneId.systemDefault(),
     ): List<CategoryTotal>
     ```

     A lista sai ordenada do maior valor para o menor e desempata pelo `label` da categoria. A
     soma dos percentuais é `1.0` (dentro do arredondamento). Total zero devolve lista vazia.
  2. `CategoryChart` recebe a lista e desenha um donut com `Canvas` e `drawArc`, começando em
     `-90f`, com `Stroke(width = 24.dp.toPx())`. Use uma paleta fixa de cores no próprio arquivo,
     sem biblioteca.
  3. A legenda é uma `Column` com bolinha de cor, label da categoria, valor formatado e
     percentual arredondado.
  4. Sem despesas no mês, mostrar o texto de estado vazio no lugar do gráfico.
  5. O `Canvas` tem `contentDescription` com um resumo do gráfico para leitores de tela.
- **Critérios de aceitação:**
  - [ ] O gráfico representa as categorias do mês selecionado.
  - [ ] A legenda mostra valor e percentual de cada categoria.
  - [ ] Mês sem despesas mostra o estado vazio, sem divisão por zero.
  - [ ] Nenhuma biblioteca de gráfico foi adicionada.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`; no aparelho, conferir as cores e os percentuais.
- **Não fazer:** animação, toque no gráfico ou legenda clicável.
- **Ponto de verificação:** rode os testes antes de seguir.

### M3.3 — Histórico cronológico

- **O que:** adicionar o botão "Histórico" à tela Despesas e uma tela de Histórico com timeline
  de todas as notas, agrupada por mês, semana e dia, em ordem cronológica inversa.
- **Arquivos:** criar `domain/model/ExpenseHistory.kt`,
  `ui/screens/history/HistoryViewModel.kt`, `ui/screens/history/HistoryScreen.kt`,
  `app/src/test/java/com/oncheck/app/domain/model/ExpenseHistoryTest.kt`; alterar
  `ui/screens/home/HomeScreen.kt`, `ui/navigation/Routes.kt`, `ui/navigation/NavGraph.kt`,
  `ui/common/Formatters.kt`, `res/values/strings.xml`, `docs/AVALIACAO.md`.
- **Como:**
  1. **Modelo e agrupamento**, em `ExpenseHistory.kt`:

     ```kotlin
     sealed interface ExpenseHistoryItem {
         data class MonthHeader(val month: YearMonth) : ExpenseHistoryItem
         data class WeekHeader(val start: LocalDate, val end: LocalDate) : ExpenseHistoryItem
         data class DayHeader(val date: LocalDate) : ExpenseHistoryItem
         data class ExpenseItem(val expense: Expense) : ExpenseHistoryItem
     }

     object ExpenseHistory {
         fun build(
             expenses: List<Expense>,
             zoneId: ZoneId = ZoneId.systemDefault(),
         ): List<ExpenseHistoryItem>
     }
     ```

     O `build` ordena por `date` decrescente e desempata por `id` crescente. Para cada despesa,
     converte o epoch millis em `LocalDate` no `zoneId`, calcula o `YearMonth` e o início da
     semana ISO. Emite `MonthHeader` quando o mês muda, `WeekHeader` quando a semana muda dentro
     do mês, `DayHeader` quando o dia muda e, por fim, `ExpenseItem`. Ao trocar de mês, zera o
     controle de semana e de dia para que cada mês tenha seus próprios cabeçalhos.
  2. **Tabela de casos do agrupamento:**

     | Entrada | Saída esperada |
     |---|---|
     | Lista vazia | Lista vazia |
     | Uma despesa em 04/12/2026 | `MonthHeader(2026-12)`, `WeekHeader(30/11 a 06/12)`, `DayHeader(04/12/2026)`, `ExpenseItem` |
     | Duas despesas no mesmo dia | Um `DayHeader` e os dois `ExpenseItem` |
     | Duas despesas na mesma semana | Um `WeekHeader` e um `DayHeader` por dia |
     | Duas despesas em semanas diferentes do mesmo mês | Um `MonthHeader` e dois `WeekHeader` |
     | Despesas em meses diferentes | Um `MonthHeader` por mês, na ordem decrescente |
     | Semana que cruza dois meses | O mesmo `WeekHeader` aparece nos dois grupos de mês |
     | Entrada fora de ordem | Saída da mais recente para a mais antiga |
     | Mesma data | Desempate pelo `id` crescente |
  3. **ViewModel**, em `HistoryViewModel.kt`: injetar `ExpenseRepository`, observar
     `observeExpenses()`, mapear para `UiState.Success(ExpenseHistory.build(expenses))` e usar
     `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)`. Exceções
     viram `UiState.Error` com mensagem em português.
  4. **Tela**, em `HistoryScreen.kt`: `Scaffold` com `TopAppBar` "Histórico" e ícone de voltar;
     `LazyColumn` com `MonthHeader`, `WeekHeader`, `DayHeader` e as linhas de despesa; estados de
     carregamento, erro e vazio. As linhas abrem o detalhe da despesa; a tela não edita nem exclui
     diretamente.
  5. **Formatação**, em `Formatters.kt`: acrescentar `formatDate(LocalDate)`,
     `formatMonthName(YearMonth)` (mês em pt-BR com a primeira letra maiúscula) e
     `formatWeekday(LocalDate)` (`EEEE`). O cabeçalho de mês usa `history_month_header`, o de
     semana usa `history_week_header` (número da semana dentro do mês) e o de dia usa
     `history_day_header`; nada de texto literal no composable.
  6. **Navegação:** criar `HistoryRoute` em `Routes.kt` e o `composable<HistoryRoute>` no grafo de
     fora de `NavGraph.kt`, com `onBack` e sem a barra inferior. `HomeScreen` ganha o parâmetro
     `onHistory: () -> Unit`; a `TopAppBar` da Home ganha uma ação de texto "Histórico" que chama
     esse callback. `MainScreen` repassa `onHistory = { navController.navigate(HistoryRoute) }`.
  7. **Avaliação:** marcar AV-22 como ✅ em `docs/AVALIACAO.md`, incluindo o estado vazio no
     resultado esperado.
- **Critérios de aceitação:**
  - [ ] O botão Histórico abre a tela correspondente dentro do app.
  - [ ] As notas aparecem em ordem cronológica e com marcadores claros de dia, semana e mês.
  - [ ] Tocar em uma nota abre o detalhe da despesa; o voltar retorna ao Histórico.
  - [ ] O estado vazio é apresentado quando não há notas no período.
  - [ ] Os textos exibidos vêm de `strings.xml`.
  - [ ] Nenhuma migration, coluna ou consulta nova no Room.
  - [ ] `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
        `./gradlew ktlintCheck` passam.
- **Verificação:** os três comandos; no aparelho, cadastrar despesas em dias, semanas e meses
  diferentes, abrir o Histórico e conferir a ordem, os cabeçalhos e o estado vazio.
- **Não fazer:** filtros por período (M3.11), busca (M3.10), chips de filtros (M3.12), editar ou
  excluir diretamente do Histórico ou mudar a ordem do DAO.
- **Ponto de verificação:** rode os testes antes de seguir.

### M3.4 — Filtros de categoria no mês e estado vazio

- **O que:** fazer o filtro de categoria e a lista da Home valerem para o mês selecionado, com
  mensagens de vazio diferentes para "mês sem despesas" e "categoria sem despesas no mês".
- **Arquivos:** alterar `ui/screens/home/HomeViewModel.kt`, `ui/screens/home/HomeScreen.kt`,
  `domain/model/DashboardCalculator.kt`, `res/values/strings.xml`.
- **Como:**
  1. `HomeContent.expenses` filtra por `selectedMonth` e `selectedCategoryId`.
  2. O total e o gráfico continuam usando o mês inteiro; a categoria filtra só a lista.
  3. Se o mês não tiver despesas, mostrar `home_empty_month`; se houver despesas no mês mas
     nenhuma na categoria escolhida, mostrar `home_empty_category`.
  4. Manter a categoria selecionada ao trocar de mês; se ela for excluída, voltar para "Todas"
     (o `init` atual já faz isso).
- **Critérios de aceitação:**
  - [ ] Trocar o mês muda total, gráfico e lista.
  - [ ] Escolher uma categoria mostra só as despesas daquela categoria no mês selecionado.
  - [ ] Os dois estados vazios são distintos e vêm de `strings.xml`.
  - [ ] O total e o gráfico não mudam ao escolher uma categoria.
- **Verificação:** os três comandos; no aparelho, alternar mês e categoria e conferir os vazios.
- **Não fazer:** filtros do Histórico, que pertencem a M3.11.
- **Ponto de verificação:** rode os testes antes de seguir.

### M3.5 — `DashboardCalculator` com testes unitários

- **O que:** consolidar os cálculos de total, comparação e categorias em `DashboardCalculator` e
  cobrir os casos com testes unitários puros.
- **Arquivos:** `domain/model/DashboardCalculator.kt`,
  `app/src/test/java/com/oncheck/app/domain/model/DashboardCalculatorTest.kt`.
- **Como:** cobrir, no mínimo:

  | Caso | Entrada | Saída esperada |
  |---|---|---|
  | Mês vazio | Nenhuma despesa | Total 0, anterior 0, `changePercent` nulo, categorias vazias |
  | Só o mês atual | Despesas no mês | Total soma; anterior 0; comparação nula |
  | Mês atual e anterior | Despesas nos dois meses | Total, anterior, diferença e percentual |
  | Virada do mês | Despesa às 23:59 do último dia e às 00:00 do primeiro | Cada uma no mês certo, no fuso informado |
  | Categorias | Valores em três categorias | Ordem decrescente e percentuais somando 1.0 |
  | Total zero | Nenhuma despesa | Nenhuma divisão por zero |

- **Critérios de aceitação:**
  - [ ] Os cálculos não dependem de Android.
  - [ ] Os testes cobrem os casos da tabela.
  - [ ] `./gradlew :app:testDebugUnitTest` e `./gradlew ktlintCheck` passam.
- **Verificação:** os dois comandos.
- **Não fazer:** teste de UI ou de composable.
- **Ponto de verificação:** rode os testes.

## 5. Fora do escopo

- Filtro do Histórico por mês/ano ou intervalo e ordenação por data/valor: M3.11 (#88).
- Chips removíveis de filtros ativos: M3.12.
- Busca por estabelecimento, observação e local: M3.10.
- Exportação em CSV: M3.13 e M3.14.
- Seleção e exclusão em lote: M3.15 (#106).
- Lixeira: M4.33.
- Localização na despesa: `feat/gps-localizacao` (M3.6 a M3.9).
- Editar ou excluir a partir do Histórico: fica para uma issue posterior. O detalhe abre ao tocar
  na linha.

## 6. Pegadinhas

- Semana ISO começa na segunda. `WeekFields.of(Locale.US)` começa no domingo; use
  `TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)`.
- `YearMonth` e `LocalDate` são objetos diferentes. O cabeçalho de mês usa `YearMonth`; o de
  semana e o de dia usam `LocalDate`.
- Uma semana que cruza dois meses aparece nos dois grupos. O teste precisa documentar isso para
  ninguém "corrigir" o comportamento sem decidir.
- Se usar `key` no `LazyColumn`, a mesma semana repetida em dois meses gera chave duplicada.
  Inclua o mês na chave ou não use chave.
- O fuso do aparelho pode mudar o dia de uma despesa gravada perto da meia-noite. Os testes do
  agrupamento devem passar um `ZoneId` fixo.
- O total e o gráfico do dashboard não podem ser recalculados dentro do composable; a regra fica
  em `DashboardCalculator`.
- Percentual com total zero não existe. Devolva `null`/lista vazia em vez de `NaN`.
- `drawArc` trabalha em graus, não radianos, e o ângulo inicial `-90f` coloca a primeira fatia no
  topo.
- `collectAsStateWithLifecycle()` é o padrão do projeto; não use `collectAsState()`.
- Não adicione migration: nenhuma entidade muda neste branch.
- `strings.xml` com `%1$s` precisa de `stringResource(id, arg1, arg2)` na ordem certa; não
  concatene texto formatado no composable.

## 7. Commits sugeridos

```text
docs(spec): spec do branch feat/dashboard-home
feat(domain): agrupar despesas em timeline de historico
feat(ui): tela de historico com agrupamento por mes, semana e dia
feat(ui): botao Historico na tela Despesas
test(domain): cobrir agrupamento do historico
docs(avaliacao): marcar historico como presente
```

## 8. Para a pessoa revisar

- Abra a aba Despesas e toque em "Histórico": a tela abre e o botão de voltar retorna para a
  lista.
- Toque em uma despesa do Histórico: o detalhe abre e o voltar retorna ao Histórico.
- Cadastre despesas em dias diferentes da mesma semana, em semanas diferentes e em meses
  diferentes. Confira a ordem (mais recente primeiro) e os três níveis de cabeçalho.
- Cadastre uma despesa no último dia de um mês e outra no primeiro dia do mês seguinte para ver a
  semana que cruza a virada.
- Apague todas as despesas (ou use um banco limpo) e confira o estado vazio.
- Gire o aparelho na tela de Histórico e confira que a lista continua legível.
