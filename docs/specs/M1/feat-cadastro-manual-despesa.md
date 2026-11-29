# Spec — `feat/cadastro-manual-despesa`

| | |
|---|---|
| Fase | M1 · Prioridade P0 · Tamanho M |
| Depende de | `feat/navegacao-inferior` (já na `main`) |
| Épico | — |
| Issues | M1.13, M1.14 |
| Adequado para | Copilot sozinho, ou ZCode. A extração do formulário é mecânica, e o validador tem a tabela de casos pronta. |

## 1. Resultado esperado

Dá para cadastrar uma despesa sem escanear nada, pelo formulário em branco, inclusive quando a IA
falha. A validação do formulário vive numa classe pura, testada.

## 2. Contexto

Hoje a única porta de entrada é o scanner. Se a IA falhar, se o aparelho estiver sem internet ou
se o usuário só quiser registrar algo sem nota, não há caminho. Este branch também arruma a
base para a edição (M1): o formulário deixa de ser a tela de revisão e passa a ser um composable
reutilizável.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseScreen.kt`: o formulário
   atual e os botões.
2. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseViewModel.kt`:
   `ReviewFormState`, `saveExpense` e a validação com `if` em sequência.
3. `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt`: a conversão de dinheiro.
4. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt`: o bloco do total do mês,
   onde entra o botão novo.
5. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt`: como a revisão é aberta.

**Estado atual:** o formulário está dentro de `ReviewExpenseScreen`. A validação está dentro de
`saveExpense`, no ViewModel, e aceita valor zero.

## 3. Decisões já tomadas

- O estado do formulário se chama `ExpenseFormState` e mora em `ui/screens/review/`, junto do
  composable `ExpenseForm`. O pacote não é renomeado neste branch.
- A validação fica em `ExpenseFormValidator`, classe pura, sem import de Compose nem de Android.
- Valor zero passa a ser recusado.
- A entrada manual abre a mesma tela de revisão, sem recibo. O título muda conforme a origem.

## 4. Tarefas

### M1.13 — Formulário reutilizável, validador e botão de entrada manual

- **O que:** tirar o formulário da tela de revisão, criar o validador puro e o botão "Adicionar
  manualmente" na Home.
- **Arquivos:** criar `ui/screens/review/ExpenseForm.kt` e
  `ui/screens/review/ExpenseFormValidator.kt`; criar
  `app/src/test/java/com/oncheck/app/ui/screens/review/ExpenseFormValidatorTest.kt`; alterar
  `ui/screens/review/ReviewExpenseScreen.kt`, `ReviewExpenseViewModel.kt`,
  `ui/screens/home/HomeScreen.kt`, `ui/navigation/NavGraph.kt` e `res/values/strings.xml`.
- **Como:**
  1. Renomeie `ReviewFormState` para `ExpenseFormState`, com os mesmos campos: `merchantName`
     (`String`), `amount` (`String`, o que o usuário digitou), `date` (`String` no formato ISO
     `yyyy-MM-dd`), `category` (`ExpenseCategory`) e `notes` (`String`).
  2. O composable, em `ExpenseForm.kt`. Ele só desenha e repassa a mudança:

     ```kotlin
     @Composable
     fun ExpenseForm(
         form: ExpenseFormState,
         categories: List<ExpenseCategory>,
         onChange: (ExpenseFormState) -> Unit,
         modifier: Modifier = Modifier,
     )
     ```

     Campos: estabelecimento, valor, data, seletor de categoria (o `DropdownMenu` que já existe) e
     observações. Sem botões: quem usa o formulário decide as ações.
  3. `ReviewExpenseScreen` passa a usar `ExpenseForm`. O título é `review_title` quando veio de
     um recibo e `review_new_title`, "Nova despesa", quando não veio.
  4. O validador, em `ExpenseFormValidator.kt`:

     ```kotlin
     sealed interface ExpenseFormResult {
         data class Valid(
             val merchantName: String,
             val amountCents: Long,
             val date: Long,
             val category: ExpenseCategory,
             val notes: String?,
         ) : ExpenseFormResult

         data class Invalid(val message: String) : ExpenseFormResult
     }

     object ExpenseFormValidator {
         /** Converte a data ISO para epoch millis à meia-noite de [zone]. */
         fun validate(
             form: ExpenseFormState,
             zone: ZoneId = ZoneId.systemDefault(),
         ): ExpenseFormResult
     }
     ```

     Regras, avaliadas nesta ordem:

     | Condição | Resultado |
     |---|---|
     | `merchantName` só com espaços | `Invalid("Informe o nome do estabelecimento.")` |
     | `MoneyFormatter.parseToCents(amount)` é `null`, `0` ou negativo | `Invalid("Informe um valor válido.")` |
     | `date` não é uma data ISO válida | `Invalid("Informe uma data válida no formato AAAA-MM-DD.")` |
     | Nenhuma das anteriores | `Valid`, com `merchantName` sem espaços nas pontas e `notes` nulo se ficou vazio |

  5. `ReviewExpenseViewModel.saveExpense` chama o validador. Em `Invalid`, publica
     `UiState.Error(mensagem)`. Em `Valid`, salva a despesa com os campos do resultado.
  6. Na Home, logo abaixo do bloco do total do mês, um `OutlinedButton` com o texto
     "Adicionar manualmente" (recurso `home_add_manually`). `HomeScreen` ganha o parâmetro
     `onAddManually: () -> Unit`.
  7. Em `NavGraph.kt`, na aba Despesas: `onAddManually = { navController.navigate(ReviewRoute) }`,
     sem gravar nada no `savedStateHandle`. A revisão, sem recibo, abre em branco.
