# Spec — `feat/icone-adaptativo`

| | |
|---|---|
| Fase | M1 · Prioridade P0 · Tamanho P |
| Depende de | `docs/instrucoes-para-agentes` (já na `main`) |
| Épico | — |
| Issues | M1.1, M1.2, M1.3 |
| Adequado para | Copilot sozinho. Com o logo definitivo fica melhor; sem ele, o ícone provisório de M1.1 já resolve. |

## 1. Resultado esperado

O app tem ícone próprio no launcher, nas formas circular, arredondada e quadrada, e fica correto
nos ícones temáticos do Android 13 e nas notificações.

## 2. Contexto

O projeto já tem artes vetoriais da marca em `docs/assets/branding/`. Elas são arquivos-fonte
SVG, não recursos que o Android consome diretamente; devem ser adaptadas para recursos Android
em `app/src/main/res/`. Como o `minSdk` é 26, só o ícone adaptativo é necessário: não há aparelho
alvo que precise dos PNGs por densidade.

**Leia antes de começar**

1. `docs/assets/branding/app_icon_light.svg` e `app_icon_dark.svg`: artes completas do ícone.
2. `docs/assets/branding/notification_icon_light.svg` e `notification_icon_dark.svg`: desenho
   monocromático do símbolo, sem fundo.
3. `app/src/main/AndroidManifest.xml`: o `<application>` não declara `android:icon`.
4. `app/src/main/java/com/oncheck/app/ui/theme/Color.kt`: cores usadas pelo app.
5. `app/build.gradle.kts`: `minSdk = 26`.

**Estado atual:** `app/src/main/res/` contém apenas `values/`; ainda não há recursos de ícone.

## 3. Decisões já tomadas

- Ícone adaptativo em vetor: primeiro plano e fundo separados, em `mipmap-anydpi-v26`.
- O desenho fica dentro da zona segura: círculo central de 66 dp num viewport de 108.
- A arte definitiva já existe em SVG. Adaptá-la às camadas e formatos nativos do Android em vez
  de desenhar um ícone provisório ou empacotar SVGs diretamente.
- Preservar as variantes claro/escuro fornecidas quando forem aplicáveis aos recursos Android.
- A camada monocromática deve usar o símbolo sem fundo, em uma cor sólida; os ícones temáticos
  usam a opacidade do desenho.

## 4. Tarefas

### M1.1 — Ícone adaptativo

- **O que:** adaptar as artes do ícone às camadas Android de fundo e primeiro plano, criar os
  dois XMLs do ícone adaptativo e declará-lo no manifest.
- **Arquivos:** criar `app/src/main/res/drawable/ic_launcher_background.xml`,
  `app/src/main/res/drawable/ic_launcher_foreground.xml` e as variantes equivalentes em
  `app/src/main/res/drawable-night/`,
  `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` e
  `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`; alterar
  `app/src/main/AndroidManifest.xml`.
- **Como:** use `app_icon_light.svg` e `app_icon_dark.svg` como fontes visuais. Separe o fundo
  do símbolo para respeitar a máscara adaptativa e a zona segura; não inclua o retângulo com
  cantos arredondados do SVG nas camadas, pois o launcher aplica a própria máscara. Os dois XMLs
  de `mipmap-anydpi-v26` têm a mesma estrutura:

  ```xml
  <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
      <background android:drawable="@drawable/ic_launcher_background" />
      <foreground android:drawable="@drawable/ic_launcher_foreground" />
  </adaptive-icon>
  ```

  No `<application>` do manifest, acrescente `android:icon="@mipmap/ic_launcher"` e
  `android:roundIcon="@mipmap/ic_launcher_round"`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` termina com `BUILD SUCCESSFUL`.
  - [ ] Nenhum PNG de ícone foi criado.
  - [ ] O símbolo do primeiro plano está dentro da zona segura de centro (54, 54) e raio 33.
  - [ ] A arte fornecida é reconhecível e o fundo não duplica a máscara arredondada do launcher.
- **Verificação:** o comando acima. No aparelho: o ícone aparece no launcher, sem corte, nas
  máscaras circular, arredondada e quadrada.
- **Não fazer:** criar pastas `mipmap-mdpi` e irmãs. Não mudar `android:label`; o nome do app vai
  para recurso em `refactor/strings-recursos`.
- **Ponto de verificação:** rode o build antes de seguir.

### M1.2 — Camada monocromática

- **O que:** adaptar o símbolo monocromático fornecido para os ícones temáticos e referenciá-lo.
- **Arquivos:** criar `app/src/main/res/drawable/ic_launcher_monochrome.xml`; alterar os dois XMLs
  de `mipmap-anydpi-v26`.
- **Como:** use o símbolo de `notification_icon_light.svg` ou `notification_icon_dark.svg` como
  fonte visual, sem fundo e em uma única cor sólida. Converta para VectorDrawable e ajuste ao
  viewport e à zona segura do ícone adaptativo. Acrescente dentro de cada `<adaptive-icon>`:
  `<monochrome android:drawable="@drawable/ic_launcher_monochrome" />`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` passa.
  - [ ] O elemento `<monochrome>` existe nos dois XMLs.
- **Verificação:** no aparelho com Android 13 ou mais novo, ligue os ícones temáticos nas
  opções de wallpaper e estilo e veja o ícone do OnCheck.
- **Não fazer:** apontar `<monochrome>` para o primeiro plano de duas cores.

### M1.3 — Ícone de notificação

- **O que:** adaptar a arte monocromática fornecida para o ícone pequeno que as notificações
  usarão.
- **Arquivos:** criar `app/src/main/res/drawable/ic_notification.xml`.
- **Como:** use `notification_icon_light.svg` ou `notification_icon_dark.svg` como fonte visual
  e converta o símbolo para VectorDrawable com `android:width` e `android:height` de `24dp`.
  Mantenha apenas o desenho em branco sobre fundo transparente: o sistema pintará a cor.
- **Critérios de aceitação:**
  - [ ] O arquivo existe e não tem cor além de branco e transparente.
  - [ ] Nenhum código usa o ícone ainda. Ele entra em uso em `feat/notificacoes/canais-e-permissoes`.
- **Verificação:** `./gradlew :app:assembleDebug`.
- **Não fazer:** registrar o ícone em nenhum canal ainda.

## 5. Fora do escopo

- Splash screen: a implementação fica em `feat/splash-screen`, usando
  `splash_screen_light.svg` e `splash_screen_dark.svg` como fontes visuais.
- Imagens da loja (banner, capturas): `chore/release`.

## 6. Pegadinhas

- Em XML de vetor, `a4,4 0 0 1 -4,-4` é um arco relativo. Sinal errado no destino fecha o desenho
  torto. Copie os caminhos como estão.
- Cor em XML de vetor leva oito dígitos hexadecimais, com alfa: `#FFFFFF` funciona, `#FFF`
  também, mas `#FFFFFF00` é transparente.
- O launcher reduz um primeiro plano que invadir a margem. Desenho colado nas bordas do viewport
  de 108 aparece cortado em máscaras circulares.

## 7. Commits sugeridos

```text
feat(ui): icone adaptativo do app
feat(ui): camada monocromatica para icones tematicos
feat(ui): icone de notificacao
```

## 8. Para a pessoa revisar

- Na tela inicial do aparelho e com dois launchers diferentes, se possível.
- Com o tema do sistema em modo escuro: o fundo azul continua legível.
- Quando tiver o logo definitivo, abra uma issue para trocar o primeiro plano e a camada
  monocromática.
