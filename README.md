# OnCheck

[![Android CI](https://github.com/914joseph/OnCheck/actions/workflows/android-ci.yml/badge.svg)](https://github.com/914joseph/OnCheck/actions/workflows/android-ci.yml)

Aplicativo Android nativo para acompanhar despesas pessoais e agilizar o registro
de compras por meio da leitura de recibos com IA generativa. Os dados confirmados
pelo usuário são armazenados localmente no Room.

## Arquitetura

O projeto segue MVVM com camadas simplificadas e fluxo unidirecional de estado:

```text
Compose Screen → ViewModel (StateFlow / UiState) → Repository (domain)
                                                    ↓
                                      Room DAO  /  Gemini analyzer
```

- **domain**: modelos, categorias e contratos dos repositórios.
- **data**: persistência local com Room, integração Firebase AI Logic e implementação dos
  repositórios.
- **ui**: telas Compose, ViewModels, navegação e tema Material 3.
- **di**: módulos Hilt para banco de dados e análise de recibos.

## Categorias

Cada despesa pertence a uma categoria. O app vem com seis categorias padrão:
Alimentação, Transporte, Lazer, Saúde, Casa e Outros, com o mesmo nome para todos.
Pelo botão `+`, ao lado do filtro da tela inicial, é possível criar categorias
próprias, renomear as próprias e excluir qualquer categoria, padrão ou não: quem
só usa algumas pode remover as outras.

- O nome tem no máximo 40 caracteres e não pode repetir o de outra categoria,
  sem distinguir maiúsculas de minúsculas.
- As categorias padrão não podem ser renomeadas, só excluídas.
- Ao excluir uma categoria, as despesas registradas nela passam para Outros; se a
  excluída for Outros, elas vão para a primeira categoria que restar.
- A última categoria restante não pode ser excluída, para que nenhuma despesa
  fique sem categoria.

## Tecnologias

- Kotlin 2.4.21, Android Gradle Plugin 9.5.3 e Jetpack Compose com Material 3.
- Gradle 9.6.0, com o JDK do daemon fixado em 25.
- MVVM, Clean Architecture simplificada, Coroutines, Flow e StateFlow.
- Hilt para injeção de dependências e Room para persistência local.
- Firebase AI Logic para Android, usando a Gemini Developer API e `gemini-3.5-flash-lite`.
  O modelo é revisado a cada fase de IA, porque o Google retira modelos.
- ML Kit Text Recognition, com o modelo latino embutido para ler recibos offline.
- CameraX para suporte à captura de imagens e Coil para carregamento de imagens.
- Jetpack Navigation Compose.

## Configuração

1. Instale o Android Studio com Android SDK 37. O Gradle roda num JDK 25, fixado em
   `gradle/gradle-daemon-jvm.properties`, e o próprio Gradle o localiza ou baixa.
2. No [Firebase Console](https://console.firebase.google.com/), crie um projeto
   (Google Analytics não é necessário) e adicione um app Android com o pacote
   `com.oncheck.app`.
3. Em **AI Services > AI Logic**, conclua a configuração usando **Gemini
   Developer API** (não Vertex AI).
4. Baixe o `google-services.json` do app Android e coloque-o em `app/`. Esse
   arquivo identifica o app e o projeto Firebase; a chave Firebase nele é um
   identificador público de configuração, não a chave da Gemini Developer API.
   O Firebase AI Logic intermedeia as chamadas, portanto não crie nem adicione
   uma chave da Gemini Developer API ao projeto.
5. Restrinja a chave Firebase para o app Android `com.oncheck.app` e o SHA-1
   do certificado de debug. Para obter o SHA-1 no PowerShell, na raiz do
   projeto, execute `.\gradlew.bat :app:signingReport` e use o valor da seção
   `Variant: debug`. Em produção, também será necessário configurar o
   certificado de assinatura usado pela distribuição.
6. O Firebase AI Logic exige App Check. O build de debug usa o provedor Debug:
   execute o app e registre o token exibido no log em **Security > App Check >
   Apps > Manage debug tokens**. Não compartilhe nem versione esse token.
   Para publicar o app, configure um provedor de produção, como Play Integrity.
7. Sincronize o Gradle e execute a configuração `app` em um emulador ou
   dispositivo Android.

Também é possível compilar e executar os testes unitários pelo terminal:

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Documentação

- [`AGENTS.md`](AGENTS.md): regras para os agentes de IA que trabalham no repositório.
- [Roadmap](docs/ROADMAP.md): fases, branches e issues, com as decisões de arquitetura.
- [Fluxo de trabalho](docs/FLUXO-DE-TRABALHO.md): como despachar, revisar e manter o que os
  agentes produzem.
- [Specs por branch](docs/specs/): o que implementar e como verificar, um arquivo por branch.
