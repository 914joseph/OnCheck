# Spec — `feat/configuracoes/tema`

| | |
|---|---|
| Fase | M7 · Prioridade P1 · Tamanho P |
| Depende de | `feat/tema-material3` (já na `main`) |
| Épico | Configurações |
| Issues | M7.5 (#212), M7.6 (#213) |
| Adequado para | ZCode com a pessoa no loop. A persistência e a troca na hora só se conferem no emulador. |

## 1. Resultado esperado

A pessoa escolhe Sistema, Claro ou Escuro e, no Android 12+, liga ou desliga a cor dinâmica. A escolha fica no DataStore, vale para o app inteiro na hora, sobrevive a fechar o app e não recria a atividade.

## 2. Contexto

O roadmap (seção 2.4 e M7.5–M7.6) pede o seletor de tema em DataStore e a opção de Material You. `feat/tema-material3` já entrega claro, escuro e `dynamicColor` desligado; `OnCheckTheme` ainda segue só o sistema. A tela completa de configurações, com engrenagem no Perfil, é M7.7. Este branch grava a preferência, aplica no `MainActivity` e oferece a tela **Aparência**, com entrada temporária no Perfil.

**Leia antes de começar** (nesta ordem):

1. `docs/ROADMAP.md`: seção 2.4 (tema em DataStore) e o bloco `feat/configuracoes/tema`.
2. `docs/specs/M1/feat-tema-material3.md`: `OnCheckTheme`, cor dinâmica desligada e a nota sobre ícones das barras.
3. `ui/theme/Theme.kt`, `MainActivity.kt` e `res/values/themes.xml`: onde o tema é aplicado hoje.
4. `data/local/ReminderPreferencesStore.kt`, `di/PreferencesModule.kt` e `domain/repository/ReminderPreferences.kt`: o padrão de DataStore já na `main`.
5. `ui/screens/notifications/ReminderPreferencesScreen.kt` e `ReminderPreferencesViewModel.kt`: tela de preferência com `UiState`.
6. `ui/screens/profile/ProfileScreen.kt`, `ui/navigation/Routes.kt` e `NavGraph.kt`.
7. `docs/AVALIACAO.md`: AV-45.

**Estado atual:** `MainActivity` chama `OnCheckTheme { }` sem argumentos. O tema segue `isSystemInDarkTheme()`. `dynamicColor` permanece `false`. Não há seletor, nem arquivo de aparência no DataStore. O Perfil não tem engrenagem.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **DataStore próprio.** Arquivo `appearance_preferences`, separado de `reminder_preferences`. Mesmo padrão: `PreferenceDataStoreFactory`, `ReplaceFileCorruptionHandler { emptyPreferences() }`, interface no `domain`, implementação em `data/local`. Não use `SharedPreferences`. Não crie um segundo `DataStore` para o mesmo arquivo.
- **Tema.** `ThemeMode.SYSTEM`, `LIGHT` e `DARK`. Padrão `SYSTEM`. Valor ausente ou desconhecido cai em `SYSTEM`.
- **Cor dinâmica.** Padrão desligada, como em M1.6. Só aplica com `Build.VERSION.SDK_INT >= S`. Abaixo da API 31 o interruptor não aparece; se o valor gravado for `true`, o tema ignora e usa a paleta da marca.
- **Aplicação na hora.** `MainActivity` observa o fluxo e passa `darkTheme` e `dynamicColor` a `OnCheckTheme`. Não use `AppCompatDelegate.setDefaultNightMode`: isso recria a atividade. Não leia o DataStore de forma bloqueante no composable.
- **Barras do sistema.** Com tema diferente do aparelho, os ícones da barra de status e de navegação seguem o tema resolvido do app, não o do sistema. Ajuste com `WindowCompat.getInsetsController`.
- **Splash.** Continua seguindo o sistema (`Theme.OnCheck.Splash` e `values-night`). Não force tema claro. Não atrase a splash para ler o DataStore.
- **Tela.** `AppearanceScreen` com chips Sistema, Claro e Escuro e, na API 31+, o interruptor **Cor dinâmica**. Texto em `strings.xml`. Entrada temporária: botão **Aparência** no Perfil, visível para visitante e para conta. A engrenagem e a seção Aparência dentro de Configurações ficam em M7.7.
- **Escopo da preferência.** Vale no aparelho, inclusive no modo visitante. Sair da conta não apaga o tema.
- **Sem dependência nova e sem migration.** `datastore-preferences` já está no `app/build.gradle.kts`.

## 4. Tarefas

Uma issue por tarefa, nesta ordem.

### M7.5 — Salvar o tema em DataStore

- **O que:** gravar Sistema, Claro ou Escuro no DataStore, aplicar no app inteiro na hora e oferecer o seletor na tela Aparência.
- **Arquivos:** criar `domain/model/ThemeMode.kt`, `domain/model/AppearanceSettings.kt`, `domain/repository/AppearancePreferences.kt`, `data/local/AppearancePreferencesStore.kt`, `ui/theme/ThemeViewModel.kt`, `ui/screens/appearance/AppearanceViewModel.kt`, `ui/screens/appearance/AppearanceScreen.kt` e os testes; alterar `di/PreferencesModule.kt`, `di/DatabaseModule.kt`, `MainActivity.kt`, `ui/theme/Theme.kt` (ícones das barras), `ProfileScreen.kt`, `NavGraph.kt`, `Routes.kt`, `strings.xml`, `docs/AVALIACAO.md` e `docs/ROADMAP.md`.
- **Como:**
  1. `ThemeMode` tem `SYSTEM`, `LIGHT` e `DARK`, cada um com `storageKey` (`system`, `light`, `dark`). `ThemeMode.fromStorage(value: String?)` devolve o modo ou `SYSTEM`. Tabela abaixo.
  2. `AppearanceSettings` guarda `themeMode` (padrão `SYSTEM`) e `dynamicColor` (padrão `false`). M7.5 já persiste o campo; o interruptor entra em M7.6.
  3. `AppearancePreferences` expõe `observe(): Flow<AppearanceSettings>`, `current()`, `setThemeMode` e `setDynamicColor`. `AppearancePreferencesStore` grava as chaves `theme_mode` e `dynamic_color`. Arquivo corrompido volta às preferências vazias, que caem no padrão.
  4. `PreferencesModule` fornece `@AppearanceDataStore` com o arquivo `appearance_preferences`. `DatabaseModule` faz o `@Binds` de `AppearancePreferences`.
  5. `ThemeViewModel` observa `AppearancePreferences` e expõe `StateFlow<AppearanceSettings>`, começando no padrão. `MainActivity.setContent` coleta com `collectAsStateWithLifecycle()`, resolve `darkTheme` (`LIGHT` → falso, `DARK` → verdadeiro, `SYSTEM` → `isSystemInDarkTheme()`) e chama `OnCheckTheme(darkTheme, dynamicColor)`.
  6. `OnCheckTheme` atualiza `isAppearanceLightStatusBars` e `isAppearanceLightNavigationBars` para `!darkTheme`.
  7. `AppearanceRoute` abre `AppearanceScreen`. No Perfil, **Aparência** navega para essa rota. A tela mostra os três chips; o selecionado é o modo gravado. Toque grava na hora. Falha vira `UiState.Error` com mensagem em português. `CancellationException` é relançada.
  8. Atualize o AV-45 com o caminho Perfil → **Aparência**.
- **Critérios de aceitação:**
  - [ ] A escolha persiste e vale para o app inteiro.
  - [ ] "Sistema" segue o tema do aparelho.
  - [ ] A troca não recria a atividade de forma perceptível.
  - [ ] O padrão é Sistema.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.model.ThemeModeTest" --tests "com.oncheck.app.data.local.AppearancePreferencesStoreTest" --tests "com.oncheck.app.ui.screens.appearance.AppearanceViewModelTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador: Perfil → **Aparência**, alternar os três modos, conferir Home e Perfil, fechar e abrir o app; com **Sistema**, mudar o tema do aparelho.
- **Não fazer:** interruptor de cor dinâmica (M7.6); engrenagem e tela de configurações (M7.7); `AppCompatDelegate`; leitura bloqueante do DataStore.
- **Ponto de verificação:** os testes do modo, do store e do ViewModel passam antes de seguir.

| Caso | Entrada | Saída |
|---|---|---|
| padrão | DataStore vazio | `SYSTEM`, `dynamicColor = false` |
| claro | `setThemeMode(LIGHT)` | `LIGHT` |
| escuro | `setThemeMode(DARK)` | `DARK` |
| sistema | `setThemeMode(SYSTEM)` depois de Claro | `SYSTEM` |
| desconhecido | `theme_mode = "sepia"` | `SYSTEM` |
| nulo | `fromStorage(null)` | `SYSTEM` |
| persistência | gravar Escuro, reabrir o store no mesmo arquivo | `DARK` |
| corrupção | arquivo inválido | padrão |

### M7.6 — Oferecer cor dinâmica

- **O que:** na API 31+, mostrar o interruptor **Cor dinâmica**, aplicar na hora e persistir. Abaixo da API 31, esconder o interruptor e manter a paleta da marca.
- **Arquivos:** alterar `AppearanceScreen.kt`, `AppearanceViewModel.kt`, `strings.xml`, `docs/AVALIACAO.md`; testes do ViewModel e, se ainda não cobrir, do store.
- **Como:**
  1. `AppearanceViewModel` expõe `dynamicColorAvailable = Build.VERSION.SDK_INT >= S`. A tela só desenha o interruptor quando isso for verdadeiro.
  2. Ligar ou desligar chama `setDynamicColor` e o `MainActivity` já observa o fluxo: a paleta muda sem recriar a atividade.
  3. Com o interruptor desligado, o app usa `LightColors` / `DarkColors`. Ligado, na API 31+, usa `dynamicLightColorScheme` / `dynamicDarkColorScheme`, como `Theme.kt` já faz.
  4. Abaixo da API 31, mesmo com `dynamic_color = true` gravado, `OnCheckTheme` ignora e usa a paleta da marca.
  5. Acrescente o AV-122: no emulador API 31+, ligar e desligar a cor dinâmica, conferir contraste na Home e no Perfil, fechar e abrir o app.
- **Critérios de aceitação:**
  - [ ] A opção aparece só quando o aparelho suporta.
  - [ ] Ligar/desligar aplica na hora e persiste.
  - [ ] O padrão é desligada.
  - [ ] As cores continuam legíveis nos dois temas.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.local.AppearancePreferencesStoreTest" --tests "com.oncheck.app.ui.screens.appearance.AppearanceViewModelTest"`. Depois `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e `./gradlew ktlintCheck`. No emulador API 31+: ligar, conferir a Home, desligar, reiniciar.
- **Não fazer:** aplicar cor dinâmica abaixo da API 31; ligar por padrão; tela de configurações (M7.7).
- **Ponto de verificação:** testes, build e ktlint sem falhas.

| Caso | Entrada | Saída |
|---|---|---|
| padrão | DataStore vazio | interruptor desligado |
| ligar | `setDynamicColor(true)` | `true`, persiste |
| desligar | `setDynamicColor(false)` | `false`, persiste |
| API &lt; 31 | aparelho sem suporte | interruptor ausente; paleta da marca |
| tema + dinâmica | Escuro e dinâmica ligada | esquema dinâmico escuro |

## 5. Fora do escopo

- Tela de configurações, engrenagem no Perfil, seções Conta, Dados e Sobre: `feat/configuracoes/tela`.
- Fonte própria e ajuste da paleta da marca.
- Sincronizar o tema com a conta.

## 6. Pegadinhas

- Não leia o DataStore com `runBlocking` no composable nem no `onCreate`.
- `AppCompatDelegate.setDefaultNightMode` recria a atividade: a issue pede o contrário.
- `enableEdgeToEdge()` sozinho segue o tema do sistema. Com Claro forçado no aparelho escuro, os ícones da barra somem se não forem ajustados.
- Sem `values-night`, o fundo da janela continua o do sistema; a splash não deve ser forçada ao tema salvo.
- Não aplique `dynamicDarkColorScheme` abaixo da API 31.
- Não reutilize o arquivo `reminder_preferences`.
- Texto do seletor como literal no composable.
- Esconder o botão **Aparência** no visitante: o tema é do aparelho, não da conta.

## 7. Commits sugeridos

```text
docs(configuracoes): spec do tema e da cor dinâmica     refs #212
feat(configuracoes): tema em DataStore                  refs #212
feat(configuracoes): interruptor de cor dinâmica        refs #213
docs(avaliacao): casos do tema e da cor dinâmica        refs #212
```

## 8. Para a pessoa revisar

- Perfil → **Aparência**: o padrão é **Sistema**. Trocar para **Escuro** pinta Home, Perfil e o detalhe na hora, sem piscar a atividade.
- Com **Sistema**, mudar o tema do aparelho muda o app. Com **Claro** ou **Escuro**, o app ignora o aparelho e os ícones da barra continuam visíveis.
- Fechar e abrir o app: a escolha permanece.
- No emulador API 31+, **Cor dinâmica** aparece; abaixo da API 31, não. Ligar muda as cores; desligar volta à paleta da marca. Texto e botões continuam legíveis no claro e no escuro.
- Visitante também abre **Aparência**. A engrenagem de configurações ainda não existe.
