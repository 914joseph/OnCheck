# Spec — `feat/detalhe-despesa-itens`

| | |
|---|---|
| Fase | M3 · Prioridade P1 · Tamanho P |
| Depende de | `feat/despesas/itens-da-nota` (M2.25) e `feat/editar-excluir-despesa`, as duas na `main`. A primeira entra pelo PR #233: não comece antes do merge. |
| Épico | Despesas e dashboard |
| Issues | M3.16 (no GitHub: #234) |
| Adequado para | ZCode com a pessoa no loop. É uma seção nova dentro do detalhe, e a pessoa testa no emulador logo depois da entrega. |

## 1. Resultado esperado

Quem abre o detalhe de uma despesa vê os itens guardados, cada um com nome, quantidade, valor
unitário e subtotal, e a soma deles. Despesa sem itens continua igual a hoje.

## 2. Contexto

`feat/despesas/itens-da-nota` (M2.25) guarda os itens da despesa e `feat/ia/itens-da-nota` (M2.26)
os preenche na revisão, mas os itens só aparecem no formulário de criação e no de edição. Depois
de salvar, quem abre a despesa não vê o que foi comprado. Em 2026-12-05 a pessoa escaneou uma
nota, salvou e procurou os itens no detalhe sem encontrar. Este branch mostra a lista no detalhe,
só para leitura; editar continua em "Editar despesa".

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/detail/ExpenseDetailScreen.kt` e
   `ExpenseDetailViewModel.kt`: a coluna do detalhe, que hoje não rola, e o `uiState`, que já vem
   de `repository.observeExpense(id)`.
2. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseForm.kt`: a seção "Itens" do
   formulário (`ItemsSection`, `ItemRow`), cujo desenho este branch reaproveita.
3. `app/src/main/java/com/oncheck/app/domain/model/ExpenseItem.kt`, `QuantityFormatter.kt` e
   `MoneyFormatter.kt`: `subtotalCents`, `totalCents` e a formatação.
4. `app/src/main/java/com/oncheck/app/data/repository/ExpenseRepositoryImpl.kt`: `observeExpense`
   já entrega `items` ordenados por `position`.
5. `app/src/main/res/values/strings.xml`: as strings `review_items_*` e `review_item_*`, criadas
   em M2.25.
6. `docs/specs/M2/feat-despesas-itens-da-nota.md`: o contrato da seção de itens (subtotal, soma
   de referência, quantidade fracionária).
7. `docs/AVALIACAO.md`: os casos AV-53 a AV-55.

**Estado atual:** `ExpenseDetailScreen` mostra foto, valor, data, categoria e observações numa
`Column` sem `verticalScroll`. `Expense.items` já chega preenchido no `uiState` do detalhe, mas a
tela não o usa. No formulário, as linhas de item e o rodapé da soma são composables privados de
`ExpenseForm.kt`.

## 3. Decisões já tomadas

- O detalhe é só leitura. Adicionar, editar e remover itens continuam no formulário, pelo lápis
  da barra superior.
- Despesa sem itens não mostra a seção: nem o título "Itens", nem a soma, nem texto de lista
  vazia. A tela fica igual à de hoje.
- Cada item mostra o mesmo que no formulário: nome, `quantidade × valor unitário` e subtotal. A
  soma e o aviso de que é referência são os mesmos do formulário.
- A soma dos itens continua sendo referência: o "Valor" do topo é o total da nota e não muda.
- Sem migration e sem consulta nova: os itens já vêm em `Expense.items`.
- As strings são as mesmas do formulário. Nenhuma string nova, a menos que a revisão peça.
- A tela passa a rolar: uma nota pode ter dezenas de itens.

## 4. Tarefas

### M3.16 — Mostrar os itens no detalhe da despesa

- **O que:** acrescentar ao detalhe da despesa a lista dos itens guardados, com subtotal e soma.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/ui/common/ExpenseItems.kt`; alterar
  `ui/screens/detail/ExpenseDetailScreen.kt`, `ui/screens/review/ExpenseForm.kt` e
  `docs/AVALIACAO.md`.
- **Como:**
  1. Em `ui/common/ExpenseItems.kt`, crie o desenho que as duas telas passam a compartilhar:

     ```kotlin
     @Composable
     fun ExpenseItemTexts(item: ExpenseItem, modifier: Modifier = Modifier)

     @Composable
     fun ExpenseItemsTotal(items: List<ExpenseItem>)

     @Composable
     fun ExpenseItemsSection(items: List<ExpenseItem>)
     ```

     - `ExpenseItemTexts`: a `Column` que hoje está em `ItemRow`, com o nome (`bodyLarge`),
       `review_item_quantity_price` (`QuantityFormatter.format` e `MoneyFormatter.format`;
       `bodySmall`, `onSurfaceVariant`) e `review_item_subtotal` (`bodyMedium`).
     - `ExpenseItemsTotal`: `HorizontalDivider`, `review_items_sum` com
       `ExpenseItem.totalCents` (`titleSmall`) e `review_items_sum_hint` (`bodySmall`,
       `onSurfaceVariant`).
     - `ExpenseItemsSection`: `Column` com `spacedBy(8.dp)`, o título `review_items_title`
       (`titleMedium`), uma `ExpenseItemTexts` por item, na ordem da lista, e `ExpenseItemsTotal`.

  2. Em `ExpenseForm.kt`, `ItemRow` passa a usar `ExpenseItemTexts(item, Modifier.weight(1f))` ao
     lado dos botões de lápis e lixeira, e o rodapé de `ItemsSection` passa a chamar
     `ExpenseItemsTotal`. O formulário mostra exatamente o que mostrava.
  3. Em `ExpenseDetailScreen.kt`, a `Column` do conteúdo ganha
     `verticalScroll(rememberScrollState())`. Não use `LazyColumn`: a lista não começa no topo da
     tela.
  4. Depois de observações, dentro do `is UiState.Success`, chame
     `ExpenseItemsSection(state.data.items)` só quando a lista não for vazia.
  5. Não trate toque no item: o detalhe não edita.
  6. Em `docs/AVALIACAO.md`, acrescente na seção 5.2 o caso AV-56 ("Abra o detalhe de uma despesa
     com itens e de outra sem itens." / "A primeira lista os itens com quantidade, valor unitário,
     subtotal e a soma; a segunda não mostra a seção Itens.") e, no checklist da seção 8, "Abri no
     detalhe os itens de uma despesa.".

  Casos para conferir na tela:

  | Despesa | O que o detalhe mostra |
  |---|---|
  | Sem itens | Igual a hoje: sem "Itens" e sem soma |
  | 2 × R$ 21,50 e 5 × R$ 4,00 | "2 × R$ 21,50", "Subtotal: R$ 43,00", "5 × R$ 4,00", "Subtotal: R$ 20,00", "Soma dos itens: R$ 63,00" e o aviso |
  | 1,5 × R$ 9,99 | "1,5 × R$ 9,99" e "Subtotal: R$ 14,99" |
  | Soma diferente do valor da nota | A soma aparece como está; o "Valor" do topo continua o da nota |
  | Dez itens | A tela rola até o último item e a soma aparece no fim |
  | Item removido em "Editar despesa" | Ao voltar, o detalhe mostra a lista nova, sem reabrir o app |

- **Critérios de aceitação:**
  - [ ] O detalhe de uma despesa com itens mostra cada um com nome, quantidade, valor unitário e
    subtotal, na ordem cadastrada.
  - [ ] O detalhe mostra a soma dos itens e o aviso de que a soma é referência; o "Valor" do topo
    não muda.
  - [ ] O detalhe de uma despesa sem itens não mostra a seção.
  - [ ] Depois de editar os itens em "Editar despesa" e voltar, o detalhe mostra a lista
    atualizada.
  - [ ] Com muitos itens, a tela rola e a soma aparece no fim, sem corte.
  - [ ] O formulário continua com a mesma aparência e com lápis e lixeira em cada item.
  - [ ] Nenhum texto novo fora de `strings.xml`; nenhuma regra de negócio dentro de composable.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck`. No emulador
  (ZCode), com o APK do branch instalado: escanear `alimentacao.png`, salvar, abrir o detalhe e
  capturar os três itens e a soma; abrir uma despesa manual sem itens e capturar que não há
  seção; entrar em "Editar despesa", remover um item, salvar e capturar o detalhe ao voltar;
  adicionar dez itens numa despesa, rolar até o fim e capturar a soma. Ao terminar, deixar o APK
  do branch instalado, para a pessoa testar.
- **Não fazer:** editar itens no detalhe; mostrar itens na lista, no dashboard ou no CSV;
  calcular ou alterar o valor da nota a partir dos itens; mudar o formulário além de passar a
  usar os composables compartilhados; criar `LazyColumn`.

## 5. Fora do escopo

- Editar itens fora do formulário de edição.
- Itens na lista, no dashboard e na exportação: `feat/exportar-csv` (M3.13) e M6.
- Aviso quando a despesa salva cai fora do mês selecionado: não é deste branch e ainda não tem
  issue.
- Local no detalhe: `feat/gps-localizacao` (M3.9), cuja spec vem depois deste branch.

## 6. Pegadinhas

- A `Column` do detalhe hoje não rola. Sem `verticalScroll`, uma nota com muitos itens corta a
  soma.
- `Expense.items` chega vazio na lista (`observeExpenses` não carrega itens) e cheio em
  `observeExpense`. Use o do `uiState` do detalhe; não procure a despesa na lista.
- Os composables que saem de `ExpenseForm.kt` são privados: só os três novos de `ui/common` são
  públicos. `ItemsSection` e `ItemEditorDialog` continuam privados do formulário.
- Formate a quantidade com `QuantityFormatter.format`: `BigDecimal` com escalas diferentes não é
  igual.
- O ktlint quebra cadeias de quatro chamadas ou mais (`chain-method-continuation`); use variável
  intermediária.
- As strings de item têm o prefixo `review_` porque nasceram no formulário. Reaproveitá-las é
  intencional; renomear é mudança sem requisito.
- Um build feito da `main` antes do PR #233 entrar não abre o banco do emulador se ele já estiver
  na versão 6. Não instale esse build lá.

## 7. Commits sugeridos

```text
docs(spec): itens no detalhe da despesa                          refs #234
feat(detalhe): mostrar os itens da despesa                       refs #234
docs(avaliacao): caso dos itens no detalhe                       refs #234
```

## 8. Para a pessoa revisar

- Escaneie uma nota com produtos, salve e abra o detalhe: os itens aparecem abaixo das
  observações, com subtotal e soma.
- Abra uma despesa antiga, sem itens: a tela tem que estar igual à de antes.
- Em "Editar despesa", remova um item e salve: o detalhe atualiza ao voltar.
- Onde um erro passaria despercebido: o "Valor" do topo mudando junto com a soma dos itens.
