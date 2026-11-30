# Spec — `fix/ia/modelo-do-gemini`

| | |
|---|---|
| Fase | M0 · Prioridade P0 · Tamanho P |
| Depende de | `fix/scanner-decodificacao-de-imagem` (já na `main`), só para a
  verificação no emulador |
| Épico | IA de recibos |
| Issues | M0.22 |
| Adequado para | ZCode, com a pessoa no loop. A troca é uma linha; a prova é uma leitura
  de recibo no emulador. |

## 1. Resultado esperado

Escanear uma nota volta a abrir a revisão preenchida, com a chave de IA que o projeto usa hoje.

## 2. Contexto

Em 2026-11-29 o Google passou a responder 404 a `gemini-2.5-flash`, o modelo fixo no app:
"This model models/gemini-2.5-flash is no longer available to new users. Please update your code
to use models/gemini-3.8-flash". A chave é válida: a lista de modelos responde 200. O pedido conta
no painel do AI Studio mesmo falhando, o que confunde quem olha só a contagem.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: a constante
   `MODEL_NAME`.
2. `README.md`: a linha que cita o modelo, na seção "Tecnologias".

**Estado atual (conferido em 2026-11-30, no `0099e5e`):** a constante e o README já estão em
`gemini-3.5-flash-lite`, desde `db84143` (PR #66), e `grep -rn "gemini-2.5-flash" app README.md` não
retorna nada. Não sobrou código para este branch alterar; o que ele entrega é a verificação, cujos
achados estão na seção 6.

## 3. Decisões já tomadas

- Modelo: `gemini-3.5-flash-lite`. Em 2026-11-29 foi o que respondeu, com a nota de teste certa na
  primeira tentativa. `gemini-3.8-flash`, `gemini-3.7-flash` e `gemini-3.5-flash` responderam 503
  (alta demanda) naquele horário.
- O nome fica numa constante só. Rever o modelo é tarefa de `feat/ia/migracao-firebase-ai` (M2.7).
- Nada mais muda: SDK, prompt e parser ficam como estão.

## 4. Tarefas

### M0.22 — Trocar o modelo do Gemini

- **O que:** levar para este branch a troca já feita na constante e atualizar o README. Os dois já
  entraram na `main` pelo `db84143` (PR #66); o que restou foi a verificação.
- **Arquivos:** alterar `data/remote/GeminiReceiptAnalyzer.kt` e `README.md`.
- **Como:**
  1. A constante fica `const val MODEL_NAME = "gemini-3.5-flash-lite"`.
  2. No README, troque `gemini-2.5-flash` por `gemini-3.5-flash-lite` e acrescente, depois da linha
     do SDK, uma frase dizendo que o modelo é revisado a cada fase de IA, porque o Google retira
     modelos.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` terminam com
    `BUILD SUCCESSFUL`.
  - [ ] `grep -rn "gemini-2.5-flash" app README.md` não retorna nada.
  - [ ] No emulador, escanear uma nota de teste abre a revisão com estabelecimento, valor, data e
    categoria preenchidos.
- **Verificação:** os dois comandos e o grep. No emulador, use uma nota falsa, sem dados de
  ninguém, e confira também o que ficou pendente na M0.10: foto em pé e de lado chegam na
  orientação certa. A orientação se confere pelo bitmap que chega ao analyzer (seção 6), não pela
  leitura da nota.
- **Não fazer:** trocar o SDK, o prompt ou o parser (`feat/ia/migracao-firebase-ai` e
  `feat/ia/saida-estruturada`). Escolher outro modelo sem testar. Imprimir ou copiar
  `local.properties`.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

## 5. Fora do escopo

- SDK novo, chave fora do APK e erros com mensagem: `feat/ia/migracao-firebase-ai`.
- Decodificação de imagem: `fix/scanner-decodificacao-de-imagem`.

## 6. Pegadinhas

- 503 com "This model is currently experiencing high demand" é do Google. Espere e repita antes de
  concluir que o modelo não serve.
- A lista de modelos ainda mostra `gemini-2.5-flash`, mas gerar com ele dá 404 para chave nova. Não
  confie na lista: teste uma chamada.
- Com o SDK antigo, a resposta de erro aparece na tela como JSON cru. É efeito do SDK descontinuado,
  corrigido em `feat/ia/migracao-firebase-ai` (M2.7).
- A leitura certa não prova a orientação: o `gemini-3.5-flash-lite` também lê a nota girada 90°.
  Para conferir a orientação, meça o bitmap que chega ao analyzer (um `Log` num build de
  diagnóstico, sem commit). Em 2026-11-30, na API 37, a nota em pé e a de lado com EXIF 6 chegaram
  720×1100, a mesma nota deitada sem EXIF chegou 1100×720, e a foto da câmera chegou 960×1280.
- A análise levou de 7 a 20 s nesse dia, não os 2 s das sessões anteriores. Espere a tela de
  revisão ou a de erro antes de conferir o resultado.

## 7. Commits sugeridos

```text
fix(ia): trocar o modelo do Gemini por um disponível para a chave
docs(readme): citar o modelo novo
```

## 8. Para a pessoa revisar

- Escaneie uma nota: o formulário abre preenchido, com a categoria certa.
- No AI Studio, a solicitação nova não dá erro.
