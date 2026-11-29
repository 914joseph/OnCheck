# Spec — `feat/navegacao-inferior`

| | |
|---|---|
| Fase | M1 · Prioridade P0 · Tamanho M |
| Depende de | `feat/splash-screen` (já na `main`) |
| Épico | — |
| Issues | M1.10, M1.11, M1.12 |
| Adequado para | ZCode, com a pessoa no loop. Mexe no grafo de navegação inteiro, e erro aqui só aparece no aparelho. |

## 1. Resultado esperado

O app tem barra de navegação com três abas (Despesas, Família, Perfil) e um botão central de
escanear. Alternar de aba mantém o estado de cada uma, e o scanner abre em tela cheia, por cima
da barra.

## 2. Contexto

Hoje o app é uma pilha só: Home, Scanner e Revisão. Família, Perfil e Notificações ainda não têm
onde morar. Este branch cria a estrutura de navegação em que todos os épicos seguintes se
encaixam. É a tarefa de M1 com maior chance de erro sutil, porque envolve dois grafos aninhados
e o salvamento de estado.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/navigation/NavGraph.kt`: o grafo atual, inclusive como o
   resultado da IA é passado de uma tela para a outra pelo `savedStateHandle`.
2. `app/src/main/java/com/oncheck/app/ui/screens/home/HomeScreen.kt`: o `Scaffold` com botão
   flutuante "Escanear", que muda de lugar.
3. `app/src/main/java/com/oncheck/app/MainActivity.kt`: onde `OnCheckNavGraph` é chamado.
4. `app/build.gradle.kts`: plugins e dependências atuais.

**Estado atual:** rotas são strings fixas (`"home"`, `"scanner"`, `"review"`). O botão de
escanear é o `FloatingActionButton` do `Scaffold` da Home. Não há rotas tipadas nem barra de
navegação.

## 3. Decisões já tomadas

- Três abas, não quatro: **Despesas**, **Família**, **Perfil**. Configurações entram pelo Perfil.
- Escanear não é aba. É o botão central, porque o scanner não deve manter a câmera presa a uma
  aba.
- O scanner e a revisão ficam fora da barra, no grafo de fora. O grafo de dentro só tem as abas.
- Rotas tipadas com classes `@Serializable`, o que exige o plugin de serialização do Kotlin.
- Ícones vêm de `material-icons-extended`. O conjunto básico não tem ícone de recibo nem de
  grupo. Em build de release, o encolhimento remove os que não forem usados.

## 4. Tarefas

### M1.10 — Barra de navegação e botão central

- **O que:** criar a barra com as três abas e o botão de escanear.
- **Arquivos:** alterar `app/build.gradle.kts`, `build.gradle.kts`, `ui/navigation/NavGraph.kt`,
  `ui/screens/home/HomeScreen.kt`, `res/values/strings.xml`; criar `ui/navigation/Routes.kt` e
  `ui/navigation/OnCheckBottomBar.kt`.
- **Como:**
  1. **Serialização.** Em `build.gradle.kts` (raiz), declare
     `id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false`, na mesma
     versão do Kotlin do projeto. Em `app/build.gradle.kts`, aplique o plugin e acrescente
     `implementation("org.jetbrains.kotlinx:kotlinx-serialization-json")` na versão mais recente
     estável. Em `dependencies`, acrescente também
     `implementation("androidx.compose.material:material-icons-extended")`, sem versão, porque o
     BOM do Compose já a define.
  2. **Rotas**, em `Routes.kt`:

     ```kotlin
     @Serializable object MainRoute
     @Serializable object HomeRoute
     @Serializable object FamilyRoute
     @Serializable object ProfileRoute
     @Serializable object ScannerRoute
     @Serializable object ReviewRoute
     ```

  3. **Barra**, em `OnCheckBottomBar.kt`:

     ```kotlin
     enum class TopTab(val route: Any, @StringRes val labelRes: Int, val icon: ImageVector) {
         Home(HomeRoute, R.string.tab_expenses, Icons.AutoMirrored.Filled.ReceiptLong),
         Family(FamilyRoute, R.string.tab_family, Icons.Filled.Groups),
         Profile(ProfileRoute, R.string.tab_profile, Icons.Filled.Person),
     }

     @Composable
     fun OnCheckBottomBar(
         selected: TopTab,
         onSelect: (TopTab) -> Unit,
         modifier: Modifier = Modifier,
     )
     ```

     Três `NavigationBarItem`, cada um com ícone e rótulo.
  4. **Esqueleto**, em `NavGraph.kt`. O grafo de fora tem três destinos: `MainRoute`, o scanner
     e a revisão. `MainRoute` abriga um `Scaffold` com a barra embaixo e o botão de escanear no
     centro, e dentro dele um segundo `NavHost` com as três abas.

     ```kotlin
     Scaffold(
         bottomBar = { OnCheckBottomBar(selected = tab, onSelect = ::switchTab) },
         floatingActionButton = {
             FloatingActionButton(onClick = onScan) {
                 Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(R.string.action_scan))
             }
         },
         floatingActionButtonPosition = FabPosition.Center,
     ) { padding ->
         NavHost(navController, startDestination = HomeRoute, modifier = Modifier.padding(padding)) {
             composable<HomeRoute> { HomeScreen() }
             composable<FamilyRoute> { FamilyScreen() }
             composable<ProfileRoute> { ProfileScreen() }
         }
     }
     ```

     `selected` é a aba cujo destino está no topo do grafo de dentro. Acompanhe pelo
     `currentBackStackEntryAsState()` do `NavController` de dentro.
  5. **Troca de aba**, para manter o estado de cada uma:

     ```kotlin
     navController.navigate(tab.route) {
         popUpTo(navController.graph.findStartDestination().id) { saveState = true }
         launchSingleTop = true
         restoreState = true
     }
     ```

  6. Na Home, remova o `FloatingActionButton` e o parâmetro `onScanReceipt`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` passam.
  - [ ] Voltar para uma aba devolve a aba como estava: filtro e posição de rolagem da Home
    preservados.
  - [ ] O scanner abre por cima da barra, e "Voltar" dele retorna à aba de antes.
  - [ ] Escanear, revisar e salvar continua funcionando, e volta para a aba Despesas.
  - [ ] Nenhuma rota é mais uma string solta em `NavGraph.kt`.
