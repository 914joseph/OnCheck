# Spec — `feat/contas/login-google`

| | |
|---|---|
| Fase | M4 · Prioridade P1 (M4.19 é P2) · Tamanho M |
| Depende de | `feat/contas/cadastro-email-senha` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.18 (#165), M4.19 (#166) |
| Adequado para | ZCode com a pessoa no loop. O código cabe no agente; o cliente OAuth, o SHA-1 e o provedor Google no Supabase são da pessoa. |

## 1. Resultado esperado

A tela Entrar tem o botão **Entrar com Google**. Ele abre o seletor de contas do Credential Manager, entrega o ID token nativo ao Supabase com nonce e trata cancelamento e erro em português. No Perfil, a conta logada mostra se o Google está vinculado, pode vinculá-lo de novo pelo mesmo seletor e só desvincula depois de confirmar a senha, e apenas quando a conta também entra com e-mail.

## 2. Contexto

O ADR 0001 e o spike fecharam o caminho: Credential Manager, ID token nativo, `signInWith(IDToken)` com provedor Google. O segredo do cliente Web fica no painel do Supabase. A M4.15 deixou a tela Entrar só com e-mail e senha. A M4.19 pede vincular e desvincular sem deixar a conta sem nenhuma forma de entrar.

**Leia antes de começar** (nesta ordem):

1. `docs/adr/0001-backend-supabase.md` e `docs/spikes/contas-supabase.md`: o caminho que já funcionou e o nonce ligado em produção.
2. `domain/remote/RemoteAuthDataSource.kt`, `data/remote/SupabaseAuthDataSource.kt`, `data/remote/SupabaseErrorMapper.kt`: onde a chamada nova entra e como o texto do SDK fica de fora.
3. `ui/screens/auth/SignInViewModel.kt` e `SignInScreen.kt`: o `submit` que não dispara duas vezes.
4. `ui/screens/profile/ProfileScreen.kt`, `ProfileViewModel.kt`, `domain/model/Session.kt` e `data/remote/SessionManagerImpl.kt`: onde o estado do vínculo aparece.
5. `app/build.gradle.kts`: `buildConfigField` público, no mesmo estilo da URL do Supabase.
6. `docs/ROADMAP.md` (M4.18 e M4.19) e as issues #165 e #166.

**Estado atual:** não há Credential Manager nem botão do Google. `RemoteUser` e `Session.Authenticated` não dizem quais provedores a conta tem. O `google-services.json` não traz cliente OAuth.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Token nativo, não o Google Sign-In antigo e não o browser.** O botão usa `GetSignInWithGoogleOption` (fluxo de botão do Credential Manager, que abre o seletor e permite conta nova). O spike provou a troca do token com `GetGoogleIdOption`; o botão da tela usa o fluxo feito para um toque explícito. O Web Client ID é o `serverClientId`. O cliente Android só autoriza pacote e SHA-1.
- **Nonce ligado.** Cada tentativa gera um nonce cru (32 bytes aleatórios, hex) e manda o SHA-256 em hex minúsculo ao Google. O Supabase recebe o nonce cru. `Skip nonce check` permanece desligado.
- **O segredo não entra no app.** O ID do cliente Web é público e vai em `BuildConfig.GOOGLE_WEB_CLIENT_ID`, lido da propriedade Gradle `GOOGLE_WEB_CLIENT_ID`. Vazio: o botão não chama o Credential Manager e mostra que o login não está configurado. O segredo do cliente fica só no provedor Google do Supabase.
- **Cancelar não é erro.** Fechar o seletor volta ao formulário sem mensagem. Falha de rede, conta ausente e configuração aparecem em português, pelo `toAccountMessageRes()`, sem texto do SDK.
- **Um envio por vez.** O botão do Google divide o mesmo bloqueio do botão Entrar.
- **Vincular é o seletor de novo.** A reautenticação do vínculo é a pessoa escolher a conta Google de novo, já logada. `linkIdentityWithIdToken`. Sem senha nesse passo.
- **Desvincular exige outra forma de entrar e a senha.** Só habilita quando a conta tem Google e e-mail. O repositório entra de novo com a senha e só então chama `unlinkIdentity`. Senha errada não desvincula. Conta só com Google não desvincula: criar senha é a M4.23.
- **O estado mora na sessão.** `RemoteUser` e `Session.Authenticated` ganham `providers` e `googleIdentityId`. O Perfil só lê a sessão. Sem migration.
- **A senha e o token não são guardados** em `SavedStateHandle`, `rememberSaveable`, preferência ou log.

## 4. Tarefas

### M4.18 — Entrar com Google pelo Credential Manager

- **O que:** botão **Entrar com Google** na tela Entrar, com seletor, token, nonce, cancelamento e erro.
- **Arquivos:**
  - criar `data/remote/GoogleNonce.kt`, `GoogleIdTokenRequester.kt`, `CredentialManagerGoogleIdTokenRequester.kt`, `GoogleWebClientId.kt`;
  - alterar `RemoteAuthDataSource.kt`, `SupabaseAuthDataSource.kt`, `SupabaseErrorMapper.kt`, `AuthRepository.kt`, `AuthRepositoryImpl.kt`, `RemoteModule.kt`;
  - alterar `SignInViewModel.kt`, `SignInScreen.kt`, `strings.xml`, `app/build.gradle.kts`;
  - testes do ViewModel, do repositório, do fake e do nonce.
- **Como:**
  1. `GoogleIdTokenRequester.bind(context)` guarda o contexto da tela. `request()` devolve `Token(idToken, rawNonce)` ou `Cancelled`.
  2. `AuthRepository.signInWithGoogle(idToken, rawNonce)` chama `auth.signInWith(IDToken)` com `provider = Google` e o nonce cru.
  3. O botão fica abaixo de um separador "ou", desabilitado enquanto `isSubmitting`. Cancelar não preenche `errorRes`. Sucesso limpa a senha do formulário, como o login por e-mail.
- **Critérios de aceitação:**
  - [ ] O botão abre o seletor e entrega o ID token ao Supabase.
  - [ ] Cancelar volta ao formulário sem erro.
  - [ ] Falha de rede ou de configuração mostra mensagem em português.
  - [ ] Funciona com o SHA-1 de debug e o de release cadastrados no Google Cloud.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`. No emulador, o botão aparece; cancelar não mostra erro. O seletor de verdade depende do Web Client ID, do SHA-1 e do provedor Google no Supabase (seção 8). Sem isso, o toque mostra a mensagem de não configurado e o critério do SHA-1 fica pendente.
- **Não fazer:** vincular no Perfil (M4.19, a tarefa seguinte), botão no Bem-vindo ou em Criar conta, fluxo `signInWith(Google)` que abre o navegador, `skip_nonce_check`.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.19 — Vincular e desvincular o Google de uma conta

- **O que:** no Perfil, mostrar o vínculo e permitir vincular ou desvincular com as regras da seção 3.
- **Arquivos:**
  - criar `domain/model/AuthProvider.kt` e `GoogleAccountRules.kt`;
  - alterar `RemoteUser`, `Session`, `SessionManagerImpl`, `RemoteAuthDataSource`, `SupabaseAuthDataSource`, `AuthRepository`, `AuthRepositoryImpl`;
  - alterar `ProfileViewModel.kt`, `ProfileScreen.kt`, `strings.xml`;
  - testes da regra, do fake, do repositório e do Perfil.
- **Como:**
  1. `GoogleAccountRules.canUnlink` é verdadeiro só com `EMAIL` e `GOOGLE` no conjunto.
  2. `linkGoogle` usa o mesmo `GoogleIdTokenRequester` e `linkIdentityWithIdToken`.
  3. `unlinkGoogle(password)` recusa sem a outra forma de entrar, reentra com a senha e só então desvincula o `googleIdentityId`.
  4. O cartão no Perfil mostra vinculado ou não. Desvincular abre um diálogo com a senha; cancelar não chama o servidor. A senha do diálogo não usa `rememberSaveable`.
- **Critérios de aceitação:**
  - [ ] A conta logada vincula o Google passando de novo pelo seletor.
  - [ ] Desvincular exige senha e outra forma de entrar, e não deixa a conta inacessível.
  - [ ] Erro e cancelamento são tratados.
  - [ ] O Perfil mostra se o Google está vinculado.
- **Verificação:** os mesmos comandos da M4.18. No emulador, o cartão aparece para quem está logado. Vincular e desvincular de verdade dependem da mesma configuração da M4.18 e de **Manual linking** ligado no Supabase.
- **Não fazer:** criar senha para conta só Google (M4.23), recuperar senha (M4.32), foto e nome (M4.20).
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`.

## 5. Fora do escopo

- Recuperar senha: `feat/contas/recuperar-senha` (M4.32).
- Trocar e-mail, criar ou trocar senha, excluir conta: `feat/contas/gerenciar-conta` (M4.23 a M4.25).
- Perfil com foto e nome: `feat/contas/perfil` (M4.20).
- Levar dados do visitante no primeiro login: `feat/contas/migrar-dados-visitante` (M4.31).

## 6. Pegadinhas

- O SHA-1 de debug muda por máquina. O de release é outro. Os dois precisam estar no cliente OAuth Android, pacote `com.oncheck.app`.
- Nonce: o hash vai para o Google e o valor cru para o Supabase. Inverter os dois faz o servidor recusar o token. Byte com bit alto no hex precisa de máscara `and 0xff`.
- `GetCredentialCancellationException` não pode virar mensagem de erro nem cancelar o `viewModelScope` como se a tela tivesse sido destruída.
- Desvincular o único provedor é recusado no cliente e de novo no servidor (`single_identity_not_deletable`).
- O ID token não entra em log, em `RemoteException` nem na UI.
- Com 2 GB de RAM o Play Services estoura o tempo do Credential Manager (`NoCredentialException`). O emulador de teste precisa de folga, como no spike.

## 7. Commits sugeridos

```text
feat(auth): entrar com Google pelo Credential Manager        refs #165
feat(profile): vincular e desvincular o Google da conta      refs #166
docs(auth): roteiro e configuração do login com Google
```

## 8. Para a pessoa revisar

Configuração, uma vez, fora do Git:

1. No Google Cloud, um cliente OAuth **Web** e um **Android** (`com.oncheck.app`) com o SHA-1 de debug (`./gradlew :app:signingReport`) e o de release.
2. Redirect autorizada: a URL do projeto Supabase com sufixo `/auth/v1/callback`.
3. No Supabase, provedor Google ligado, com o ID e o **segredo** do cliente Web. Skip nonce check desligado. **Manual linking** ligado, senão vincular no Perfil falha.
4. Em `gradle.properties`: `GOOGLE_WEB_CLIENT_ID=<id do cliente Web>`. Sem a propriedade, o botão avisa que não está configurado.

Na tela: Entrar mostra o botão; cancelar o seletor não mostra erro; uma conta Google abre a Home. No Perfil, vincular e desvincular (senha errada não desvincula; cancelar o diálogo não muda nada; conta só com Google não oferece desvincular). O emulador precisa de Google Play e de uma conta Google. O critério do SHA-1 de release só fecha num APK de release assinado, com esse SHA-1 cadastrado.
