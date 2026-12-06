# Spec — `feat/despesas/itens-da-nota`

| | |
|---|---|
| Fase | M2 · Prioridade P1 · Tamanho M |
| Depende de | `feat/cadastro-manual-despesa` (já na `main`) |
| Épico | Despesas |
| Issues | M2.25 (no GitHub: #99) |
| Adequado para | Copilot sozinho, depois de ler o formulário e a persistência atuais. A tarefa não depende de IA nem de aparelho para compilar, mas a tela precisa ser conferida no emulador. |

## 1. Resultado esperado

O usuário adiciona, edita, remove e salva itens com nome, quantidade fracionária e valor unitário
em qualquer despesa, vê o subtotal de cada item e a soma de referência, e reencontra os itens ao
editar a despesa.

## 2. Contexto

O formulário de despesa tem só os campos gerais da nota. Uma compra de mercado, farmácia ou
material de construção não pode ser detalhada, e a IA que vai extrair os itens (M2.26) não tem
onde entregá-los. Este branch cria o modelo, a persistência e a seção de itens; o branch seguinte
preenche a mesma seção a partir do recibo. A seção 2 do roadmap fixa que a soma dos itens é
referência e não substitui o total da nota.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseForm.kt`: os campos atuais, a
   validação visual e o padrão de `onChange(form.copy(...))`.
2. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseFormState.kt` e
   `ExpenseFormValidator.kt`: o estado e a conversão para centavos e data.
3. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseViewModel.kt` e
   `ExpenseEditViewModel.kt`: criação, revisão e edição de despesa.
4. `app/src/main/java/com/oncheck/app/domain/model/Expense.kt` e
   `MoneyFormatter.kt`: modelo de domínio e dinheiro em centavos.
5. `app/src/main/java/com/oncheck/app/data/local/ExpenseEntity.kt`, `ExpenseDao.kt`,
   `AppDatabase.kt` e `di/DatabaseModule.kt`: entidade, migration e registro no Hilt.
6. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt` e
   `app/src/test/java/com/oncheck/app/data/repository/ExpenseRepositoryImplTest.kt`: o padrão de
   teste de persistência.
7. `docs/ROADMAP.md`: seção "Itens da despesa" e as decisões de Room e dinheiro da seção 2.

**Estado atual:** `Expense` não tem itens; `ExpenseFormState` tem cinco campos; o formulário
salva a despesa em uma única tabela. `MoneyFormatter` já converte texto em centavos e a versão do
banco é 5.

## 3. Decisões já tomadas

- Quantidade é `BigDecimal` no domínio, não `Double`; o valor unitário é `Long` em centavos. A
  persistência guarda a quantidade como texto normalizado, para não perder a fração.
- O subtotal é a quantidade multiplicada pelo valor unitário, arredondada para o centavo mais
  próximo com `RoundingMode.HALF_UP`.
- Itens ficam em uma tabela própria (`expense_items`), ligados por `expenseId`, com `position`
  para preservar a ordem. Não há FK física nesta fase para não mudar o comportamento da exclusão
  lógica; a exclusão física não existe no app.
- `Expense` ganha `items: List<ExpenseItem> = emptyList()`. A lista continua vazia nos fluxos que
  não precisam dela.
- O valor total da nota é independente da soma dos itens. Divergência não bloqueia o salvamento.
- Um item só existe se tiver nome não vazio, quantidade maior que zero e valor unitário maior
  que zero. O diálogo impede confirmar item inválido.

## 4. Tarefas

### M2.25 — Adicionar, editar e remover itens da despesa

- **O que:** criar o modelo e a persistência dos itens e mostrar a seção "Itens" no formulário
  usado na revisão e na edição.
- **Arquivos:** criar
  `app/src/main/java/com/oncheck/app/domain/model/ExpenseItem.kt`,
  `app/src/main/java/com/oncheck/app/domain/model/QuantityFormatter.kt`,
  `app/src/main/java/com/oncheck/app/data/local/ExpenseItemEntity.kt`,
  `app/src/main/java/com/oncheck/app/data/local/ExpenseItemDao.kt`,
  `app/src/test/java/com/oncheck/app/domain/model/ExpenseItemTest.kt`,
  `app/src/test/java/com/oncheck/app/domain/model/QuantityFormatterTest.kt`; alterar
  `domain/model/Expense.kt`, `data/local/ExpenseEntity.kt`, `data/local/AppDatabase.kt`,
  `di/DatabaseModule.kt`, `data/repository/ExpenseRepositoryImpl.kt`,
  `ui/screens/review/ExpenseFormState.kt`, `ui/screens/review/ExpenseFormValidator.kt`,
  `ui/screens/review/ExpenseForm.kt`, `ui/screens/review/ReviewExpenseViewModel.kt`,
  `ui/screens/review/ExpenseEditViewModel.kt`, `res/values/strings.xml`,
  `app/src/test/java/com/oncheck/app/ui/screens/review/ExpenseFormValidatorTest.kt`,
  `app/src/test/java/com/oncheck/app/data/repository/ExpenseRepositoryImplTest.kt`,
  `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`.
- **Como:**
  1. O modelo puro, em `ExpenseItem.kt`:

     ```kotlin
     data class ExpenseItem(
         val id: String = UUID.randomUUID().toString(),
         val name: String,
         val quantity: BigDecimal,
         val unitPriceCents: Long,
     ) : Serializable {
         val subtotalCents: Long

         companion object {
             fun totalCents(items: List<ExpenseItem>): Long
         }
     }
     ```

     O construtor rejeita nome em branco, quantidade menor ou igual a zero e valor unitário menor
     ou igual a zero, com mensagens em português. `subtotalCents` usa
     `quantity * unitPriceCents`, `setScale(0, RoundingMode.HALF_UP)` e `longValueExact()`.
     Também rejeita, com mensagem em português, o item cujo subtotal arredondado não cabe em
     `Long`: sem esse limite, uma quantidade muito grande transborda e derruba a tela.

  2. `QuantityFormatter` (domínio puro) aceita `6`, `1,5` e `0.25`, rejeita vazio, zero,
     negativo, texto e mais de um separador decimal. `format` remove zeros à direita e usa
     vírgula: `1.50` vira `1,5`.

     | Entrada | `parse` | `format` |
     |---|---|---|
     | `"6"` | `6` | `6` |
     | `"1,5"` | `1.5` | `1,5` |
     | `"0.25"` | `0.25` | `0,25` |
     | `"0"` | `null` | — |
     | `"-1"` | `null` | — |
     | `"abc"` | `null` | — |
     | `"1,2,3"` | `null` | — |

  3. `Expense` ganha `items: List<ExpenseItem> = emptyList()`.

  4. Persistência: `ExpenseItemEntity` com `id`, `expenseId`, `name`, `quantity` (TEXT),
     `unitPriceCents`, `position`, índice em `expenseId`. `ExpenseItemDao` tem
     `observeByExpense`, `findByExpense`, `insertAll` e `deleteByExpense`. Suba o banco para a
     versão 6, crie `MIGRATION_5_6` com a tabela e o índice, exporte o schema 6 e registre a
     migration em `DatabaseModule`.

  5. `ExpenseRepositoryImpl` recebe o novo DAO. `saveExpense` grava a despesa e os itens na mesma
     `withTransaction`. `updateExpense` substitui os itens pelos da lista recebida (inclusive
     apaga todos quando ela vier vazia). `getExpense` e `observeExpense` devolvem os itens
     ordenados por `position`; `observeExpenses` pode continuar sem carregá-los.

  6. `ExpenseFormState` ganha `items: List<ExpenseItem> = emptyList()`. `ExpenseFormValidator`
     devolve a lista em `Valid`, e os dois ViewModels preenchem a lista ao carregar uma despesa ou
     um recibo e a repassam para `Expense`, sem alterar o total.

  7. Na seção depois de Observações, em `ExpenseForm`:
     - cabeçalho "Itens" e botão com ícone `+` e texto "Adicionar item";
     - lista de itens com nome, `quantidade × valor unitário`, subtotal, ícone de lápis
       (`contentDescription` "Editar item") e ícone de lixeira ("Remover item"). O lápis abre o
       mesmo diálogo preenchido; a lixeira remove só aquele item;
     - texto com a soma dos subtotais, deixando claro que é referência e não substitui o total;
     - diálogo com nome, quantidade (teclado decimal), valor unitário (mesma máscara de centavos
       de `MoneyFormatter`), prévia do subtotal, Cancelar e Confirmar. Confirmar fica desabilitado
       se o item for inválido. Ao editar, preserve o `id` do item.

  8. Todos os textos novos vão para `strings.xml`. Nenhuma regra de negócio no composable: o
     cálculo e a validação ficam em `ExpenseItem` e `QuantityFormatter`.

- **Critérios de aceitação:**
  - [ ] É possível adicionar vários itens, editar um existente e remover o item escolhido.
  - [ ] Nome, quantidade fracionária e valor unitário ficam preenchidos corretamente ao editar.
  - [ ] Subtotais e soma dos itens são calculados a partir da quantidade e do valor unitário.
  - [ ] Itens persistem ao salvar e reaparecem ao reabrir a despesa para edição.
  - [ ] O formulário manual sem itens continua podendo ser salvo, e divergência entre a soma dos
    itens e o total da nota não bloqueia o salvamento.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck`.
  Testes obrigatórios: `ExpenseItemTest` e `QuantityFormatterTest`; casos de persistência em
  `ExpenseRepositoryImplTest`; migration 5 → 6 em `MigrationTest`; itens preservados em
  `ExpenseFormValidatorTest`. No emulador: cadastrar uma despesa manual com dois itens, editar a
  quantidade de um, remover o outro, salvar, abrir o detalhe e editar de novo; conferir subtotais,
  soma e persistência.
- **Não fazer:** alterar `amountCents` a partir dos itens, exigir que a soma coincida com o total,
  mostrar itens no detalhe da despesa (fora do escopo) ou impor item em toda despesa.

## 5. Fora do escopo

- Extrair itens da nota com IA: `feat/ia/itens-da-nota` (M2.26).
- Mostrar a lista de itens no detalhe: `feat/detalhe-despesa-itens` (M3.16). Exportar itens ou
  usá-los no dashboard: outra entrega.
- Rolagem da tela de edição quando os itens a fazem passar do fim da tela:
  `fix/editar-despesa-rolagem` (M0.24).
- Editar a foto ou o texto do recibo: `feat/ia/revisao-inteligente`.

## 6. Pegadinhas

- `BigDecimal("1.50")` e `BigDecimal("1.5")` não são iguais com `==`; normalize com
  `stripTrailingZeros()` antes de comparar ou formatar.
- Não use `Double` para quantidade nem para dinheiro. A multiplicação de quantidade fracionária
  pelo valor unitário precisa arredondar para centavos.
- A migration precisa criar o índice com o nome que o Room espera
  (`index_expense_items_expenseId`) e exportar o schema 6; sem isso o teste de migration falha.
- `ExpenseEntity.toDomain` é usado em vários lugares. Dê ao parâmetro de itens um valor padrão
  para não quebrar os fluxos que não os carregam.
- Não coloque uma `LazyColumn` dentro do formulário. A revisão (`ReviewExpenseScreen`) já o põe
  dentro de `verticalScroll`; a tela de edição (`ExpenseEditScreen`) não, e por isso os botões
  somem quando há muitos itens: é o que `fix/editar-despesa-rolagem` (M0.24) corrige.
- O campo de valor unitário usa a máscara de centavos; não reaproveite `parseToCents` direto no
  `TextField` sem máscara.

## 7. Commits sugeridos

```text
feat(despesas): modelo e persistencia dos itens da despesa        refs #99
feat(despesas): secao de itens no formulario                       refs #99
test(despesas): cobrir calculo, persistencia e migration de itens  refs #99
```

## 8. Para a pessoa revisar

- Cadastre uma despesa com "6 × R$ 1,25" e "1,5 × R$ 9,99"; confira R$ 7,50 e R$ 14,99.
- Salve e edite: os dois itens devem voltar preenchidos, e o total da nota deve continuar igual.
- Deixe a soma dos itens diferente do total e confirme que o app salva.
- Abra uma despesa antiga, sem itens: o formulário deve continuar igual.
