# ADR 0002 — Modo padrão de extração de recibos

- **Status:** Aceito
- **Data:** 2026-12-02
- **Spike de origem:** `spike/benchmark-extracao` (M2.15, M2.16, M2.17)
- **Relatório:** [`docs/benchmarks/extracao-de-recibos.md`](../benchmarks/extracao-de-recibos.md)

## Contexto

O pipeline híbrido implementado em `feat/ia/pipeline-hibrido` disponibilizou três modos de extração para o `ReceiptAnalysisCoordinator`:

1. `IMAGE_AND_TEXT` (`imagem com texto`): executa o OCR local (ML Kit) antes da chamada remota e envia a imagem junto ao texto reconhecido para o Gemini (`gemini-3.5-flash-lite` via Firebase AI Logic).
2. `IMAGE_ONLY` (`só imagem`): envia apenas a imagem para o Gemini.
3. `TEXT_ONLY` (`só texto`): executa o OCR local e envia apenas o texto para o Gemini.

O modo `IMAGE_AND_TEXT` havia sido escolhido como padrão inicial por hipótese, sob o pressuposto de que o texto do OCR ajudaria o modelo a evitar erros de leitura em dígitos. A seção 2.1 do roadmap determinou medir os três modos em 20 a 30 notas reais antes de consolidar o desenho.

## Números medidos (30 notas reais, `2026-12-02`)

| Modo | Valor exato (22 avaliáveis) | Data exata (17 avaliáveis) | Categoria exata (30 notas) | Latência média total | Latência média OCR |
|---|---|---|---|---|---|
| `imagem com texto` | 17/22 (77,27%) | 13/17 (76,47%) | 21/30 (70,00%) | 4.081,1 ms | 960,3 ms |
| `só imagem` | **18/22 (81,82%)** | 13/17 (76,47%) | 20/30 (66,67%) | **2.604,7 ms** | 0,0 ms |
| `só texto` | 14/22 (63,64%) | 13/17 (76,47%) | 20/30 (66,67%) | 2.528,2 ms | 942,2 ms |

No modo offline (`imagem com texto` sem internet), o fallback heurístico (`OfflineReceiptParser`) devolveu valor e estabelecimento em **19/30** notas (acerto exato de `13/22` em valor, `9/17` em data e `14/30` em categoria, em `1.095,8 ms` médios).

## Regra de decisão aplicada

A regra definida antes da medição em `docs/specs/M2/spike-benchmark-extracao.md` (M2.17) foi avaliada na ordem exata:

1. **Etapa 1 — `imagem com texto` vence `só imagem` por ≥ 3,0 pp em valor ou em data?**
   - Em valor: `77,27% - 81,82% = -4,55 pp` (abaixo do limiar de `+3,0 pp`).
   - Em data: `76,47% - 76,47% = 0,00 pp` (abaixo do limiar de `+3,0 pp`).
   - **Não acionada.**
2. **Etapa 2 — Diferença < 3,0 pp e latência extra < 500 ms?**
   - Em data houve empate (`0,00 pp`), mas a latência adicional média foi **`4.081,1 ms - 2.604,7 ms = +1.476,4 ms`** (quase três vezes o limite de `500 ms`).
   - **Acionada a favor de `só imagem`.**
3. **Etapa 3 — `só imagem` vence por ≥ 3,0 pp?**
   - Em valor, `só imagem` superou `imagem com texto` em **`81,82% - 77,27% = +4,55 pp`** (e `+3,33 pp` considerando todas as 30 notas: `60,00%` vs. `56,67%`), sem perda em data (`0,00 pp`).
   - **Também acionada a favor de `só imagem`.**
4. **Etapa 4 — `só texto`:** nunca vira padrão; confirmou que remover a imagem reduz o acerto exato em valor para `63,64%` (`-18,18 pp` frente a `só imagem`).

## Decisão

Definir **`ExtractionMode.IMAGE_ONLY` (`só imagem`)** como modo padrão em `ReceiptAnalysisCoordinator` (e como modo inicial em `DebugExtractionMode`), mantendo o OCR local apenas para validação cruzada e fallback offline.

### Consequência técnica observada

No código herdado de `feat/ia/pipeline-hibrido`, `ReceiptAnalysisCoordinator` pula o OCR por completo quando `mode == ExtractionMode.IMAGE_ONLY`, o que faz com que `ReceiptValidator` receba `ocr = null` e `createOfflineResult` não tenha texto ao perder conexão. Para não ampliar o escopo deste spike (restrito à troca da constante do modo padrão), o ajuste do coordenador para executar o OCR em paralelo na validação e/ou sob demanda no fallback offline deverá ser tratado em issue de acompanhamento dedicada.

## O que faria esta decisão ser revista

- Troca de modelo LLM no Firebase AI Logic (por exemplo, novo modelo avaliado em `spike/ia/avaliar-modelos-llm`) em que o apoio do texto de OCR volte a produzir ganho ≥ 3 pp em valor ou data.
- Melhoria substancial na latência do OCR ou paralelização total com a chamada de rede em dispositivos-alvo, reduzindo a sobrecarga medida para menos de `500 ms` e revertendo o empate/desvantagem em acurácia.
- Mudança no prompt ou na extração de itens (`M2.26`) em que o texto de OCR melhore de forma mensurável a leitura de nomes de produtos, quantidades ou preços unitários.
