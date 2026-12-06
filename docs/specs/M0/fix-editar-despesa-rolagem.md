# Spec — `fix/editar-despesa-rolagem`

| | |
|---|---|
| Fase | M0 · Prioridade P1 · Tamanho P |
| Depende de | `feat/editar-excluir-despesa` e `feat/despesas/itens-da-nota` (M2.25), os dois na `main` (a segunda pelo PR #233) |
| Épico | Despesas |
| Issues | M0.24 (no GitHub: #236) |
| Adequado para | ZCode com a pessoa no loop. A mudança tem poucas linhas, mas a conferência de rolagem é na tela e o emulador guarda o banco da pessoa. |

## 1. Resultado esperado

Em "Editar despesa", o formulário rola quando é maior que a tela, e "Salvar" e "Cancelar" ficam
alcançáveis com qualquer quantidade de itens.

## 2. Contexto

`ExpenseEditScreen` põe o formulário numa `Column` sem `verticalScroll`; só a revisão
(`ReviewExpenseScreen`) rola. Antes dos itens o formulário cabia na tela e isso não aparecia. Com a
seção de itens (M2.25), ele passa do fim da tela: no emulador de 1080×2400, com três itens o
"Cancelar" já fica cortado e, com quatro ou mais, o "Salvar" também. A edição só sai pelo voltar do
sistema, sem salvar.

O bug apareceu na verificação da M3.16 (PR #235) em 2026-12-05. O código da tela de edição é o da
`main`; não é regressão daquele branch.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseEditScreen.kt`: a `Column` do
   conteúdo, que hoje não rola, e os botões no fim dela.
2. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseScreen.kt`: a mesma estrutura
   com `verticalScroll(rememberScrollState())`, que este branch repete.
3. `docs/specs/M2/feat-despesas-itens-da-nota.md`: a seção de itens que faz o formulário crescer.

**Estado atual:** `ExpenseEditScreen` usa
`Modifier.fillMaxSize().padding(padding).padding(16.dp)`. `ExpenseForm` não rola por si: a única
`verticalScroll` de `ExpenseForm.kt` é a do diálogo de item.

## 3. Decisões já tomadas

- "Salvar" e "Cancelar" continuam no fim do conteúdo e passam a rolar junto com o formulário, como
  os botões da revisão. Nenhum rodapé fixo nesta correção.
- A mudança é só no modificador da `Column` da tela. `ExpenseForm` não muda.
- Sem `LazyColumn`, sem string nova, sem migration.

## 4. Tarefas

### M0.24 — Rolar a tela de edição da despesa

- **O que:** fazer "Editar despesa" rolar, para que "Salvar" e "Cancelar" nunca fiquem fora da tela.
- **Arquivos:** alterar `app/src/main/java/com/oncheck/app/ui/screens/review/ExpenseEditScreen.kt`
  e `docs/AVALIACAO.md`.
- **Como:**
  1. Em `ExpenseEditScreen.kt`, acrescente os imports `androidx.compose.foundation.rememberScrollState`
     e `androidx.compose.foundation.verticalScroll` e troque o modificador da `Column` por:

     ```kotlin
     modifier =
         Modifier
             .fillMaxSize()
             .padding(padding)
             .verticalScroll(rememberScrollState())
             .padding(16.dp),
     ```

  2. Em `docs/AVALIACAO.md`, acrescente na seção 5.2 o caso AV-57 ("Abra 'Editar despesa' numa
     despesa com dez itens, role até o fim e salve." / "Os botões Salvar e Cancelar ficam
     alcançáveis; ao salvar, a alteração aparece na lista e no detalhe.").

  Casos para conferir na tela:

  | Despesa | O que a edição mostra |
  |---|---|
  | Sem itens ou com dois | Igual a hoje: tudo cabe, sem rolagem |
  | Três itens | Ao rolar, "Cancelar" aparece inteiro |
  | Dez itens | A tela rola até "Salvar" e "Cancelar"; salvar funciona |
  | Um item adicionado na edição | O formulário cresce e continua dando para salvar |
  | Mudança descartada com o voltar do sistema | Nada é salvo, como hoje |

- **Critérios de aceitação:**
  - [ ] Em "Editar despesa", o conteúdo maior que a tela rola até o fim.
  - [ ] Com dez itens, "Salvar" e "Cancelar" ficam alcançáveis e salvar funciona.
  - [ ] Com poucos itens, a tela continua igual à de hoje.
  - [ ] Adicionar um item na edição e salvar funciona sem precisar remover outro.
  - [ ] Nenhuma string nova; nenhum teste apagado ou desabilitado.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug ktlintCheck`. No emulador
  (ZCode): abrir "Editar despesa" numa despesa com dois itens, com três e com dez, e capturar o fim
  da rolagem nos dois últimos; salvar depois de rolar e capturar o detalhe ao voltar; adicionar um
  quarto item numa despesa de três e salvar.
- **Não fazer:** rodapé fixo com os botões; mexer no `ExpenseForm`; alterar a revisão; mostrar
  itens no detalhe (é a M3.16).

## 5. Fora do escopo

- Rodapé fixo com "Salvar" e "Cancelar" sempre visíveis: mudança de desenho; se a pessoa quiser,
  é outra issue.
- Fonte em 200% e TalkBack na edição: AV-48 e AV-49 do roteiro, ainda sem branch.
- Aviso ao sair da edição com mudanças não salvas: não tem issue.

## 6. Pegadinhas

- O ktlint quebra cadeias de quatro chamadas ou mais (`chain-method-continuation`): escreva o
  modificador em várias linhas, como no `ReviewExpenseScreen`.
- Mantenha `padding(padding)` antes de `verticalScroll` e o `padding(16.dp)` depois, como na
  revisão e no detalhe.
- O emulador é da pessoa: guardar cópia do banco e do APK antes de instalar (ver `AGENTS.md`). Se a
  M3.16 ainda não estiver na `main`, o build deste branch não mostra itens no detalhe; combine com
  a pessoa qual build fica instalado ao terminar.
- Para a verificação com dez itens, crie a despesa pelo cadastro manual (a revisão rola).

## 7. Commits sugeridos

```text
docs(spec): rolagem na tela de edicao da despesa        refs #236
fix(despesas): rolar a tela de edicao                   refs #236
docs(avaliacao): caso da edicao com muitos itens        refs #236
```

## 8. Para a pessoa revisar

- Abra "Editar despesa" numa despesa com vários itens e role até o fim: "Salvar" e "Cancelar"
  têm que estar inteiros, e salvar tem que funcionar.
- Abra uma despesa sem itens: a tela tem que estar igual à de antes.
- Onde um erro passaria despercebido: o indicador de carregamento e a mensagem de erro do
  salvamento (`uiState`) estão no fim do conteúdo e só aparecem ao rolar.
