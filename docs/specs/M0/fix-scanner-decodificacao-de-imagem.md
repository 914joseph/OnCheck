# Spec — `fix/scanner-decodificacao-de-imagem`

| | |
|---|---|
| Fase | M0 · Prioridade P1 · Tamanho P |
| Depende de | `feat/categorias-personalizadas` (já na `main`) |
| Épico | — |
| Issues | M0.10, M0.11 |
| Adequado para | ZCode. A correção já existe no computador e o Copilot não a enxerga. |

## 1. Resultado esperado

Uma foto tirada com a câmera ou escolhida da galeria chega à análise na orientação certa, por um
caminho único de código, e um arquivo que não abre vira uma mensagem clara em vez de travar.

## 2. Contexto

O scanner tinha dois caminhos de decodificação, um para a câmera e outro para a galeria, e
ignorava a rotação gravada na foto (EXIF). A correção já escrita unifica os dois caminhos e usa o
`ImageDecoder` do sistema, que aplica a rotação sozinho.

**Estado atual (conferido em 2026-11-29, no emulador de API 37):** o `ScannerScreen.kt` da
`main` não abre imagem alguma. Pela galeria (PNG e JPEG) e pela câmera o app para em "Não foi
possível abrir a imagem selecionada." ou "Não foi possível abrir a foto capturada.", sem exceção
no log, embora a miniatura carregada pelo Coil apareça. A causa, encontrada na M0.11, está na
primeira passada do decode: com `inJustDecodeBounds`, `BitmapFactory.decodeStream` devolve nulo
de propósito, e o `?: return null` seguinte lia isso como falha e desistia de qualquer imagem.
O arquivo da fotografia, que usa `ImageDecoder`, abre a mesma imagem.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`: a versão da fotografia
   já tem a correção. Compare com a da `main`.
2. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerViewModel.kt`: `showError` e
   `analyzeReceipt`.
3. `app/build.gradle.kts`: `minSdk = 26`. O `ImageDecoder` só existe a partir da API 28.
4. `docs/specs/M0/docs-instrucoes-para-agentes.md`: seção 2, para o procedimento da fotografia.

**Arquivo deste branch na fotografia:**

```shell
git switch -c fix/scanner-decodificacao-de-imagem main
git checkout wip/snapshot -- app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt
```

## 3. Decisões já tomadas

- Um caminho só: `analyzeImage(uri)` decodifica em `Dispatchers.IO` e chama o ViewModel. Câmera
  e galeria passam por ele.
- `ImageDecoder` na API 28 ou mais nova; `BitmapFactory` com `inSampleSize` na API 26 e 27.
- No caminho da API 26 e 27, a abertura do stream é conferida antes do decode de dimensões: esse
  decode devolve nulo, então o retorno dele não pode dizer se o arquivo abriu.
- A imagem é limitada a 2048 pixels no lado maior (`MAX_IMAGE_DIMENSION`).
- O callback da captura roda no executor principal, sem `Executors.newSingleThreadExecutor()`.
- `decoder.allocator = ALLOCATOR_SOFTWARE`, porque o bitmap de hardware não serve para enviar à IA.

## 4. Tarefas

### M0.10 — Commitar a correção

