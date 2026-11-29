# OnCheck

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
- **data**: persistência local com Room, integração Gemini e implementação dos
  repositórios.
- **ui**: telas Compose, ViewModels, navegação e tema Material 3.
- **di**: módulos Hilt para banco de dados e análise de recibos.

## Tecnologias

- Kotlin 2.4.21, Android Gradle Plugin 9.5.3 e Jetpack Compose com Material 3.
- Gradle 9.6.0, com o JDK do daemon fixado em 25.
- MVVM, Clean Architecture simplificada, Coroutines, Flow e StateFlow.
- Hilt para injeção de dependências e Room para persistência local.
- Google AI Client SDK para Android (`generativeai`), usando `gemini-2.5-flash`.
- CameraX para suporte à captura de imagens e Coil para carregamento de imagens.
- Jetpack Navigation Compose.

## Configuração

1. Instale o Android Studio com Android SDK 37. O Gradle roda num JDK 25, fixado em
   `gradle/gradle-daemon-jvm.properties`, e o próprio Gradle o localiza ou baixa.
2. Na raiz do projeto, crie ou edite `local.properties` e adicione sua chave:

   ```properties
   GEMINI_API_KEY=sua_chave_da_api
   ```

   O Android Studio normalmente também mantém nesse arquivo a propriedade
   `sdk.dir`. O arquivo `local.properties` está no `.gitignore`; não adicione
   chaves ao código-fonte nem as envie ao repositório.
3. Sincronize o Gradle e execute a configuração `app` em um emulador ou
   dispositivo Android.

Também é possível compilar e executar os testes unitários pelo terminal:

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

A chave é carregada no `BuildConfig` durante a compilação, portanto não é
versionada no código-fonte. Como qualquer segredo incluído em um APK pode ser
extraído por quem o instala, esta configuração atende ao desenvolvimento local;
para uma publicação de produção, prefira intermediar as chamadas à IA por um
backend seguro.

> O projeto utiliza o Google AI Client SDK Android solicitado para esta base.
> Essa versão do SDK está descontinuada; avalie a migração para uma integração
> mantida antes de iniciar uma publicação de produção.

## Documentação

- [`AGENTS.md`](AGENTS.md): regras para os agentes de IA que trabalham no repositório.
- [Roadmap](docs/ROADMAP.md): fases, branches e issues, com as decisões de arquitetura.
- [Fluxo de trabalho](docs/FLUXO-DE-TRABALHO.md): como despachar, revisar e manter o que os
  agentes produzem.
- [Specs por branch](docs/specs/): o que implementar e como verificar, um arquivo por branch.
