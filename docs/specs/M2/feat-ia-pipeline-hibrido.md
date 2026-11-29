# Spec — `feat/ia/pipeline-hibrido`

| | |
|---|---|
| Fase | M2 · Prioridade P0 · Tamanho G |
| Depende de | `feat/ia/migracao-firebase-ai`, `feat/ia/ocr-ml-kit` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.11, M2.12, M2.13, M2.14 |
| Adequado para | ZCode, com a pessoa no loop. As regras estão dadas com os casos de teste; o que exige a pessoa é provar os três modos no aparelho. |

## 1. Resultado esperado

A análise passa a ter três caminhos escolhíveis: imagem com o texto do OCR em apoio, só imagem, e
só texto. O valor e a data devolvidos pela IA são conferidos contra o texto lido. Sem internet, o
app tenta ler a nota pelo OCR e avisa que o resultado é aproximado.

## 2. Contexto

É a decisão da seção 2.1 do roadmap: o híbrido. O Gemini direto é caixa-preta e não funciona
offline; o OCR sozinho erra em nota amassada. Juntos, o texto do OCR serve de prova para o valor
e de fallback. A hipótese de que "imagem mais texto" ganha de "só imagem" ainda não foi medida.
Por isso os três modos existem desde aqui, e o spike seguinte (M2.15 a M2.17) decide o padrão.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/domain/receipt/RecognizedReceiptText.kt` e
   `domain/repository/ReceiptTextRecognizer.kt`: o que o OCR devolve.
2. `app/src/main/java/com/oncheck/app/domain/model/ExtractedReceiptData.kt`: o resultado da
   análise, com `confidence`.
3. `app/src/main/java/com/oncheck/app/domain/repository/ReceiptAnalyzer.kt` e
   `data/remote/GeminiReceiptAnalyzer.kt`: a chamada ao modelo e o prompt.
4. `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt` e `ReceiptError.kt`.
5. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerViewModel.kt` e `ScannerScreen.kt`.
6. `app/src/test/java/com/oncheck/app/data/local/MigrationTest.kt`: como o projeto já usa
   Robolectric em teste unitário.

**Estado atual:** o ViewModel chama o analisador direto. Não há OCR em uso, validação nem modo
offline.

## 3. Decisões já tomadas

- Toda regra deste branch é classe pura em `domain/receipt`, com tabela de casos no teste.
- O OCR nunca derruba a análise: se falhar, segue sem o texto.
- Sem internet, cai no parser offline. Se ele não achar valor ou estabelecimento, a análise falha
  com uma mensagem que aponta para o preenchimento manual.
- No modo offline, a confiança de todos os campos é `MEDIA` no máximo.
- O modo padrão é imagem com texto. A troca de modo fica em build depurável, escondida num toque
  longo no título do scanner.

## 4. Tarefas

### M2.11 — Parser offline

