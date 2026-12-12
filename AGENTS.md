# AGENTS.md

Instruções para os agentes de IA que trabalham neste repositório: o GitHub Copilot coding agent
e o ZCode. Pessoas mantêm este arquivo. Se uma instrução daqui estiver errada ou desatualizada,
corrija-a no mesmo PR e explique o motivo.

## Onde você está rodando

- **Copilot coding agent:** roda numa máquina do GitHub. Só vê o que está no repositório, não tem
  aparelho, e recebe a tarefa pela issue.
- **ZCode:** roda no computador de desenvolvimento. Vê arquivos ainda sem commit, compila e testa
  localmente, e tem um emulador disponível (seção "Verificar no emulador").

O repositório é privado durante o desenvolvimento e será público na entrega. Trate tudo o que
entra no Git — código, histórico, issues, PRs, logs e artifacts — como se já fosse público.
Quem não tiver o `gh` CLI instalado e autenticado não consegue ler issues nem abrir PRs pelo
GitHub enquanto o repositório estiver privado: nesse caso, trabalhe a partir da spec indicada na
conversa.

## O projeto

OnCheck é um app Android nativo em Kotlin e Jetpack Compose que registra despesas a partir de
fotos de recibos lidas por IA. Visão geral em `README.md`; decisões de arquitetura na seção 2 de
`docs/ROADMAP.md`.

## Por onde começar qualquer tarefa

1. Leia a issue. Ela aponta a **spec do branch**: `docs/specs/<fase>/<branch>.md`, com as `/` do
   nome do branch trocadas por `-`. Leia a spec inteira antes de escrever código.
2. Leia os arquivos listados em "Leia antes de começar" na spec. Eles mostram os padrões que o
   código novo precisa seguir.
3. Só então implemente, na ordem das tarefas da spec, uma issue por vez.
4. Ao fim de cada tarefa, rode os comandos de "Verificação" dela. Se falhou, corrija antes de
   seguir.

Se a issue não apontar uma spec, ou a spec não existir: não invente o desenho. Crie a spec com o
modelo `docs/specs/_template.md`, a partir das issues do branch no roadmap. Trabalhando com uma
pessoa no loop, mostre a spec antes de implementar; sozinho, siga a spec que escreveu e anote as
decisões no PR.

## Verificar antes de dizer que terminou

Um PR só está pronto quando você rodou os comandos abaixo e eles passaram. Nunca relate sucesso
com base em "deveria funcionar". Cole no PR cada comando e a última linha da saída.

## Critérios de aceitação das issues

- Os critérios de aceitação são requisitos obrigatórios. Em um branch com várias issues, mantenha
  no PR uma lista separada por issue, cobrindo cada critério e a evidência correspondente.
- Só marque um critério como concluído depois de verificar o comportamento que ele descreve.
  Build e testes gerais não substituem verificações manuais, no aparelho ou com dados reais que a
  issue pedir.
- Antes de declarar a issue pronta ou fechar o PR, confirme que todos os critérios foram
  implementados e verificados. Não declare o trabalho completo enquanto houver critério pendente
  ou sem evidência; registre-o em "Pendências" e explique o que falta, sem inventar resultados.
- Se um critério depender de aparelho, imagem, conta ou outra entrada indisponível, ou se
  contradisser outra issue/spec, não o omita nem contorne outro requisito para marcá-lo como
  concluído. Registre o bloqueio e peça orientação antes de encerrar.
- Em branches com várias issues, respeite os pontos de verificação e a ordem da spec. Se um
  critério se aplica a uma etapa intermediária e uma issue posterior muda esse estado, registre
  quando foi verificado e explique a mudança esperada no estado final.

| Comando | Quando |
|---|---|
| `./gradlew :app:testDebugUnitTest` | Sempre |
| `./gradlew :app:assembleDebug` | Sempre |
| `./gradlew ktlintCheck` | Sempre |
| `./gradlew :app:lintDebug` | Quando a spec pedir |

Um teste só: `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.pacote.ClasseTest"`.

No terminal local, `java` pode não estar no PATH. Nesta máquina de desenvolvimento (Windows,
Git Bash), antes do primeiro comando:

```shell
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
```

O Gradle escolhe o JDK do daemon sozinho, pelo critério em
`gradle/gradle-daemon-jvm.properties`. Relatórios de teste:
`app/build/reports/tests/testDebugUnitTest/index.html`.

## Verificar no emulador (ZCode)

Compilar não é funcionar. Quando a spec pedir conferência na tela, faça você mesmo no emulador.
A captura não vai anexada ao PR: salve-a em `capturas/<branch>/`, na raiz do projeto (com as `/`
do nome do branch trocadas por `-`). A pasta é local e ignorada pelo Git. No PR, cite o caminho
de cada arquivo e o que ele mostra. O `adb` não está no PATH; no Git Bash, use o caminho
completo:

