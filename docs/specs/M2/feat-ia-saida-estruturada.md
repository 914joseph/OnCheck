# Spec — `feat/ia/saida-estruturada`

| | |
|---|---|
| Fase | M2 · Prioridade P0 · Tamanho M |
| Depende de | `feat/editar-excluir-despesa`,
  `fix/scanner-decodificacao-de-imagem`, `fix/ia/modelo-do-gemini` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.1, M2.2, M2.3, M2.4 |
| Adequado para | ZCode, com a pessoa no loop. O parser e o prompt são testáveis sem aparelho; a chamada real à IA só se comprova no aparelho. |

## 1. Resultado esperado

A resposta da IA é lida por um parser tipado e tolerante, o prompt conhece as categorias do
usuário, e cada campo vem com um nível de confiança para a revisão destacar o que está duvidoso.

## 2. Contexto

O analisador atual lê o JSON à mão com `org.json`: uma chave a mais ou um número como texto
derruba a análise. O prompt só cita as seis categorias padrão, então uma despesa numa categoria
personalizada cai sempre em "Outros". E nada diz ao usuário qual campo veio duvidoso. Este branch
corrige os três sem mudar de SDK, que é o branch seguinte.
A leitura no aparelho depende de dois consertos de M0: o scanner da `main` não abre imagem na API
37 (`fix/scanner-decodificacao-de-imagem`) e o `gemini-2.5-flash` responde 404 para chave nova
(`fix/ia/modelo-do-gemini`).

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: o prompt, o
   `JSONObject` e como a data é interpretada.
2. `app/src/main/java/com/oncheck/app/domain/model/ExtractedReceiptData.kt` e `ExpenseCategory.kt`.
3. `app/src/main/java/com/oncheck/app/domain/repository/ReceiptAnalyzer.kt`.
4. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerViewModel.kt`: quem chama o
   analisador.
5. `app/src/main/java/com/oncheck/app/domain/repository/ExpenseRepository.kt`: de onde vêm as
   categorias.
6. `app/src/main/java/com/oncheck/app/domain/model/MoneyFormatter.kt`.

**Estado atual:** `GeminiReceiptAnalyzer` usa `responseMimeType = "application/json"` e
`JSONObject`. `analyzeReceipt(bitmap)` devolve `Result<ExtractedReceiptData>`. O prompt é uma
constante fixa. `ExtractedReceiptData` tem `merchantName`, `amountCents`, `date` e `category`.

## 3. Decisões já tomadas

- JSON decodificado com `kotlinx.serialization`, em modo tolerante: chaves extras ignoradas,
  campos ausentes tratados, cercas de Markdown removidas antes de decodificar.
- O parser é uma classe pura, sem Android, testada com fixtures.
- A data ausente ou ilegível vira a data de hoje, com confiança baixa. Melhor deixar o usuário
  corrigir um campo destacado do que bloquear o cadastro.
- Categoria desconhecida vira `OUTROS`, com confiança baixa, como já acontece.
- `analyzeReceipt` passa a receber a lista de categorias do usuário.
- O JSON Schema na saída do modelo fica para o branch de migração, porque a API de schema muda
  entre o SDK atual e o novo.

## 4. Tarefas

### M2.1 — Parser tipado e tolerante

- **O que:** substituir a leitura manual do JSON por um parser puro e testável.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/data/remote/ReceiptJsonParser.kt`;
  alterar `app/build.gradle.kts` e `data/remote/GeminiReceiptAnalyzer.kt`.