- **O que:** criar o leitor heurístico de recibo, com os casos de teste prontos.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/receipt/OfflineReceiptParser.kt`;
  criar `app/src/test/java/com/oncheck/app/domain/receipt/OfflineReceiptParserTest.kt`.
- **Como:**

  ```kotlin
  object OfflineReceiptParser {
      data class Parsed(
          val merchantName: String?,
          val amountCents: Long?,
          val date: LocalDate?,
          val category: ExpenseCategory,
      )

      fun parse(text: RecognizedReceiptText, today: LocalDate): Parsed
  }
  ```

  Trabalhe sobre `text.normalizedLines`. Para valor e categoria, compare em texto sem acentos e
  em maiúsculas.

  **Valor.** Linhas candidatas são as que contêm `TOTAL` ou `A PAGAR` e nenhuma de
  `SUBTOTAL`, `DESCONTO`, `ITENS`, `TRIBUTO`, `ICMS`, `ISS`, `PIS`, `COFINS`, `QTDE`,
  `QUANTIDADE`. Da última candidata, pegue o último valor monetário. Sem candidata, `null`.

  Valor monetário segue esta expressão, com os dois grupos: parte inteira e centavos.

  ```kotlin
  Regex("""(?<![\d.,])(?:R\$\s*)?(\d{1,3}(?:\.\d{3})*|\d+),(\d{2})(?!\d)""")
  ```

  **Data.** A primeira ocorrência de `(?<!\d)(\d{2})[/.-](\d{2})[/.-](\d{2,4})(?!\d)` que seja uma
  data de calendário válida, lida como dia, mês e ano. Ocorrências inválidas são ignoradas:
  números de CNPJ casam o padrão. Ano com dois dígitos vira `2000` mais o valor. Nenhuma válida dá
  `null`.

  **Estabelecimento.** Primeira linha que começa com letra, tem pelo menos quatro letras e não
  contém `CNPJ`, `CPF`, `CUPOM`, `NOTA`, `FISCAL`, `CF-E`, `SAT`, `IE`, `DOCUMENTO`, `SEM VALOR`
  nem `EXTRATO`. `SAT` e `IE` contam só como palavra inteira, senão "VIEIRA" é descartada. Sem
  linha, `null`.

  **Categoria.** A primeira palavra-chave encontrada, varrendo as linhas na ordem e, em cada
  linha, as categorias na ordem abaixo:

  | Categoria | Palavras-chave (sem acentos) |
  |---|---|
  | `ALIMENTACAO` | PADARIA, MERCADO, SUPERMERCADO, RESTAURANTE, LANCHONETE, ACAI, PIZZA, CAFE, PANIFICADORA, SORVETERIA, ACOUGUE, CONFEITARIA |
  | `TRANSPORTE` | POSTO, COMBUSTIVEL, GASOLINA, ETANOL, DIESEL, UBER, TAXI, ESTACIONAMENTO, PEDAGIO |
  | `SAUDE` | FARMACIA, DROGARIA, CLINICA, HOSPITAL, LABORATORIO, ODONTO, FISIOTERAPIA |
  | `LAZER` | CINEMA, TEATRO, SHOW, STREAMING, NETFLIX, SPOTIFY, `BAR` como palavra inteira, BUFFET, HOTEL, LIVRARIA |
  | `CASA` | `LUZ` como palavra inteira, ENERGIA, `AGUA` como palavra inteira, INTERNET, TELEFONE, ALUGUEL, CONDOMINIO, `GAS` como palavra inteira |

  Nenhuma encontrada: `OUTROS`.

  Fixtures de teste. Cada linha é um item de `lines`:

  **Recibo A**, mercado:

  ```text
  MERCADO BOM DIA LTDA
  RUA DAS FLORES, 100 - SAO PAULO - SP
  CNPJ: 12.345.678/0001-90
  CUPOM FISCAL ELETRONICO - CF-e-S
  001 7891234567890 ARROZ BRANCO 5KG 1 UN 5,99 5,99
  002 7891234567891 FEIJAO CARIOCA 2KG 2 UN 7,49 14,98
  SUBTOTAL 20,97
  DESCONTO 0,00
  TOTAL R$ 20,97
  DINHEIRO 20,97
  12/08/2026 14:32:43
  ```

  **Recibo B**, posto:

  ```text
  POSTO ESTRELA
  AV. BRASIL, 2000
  CNPJ 23.456.789/0001-01
  COMBUSTIVEL GASOLINA COMUM
  20,000 LITROS X 6,345
  GASOLINA R$ 126,90
  TOTAL 126,90
  CARTAO DEBITO
  05/03/26 18:05
  ```

  **Recibo C**, bar com ruído:

  ```text
  BAR DO ZE
  RUA A, 10
  CERVEJA LATA 6X 7,50
  PORCAO FRITAS 28,00
  SERVICO 10% 7,50
  A PAGAR 80,50
  25/12/2025
  ```

  **Recibo D**, sem total legível:

  ```text
  FARMACIA SAUDE
  ITEM X 10,00
  ```

  Saídas esperadas, com `today = LocalDate.of(2026, 11, 28)`:

  | Recibo | Estabelecimento | Valor | Data | Categoria |
  |---|---|---|---|---|
  | A | `MERCADO BOM DIA LTDA` | `2097` | `2026-08-12` | `ALIMENTACAO` |
  | B | `POSTO ESTRELA` | `12690` | `2026-03-05` | `TRANSPORTE` |
  | C | `BAR DO ZE` | `8050` | `2025-12-25` | `LAZER` |
  | D | `FARMACIA SAUDE` | `null` | `null` | `SAUDE` |
  | A com `SUBTOTAL R$ 999,99` no lugar de `TOTAL` | o mesmo | `null` | o mesmo | o mesmo |
  | `listOf("32/13/2026 TOTAL 10,00")` | `null` | `1000` | `null` | `OUTROS` |
  | Lista vazia | `null` | `null` | `null` | `OUTROS` |

- **Critérios de aceitação:**
  - [ ] A classe não importa `android.*`.
  - [ ] Os sete casos da tabela passam.
  - [ ] `20,000` e `6,345` no recibo B não são aceitos como valor.
- **Verificação:**
  `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.receipt.OfflineReceiptParserTest"`.
