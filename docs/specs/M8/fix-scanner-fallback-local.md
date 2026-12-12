# Spec — `fix/scanner-fallback-local`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho P |
| Depende de | `feat/ia/pipeline-hibrido`, `feat/ia/revisao-inteligente` e `spike/benchmark-extracao` (já na `main`) |
| Épico | ia |
| Issues | Sem issue. Pedido direto da pessoa em 2026-12-12; cobre o "caminho local" da M8.13 (#118), que fica só com a mensagem de atestação |
| Adequado para | ZCode com a pessoa no loop: a verificação pede emulador com a IA recusada e sem internet |

## 1. Resultado esperado

Sempre que a IA não responder, por qualquer motivo e com ou sem internet, o app preenche a revisão
com o que o OCR leu no próprio aparelho e avisa para conferir; sem texto legível, pede outra foto ou
preenchimento manual.

## 2. Contexto

Em 2026-12-12 a pessoa testou o APK de release 0.2.2 no emulador e viu "Não foi possível analisar o
recibo.". O App Check com Play Integrity foi recusado (`403 App attestation failed`) e nada no app
oferecia a leitura local, embora fosse o desenho da seção 2.1 do roadmap: OCR no aparelho para
validação e para quando a IA falhar.

**Leia antes de começar** (nesta ordem):

1. `app/src/main/java/com/oncheck/app/domain/receipt/ReceiptAnalysisCoordinator.kt`: como o OCR, a
   chamada ao modelo e o parser local se encadeiam.
2. `docs/adr/0002-modo-padrao-de-extracao.md`: por que o modo padrão é `IMAGE_ONLY`.
3. `docs/ROADMAP.md`, seção 2.1: "se o híbrido não ganhar de A, o OCR fica só como validação e
   fallback offline".

**Estado anterior:**

- Em `IMAGE_ONLY` (o padrão desde a ADR 0002), o coordenador não rodava o OCR. O validador recebia
  `ocr = null`, o "texto reconhecido" não aparecia e não havia texto para o parser local.
- O parser local só era usado em `IOException` ou `ReceiptError.SEM_CONEXAO`. As outras falhas da IA
  (atestado recusado, cota, erro do servidor) viravam `ReceiptError.DESCONHECIDO`, que é a mensagem
  "Não foi possível analisar o recibo.".

## 3. Decisões já tomadas

Não redecida estas escolhas. Elas vêm do roadmap, de um spike ou da pessoa.

- **Modo padrão continua `IMAGE_ONLY`** (ADR 0002): no benchmark de 30 notas ele empatou em data e
  ganhou em valor, com 1,5 s a menos. O OCR não volta ao prompt.
- **O OCR roda sempre, em paralelo com a chamada remota em `IMAGE_ONLY`** (consequência técnica da
  ADR 0002): como nesse modo o texto não vai ao modelo, a leitura com IA não fica mais lenta.
- **A queda no parser local é automática, com aviso visível**, e não um botão "Continuar offline":
  decisão da pessoa em 2026-12-12 ("se IA não funcionou, faz apenas OCR e retorna com aviso de
  imprecisão"). Difere do passo 4 da M8.13; aquela issue fica só com a mensagem de atestação.
- **O aviso passa a se chamar `LOCAL_FALLBACK`**, no lugar de `OFFLINE_MODE`: a leitura local
  acontece também com internet.
- **Nada é inventado**: se o parser local não achar estabelecimento e valor, o app pede outra foto
  ou preenchimento manual.
- **O padrão do valor aceita um espaço depois da vírgula**: o ML Kit lê "R$ 43, 50" em fontes
  monoespaçadas, e sem isso o total lido era descartado.

## 4. Tarefas

### Correção — OCR sempre e leitura local em qualquer falha da IA

- **O que:** fazer o `ReceiptAnalysisCoordinator` rodar o OCR em todos os modos e devolver o
  resultado do `OfflineReceiptParser` em qualquer falha da IA.
- **Arquivos:** alterar `domain/receipt/ReceiptAnalysisCoordinator.kt`,
  `domain/receipt/OfflineReceiptParser.kt`, `domain/model/ExtractionWarning.kt`,
  `data/remote/GeminiReceiptAnalyzer.kt`, `ui/screens/scanner/ScannerViewModel.kt`,
  `ui/screens/review/ReviewExpenseScreen.kt`, `app/src/main/res/values/strings.xml`,
  `docs/AVALIACAO.md` e `docs/adr/0002-modo-padrao-de-extracao.md`; testes em
  `app/src/test/java/com/oncheck/app/domain/receipt/`.
- **Como:**
  1. No coordenador, iniciar o OCR e, em `IMAGE_ONLY`, a chamada ao modelo ao mesmo tempo; nos
     outros modos, esperar o texto antes de chamar o modelo. Esperar o OCR antes de montar a
     resposta, nos dois caminhos.
  2. Em qualquer falha do modelo, montar o resultado com `OfflineReceiptParser`, confiança `MEDIA`
     e o aviso `LOCAL_FALLBACK`. Sem estabelecimento ou valor, devolver
     `LocalReceiptAnalysisException`.
  3. Na revisão, mostrar a faixa `review_local_fallback_banner` quando o resultado vier da leitura
     local. No scanner, usar `scanner_local_analysis_failed` quando nem a IA nem o OCR conseguirem.
  4. Registrar a falha da IA em `Log.w` (classe da exceção e `ReceiptError`), sem dado do recibo:
     com a queda automática, o erro deixa de aparecer para o usuário.
  5. Aceitar `\s*` depois da vírgula em `RECEIPT_AMOUNT_REGEX`.
- **Casos de teste do coordenador:**

  | Modo | IA | OCR | Esperado |
  |---|---|---|---|
  | `IMAGE_ONLY` | responde | termina depois da chamada | modelo recebe só a imagem; resultado validado com o texto |
  | `IMAGE_AND_TEXT`, `TEXT_ONLY` | responde | com atraso | modelo só é chamado depois do OCR, com o texto |
  | qualquer | falha (conexão ou outro erro) | com total | resultado local com `LOCAL_FALLBACK` |
  | qualquer | falha | sem texto ou sem total | `LocalReceiptAnalysisException` |
  | qualquer | responde | `null` ou exceção | resultado da IA com `OCR_UNAVAILABLE` |
  | qualquer | — | cancelado | `CancellationException` propaga |

- **Critérios de aceitação:**
  - [ ] Com a IA recusada e internet ligada, um recibo com texto legível abre a revisão com os campos lidos no aparelho e o aviso de que a IA não analisou.
  - [ ] Sem internet, o mesmo acontece.
  - [ ] Sem texto legível, o scanner mostra "Não foi possível ler a nota automaticamente", com "Tentar novamente" e "Preencher manualmente", e nenhum campo é inventado.
  - [ ] Com a IA funcionando, o resultado segue vindo da IA, sem a faixa, e o valor lido "R$ 43, 50" pelo OCR não gera aviso falso.
  - [ ] A revisão vinda da leitura local é editável e salva.
  - [ ] A chamada ao modelo não espera o OCR em `IMAGE_ONLY`.
- **Verificação:**
  ```shell
  ./gradlew :app:testDebugUnitTest
  ./gradlew :app:assembleDebug
  ./gradlew ktlintCheck
  ```
  No emulador, com um build depurável e o token de debug do App Check fora do Firebase, escanear um
  recibo legível: a revisão abre com a faixa. Repetir no modo avião. Escanear uma foto sem texto:
  aparece a mensagem. Devolver o token registrado e escanear de novo: a revisão vem da IA, sem
  faixa. No log, `GeminiReceiptAnalyzer: Análise por IA falhou: …`.
- **Não fazer:** trocar o modo padrão, afrouxar o App Check, criar a mensagem específica de
  atestação (M8.13), ampliar as regras do parser local.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Mensagem específica de atestado recusado (`ATESTACAO_RECUSADA`): M8.13 (#118).
- Play Console e prova em aparelho real: M8.12 (#117).
- Receber só uma parte dos campos quando o parser acha o estabelecimento mas não o total, e
  recibos que imprimem "VALOR" em vez de "TOTAL" ou "A PAGAR" (a nota amassada da galeria é um
  exemplo): é regra do `OfflineReceiptParser`, da M2.11.

## 6. Pegadinhas

- **APK de release instalado no emulador não é depurável**: `run-as` falha, o banco não sai do
  aparelho e o build de debug não instala por cima (assinatura diferente). Não desinstale sem
  combinar com a pessoa; use um segundo emulador.
- **`Deferred.await()` pode devolver uma cópia da `CancellationException`**, com a original na
  causa. Teste de cancelamento confere tipo e causa, não identidade.
- **O rótulo do snackbar some antes do `uiautomator dump` terminar**: capture a tela logo depois do
  toque longo.
- **No modo só imagem a chamada ao modelo é feita em paralelo com o OCR**: um teste que só veja
  o resultado final não percebe a perda do paralelismo; use um reconhecedor com atraso e compare o
  instante da chamada ao modelo.

## 7. Commits sugeridos

```text
fix(scanner): usar o OCR local sempre e cair nele em qualquer falha da IA
fix(receipt): aceitar espaço depois da vírgula no valor lido por OCR
docs(spec): descrever a leitura local do scanner
```

## 8. Para a pessoa revisar

- Build de release no emulador (a IA é recusada lá): escanear um recibo legível e conferir a faixa
  e os campos; escanear a nota amassada e conferir a mensagem com a saída manual.
- Celular real com o APK de release: a IA só passa a responder depois da M8.12.
- Um erro passaria despercebido se o parser local entregasse um total errado com a faixa: confira
  o valor contra a foto em um recibo seu.
