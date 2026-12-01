# Spec — `feat/detalhe-despesa-voltar`

| | |
|---|---|
| Fase | M1 · Prioridade P1 · Tamanho P |
| Depende de | `feat/editar-excluir-despesa` (já na `main`) |
| Épico | — |
| Issues | M1.18 (no GitHub: #86) |
| Adequado para | Copilot sozinho. Alteração localizada à barra superior da tela de detalhe e ao callback de navegação. |

## 1. Resultado esperado

A tela de detalhe da despesa oferece um botão acessível no topo esquerdo que retorna à tela anterior do app.

## 2. Contexto

O detalhe foi introduzido em `feat/editar-excluir-despesa` e hoje depende do botão ou gesto Voltar do dispositivo.
Este branch completa a navegação no próprio app, mantendo o fluxo da lista para o detalhe e da edição de volta
ao detalhe. Segue o roadmap M1, branch `feat/detalhe-despesa-voltar`.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/screens/detail/ExpenseDetailScreen.kt`: barra superior e ações atuais.
2. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt`: rota do detalhe e callbacks de navegação.
3. `app/src/main/res/values/strings.xml`: descrições acessíveis existentes.
4. `docs/ROADMAP.md`: seção M1, branch `feat/detalhe-despesa-voltar`.

**Estado atual:** `ExpenseDetailScreen` exibe uma `TopAppBar` com ações de editar e excluir, sem botão de navegação.
`NavGraph.kt` abre o detalhe pela lista e faz `popBackStack()` após edição ou exclusão. A string `action_back`
("Voltar") já existe para descrição acessível.

## 3. Decisões já tomadas

- O botão usa chevron de voltar no início da `TopAppBar` e a descrição acessível `action_back`.
- A tela recebe um callback de retorno; o grafo de navegação executa `popBackStack()`.
- Não adicionar texto de interface nem dependências.

## 4. Tarefas

### M1.18 — Adicionar botão Voltar ao detalhe da despesa

- **O que:** adicionar à barra superior do detalhe um botão acessível que volta à tela anterior no app.
- **Arquivos:** alterar `ui/screens/detail/ExpenseDetailScreen.kt` e `ui/navigation/NavGraph.kt`.
- **Como:**
  1. Acrescentar um callback `onBack` à API de `ExpenseDetailScreen`.
  2. Adicionar um `IconButton` no início da `TopAppBar`, com o ícone de chevron para trás e
     `contentDescription = stringResource(R.string.action_back)`.
  3. No destino de `ExpenseDetailRoute`, ligar `onBack` a `navController.popBackStack()`.
  4. Manter as ações existentes de editar e excluir; edição continua retornando ao detalhe.
- **Critérios de aceitação:**
  - [ ] O botão aparece no topo esquerdo e tem descrição acessível.
  - [ ] Tocar nele retorna à tela anterior dentro do app, sem fechar o app.
  - [ ] Funciona ao abrir uma despesa da lista e ao voltar da edição.
  - [ ] Nenhum texto literal novo dentro de composable.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No aparelho, abrir o detalhe, voltar pelo botão e repetir após editar.
- **Não fazer:** alterar o botão ou gesto de voltar do sistema; mudar o fluxo de edição/exclusão.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Alterar a navegação do sistema ou adicionar confirmação ao sair do detalhe.
- Mudar o fluxo de edição, exclusão ou desfazer.

## 6. Pegadinhas

- O retorno deve usar o `NavController` do grafo externo, que controla detalhe e edição.
- `action_back` já existe; não duplicar a string nem usar texto literal no composable.

## 7. Commits sugeridos

```text
feat(ui): adicionar botão voltar ao detalhe da despesa refs #86
```

## 8. Para a pessoa revisar

- Abra uma despesa pela lista e confirme que o chevron no topo esquerdo retorna à lista.
- Abra a edição pelo detalhe, volte ao detalhe e use o chevron; confirme que retorna à lista.
