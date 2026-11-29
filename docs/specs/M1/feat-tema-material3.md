# Spec — `feat/tema-material3`

| | |
|---|---|
| Fase | M1 · Prioridade P0 · Tamanho M |
| Depende de | `feat/icone-adaptativo` (já na `main`) |
| Épico | — |
| Issues | M1.4, M1.5, M1.6 |
| Adequado para | Copilot sozinho. Recursos e um arquivo de tema, com a paleta já dada. |

## 1. Resultado esperado

O app segue o tema claro ou escuro do sistema, com o conjunto completo de papéis de cor do
Material 3, sem tela ilegível no escuro e sem flash branco ao abrir.

## 2. Contexto

Hoje o manifest usa um tema do sistema que é sempre claro, e o `MaterialTheme` do Compose define
só três cores. No escuro, o fundo fica branco e o texto some em vários lugares. A tela pede o
seletor de tema só em M7; aqui o app passa a obedecer ao sistema.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/theme/Theme.kt` e `Color.kt`: o tema atual.
2. `app/src/main/java/com/oncheck/app/MainActivity.kt`: onde `OnCheckTheme` é aplicado.
3. `app/src/main/AndroidManifest.xml`: o `android:theme` do `<application>`.
4. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`: única tela feita sem
   `Scaffold`.

**Estado atual:** `OnCheckTheme` escolhe entre dois esquemas com três papéis cada. O manifest usa
`@android:style/Theme.Material.Light.NoActionBar`. Não há `res/values/themes.xml` nem pasta
`values-night`.

## 3. Decisões já tomadas

- O tema XML usa o tema da plataforma como pai. `Theme.Material3.DayNight` pertence à biblioteca
  Material Components, feita para Views. Este app é só Compose; não adicione essa dependência.
- O XML de tema existe por dois motivos: definir o fundo da janela nas duas modalidades (evita o
  flash) e ser o tema de destino da splash screen (M1.8).
- Paleta inicial abaixo. Os papéis seguem o Material 3; a cor primária é a da marca.
- Cor dinâmica (Material You) entra desligada por padrão. O interruptor chega em M7.6.

## 4. Tarefas

### M1.4 — Tema XML e desenho de ponta a ponta

- **O que:** criar `Theme.OnCheck`, nas duas modalidades, e fazer a janela desenhar por baixo das
  barras do sistema.
- **Arquivos:** criar `app/src/main/res/values/colors.xml`, `values/themes.xml`,
  `values-night/colors.xml`, `values-night/themes.xml`; alterar
  `app/src/main/AndroidManifest.xml`, `MainActivity.kt` e `ui/screens/scanner/ScannerScreen.kt`.
