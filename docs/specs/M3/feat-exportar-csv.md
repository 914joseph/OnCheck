# Spec — `feat/exportar-csv`

| | |
|---|---|
| Fase | M3 · Prioridade P2 · Tamanho P |
| Depende de | `feat/busca-e-filtros` (já na `main`, PR #239) |
| Épico | Despesas e dashboard |
| Issues | M3.13 (#146), M3.14 (#147) |
| Adequado para | Copilot sozinho na implementação e nos testes; abertura no Excel em português e conferência no emulador ficam com o ZCode/pessoa. |

## 1. Resultado esperado

Quem está no Histórico pode exportar exatamente a lista filtrada e ordenada em um arquivo CSV
pelo Storage Access Framework, com BOM UTF-8, separador `;` e valores e datas em pt-BR, pronto
para abrir no Excel em português.

## 2. Contexto

O Histórico já permite buscar por estabelecimento, observação e local, filtrar por categoria e
período e ordenar por data ou valor (`feat/busca-e-filtros`). Para analisar ou arquivar esses dados
em uma planilha sem depender de servidor, a seção M3 do roadmap pede a exportação da lista
filtrada em CSV com BOM UTF-8 e separador `;`.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/history/HistoryScreen.kt` e
   `HistoryViewModel.kt`: a barra superior, o `uiState` com `ExpenseHistoryItem`, o `filterState`
   e o fluxo atual de filtros e ordenação.
2. `app/src/main/java/com/oncheck/app/domain/model/Expense.kt`, `ExpenseCategory.kt`,
   `ExpenseSource.kt`, `ExpenseLocation.kt` e `ExpenseHistory.kt`: os campos de `Expense` que
   entram na exportação e como a ordenação já é aplicada.
3. `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt`: `formatPlain` para valores
   monetários em pt-BR com vírgula decimal.
4. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeViewModel.kt` e `HomeScreen.kt`: padrão
   de `UiState` de ação única (`MutableStateFlow<UiState<Unit>?>`, `consume...`) e `SnackbarHost`.
5. `app/src/main/java/com/oncheck/app/di/DatabaseModule.kt`: `RepositoryModule` onde interfaces
   de `domain/repository` são ligadas às implementações de `data` com `@Binds`.
6. `app/src/main/res/values/strings.xml`: onde ficam todos os textos exibidos.
7. `app/src/test/java/com/oncheck/app/ui/screens/history/HistoryViewModelTest.kt`: padrão de
   testes do `HistoryViewModel`.
8. `docs/ROADMAP.md`, seção M3 (`feat/exportar-csv`).
9. `docs/AVALIACAO.md`, caso AV-25.

**Estado atual:** `HistoryScreen` exibe os filtros e a lista em `UiState.Success`, sem ação de
exportação nem `SnackbarHost`. `HistoryViewModel` expõe `uiState` (`UiState<List<ExpenseHistoryItem>>`)
já filtrado e ordenado conforme os critérios ativos. Não há gerador nem escritor de CSV no projeto,
e não há migration pendente.

## 3. Decisões já tomadas

- O gerador de CSV (`ExpenseCsvExporter`) é código puro em `domain/model`, sem dependência do
  Android, e recebe `zoneId: ZoneId = ZoneId.systemDefault()` para datas determinísticas nos testes.
- Codificação e formato para Excel em português:
  - prefixo BOM UTF-8 (`\uFEFF`, que em UTF-8 gera os bytes `EF BB BF`);
  - separador de colunas `;`;
  - quebra de linha CRLF (`\r\n`, padrão RFC 4180);
  - escape RFC 4180: se o campo contém `"`, `;`, `\n` ou `\r`, envolve em aspas duplas `"..."` e
    duplica cada `"` interno (`""`);
  - cabeçalho: `Data;Estabelecimento;Categoria;Valor (R$);Local;Observações;Origem`;
  - colunas por despesa:
    - `Data`: `dd/MM/yyyy` no `zoneId` informado;
    - `Estabelecimento`: `expense.merchantName`;
    - `Categoria`: `expense.category.label`;
    - `Valor (R$)`: `MoneyFormatter.formatPlain(expense.amountCents)` (formato pt-BR com vírgula
      decimal e sem `R$`, para o Excel reconhecer como número);
    - `Local`: `expense.location?.address.orEmpty()`;
    - `Observações`: `expense.notes.orEmpty()`;
    - `Origem`: `"Escaneada"` para `ExpenseSource.SCANNED` e `"Manual"` para `ExpenseSource.MANUAL`.
- A lista exportada é exatamente a lista filtrada e ordenada exibida na tela no momento
  (`ExpenseHistoryItem.ExpenseItem` de `uiState`), preservando filtros e ordenação ativos.
- Lista vazia no gerador produz somente a linha de cabeçalho (com BOM UTF-8).
- Na UI, o botão de exportar na `TopAppBar` fica desabilitado quando não há despesas na lista
  filtrada ou enquanto uma exportação está em andamento.
- O destino do arquivo é escolhido via Storage Access Framework (`ActivityResultContracts.CreateDocument("text/csv")`),
  com nome sugerido `despesas-YYYY-MM-DD.csv`.
- Cancelar o seletor (`uri == null`) não grava arquivo nem exibe erro.
- A escrita no `Uri` passa por uma interface `CsvWriter` em `domain/repository` implementada por
  `ContentResolverCsvWriter` em `data/local` rodando em `Dispatchers.IO`, mantendo o
  `HistoryViewModel` testável na JVM.
- Sem migration e sem nova permissão de armazenamento (o SAF dispensa permissões).

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M3.13 — Exportar a lista filtrada em CSV

- **O que:** criar o gerador de CSV no domínio, a abstração de escrita no `Uri` via SAF e o fluxo de
  exportação na tela de Histórico com feedback por Snackbar.
- **Arquivos:**
  - criar `app/src/main/java/com/oncheck/app/domain/model/ExpenseCsvExporter.kt`;
  - criar `app/src/main/java/com/oncheck/app/domain/repository/CsvWriter.kt`;
  - criar `app/src/main/java/com/oncheck/app/data/local/ContentResolverCsvWriter.kt`;
  - alterar `app/src/main/java/com/oncheck/app/di/DatabaseModule.kt`;
  - alterar `app/src/main/java/com/oncheck/app/ui/screens/history/HistoryViewModel.kt`;
  - alterar `app/src/main/java/com/oncheck/app/ui/screens/history/HistoryScreen.kt`;
  - alterar `app/src/main/res/values/strings.xml`;
  - alterar `app/src/test/java/com/oncheck/app/ui/screens/history/HistoryViewModelTest.kt`;
  - alterar `docs/AVALIACAO.md`.
- **Como:**
  1. Em `ExpenseCsvExporter.kt`, implementar:

     ```kotlin
     object ExpenseCsvExporter {
         fun defaultFileName(date: LocalDate = LocalDate.now()): String

         fun export(
             expenses: List<Expense>,
             zoneId: ZoneId = ZoneId.systemDefault(),
         ): String
     }
     ```

     Começar com `\uFEFF`, escrever o cabeçalho e depois uma linha por despesa usando `\r\n` entre
     linhas, `;` entre colunas e escape de `"`, `;`, `\n` e `\r`.
  2. Em `CsvWriter.kt`, definir:

     ```kotlin
     interface CsvWriter {
         suspend fun write(
             destinationUri: String,
             content: String,
         )
     }
     ```

  3. Em `ContentResolverCsvWriter.kt`, injetar `@ApplicationContext private val context: Context`,
     executar em `Dispatchers.IO`, abrir `context.contentResolver.openOutputStream(Uri.parse(destinationUri))`
     (lançando `IOException` em português se retornar `null`) e gravar `content.toByteArray(Charsets.UTF_8)`.
  4. Em `RepositoryModule` (`di/DatabaseModule.kt`), adicionar `@Binds @Singleton abstract fun bindCsvWriter(...)`.
  5. No `HistoryViewModel`, injetar `csvWriter: CsvWriter`, expor `exportState: StateFlow<UiState<Unit>?>`,
     adicionar `exportCsv(destinationUri: String)` (relançando `CancellationException` e emitindo
     `UiState.Error` em português em qualquer falha de escrita) e `consumeExportState()`.
  6. Na `HistoryScreen`:
     - registrar `rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"))`
       chamando `viewModel.exportCsv(uri.toString())` apenas quando `uri != null`;
     - adicionar `SnackbarHost` ao `Scaffold` e `LaunchedEffect(exportState)` para mostrar
       `history_export_success` ou a mensagem de erro e consumir o estado;
     - adicionar `IconButton` de exportação nas `actions` da `TopAppBar` (com `history_export_csv`),
       habilitado quando há despesas exibidas e `exportState != UiState.Loading`.
  7. Atualizar `HistoryViewModelTest` para cobrir `exportCsv` (lista filtrada/ordenada, sucesso e falha).
  8. Em `docs/AVALIACAO.md`, marcar `AV-25` com `✅` e incluir a exportação no checklist da seção 8.
- **Critérios de aceitação:**
  - [ ] Exporta exatamente a lista filtrada, com cabeçalho e uma linha por despesa.
  - [ ] O arquivo tem BOM UTF-8 e separador `;` e abre corretamente no Excel em português.
  - [ ] Cancelar o seletor não gera arquivo nem erro.
  - [ ] Falha de escrita mostra mensagem em português.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador, filtrar despesas, exportar pelo seletor, cancelar uma vez
  para conferir que não há erro e puxar o arquivo gerado para conferir BOM, `;`, acentos e linhas;
  salvar capturas em `capturas/feat-exportar-csv/`.
- **Não fazer:** exportar em PDF, exportar itens da nota, criar tela separada para exportação ou
  alterar o schema do Room.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M3.14 — Testar o gerador de CSV

- **O que:** criar testes unitários completos para `ExpenseCsvExporter` em
  `app/src/test/java/com/oncheck/app/domain/model/ExpenseCsvExporterTest.kt`.
- **Arquivos:** criar `app/src/test/java/com/oncheck/app/domain/model/ExpenseCsvExporterTest.kt`.
- **Como:**
  Cobrir os casos da tabela abaixo usando `ZoneId.of("America/Sao_Paulo")`:

  | Caso | Entrada | Saída esperada |
  |---|---|---|
  | Lista vazia | `emptyList()` | Apenas BOM UTF-8 + cabeçalho, sem linhas extras |
  | BOM UTF-8 em bytes | Qualquer exportação | Primeiros 3 bytes em UTF-8 são `0xEF, 0xBB, 0xBF` |
  | Aspas duplas | Estabelecimento `Bar "Central"` | Campo vira `"Bar ""Central"""` |
  | Ponto e vírgula | Observação `Pão; queijo` | Campo vira `"Pão; queijo"` |
  | Quebra de linha | Observação `Linha 1\nLinha 2` e `\r\n` | Campo envolvido em `"..."` preservando a quebra |
  | Acentos | `Açúcar & Café`, categoria `Alimentação` | Caracteres acentuados preservados sem corrupção |
  | Valores monetários pt-BR | `5` centavos, `123456` centavos | `0,05` e `1.234,56` |
  | Datas estáveis | Timestamp em `2026-12-07T23:30:00-03:00` | `07/12/2026` no fuso `America/Sao_Paulo` |
  | Campos opcionais e origem | Local/observação nulos vs preenchidos; `SCANNED` e `MANUAL` | Vazios viram `""`; origem vira `Escaneada` / `Manual` |

- **Critérios de aceitação:**
  - [ ] Casos com aspas, ponto e vírgula, quebra de linha e acentos são escapados corretamente.
  - [ ] Valores monetários usam o formato pt-BR com vírgula decimal.
  - [ ] Datas seguem o formato definido na spec e são estáveis.
  - [ ] Lista vazia gera só o cabeçalho.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.ExpenseCsvExporterTest"`
  e depois os três comandos do `AGENTS.md`.
- **Não fazer:** alterar comportamento da UI fora do escopo ou relaxar asserções.
- **Ponto de verificação:** todos os testes unitários, `assembleDebug` e `ktlintCheck` passam.

### Verificação final do branch

```shell
./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck
```

No emulador, com o APK do branch instalado, testar a exportação no Histórico (com filtro ativo e
cancelando o seletor), puxar o CSV gerado via `adb` para validar BOM, `;` e acentos, e deixar o
APK do branch instalado.

## 5. Fora do escopo

- Exportação em PDF (`feat/exportar-pdf`, backlog).
- Exportar itens detalhados da nota (`feat/detalhe-despesa-itens` / futuro).
- Exportação a partir das Configurações (M7.8) ou da Home.
- Compartilhamento direto via Intent `ACTION_SEND` sem arquivo escolhido pelo usuário.

## 6. Pegadinhas

- **Sem BOM UTF-8.** Sem `\uFEFF`, o Excel em português abre UTF-8 como ANSI/Windows-1252 e
  corrompe acentos (`Alimentação`, `Observações`). Confira os bytes `EF BB BF` no teste.
- **Separador errado.** Usar `,` em vez de `;` faz o Excel em português juntar todas as colunas em
  uma só.
- **Símbolo `R$` ou ponto/vírgula invertidos.** `MoneyFormatter.formatPlain` evita texto não numérico
  e mantém a vírgula decimal em pt-BR.
- **Aspas e quebras de linha sem escape.** Aspas simples dentro do texto sem dobrar (`""`) ou
  quebras `\n`/`\r` fora de aspas quebram o número de colunas na planilha.
- **Fuso horário nos testes.** Passar `ZoneId` explícito em `ExpenseCsvExporter.export` evita falhas
  quando o CI roda em UTC e a máquina local em `America/Sao_Paulo`.
- **Cancelamento no SAF.** `CreateDocument` devolve `null` quando a pessoa volta sem escolher local;
  não trate `null` como erro.

## 7. Commits sugeridos

```text
docs(spec): spec do branch feat/exportar-csv              refs #146 #147
feat(history): exportar lista filtrada em CSV pelo SAF   refs #146
test(domain): cobrir gerador de CSV em casos de borda    refs #147
docs(avaliacao): marcar caso AV-25 de exportacao CSV     refs #146
```

## 8. Para a pessoa revisar

- No Histórico, aplique um filtro (busca, categoria ou período) e toque no ícone de exportar na
  barra superior; cancele o seletor do Android e confira que nenhum erro aparece.
- Toque em exportar novamente, salve o `.csv` e confira o aviso de confirmação.
- Abra o arquivo `.csv` no Excel em português (ou confira no editor) e verifique que os acentos
  (`Alimentação`, `Observações`, nomes com acento), as datas `dd/MM/yyyy`, os valores com vírgula
  decimal e as colunas separadas por `;` abrem corretamente e correspondem exatamente aos filtros
  ativos.