- **Como:**
  1. Em `app/build.gradle.kts`, acrescente
     `implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:<versão mais recente estável>")`.
     O plugin de serialização já foi aplicado em `feat/navegacao-inferior`.
  2. O parser, em `ReceiptJsonParser.kt`, sem import de `android.*`:

     ```kotlin
     package com.oncheck.app.data.remote

     sealed interface ReceiptParseResult {
         data class Success(val data: ExtractedReceiptData) : ReceiptParseResult
         data class Failure(val message: String) : ReceiptParseResult
     }

     object ReceiptJsonParser {
         /** [json] é o texto devolvido pelo modelo. [today] é usado quando a data não vem ou não é legível. */
         fun parse(json: String, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): ReceiptParseResult
     }
     ```

  3. Decodificação: `Json { ignoreUnknownKeys = true; isLenient = true }`. `amount` é lido como
     `JsonElement`, porque o modelo pode mandar número ou texto, e convertido com
     `MoneyFormatter.centsFromText`. `date` aceita `yyyy-MM-dd`, `dd/MM/yyyy` e `dd-MM-yyyy`.
  4. Antes de decodificar, remova cercas de Markdown: texto entre ```` ``` ```` no início e no fim.
  5. `GeminiReceiptAnalyzer` passa a usar o parser e não importa mais `org.json`.

  Comportamento do parser:

  | Entrada | Resultado |
  |---|---|
  | JSON completo, `amount: 45.9` | `Success`, com `amountCents = 4590` |
  | `amount` como texto `"45,90"` | `Success`, com `amountCents = 4590` |
  | `amount` ausente, nulo ou ilegível | `Failure("Não foi possível ler o valor da nota.")` |
  | `merchantName` ausente ou em branco | `Failure("O estabelecimento não foi identificado.")` |
  | `date` em `12/08/2026` | aceito, convertido para 12 de agosto de 2026 |
  | `date` ausente ou ilegível | `today`, com confiança `BAIXA` |
  | `category` ausente ou desconhecida | `OUTROS`, com confiança `BAIXA` |
  | campos extras no JSON | ignorados |
  | JSON dentro de cercas de Markdown | decodificado normalmente |
  | texto que não é JSON | `Failure("A IA não retornou um resultado legível.")` |

- **Critérios de aceitação:**
  - [ ] `grep -n "org.json" -r app/src/main/java` não retorna nada.
  - [ ] O parser não importa `android.*`.
  - [ ] `./gradlew :app:assembleDebug` passa.
- **Verificação:** o grep e o comando acima.
- **Não fazer:** mudar o SDK, o modelo ou o prompt nesta tarefa. Remover o `responseMimeType`.

### M2.2 — Prompt com as categorias do usuário

- **O que:** montar o prompt em tempo de execução, com as categorias padrão e as personalizadas.
- **Arquivos:** alterar `data/remote/GeminiReceiptAnalyzer.kt`,
  `domain/repository/ReceiptAnalyzer.kt`, `ui/screens/scanner/ScannerViewModel.kt`.
- **Como:**
  1. A interface passa a ser
     `suspend fun analyzeReceipt(bitmap: Bitmap, categories: List<ExpenseCategory>): Result<ExtractedReceiptData>`.
  2. O prompt é uma função `buildReceiptPrompt(categories: List<ExpenseCategory>): String`:
     lista as categorias por id, entre vírgulas, e pede a escolha entre elas. Diz para responder
     só com um objeto JSON, sem Markdown, com as chaves `merchantName`, `amount`, `date`,
     `category` e `confidence`, e para não inventar valor: campo que não encontrar vai nulo.
  3. Sobre a confiança, o prompt pede: `ALTA` quando o valor está claramente legível, `MEDIA`
     quando houver dúvida, `BAIXA` quando não foi encontrado ou está muito incerto.
  4. `ScannerViewModel` recebe `ExpenseRepository` no construtor e obtém as categorias com
     `repository.observeCategories().first()`, antes de chamar o analisador. Se a lista vier
     vazia, usa `ExpenseCategory.DEFAULT_CATEGORIES`.
     O usuário pode ter excluído categorias padrão, então o prompt lista só as que existem.
     Resposta fora da lista cai em "Outros", se ele existir, senão na primeira da lista: é o que
     `ReviewExpenseViewModel` já faz hoje.
- **Critérios de aceitação:**
  - [ ] Com uma categoria personalizada chamada "Pet", a nota de um pet shop é sugerida como
    "Pet".
  - [ ] O prompt cita os ids das categorias, não só os rótulos.
- **Verificação:** `./gradlew :app:assembleDebug`. No aparelho: crie uma categoria personalizada,
  escaneie uma nota compatível e veja a sugestão.
- **Não fazer:** mandar o histórico de despesas junto. Só as categorias.

### M2.3 — Confiança por campo

- **O que:** carregar no resultado a confiança de cada campo.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/model/FieldConfidence.kt`; alterar
  `domain/model/ExtractedReceiptData.kt`, `data/remote/ReceiptJsonParser.kt`.
