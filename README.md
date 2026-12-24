# OnCheck

[![Android CI](https://github.com/914joseph/OnCheck/actions/workflows/android-ci.yml/badge.svg)](https://github.com/914joseph/OnCheck/actions/workflows/android-ci.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Release](https://img.shields.io/github/v/release/914joseph/OnCheck?include_prereleases&label=release)](https://github.com/914joseph/OnCheck/releases)

OnCheck é um aplicativo Android nativo para registrar e acompanhar despesas. A entrada principal é a foto de um recibo: o app lê o texto no aparelho, usa IA para extrair estabelecimento, valor, data, categoria e itens, e mostra uma tela de revisão antes de salvar.

Os dados confirmados ficam no aparelho. Com uma conta, categorias e despesas também podem ser sincronizadas. Dá para usar o app como visitante, sem login.

## Download

O APK assinado de avaliação fica em [GitHub Releases](https://github.com/914joseph/OnCheck/releases). Não é preciso clonar o repositório nem configurar Firebase ou Supabase para instalar e testar.

| Item | Requisito |
|---|---|
| Android | 8.0 (API 26) ou superior |
| Aparelho | Celular real com Google Play Services. Emulador, root ou custom ROM podem falhar no Play Integrity e não servem para testar a IA |
| Rede | Internet para a leitura com IA e para a sincronização. O restante do app funciona offline |
| Instalação | Baixe o APK da release, permita a instalação da fonte e instale por cima da versão anterior |

O roteiro de teste, os recibos de exemplo e as limitações conhecidas estão em [`docs/AVALIACAO.md`](docs/AVALIACAO.md).

## Funcionalidades

### Leitura de recibos
- Captura pela câmera ou escolha de uma foto da galeria
- OCR no aparelho com ML Kit, inclusive quando a IA falha
- Extração com Gemini: estabelecimento, valor, data, categoria e itens da nota
- Tela de revisão com foto, texto reconhecido e campos editáveis antes de salvar
- Se a IA não responder, a revisão abre com a leitura local e um aviso para conferir

### Despesas
- Cadastro manual, detalhe, edição e exclusão com desfazer
- Categorias padrão e personalizadas
- Itens da nota, foto do recibo e localização opcional
- Dashboard do mês, gráfico por categoria e limites mensais
- Histórico, busca, filtros, seleção múltipla, lixeira e exportação CSV

### Conta e sincronização
- Modo visitante, sem conta
- Cadastro e login com e-mail e senha, login com Google e recuperação de senha
- Sincronização com o Supabase depois da primeira confirmação
- Perfil com nome e foto, troca de e-mail e senha, exclusão de conta

### Família, eventos e avisos
- Família com convite, despesas compartilhadas e comprovantes
- Eventos pessoais com etapas, teto, meta e vínculo da nota
- Notificações, lembretes de prazo e central de avisos
- Tema claro, escuro ou do sistema, com cor dinâmica opcional
- Compartilhamento do cartão da nota, da foto e de um link temporário

Algumas issues do roadmap ainda estão abertas. O estado atual do app é o que está na `main` e no APK da release mais recente.

## Como funciona a leitura

```text
Foto (câmera ou galeria)
        ↓
OCR no aparelho (ML Kit)
        ↓
Gemini via Firebase AI Logic
        ↓
Revisão  →  Room
```

O usuário confirma os dados antes de gravar. A IA não salva a despesa sozinha.

## Tecnologias

- Kotlin, Jetpack Compose e Material 3
- MVVM, Coroutines, Flow e StateFlow
- Hilt para injeção de dependências
- Room para persistência local
- CameraX para captura e Coil para imagens
- ML Kit Text Recognition para OCR offline
- Firebase AI Logic com a Gemini Developer API (`gemini-3.5-flash-lite`)
- Firebase App Check (debug no desenvolvimento, Play Integrity no APK de release)
- Supabase Auth, PostgREST e Storage para conta, sincronização e arquivos
- Jetpack Navigation Compose
- Gradle, Android Gradle Plugin e GitHub Actions

## Arquitetura

```text
Compose Screen → ViewModel (StateFlow / UiState) → Repository (domain)
                                                    ↓
                                      Room DAO  /  Gemini analyzer
```

- **domain**: modelos, regras e contratos dos repositórios
- **data**: Room, Firebase AI Logic, Supabase e implementações
- **ui**: telas Compose, ViewModels, navegação e tema
- **di**: módulos Hilt

## Desenvolvimento

Quem só vai avaliar o APK não precisa desta seção.

1. Instale o Android Studio com Android SDK 37. O Gradle usa o JDK 25 definido em `gradle/gradle-daemon-jvm.properties`.
2. No [Firebase Console](https://console.firebase.google.com/), crie um projeto e adicione um app Android com o pacote `com.oncheck.app`.
3. Em **AI Services > AI Logic**, conclua a configuração com **Gemini Developer API**.
4. Baixe o `google-services.json` e coloque-o em `app/`. A chave Firebase nesse arquivo é um identificador público de configuração. Não adicione uma chave da Gemini Developer API ao projeto.
5. Restrinja a chave Firebase ao pacote `com.oncheck.app` e aos SHA-1 de debug e de release. O passo a passo está em [`docs/REPOSITORIO-PUBLICO.md`](docs/REPOSITORIO-PUBLICO.md). No PowerShell: `.\gradlew.bat :app:signingReport`.
6. O Firebase AI Logic exige App Check. O build de debug usa o provedor Debug: registre o token do log em **Security > App Check > Apps > Manage debug tokens**. Não compartilhe nem versione esse token. No APK de release, use Play Integrity.
7. Sincronize o Gradle e execute a configuração `app`.
8. O app aponta para o projeto Supabase de avaliação por `buildConfigField` em `app/build.gradle.kts`. Para outro projeto, troque a URL e a publishable key. A senha do banco e a `service_role` nunca entram no repositório, no APK nem em log. As migrations estão em [`supabase/README.md`](supabase/README.md).
9. No painel do Supabase, **Confirm email** em **Authentication > Providers > Email** define se o cadastro exige o link de confirmação. A **Site URL** aponta para `https://914joseph.github.io/OnCheck/confirmado`. Inclua também `oncheck://redefinir-senha` nas **Redirect URLs**, senão o link de "Esqueci a senha" não abre o app. A decisão está em [`docs/adr/0004-confirmacao-de-email.md`](docs/adr/0004-confirmacao-de-email.md).
10. Login com Google usa Credential Manager. Defina `GOOGLE_WEB_CLIENT_ID` no `gradle.properties` da máquina. Sem essa propriedade, o botão avisa que o login não está configurado.

No terminal:

```shell
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew ktlintCheck
```

No Windows, use `gradlew.bat`. Se `java` não estiver no PATH, aponte `JAVA_HOME` para o JDK do Android Studio.

## Documentação

- [Guia do avaliador](docs/AVALIACAO.md)
- [Release](docs/RELEASE.md)
- [Roadmap](docs/ROADMAP.md)
- [Privacidade](docs/privacidade.md)
- [Segurança](SECURITY.md)
- [Repositório público](docs/REPOSITORIO-PUBLICO.md)
- [Specs por branch](docs/specs/)
- [AGENTS.md](AGENTS.md)

## Licença e privacidade

O código está sob a [licença MIT](LICENSE). As artes de marca em `docs/assets/branding/` não são automaticamente relicenciadas pela MIT.

A [política de privacidade](docs/privacidade.md) explica o que fica no aparelho, o que é enviado ao Google na leitura do recibo e o que é enviado ao Supabase quando a pessoa entra e sincroniza. Falha de segurança deve ser relatada pelo canal privado em [`SECURITY.md`](SECURITY.md), não em issue pública.
