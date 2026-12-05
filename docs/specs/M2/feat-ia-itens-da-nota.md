# Spec — `feat/ia/itens-da-nota`

| | |
|---|---|
| Fase | M2 · Prioridade P1 · Tamanho M |
| Depende de | `feat/despesas/itens-da-nota` (M2.25) e `spike/benchmark-extracao` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.26 (no GitHub: #98) |
| Adequado para | ZCode com a pessoa no loop. O parser e o prompt são testáveis sem aparelho; a comparação com as seis fixtures usa a chamada real da IA e precisa de rede e Play Services. |

## 1. Resultado esperado

A análise da nota devolve zero ou mais itens com nome, quantidade e valor unitário, e a revisão
abre com esses itens na mesma seção editável do cadastro manual. Resposta sem itens, vazia ou com
um item inválido não inventa dados nem impede revisar os campos gerais.

## 2. Contexto

O Gemini devolve os campos gerais e a seção de itens agora existe, mas o prompt e o schema não
pedem os produtos/serviços e o parser descarta o que não conhece. Este branch liga a extração à
seção criada em M2.25. As seis fixtures sintéticas e o gabarito já estão no repositório desde a
M2.15: `app/src/androidTest/assets/receipts/` e `gabarito.json`; cada uma tem itens com nome,
quantidade, valor unitário e total.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: o schema, o prompt e
   os três modos de extração.
2. `app/src/main/java/com/oncheck/app/data/remote/ReceiptJsonParser.kt`: a decodificação tolerante
   e como os campos gerais viram `ExtractedReceiptData`.
3. `app/src/main/java/com/oncheck/app/domain/model/ExtractedReceiptData.kt`,
   `ExpenseItem.kt` e `QuantityFormatter.kt` (criados em M2.25).
4. `app/src/main/java/com/oncheck/app/ui/screens/review/ReviewExpenseViewModel.kt` e
   `ExpenseFormState.kt`: por onde o resultado chega ao formulário.
5. `app/src/androidTest/assets/receipts/gabarito.json`: os valores esperados das seis fixtures.
6. `docs/adr/0002-modo-padrao-de-extracao.md`: o padrão é `IMAGE_ONLY`; a verificação de OCR usa
   `IMAGE_AND_TEXT`, que é um dos modos de depuração.
7. `docs/specs/M2/feat-despesas-itens-da-nota.md`: o contrato da seção de itens.

**Estado atual:** `ExtractedReceiptData` não tem itens. O prompt pede `merchantName`, `amount`,
`date`, `category` e `confidence`; o schema só declara esses campos. O parser ignora chaves
extras. `ReviewExpenseViewModel` preenche os campos gerais e deixa `items` vazio.

## 3. Decisões já tomadas

- `ExtractedReceiptData` ganha `items: List<ExpenseItem> = emptyList()` e continua `Serializable`,
  porque viaja pelo `SavedStateHandle`.
- O schema pede `items` como lista de objetos com `name`, `quantity` e `unitPrice`. `quantity` é
  número decimal quando necessário e `unitPrice` é o valor unitário em reais, no mesmo formato de
  `amount`.
- O parser é tolerante: lista ausente, nula, vazia ou que não seja uma lista vira lista vazia. Um
  item sem nome, com quantidade não positiva ou sem valor unitário legível é descartado sozinho;
  os demais itens e os campos gerais continuam válidos.
- O parser não calcula total de item nem corrige a soma da nota. Também não cria item para
  completar o total.
- O item extraído recebe um `id` novo. A pessoa pode editar ou remover antes de salvar, pelo
  formulário de M2.25.
- A verificação real usa `IMAGE_AND_TEXT` para exercitar OCR + prompt. O padrão de produção
  continua `IMAGE_ONLY`, conforme o ADR 0002.

## 4. Tarefas

### M2.26 — Extrair nome, quantidade e valor unitário dos itens na análise

- **O que:** pedir os itens ao modelo, interpretá-los no parser e preencher a seção de itens da
  revisão, sem inventar dados.
- **Arquivos:** alterar `domain/model/ExtractedReceiptData.kt`,
  `data/remote/GeminiReceiptAnalyzer.kt`, `data/remote/ReceiptJsonParser.kt`,
  `ui/screens/review/ReviewExpenseViewModel.kt`,
  `app/src/test/java/com/oncheck/app/data/remote/ReceiptJsonParserTest.kt`,
  `app/src/test/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzerPromptTest.kt`; criar
  `app/src/androidTest/java/com/oncheck/app/data/remote/ReceiptItemsFixtureTest.kt` e
  `docs/benchmarks/itens-fixtures-sinteticas.md`.
- **Como:**
  1. Em `ExtractedReceiptData`, acrescente `items: List<ExpenseItem> = emptyList()`.
  2. No schema de resposta, acrescente:

     ```kotlin
     "items" to Schema.array(
         Schema.obj(
             properties = mapOf(
                 "name" to Schema.string(nullable = true),
                 "quantity" to Schema.double(nullable = true),
                 "unitPrice" to Schema.double(nullable = true),
             ),
             nullable = true,
         ),
         nullable = true,
     )
     ```

  3. No prompt, peça `items` além das chaves atuais e explique:
     - cada item tem `name`, `quantity` e `unitPrice`;
     - `quantity` aceita fração (`1.5`) e `unitPrice` é em reais (`7.00`), não em centavos;
     - só inclua linhas que sejam produtos ou serviços;
     - se não houver itens legíveis, devolva `items: []`, sem inventar item nem completar a soma.
  4. No parser, leia `items` como `JsonElement?`, aceite apenas `JsonArray` e leia cada elemento
     como `JsonObject`. Para cada item: nome precisa ser string não vazia; quantidade passa por
     `QuantityFormatter.parse`; `unitPrice` passa por `asAmountText` e
     `MoneyFormatter.centsFromText`. Descarte o item se qualquer um falhar. Preserve os campos
     gerais mesmo quando um item for descartado.
  5. Em `ReviewExpenseViewModel.initialize`, use `receipt.items` no `ExpenseFormState`. A seção já
     permite editar e remover; não crie outro formulário.
  6. Testes de parser com os casos da tabela abaixo, usando `today = LocalDate.of(2026, 11, 15)` e
     `zone = ZoneId.of("America/Sao_Paulo")`. Nos testes de análise, use as seis fixtures e o
     `gabarito.json`.
  7. Crie `ReceiptItemsFixtureTest` como teste de instrumentação opt-in:
     - lê cada PNG de `app/src/androidTest/assets/receipts/`;
     - roda `MlKitReceiptTextRecognizer` e `GeminiReceiptAnalyzer` com `ExtractionMode.IMAGE_AND_TEXT`;
     - compara estabelecimento, valor, data e categoria com o gabarito;
     - compara a quantidade de itens e, para cada item, nome normalizado (maiúsculas, sem acento,
       espaços comprimidos), quantidade e valor unitário em centavos;
     - acumula as falhas de todas as fixtures e falha no fim com um relatório por arquivo, para
       não parar na primeira;
     - só executa quando receber o argumento `aiFixtures=true`; sem ele, use
       `Assume.assumeTrue` e registre no log que a verificação real é opt-in.
  8. Registre em `docs/benchmarks/itens-fixtures-sinteticas.md` a data, o modelo, o modo, o
     ambiente e uma tabela por fixture com esperado, lido, itens e resultado (passou/falhou).
     Registre falhas reais, não as esconda.

  Comportamento do parser para os itens:

  | Entrada | Resultado |
  |---|---|
  | `items` com 2 itens válidos | 2 `ExpenseItem`, nomes sem espaços nas pontas |
  | `quantity` como número `6` ou texto `"1,5"` | aceito |
  | `unitPrice` como número `7` ou texto `"7,00"` | 700 centavos |
  | `items` ausente, `null`, `[]` ou objeto | lista vazia, campos gerais preservados |
  | item sem `name` ou com nome em branco | item descartado |
  | `quantity` zero, negativa ou ilegível | item descartado |
  | `unitPrice` ausente, zero ou ilegível | item descartado |
  | um item inválido entre dois válidos | os dois válidos permanecem; a nota não falha |
  | chaves extras no item | ignoradas |
  | campos gerais inválidos | falha geral como hoje; itens não mudam a mensagem |

- **Critérios de aceitação:**
  - [ ] A resposta estruturada e o parser representam zero ou mais itens com nome, quantidade e
    valor unitário.
  - [ ] Itens reconhecidos aparecem preenchidos na seção de itens da revisão e podem ser
    corrigidos antes de salvar.
  - [ ] Respostas sem itens ou com itens inválidos não inventam dados nem impedem a revisão dos
    campos gerais válidos.
  - [ ] Testes cobrem parsing válido, lista vazia e dados de item inválidos.
  - [ ] O fluxo de OCR e IA/prompt é executado com as seis fixtures sintéticas, e os resultados
    são comparados com seus gabaritos.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:ktlintCheck`.
  Depois, no emulador com rede e Play Services, com o APK depurável instalado:

  ```text
  ./gradlew :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.oncheck.app.data.remote.ReceiptItemsFixtureTest \
    -Pandroid.testInstrumentationRunnerArguments.aiFixtures=true
  ```

  A chamada real depende de `app/google-services.json` (já versionado) e do App Check de debug.
  O Gradle desinstala o app ao fim do `connectedDebugAndroidTest`; em um emulador cujos dados
  devam ser preservados, acrescente
  `-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` ao comando acima.
  Se o Firebase recusar o token, copie o token exibido no logcat para o console do Firebase; o
  token não entra no repositório. O emulador precisa de Google Play Services e internet. Registre
  em `docs/benchmarks/itens-fixtures-sinteticas.md` o resultado por imagem, inclusive falhas de
  OCR ou de extração. No app, escaneie ao menos uma fixture com a IA habilitada e confira a seção
  de itens preenchida, editável e removível antes de salvar.
- **Não fazer:** exigir que a soma dos itens seja igual ao total; preencher item fictício para
  completar um recibo; mandar o histórico de despesas no prompt; mudar o modo padrão de extração.

## 5. Fora do escopo

- Exibir os itens no detalhe da despesa: `feat/detalhe-despesa-itens` (M3.16).
- Editar o texto do OCR antes de enviar ao modelo: `feat/ia/revisao-inteligente` já só exibe.
- Extrair itens no fallback offline: o parser heurístico continua só com os campos gerais.
- Trocar o modelo ou o modo padrão: `spike/ia/avaliar-modelos-llm` e ADR 0002.

## 6. Pegadinhas

- `Schema.array` recebe o schema do item, não uma lista de schemas. Confirme a assinatura no
  artefato `firebase-ai` se a compilação reclamar.
- `quantity` pode vir como número JSON ou string. `JsonPrimitive.content` resolve os dois, mas
  trate `JsonNull` e objetos como inválidos.
- `MoneyFormatter.centsFromText` espera reais, não centavos. Não multiplique de novo.
- `BigDecimal` com escalas diferentes não é igual com `==`; normalize nos testes e na comparação
  das fixtures.
- O parser não pode derrubar a análise inteira por causa de `items` com tipo errado. Use
  `JsonElement` e verifique o tipo antes de iterar.
- As fixtures ficam nos assets do APK de teste, não nos assets do app.
- O emulador não representa a IA da release. A verificação aqui é do fluxo e do prompt; a
  validação no APK de release fica registrada como pendência.

## 7. Commits sugeridos

```text
feat(ia): pedir itens no prompt e no schema da nota              refs #98
feat(ia): interpretar itens na resposta e preencher a revisao    refs #98
test(ia): cobrir itens no parser e nas seis fixtures             refs #98
docs(benchmark): registrar extracao de itens nas fixtures        refs #98
```

## 8. Para a pessoa revisar

- Escaneie `alimentacao.png` e confira os três itens, quantidades e valores unitários.
- Remova um item extraído e edite a quantidade de outro antes de salvar.
- Use uma resposta sem itens (ou uma nota sem produtos) e confirme que a revisão abre normal.
- Rode a verificação das seis fixtures e leia o relatório antes de aceitar o PR.