```shell
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
"$ADB" devices            # confira sempre primeiro: sem dispositivo, os comandos abaixo ficam esperando
"$ADB" wait-for-device    # sem dispositivo: "$LOCALAPPDATA/Android/Sdk/emulator/emulator.exe" -avd Medium_Phone_API_37.0
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
"$ADB" shell am start -n com.oncheck.app/.MainActivity
mkdir -p "capturas/<branch>"
"$ADB" exec-out screencap -p > "capturas/<branch>/01-descricao.png"
"$ADB" shell input tap 540 1200      # toque (tela 1080x2400); digitar: input text "abc" (só ASCII)
"$ADB" logcat -d -s AndroidRuntime:E  # quedas de qualquer app: só conta se "Process:" cita com.oncheck.app
```

Abra a imagem capturada e confira o que a spec pediu. Não passe caminhos que começam com `/`
para o `adb shell`: o Git Bash os converte em caminhos do Windows. Por isso a captura usa
`exec-out`. O emulador instalado é o `Medium_Phone_API_37.0` (API 37). Testes em API 26 ou 27
continuam sendo da pessoa.

**Deixe o build do branch instalado.** A pessoa testa no emulador logo depois da entrega: ao
terminar, o APK instalado deve ser o do branch que você verificou. Não recoloque o APK antigo. Um
APK novo pode migrar o banco do emulador, que é dado da pessoa: antes do primeiro `install`,
guarde fora do repositório uma cópia de `databases/` (`oncheck.db`, `-wal` e `-shm`, com o app
parado, por `run-as com.oncheck.app`) e do APK instalado, e diga no PR se o banco migrou.

O `connectedDebugAndroidTest` desinstala o app ao fim do teste e leva o banco junto. Acrescente
`-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true` ao comando.

## Entrega para avaliadores

No fim, o repositório será público e os avaliadores vão instalar um APK de release nos próprios
celulares, sem clonar nem compilar. Isso vale para todo branch:

- **Feature visível ao usuário** só termina quando funciona no app instalado, não só em teste
  unitário. Antes de a release existir, verifique no aparelho ou emulador e cite a captura;
  registre como pendência o que só o APK de release pode confirmar. Quando a release de avaliação
  existir, a verificação no APK assinado é obrigatória. Se depende da IA, use um celular real com
  Google Play Services.
- **Roteiro de teste:** ao entregar uma feature, atualize o caso correspondente em
  `docs/AVALIACAO.md`, ou crie um se ainda não existir. A release não pode ter feature entregue
  fora do roteiro.
- **Configuração externa** (Firebase, Supabase, contas de demonstração, chave, cota) não pode
  ficar implícita: documente o caminho no guia do avaliador e, se a verificação depender de uma
  pessoa, registre a pendência no PR.
- **Release:** não publique APK de debug, não versione keystore, `local.properties`, debug token
  do App Check ou chave de serviço. O processo está em `docs/RELEASE.md`.
- **Repositório público:** nada de segredo, dado pessoal real, recibo real, captura local ou
  caminho da máquina de desenvolvimento no Git. Antes da virada, siga
  `docs/REPOSITORIO-PUBLICO.md`.

## Onde as coisas estão

Caminhos a partir de `app/src/main/java/com/oncheck/app/`:

| Pacote | Conteúdo |
|---|---|
| `domain/model` | Modelos puros (`Expense`, `ExpenseCategory`) |
| `domain/repository` | Interfaces (`ExpenseRepository`, `ReceiptAnalyzer`, `SessionManager`) |
| `domain/remote` | Interfaces do backend (`RemoteAuthDataSource`, `RemoteDataSource`, `RemoteStorageDataSource`), `RemoteException` e DTOs de fio. Sem SDK |
| `data/local` | Room: entidades, DAOs, `AppDatabase`, migrations |
| `data/remote` | Chamadas a serviços externos (IA) |
| `data/repository` | Implementações dos repositórios |
| `di` | Módulos Hilt |
| `ui/screens/<tela>` | `Screen` e `ViewModel` de cada tela |
| `ui/common`, `ui/navigation`, `ui/theme` | `UiState`, grafo de navegação, tema |

Testes unitários em `app/src/test/java/` (JUnit 4).

## Como escrever código aqui

- **Camadas:** regra de negócio em classes puras do `domain` ou no repositório. O `ViewModel`
  expõe estado; o composable só desenha e repassa eventos. Nenhuma regra dentro de composable.
  Chamar uma função pura do `domain`, como `CategoryRules.canDelete`, para decidir o que
  desenhar pode; conter a regra é que não pode.
- **ViewModel:** siga `ui/screens/home/HomeViewModel.kt`. Estado em `StateFlow` de `UiState<T>`
  (de `ui/common/UiState.kt`); trabalho em `viewModelScope.launch`; relance
  `CancellationException`; converta as outras exceções em `UiState.Error` com mensagem em
  português.
