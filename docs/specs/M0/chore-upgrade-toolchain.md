# Spec — `chore/upgrade-toolchain`

| | |
|---|---|
| Fase | M0 · Prioridade P0 · Tamanho P |
| Depende de | `docs/instrucoes-para-agentes` (já na `main`) |
| Épico | — |
| Issues | M0.4, M0.5 |
| Adequado para | ZCode. A mudança já existe no computador e o Copilot não a enxerga. São quatro arquivos de configuração, com verificação por comando. |

## 1. Resultado esperado

A `main` compila com AGP 9.5.3, Gradle 9.6.0 e `compileSdk` 37, com o JDK do daemon fixado em
25, e o README descreve essas versões.

## 2. Contexto

As versões já foram atualizadas no computador de desenvolvimento, mas a mudança nunca foi
commitada e está misturada com o trabalho de outras features. Este branch separa só a parte de
ferramentas, antes das features, para que os branches seguintes já nasçam nas versões novas.

**Leia antes de começar**

1. `build.gradle.kts` (raiz): onde os plugins são declarados.
2. `app/build.gradle.kts`: `compileSdk`, `minSdk` e `targetSdk`.
3. `gradle/wrapper/gradle-wrapper.properties`: versão do Gradle.
4. `gradle/gradle-daemon-jvm.properties`: critério do JDK do daemon.
5. `README.md`: seções "Tecnologias" e "Configuração".
6. `docs/specs/M0/docs-instrucoes-para-agentes.md`: seção 2, para o procedimento da fotografia.

**Estado atual na `main`** (commit `b951a93`): AGP `9.3.1`, Gradle `9.5.0`, `compileSdk = 36`.
O arquivo `gradle/gradle-daemon-jvm.properties` não existe. O README cita AGP 9.3.1, JDK 17 e
Android SDK 36.

## 3. Decisões já tomadas

- Manter as versões que já estão no computador: AGP 9.5.3, Gradle 9.6.0, `compileSdk` 37. Não
  subir além disso neste branch.
- `gradle/gradle-daemon-jvm.properties` é versionado: fixa o JDK do daemon para quem compilar.
- `minSdk` 26 e `targetSdk` 36 não mudam.

## 4. Tarefas

### M0.4 — Subir as versões das ferramentas

- **O que:** atualizar AGP, Gradle wrapper e `compileSdk`, e fixar o JDK do daemon.
- **Arquivos:** alterar `build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties`,
  `app/build.gradle.kts`; criar `gradle/gradle-daemon-jvm.properties`.
- **Como**, se estiver partindo do branch de fotografia:

  ```shell
  git switch -c chore/upgrade-toolchain main
  git checkout wip/snapshot -- build.gradle.kts gradle/wrapper/gradle-wrapper.properties gradle/gradle-daemon-jvm.properties app/build.gradle.kts
  ```

  **Como**, se estiver partindo do zero:

  1. Em `build.gradle.kts` (raiz), troque a versão de `com.android.application` de `9.3.1` para
     `9.5.3`.
  2. Em `gradle/wrapper/gradle-wrapper.properties`, troque `gradle-9.5.0-bin.zip` por
     `gradle-9.6.0-bin.zip`.
  3. Em `app/build.gradle.kts`, troque `compileSdk = 36` por `compileSdk = 37`.
  4. Crie `gradle/gradle-daemon-jvm.properties` com `toolchainVersion=25` e uma `toolchainUrl`
     por sistema e arquitetura, como no arquivo que este branch commita. Não gere o arquivo com
     `./gradlew updateDaemonJvm --jvm-version=25`: neste projeto a tarefa falha, porque o build
     não tem repositório de toolchains (ver "Pegadinhas").
- **Critérios de aceitação:**
  - [ ] `./gradlew :app:assembleDebug` termina com `BUILD SUCCESSFUL`.
  - [ ] `./gradlew :app:testDebugUnitTest` termina com `BUILD SUCCESSFUL`.
  - [ ] O commit não contém arquivo Kotlin, recurso nem outra parte do `README.md`.
- **Verificação:** os dois comandos acima. No aparelho: não se aplica.
- **Não fazer:** mudar `minSdk`, `targetSdk`, versão do Kotlin ou dependências. Não rodar
  `./gradlew wrapper --gradle-version ...`: se rodar, confira que só o `distributionUrl` mudou.
- **Ponto de verificação:** rode os dois comandos antes de seguir.

### M0.5 — Atualizar o README

- **O que:** deixar as versões do README iguais às dos arquivos Gradle.
- **Arquivos:** alterar `README.md`.
- **Como:**
  1. Em "Tecnologias", troque "Android Gradle Plugin 9.3.1" por "Android Gradle Plugin 9.5.3".
  2. Em "Configuração", item 1, troque "Android Studio com JDK 17 e Android SDK 36" por uma
     frase que diga: Android Studio com Android SDK 37; o Gradle roda num JDK 25, fixado em
     `gradle/gradle-daemon-jvm.properties`, e o próprio Gradle o localiza ou baixa.
  3. Acrescente uma linha em "Tecnologias" informando o Gradle 9.6.0.
- **Critérios de aceitação:**
  - [ ] Nenhuma versão citada no README difere da que está nos arquivos Gradle.
  - [ ] O commit do README não contém a frase sobre categorias personalizadas; ela pertence a
    `feat/categorias-personalizadas`.
- **Verificação:** `grep -n "9\.[0-9]\.[0-9]" README.md build.gradle.kts gradle/wrapper/gradle-wrapper.properties`.
- **Não fazer:** citar versão que não está nos arquivos. Revisar outras seções do README.

## 5. Fora do escopo

- Categorias, scanner e qualquer código Kotlin: `feat/categorias-personalizadas` e
  `fix/scanner-decodificacao-de-imagem`.
- CI e o ambiente do Copilot: `ci/github-actions`.
- Upgrade de bibliotecas (Room, Compose, Hilt): não está planejado. Se o AGP 9.5.3 exigir alguma
  atualização para compilar, relate no PR antes de fazer.

## 6. Pegadinhas

- O `compileSdk` 37 precisa do SDK Platform 37 instalado. Se o build reclamar de SDK ausente,
  instale pelo SDK Manager do Android Studio. Não reduza o `compileSdk` para contornar.
- `app/build.gradle.kts` do snapshot contém só a mudança do `compileSdk`. Os demais arquivos de
  configuração do snapshot não são deste branch.
- No CI o JDK vem do workflow. Aqui você só garante que o critério de daemon está no arquivo.
- `./gradlew updateDaemonJvm --jvm-version=25` falha neste projeto com a mensagem
  `Toolchain download repositories have not been configured`: por padrão a tarefa também gera
  as URLs de download do JDK, e para isso o build precisa de um repositório de toolchains, que
  o `settings.gradle.kts` não declara. No Gradle 9.6.0 não há opção de linha de comando para
  gerar o arquivo sem as URLs. Para regerá-lo, seria preciso antes configurar um repositório,
  como o plugin `org.gradle.toolchains.foojay-resolver-convention` em `settings.gradle.kts`;
  isso fica fora deste branch.

## 7. Commits sugeridos

```text
build: atualizar AGP, Gradle e compileSdk
build: fixar o JDK do daemon do Gradle em 25
docs(readme): descrever as versões das ferramentas
docs(specs): corrigir o passo "do zero" da M0.4
```

## 8. Para a pessoa revisar

- Abra o projeto no Android Studio depois do merge e confirme que ele não pede upgrade do AGP
  nem do Gradle.
- Rode o app uma vez: o comportamento deve ser idêntico ao de antes.
