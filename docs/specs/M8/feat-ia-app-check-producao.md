# Spec — `feat/ia/app-check-producao`

| | |
|---|---|
| Fase | M8 · Prioridade P0 · Tamanho M |
| Depende de | `feat/ia/migracao-firebase-ai` (na `main`), keystore de release definido pela pessoa |
| Épico | IA de recibos / Entrega para avaliadores |
| Issues | M8.11 (#116), M8.12 (#117), M8.13 (#118) |
| Adequado para | Só com a pessoa no loop. O código é do ZCode; criar o app no Play Console, vincular a Play Integrity API e registrar o SHA-256 no Firebase são passos de interface que o agente não faz. |

## 1. Resultado esperado

Um APK de release assinado, instalado fora da Google Play Store, consegue chamar o Gemini com
App Check enforced; quando a atestação falha, o avaliador vê uma mensagem clara e consegue
continuar manualmente ou com o parser offline.

## 2. Contexto

O Firebase AI Logic passou a exigir App Check em 2 de novembro de 2026. Hoje
`OnCheckApplication` instala o provedor de debug somente quando o APK é depurável:

```kotlin
if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance(),
    )
}
```

O build de release não instala provedor nenhum. Consequência: o APK que os avaliadores baixariam
hoje recebe erro de permissão do Firebase AI Logic, mesmo com internet. O App Check de debug
também não serve para avaliação, porque cada token de debug precisa ser cadastrado no console.

O Firebase documenta que o provedor Play Integrity atende apps distribuídos dentro e fora da
Google Play Store. Para distribuição exclusiva fora da loja, a configuração do app no App Check
deve usar `PLAY_RECOGNIZED` não exigido, `LICENSED` não exigido e integridade do aparelho no
nível `MEETS_DEVICE_INTEGRITY`. A Play Integrity API precisa estar vinculada ao mesmo projeto
do Firebase, e o SHA-256 do certificado de release precisa estar registrado.

**Leia antes de começar**

1. `app/src/main/java/com/oncheck/app/OnCheckApplication.kt`: onde o provedor é instalado.
2. `app/src/main/java/com/oncheck/app/data/remote/GeminiReceiptAnalyzer.kt`: a chamada que
   recebe o 403 e como os erros são convertidos.
3. `app/src/main/java/com/oncheck/app/ui/screens/scanner/ScannerViewModel.kt`: mensagens e
   estados de erro.
4. `app/src/main/java/com/oncheck/app/domain/model/ReceiptError.kt`: erros existentes.
5. `app/build.gradle.kts`: dependências do Firebase e BOM.
6. `docs/adr/0003-entrega-apk-avaliadores.md`: decisão e alternativas.
7. `docs/AVALIACAO.md`: requisitos do aparelho e limitações que serão atualizados.

**Estado atual:** `firebase-appcheck-debug` está em `implementation`; não há
`firebase-appcheck-playintegrity`. O app usa `Firebase.ai(backend = GenerativeBackend.googleAI())`
em `GeminiReceiptAnalyzer`. `ReceiptAnalysisCoordinator` só cai no parser offline quando a falha
é `IOException` ou `SEM_CONEXAO`; um 403 de App Check não aciona o fallback.

## 3. Decisões já tomadas

- O release usa Play Integrity; o debug continua com o provedor de debug. Não desligar App Check.
- O app será distribuído fora da Play Store; a configuração do App Check é "exclusivamente fora
  da Google Play Store", com integridade de aparelho.
- A chave de assinatura de release é estável e o SHA-256 é registrado no App Check. O keystore
  fica fora do repositório.
- Emulador, aparelho sem Google Play Services, com root ou custom ROM podem falhar; o guia
  exigirá celular real e o app manterá o cadastro manual.
- O código de erro novo é específico para atestação; não transformar qualquer falha em "sem
  conexão".

## 4. Tarefas

### M8.11 — Separar o provedor de App Check por build

- **O que:** instalar `PlayIntegrityAppCheckProviderFactory` no release e
  `DebugAppCheckProviderFactory` no debug, sem carregar a dependência de debug no APK de release.
- **Arquivos:** criar `app/src/debug/java/com/oncheck/app/AppCheckInitializer.kt` e
  `app/src/release/java/com/oncheck/app/AppCheckInitializer.kt`; alterar
  `app/src/main/java/com/oncheck/app/OnCheckApplication.kt`; alterar `app/build.gradle.kts`.
- **Como:**
  1. Em `app/build.gradle.kts`, adicione
     `implementation("com.google.firebase:firebase-appcheck-playintegrity")` e troque
     `firebase-appcheck-debug` para `debugImplementation`.
  2. Crie uma função comum `AppCheckInitializer.install()` em cada source set. No debug, use
     `DebugAppCheckProviderFactory.getInstance()`; no release, use
     `PlayIntegrityAppCheckProviderFactory.getInstance()`.
  3. Em `OnCheckApplication.onCreate`, chame `FirebaseApp.initializeApp(this)` e depois
     `AppCheckInitializer.install()`, antes de qualquer uso do Firebase AI Logic.
  4. Não use `if (BuildConfig.DEBUG)` para escolher a classe se isso deixar a classe de debug
     no dex de release. O source set é o que garante a separação.
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug :app:assembleRelease` passa.
  - [ ] O APK de release não contém `DebugAppCheckProviderFactory`; o de debug contém.
  - [ ] O build de debug continua autenticando com o token de debug já registrado.
  - [ ] Nenhum token, keystore ou senha aparece no código ou em log.
- **Verificação:** os comandos acima; `apkanalyzer dex packages` ou `unzip -l` no APK para
  conferir a ausência da classe de debug no release. No debug, escanear uma nota e confirmar que
  a chamada funciona.
- **Não fazer:** remover App Check, usar o provedor de debug no release, criar uma chave de
  serviço no app ou publicar o token de debug.
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M8.12 — Configurar Play Integrity e provar em aparelho real

- **O que:** registrar o app no Play Console/App Check, configurar o off-Play e provar a chamada
  ao Gemini com um APK de release assinado.
- **Arquivos:** alterar `docs/AVALIACAO.md`, `docs/RELEASE.md` e
  `docs/adr/0003-entrega-apk-avaliadores.md` com o resultado; criar
  `docs/evidencias/app-check-release.md` com data, aparelho, versão e prints (sem dados
  pessoais).
- **Como, a pessoa, antes do ZCode:**
  1. Tenha uma conta de desenvolvedor verificada no Google Play Console (a verificação de
     identidade pode levar dias) e crie o app com o pacote `com.oncheck.app`, mesmo sem publicar.
  2. Em **Release > App integrity > Play Integrity API**, vincule o projeto do Google Cloud que
     é o mesmo do Firebase.
  3. No Firebase, em **Security > App Check > Apps**, registre o app Android com o SHA-256 do
     certificado de release.
  4. Nas configurações avançadas do app, na mesma aba, deixe `PLAY_RECOGNIZED` não exigido,
     `LICENSED` não exigido e integridade do aparelho no nível Device integrity. É a combinação
     que a documentação recomenda para distribuição exclusiva fora da Play Store; não existe um
     botão com esse nome.
  5. Em **Security > App Check > APIs**, confirme que o Firebase AI Logic está com App Check
     **Enforced**. A imposição é automática desde 2026-11-02.
- **Como, o ZCode:**
  1. Gere um APK de release assinado com o keystore de release, sem publicar.
  2. Instale em pelo menos dois celulares Android reais com Google Play Services, usando
     `adb install -r`.
  3. Escaneie um recibo fictício em cada aparelho e confirme a revisão preenchida.
  4. Abra o Firebase App Check e confirme as requisições verificadas do app; registre a data.
  5. Teste um emulador ou aparelho sem GMS e registre o erro exibido.
  6. Salve a evidência em `docs/evidencias/app-check-release.md` com modelo, API, versão do app,
     resultado e link das capturas. Não inclua e-mail, token ou dado de recibo real.
- **Critérios de aceitação:**
  - [ ] Um APK de release assinado, instalado fora da Play Store, completa a leitura com IA em
        dois celulares reais.
  - [ ] O App Check mostra requisições verificadas do app e nenhum 403 de atestação nos testes.
  - [ ] Emulador/aparelho sem GMS exibe erro compreensível e permite preencher manualmente.
  - [ ] O SHA-256 registrado é o mesmo do certificado do APK publicado (conferido com
        `apksigner verify --print-certs`).
  - [ ] A evidência está versionada, sem dados pessoais.
- **Verificação:** `./gradlew :app:assembleRelease`, `apksigner verify --print-certs`,
  `adb install -r`, leitura de recibo nos dois aparelhos e print do App Check. A pessoa confere
  os consoles.
- **Não fazer:** usar o token de debug como prova de release, publicar o keystore, registrar
  SHA-1 em vez de SHA-256 ou testar somente no emulador.
- **Ponto de verificação:** não avance sem a prova em aparelho real; se falhar, registre o
  bloqueio e reabra o ADR 0003.

### M8.13 — Erro de atestação e saída manual/offline

- **O que:** dar ao avaliador uma mensagem específica quando o Play Integrity não autorizar o
  aparelho e oferecer uma saída sem perder a foto/texto já lido.
- **Arquivos:** alterar `domain/model/ReceiptError.kt`,
  `data/remote/GeminiReceiptAnalyzer.kt`, `ui/screens/scanner/ScannerViewModel.kt`,
  `app/src/main/res/values/strings.xml`, `docs/AVALIACAO.md`; criar testes em
  `app/src/test/java/com/oncheck/app/` para o mapeamento.
- **Como:**
  1. Adicione um erro `ATESTACAO_RECUSADA` (ou nome equivalente) ao enum e mapeie a exceção de
     App Check/Firebase AI Logic que representa token ausente/inválido. Confirme o tipo exato na
     documentação/SDK antes de codar; não compare apenas a mensagem em inglês.
  2. Na tela do scanner, mostre uma mensagem em português explicando que o aparelho não pôde ser
     validado e que a leitura com IA precisa de um celular com Google Play Services. Ofereça
     "Tentar novamente" e "Preencher manualmente".
  3. Se houver texto de OCR, ofereça "Continuar offline" usando `OfflineReceiptParser`; não
     invente dados se o parser não encontrar estabelecimento e valor.
  4. Não registre token, resposta do Firebase ou dados do recibo no log. Use o mesmo cuidado dos
     erros existentes.
  5. Atualize `docs/AVALIACAO.md` (AV-17 e limitações) e a mensagem de suporte.
- **Critérios de aceitação:**
  - [ ] Um 403 de atestação mostra a mensagem específica, não "sem conexão" nem erro genérico.
  - [ ] O usuário consegue preencher manualmente a partir do erro.
  - [ ] Quando há OCR, o caminho offline funciona ou explica por que não foi possível.
  - [ ] Teste unitário cobre o mapeamento e falha se o erro voltar a ser genérico.
  - [ ] Nenhum token ou dado pessoal aparece em log.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:ktlintCheck`; em aparelho
  sem GMS ou com App Check bloqueado, conferir a tela e o caminho manual/offline.
- **Não fazer:** esconder o erro, cair no parser offline silenciosamente para qualquer falha ou
  afrouxar o App Check para "funcionar".
- **Ponto de verificação:** rode `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Proxy próprio para o Gemini: só se o Play Integrity não puder ser usado; exige outro ADR.
- Publicar na Google Play Store.
- Criar o backend Supabase: pertence a `chore/backend-avaliacao`.
- Release automatizada: pertence a `chore/release`.

## 6. Pegadinhas

- A classe de debug pode vazar para o release se a dependência continuar em `implementation`;
  confira o dex, não só o código.
- O SHA-256 do certificado de debug é diferente do de release; registrar o errado faz o App Check
  recusar o APK publicado.
- O Play Integrity pode falhar em emulador, aparelho sem GMS, root ou custom ROM; isso não é bug
  do app e precisa estar no guia.
- O Firebase AI Logic pode retornar 403 genérico; confirme o tipo da exceção no SDK antes de
  mapear.
- Não teste com o APK de release instalado por cima do debug sem desinstalar: assinaturas
  diferentes impedem a atualização.

## 7. Commits sugeridos

```text
feat(appcheck): usar play integrity no build de release        refs #n
feat(appcheck): tratar atestacao recusada e oferecer saida manual refs #n
docs(release): registrar prova do app check em aparelho real    refs #n
```

## 8. Para a pessoa revisar

- Play Console: app criado, Play Integrity API vinculada e App Check com o SHA-256 de release.
- Aparelho real: instalar o APK de release e escanear um recibo fictício.
- Aparelho sem GMS/emulador: conferir a mensagem e o caminho manual.
- Firebase App Check: requisições verificadas e ausência de erros 403 nos testes.