- **Repositório:** interface no `domain`, implementação em `data` com `@Inject constructor`.
  Valide com `require(...)` e mensagem em português. Escritas compostas dentro de
  `database.withTransaction { }`.
- **Room:** qualquer mudança em `@Entity` exige quatro coisas: subir `version` em
  `data/local/AppDatabase.kt`, criar a `Migration`, registrá-la em `di/DatabaseModule.kt` e
  exportar o schema em `app/schemas/` (a partir de `refactor/modelo-de-dados-sync`). Nunca use
  `fallbackToDestructiveMigration`.
- **Dinheiro:** centavos em `Long`, nunca `Double`. A entrada do usuário aceita vírgula decimal.
  Conversão só por `MoneyFormatter` (a partir de `refactor/modelo-de-dados-sync`).
- **Datas:** epoch millis em `Long`, convertidas com `java.time` e `ZoneId.systemDefault()`.
- **Interface:** Jetpack Compose e Material 3. Texto exibido vem de
  `app/src/main/res/values/strings.xml` (a partir de `refactor/strings-recursos`), nunca de
  literal dentro de composable. Cores e tipografia só de `MaterialTheme`. Estado coletado com
  `collectAsStateWithLifecycle()`.
- **Coroutines:** sem `GlobalScope` e sem `runBlocking` em código de UI ou ViewModel. I/O em
  `Dispatchers.IO`.
- **Navegação:** siga o padrão de `ui/navigation/NavGraph.kt`. A partir de
  `feat/navegacao-inferior`, as rotas são tipadas.
- **Estilo:** Kotlin oficial: 4 espaços, aspas duplas, vírgula no último argumento, linhas de até
  120 colunas. Identificadores em inglês; texto para o usuário em português do Brasil.
  Comentário só para explicar um porquê que o código não mostra.
- **ktlint:** o estilo é o `ktlint_official`, declarado no `.editorconfig`, e o CI bloqueia o PR
  quando há violação. Se o `ktlintCheck` acusar algo, rode `./gradlew ktlintFormat` e confira o
  diff: ele reindenta raw strings (`"""…"""`), e o conteúdo delas é o valor. Função `@Composable`
  mantém a inicial maiúscula; ela é isenta da regra de nomeação no `.editorconfig`.
- **Dependências:** só as previstas na spec, declaradas em `app/build.gradle.kts` no estilo do
  arquivo. Prefira AndroidX e Google.
- **APIs:** não invente. Sem certeza sobre um método ou parâmetro, confira no código-fonte do
  artefato no cache do Gradle (`~/.gradle/caches/modules-2/files-2.1/`) ou na documentação
  oficial, e compile antes de concluir.

## Git

- **ZCode:** um branch por feature, com o nome exato do roadmap, criado de `main` atualizada.
- **Copilot:** o branch que você cria tem o prefixo `copilot/` e o nome é automático. Não tente
  renomear. O nome do branch do roadmap vai no título do PR.
- Um commit por passo lógico, como em "Commits sugeridos" da spec: Conventional Commits
  (`feat(escopo): mensagem`), corpo com o motivo e `Refs #n` da issue.
- Um PR por branch, cobrindo todas as issues do branch: `Closes` de cada uma e título com os
  códigos das issues e o tema (igual ao título da issue, quando o branch tem uma só).
- Nunca: commit direto na `main`, force push, ou versionar `local.properties`, `.idea/`,
  `build/`, chaves de API e binários grandes. `local.properties` guarda segredos: não imprima
  nem copie o conteúdo dele.
- Para separar mudanças em commits use `git add <arquivo>`. Evite comandos interativos
  (`git add -i`, `git add -p`, `git rebase -i`).
- Abra o PR com o template de `.github/pull_request_template.md` preenchido.

## O que não fazer

- Não amplie o escopo. Nada de "já que estava aqui" em código fora da issue.
- Não reformate arquivos inteiros. O diff contém só o que a issue pede.
- Não desabilite, pule ou apague teste para o build passar. Teste que não falha quando o código
  quebra não conta.
- Não entregue stub, `TODO`, `FIXME` ou dado inventado como se fosse implementação. Se algo ficou
  de fora, diga no PR.
- Não mude decisões de arquitetura da seção 2 do roadmap dentro de outra issue.

## Quando travar

- **Erro de ambiente** (SDK, JDK, rede): relate a mensagem exata no PR. Não contorne trocando
  versões do Gradle, do AGP ou de dependências.
- **Spec ambígua ou que contradiz o código:** o código real vence. Tome a interpretação mais
  simples e registre em "Decisões tomadas por conta própria" no PR.
- **Falta algo que só a pessoa tem** (chave de API, conta em serviço externo, foto de recibo):
  implemente o que der para testar, isole o resto atrás de uma interface e diga no PR o que falta.
- **Issue que você não consegue ler** (repositório privado, sem `gh`): diga isso e trabalhe a
  partir da spec indicada na conversa.
- **Mesmo erro duas vezes seguidas:** pare e descreva o que tentou.
