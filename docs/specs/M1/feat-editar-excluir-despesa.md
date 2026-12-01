# Spec — `feat/editar-excluir-despesa`

| | |
|---|---|
| Fase | M1 · Prioridade P0 · Tamanho M |
| Depende de | `feat/cadastro-manual-despesa` (já na `main`) |
| Épico | — |
| Issues | M1.15, M1.16, M1.17 |
| Adequado para | ZCode, com a pessoa no loop. Escreve em três lugares ao mesmo tempo (dados, tela de detalhe, Snackbar de desfazer), e o fluxo de desfazer só se comprova no aparelho. |

## 1. Resultado esperado

Tocar numa despesa abre o detalhe dela, de onde dá para editar ou excluir. A exclusão pode ser
desfeita em dez segundos. Nada é apagado do banco: a exclusão é lógica.

## 2. Contexto

Uma lista que só cresce não serve. O usuário precisa corrigir um valor errado e remover um
registro. A base já existe: `deletedAt` e `updatedAt` na tabela (M0), `ExpenseForm` e o validador
(M1). Este branch liga tudo.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/data/local/ExpenseDao.kt` e `ExpenseEntity.kt`: as colunas
   `deletedAt` e `updatedAt`, e o filtro `WHERE deletedAt IS NULL` de `observeAll`.
2. `app/src/main/java/com/oncheck/app/data/repository/ExpenseRepositoryImpl.kt`: `saveExpense` e
   como ele valida a categoria.
3. `app/src/main/java/com/oncheck/app/domain/repository/ExpenseRepository.kt`.
4. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseForm.kt`,
   `ExpenseFormValidator.kt` e `ReviewExpenseViewModel.kt`: o que será reaproveitado na edição.
5. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt` e `HomeViewModel.kt`: a
   lista e o `formatDate` privado.
6. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt` e `Routes.kt`.

**Estado atual:** `ExpenseDao` só tem `observeAll` e `insert`. A lista não reage ao toque. Não há
tela de detalhe.

## 3. Decisões já tomadas

- Exclusão é lógica: `deletedAt` recebe a hora atual. Nenhuma linha é apagada.
- A edição regrava só os campos do formulário, sobre a entidade existente, para não perder
  `createdAt` nem as colunas de sincronização.
- A data no formulário continua como texto ISO `yyyy-MM-dd`. O seletor de data chega em
  `feat/ia/revisao-inteligente`.
- Desfazer tem dez segundos e vale só enquanto o Snackbar está na tela.
- As colunas de sincronização não aparecem no `Expense` do domínio. A lógica fica no repositório.

## 4. Tarefas

### M1.15 — Consultar, atualizar, excluir e restaurar

- **O que:** acrescentar ao DAO e ao repositório as operações de detalhe, edição, exclusão lógica
  e restauração.
- **Arquivos:** alterar `data/local/ExpenseDao.kt`, `domain/repository/ExpenseRepository.kt`,
  `data/repository/ExpenseRepositoryImpl.kt`.
- **Como:**

  No DAO:

  ```kotlin
  @Query("SELECT * FROM expenses WHERE id = :id AND deletedAt IS NULL LIMIT 1")
  fun observeById(id: String): Flow<ExpenseEntity?>

  @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
  suspend fun findById(id: String): ExpenseEntity?

  @Update
  suspend fun update(expense: ExpenseEntity)

  @Query("UPDATE expenses SET deletedAt = :at, updatedAt = :at WHERE id = :id AND deletedAt IS NULL")
  suspend fun markDeleted(id: String, at: Long)

  @Query("UPDATE expenses SET deletedAt = NULL, updatedAt = :at WHERE id = :id")
  suspend fun restore(id: String, at: Long)
  ```

  No repositório:

  ```kotlin
  fun observeExpense(id: String): Flow<Expense?>

  /** Regrava os campos de [expense] sobre a linha existente. Relança IllegalArgumentException se a despesa não existir. */
  suspend fun updateExpense(expense: Expense)

  /** Exclusão lógica. Relança IllegalArgumentException se a despesa não existir. Excluir duas vezes não é erro. */
  suspend fun deleteExpense(id: String)

  suspend fun restoreExpense(id: String)
  ```

  Regras do repositório:

  | Operação | Regra | Mensagem em caso de erro |
  |---|---|---|
  | `updateExpense` | A linha precisa existir. A categoria precisa existir. `updatedAt` recebe a hora atual. `createdAt`, `ownerId` e `syncStatus` não mudam. | `A despesa não existe mais.` e `A categoria selecionada não existe mais.` |
  | `deleteExpense` | A linha precisa existir. Se já estiver excluída, não faz nada. | `A despesa não existe mais.` |
  | `restoreExpense` | Limpa `deletedAt` e atualiza `updatedAt`. | `A despesa não existe mais.` |