- **O que:** colocar o `ScannerScreen.kt` corrigido na árvore.
- **Arquivos:** `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`.
- **Como:** traga o arquivo da fotografia. No corpo do commit, explique os três motivos: a foto
  de lado chegava deitada à análise, havia dois caminhos de decodificação para manter, e um
  arquivo ilegível não dava mensagem.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` terminam com
    `BUILD SUCCESSFUL`.
  - [ ] O commit contém só `ScannerScreen.kt`.
  - [ ] No arquivo, não há mais `Executors`, e a galeria e a câmera chamam o mesmo
    `analyzeImage`.
  - [ ] `CancellationException` é relançada, e as outras exceções viram `viewModel.showError`.
  - [ ] No emulador de API 37, escolher uma imagem da galeria e tirar uma foto chegam a
    "Analisando imagem…".
- **Verificação:** os dois comandos do Gradle. No emulador de API 37: uma imagem da galeria e uma
  foto da câmera. A análise em si depende do modelo do Gemini; com `gemini-3.5-flash-lite`, já na
  `main`, ela termina e a nota chega à revisão (conferido em 2026-11-29).
- **Não fazer:** trocar `GetContent` pelo Photo Picker (é `feat/ia/revisao-inteligente`), nem
  mexer no ViewModel ou no analyzer.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M0.11 — Conferir o caminho das APIs 26 e 27

- **O que:** revisar e testar o ramo de `BitmapFactory`, que só roda em aparelhos antigos.
- **Arquivos:** só leitura, a não ser que um critério falhe.
- **Como:**
  1. Leia o trecho de `decodeSampledBitmap` da API 26 e 27: o que vem depois do `if` do
     `ImageDecoder`, que retorna cedo (não há um `else` escrito).
  2. Confirme que ele lida com `file://` (foto da câmera) e com `content://` (galeria) por meio
     de `contentResolver.openInputStream(uri)`.
  3. Esse ramo não aplica a rotação do EXIF. Não implemente a correção aqui: registre a
     limitação no PR, na seção "Pendências".
- **Critérios de aceitação:**
  - [ ] Um emulador na API 26 ou 27 abre a galeria, escolhe uma foto e chega à revisão.
  - [ ] A limitação da rotação está escrita no PR.
- **Verificação:** emulador na API 26 ou 27. O emulador instalado é o de API 37; para essas
  versões, descreva no PR o teste que a pessoa precisa fazer.
- **Não fazer:** subir o `minSdk` para 28 nem adicionar `ExifInterface` neste branch.

## 5. Fora do escopo

- Photo Picker, zoom na foto da revisão e campos com confiança: `feat/ia/revisao-inteligente`.
- Salvar a foto junto da despesa: `feat/ia/foto-do-recibo`.
- Aplicar rotação do EXIF na API 26 e 27: vira issue própria se a limitação incomodar.

## 6. Pegadinhas

- O lint acusa `NewApi` se o `ImageDecoder` for usado sem a guarda
  `Build.VERSION.SDK_INT >= Build.VERSION_CODES.P`. A guarda já existe; não a remova.
- `Uri.fromFile` é aceitável aqui porque o arquivo fica no cache do próprio app e a imagem é
  exibida dentro do app. Não compartilhe esse Uri com outros apps.
- O arquivo de captura fica em `cacheDir` com o nome `receipt-<timestamp>.jpg`. Ele é a origem
  da foto que o branch `feat/ia/foto-do-recibo` vai guardar.
- Para testar com uma nota falsa, sem dados de ninguém: gere a imagem por script, envie com
  `adb push` para `/sdcard/Download` e indexe com `am broadcast -a
  android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/<arquivo>`. O seletor
  de fotos só mostra o que está indexado.
- O seletor de fotos do sistema não expõe textos para o `uiautomator`. Nele, toque por
  coordenadas e confirme em "Done".
- O caminho de `BitmapFactory` tinha o mesmo defeito do código antigo (o `?:` depois do decode de
  dimensões), corrigido na M0.11. Ele só foi exercitado na API 37, com a guarda de versão
  invertida num build de diagnóstico, porque não há emulador de API 26 ou 27 instalado. Se falhar
  na API 26 ou 27, registre no PR e proponha uma issue.

## 7. Commits sugeridos

```text
fix(scanner): decodificar imagens com ImageDecoder e unificar câmera e galeria
fix(scanner): abrir a imagem na API 26 e 27
```

## 8. Para a pessoa revisar

- Tire uma foto de um recibo com o aparelho em pé e outra de lado. As duas devem chegar à
  revisão na orientação certa, com o texto legível.
- Escolha da galeria uma foto que o app de câmera rotacionou só por EXIF.
- Escolha um arquivo corrompido: a mensagem de erro aparece e o botão "Tentar novamente" volta.
- Se a leitura ainda falhar pelo modelo, confira a orientação depois de
  `fix/ia/modelo-do-gemini` (M0.22).
- Se tiver um emulador na API 26 ou 27, repita o teste da galeria.
