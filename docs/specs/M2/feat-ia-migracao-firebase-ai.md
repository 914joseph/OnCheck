# Spec — `feat/ia/migracao-firebase-ai`

| | |
|---|---|
| Fase | M2 · Prioridade P1 · Tamanho M |
| Depende de | `feat/ia/saida-estruturada`, `fix/ia/modelo-do-gemini` (já na `main`) |
| Épico | IA de recibos |
| Issues | M2.5, M2.6, M2.7 |
| Adequado para | Só com a pessoa no loop. Criar o projeto no Firebase e baixar o arquivo de configuração são passos de interface que o ZCode não faz. O resto é com o ZCode. |

## 1. Resultado esperado

O Gemini é chamado pelo Firebase AI Logic, a chave da API deixa de existir no código e no APK, e
os erros da rede aparecem para o usuário em palavras que ele entende.

## 2. Contexto

O SDK usado hoje, `com.google.ai.client.generativeai`, foi descontinuado, e o próprio README já
avisa. Além disso, a chave da IA vai dentro do APK, e qualquer pessoa que instale o app pode
extraí-la. O Firebase AI Logic resolve os dois: é o substituto mantido, e age como intermediário,
de modo que o app não carrega a chave. O Firebase é usado só para isso: os dados do app ficam no
Supabase (seção 2.2 do roadmap).

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: o que será trocado.
2. `app/src/main/java/com/oncheck/app/di/NetworkModule.kt`: injeta o analisador com a chave do
   `BuildConfig`.
3. `app/build.gradle.kts`: o bloco que lê `local.properties` e o `buildConfigField`.
4. `README.md`: seções "Configuração" e o aviso sobre o SDK descontinuado.

**Estado atual:** a chave `GEMINI_API_KEY` é lida de `local.properties` no build e vai para
`BuildConfig`. `NetworkModule` cria `GeminiReceiptAnalyzer(BuildConfig.GEMINI_API_KEY)`. O modelo
vem da constante `MODEL_NAME`, hoje `gemini-3.5-flash-lite` desde
`fix/ia/modelo-do-gemini` (M0.22): o `gemini-2.5-flash` passou a responder 404 para chaves novas.

## 3. Decisões já tomadas

- Provedor: Gemini Developer API, pelo free tier, que não exige conta de billing.
- `google-services.json` fica no diretório `app/` e é versionado. É a prática padrão; a chave de
  Android que ele contém é restrita ao pacote do app. A pessoa restringe a chave no console, em
  M2.5.
- O app volta a funcionar só depois que o arquivo de configuração estiver no lugar. Não há modo
  de compilar sem ele.
- Os erros continuam chegando à tela como mensagem em português dentro de `UiState.Error`.

## 4. Tarefas

### M2.5 — Projeto Firebase e troca do SDK

- **O que:** trocar a chamada ao Gemini para o Firebase AI Logic.
- **Arquivos:** alterar `build.gradle.kts` (raiz), `app/build.gradle.kts`,
  `data/remote/GeminiReceiptAnalyzer.kt`, `di/NetworkModule.kt`; criar `app/google-services.json`
  (a pessoa baixa).
- **Como, a pessoa, antes de o ZCode começar:**
  1. No console do Firebase, crie o projeto e adicione um app Android com o pacote `com.oncheck.app`.
  2. Baixe `google-services.json` e coloque em `app/`.
  3. No menu do Firebase, abra "AI Logic" e ative com o provedor Gemini Developer API.
  4. No Google Cloud, restrinja a chave de API do app Android por pacote e por impressão digital
     SHA-1 do certificado.
