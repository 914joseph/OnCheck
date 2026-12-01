# Spec — `feat/splash-screen`

| | |
|---|---|
| Fase | M1 · Prioridade P0 · Tamanho P |
| Depende de | `feat/icone-adaptativo`, `feat/tema-material3`, `refactor/strings-recursos` (já na `main`) |
| Épico | — |
| Issues | M1.8, M1.9 |
| Adequado para | Copilot sozinho. Três arquivos e uma linha na activity. |

## 1. Resultado esperado

Ao abrir, o app mostra uma tela de abertura com o logo sobre a cor da marca, nas duas
modalidades, e passa para a primeira tela sem flash.

## 2. Contexto

Do Android 12 em diante o sistema mostra uma splash própria, com o ícone do app sobre fundo
cinza. As versões anteriores mostram o fundo da janela. A biblioteca de splash screen unifica
isso e dá ao app o controle da abertura.

**Leia antes de começar**

1. `app/src/main/res/values/themes.xml` e `values-night/themes.xml`: o `Theme.OnCheck` criado em
   `feat/tema-material3`.
2. `app/src/main/res/values/colors.xml` e `values-night/colors.xml`.
3. `docs/assets/branding/splash_screen_light.svg` e
   `docs/assets/branding/splash_screen_dark.svg`: artes oficiais da splash.
4. `app/src/main/res/drawable/ic_launcher_foreground.xml`: referência para converter a arte em
   drawable vetorial Android.
5. `app/src/main/java/com/oncheck/app/MainActivity.kt`.

**Estado atual:** o `<application>` do manifest usa `@style/Theme.OnCheck`. Não há dependência
de splash screen.

## 3. Decisões já tomadas

- Biblioteca `androidx.core:core-splashscreen`, na versão estável mais recente.
- A splash usa as artes claro/escuro existentes em `docs/assets/branding/`. O fundo claro é
  `#FFFFFF`; o escuro é `#0F1418`.
- Como `windowSplashScreenAnimatedIcon` recebe o ícone central da splash, os drawables Android
  contêm o símbolo extraído das artes correspondentes, sem o fundo de tela nem o texto "OnCheck".
- O drawable tem viewport de 288 dp, mas a arte precisa caber no círculo central de 192 dp
  recortado pelo Android; não basta manter os caminhos dentro dos limites quadrados do viewport.
- O logo da splash fica em arquivos próprios, com variantes claro/escuro, sem a margem de
  segurança necessária ao primeiro plano do ícone do launcher.
- O tema de abertura se chama `Theme.OnCheck.Splash` e entrega para `Theme.OnCheck`.

## 4. Tarefas

### M1.8 — Tela de abertura

- **O que:** instalar a splash screen com o logo e a cor da marca.
- **Arquivos:** alterar `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`,
  `MainActivity.kt`, `values/colors.xml`, `values-night/colors.xml`, `values/themes.xml`; criar
  `app/src/main/res/drawable/ic_splash_logo.xml` e
  `app/src/main/res/drawable-night/ic_splash_logo.xml`.
- **Como:**
  1. Em `app/build.gradle.kts`, acrescente
     `implementation("androidx.core:core-splashscreen:<versão estável mais recente>")`. Confira a
     versão no repositório do Maven antes de commitar.
  2. `splash_background` em `values/colors.xml` usa `#FFFFFF`, conforme o fundo de
     `splash_screen_light.svg`; em `values-night/colors.xml` usa `#0F1418`, conforme
     `splash_screen_dark.svg`.
  3. Converta o símbolo de cada SVG em um drawable vetorial Android: a variante clara usa o
     símbolo escuro com o visto verde; a variante `drawable-night` usa o símbolo branco com o
     visto verde. Não use o ícone provisório da spec antiga nem inclua o fundo ou o wordmark no
     ícone animado do sistema. No viewport de 288 dp, mantenha todo o desenho dentro do círculo
     central de 192 dp para evitar que o recorte do sistema corte o logo.
  4. Em `values/themes.xml`, acrescente o tema da splash. A referência ao drawable seleciona a
     variante clara ou escura pelo modo do sistema; `values-night` não precisa de cópia do estilo.

     ```xml
     <style name="Theme.OnCheck.Splash" parent="Theme.SplashScreen">
         <item name="windowSplashScreenBackground">@color/splash_background</item>
         <item name="windowSplashScreenAnimatedIcon">@drawable/ic_splash_logo</item>
         <item name="postSplashScreenTheme">@style/Theme.OnCheck</item>
     </style>
     ```

  5. No `<application>` do manifest, troque `android:theme` por `@style/Theme.OnCheck.Splash`.
  6. Em `MainActivity.onCreate`, a primeira linha, antes de `super.onCreate`, passa a ser
     `installSplashScreen()`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:lintDebug` passam.
  - [ ] `installSplashScreen()` é chamado antes de `super.onCreate`.
  - [ ] Não há flash branco entre a splash e a primeira tela, em nenhuma modalidade.
- **Verificação:** os dois comandos. No aparelho: abra o app com o sistema em modo claro e em
  modo escuro; feche o app nos apps recentes e abra de novo.
- **Não fazer:** usar `ic_launcher_foreground` como logo da splash: ele aparece pequeno. Criar
  uma activity só para a splash.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M1.9 — Ganchos para a sessão

- **O que:** deixar preparado o ponto em que a splash vai esperar a sessão ser restaurada.
- **Arquivos:** alterar `MainActivity.kt`.
- **Como:** guarde o retorno de `installSplashScreen()` e chame
  `setKeepOnScreenCondition { false }`, com um comentário de uma linha dizendo que o épico de
  contas troca `false` pela condição de sessão ainda carregando. Não implemente a condição.
- **Critérios de aceitação:**
  - [ ] A splash some assim que a primeira tela está pronta, sem atraso perceptível.
  - [ ] A única chamada de `setKeepOnScreenCondition` devolve `false`.
- **Verificação:** no emulador instalado, que é de API 37 e o ZCode consegue rodar sozinho, com
  a captura citada pelo caminho no PR. Numa API 26, com a pessoa, porque não há imagem dessa API
  instalada.
- **Não fazer:** temporizador. Splash com tempo mínimo é ruído para o usuário.

## 5. Fora do escopo

- Esperar a sessão: `feat/contas/modo-visitante`.
- Animação de saída: não está planejado.
- Logo definitivo: entra trocando `ic_splash_logo.xml` junto com os arquivos do ícone.

## 6. Pegadinhas

- `installSplashScreen()` depois de `super.onCreate` derruba o app com a mensagem de que é
  preciso um tema `Theme.SplashScreen`.
- Sem `postSplashScreenTheme`, o app entra em laço de temas.
- O tema da splash não pode ser o pai de `Theme.OnCheck`. São dois estilos, e um entrega ao
  outro.
- O atributo `windowSplashScreenIconBackgroundColor` só é preciso quando o logo não contrasta com
  o fundo. Aqui não é o caso.

## 7. Commits sugeridos

```text
feat(ui): splash screen com o logo do app
feat(ui): gancho para manter a splash ate a sessao carregar
```

## 8. Para a pessoa revisar

- Abra o app umas cinco vezes em cada modalidade. Procure flash, trepidação ou logo cortado.
- Em um aparelho com Android 12 ou mais novo, a splash deve parecer parte do app, e não a tela
  cinza padrão do sistema.