- **Como:**

  ```kotlin
  enum class FieldConfidence { ALTA, MEDIA, BAIXA }

  data class ReceiptConfidence(
      val merchantName: FieldConfidence = FieldConfidence.MEDIA,
      val amount: FieldConfidence = FieldConfidence.MEDIA,
      val date: FieldConfidence = FieldConfidence.MEDIA,
      val category: FieldConfidence = FieldConfidence.MEDIA,
  ) : Serializable
  ```

  `ExtractedReceiptData` ganha `val confidence: ReceiptConfidence = ReceiptConfidence()`. Ele
  continua `Serializable`, porque viaja pelo `savedStateHandle`. No parser, valor de confiança
  ausente ou fora do enum vira `MEDIA`.
- **Critérios de aceitação:**
  - [ ] `ExtractedReceiptData` continua `Serializable`, e a tela de revisão continua recebendo o
    resultado depois de escanear.
  - [ ] `./gradlew :app:assembleDebug` passa.
- **Verificação:** o comando acima, e no aparelho o fluxo de escanear.
- **Não fazer:** mudar a tela de revisão. Ela destaca os campos em `feat/ia/revisao-inteligente`.

### M2.4 — Testes do parser

- **O que:** cobrir o parser com as linhas da tabela de M2.1.
- **Arquivos:** criar `app/src/test/java/com/oncheck/app/data/remote/ReceiptJsonParserTest.kt`.
- **Como:** um teste por linha da tabela, com `today = LocalDate.of(2026, 8, 12)` e
  `zone = ZoneId.of("America/Sao_Paulo")` fixos, para o teste não depender do relógio nem do fuso
  da máquina. Na linha da data ausente, confira a confiança `BAIXA` e a data igual a `today`.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.data.remote.ReceiptJsonParserTest"`
    passa, com pelo menos onze testes.
  - [ ] Nenhum teste usa `LocalDate.now()` nem o fuso padrão.
- **Verificação:** o comando acima. Depois quebre a regra do `amount` nulo e veja um teste falhar.
  Desfaça.
- **Não fazer:** testar com a data de hoje do relógio nem com o fuso padrão da máquina.

## 5. Fora do escopo

- Trocar o SDK e o JSON Schema: `feat/ia/migracao-firebase-ai`.
- OCR e fallback offline: `feat/ia/ocr-ml-kit` e `feat/ia/pipeline-hibrido`.
- Destacar campos na revisão: `feat/ia/revisao-inteligente`.

## 6. Pegadinhas

- `kotlinx.serialization` não entende `JsonElement` numa propriedade tipada como `Double` quando
  o modelo manda `"45,90"`. Por isso `amount` é lido como elemento e convertido à mão.
- Com `coerceInputValues` e `ignoreUnknownKeys`, um enum inválido vira `null`, e não exceção.
  Trate `null` como `MEDIA`.
- Cercas de Markdown chegam como ```` ```json ```` na primeira linha e ```` ``` ```` na última.
  Remova por texto, sem expressão regular complexa.
- Datas de `dd/MM/yyyy` viram epoch millis à meia-noite do fuso dado. O projeto já faz essa
  conversão na revisão; use o mesmo caminho.

## 7. Commits sugeridos

```text
feat(ia): parser tipado e tolerante para a resposta da IA
feat(ia): prompt com as categorias do usuario
feat(ia): confianca por campo no resultado da analise
test(ia): cobrir ReceiptJsonParser
```

## 8. Para a pessoa revisar

- Escaneie uma nota nítida e uma amassada. Na segunda, confira se algum campo vem errado: é o
  que a confiança vai destacar depois.
- Crie a categoria "Pet" e escaneie a nota de um pet shop.
- Rode o fluxo inteiro depois das quatro tarefas: o app não pode ter regredido.