- **Não fazer:** usar a IA. Chamar `MoneyFormatter.parseToCents` para o valor da linha: ele
  aceitaria `20,000`. Use os dois grupos da expressão.
- **Ponto de verificação:** rode o teste antes de seguir.

### M2.12 — Validador

- **O que:** conferir o resultado da IA contra o texto do OCR, rebaixando a confiança quando
  não batem.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/model/ExtractionWarning.kt`,
  `app/src/main/java/com/oncheck/app/domain/receipt/ReceiptValidator.kt` e
  `app/src/test/java/com/oncheck/app/domain/receipt/ReceiptValidatorTest.kt`; alterar
  `domain/model/ExtractedReceiptData.kt`.
- **Como:**

  ```kotlin
  enum class ExtractionWarning { OFFLINE_MODE, AMOUNT_NOT_IN_TEXT, DATE_IN_FUTURE, DATE_TOO_OLD, OCR_UNAVAILABLE }
  ```

  `ExtractedReceiptData` ganha `val warnings: List<ExtractionWarning> = emptyList()` e continua
  `Serializable`.

  ```kotlin
  object ReceiptValidator {
      /** Devolve uma cópia de [data] com as confianças ajustadas e os avisos preenchidos. */
      fun validate(
          data: ExtractedReceiptData,
          ocr: RecognizedReceiptText?,
          today: LocalDate,
          zone: ZoneId = ZoneId.systemDefault(),
      ): ExtractedReceiptData
  }
  ```

  Regras, aplicadas em sequência e sem desfazer uma às outras:

  | Condição | Efeito |
  |---|---|
  | `ocr` é `null` | aviso `OCR_UNAVAILABLE`; nenhuma outra regra de texto se aplica |
  | `ocr` tem menos de três linhas | todos os campos no máximo `MEDIA`; aviso `OCR_UNAVAILABLE` |
  | o valor de `data` não aparece entre os valores monetários do texto | confiança do valor `BAIXA`; aviso `AMOUNT_NOT_IN_TEXT` |
  | a data de `data` é depois de `today` | confiança da data `BAIXA`; aviso `DATE_IN_FUTURE` |
  | a data de `data` é antes de `today` menos cinco anos | confiança da data `BAIXA`; aviso `DATE_TOO_OLD` |

  "Valor monetário do texto" usa a mesma expressão do parser offline. A confiança só desce, nunca
  sobe: um campo que já estava em `BAIXA` continua.

  Casos de teste, com `today = LocalDate.of(2026, 11, 28)`:

  | Dado | Texto do OCR | Avisos | Confiança do valor ou da data |
  |---|---|---|---|
  | valor `2097`, tudo `ALTA` | `listOf("TOTAL R$ 20,97", "A", "B", "C")` | nenhum | continua `ALTA` |
  | valor `2097`, tudo `ALTA` | `listOf("TOTAL R$ 25,00", "A", "B", "C")` | `AMOUNT_NOT_IN_TEXT` | valor `BAIXA` |
  | data 29/11/2026, tudo `ALTA` | quatro linhas quaisquer com `20,97` | `DATE_IN_FUTURE` | data `BAIXA` |
  | data 12/08/2020, tudo `ALTA` | idem | `DATE_TOO_OLD` | data `BAIXA` |
  | tudo `ALTA` | `null` | `OCR_UNAVAILABLE` | continua `ALTA` |
  | tudo `ALTA` | `listOf("TOTAL R$ 20,97")` | `OCR_UNAVAILABLE` | todos no máximo `MEDIA` |
  | valor `2097`, confiança do valor `BAIXA` | quatro linhas com `20,97` | nenhum | valor continua `BAIXA` |
- **Critérios de aceitação:**
  - [ ] Os sete casos passam.
  - [ ] A classe não importa `android.*`.
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.receipt.ReceiptValidatorTest"`.
- **Não fazer:** subir a confiança de um campo. O validador só rebaixa.
- **Ponto de verificação:** rode o teste antes de seguir.

