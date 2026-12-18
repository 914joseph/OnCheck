# Spec — `fix/navegacao-botao-escanear`

| | |
|---|---|
| Fase | M1 · Prioridade P1 · Tamanho P |
| Depende de | `feat/navegacao-inferior` (já na `main`) |
| Épico | — |
| Issues | M1.19 (no GitHub: #257) |
| Adequado para | ZCode com a pessoa no loop. Alteração localizada no scaffold das abas; conferir o botão e o **Sair** exige emulador. |

## 1. Resultado esperado

O botão central de escanear aparece só na aba Despesas; nas abas Família e Perfil ele não é desenhado e o conteúdo, inclusive o botão **Sair** do Perfil, fica legível e tocável.

## 2. Contexto

A barra inferior foi introduzida em `feat/navegacao-inferior` com o botão de escanear no `Scaffold` que
envolve as três abas. Como o `floatingActionButton` era fixo, o botão aparecia também em Família e
Perfil, cobrindo conteúdo; no Perfil ele fica sobre o **Sair**. O roadmap prevê essa correção em
M1.19 (seção M1, branch `fix/navegacao-botao-escanear`).

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt`: em `MainScreen`, como
   `selectedTab` é calculado pelo destino atual do grafo das abas e como o `Scaffold` monta o
   `floatingActionButton` central.
2. `app/src/main/java/com/oncheck/app/ui/navigation/OnCheckBottomBar.kt`: `TopTab` (`Home`,
   `Family`, `Profile`) e as rotas de cada aba.
3. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt`: o botão de excluir seleção
   múltipla é outro FAB, no `Scaffold` da Home, posicionado em `FabPosition.End`.
4. `docs/ROADMAP.md`: seção M1, item M1.19.
5. `docs/AVALIACAO.md`: seção 5.1, casos das abas.

**Estado atual:** `MainScreen` em `NavGraph.kt` calcula `selectedTab` a partir de
`currentBackStackEntryAsState()` e do `hasRoute` de cada aba, mas o `Scaffold` sempre declara
`floatingActionButton = { FloatingActionButton(onClick = onScan) { ... } }` com
`floatingActionButtonPosition = FabPosition.Center`. O botão aparece nas três abas.

## 3. Decisões já tomadas

- O botão de escanear continua sendo o FAB central do `Scaffold` das abas, desenhado somente quando
  `selectedTab == TopTab.Home`.
- O botão de excluir seleção múltipla fica onde está, no `Scaffold` próprio da Home; não é o de
  escanear e não muda.
- O callback `onScan` e a rota do scanner não mudam; só deixa de desenhar o FAB fora de Despesas.
- Não adicionar texto de interface, rota nem dependência.

## 4. Tarefas

### M1.19 — Mostrar o botão de escanear só na aba Despesas

- **O que:** condicionar o FAB central das abas a `TopTab.Home` para que o botão de escanear só
  exista na aba Despesas.
- **Arquivos:** alterar `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt` e
  `docs/AVALIACAO.md`.
- **Como:**
  1. Em `MainScreen`, no slot `floatingActionButton` do `Scaffold`, envolver o
     `FloatingActionButton` existente em `if (selectedTab == TopTab.Home) { ... }`.
  2. Manter o ícone `Icons.Filled.PhotoCamera`, a descrição `R.string.action_scan`, o callback
     `onScan`, `FabPosition.Center` e o restante do `Scaffold` iguais.
  3. Não mexer no `floatingActionButton` da `HomeScreen`.
  4. Criar o caso AV-99 em `docs/AVALIACAO.md`, seção 5.1, cobrindo o botão só em Despesas, o
     **Sair** tocável no Perfil e o retorno a Despesas.
- **Critérios de aceitação:**
  - [ ] Na aba Despesas, o botão de escanear continua visível e abre o scanner como hoje.
  - [ ] Nas abas Família e Perfil, o botão de escanear não aparece.
  - [ ] No Perfil, o botão **Sair** fica inteiro, legível e tocável.
  - [ ] Trocar de aba e voltar para Despesas mostra o botão de escanear de novo.
  - [ ] A seleção múltipla na Home continua podendo excluir o lote.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador: abrir Despesas, Família e Perfil; em Despesas, escanear;
  no Perfil, ler e tocar em **Sair** (pode cancelar o diálogo); voltar a Despesas e conferir o
  botão de novo; marcar despesas na Home e conferir o botão de excluir seleção.
- **Não fazer:** mudar o scanner, a barra inferior, as rotas das abas ou o botão de excluir seleção
  múltipla.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Mudar o scanner, a barra inferior ou o botão de excluir da seleção múltipla.
- Implementar a aba Família de verdade (M6).
- Alterar telas fora das abas (Histórico, Lixeira, detalhe), que não usam esse `Scaffold`.

## 6. Pegadinhas

- O botão de escanear é o FAB central do `Scaffold` de `MainScreen`; o de excluir seleção fica no
  `Scaffold` da `HomeScreen`, no canto. Não confunda os dois nem remova o da Home.
- Use o `selectedTab` já derivado do `NavController` das abas, que atualiza ao trocar de aba e
  restaura o estado; não guarde uma flag separada que possa dessincronizar.
- O **Sair** fica no fim da coluna rolável do Perfil; o FAB central o cobria. Sem o FAB, o botão
  precisa abrir o diálogo de saída e cancelar sem alterar a sessão.

## 7. Commits sugeridos

```text
fix(navegacao): mostrar botão de escanear só na aba Despesas refs #257
```

A spec e o caso do roteiro vão no mesmo commit: sem eles o comportamento novo não fica documentado.

## 8. Para a pessoa revisar

- Abra o app em Despesas: o botão de câmera aparece no centro da barra inferior e abre o scanner.
- Troque para Família: o centro fica livre, sem o botão de câmera.
- Troque para Perfil: o botão de câmera some; role se precisar e confirme que **Sair** está inteiro
  e abre o diálogo de saída (cancele em seguida).
- Volte para Despesas: o botão de câmera reaparece. Toque e segure uma despesa: o botão de excluir
  seleção, no canto, continua funcionando.
