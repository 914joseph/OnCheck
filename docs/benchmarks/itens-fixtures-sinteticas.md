# Extração de itens nas seis fixtures sintéticas

- **Modelo avaliado:** `gemini-3.5-flash-lite` (Firebase AI Logic — `GenerativeBackend.googleAI()`)
- **OCR local:** ML Kit Text Recognition (`com.google.mlkit:text-recognition:16.0.1`)
- **Modo de extração:** `IMAGE_AND_TEXT` (imagem + texto do OCR), o mesmo usado pelo teste
  `ReceiptItemsFixtureTest`; o padrão de produção continua `IMAGE_ONLY`, conforme o ADR 0002.
- **Data da medição:** 2026-12-05, entre 00:23 e 00:24 (horário de Brasília)
- **Ambiente:** emulador `Medium_Phone_API_37.0` (API 37), build depurável (`app-debug`),
  Google Play Services e internet. A chamada depende de o token de debug do App Check do
  emulador estar registrado no projeto Firebase; o token não entra no repositório.
- **Comando:**

  ```shell
  ./gradlew :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.oncheck.app.data.remote.ReceiptItemsFixtureTest \
    -Pandroid.testInstrumentationRunnerArguments.aiFixtures=true \
    -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
  ```

  O último argumento não vem da spec. Sem ele, o Gradle desinstala o app ao fim do teste, o que
  apaga o banco do emulador e o token de debug do App Check junto.

## 1. Resultado geral

**As seis fixtures passaram:** 6 de 6 notas e 15 de 15 itens. Em cada nota, estabelecimento, total,
data e categoria lidos pela IA foram iguais ao gabarito, e cada item repetiu nome, quantidade e
valor unitário esperados. A comparação é exata por campo. O teste não exige que a soma dos itens
bata com o total da nota; nas seis fixtures ela bate.

| Fixture | Itens lidos / esperados | OCR local | Resultado |
|---|---|---|---|
| `alimentacao.png` | 3 / 3 | 369 caracteres | passou |
| `transporte.png` | 2 / 2 | 333 caracteres | passou |
| `lazer.png` | 2 / 2 | 317 caracteres | passou |
| `saude.png` | 3 / 3 | 374 caracteres | passou |
| `casa.png` | 3 / 3 | 380 caracteres | passou |
| `outros.png` | 2 / 2 | 324 caracteres | passou |

A saída do teste no logcat (tag `OnCheckFixtures`), sem cortes:

```text
Verificação das fixtures sintéticas
alimentacao.png: ok
  · OCR: 369 caracteres
  · lido: PADARIA PAO QUENTE LTDA · 43,50 · 2026-11-15 · ALIMENTACAO
  · item 1: PAO FRANCES · 6 × 1,25
  · item 2: CAFE COADO GRANDE · 2 × 7,00
  · item 3: QUEIJO MINAS FRESCAL · 1 × 22,00
transporte.png: ok
  · OCR: 333 caracteres
  · lido: POSTO AVENIDA CENTRAL · 175,00 · 2026-11-18 · TRANSPORTE
  · item 1: GASOLINA COMUM · 25 × 5,80
  · item 2: ADITIVO FLEX 200ML · 1 × 30,00
lazer.png: ok
  · OCR: 317 caracteres
  · lido: CINEMA ESTRELA SUL · 94,00 · 2026-11-20 · LAZER
  · item 1: INGRESSO INTEIRA 2D · 2 × 32,00
  · item 2: COMBO PIPOCA GRANDE · 1 × 30,00
saude.png: ok
  · OCR: 374 caracteres
  · lido: DROGARIA VIDA PLENA · 86,80 · 2026-11-21 · SAUDE
  · item 1: DIPIRONA 500MG 10CP · 2 × 12,90
  · item 2: VITAMINA C 1G 30CP · 1 × 36,00
  · item 3: PROTETOR SOLAR FPS50 · 1 × 25,00
casa.png: ok
  · OCR: 380 caracteres
  · lido: FERRAGENS CASA NOVA · 119,60 · 2026-11-23 · CASA
  · item 1: LAMPADA LED 9W · 4 × 14,90
  · item 2: EXTENSAO ELETRICA 5M · 1 × 42,00
  · item 3: FITA ISOLANTE 20M · 2 × 9,00
outros.png: ok
  · OCR: 324 caracteres
  · lido: PAPELARIA HORIZONTE · 63,00 · 2026-11-25 · OUTROS
  · item 1: CADERNO UNIVERSITARIO · 2 × 21,50
  · item 2: CANETA ESFEROGRAFICA · 5 × 4,00
```