- **Critérios de aceitação:**
  - [ ] Nenhuma entidade mudou. A versão do banco continua a mesma.
  - [ ] `grep -rn "DELETE FROM expenses" app/src/main` não retorna nada.
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` passam.
- **Verificação:** os dois comandos e o grep.
- **Não fazer:** expor `createdAt`, `updatedAt` ou `syncStatus` no `Expense` do domínio. Apagar
  linha do banco.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M1.16 — Tela de detalhe e edição

- **O que:** abrir o detalhe ao tocar na despesa, com as ações de editar e excluir, e a tela de
  edição reaproveitando `ExpenseForm`.
- **Arquivos:** criar `ui/screens/detail/ExpenseDetailScreen.kt`, `ExpenseDetailViewModel.kt`,
  `ui/screens/review/ExpenseEditScreen.kt`, `ExpenseEditViewModel.kt`,
  `ui/common/Formatters.kt`; alterar `ui/navigation/Routes.kt`, `ui/navigation/NavGraph.kt`,
  `ui/screens/home/HomeScreen.kt`, `res/values/strings.xml`.
- **Como:**
  1. **Rotas**, em `Routes.kt`, no grafo de fora:

     ```kotlin
     @Serializable data class ExpenseDetailRoute(val id: String)
     @Serializable data class ExpenseEditRoute(val id: String)
     ```

  2. **Formatadores**, em `ui/common/Formatters.kt`: `fun formatDate(epochMillis: Long): String`,
     que devolve `dd/MM/yyyy` em pt-BR. É o `formatDate` que hoje é privado em `HomeScreen`; mova
     para cá e apague o privado.
  3. **ViewModel do detalhe.** Lê o id do `SavedStateHandle` (a chave é `"id"`, nome do argumento
     da rota) e expõe `StateFlow` com a despesa vinda de `observeExpense`. Ação `deleteExpense()`.
  4. **Tela de detalhe.** `TopAppBar` com o nome do estabelecimento e dois ícones: editar e
     excluir. Corpo com valor (`MoneyFormatter.format`), data (`formatDate`), categoria e
     observações. Excluir abre um `AlertDialog` de confirmação. Confirmar chama `deleteExpense()`
     e, em seguida, `onDeleted(id)`.
  5. **ViewModel da edição.** No primeiro acesso, carrega a despesa por `findById` (acrescente
     `suspend fun getExpense(id: String): Expense?` ao repositório) e monta `ExpenseFormState`:
     `amount` com `MoneyFormatter.formatPlain(amountCents)`, `date` como ISO no fuso do aparelho,
     `notes` como texto vazio quando nulo. A ação `save()` roda `ExpenseFormValidator` e chama
     `repository.updateExpense`.
  6. **Tela de edição.** `TopAppBar` com o título "Editar despesa", `ExpenseForm`, botões "Salvar"
     e "Cancelar".
  7. **Navegação.** Em `NavGraph.kt`: tocar numa linha da lista chama
     `navController.navigate(ExpenseDetailRoute(id))`; o ícone de editar chama
     `navigate(ExpenseEditRoute(id))`; salvar na edição volta ao detalhe.
- **Critérios de aceitação:**
  - [ ] A alteração feita na edição aparece na lista e no detalhe na hora.
  - [ ] Editar não perde a categoria nem as observações.
  - [ ] A validação da edição é a mesma do cadastro: mesma mensagem para valor e nome inválidos.
  - [ ] Nenhum texto literal dentro de composable.
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` passam.
- **Verificação:** os dois comandos e `grep -rnE 'Text\(\s*"' app/src/main/java` sem resultado.
  No aparelho: toque numa despesa, edite valor e categoria, salve, volte e veja a lista.