- **Critérios de aceitação:**
  - [ ] `ExpenseFormValidatorTest` cobre as três linhas da tabela, mais um caso `Valid`, e passa.
  - [ ] Uma despesa criada sem escanear aparece na lista com os valores digitados.
  - [ ] Salvar com valor `0`, `0,00` ou `-5` é recusado com a mensagem da tabela.
  - [ ] `grep -rn "ReviewFormState" app/src` não retorna nada.
  - [ ] `./gradlew :app:testDebugUnitTest :app:assembleDebug` passam.
- **Verificação:** os dois comandos e o grep. No aparelho: cadastre uma despesa à mão com valor
  `12,50` e confira `R$ 12,50` na lista.
- **Não fazer:** DatePicker, máscara no campo de valor e campos de confiança:
  `feat/ia/revisao-inteligente`. Editar despesa: `feat/editar-excluir-despesa`.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M1.14 — Saída manual quando a IA falha

- **O que:** oferecer "Preencher manualmente" na tela de erro do scanner.
- **Arquivos:** alterar `ui/screens/scanner/ScannerScreen.kt`, `ui/navigation/NavGraph.kt`,
  `res/values/strings.xml`.
- **Como:**
  1. `ScannerScreen` ganha o parâmetro `onManualEntry: () -> Unit`.
  2. No ramo `is UiState.Error`, depois do botão "Tentar novamente", um `TextButton` com o texto
     "Preencher manualmente" (recurso `scanner_fill_manually`).
  3. Em `NavGraph.kt`, no destino do scanner: `onManualEntry = { navController.navigate(ReviewRoute) }`.
- **Critérios de aceitação:**
  - [ ] Com o aparelho em modo avião, escanear uma nota leva à tela de erro, e o botão novo abre
    o formulário em branco.
  - [ ] O formulário aberto por esse caminho salva normalmente.
  - [ ] O mesmo funciona sem a chave da IA configurada.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: modo avião, e depois com a chave
  removida do `local.properties` (a pessoa faz isso; o ZCode não mexe no arquivo).
- **Não fazer:** pré-preencher o formulário com dados parciais. O modo offline que lê a nota é
  `feat/ia/pipeline-hibrido`.

## 5. Fora do escopo

- Editar e excluir: `feat/editar-excluir-despesa`, que reaproveita `ExpenseForm` e o validador.
- Seletor de data e máscara de valor: `feat/ia/revisao-inteligente`.
- Leitura da nota sem internet: `feat/ia/pipeline-hibrido`.

## 6. Pegadinhas

- `ExpenseFormValidator` não pode importar `android.*` nem `androidx.compose.*`, senão o teste
  deixa de rodar como teste unitário simples.
- `ExpenseFormState` fica num arquivo sem import de Compose, para o validador e o teste
  dependerem só dele.
- A revisão descobre se veio de um recibo pelo `initialReceipt`. Nulo significa formulário em
  branco. Não acrescente um booleano no `savedStateHandle` para isso.
- `LocalDate.parse` lança exceção para data inválida. Envolva com `runCatching`.
- O botão "Adicionar manualmente" fica no conteúdo da Home, não na barra de navegação.

## 7. Commits sugeridos

```text
refactor(ui): extrair ExpenseForm da tela de revisao
feat(ui): validador puro do formulario de despesa
test(ui): cobrir ExpenseFormValidator
feat(ui): cadastrar despesa sem escanear
feat(scanner): preencher manualmente quando a analise falha
```

## 8. Para a pessoa revisar

- Pelo botão "Adicionar manualmente", cadastre uma despesa completa e veja na lista.
- Tente salvar com estabelecimento vazio, com valor `abc` e com valor `0`.
- Em modo avião, escaneie uma nota e use o caminho manual.
- Escaneie uma nota com internet e confirme que o título volta a ser "Revisar despesa".