## 2. Resultado por fixture

"Gabarito" vem de `app/src/androidTest/assets/receipts/gabarito.json`; "lido" é o que a IA
devolveu. Nome de item é comparado sem acento, em maiúsculas e com espaços comprimidos; aqui vão
como vieram na resposta.

### `alimentacao.png` — passou

| Campo | Gabarito | Lido |
|---|---|---|
| Estabelecimento | PADARIA PAO QUENTE LTDA | PADARIA PAO QUENTE LTDA |
| Total | R$ 43,50 | R$ 43,50 |
| Data | 2026-11-15 | 2026-11-15 |
| Categoria | `ALIMENTACAO` | `ALIMENTACAO` |
| Item 1 | PAO FRANCES · 6 × R$ 1,25 | PAO FRANCES · 6 × R$ 1,25 |
| Item 2 | CAFE COADO GRANDE · 2 × R$ 7,00 | CAFE COADO GRANDE · 2 × R$ 7,00 |
| Item 3 | QUEIJO MINAS FRESCAL · 1 × R$ 22,00 | QUEIJO MINAS FRESCAL · 1 × R$ 22,00 |

### `transporte.png` — passou

| Campo | Gabarito | Lido |
|---|---|---|
| Estabelecimento | POSTO AVENIDA CENTRAL | POSTO AVENIDA CENTRAL |
| Total | R$ 175,00 | R$ 175,00 |
| Data | 2026-11-18 | 2026-11-18 |
| Categoria | `TRANSPORTE` | `TRANSPORTE` |
| Item 1 | GASOLINA COMUM · 25 × R$ 5,80 | GASOLINA COMUM · 25 × R$ 5,80 |
| Item 2 | ADITIVO FLEX 200ML · 1 × R$ 30,00 | ADITIVO FLEX 200ML · 1 × R$ 30,00 |

### `lazer.png` — passou

| Campo | Gabarito | Lido |
|---|---|---|
| Estabelecimento | CINEMA ESTRELA SUL | CINEMA ESTRELA SUL |
| Total | R$ 94,00 | R$ 94,00 |
| Data | 2026-11-20 | 2026-11-20 |
| Categoria | `LAZER` | `LAZER` |
| Item 1 | INGRESSO INTEIRA 2D · 2 × R$ 32,00 | INGRESSO INTEIRA 2D · 2 × R$ 32,00 |
| Item 2 | COMBO PIPOCA GRANDE · 1 × R$ 30,00 | COMBO PIPOCA GRANDE · 1 × R$ 30,00 |

### `saude.png` — passou

| Campo | Gabarito | Lido |
|---|---|---|
| Estabelecimento | DROGARIA VIDA PLENA | DROGARIA VIDA PLENA |
| Total | R$ 86,80 | R$ 86,80 |
| Data | 2026-11-21 | 2026-11-21 |
| Categoria | `SAUDE` | `SAUDE` |
| Item 1 | DIPIRONA 500MG 10CP · 2 × R$ 12,90 | DIPIRONA 500MG 10CP · 2 × R$ 12,90 |
| Item 2 | VITAMINA C 1G 30CP · 1 × R$ 36,00 | VITAMINA C 1G 30CP · 1 × R$ 36,00 |
| Item 3 | PROTETOR SOLAR FPS50 · 1 × R$ 25,00 | PROTETOR SOLAR FPS50 · 1 × R$ 25,00 |