- **Como:**
  1. `values/colors.xml`: `window_background` com `#FDFBFF`. `values-night/colors.xml`:
     `window_background` com `#111318`.
  2. `values/themes.xml`:

     ```xml
     <resources>
         <style name="Theme.OnCheck" parent="android:Theme.Material.Light.NoActionBar">
             <item name="android:windowBackground">@color/window_background</item>
             <item name="android:statusBarColor">@android:color/transparent</item>
             <item name="android:navigationBarColor">@android:color/transparent</item>
         </style>
     </resources>
     ```

     `values-night/themes.xml` é igual, com o pai `android:Theme.Material.NoActionBar`.
  3. No `<application>` do manifest, troque o `android:theme` por `@style/Theme.OnCheck`.
  4. Em `MainActivity.onCreate`, chame `enableEdgeToEdge()` antes de `setContent`. A função vem
     de `androidx.activity`, já incluída pelo `activity-compose`.
  5. As telas com `Scaffold` já respeitam as margens do sistema. `ScannerScreen` não usa
     `Scaffold`: acrescente `Modifier.safeDrawingPadding()` à `Column` de raiz dela.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:lintDebug` passam.
  - [ ] Com o sistema em modo escuro, nenhuma tela abre com fundo branco, nem por um instante.
  - [ ] Nenhum texto fica encoberto pela barra de status ou de navegação.
- **Verificação:** os dois comandos. No aparelho: abra o app em modo claro e em modo escuro e
  percorra as três telas.
- **Não fazer:** adicionar `com.google.android.material`. Fixar cores das barras do sistema em
  Java.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M1.5 — Esquemas de cor completos

- **O que:** trocar os esquemas de três cores pelos esquemas completos e expor a tipografia.
- **Arquivos:** alterar `ui/theme/Color.kt` e `ui/theme/Theme.kt`; criar `ui/theme/Type.kt`.
- **Como:** substitua o conteúdo de `Color.kt` por estes dois esquemas.

  ```kotlin
  val LightColors = lightColorScheme(
      primary = Color(0xFF315DA8),
      onPrimary = Color(0xFFFFFFFF),
      primaryContainer = Color(0xFFD9E2FF),
      onPrimaryContainer = Color(0xFF001945),
      secondary = Color(0xFF565E71),
      onSecondary = Color(0xFFFFFFFF),
      secondaryContainer = Color(0xFFDAE2F9),
      onSecondaryContainer = Color(0xFF131C2B),
      tertiary = Color(0xFF006494),
      onTertiary = Color(0xFFFFFFFF),
      tertiaryContainer = Color(0xFFC8E6FF),
      onTertiaryContainer = Color(0xFF001E2E),
      error = Color(0xFFBA1A1A),
      onError = Color(0xFFFFFFFF),
      errorContainer = Color(0xFFFFDAD6),
      onErrorContainer = Color(0xFF410002),
      background = Color(0xFFFDFBFF),
      onBackground = Color(0xFF1A1B1F),
      surface = Color(0xFFFDFBFF),
      onSurface = Color(0xFF1A1B1F),
      surfaceVariant = Color(0xFFE0E2EC),
      onSurfaceVariant = Color(0xFF44474E),
      outline = Color(0xFF74777F),
      outlineVariant = Color(0xFFC4C6D0),
      inverseSurface = Color(0xFF2F3035),
      inverseOnSurface = Color(0xFFF1F0F4),
      inversePrimary = Color(0xFFABC7FF),
  )

  val DarkColors = darkColorScheme(
      primary = Color(0xFFABC7FF),
      onPrimary = Color(0xFF0B2E63),
      primaryContainer = Color(0xFF1B4585),
      onPrimaryContainer = Color(0xFFD9E2FF),
      secondary = Color(0xFFBEC6DC),
      onSecondary = Color(0xFF283141),
      secondaryContainer = Color(0xFF3E4758),
      onSecondaryContainer = Color(0xFFDAE2F9),
      tertiary = Color(0xFF8ACEFF),
      onTertiary = Color(0xFF00344C),
      tertiaryContainer = Color(0xFF004C6B),
      onTertiaryContainer = Color(0xFFC8E6FF),
      error = Color(0xFFFFB4AB),
      onError = Color(0xFF690005),
      errorContainer = Color(0xFF93000A),
      onErrorContainer = Color(0xFFFFDAD6),
      background = Color(0xFF111318),
      onBackground = Color(0xFFE3E2E6),
      surface = Color(0xFF111318),
      onSurface = Color(0xFFE3E2E6),
      surfaceVariant = Color(0xFF44474E),
      onSurfaceVariant = Color(0xFFC4C6D0),
      outline = Color(0xFF8E9099),
      outlineVariant = Color(0xFF44474E),
      inverseSurface = Color(0xFFE3E2E6),
      inverseOnSurface = Color(0xFF2F3035),
      inversePrimary = Color(0xFF315DA8),
  )
  ```

  Em `Type.kt`: `val OnCheckTypography = Typography()`. Em `Theme.kt`, `MaterialTheme` passa a
  receber `typography = OnCheckTypography`. Mantenha a assinatura `OnCheckTheme(darkTheme =
  isSystemInDarkTheme(), content)`. Remova `OnCheckBlue`, `OnCheckLightBlue` e `OnCheckDarkBlue`
  depois de conferir que ninguém mais as usa.
- **Critérios de aceitação:**
  - [ ] `grep -rn "Color(0x" app/src/main/java` só encontra resultados em `ui/theme/Color.kt`.
  - [ ] Nenhum arquivo importa as três constantes removidas.
  - [ ] `./gradlew :app:assembleDebug` passa.
- **Verificação:** o comando e o grep acima.
- **Não fazer:** baixar fonte. A tipografia é a padrão por enquanto.

### M1.6 — Cor dinâmica e prévias

- **O que:** deixar a cor dinâmica pronta, desligada, e criar prévias dos dois temas.
- **Arquivos:** alterar `ui/theme/Theme.kt`; criar `ui/theme/ThemePreviews.kt`.
- **Como:**

  ```kotlin
  @Composable
  fun OnCheckTheme(
      darkTheme: Boolean = isSystemInDarkTheme(),
      dynamicColor: Boolean = false,
      content: @Composable () -> Unit,
  ) {
      val context = LocalContext.current
      val colorScheme = when {
          dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
              if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
          darkTheme -> DarkColors
          else -> LightColors
      }
      MaterialTheme(colorScheme = colorScheme, typography = OnCheckTypography, content = content)
  }
  ```

  Em `ThemePreviews.kt`, crie uma galeria pequena (texto de título e de corpo, `Button`,
  `OutlinedButton`, `Card`, `FilterChip`, um texto de erro) em duas `@Preview`: uma clara e uma
  com `uiMode = Configuration.UI_MODE_NIGHT_YES`.
- **Critérios de aceitação:**
  - [ ] As duas prévias renderizam no Android Studio.
  - [ ] O comportamento padrão não mudou: `dynamicColor` continua `false`.
- **Verificação:** abra o arquivo de prévias no Android Studio. No aparelho: não se aplica.
- **Não fazer:** ligar `dynamicColor` por padrão.

## 5. Fora do escopo

- Seletor Sistema, Claro ou Escuro: `feat/configuracoes/tema`. Ele só passa um valor diferente
  para `darkTheme` e ajusta os ícones das barras do sistema.
- Interruptor de cor dinâmica na tela: mesmo branch.
- Fonte própria e tipografia customizada: não está planejado.

## 6. Pegadinhas

- O build quebra com `Theme.Material3.DayNight.NoActionBar` no XML se a biblioteca Material
  Components não estiver presente. É o erro mais comum deste branch.
- Sem `values-night/themes.xml`, o fundo da janela é claro mesmo com o sistema em escuro. O flash
  branco na abertura vem daí.
- Com janela de ponta a ponta, uma tela sem `Scaffold` precisa tratar as margens do sistema, senão
  o conteúdo fica por baixo da barra de status.
- Os ícones da barra de status seguem o tema do sistema. Quando o seletor de tema permitir
  escolher um tema diferente do sistema, será preciso ajustá-los à mão. Isso é problema de
  `feat/configuracoes/tema`, não daqui.

## 7. Commits sugeridos

```text
feat(ui): tema XML claro e escuro com janela de ponta a ponta
feat(ui): esquemas de cor completos do Material 3
feat(ui): cor dinamica opcional e previas dos temas
```

## 8. Para a pessoa revisar

- Alterne o sistema entre claro e escuro com o app aberto e fechado.
- No escuro, olhe a Home, o diálogo de categorias, a tela do scanner e a de revisão: texto
  legível, botões visíveis, nenhum bloco branco.
- Veja as prévias nos dois temas no Android Studio.
- Se alguma combinação de cor incomodar, anote: ajustar a paleta é trocar hexadecimais em
  `Color.kt`.
