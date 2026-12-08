# Spec — `feat/selecao-multipla-despesas`

| | |
|---|---|
| Fase | M3 · Prioridade P1 · Tamanho M |
| Depende de | `feat/dashboard-home` e `feat/editar-excluir-despesa` (já na `main`) |
| Épico | Despesas e dashboard |
| Issues | M3.15 (no GitHub: #106) |
| Adequado para | Copilot sozinho na implementação, com conferência visual da pessoa ou do ZCode no emulador. Toque longo, checkbox e alinhamento do botão flutuante não se comprovam só por build. |

## 1. Resultado esperado

Quem está na lista de Despesas pode tocar e segurar uma nota, marcar outras e excluir o lote de
uma vez, com confirmação, exclusão lógica transacional e "Desfazer" que restaura o lote inteiro.

## 2. Contexto

A tela Despesas (Home) lista as despesas ativas do mês e hoje só oferece exclusão dentro do
detalhe, uma por vez (`feat/editar-excluir-despesa`). A seção M3 do roadmap pede a multiescolha na
própria lista, com checkbox por linha e lixeira para excluir o lote. A lixeira e a exclusão
permanente continuam em M4.33 (#89); este branch entrega só a multiescolha e a exclusão lógica em
lote na lista de despesas ativas.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt`: a lista em `LazyColumn`, o
   `ExpenseRow` com `Card(onClick)`, o `Scaffold` interno, o `SnackbarHost` e os diálogos.
2. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeViewModel.kt`: padrão de `StateFlow` de
   `UiState`, `viewModelScope.launch`, `CancellationException` relançada e erro em português.
3. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt`: `MainScreen` com o `Scaffold`
   principal e o botão de escanear no centro (`FabPosition.Center`).
4. `app/src/main/java/com/oncheck/app/data/repository/ExpenseRepositoryImpl.kt` e
   `app/src/main/java/com/oncheck/app/data/local/ExpenseDao.kt`: exclusão lógica individual com
   `database.withTransaction`, `markDeleted`, `restore` e preservação de metadados.
5. `app/src/main/java/com/oncheck/app/domain/repository/ExpenseRepository.kt`: contrato e
   documentação dos métodos.
6. `app/src/test/java/com/oncheck/app/data/repository/ExpenseRepositoryImplTest.kt` e
   `app/src/test/java/com/oncheck/app/ui/screens/history/HistoryViewModelTest.kt`: padrões de teste
   do repositório (Room em memória + Robolectric) e de `ViewModel` com repositório falso.
7. `app/src/main/res/values/strings.xml`: todos os textos exibidos, incluindo `<plurals>`.
8. `docs/ROADMAP.md`, seção M3 (`feat/selecao-multipla-despesas`).

**Estado atual:** `HomeScreen` lista as despesas do mês em `Card(onClick)` e abre o detalhe; não há
toque longo, checkbox nem ação em lote. `HomeViewModel` não guarda seleção. `ExpenseRepository`
expõe apenas `deleteExpense(id)` e `restoreExpense(id)`, que operam em uma despesa por transação.

## 3. Decisões já tomadas

- O estado de seleção fica no `HomeViewModel` (`Set<String>`), não em `remember`, para não se
  perder ao girar e para poder ser limpo ao sair da tela.
- O modo de multiescolha é derivado da seleção não vazia: desmarcar o último item encerra o modo.
- O toque longo alterna a seleção da linha; dentro do modo, toque na linha ou no checkbox também
  alterna, sem navegar. Fora do modo, toque abre o detalhe.
- O botão de lixeira é um `FloatingActionButton` do `Scaffold` já existente da `HomeScreen`, em
  `FabPosition.End`, com `error`/`onError` do tema. O `Scaffold` principal de `NavGraph.kt` mantém
  o botão de escanear no centro; não há segunda barra nem mudança de altura.
- A exclusão em lote é lógica (`deletedAt` e `updatedAt`) e transacional no repositório. IDs
  inexistentes ou já excluídos são ignorados; o `deletedAt` existente é preservado.
- O "Desfazer" restaura o lote inteiro pelo repositório; se o Snackbar sumir, nada é restaurado.
- Textos novos em `strings.xml`; a contagem usa `<plurals>` e `pluralStringResource`.
- Sem migration: nenhuma `@Entity` muda.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M3.15 — Selecionar várias despesas e excluir em lote

- **O que:** implementar a exclusão lógica em lote no repositório e o modo de multiescolha na lista
  de Despesas, com confirmação, Snackbar e "Desfazer".
- **Arquivos:**
  - alterar `app/src/main/java/com/oncheck/app/data/local/ExpenseDao.kt`;
  - alterar `app/src/main/java/com/oncheck/app/domain/repository/ExpenseRepository.kt`;
  - alterar `app/src/main/java/com/oncheck/app/data/repository/ExpenseRepositoryImpl.kt`;
  - alterar `app/src/main/java/com/oncheck/app/ui/screens/home/HomeViewModel.kt`;
  - alterar `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt`;
  - alterar `app/src/main/res/values/strings.xml`;
  - criar `app/src/test/java/com/oncheck/app/ui/screens/home/HomeViewModelTest.kt`;
  - alterar `app/src/test/java/com/oncheck/app/data/repository/ExpenseRepositoryImplTest.kt`;
  - alterar os repositórios falsos de `HistoryViewModelTest.kt` e `ExpenseDetailViewModelTest.kt`;
  - alterar `docs/AVALIACAO.md`.
- **Como:**
  1. No `ExpenseDao`, adicionar operações em lote com a mesma semântica das individuais:
     `markDeleted(ids, at)` com `WHERE id IN (:ids) AND deletedAt IS NULL` e
     `restore(ids, at)` com `WHERE id IN (:ids)`.
  2. No `ExpenseRepository`, declarar `deleteExpenses(ids: Collection<String>)` e
     `restoreExpenses(ids: Collection<String>)`, documentando a exclusão lógica, o lote transacional
     e o no-op para lista vazia.
  3. No `ExpenseRepositoryImpl`, retornar imediatamente para lista vazia (Room não aceita `IN ()`) e
     envolver cada operação em `database.withTransaction { }`, alterando somente `deletedAt` e
     `updatedAt`. IDs ausentes ou já excluídos não são erro.
  4. No `HomeViewModel`, manter `selectedExpenseIds: StateFlow<Set<String>>` com
     `toggleSelection(id)`, `clearSelection()` e `selectionActive` derivado da seleção. Ao observar
     a lista, remover da seleção os IDs que deixaram de existir. `filterBy` limpa a seleção.
  5. No `HomeViewModel`, expor `deleteSelectedExpenses()`: intersectar a seleção com os IDs visíveis,
     limpar a seleção se não sobrar nada, chamar `repository.deleteExpenses` e, no sucesso,
     encerrar o modo e publicar o lote excluído para o Snackbar. Em erro, manter a seleção e
     publicar a mensagem em português. Expor também a restauração do lote e `consume...` dos estados.
  6. No `HomeScreen`, trocar o `Card(onClick)` por `Card` com `Modifier.combinedClickable` (toque
     simples e longo). Mostrar `Checkbox` à esquerda somente no modo, refletindo o estado, com
     descrição de acessibilidade; o toque no checkbox alterna uma única vez.
  7. Adicionar `BackHandler` para encerrar o modo no voltar do sistema e limpar a seleção ao sair da
     composição (trocar de aba ou de tela), preservando-a apenas em mudança de configuração.
  8. Adicionar ao `Scaffold` da `HomeScreen` o FAB de lixeira em `FabPosition.End`, visível só com
     seleção não vazia, com descrição de acessibilidade. O espaçador de 72 dp no fim da lista
     continua evitando que o FAB cubra o último item.
  9. No diálogo de confirmação, usar `<plurals>` para "Tem certeza que quer excluir X nota?"
     (singular) e "Tem certeza que quer excluir X notas?" (plural). "Cancelar" fecha sem alterar a
     seleção nem os dados; "Excluir" executa o lote.
  10. No sucesso, mostrar Snackbar com a contagem em plural e ação "Desfazer", que chama
      `restoreExpenses` com o lote inteiro. Se o Snackbar sumir, não restaurar. Em erro, manter a
      seleção e mostrar a mensagem em português.
  11. Atualizar o caso de teste AV correspondente em `docs/AVALIACAO.md`.
- **Critérios de aceitação:**
  - [ ] Toque longo em uma despesa entra no modo de multiescolha com a nota segurada já marcada; as
        linhas passam a mostrar checkbox à esquerda.
  - [ ] No modo, tocar na linha ou no checkbox alterna a seleção sem abrir o detalhe; fora do modo,
        toque abre o detalhe e toque longo inicia a seleção.
  - [ ] O botão de lixeira aparece só com pelo menos uma nota selecionada, fica no canto inferior
        direito alinhado ao botão de escanear e não cobre o último item da lista.
  - [ ] O diálogo mostra a quantidade exata, com singular e plural corretos; cancelar não altera a
        seleção nem os dados.
  - [ ] Confirmar exclui logicamente todas as notas selecionadas em uma única transação; falha não
        exclui parte do lote e mantém a seleção para nova tentativa.
  - [ ] Depois do sucesso, o modo e a seleção são limpos e o Snackbar mostra a contagem e
        "Desfazer"; desfazer restaura todo o lote e deixar o Snackbar sumir não restaura.
  - [ ] Voltar pelo sistema, trocar de aba, sair da tela ou mudar o filtro encerra o modo e limpa a
        seleção; IDs que deixaram de existir são ignorados.
  - [ ] Textos novos vêm de `strings.xml`, a contagem usa plural, e checkbox e botão de lixeira têm
        descrição de acessibilidade.
  - [ ] Testes unitários cobrem seleção (entrar, alternar, limpar e ignorar IDs ausentes) e
        exclusão/restauração em lote no repositório, incluindo lista vazia e item já excluído.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador: tocar e segurar uma nota, selecionar outras, abrir e
  cancelar o diálogo, confirmar a exclusão, desfazer pelo Snackbar e conferir o alinhamento do
  botão de lixeira com o de escanear.
- **Não fazer:** apagar linhas do banco, criar a tela de lixeira, alterar o fluxo de exclusão
  individual do detalhe ou adicionar seleção em outras telas.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Tela de lixeira, listagem de excluídas, restauração pela lixeira e exclusão permanente: M4.33
  (#89).
- Histórico e filtros: M3.3 (#87) e M3.11 (#88).
- Exclusão por deslize, "selecionar todas", agrupamento/ordenação, sincronização e exclusão na
  nuvem.

## 6. Pegadinhas

- O `Card` da Material 3 com `onClick` não tem `onLongClick`; use `Modifier.combinedClickable` na
  sobrecarga sem `onClick` do `Card`, conferindo a anotação `@ExperimentalFoundationApi` na versão
  do Compose do projeto.
- O `Scaffold` principal já posiciona o botão de escanear no centro; um FAB `End` no `Scaffold` da
  própria lista usa a mesma folga de 16 dp e alinha verticalmente. Não crie uma segunda barra.
- Room não aceita `IN ()`; trate a lista vazia antes da query.
- Não troque a exclusão lógica por `DELETE FROM expenses`; `deletedAt` e `updatedAt` são a lixeira.
- Preserve `ownerId`, `createdAt` e `syncStatus`; a exclusão em lote só altera `deletedAt` e
  `updatedAt`.
- Checkbox dentro de linha clicável pode disparar dois toggles; o clique do checkbox deve ser
  consumido por ele e não repetido pela linha.
- Use `<plurals>`/`pluralStringResource` para "1 nota" e "X notas"; não concatene texto.
- O estado de seleção no `remember` se perde ou sobrevive onde não deve ao girar ou trocar de aba;
  mantenha-o no `HomeViewModel` e limpe ao sair, preservando na mudança de configuração.
- O desfazer precisa do lote inteiro; um único id não restaura todos.

## 7. Commits sugeridos

```text
feat(home): excluir despesas em lote no repositório        refs #106
feat(home): selecionar várias despesas e excluir em lote   refs #106
test(home): cobrir seleção e exclusão em lote              refs #106
docs(avaliacao): marcar caso de seleção múltipla           refs #106
```

## 8. Para a pessoa revisar

- Na aba Despesas, toque e segure uma nota: o modo abre com ela marcada e todas as linhas mostram
  checkbox. Toque em outra linha e no checkbox: a seleção alterna sem abrir o detalhe.
- Com uma seleção, confira se a lixeira aparece no canto inferior direito na mesma altura do botão
  de escanear e se o último item da lista continua alcançável.
- Abra o diálogo com 1 e com 2 notas: confira "1 nota" e "2 notas". Cancele e confirme que nada
  mudou. Confirme e use "Desfazer": todas as notas do lote voltam; deixe o aviso sumir em outro
  teste e confirme que não voltam.
- Volte pelo sistema, troque de aba, abra o Histórico e mude o filtro de categoria com o modo ativo:
  a seleção precisa sumir em todos.
