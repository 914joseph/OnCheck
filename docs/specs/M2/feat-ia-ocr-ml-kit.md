# Spec — `feat/ia/ocr-ml-kit`

| | |
|---|---|
| Fase | M2 · Prioridade P0 · Tamanho M |
| Depende de | `feat/ia/saida-estruturada` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.8, M2.9, M2.10 |
| Adequado para | ZCode, com a pessoa no loop. O reconhecedor só se comprova no aparelho; o que dá para testar sem aparelho é pequeno. |

## 1. Resultado esperado

O app consegue ler o texto de uma foto de recibo no próprio aparelho, sem internet, por trás de
uma interface que o resto do código usa sem saber que existe ML Kit.

## 2. Contexto

O pipeline híbrido (branch seguinte) precisa do texto do recibo para validar o que a IA devolveu
e para funcionar sem internet. Quem extrai esse texto é o ML Kit, com o modelo latino embutido no
app. Este branch só adiciona essa peça. Ninguém a usa ainda, e é intencional.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/domain/repository/ReceiptAnalyzer.kt`: o estilo de interface
   do domínio que já depende de `Bitmap`.
2. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: a implementação que
   esse branch vai espelhar.
3. `app/src/main/java/com/oncheck/app/di/NetworkModule.kt`: onde os serviços de IA são fornecidos.
4. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerScreen.kt`: o bitmap já chega
   limitado a 2048 pixels e alocado em software.

**Estado atual:** não há OCR. `app/build.gradle.kts` não tem dependência do ML Kit.

## 3. Decisões já tomadas

- O artefato é `com.google.mlkit:text-recognition`, o modelo latino. Ele é embutido no app e
  funciona offline. Os modelos chinês, japonês, coreano e devanágari não são embutidos e exigem
  download: não use.
- O contrato mora no domínio, como `ReceiptAnalyzer`. A implementação mora em `data/remote`.
- Se o OCR não achar texto nenhum, devolve `null`. Erro de OCR nunca derruba a análise.

## 4. Tarefas

### M2.8 — Contrato e modelo de texto reconhecido

- **O que:** criar a interface do reconhecedor e o tipo que ele devolve, com teste.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/receipt/RecognizedReceiptText.kt`
  e `app/src/main/java/com/oncheck/app/domain/repository/ReceiptTextRecognizer.kt`; criar
  `app/src/test/java/com/oncheck/app/domain/receipt/RecognizedReceiptTextTest.kt`.
- **Como:**

  ```kotlin
  package com.oncheck.app.domain.receipt

  /** Texto que o OCR leu na imagem. */
  data class RecognizedReceiptText(val text: String, val lines: List<String>) : Serializable {
      /** Na ordem original, sem espaços sobrando e sem linhas vazias. */
      val normalizedLines: List<String>
          get() = lines.map { it.trim().replace(WHITESPACE, " ") }.filter { it.isNotEmpty() }

      private companion object {
          val WHITESPACE = Regex("\\s+")
      }
  }
  ```

  ```kotlin
  package com.oncheck.app.domain.repository

  interface ReceiptTextRecognizer {
      /** Devolve null quando não há texto legível. */
      suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText?
  }
  ```

  Casos de teste de `normalizedLines`:

  | Entrada | Saída |
  |---|---|
  | `listOf("  TOTAL   R$ 20,97 ")` | `listOf("TOTAL R$ 20,97")` |
  | `listOf("", "PADARIA", "   ")` | `listOf("PADARIA")` |
  | `listOf("B", "A")` | `listOf("B", "A")`, ordem preservada |
  | `listOf("Mercado")` | `listOf("Mercado")`, sem mudar maiúsculas |
- **Critérios de aceitação:**
  - [ ] Os quatro casos estão em `RecognizedReceiptTextTest` e passam.
  - [ ] Nenhum arquivo importa `com.google.mlkit` ainda.
- **Verificação:**
  `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.receipt.RecognizedReceiptTextTest"`.
- **Não fazer:** importar ML Kit no domínio. O contrato não sabe quem o implementa.
- **Ponto de verificação:** rode o teste antes de seguir.

### M2.9 — Implementação com ML Kit

