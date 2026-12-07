# Spec — `feat/busca-e-filtros`

| | |
|---|---|
| Fase | M3 · Prioridade P1 · Tamanho M |
| Depende de | `feat/dashboard-home` (já na `main`) e `feat/gps-localizacao` (local já salvo na despesa) |
| Épico | Despesas e dashboard |
| Issues | M3.10 (#144), M3.11 (#88), M3.12 (#145) |
| Adequado para | ZCode com a pessoa no loop. A busca e o periodo mexem no Room e a conferencia de debounce, estado vazio e chips e visual. |

## 1. Resultado esperado

O Historico ganha busca por estabelecimento, observacao e local, filtro por mes/ano ou intervalo
de datas (mutuamente exclusivos), ordenacao por data ou valor e chips removiveis para cada filtro
ativo, com "Limpar tudo".

## 2. Contexto

O Historico hoje mostra todas as despesas em uma timeline por mes, semana e dia. Com o volume
crescendo, a pessoa nao consegue achar uma nota antiga nem limitar a consulta ao periodo que
interessa. A secao M3 do roadmap pede busca com debounce no Room, filtro por mes/ano ou intervalo
e chips que mostrem e removam cada filtro sem perder os demais. A `feat/gps-localizacao` deixou o
local na propria linha da despesa (`locationAddress`), justamente para esta busca com `LIKE`.

**Leia antes de comecar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/history/HistoryScreen.kt` e
   `HistoryViewModel.kt`: a timeline, os estados de carregamento, erro e vazio, e o fluxo atual de
   `observeExpenses()`.
2. `app/src/main/java/com/oncheck/app/domain/model/ExpenseHistory.kt`: o agrupamento por mes,
   semana e dia e a ordenacao por data.
3. `app/src/main/java/com/oncheck/app/data/local/ExpenseDao.kt`,
   `data/repository/ExpenseRepositoryImpl.kt` e `domain/repository/ExpenseRepository.kt`: a
   consulta `observeAll`, o combine com as categorias e o padrao de interface no dominio.
4. `app/src/main/java/com/oncheck/app/data/local/ExpenseEntity.kt` e
   `domain/model/Expense.kt`, `ExpenseLocation.kt`: `merchantName`, `notes` e `locationAddress`
   sao as colunas pesquisadas; a localizacao no dominio tem `address`.
5. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt` e `HomeViewModel.kt`: o
   `FilterChip` de categoria, o `DropdownMenu` e o padrao de `StateFlow` + `UiState`.
6. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseLocationSection.kt`: o precedente
   de dialogo com `DatePicker`/campo de data do projeto.
7. `app/src/main/java/com/oncheck/app/ui/common/Formatters.kt`: `formatDate`, `formatMonthName` e
   `formatWeekday`; todo texto de data exibido passa por aqui.
8. `app/src/main/java/com/oncheck/app/ui/screens/detail/ExpenseDetailScreen.kt`: o uso de
   `DatePickerDialog` no projeto, se houver; confira a API na versao do Compose BOM.
9. `app/src/main/res/values/strings.xml`: todo texto exibido vem daqui.
10. `app/src/test/java/com/oncheck/app/data/repository/ExpenseRepositoryImplTest.kt` e
    `domain/model/ExpenseHistoryTest.kt`: o padrao de teste com Room em memoria e de agrupamento.
11. `docs/ROADMAP.md`, secao M3 e a linha "Historico, dashboard e busca" da secao 2.4.
12. `docs/AVALIACAO.md`, casos AV-23 e AV-24.

**Estado atual:** o Historico lista todas as despesas nao excluidas, sem busca nem filtro de
categoria/periodo. O DAO so tem `observeAll()` (ordenado por `date DESC`) e
`repository.observeExpenses()` combina as despesas com as categorias em memoria. A tela tem
`Scaffold`, `TopAppBar`, a `LazyColumn` da timeline e os estados de carregamento, erro e vazio. Nao
ha migration pendente: o banco esta na versao 7 e nenhuma entidade muda neste branch.

## 3. Decisoes ja tomadas

- A busca e feita no Room, com `LIKE`, e nao filtrando a lista inteira em memoria. O volume e de
  despesas pessoais, mas a issue pede consulta no banco.
- O texto digitado passa por debounce de 300 ms antes de virar consulta. `flatMapLatest` cancela a
  consulta anterior quando chega um termo novo.
- O valor digitado aparece imediatamente no campo; so a consulta espera o debounce.
- Busca vazia (ou so espacos) nao filtra nada. O termo e aparado antes de consultar.
- `%`, `_` e `\` digitados pela pessoa sao literais, com `ESCAPE '\'`.
- O `LIKE` do SQLite ignora caixa apenas em ASCII. Para "sem diferenciar maiusculas/minusculas"
  valer tambem em acentos, a consulta usa um padrao que troca cada caractere nao-ASCII do termo por
  `_` (candidatos no banco) e o repositorio confirma com `contains(ignoreCase = true)` do Kotlin,
  que e Unicode. O filtro final nao muda o resultado: e a mesma semantica de busca por substring.
- Periodo tem duas formas mutuamente exclusivas: mes/ano (`ExpensePeriod.Month`) ou intervalo de
  datas inclusivo (`ExpensePeriod.DateRange`). Nao existe "mes e intervalo" juntos.
- O intervalo inclui as datas inicial e final. A consulta usa o inicio do dia inicial e o inicio
  do dia seguinte ao final, como limite exclusivo, no `ZoneId.systemDefault()`.
- O seletor de mes/ano nao avanca para o futuro, como o seletor de mes do dashboard. O intervalo
  pode ter qualquer data, mas a data final nao pode ser anterior a inicial.
- Ordenacao: "Mais recentes" mantem a timeline por mes, semana e dia; "Maior valor" mostra uma
  lista plana do maior para o menor, sem cabecalhos de data, porque os cabecalhos deixariam de
  representar a ordem. Empate de valor desempata pela data mais recente e depois pelo `id`.
- Categoria, periodo e busca se combinam. O filtro de categoria do Historico e independente do
  filtro da Home.
- Os chips mostram busca, categoria e periodo ativos. Ordenacao nao e filtro e nao vira chip;
  "Limpar tudo" tambem volta a ordenacao para "Mais recentes".
- Sem migration e sem coluna nova. Toda a filtragem usa colunas que ja existem.
- A regra de busca, periodo e ordenacao fica em classes puras do `domain` e tem teste unitario.
  O composable so desenha e repassa eventos; nao calcula filtro.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M3.10 — Buscar por estabelecimento, observacao e local

- **O que:** adicionar ao Historico um campo de busca que consulta o Room com debounce e cancelamento
  da consulta anterior, filtrando por estabelecimento, observacao e local, combinado com a
  categoria ativa.
- **Arquivos:** criar `domain/model/ExpenseFilter.kt` e
  `app/src/test/java/com/oncheck/app/domain/model/ExpenseFilterTest.kt`; alterar
  `data/local/ExpenseDao.kt`, `domain/repository/ExpenseRepository.kt`,
  `data/repository/ExpenseRepositoryImpl.kt`, `ui/screens/history/HistoryViewModel.kt`,
  `ui/screens/history/HistoryScreen.kt`, `res/values/strings.xml` e
  `app/src/test/java/com/oncheck/app/data/repository/ExpenseRepositoryImplTest.kt`.
- **Como:**
  1. Em `ExpenseFilter.kt`, criar a entrada da consulta e o helper de busca:

     ```kotlin
     data class ExpenseFilter(
         val query: String = "",
         val categoryId: String? = null,
         val zoneId: ZoneId = ZoneId.systemDefault(),
     ) {
         val normalizedQuery: String get() = query.trim()
         val likePattern: String? get() = ExpenseSearch.likePattern(normalizedQuery)
     }

     object ExpenseSearch {
         fun likePattern(query: String): String?
         fun matches(expense: Expense, query: String): Boolean
     }
     ```

     `likePattern` devolve `null` para termo vazio. Para os demais, envolve em `%...%` e escapa
     `\`, `%` e `_` com `\`. Cada caractere nao-ASCII vira `_`, para o `LIKE` achar variantes de
     caixa com acento; `matches` confirma com `contains(ignoreCase = true)` em `merchantName`,
     `notes` e `location.address`, nessa ordem, com `null` tratado como ausente.
  2. No `ExpenseDao`, acrescentar:

     ```kotlin
     @Query(
         """
         SELECT * FROM expenses
         WHERE deletedAt IS NULL
           AND (:pattern IS NULL OR merchantName LIKE :pattern ESCAPE '\'
                OR notes LIKE :pattern ESCAPE '\'
                OR locationAddress LIKE :pattern ESCAPE '\')
           AND (:categoryId IS NULL OR category = :categoryId)
         ORDER BY date DESC
         """,
     )
     fun observeFiltered(
         pattern: String?,
         categoryId: String?,
     ): Flow<List<ExpenseEntity>>
     ```

     Mantenha `observeAll()` para a Home e os demais usos. Nao altere a migration.
  3. Na interface `ExpenseRepository`, acrescentar
     `fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>>`. No
     `ExpenseRepositoryImpl`, implementar a sobrecarga combinando `expenseDao.observeFiltered` com
     `observeCategories()`, mapeando para o dominio e aplicando
     `ExpenseSearch.matches(expense, filter.normalizedQuery)` como confirmacao final. A sobrecarga
     sem filtro continua igual.
  4. No `HistoryViewModel`:
     - injetar o repositorio;
     - guardar o texto digitado em `MutableStateFlow<String>` e expor `searchText` e
       `updateSearchQuery(value)`;
     - derivar a consulta com `debounce(300)` (termo vazio pode sair na hora, para limpar a busca
       sem atraso), `map { it.trim() }` e `distinctUntilChanged()`;
     - guardar `selectedCategoryId` em `MutableStateFlow<String?>` e expor
       `selectedCategoryIdState`, `selectCategory(id)` e a lista `categories` vinda de
       `repository.observeCategories()`;
     - combinar termo e categoria em `ExpenseFilter` e usar
       `flatMapLatest { repository.observeExpenses(it) }`, para cancelar a consulta anterior;
     - mapear para `UiState.Success(ExpenseHistory.build(expenses))`, com `catch` para
       `UiState.Error` em portugues, e `stateIn(viewModelScope, WhileSubscribed(5_000), Loading)`;
     - se a categoria ativa for excluida, voltar para "Todas" (mesmo `init` da Home).
  5. Na `HistoryScreen`, entre a `TopAppBar` e a lista, colocar:
     - `OutlinedTextField` de linha unica com `history_search_hint`, icone de busca e, quando ha
       texto, um `IconButton` de limpar (`history_search_clear`);
     - um botao/menu de categoria com "Todas as categorias" e as categorias de `categories`,
       reaproveitando o padrao de `DropdownMenu` do projeto;
     - a lista abaixo, com `weight(1f)` para o campo e os filtros ficarem fixos.
     Nada de texto literal em composable; estado coletado com `collectAsStateWithLifecycle()`.
  6. Estado vazio: sem filtro ativo, continuar `history_empty`; com busca ou categoria ativa e
     nenhum resultado, mostrar `history_empty_filters`.
  7. Tabela de casos da busca (teste de `ExpenseSearch` e do repositorio):

     | Entrada | Saida esperada |
     |---|---|
     | Termo vazio ou so espacos | `likePattern == null`; `matches` sempre verdadeiro |
     | `Mercado` | `%Mercado%`; acha estabelecimento, observacao e local |
     | `100%` | `%100\%%`; casa o texto literal, nao qualquer coisa depois de `100` |
     | `a_b` | `%a\_b%`; casa o sublinhado literal |
     | `a\b` | `%a\\b%`; a barra invertida e literal |
     | `PÃO` | acha `pão` (caixa e acento diferentes) |
     | `AÇAÍ` | acha `Açaí` |
     | Busca com categoria ativa | resultado e a interseccao dos dois |
     | Despesa excluida | nao aparece (o DAO ja filtra `deletedAt IS NULL`) |
  8. Cobertura no `ExpenseRepositoryImplTest`: banco em memoria com despesas que tenham os tres
     campos, uma com `%` e `_` no texto, uma excluida e categorias diferentes. Cubra ao menos os
     casos da tabela e o filtro por categoria combinado.

- **Critérios de aceitação:**
  - [ ] A busca filtra por estabelecimento, observacao e local, sem diferenciar maiusculas/minusculas.
  - [ ] A consulta tem debounce e cancela a anterior ao digitar.
  - [ ] Combina com categoria e periodo ativos. (O periodo entra na M3.11; a combinacao com a
        categoria e verificada aqui e a com o periodo na M3.11.)
  - [ ] Estado vazio e limpeza da busca funcionam.
  - [ ] Nenhum texto literal em composable e nenhuma migration.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador, com despesas de exemplo:
  - digitar devagar e conferir que a lista so muda depois de uma pausa curta, sem travar;
  - buscar por um termo que exista so na observacao e outro so no local;
  - limpar a busca e conferir a lista completa;
  - escolher uma categoria e combinar com a busca; depois buscar algo sem resultado e conferir
    `history_empty_filters`;
  - salvar as capturas em `capturas/feat-busca-e-filtros/` e cita-las no PR.
- **Não fazer:** filtro por periodo, ordenacao por valor e chips (M3.11/M3.12); busca na Home;
  migration; alterar `observeAll()`.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e so continue se passar.

### M3.11 — Filtrar o Historico por mes ou intervalo

- **O que:** adicionar filtros mutuamente exclusivos de mes/ano ou intervalo de datas inclusivo e
  ordenacao por data ou valor, com estado vazio e limpeza.
- **Arquivos:** alterar `domain/model/ExpenseFilter.kt`, `domain/model/ExpenseHistory.kt`,
  `data/local/ExpenseDao.kt`, `data/repository/ExpenseRepositoryImpl.kt`,
  `ui/screens/history/HistoryViewModel.kt`, `ui/screens/history/HistoryScreen.kt`,
  `ui/common/Formatters.kt` (se faltar nome de mes curto), `res/values/strings.xml`,
  `app/src/test/java/com/oncheck/app/domain/model/ExpenseFilterTest.kt`,
  `domain/model/ExpenseHistoryTest.kt` e `data/repository/ExpenseRepositoryImplTest.kt`.
- **Como:**
  1. Em `ExpenseFilter.kt`, criar:

     ```kotlin
     sealed interface ExpensePeriod {
         data class Month(val month: YearMonth) : ExpensePeriod
         data class DateRange(val start: LocalDate, val end: LocalDate) : ExpensePeriod

         fun startMillis(zoneId: ZoneId): Long
         fun endExclusiveMillis(zoneId: ZoneId): Long
     }

     enum class ExpenseSort { DATE_DESC, AMOUNT_DESC }
     ```

     `DateRange` valida `!end.isBefore(start)` no `init`, com mensagem em portugues. Mes usa o
     primeiro dia do mes como inicio e o primeiro dia do mes seguinte como fim exclusivo. Intervalo
     usa o inicio do dia inicial e o inicio do dia seguinte ao final.
     Acrescentar `period: ExpensePeriod? = null`, `sort: ExpenseSort = ExpenseSort.DATE_DESC` e as
     propriedades `startAt`/`endAt` ao `ExpenseFilter`.
  2. No DAO, acrescentar os parametros `startAt: Long?` e `endAt: Long?` com
     `(:startAt IS NULL OR date >= :startAt)` e `(:endAt IS NULL OR date < :endAt)`. O repositorio
     repassa `filter.startAt`/`filter.endAt`.
  3. No `ExpenseHistory.build`, aceitar `sort: ExpenseSort = ExpenseSort.DATE_DESC`:
     - `DATE_DESC`: comportamento atual, timeline por mes/semana/dia;
     - `AMOUNT_DESC`: lista plana, ordenada por `amountCents` decrescente, depois `date`
       decrescente e `id` crescente; sem cabecalhos de mes/semana/dia.
  4. No `HistoryViewModel`, guardar `selectedPeriod` e `selectedSort` em `MutableStateFlow`,
     expor esses estados e as acoes `selectMonth(YearMonth)`, `selectDateRange(LocalDate,
     LocalDate)`, `clearPeriod()`, `setSort(ExpenseSort)` e um `filterState` que junta busca,
     categoria e periodo para a tela dos chips. A consulta continua com debounce e
     `flatMapLatest`; a ordenacao e aplicada em `ExpenseHistory.build`.
  5. Na `HistoryScreen`:
     - botao de periodo com menu/dialogo "Mes" ou "Intervalo";
     - no modo mes, seletor de ano (ano anterior/proximo) e os 12 meses em botoes/chips; nao
       avancar o ano para o futuro;
     - no modo intervalo, dois campos de data (`DatePickerDialog` do Material 3), com o fim
       inicializado depois do inicio; se a data final ficar antes da inicial, mostrar
       `history_period_invalid_range` e desabilitar "Aplicar";
     - botao de ordenacao com "Mais recentes" e "Maior valor";
     - os controles ficam na mesma area fixa da busca, abaixo dela, e continuam legiveis com
       fonte grande.
  6. Estado vazio: usa `history_empty_filters` quando ha busca, categoria ou periodo ativo; o
     periodo tambem ativa o texto. Limpar o periodo volta a lista padrao.
  7. Tabela de casos de periodo e ordenacao:

     | Caso | Entrada | Saida esperada |
     |---|---|---|
     | Mes | `Month(2026-02)`, fuso `America/Sao_Paulo` | Inclui 2026-02-01 00:00 e exclui 2026-03-01 00:00 |
     | Intervalo | `DateRange(2026-12-01, 2026-12-31)` | Inclui 2026-12-31 23:59 e exclui 2027-01-01 00:00 |
     | Intervalo invalido | `DateRange(2026-12-31, 2026-12-01)` | `IllegalArgumentException` |
     | Mes vazio | Nenhuma despesa no mes | Lista vazia e estado `history_empty_filters` |
     | Ordem por data | Datas fora de ordem | Timeline da mais recente para a mais antiga |
     | Ordem por valor | Valores 10, 50, 30 | 50, 30, 10, sem cabecalhos de data |
     | Empate de valor | Mesmo valor em datas diferentes | Data mais recente primeiro, depois `id` |
  8. Cobertura de teste: `ExpenseFilterTest` para os limites e a validacao; `ExpenseHistoryTest`
     para a lista plana e o desempate; `ExpenseRepositoryImplTest` para mes e intervalo nas
     bordas do dia e do mes, com `zoneId` fixo.

- **Critérios de aceitação:**
  - [ ] A selecao de mes/ano lista todas as notas daquele mes.
  - [ ] O intervalo inclui as datas inicial e final e nao permite inicio posterior ao fim.
  - [ ] Os filtros atualizam a timeline e mostram estado vazio quando nao ha resultados.
  - [ ] A pessoa consegue limpar o filtro e voltar a visualizacao padrao.
  - [ ] A ordenacao por data e por valor funciona e a ordenacao por valor nao mostra cabecalhos
        de data enganosos.
- **Verificação:** os tres comandos. No emulador:
  - filtrar por um mes com notas e conferir que so aparecem as daquele mes;
  - filtrar por um intervalo que inclua o primeiro e o ultimo dia e conferir as bordas;
  - tentar escolher data final anterior a inicial: o botao Aplicar fica desabilitado e a mensagem
    aparece;
  - limpar o periodo e conferir a timeline completa;
  - alternar "Mais recentes" e "Maior valor" e conferir a ordem;
  - salvar as capturas em `capturas/feat-busca-e-filtros/`.
- **Não fazer:** busca (M3.10) e chips (M3.12); filtros por ano isolado; edicao/exclusao a partir do
  Historico; alterar a Home.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e so continue se passar.

### M3.12 — Mostrar chips removiveis dos filtros ativos

- **O que:** exibir uma linha de chips removiveis com busca, categoria e periodo ativos, com
  remocao individual e "Limpar tudo".
- **Arquivos:** alterar `ui/screens/history/HistoryScreen.kt`, `HistoryViewModel.kt` e
  `res/values/strings.xml`.
- **Como:**
  1. O ViewModel ja expoe o `filterState` com `query`, `categoryId`, `period` e `sort`. Acrescentar
     `hasActiveFilters` (busca nao vazia, categoria ou periodo) e as acoes `clearSearch()`,
     `clearAllFilters()` (zera busca, categoria, periodo e volta sort para `DATE_DESC`). A remocao
     de categoria/periodo usa as acoes ja existentes.
  2. Na tela, acima da lista e abaixo dos controles, uma `Row` com `horizontalScroll`:
     - chip de busca com `history_filter_search_chip` e o termo (limitar a largura com elipse);
     - chip de categoria com `history_filter_category_chip` e o label da categoria;
     - chip de periodo com `history_filter_month_chip` (`Dezembro de 2026`) ou
       `history_filter_range_chip` (`01/12/2026 a 31/12/2026`);
     - cada chip com icone de fechar e `contentDescription` `history_filter_remove`, removendo
       apenas aquele filtro;
     - `TextButton` "Limpar tudo" (`history_filter_clear_all`) ao lado.
  3. A linha so aparece quando `hasActiveFilters`. Remover um chip nao pode zerar os outros nem
     recriar a `LazyColumn` a ponto de perder a posicao; use estado de lista lembrado e chaves
     estaveis onde couber.
  4. O chip de busca some quando o texto fica so espacos; o estado vazio acompanha.
  5. Nenhum texto literal: use `strings.xml`.

- **Critérios de aceitação:**
  - [ ] Cada filtro ativo aparece como chip com rotulo claro.
  - [ ] Remover um chip atualiza a lista e mantem os demais.
  - [ ] "Limpar tudo" remove todos e volta ao estado padrao.
  - [ ] Chips nao aparecem quando nao ha filtro.
  - [ ] A remocao do chip preserva os outros filtros e o campo de busca fica vazio quando o chip
        de busca e removido.
- **Verificação:** os tres comandos. No emulador:
  - combinar busca + categoria + periodo e conferir os tres chips;
  - remover um por um e conferir que a lista se ajusta e os demais continuam;
  - tocar em "Limpar tudo" e conferir a timeline completa, busca vazia e ordenacao padrao;
  - limpar um filtro e conferir que a linha some quando o ultimo sai;
  - salvar as capturas em `capturas/feat-busca-e-filtros/`.
- **Não fazer:** busca (M3.10), periodo (M3.11), exportacao (M3.13), editar/excluir do Historico.
- **Ponto de verificação:** e a ultima tarefa. Rode a verificacao final do branch.

### Verificação final do branch

```shell
./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck
```

O `lintDebug` entra se o CI o rodar para o branch. No emulador, com o APK do branch instalado,
percorra os tres fluxos e salve as capturas em `capturas/feat-busca-e-filtros/`. Antes do primeiro
`install`, guarde fora do repositorio uma copia de `databases/`, `files/` e `shared_prefs/` e do APK
instalado, com o app parado, por `run-as com.oncheck.app`. Este branch nao muda a versao do banco;
diga no PR se ele migrou mesmo assim. Deixe o APK do branch instalado ao terminar.

## 5. Fora do escopo

- Exportar a lista filtrada em CSV: `feat/exportar-csv` (M3.13 e M3.14).
- Selecao multipla e exclusao em lote: M3.15 (#106).
- Busca global na Home ou na barra superior do app.
- Filtro por categoria dentro da Home: ja existe e nao muda.
- Editar ou excluir a partir do Historico: continua no detalhe.
- Destacar o termo buscado nas linhas ou ordenar por relevancia.
- Busca sem acento (por exemplo, `pao` achar `pao` com til): a busca ignora caixa, nao acento.
- Lixeira: M4.33.

## 6. Pegadinhas

- **`LIKE` sem escape.** `%` e `_` digitados sao literais. Use `ESCAPE '\'` e escape a barra
  invertida primeiro, senao o padrao fica ambíguo.
- **Caixa em acentos.** O `LIKE` do SQLite so ignora caixa em ASCII. O padrao com `_` para
  caracteres nao-ASCII e a confirmacao com `contains(ignoreCase = true)` resolvem `PÃO` x `pão`,
  mas nao prometem busca sem acento. Nao troque a confirmacao por outro `LIKE`.
- **Debounce no lugar errado.** O campo precisa mostrar o texto na hora; o debounce e so da
  consulta. Aplicar debounce no `TextField` faz a digitacao parecer travada.
- **`flatMapLatest` sem cleanup.** Ele cancela o fluxo anterior; use `map` dentro dele ou combine
  o filtro com a emissao para a ordenacao nao se perder. Se usar `combine` com a ordenacao fora,
  uma troca de ordenacao pode nao refazer a consulta.
- **Primeira emissao atrasada.** Com `debounce(300)` fixo, a tela fica em `Loading` por 300 ms ao
  abrir. Use timeout 0 para termo vazio/limpeza, ou aceite e teste o comportamento.
- **Parametros nulos no Room.** `:startAt IS NULL` com `Long?` funciona, mas o tipo do parametro
  precisa ser anulavel tambem no metodo do DAO.
- **Fronteira do dia e do mes.** Use `ZoneId` e `atStartOfDay(zoneId)`; nao some 24 horas em
  milissegundos, que falha em horario de verao e em fusos com transicao.
- **`DatePicker` devolve UTC.** Converta com `Instant.ofEpochMilli(...).atZone(ZoneOffset.UTC)
  .toLocalDate()`, nao com o fuso do aparelho, senao a data escolhida volta um dia.
- **Intervalo inclusivo.** O fim da consulta e o inicio do dia seguinte ao final, como limite
  exclusivo. Testar 23:59 do ultimo dia e 00:00 do dia seguinte.
- **Mes x intervalo.** Sao mutuamente exclusivos por tipo (`sealed interface`), nao por dois
  booleanos que possam ficar ligados juntos.
- **Ordenacao por valor.** A timeline perde o sentido; nao mostre cabecalhos de mes/semana/dia
  nessa ordem. O teste tem que documentar isso.
- **Chips e scroll.** Remover um chip nao pode reconstruir a tela toda. A `LazyColumn` deve manter
  o `LazyListState` lembrado. Se usar `key`, nao repita chave de cabecalho entre meses.
- **`strings.xml`.** Todo texto novo, inclusive content description e mensagem de intervalo
  invalido, vem de recurso. Nada de literal em composable.
- **Estado do dialogo.** Rotacao com o dialogo aberto nao pode perder a selecao nem aplicar um
  filtro antigo. Prefira estado no ViewModel para o filtro aplicado e `rememberSaveable` para o
  rascunho do dialogo.
- **Sem migration.** Nao mude entidade nem versao do banco. Se isso acontecer, pare e registre no
  PR, porque o branch nao pede schema novo.
- **Categoria excluida.** Se a categoria do filtro for apagada enquanto a tela esta aberta, o
  filtro tem que voltar para "Todas" sem quebrar a consulta.

## 7. Commits sugeridos

```text
docs(spec): spec do branch feat/busca-e-filtros        refs #144 #88 #145
feat(history): busca por estabelecimento, observacao e local   refs #144
test(history): cobrir busca e categoria no repositorio          refs #144
feat(history): filtro por mes ou intervalo e ordenacao          refs #88
test(history): cobrir periodos e ordenacao por valor            refs #88
feat(history): chips removiveis dos filtros ativos              refs #145
docs(avaliacao): casos de busca e filtros                       refs #144 #88 #145
```

## 8. Para a pessoa revisar

- Abra o Historico e digite no campo de busca. A lista so deve mudar depois de uma pausa curta;
  apagar o texto deve voltar a lista completa.
- Busque por um termo que so exista na observacao e outro que so exista no local. Confira que os
  dois acham a nota certa.
- Escolha uma categoria, depois um mes e depois um intervalo. Confira que os tres filtros
  aparecem como chips e que a lista e a interseccao deles.
- Remova um chip de cada vez e depois toque em "Limpar tudo". Confira que os demais filtros
  continuam ao remover um e que tudo volta ao padrao no "Limpar tudo".
- Escolha um intervalo com a data final antes da inicial e confira a mensagem e o botao Aplicar
  desabilitado.
- Alterne "Mais recentes" e "Maior valor" e confira que os valores descem na segunda opcao e que
  nao aparecem cabecalhos de data enganosos.
- Role a lista, remova um chip e confira que a posicao nao salta para o topo.
- Confira que os chips nao aparecem quando nao ha filtro e que o estado vazio muda de mensagem
  quando ha filtro sem resultado.
