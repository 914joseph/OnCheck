# Relatório de extração de recibos

- **Modelo avaliado:** `gemini-3.5-flash-lite` (Firebase AI Logic — `GenerativeBackend.googleAI()`)
- **OCR local:** ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`)
- **Data da medição:** 2026-12-02
- **Ambiente:** emulador `Medium_Phone_API_37.0` (API 37), build depurável (`app-debug`), imagens decodificadas com `decodeSampledBitmap` (limite de `2048 px`), Wi-Fi estável nas passagens online e Wi-Fi/dados desativados na passagem offline
- **Planilhas:** [`modelo-resultados.csv`](modelo-resultados.csv) (90 execuções online: 30 notas × 3 modos) e [`offline.csv`](offline.csv) (30 execuções offline em `imagem com texto`)

## 1. Composição do dataset

Foram executadas todas as **30 notas** do dataset local (`01` a `30`, fora do repositório):

| Tipo (`tipo`) | Notas | Quantidade | Notas com valor avaliável | Notas com data avaliável |
|---|---|---|---|---|
| `nitida` | `01`–`08` | 8 | 5 (`04`, `05`, `07` ilegíveis/cobertos) | 8 |
| `amassada` | `09`–`14` | 6 | 3 (`11`, `12`, `13` ilegíveis/divergentes) | 2 (`09`–`12` ilegíveis/ausentes) |
| `escura` | `15`–`18` | 4 | 2 (`16`, `17` ilegíveis/cobertos) | 3 (`15` ausente) |
| `longa` | `19`–`22` | 4 | 4 | 1 (`20`, `21`, `22` ausentes) |
| `variada` | `23`–`30` | 8 | 8 | 3 (`23`, `25`–`27`, `29` ausentes/ilegíveis) |
| **Total** | `01`–`30` | **30** | **22** | **17** |

> **Critério para campos avaliáveis:** todas as 30 notas permanecem nas planilhas e nos totais de falhas e categorias. Para `valor` e `data`, notas em que o campo original está coberto por tarja, ausente ou com valores divergentes/ilegíveis recebem `valor_correto`/`data_correta` igual a `ausente` ou `ilegivel` (`*_ok = n/a`) para não penalizar nem premiar chutes sobre informação inexistente.

## 2. Acerto exato por campo e por modo

- **Valor:** igual ao centavo (`valor_lido == valor_correto`).
- **Data:** igual ao dia (`data_lida == data_correta`).
- **Categoria:** igual ao ID (`categoria_lida == categoria_correta`).
- **Falhas:** chamadas que retornaram erro de análise/parse (`ReceiptAnalysisException`). Todas permanecem no denominador.

| Modo | Valor exato (avaliáveis) | Valor exato (sobre 30) | Data exata (avaliáveis) | Data exata (sobre 30) | Categoria exata (30) | Falhas |
|---|---|---|---|---|---|---|
| `imagem com texto` | 17/22 (**77,27%**) | 17/30 (56,67%) | 13/17 (**76,47%**) | 13/30 (43,33%) | **21/30 (70,00%)** | 7/30 |
| `só imagem` | **18/22 (81,82%)** | **18/30 (60,00%)** | 13/17 (**76,47%**) | 13/30 (43,33%) | 20/30 (66,67%) | 7/30 |
| `só texto` | 14/22 (63,64%) | 14/30 (46,67%) | 13/17 (**76,47%**) | 13/30 (43,33%) | 20/30 (66,67%) | 7/30 |

### Valor exato por tipo de nota (avaliáveis)

| Tipo | `imagem com texto` | `só imagem` | `só texto` |
|---|---|---|---|
| `nitida` | 5/5 (100%) | 5/5 (100%) | 5/5 (100%) |
| `amassada` | 3/3 (100%) | 3/3 (100%) | 1/3 (33,33%) |
| `escura` | 0/2 (0%) | 1/2 (50,00%) | 0/2 (0%) |
| `longa` | 2/4 (50,00%) | 2/4 (50,00%) | 1/4 (25,00%) |
| `variada` | 7/8 (87,50%) | 7/8 (87,50%) | 7/8 (87,50%) |

## 3. Latência média por modo

| Modo | `ocr_ms` médio | `modelo + validação` médio | `total_ms` médio | Diferença vs. `só imagem` |
|---|---|---|---|---|
| `imagem com texto` | 960,3 ms | 3.120,8 ms | **4.081,1 ms** | **+1.476,4 ms** |
| `só imagem` | 0,0 ms | 2.604,7 ms | **2.604,7 ms** | — |
| `só texto` | 942,2 ms | 1.586,0 ms | **2.528,2 ms** | -76,5 ms |

O custo adicional do modo `imagem com texto` sobre `só imagem` foi de **1.476,4 ms** (+1,48 s), composto pelos **960,3 ms** médios do OCR local no ML Kit somados a **+516,1 ms** médios de processamento no modelo com o texto anexado ao prompt.

## 4. Resultado do modo offline

Executado no modo `imagem com texto` com Wi-Fi e dados móveis desativados (`offline.csv`):

- **Devolveu valor e estabelecimento (não falhou):** **19/30 (63,33%)**
- **Falhou com `OfflineReceiptAnalysisException`:** **11/30 (36,67%)** (`05`, `07`, `09`, `10`, `13`, `15`, `16`, `17`, `19`, `23`, `26`)
- **Acerto exato nos campos (com fallback heurístico `OfflineReceiptParser`):**
  - Valor exato: **13/22 (59,09%)** avaliáveis (`13/30 = 43,33%`)
  - Data exata: **9/17 (52,94%)** avaliáveis (`9/30 = 30,00%`)
  - Categoria exata: **14/30 (46,67%)**
- **Latência média offline:** **1.095,8 ms** totais (`1.054,1 ms` de OCR + `41,7 ms` de falha de conexão e parser heurístico).

## 5. Observações sobre estabelecimento e falhas

- **Estabelecimento (julgamento qualitativo, fora da métrica numérica):** em notas com cabeçalho legível, `imagem com texto` e `só imagem` produziram nomes equivalentes na grande maioria dos casos. O apoio do OCR preservou melhor a grafia completa na nota `06` (`FERRAGENS & MATERIAIS DE CONSTRUÇÃO SÃO JOSÉ` vs. `SÃO JOSÉ` em `só imagem`), enquanto em `só texto` houve distorções típicas de OCR (`TORNAIA GRIL` na `13`, `ALIR TOAL` na `15`, `LANCHONETEE PASTELA LARIA` na `30`).
- **Causa principal das 7 falhas por modo (`ReceiptAnalysisException`):** em quase todas as falhas online (`11`, `13`, `15`, `21`, `22`, `27`), o nome do estabelecimento estava ausente, coberto por tarja de anonimização ou desfocado. Como o prompt instrui a retornar `null` sem inventar dados e `ReceiptJsonParser` rejeita a resposta inteira quando `merchantName` ou `amount` é `null`, a nota falha mesmo quando o valor total estava legível (`21`, `22`, `27`). Na nota `18` (`escura`), apenas `só imagem` conseguiu extrair valor e data corretos (`19,30` e `2019-08-24`).
- **Limitação observada no modo `só imagem` atual:** no código atual de `ReceiptAnalysisCoordinator`, quando `mode == ExtractionMode.IMAGE_ONLY`, o OCR não é executado antes da chamada remota (`ocr = null`), o que hoje impede a validação cruzada do valor contra o texto e deixa `createOfflineResult` sem texto ao cair em erro de conexão. Conforme a regra da decisão, ajustar essa orquestração para manter o OCR em validação/fallback offline sem atrasar o caminho principal fica como acompanhamento fora do escopo deste spike.

## 6. Aplicação da regra de decisão

Aplicando a regra definida em M2.17 na ordem:

1. **"`Imagem com texto` ganha de `só imagem` por 3 pp ou mais em valor ou em data":**
   - Valor: `77,27% - 81,82% = -4,55 pp` (não ganhou).
   - Data: `76,47% - 76,47% = 0,00 pp` (não ganhou).
2. **"Diferença menor que 3 pp: fica `imagem com texto` se custar < 500 ms a mais; senão fica `só imagem`":**
   - Em data a diferença foi `0,00 pp`, porém a latência adicional foi de **+1.476,4 ms** (`> 500 ms`).
3. **"`Só imagem` ganha por 3 pp ou mais: o padrão vira `só imagem`, e o OCR continua só para validar e para o modo offline":**
   - Em valor, `só imagem` venceu por **+4,55 pp** (`81,82%` vs. `77,27%`; e `+3,33 pp` sobre as 30 notas: `60,00%` vs. `56,67%`), além de ser **1,48 s** mais rápido.
4. **"`Só texto` nunca vira padrão":** serviu como controle e confirmou que depender só do OCR derruba o acerto de valor em notas amassadas/longas (`63,64%` vs. `81,82%`).

**Decisão:** alterar o modo padrão de extração para **`só imagem` (`ExtractionMode.IMAGE_ONLY`)**.