- **O que:** implementar o reconhecedor com o ML Kit e fornecê-lo pelo Hilt.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/data/remote/MlKitReceiptTextRecognizer.kt`;
  alterar `app/build.gradle.kts`, `di/NetworkModule.kt`.
- **Como:**
  1. Dependências em `app/build.gradle.kts`, nas versões mais recentes:
     `com.google.mlkit:text-recognition` e `org.jetbrains.kotlinx:kotlinx-coroutines-play-services`.
     A segunda é para usar `await()` na `Task` do ML Kit.
  2. A implementação:

     ```kotlin
     class MlKitReceiptTextRecognizer @Inject constructor() : ReceiptTextRecognizer {
         private val client by lazy {
             TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
         }

         override suspend fun recognize(bitmap: Bitmap): RecognizedReceiptText? =
             withContext(Dispatchers.Default) {
                 val result = client.process(bitmap).await()
                 val lines = result.textBlocks.flatMap { block -> block.lines.map { it.text } }
                 if (lines.isEmpty()) null else RecognizedReceiptText(result.text, lines)
             }
     }
     ```

     Confira os nomes `TextRecognition`, `TextRecognizerOptions` e `process` no código-fonte do
     artefato no cache do Gradle antes de confiar.
  3. Em `NetworkModule`, um `@Binds` de `ReceiptTextRecognizer` para a implementação, com
     `@Singleton`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` passam.
  - [ ] Nenhuma tela chama o reconhecedor. Ele ainda não tem consumidor.
  - [ ] O APK debug cresceu, e o app continua abrindo sem internet.
- **Verificação:** os dois comandos. No aparelho em modo avião, abrir o app e escanear uma nota:
  o comportamento é o de antes, porque nada usa o OCR ainda.
- **Não fazer:** usar o recognizer não bundled. Chamar o OCR na main thread. Criar canal de
  notificação ou qualquer outra coisa do épico de notificações.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M2.10 — Medição e limpeza

- **O que:** registrar quanto o OCR leva e confirmar o cancelamento; documentar a dependência.
- **Arquivos:** alterar `data/remote/MlKitReceiptTextRecognizer.kt`, `README.md`.
- **Como:**
  1. Meça a duração do reconhecimento com `SystemClock.elapsedRealtime()` e registre com
     `Log.d("OnCheckOcr", "OCR em <ms> ms")`.
  2. Deixe o log só em build depurável, lendo `ApplicationInfo.FLAG_DEBUGGABLE` do contexto. Para
     isso, a classe recebe `@ApplicationContext context: Context` no construtor.
  3. No README, em "Tecnologias", acrescente o ML Kit Text Recognition com uma frase.
- **Critérios de aceitação:**
  - [ ] Em build de release não há linha de log do OCR.
  - [ ] Sair da tela do scanner durante uma análise não gera exceção no logcat.
- **Verificação:** no aparelho, com o logcat filtrado por `OnCheckOcr`, escanear três notas e
  anotar os tempos no PR. O spike de benchmark (M2.15 a M2.17) usa esses números.
- **Não fazer:** medir com `System.currentTimeMillis()`, que muda se o usuário ajustar o relógio.

## 5. Fora do escopo

- Usar o texto para validar a IA ou para o modo offline: `feat/ia/pipeline-hibrido`.
- Corrigir rotação da foto: já resolvido em `fix/scanner-decodificacao-de-imagem`.
- Gemini Nano no aparelho: os modelos locais do ML Kit não leem imagem.

## 6. Pegadinhas

- O modelo latino acrescenta alguns MB ao APK. É esperado.
- `TextRecognizerOptions.DEFAULT_OPTIONS` é o latino. Os outros (`ChineseTextRecognizerOptions`
  e irmãos) não são embutidos.
- `await()` é cancelável: se a coroutine é cancelada no meio, ele cancela a `Task`. Isso é o que
  se quer, mas o chamador precisa relançar `CancellationException`.
- `runCatching` engole `CancellationException`. Se for usar, relance antes de devolver `null`.
- `Log.d` em release vira ruído e pode vazar dados. Por isso a guarda por `FLAG_DEBUGGABLE`.

## 7. Commits sugeridos

```text
feat(ia): contrato do reconhecedor de texto
feat(ia): OCR no aparelho com ML Kit
chore(ia): medir e registrar o tempo do OCR
docs(readme): mencionar o ML Kit
```

## 8. Para a pessoa revisar

- No logcat, os tempos de OCR para três notas diferentes.
- O APK continua instalando e abrindo em modo avião.
- Nada mudou na tela: o OCR ainda não é usado.
