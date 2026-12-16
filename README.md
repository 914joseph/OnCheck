# OnCheck

[![Android CI](https://github.com/914joseph/OnCheck/actions/workflows/android-ci.yml/badge.svg)](https://github.com/914joseph/OnCheck/actions/workflows/android-ci.yml)

Aplicativo Android nativo para acompanhar despesas pessoais e agilizar o registro
de compras por meio da leitura de recibos com IA generativa. Os dados confirmados
pelo usuário são armazenados localmente no Room; com uma conta, categorias e
despesas também podem ser sincronizadas com o Supabase.

## Avaliação e distribuição

O OnCheck é o projeto de avaliação de uma residência. Quando estiver concluído:

- o repositório permanece privado durante o desenvolvimento e será público quando o projeto
  estiver concluído;
- cada versão de avaliação será publicada em
  [GitHub Releases](https://github.com/914joseph/OnCheck/releases) como um APK assinado;
- o avaliador não precisa clonar, compilar nem configurar Firebase ou Supabase: baixa o APK,
  instala no celular e segue o [guia do avaliador](docs/AVALIACAO.md).

**Status:** em desenvolvimento. Ainda não há APK de avaliação publicado; a release só sai
quando todas as features entregues estiverem testadas no APK de release, em celular Android
real. O roteiro de teste, os requisitos do aparelho e as limitações conhecidas ficam em
[`docs/AVALIACAO.md`](docs/AVALIACAO.md).

### Para avaliadores

| Item | Requisito |
|---|---|
| Android | 8.0 (API 26) ou superior. |
| Aparelho | Celular real com Google Play Services. Emulador, root ou custom ROM podem não passar no Play Integrity e não servem para testar a IA. |
| Rede | Internet para a leitura com IA e para a sincronização manual. O restante do app funciona offline. |
| Instalação | Baixe o APK da release, permita a instalação da fonte e instale por cima da versão anterior. |

O passo a passo, como criar sua conta, os recibos fictícios e o roteiro por feature estão
em [`docs/AVALIACAO.md`](docs/AVALIACAO.md). O processo de assinatura e publicação está em
[`docs/RELEASE.md`](docs/RELEASE.md).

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

## Conta e sincronização

O app abre em **modo visitante**: tudo funciona sem conta e os dados ficam só no
aparelho. No **Perfil**, é possível criar uma conta ou entrar com e-mail e senha.
Depois de entrar, se o aparelho já tiver despesas de visitante, o app pergunta antes
de enviá-las. O botão **Sincronizar agora** também envia as categorias e as despesas
locais e aplica no aparelho o que estiver mais recente no servidor.

- A sessão é restaurada quando o app é reaberto.
- O conflito é resolvido pelo `updatedAt` mais recente.
- Ao sair da conta, o app avisa e apaga as despesas e categorias locais; o que já
  foi sincronizado continua na conta.
- Itens da nota e foto do recibo continuam apenas no aparelho nesta versão.
- Não há sincronização automática: é preciso tocar em **Sincronizar agora**.

A sincronização usa o Supabase (Auth e PostgREST) e o RLS do projeto isola os dados
de cada conta. O schema e as migrations estão em [`supabase/`](supabase/).

## Tecnologias

- Kotlin 2.4.21, Android Gradle Plugin 9.5.3 e Jetpack Compose com Material 3.
- Gradle 9.6.0, com o JDK do daemon fixado em 25.
- MVVM, Clean Architecture simplificada, Coroutines, Flow e StateFlow.
- Hilt para injeção de dependências e Room para persistência local.
- Firebase AI Logic para Android, usando a Gemini Developer API e `gemini-3.5-flash-lite`.
  O modelo é revisado a cada fase de IA, porque o Google retira modelos.
- Supabase Auth e PostgREST com `supabase-kt` 3.9.0 e o engine Ktor OkHttp, para conta e
  sincronização manual.
- ML Kit Text Recognition, com o modelo latino embutido para ler recibos offline.
- CameraX para suporte à captura de imagens e Coil para carregamento de imagens.
- Jetpack Navigation Compose.

## Configuração para desenvolvimento

Quem só vai avaliar o APK não precisa desta seção. Ela é para compilar o projeto a partir do
código: crie o seu próprio projeto Firebase e coloque o `google-services.json` em `app/`, como
descrito abaixo. Quando publicado, o APK de avaliação já sai configurado para o projeto de
avaliação.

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
   `Variant: debug`. Em produção, adicione também o SHA-1 do certificado de
   release a essa restrição e registre o SHA-256 do mesmo certificado no App
   Check.
6. O Firebase AI Logic exige App Check. O build de debug usa o provedor Debug:
   execute o app e registre o token exibido no log em **Security > App Check >
   Apps > Manage debug tokens**. Não compartilhe nem versione esse token.
   Para publicar o app, configure um provedor de produção, como Play Integrity.
7. Sincronize o Gradle e execute a configuração `app` em um emulador ou
   dispositivo Android.
8. O app já aponta para o projeto Supabase de avaliação por `buildConfigField` em
   `app/build.gradle.kts`. Para usar outro projeto, troque a URL e a **publishable key** lá.
   Essa chave é pública e pode ir no APK; a senha do banco e a `service_role` nunca entram no
   repositório, no APK nem em log. As migrations e o passo a passo do CLI estão em
   [`supabase/README.md`](supabase/README.md).
9. Defina se o cadastro exige confirmar o e-mail: **Confirm email** em **Authentication >
   Providers > Email** no painel do Supabase. Ligada (estado atual do projeto), a conta só entra
   depois de clicar no link; o app mostra a tela "Confirme seu e-mail" com reenvio. Desligada, o
   cadastro já abre a sessão. O provedor de e-mail embutido tem limite baixo de envios por hora e
   recusa cadastros e reenvios ao ultrapassá-lo; por isso o projeto usa um SMTP próprio
   (**Authentication > Emails > SMTP Settings**) e a **Site URL** e as **Redirect URLs** em
   **Authentication > URL Configuration** apontam para a página de confirmação
   (`https://914joseph.github.io/OnCheck/confirmado`, arquivo `docs/confirmado/index.html`; ative o
   GitHub Pages em **Settings > Pages**, branch `main`, pasta `/docs`). Na mesma lista de
   **Redirect URLs**, inclua `oncheck://redefinir-senha`: sem ela, o link de "Esqueci a senha" não
   abre o app. A decisão e os motivos
   estão em
   [`docs/adr/0004-confirmacao-de-email.md`](docs/adr/0004-confirmacao-de-email.md).
10. Login com Google usa o Credential Manager e entrega o ID token ao Supabase. São dois clientes
    OAuth no Google Cloud: um **Web** (o ID entra no app; o segredo fica só em **Authentication >
    Providers > Google** no Supabase) e um **Android** com o pacote `com.oncheck.app` e o SHA-1 de
    debug e o de release (o de debug sai de `.\gradlew.bat :app:signingReport`, variante `debug`).
    A redirect autorizada do cliente Web é a URL do projeto com sufixo `/auth/v1/callback`. No
    provedor Google, deixe **Skip nonce check** desligado e ligue **Manual linking**, senão o
    Perfil não consegue vincular. No `gradle.properties` da máquina, defina
    `GOOGLE_WEB_CLIENT_ID` com o ID do cliente Web. Sem essa propriedade o botão avisa que o
    login não está configurado. O emulador precisa de Google Play e de RAM suficiente: com pouca
    memória o seletor estoura o tempo e parece que não há conta.

Também é possível compilar e executar os testes unitários pelo terminal:

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

## Licença e privacidade

O código está sob a [licença MIT](LICENSE). As artes de marca em `docs/assets/branding/` não
são automaticamente relicenciadas pela MIT; a exceção será registrada em um `NOTICE` antes da
publicação do repositório.

A política de privacidade é publicada antes de cada release de avaliação e explica o que fica no
aparelho, o que é enviado ao Google (imagem ou texto do recibo) e o que é enviado ao Supabase
quando a pessoa entra e sincroniza: o e-mail da conta, as categorias e as despesas. Entrar com
Google envia o ID token dessa conta ao Supabase, que lê dele o e-mail. Itens da nota
e foto do recibo continuam no aparelho nesta versão. O canal para reportar uma vulnerabilidade é
descrito em `SECURITY.md`, publicado antes da abertura do repositório.

## Documentação

- [`AGENTS.md`](AGENTS.md): regras para os agentes de IA que trabalham no repositório.
- [Roadmap](docs/ROADMAP.md): fases, branches e issues, com as decisões de arquitetura e a
  entrega para avaliadores (seção 2.5).
- [Guia do avaliador](docs/AVALIACAO.md): requisitos, instalação e roteiro de teste por feature.
- [Release](docs/RELEASE.md): assinatura, versionamento, workflow e publicação do APK.
- [Repositório público](docs/REPOSITORIO-PUBLICO.md): auditoria e checklist da virada.
- [Fluxo de trabalho](docs/FLUXO-DE-TRABALHO.md): como despachar, revisar e manter o que os
  agentes produzem.
- [Specs por branch](docs/specs/): o que implementar e como verificar, um arquivo por branch.
