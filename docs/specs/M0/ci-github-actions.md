# Spec — `ci/github-actions`

| | |
|---|---|
| Fase | M0 · Prioridade P0 (M0.16 é P2) · Tamanho P |
| Depende de | `chore/limpeza-repositorio` (já na `main`) |
| Épico | — |
| Issues | M0.14, M0.15, M0.16 |
| Adequado para | ZCode, com a pessoa no loop. O workflow precisa estar na `main` antes de o Copilot ter ambiente de build, e só uma execução real na aba Actions prova que ele funciona. |

## 1. Resultado esperado

Todo PR e todo commit na `main` rodam build, testes unitários e lint no GitHub, um PR com CI
vermelho não é mergeado, e o Copilot coding agent encontra um ambiente com JDK e Android SDK
prontos para compilar e testar.

## 2. Contexto

Hoje nada roda sozinho: o único sinal de que o projeto compila é o computador de
desenvolvimento. Como o código é escrito por agentes, a verificação automática é a barreira que
impede um PR quebrado de entrar.

**Leia antes de começar**

1. `AGENTS.md`: seção "Verificar antes de dizer que terminou". Os comandos do CI são os mesmos.
2. `gradle/gradle-daemon-jvm.properties`: o daemon exige JDK 25.
3. `app/build.gradle.kts`: `compileSdk = 37`, e a leitura de `local.properties`, que só existe
   quando o arquivo estiver presente.
4. `docs/FLUXO-DE-TRABALHO.md`: seção 6, sobre o Copilot coding agent.

**Estado atual:** não existe a pasta `.github/workflows/`.

## 3. Decisões já tomadas

- Rodar na `ubuntu-latest`, com JDK 25 (Temurin) e Android SDK instalados pelas actions.
- Um workflow só para CI: `android-ci.yml`. O workflow do Copilot fica em arquivo próprio,
  porque o GitHub exige o nome `copilot-setup-steps.yml`.
- Sem `local.properties` no CI: o AGP encontra o SDK pela variável de ambiente, e a chave da IA
  fica vazia, o que o código já trata.
- Lint de Kotlin começa em modo informativo, para não travar os PRs por estilo.

## 4. Tarefas

### M0.14 — Workflow de CI

- **O que:** criar o workflow que compila, testa e roda o lint em todo PR e push na `main`.
- **Arquivos:** criar `.github/workflows/android-ci.yml`; alterar `README.md` (badge).
- **Como:** ponto de partida. Antes de commitar, confira no Marketplace do GitHub a versão *major*
  mais recente de cada action e use essa. A do `checkout` abaixo é a do exemplo oficial.

  ```yaml
  name: Android CI

  on:
    pull_request:
      branches: [main]
    push:
      branches: [main]

  permissions:
    contents: read

  concurrency:
    group: ${{ github.workflow }}-${{ github.ref }}
    cancel-in-progress: true

  jobs:
    build:
      runs-on: ubuntu-latest
      timeout-minutes: 30
      steps:
        - name: Checkout
          uses: actions/checkout@v6

        - name: Set up JDK 25
          uses: actions/setup-java@v5
          with:
            distribution: temurin
            java-version: "25"

        - name: Set up Android SDK
          uses: android-actions/setup-android@v3

        - name: Cache Gradle
          uses: gradle/actions/setup-gradle@v4

        - name: Build, test and lint
          run: ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --no-daemon --console=plain

        - name: Upload reports
          if: always()
          uses: actions/upload-artifact@v4
          with:
            name: reports
            path: app/build/reports/
            if-no-files-found: ignore
  ```

- **Critérios de aceitação:**
  - [ ] O PR deste branch mostra a verificação "Android CI" e ela passa.
  - [ ] Um commit de teste que quebra um teste unitário deixa a verificação vermelha. Faça isso
    num commit à parte, confira, e remova o commit antes do merge.
  - [ ] O `README.md` tem o badge de CI no topo, com o link para a aba Actions.
  - [ ] Em falha, o artefato `reports` pode ser baixado na página da execução.
- **Verificação:** a aba *Actions* do repositório. No aparelho: não se aplica.
- **Não fazer:** publicar segredo, token ou APK neste workflow. Não usar `./gradlew build`, que
  roda também os testes instrumentados.
- **Ponto de verificação:** confira a primeira execução completa antes de seguir.

### M0.15 — Ambiente do Copilot coding agent