- **Verificação:** os dois comandos. No aparelho: o caminho acima, mais abrir o scanner e sair
  pelo gesto de voltar.
- **Não fazer:** colocar o scanner dentro das abas. Criar a aba de notificações: ela é um sino no
  topo em `feat/notificacoes/centro`.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M1.11 — Grafo de fora: scanner e revisão

- **O que:** mover o scanner e a revisão para o grafo de fora, mantendo a passagem do resultado
  da IA.
- **Arquivos:** alterar `ui/navigation/NavGraph.kt`.
- **Como:**
  1. O resultado da IA continua indo pelo `savedStateHandle`, do jeito que já está. Só troque as
     rotas por `composable<ScannerRoute>` e `composable<ReviewRoute>`, e os `navigate` por
     `navigate(ScannerRoute)` e `navigate(ReviewRoute)`.
  2. Ao salvar, a revisão volta para `MainRoute` com
     `popUpTo<MainRoute> { inclusive = false }` e `launchSingleTop = true`.
- **Critérios de aceitação:**
  - [ ] Um recibo escaneado chega ao formulário com os campos preenchidos.
  - [ ] Cancelar a revisão volta ao scanner; sair do scanner volta à aba anterior.
  - [ ] Nenhum aviso de "rota não encontrada" no log.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: fluxo completo de escanear uma
  nota.
- **Não fazer:** passar `ExtractedReceiptData` como argumento de rota. Ele continua no
  `savedStateHandle`.

### M1.12 — Abas de entrada

- **O que:** criar a tela de cada aba nova, só com o título e um texto de placeholder.
- **Arquivos:** criar `ui/screens/family/FamilyScreen.kt` e `ui/screens/profile/ProfileScreen.kt`;
  acrescentar textos a `res/values/strings.xml`.
- **Como:** cada tela é um `Scaffold` com `TopAppBar` (título `tab_family` ou `tab_profile`) e um
  texto centralizado: "Suas famílias vão aparecer aqui." e "Seu perfil vai aparecer aqui.".
- **Critérios de aceitação:**
  - [ ] Nenhum texto literal dentro de composable.
  - [ ] As duas abas aparecem, com ícone e rótulo, e a selecionada fica destacada.
- **Verificação:** `grep -rnE 'Text\(\s*"' app/src/main/java` sem resultado.
- **Não fazer:** implementar conteúdo de Família ou de Perfil: são os épicos M6 e M4.

## 5. Fora do escopo

- "Adicionar manualmente" na Home: `feat/cadastro-manual-despesa`.
- Detalhe e edição de despesa, que acrescenta rotas ao grafo de fora:
  `feat/editar-excluir-despesa`.
- Conteúdo das abas: `feat/familia/tela-familia` e `feat/contas/perfil`.
- Sino de notificações: `feat/notificacoes/centro`.

## 6. Pegadinhas

- `@Serializable` em classe de rota não compila sem o plugin de serialização no `app`. O erro
  costuma aparecer como "serializer not found".
- No `popUpTo` da troca de aba, use o grafo do `NavController` de dentro. Apontar para o grafo de
  fora descarta a barra inteira.
- `hiltViewModel()` dentro do grafo de dentro resolve para a entrada de `MainRoute`. Por isso os
  ViewModels das abas sobrevivem à troca de aba. Não troque o dono disso.
- O `Scaffold` de dentro (o da Home) já tem `TopAppBar`. O `Scaffold` de fora não deve ter outro.
- Dois `NavController`s: não os passe um para o outro por parâmetro a não ser que precise
  navegar pelo grafo de fora, como faz o botão de escanear.

## 7. Commits sugeridos

```text
build(navigation): rotas tipadas com kotlinx.serialization
feat(navigation): barra de navegacao com tres abas e botao de escanear
refactor(navigation): scanner e revisao no grafo externo
feat(ui): telas de entrada das abas familia e perfil
```

## 8. Para a pessoa revisar

- Alterne as abas várias vezes, com rolagem e filtro aplicados na Home.
- Abra o scanner pela câmera de fundo e saia com o gesto de voltar; repita com o botão "Voltar".
- Rode o fluxo completo: escanear, revisar, salvar, ver na lista.
- Gire o aparelho em cada aba: nada deve fechar nem duplicar.