- **Como, o ZCode:**
  1. Em `build.gradle.kts` (raiz), declare o plugin `com.google.gms.google-services` na versão
     mais recente, com `apply false`. Em `app/build.gradle.kts`, aplique-o.
  2. Em `app/build.gradle.kts`, acrescente
     `implementation(platform("com.google.firebase:firebase-bom:<versão mais recente>"))` e
     `implementation("com.google.firebase:firebase-ai")`. Remova
     `implementation("com.google.ai.client.generativeai:generativeai:0.9.0")`.
  3. Em `GeminiReceiptAnalyzer`, troque a criação do modelo pelo Firebase. A forma exata depende
     da versão do SDK: confira em <https://firebase.google.com/docs/ai-logic/get-started?platform=android>
     antes de escrever. O ponto de partida é
     `Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(...)`.
  4. Aproveite e peça a saída estruturada em JSON pelo recurso de schema do SDK novo, com o
     mesmo formato que o `ReceiptJsonParser` já espera. Se o recurso exigir uma classe
     `@Serializable`, crie `ReceiptDto` em `data/remote` espelhando as chaves do prompt.
  5. Mantenha `responseMimeType = "application/json"` e o prompt atual.
  6. `NetworkModule` passa a fornecer o analisador sem chave.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` e `./gradlew :app:testDebugUnitTest` passam.
  - [ ] `grep -rn "generativeai" app build.gradle.kts` não retorna nada.
  - [ ] No aparelho, a leitura de uma nota de teste devolve estabelecimento, valor, data e
    categoria preenchidos.
- **Verificação:** os dois comandos e o grep. No aparelho: escanear uma nota.
- **Não fazer:** adicionar Analytics, Crashlytics ou Remote Config. Ativar o App Check. Usar o
  provedor Vertex AI, que exige billing.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M2.6 — Tirar a chave do projeto

- **O que:** remover a chave da IA do build e atualizar o README.
- **Arquivos:** alterar `app/build.gradle.kts`, `README.md`.
- **Como:**
  1. Em `app/build.gradle.kts`, apague o bloco `localProperties`, a constante `geminiApiKey` e a
     linha `buildConfigField`.
  2. Se nenhum arquivo usar `BuildConfig` (`grep -rn "BuildConfig" app/src/main`), remova também
     `buildConfig = true` de `buildFeatures`.
  3. No README: troque o passo da `GEMINI_API_KEY` pelos quatro passos que a pessoa fez em M2.5,
     remova o aviso sobre o SDK descontinuado e diga que a IA passa pelo Firebase AI Logic.
- **Critérios de aceitação:**
  - [ ] `grep -rn "GEMINI_API_KEY" . --exclude-dir=build --exclude-dir=.gradle --exclude-dir=.idea`
    não retorna nada, fora de `local.properties`.
  - [ ] O README não menciona mais chave de IA no `local.properties`.
  - [ ] `./gradlew :app:assembleDebug` passa.
- **Verificação:** o grep e o comando. A pessoa remove a linha `GEMINI_API_KEY` do
  `local.properties`: o ZCode não lê nem altera esse arquivo.
- **Não fazer:** ler ou imprimir `local.properties`.

### M2.7 — Erros com mensagem e revisão do modelo

- **O que:** mapear as falhas da chamada em erros com mensagem em português, e rever o nome do
  modelo.
- **Arquivos:** criar `app/src/main/java/com/oncheck/app/domain/model/ReceiptError.kt` e
  `app/src/test/java/com/oncheck/app/domain/model/ReceiptErrorTest.kt`; alterar
  `data/remote/GeminiReceiptAnalyzer.kt`, `ui/screens/scanner/ScannerViewModel.kt`.
- **Como:**
  1. O erro tipado, com a mensagem:

     ```kotlin
     enum class ReceiptError(val userMessage: String) {
         SEM_CONEXAO("Sem internet. Conecte-se e tente de novo, ou preencha manualmente."),
         LIMITE_DE_USO("A IA atingiu o limite de uso. Tente mais tarde ou preencha manualmente."),
         CONTEUDO_BLOQUEADO("A IA não conseguiu analisar esta imagem. Tente outra foto."),
         TEMPO_ESGOTADO("A análise demorou demais. Tente de novo."),
         DESCONHECIDO("Não foi possível analisar o recibo."),
     }
     ```

  2. Em `GeminiReceiptAnalyzer`, a função `fun Throwable.toReceiptError(): ReceiptError` mapeia
     as exceções. `IOException` vira `SEM_CONEXAO`. Para as exceções do SDK, confira a hierarquia
     no código-fonte do `firebase-ai` no cache do Gradle e mapeie cota e conteúdo bloqueado.
     Qualquer outra vira `DESCONHECIDO`.
  3. `ScannerViewModel` deixa de usar `exception.message` e passa a mostrar
     `ReceiptError.userMessage`. O analisador lança ou devolve o erro tipado.
  4. Modelo: a constante `MODEL_NAME` está em `gemini-3.5-flash-lite`. Confira se
     `gemini-3.8-flash`, que o Google recomenda, já responde sem 503 (em 2026-11-29 ele e o
     `gemini-3.7-flash` davam 503, alta demanda). Se responder, troque a constante e teste no
     aparelho; senão mantenha a atual e registre no PR. Deixe o nome numa constante só, com um
     comentário dizendo para rever a cada fase.
- **Critérios de aceitação:**
  - [ ] Em modo avião, a tela mostra a mensagem de `SEM_CONEXAO`.
  - [ ] `ReceiptErrorTest` cobre o mapeamento de `IOException` e de uma exceção qualquer.
  - [ ] `CancellationException` continua sendo relançada, e não convertida em erro.
- **Verificação:** `./gradlew :app:testDebugUnitTest :app:assembleDebug`. No aparelho: modo
  avião, e uma foto sem nota alguma.
- **Não fazer:** mostrar `exception.message` ao usuário.

## 5. Fora do escopo

- Supabase, contas e push: épicos M4 e M6. O Firebase fica só com a IA.
- Outros produtos Firebase: não estão planejados.
- Modo offline com leitura da nota: `feat/ia/pipeline-hibrido`.

## 6. Pegadinhas

- Sem `google-services.json`, o build falha logo no plugin. É o sinal de que o passo da pessoa
  não foi feito.
- A lista de `/v1beta/models` ainda mostra `gemini-2.5-flash`, mas gerar com ele dá 404 para chave
  nova. Não confie na lista: teste uma chamada.
- 503 com "This model is currently experiencing high demand" é do Google. Espere e repita antes
  de concluir que o modelo não serve.
- Com o SDK antigo, a resposta de erro aparece na tela como JSON cru (`MissingFieldException:
  Field 'details'`). É efeito do SDK descontinuado e some com o mapeamento desta tarefa.
- O SDK do Firebase precisa do Google Play services no aparelho ou emulador. Use uma imagem de
  emulador com Google APIs, e não a pura.
- As classes de exceção do SDK mudam de nome entre versões. Não acerte de memória: abra o
  código-fonte no cache do Gradle.
- `CancellationException` é `Exception`. Um `catch (exception: Exception)` genérico a engole e
  cancela errado. Relance antes, como o código já faz.
- O Gradle daemon deste projeto roda em JDK 25. O plugin do google-services roda nesse JDK sem
  configuração extra; se reclimar, relate em vez de trocar o JDK.

## 7. Commits sugeridos

```text
build(ia): trocar o SDK do Gemini pelo Firebase AI Logic
build(ia): remover a chave de IA do BuildConfig
feat(ia): erros da analise com mensagem para o usuario
docs(readme): configurar o Firebase AI Logic
```

## 8. Para a pessoa revisar

- Escanear uma nota com internet: formulário preenchido com estabelecimento, valor, data e
  categoria.
- Modo avião: mensagem de sem internet, com "Tentar novamente" e "Preencher manualmente".
- Foto de um objeto que não é nota: mensagem de conteúdo, sem travar.
- Procurar `GEMINI_API_KEY` no APK do debug, por exemplo abrindo o APK como arquivo compacto:
  não pode aparecer.