- **O que:** criar o workflow que prepara JDK, Android SDK e cache do Gradle na máquina em que o
  Copilot coding agent trabalha.
- **Arquivos:** criar `.github/workflows/copilot-setup-steps.yml`.
- **Como:** o job tem de se chamar `copilot-setup-steps`, e o arquivo só passa a valer quando
  está na `main`. Use as mesmas versões de action que você confirmou em M0.14.

  ```yaml
  name: Copilot Setup Steps

  on:
    workflow_dispatch:
    push:
      paths:
        - .github/workflows/copilot-setup-steps.yml
    pull_request:
      paths:
        - .github/workflows/copilot-setup-steps.yml

  jobs:
    copilot-setup-steps:
      runs-on: ubuntu-latest
      timeout-minutes: 30
      permissions:
        contents: read
      steps:
        - name: Checkout
          uses: actions/checkout@v6

        - name: Set up JDK 25
          uses: actions/setup-java@v5
          with:
            distribution: temurin
            java-version: "25"

        - name: Set up Android SDK
          uses: android-actions/setup-android@v3

        - name: Cache Gradle
          uses: gradle/actions/setup-gradle@v4

        - name: Warm up Gradle
          run: ./gradlew :app:assembleDebug :app:testDebugUnitTest --no-daemon --console=plain
  ```

- **Critérios de aceitação:**
  - [ ] Executou com sucesso pela aba *Actions* depois do merge (botão *Run workflow*).
  - [ ] `timeout-minutes` está em 30 ou menos. O máximo permitido é 59.
- **Verificação:** aba *Actions*, workflow "Copilot Setup Steps".
- **Não fazer:** renomear o job nem o arquivo. O GitHub só reconhece esses nomes.

### M0.16 — Lint de Kotlin em modo informativo (P2)

- **O que:** rodar ktlint no CI sem bloquear o merge enquanto o código existente não está todo
  adaptado.
- **Arquivos:** alterar `build.gradle.kts`, `app/build.gradle.kts`,
  `.github/workflows/android-ci.yml`.
- **Como:** adicione o plugin `org.jlleitschuh.gradle.ktlint` na versão mais recente compatível
  com o Gradle do projeto. O passo do CI roda `./gradlew ktlintCheck` com `continue-on-error: true`.
- **Critérios de aceitação:**
  - [ ] O passo "Lint de Kotlin" aparece no CI e não derruba o build.
  - [ ] O relatório do ktlint é publicado como artefato.
- **Verificação:** aba *Actions*. No aparelho: não se aplica.
- **Não fazer:** reformatar o código existente neste branch. Ele entra como issue própria.

## 5. Fora do escopo

- Testes instrumentados em emulador no CI: caro e ainda sem testes para rodar. Vira issue quando
  `test/ui-compose` existir.
- Proteção de branch: `chore/labels-e-milestones`, feito pela pessoa na interface.
- Release e APK: `chore/release`.

## 6. Pegadinhas

- Sem `local.properties`, `BuildConfig.GEMINI_API_KEY` fica vazio e o build continua. Não crie
  esse arquivo no CI.
- `gradle-daemon-jvm.properties` pede JDK 25. Se a action de JDK não oferecer a versão 25, o
  Gradle tenta baixar o JDK sozinho pelas URLs gravadas nesse arquivo, o que deixa a primeira
  execução lenta. Prefira instalar o JDK 25 explicitamente.
- A primeira execução demora: baixa o Gradle, as dependências e o SDK Platform 37. As seguintes
  usam o cache.
- Um workflow novo só roda em `pull_request` quando o arquivo está no próprio PR. É o caso aqui.
  Depois do merge ele passa a rodar também em `push` na `main`.
- Se um passo do `copilot-setup-steps` falhar, o Copilot ignora os passos seguintes e começa a
  trabalhar com o que tiver. Por isso o passo de aquecimento é o último.

## 7. Commits sugeridos

```text
ci: compilar, testar e rodar lint em todo PR
ci: ambiente de desenvolvimento para o Copilot coding agent
ci(ktlint): checar estilo de Kotlin em modo informativo
docs(readme): badge de CI
```

## 8. Para a pessoa revisar

- Abra o PR e veja a verificação "Android CI" passar.
- Depois do merge, rode "Copilot Setup Steps" na mão uma vez.
- Para conferir o ambiente do agente: atribua ao Copilot uma issue pequena de um branch
  posterior e veja se ele consegue rodar os testes no log da sessão.