### M2.13 — Coordenação e modos

- **O que:** montar a orquestração e os três modos de extração.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/receipt/ExtractionMode.kt`,
  `AnalysisStep.kt`, `app/src/main/java/com/oncheck/app/domain/receipt/ReceiptAnalysisCoordinator.kt`,
  `app/src/test/java/com/oncheck/app/domain/receipt/ReceiptAnalysisCoordinatorTest.kt`; alterar
  `domain/repository/ReceiptAnalyzer.kt`, `data/remote/GeminiReceiptAnalyzer.kt`,
  `ui/screens/scanner/ScannerViewModel.kt`, `di/NetworkModule.kt`, `app/build.gradle.kts`.
- **Como:**
  1. Os enums:

     ```kotlin
     enum class ExtractionMode { IMAGE_AND_TEXT, IMAGE_ONLY, TEXT_ONLY }
     enum class AnalysisStep { READING_TEXT, INTERPRETING }
     ```

  2. A interface do analisador passa a receber o texto e o modo:

     ```kotlin
     suspend fun analyzeReceipt(
         bitmap: Bitmap,
         categories: List<ExpenseCategory>,
         ocrText: String?,
         mode: ExtractionMode,
     ): Result<ExtractedReceiptData>
     ```

     Em `GeminiReceiptAnalyzer`: `TEXT_ONLY` manda só o texto; `IMAGE_ONLY`, só a imagem; e
     `IMAGE_AND_TEXT` manda os dois, com um parágrafo no prompt dizendo que o texto vem de um OCR
     e pode ter erros, que a imagem é a fonte principal e que o texto serve de referência para os
     caracteres exatos.
  3. O coordenador, com as dependências recebidas no construtor para dar para trocar por fakes:

     ```kotlin
     class ReceiptAnalysisCoordinator(
         private val modelAnalyzer: ReceiptAnalyzer,
         private val recognizer: ReceiptTextRecognizer,
         private val today: () -> LocalDate,
         private val zone: () -> ZoneId,
     ) {
         suspend fun analyze(
             bitmap: Bitmap,
             categories: List<ExpenseCategory>,
             mode: ExtractionMode = ExtractionMode.IMAGE_AND_TEXT,
             onStep: (AnalysisStep) -> Unit = {},
         ): Result<ExtractedReceiptData>
     }
     ```

     Fluxo:
     1. Se o modo não é `IMAGE_ONLY`: avisa `READING_TEXT` e roda o OCR. Falha de OCR vira `null`.
        `CancellationException` é relançada.
     2. Avisa `INTERPRETING` e chama o analisador.
     3. Se a chamada falhou por falta de internet (`ReceiptError.SEM_CONEXAO` ou `IOException`) e
        há texto do OCR: usa o parser offline. Sem valor ou sem estabelecimento, devolve falha com
        `Sem internet, e não foi possível ler a nota. Conecte-se ou preencha manualmente.`. Com os
        dois, monta o resultado com todas as confianças em `MEDIA` e o aviso `OFFLINE_MODE`.
     4. Passa pelo validador e devolve.

  4. `ScannerViewModel` passa a injetar o coordenador, não mais o analisador.
  5. Em `app/build.gradle.kts`, `testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test")`.
- **Critérios de aceitação:**
  - [ ] Com internet, o fluxo de escanear não muda para o usuário.
  - [ ] Em modo avião, com uma nota nítida, a revisão abre com os campos preenchidos e o aviso
    `OFFLINE_MODE`.
  - [ ] Em modo avião, com uma foto sem texto, a falha tem a mensagem do passo 3.
  - [ ] Testes do coordenador, com fakes, cobrem: caminho online com OCR; OCR que devolve `null`;
    queda de rede com fallback offline; queda de rede sem texto; cancelamento propagado.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. No aparelho: os três
  caminhos acima.
