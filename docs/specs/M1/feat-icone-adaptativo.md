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

O projeto não tem diretório `res/`. O Android Studio mostra o ícone padrão do sistema. Este
branch cria o conjunto mínimo de ícones. Como o `minSdk` é 26, só o ícone adaptativo é
necessário: não há aparelho alvo que precise dos PNGs por densidade.

**Leia antes de começar**

1. `app/src/main/AndroidManifest.xml`: o `<application>` não declara `android:icon`.
2. `app/src/main/java/com/oncheck/app/ui/theme/Color.kt`: a cor da marca, `OnCheckBlue` (`#315DA8`).
3. `app/build.gradle.kts`: `minSdk = 26`.

**Estado atual:** não existe `app/src/main/res/`.

## 3. Decisões já tomadas

- Ícone adaptativo em vetor: primeiro plano e fundo separados, em `mipmap-anydpi-v26`.
- O desenho fica dentro da zona segura: círculo central de 66 dp num viewport de 108.
- O fundo é a cor da marca.
- O ícone provisório é um recibo com um visto. Quando o logo definitivo chegar, troca-se só o
  primeiro plano.
- Camada monocromática própria: só o visto, em branco. Os ícones temáticos ignoram a cor e usam
  só a opacidade, então um desenho de duas cores viraria uma mancha.

## 4. Tarefas

### M1.1 — Ícone adaptativo

- **O que:** criar o fundo, o primeiro plano e os dois XMLs de ícone, e declarar no manifest.
- **Arquivos:** criar `app/src/main/res/drawable/ic_launcher_background.xml`,
  `app/src/main/res/drawable/ic_launcher_foreground.xml`,
  `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` e
  `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`; alterar
  `app/src/main/AndroidManifest.xml`.
- **Como:**

  Fundo, um quadrado na cor da marca:

  ```xml
  <vector xmlns:android="http://schemas.android.com/apk/res/android"
      android:width="108dp"
      android:height="108dp"
      android:viewportWidth="108"
      android:viewportHeight="108">
      <path
          android:fillColor="#315DA8"
          android:pathData="M0,0h108v108h-108z" />
  </vector>
  ```

  Primeiro plano provisório, um recibo com dois traços de texto e um visto:

  ```xml
  <vector xmlns:android="http://schemas.android.com/apk/res/android"
      android:width="108dp"
      android:height="108dp"
      android:viewportWidth="108"
      android:viewportHeight="108">
      <path
          android:fillColor="#FFFFFF"
          android:pathData="M36,28h36a4,4 0 0 1 4,4v44l-6,-4l-6,4l-6,-4l-6,4l-6,-4l-6,4v-44a4,4 0 0 1 -4,-4z" />
      <path
          android:strokeColor="#315DA8"
          android:strokeWidth="3"
          android:strokeLineCap="round"
          android:pathData="M42,40h24M42,48h24" />
      <path
          android:strokeColor="#315DA8"
          android:strokeWidth="4"
          android:strokeLineCap="round"
          android:strokeLineJoin="round"
          android:pathData="M43,60l6,6l14,-14" />
  </vector>
  ```

  Os dois XMLs de `mipmap-anydpi-v26` são iguais entre si:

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
  - [ ] O desenho do primeiro plano está todo dentro do círculo de centro (54, 54) e raio 33.
- **Verificação:** o comando acima. No aparelho: o ícone aparece no launcher, sem corte, nas
  máscaras circular, arredondada e quadrada.
- **Não fazer:** criar pastas `mipmap-mdpi` e irmãs. Não mudar `android:label`; o nome do app vai
  para recurso em `refactor/strings-recursos`.
- **Ponto de verificação:** rode o build antes de seguir.

### M1.2 — Camada monocromática

- **O que:** criar o desenho de uma cor só para os ícones temáticos e referenciá-lo.
- **Arquivos:** criar `app/src/main/res/drawable/ic_launcher_monochrome.xml`; alterar os dois XMLs
  de `mipmap-anydpi-v26`.
- **Como:** desenho de uma cor, o visto centralizado:

  ```xml
  <vector xmlns:android="http://schemas.android.com/apk/res/android"
      android:width="108dp"
      android:height="108dp"
      android:viewportWidth="108"
      android:viewportHeight="108">
      <path
          android:fillColor="#FFFFFF"
          android:strokeColor="#FFFFFF"
          android:strokeWidth="9"
          android:strokeLineCap="round"
          android:strokeLineJoin="round"
          android:pathData="M34,56l14,14l26,-30" />
  </vector>
  ```

  Acrescente dentro de cada `<adaptive-icon>`:
  `<monochrome android:drawable="@drawable/ic_launcher_monochrome" />`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` passa.
  - [ ] O elemento `<monochrome>` existe nos dois XMLs.
- **Verificação:** no aparelho com Android 13 ou mais novo, ligue os ícones temáticos nas
  opções de wallpaper e estilo e veja o ícone do OnCheck.
- **Não fazer:** apontar `<monochrome>` para o primeiro plano de duas cores.

### M1.3 — Ícone de notificação

- **O que:** criar o ícone pequeno que as notificações vão usar.
- **Arquivos:** criar `app/src/main/res/drawable/ic_notification.xml`.
- **Como:** mesmo visto de `ic_launcher_monochrome.xml`, com `android:width` e `android:height`
  de `24dp`. Ícone de notificação é só um desenho em branco sobre fundo transparente: o sistema
  pintará a cor.
- **Critérios de aceitação:**
  - [ ] O arquivo existe e não tem cor além de branco e transparente.
  - [ ] Nenhum código usa o ícone ainda. Ele entra em uso em `feat/notificacoes/canais-e-permissoes`.
- **Verificação:** `./gradlew :app:assembleDebug`.
- **Não fazer:** registrar o ícone em nenhum canal ainda.

## 5. Fora do escopo

- Logo definitivo: entra trocando `ic_launcher_foreground.xml` e `ic_launcher_monochrome.xml`.
- Splash screen: `feat/splash-screen`, que reaproveita estes desenhos.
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