### `casa.png` — passou

| Campo | Gabarito | Lido |
|---|---|---|
| Estabelecimento | FERRAGENS CASA NOVA | FERRAGENS CASA NOVA |
| Total | R$ 119,60 | R$ 119,60 |
| Data | 2026-11-23 | 2026-11-23 |
| Categoria | `CASA` | `CASA` |
| Item 1 | LAMPADA LED 9W · 4 × R$ 14,90 | LAMPADA LED 9W · 4 × R$ 14,90 |
| Item 2 | EXTENSAO ELETRICA 5M · 1 × R$ 42,00 | EXTENSAO ELETRICA 5M · 1 × R$ 42,00 |
| Item 3 | FITA ISOLANTE 20M · 2 × R$ 9,00 | FITA ISOLANTE 20M · 2 × R$ 9,00 |

### `outros.png` — passou

| Campo | Gabarito | Lido |
|---|---|---|
| Estabelecimento | PAPELARIA HORIZONTE | PAPELARIA HORIZONTE |
| Total | R$ 63,00 | R$ 63,00 |
| Data | 2026-11-25 | 2026-11-25 |
| Categoria | `OUTROS` | `OUTROS` |
| Item 1 | CADERNO UNIVERSITARIO · 2 × R$ 21,50 | CADERNO UNIVERSITARIO · 2 × R$ 21,50 |
| Item 2 | CANETA ESFEROGRAFICA · 5 × R$ 4,00 | CANETA ESFEROGRAFICA · 5 × R$ 4,00 |

## 3. Fluxo completo no app

Além do teste de instrumentação, percorri o fluxo do app no mesmo emulador, com o APK depurável e
o modo padrão de produção (`IMAGE_ONLY`):

- `alimentacao.png`, escolhida pela galeria: a revisão abriu com estabelecimento, total, data e
  categoria da nota e com os três itens (6 × R$ 1,25, 2 × R$ 7,00 e 1 × R$ 22,00). A soma dos
  itens ficou em R$ 43,50, igual ao total; o total da nota não é alterado pela soma.
- Antes de salvar, troquei a quantidade do primeiro item para 8 e removi o terceiro. A soma
  passou a R$ 24,00 e o total da nota continuou R$ 43,50.
- Depois de salvar, a edição da despesa reabriu com os dois itens corrigidos. No banco, a tabela
  `expense_items` guarda a quantidade como texto normalizado (`8`, `2`) e o valor em centavos.
- Um comprovante sintético sem linhas de produto devolveu lista vazia: a revisão abriu com os
  campos gerais preenchidos e "Nenhum item adicionado.", e a despesa foi salva sem itens.

As capturas dessas telas ficam em `capturas/feat-ia-itens-da-nota/`, pasta local fora do Git.

## 4. Limitações e observações

- **Falha real registrada.** A primeira execução, em 2026-12-04 às 22h, foi recusada antes de o
  modelo responder: `Firebase App Check token is invalid`. O token de debug do emulador não estava
  registrado no projeto Firebase. Com o token registrado, as execuções seguintes passaram nas
  seis: uma em 2026-12-04 às 23h31, pelo mesmo teste disparado com `adb shell am instrument`, e
  duas pelo comando acima (2026-12-04 às 23h58 e 2026-12-05 às 00h23, já com o código final).
- **O modelo não é determinístico.** Cada execução é uma amostra. O resultado acima é o da última
  execução, com o código final do branch; quem rodar de novo deve comparar a saída com o gabarito,
  e não com esta tabela.
- **Emulador não representa a release.** A verificação prova o fluxo, o prompt e o parser. A
  leitura com o APK de release e App Check de produção (Play Integrity) fica para a release de
  avaliação, em aparelho real.