- **Não fazer:** decidir o modo padrão com base em impressão. Isso é o spike M2.15 a M2.17.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M2.14 — Etapa na tela e troca de modo em debug

- **O que:** mostrar em que etapa a análise está, e permitir trocar o modo em build depurável.
- **Arquivos:** alterar `ui/screens/scanner/ScannerViewModel.kt`, `ScannerScreen.kt`,
  `res/values/strings.xml`; criar `app/src/main/java/com/oncheck/app/ui/screens/scanner/DebugExtractionMode.kt`.
- **Como:**
  1. `ScannerViewModel` expõe `analysisStep: StateFlow<AnalysisStep?>`.
  2. Na tela, no lugar do texto fixo "Analisando imagem…", mostre "Lendo a imagem…" em
     `READING_TEXT` e "Interpretando…" em `INTERPRETING` (recursos `scanner_step_reading_text` e
     `scanner_step_interpreting`).
  3. `DebugExtractionMode`: um `@Singleton` que guarda o modo em memória e começa em
     `IMAGE_AND_TEXT`. Um toque longo no título do scanner, só quando o app é depurável
     (`ApplicationInfo.FLAG_DEBUGGABLE`), avança para o próximo modo e mostra um `Snackbar` com o
     modo atual (recursos `scanner_mode_image_and_text`, `scanner_mode_image_only`,
     `scanner_mode_text_only`).
- **Critérios de aceitação:**
  - [ ] Durante a análise, o texto muda de "Lendo a imagem…" para "Interpretando…".
  - [ ] Em build de release, o toque longo no título não faz nada.
  - [ ] Em build depurável, cada toque longo troca o modo e o rótulo corresponde ao modo usado.
  - [ ] Nenhum texto literal dentro de composable.
- **Verificação:** `./gradlew :app:assembleDebug` e
  `grep -rnE 'Text\(\s*"' app/src/main/java` sem resultado. No aparelho: escanear uma nota e
  alternar os modos.
- **Não fazer:** expor a troca de modo em uma tela de configurações. É ferramenta de medição.

## 5. Fora do escopo

- Medir os três modos e decidir o padrão: `spike/benchmark-extracao`.
- Destacar campos e mostrar o texto lido na revisão: `feat/ia/revisao-inteligente`.
- Avisos de `OFFLINE_MODE` na revisão: entram em `feat/ia/revisao-inteligente`.

## 6. Pegadinhas

- `runCatching` e `catch (Exception)` engolem `CancellationException`. Relance antes de tratar
  como falha.
- `LocalDate.now()` e `ZoneId.systemDefault()` dentro da regra tornam o teste instável. As regras
  recebem `today` e `zone`; o coordenador recebe funções.
- No teste do coordenador, o parâmetro é um `Bitmap`. Crie um real com Robolectric
  (`Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)`) em vez de tentar instanciar por
  reflexão.
- A expressão de valor monetário recusa `20,000` por causa do `(?!\d)` no fim. Remover essa
  mira quebra o recibo B.
- `BAR`, `LUZ`, `AGUA` e `GAS` só casam como palavra inteira, senão "BARBEARIA" vira lazer e
  "AGUAS" casa por engano.
- O CNPJ termina em `-99`. Se um dia quiser casar "99" como aplicativo de transporte, vai
  precisar de mais contexto; por isso ele ficou de fora da tabela.

## 7. Commits sugeridos

```text
feat(ia): parser offline de recibos
test(ia): cobrir OfflineReceiptParser
feat(ia): validador do resultado contra o texto do OCR
test(ia): cobrir ReceiptValidator
feat(ia): coordenador da analise com tres modos de extracao
feat(scanner): etapa da analise e troca de modo em debug
```

## 8. Para a pessoa revisar

- Com internet, escanear três notas: o resultado deve estar igual ou melhor do que antes.
- Em modo avião, escanear uma nota nítida de mercado: os campos vêm preenchidos, mesmo sem IA.
- Em modo avião, escanear uma foto sem texto: a mensagem manda conectar ou preencher à mão.
- Em build depurável, toque longo no título do scanner e confira o rótulo do modo mudando.