- **Não fazer:** duplicar a validação na edição. Criar um segundo formulário.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M1.17 — Excluir com confirmação e desfazer

- **O que:** fechar o fluxo de exclusão: confirmar, voltar para a lista, oferecer desfazer.
- **Arquivos:** alterar `ui/screens/home/HomeScreen.kt`, `HomeViewModel.kt`,
  `ui/navigation/NavGraph.kt`, `res/values/strings.xml`.
- **Como:**
  1. `HomeViewModel` ganha `fun undoDelete(id: String)`, que chama `repository.restoreExpense(id)`
     e publica erro em `UiState.Error` se falhar.
  2. `HomeScreen` ganha `snackbarHostState` no próprio `Scaffold`, o parâmetro
     `deletedExpenseId: String?` e o callback `onUndoConsumed: () -> Unit`.
  3. Em um `LaunchedEffect(deletedExpenseId)`: se o id não for nulo, mostre
     `snackbarHostState.showSnackbar` com a mensagem "Despesa excluída" e a ação "Desfazer". Se o
     resultado for `SnackbarResult.ActionPerformed`, chame `viewModel.undoDelete(id)`. Em qualquer
     resultado, chame `onUndoConsumed()`.
  4. Em `NavGraph.kt`, ao excluir a partir do detalhe: `popBackStack()` e grave o id no
     `savedStateHandle` da entrada de `MainRoute` (a mesma técnica usada para o resultado da IA).
     O esqueleto de `MainRoute` entrega esse id à Home e o limpa quando a Home avisa.
- **Critérios de aceitação:**
  - [ ] Excluir remove a despesa da lista imediatamente e mostra o Snackbar com "Desfazer".
  - [ ] Tocar em "Desfazer" devolve a despesa à lista.
  - [ ] Deixar o Snackbar sumir não tenta restaurar depois.
  - [ ] O Snackbar não reaparece ao alternar abas ou girar o aparelho.
  - [ ] Cancelar a confirmação não altera nada.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: exclua, desfaça, exclua de novo
  e espere passar os dez segundos.
- **Não fazer:** apagar o registro ou o arquivo de foto. Criar tela de "lixeira".

## 5. Fora do escopo

- Seletor de data e máscara de valor no formulário: `feat/ia/revisao-inteligente`.
- Foto do recibo no detalhe: `feat/ia/foto-do-recibo`.
- Localização no detalhe: `feat/gps-localizacao`.
- Exclusão em lote e lixeira: ficam para `feat/contas/lixeira-despesas` (M4.33), depois da
  sincronização.
- Limpeza permanente de linhas excluídas: entra com a sincronização
  (`feat/contas/sincronizacao`), que precisa das exclusões para apagar na nuvem.

## 6. Pegadinhas

- A lista só deixa de mostrar a despesa porque `observeAll` filtra `deletedAt IS NULL`. Se a
  despesa continuar na lista após excluir, procure por uma consulta sem esse filtro.
- O id da exclusão precisa ser consumido. Sem o `onUndoConsumed()`, o Snackbar reaparece a cada
  recomposição.
- `SavedStateHandle` guarda o argumento da rota pelo nome do campo da classe de rota, `"id"`.
  Renomeou o campo, renomeou a chave.
- A edição deve partir da entidade lida do banco, e não construir uma entidade nova, senão zera
  `createdAt`.
- `Instant.ofEpochMilli(...).atZone(ZoneId.systemDefault()).toLocalDate()` é o caminho que o
  projeto já usa para data. Não invente outro fuso.

## 7. Commits sugeridos

```text
feat(data): consultar, editar, excluir e restaurar despesa
feat(ui): tela de detalhe da despesa
feat(ui): editar despesa com ExpenseForm
feat(ui): excluir despesa com confirmacao e desfazer
```

## 8. Para a pessoa revisar

- Toque numa despesa: o detalhe mostra os mesmos valores da lista.
- Edite valor, categoria e observação, salve e volte.
- Exclua e desfaça; exclua e deixe o tempo passar; cancele uma exclusão.
- Gire o aparelho com o Snackbar na tela.
