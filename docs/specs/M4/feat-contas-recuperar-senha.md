# Spec — `feat/contas/recuperar-senha`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho P |
| Depende de | `feat/contas/cadastro-email-senha` (já na `main`) |
| Épico | Contas, modo visitante e sincronização |
| Issues | M4.32 (#179) |
| Adequado para | Copilot sozinho na implementação. A conferência do e-mail é da pessoa: o link só abre o app se `oncheck://redefinir-senha` estiver nas Redirect URLs do projeto Supabase. |

## 1. Resultado esperado

Na tela Entrar, "Esqueci a senha" envia um link de redefinição e mostra a mesma confirmação exista a conta ou não. O link abre a tela de nova senha, que só aceita uma senha dentro da política. Link expirado ou inválido explica o problema e oferece pedir outro e-mail. A senha nova entra no login; a sessão de recuperação não fica aberta.

## 2. Contexto

Sem recuperação, uma conta criada por e-mail pode ficar inacessível (roadmap, `feat/contas/recuperar-senha`). O cadastro e o login já validam e-mail e senha, e o Supabase Auth já envia e-mail (ADR 0004). Falta o fluxo de "Esqueci a senha".

**Leia antes de começar** (nesta ordem):

1. `ui/screens/auth/SignInScreen.kt`, `SignInViewModel.kt` e `SignInViewModelTest.kt`: formulário, envio único e erro em português.
2. `ui/screens/account/ChangePasswordScreen.kt` e `ChangePasswordViewModel.kt`: a senha nova usa `PasswordPolicy` e não fica em `rememberSaveable` nem no `ViewModel`.
3. `domain/repository/AuthRepository.kt`, `data/repository/AuthRepositoryImpl.kt`, `domain/remote/RemoteAuthDataSource.kt` e `data/remote/SupabaseAuthDataSource.kt`: onde entram as chamadas novas. O SDK só aparece em `data/remote`.
4. `data/remote/SupabaseClientProvider.kt` e `data/remote/SupabaseErrorMapper.kt`: o cliente e o mapeamento de erro. O texto cru do SDK não chega na tela.
5. `ui/navigation/NavGraph.kt` e `Routes.kt`: rotas tipadas.
6. `docs/adr/0004-confirmacao-de-email.md` e o passo 9 do `README.md`: Site URL, Redirect URLs e o limite de e-mail.
7. `app/src/test/.../testing/FakeRemoteAuthDataSource.kt`.

**Estado atual:** não há "Esqueci a senha", deep link nem `resetPasswordForEmail`. O `flowType` do Auth é o padrão (`IMPLICIT`) e `scheme`/`host` estão vazios, então o redirect padrão das chamadas de auth é a Site URL do projeto.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Não revelar se o e-mail existe.** O sucesso de "Enviar link" é sempre o mesmo texto. Falha de rede, limite de envio, e-mail rejeitado pelo servidor e servidor indisponível continuam aparecendo, porque não dizem se a conta existe.
- **O link é um deep link PKCE:** `oncheck://redefinir-senha`. No Android o fragmento (`#access_token`) do fluxo implícito se perde antes de chegar no app; o PKCE devolve `?code=`, que o intent entrega. O `flowType` do cliente passa a `PKCE` e o `scheme`/`host` passam a ser esse link.
- **Cadastro, login, reenvio e troca de e-mail/senha logada não mudam de redirect.** Essas chamadas passam `redirectUrl = null` para o servidor continuar usando a Site URL (`https://914joseph.github.io/OnCheck/confirmado`). Sem isso, o redirect padrão viraria o deep link de redefinição.
- **O código PKCE só vale no aparelho que pediu o e-mail.** O verificador fica na memória do app. Abrir o link em outro aparelho é link inválido, com opção de pedir outro.
- **A sessão de recuperação não vira login.** O código é trocado sem gravar sessão (`saveSession = false`). Na hora de salvar a senha, a sessão entra só dentro de um guarda e sai em seguida (a anterior volta, se havia). O sync não dispara nesse intervalo. A pessoa entra de novo com a senha nova.
- **A política de senha é a do cadastro** (`PasswordPolicy`): 8 caracteres, maiúscula, minúscula, número, símbolo, no máximo 72 bytes. A confirmação tem de ser igual. A senha não passa por `trim()` e não fica em estado salvo.
- **Link inválido ou expirado** mostra a mensagem e "Pedir novo link". Não há como redefinir sem o código que o servidor aceitou.

## 4. Tarefas

### M4.32 — Fluxo "Esqueci a senha"

- **O que:** enviar o e-mail de redefinição, abrir a tela de nova senha pelo link e cobrir os estados de sucesso, erro, link inválido e senha nova no login.
- **Arquivos:**
  - criar `domain/model/RecoveryLink.kt`, `data/remote/RecoverySessionGuard.kt`, `ui/navigation/PendingRecoveryLink.kt`, `ui/navigation/RecoveryDeepLinkViewModel.kt`, `ui/screens/auth/ForgotPasswordScreen.kt`, `ForgotPasswordViewModel.kt`, `ResetPasswordScreen.kt`, `ResetPasswordViewModel.kt` e os testes correspondentes;
  - alterar `RemoteAuthDataSource`, `SupabaseAuthDataSource`, `AuthRepository`, `AuthRepositoryImpl`, `SupabaseClientProvider`, `RemoteException`, `RemoteErrorMessages`, `SyncStartup`, `FakeRemoteAuthDataSource`, `SignInScreen`, `Routes`, `NavGraph`, `MainActivity`, `AndroidManifest.xml`, `strings.xml`;
  - alterar `supabase/config.toml` (`additional_redirect_urls`), `README.md` (passo 9) e `docs/AVALIACAO.md`.
- **Como:**
  1. `RecoveryLinkParser.parse` entende só `oncheck://redefinir-senha`. `code` na query ou no fragmento vira `Code`. `error`, `error_code` ou `error_description` vira `Invalid` (o erro ganha do code). Qualquer outra URL vira `NotRecovery`. O parser não usa Android.
  2. `MainActivity` (`singleTop`) entrega `intent.dataString` no `onCreate` e no `onNewIntent`. A mesma URL não é oferecida de novo (rotação não reabre o link). `PendingRecoveryLink` guarda o último resultado; a `NavGraph` abre `ResetPasswordRoute` quando ele não é nulo.
  3. `requestPasswordReset` normaliza o e-mail e chama `auth.resetPasswordForEmail(email, redirectUrl = RecoveryLinkParser.REDIRECT_URL)`. E-mail inválido não sai do aparelho.
  4. `openRecoveryCode` chama `exchangeCodeForSession(code, saveSession = false)` e segura a sessão só em memória. Sem verificador, ou se o servidor recusar o código por outro motivo que não seja limite ou indisponibilidade, o erro é `RECOVERY_LINK_INVALID`.
  5. `completePasswordRecovery` recusa senha fora da política sem chamar o servidor. Com política válida, importa a sessão segurada dentro de `RecoverySessionGuard`, chama `updateUser { password = newPassword }` sem senha atual e, no `finally`, restaura a sessão anterior ou limpa a de recuperação. `SyncStartup` não agenda sync enquanto o guarda está ativo. `clearSession` apaga o verificador PKCE: se já houver um verificador mais novo (outro e-mail pedido), ele é lido antes e gravado de novo depois.
  6. Tela "Recuperar senha": e-mail, "Enviar link", carregando, erro de campo, rede e limite. Sucesso: "Se este e-mail tiver uma conta, enviamos um link…". Dois toques, uma chamada.
  7. Tela "Nova senha": conferindo o link; formulário com checklist, medidor, mostrar/ocultar e confirmação; sucesso com "Ir para entrar"; inválido com "Pedir novo link". A senha nova funciona em `signIn`. A sessão continua a de antes (visitante, se não havia conta aberta).
- **Critérios de aceitação:**
  - [ ] O fluxo envia o e-mail e mostra confirmação sem revelar se a conta existe.
  - [ ] O link abre a tela de nova senha e valida a política.
  - [ ] Link expirado/inválido mostra mensagem e opção de reenviar.
  - [ ] A nova senha funciona no login.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `RecoveryLinkParserTest` | `oncheck://redefinir-senha?code=abc` | `Code("abc")` |
  | `RecoveryLinkParserTest` | erro na query ou no fragmento, com ou sem `code` | `Invalid` |
  | `RecoveryLinkParserTest` | outro scheme, outro host, URL vazia | `NotRecovery` |
  | `AuthRepositoryImplTest` | e-mail com maiúsculas e espaços | servidor recebe o e-mail normalizado; sessão não muda |
  | `AuthRepositoryImplTest` | e-mail que não tem conta | sucesso, sem exceção |
  | `AuthRepositoryImplTest` | e-mail inválido | 0 chamadas |
  | `AuthRepositoryImplTest` | sem rede ao pedir o e-mail | `NETWORK` |
  | `AuthRepositoryImplTest` | código válido e senha na política | senha muda; entrar com a nova funciona; a antiga falha; sessão continua visitante |
  | `AuthRepositoryImplTest` | código desconhecido ou segunda troca | `RECOVERY_LINK_INVALID`; senha antiga continua |
  | `AuthRepositoryImplTest` | senha fora da política | 0 chamadas de troca |
  | `ForgotPasswordViewModelTest` | e-mail válido, e-mail desconhecido | `sent` verdadeiro; texto único |
  | `ForgotPasswordViewModelTest` | e-mail inválido, sem rede, dois toques | erro de campo ou `profile_error_network`; 0 ou 1 chamada |
  | `ResetPasswordViewModelTest` | link com código válido | fase pronta; senha fraca ou confirmação diferente não chama o servidor |
  | `ResetPasswordViewModelTest` | senha válida | fase salva; login com a nova senha |
  | `ResetPasswordViewModelTest` | link com `error_code` ou código desconhecido | fase inválida |
  | `ResetPasswordViewModelTest` | dois `submit` com servidor lento | 1 chamada de troca |

- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`. No emulador: "Esqueci a senha" com e-mail inválido e com e-mail qualquer (a confirmação não diz se a conta existe); deep link `oncheck://redefinir-senha?error_code=otp_expired` mostra o link inválido e "Pedir novo link". O e-mail de verdade e o login com a senha nova dependem da Redirect URL no projeto e ficam para a pessoa.
- **Não fazer:** criar senha para conta só Google (outro branch), trocar a página de confirmação de cadastro, gravar a senha em `rememberSaveable`, revelar se o e-mail está cadastrado.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Confirmação de cadastro e reenvio: M4.16, já na `main`. O redirect desses e-mails continua a Site URL.
- Trocar a senha estando logado, pedindo a senha atual: M4.23, já na `main`.
- SMTP de produção e dados de demonstração: `chore/backend-avaliacao` (M8.17).

## 6. Pegadinhas

- Sem `oncheck://redefinir-senha` em **Authentication > URL Configuration > Redirect URLs**, o Supabase ignora o `redirect_to` e manda a pessoa para a página de confirmação. O app não abre. O `config.toml` local já lista a URL; o projeto de avaliação na nuvem precisa da mesma entrada no painel.
- `flowType = PKCE` faz o cadastro e o `updateUser` envia `code_challenge`. O redirect explícito `null` mantém a Site URL. A confirmação de e-mail continua no `/verify` do servidor, antes do redirect; a página estática ignora o `code`.
- O verificador PKCE é um só. Pedir o e-mail de novo, ou reenviar a confirmação de cadastro, substitui o verificador e o link anterior passa a ser inválido.
- `clearSession()` apaga o verificador. Por isso a troca de senha lê o verificador atual e o grava de volta se ainda houver um.
- `exchangeCodeForSession` sem `saveSession = false` grava a sessão e o `SyncStartup` puxa os dados da conta. O guarda existe para isso não acontecer no meio da troca.
- O `ktlint` reformata raw strings. Não há raw string nova prevista.

## 7. Commits sugeridos

```text
docs(spec): especificar recuperacao de senha por e-mail          refs #179
feat(contas): recuperar a senha por link de e-mail               refs #179
docs(avaliacao): incluir o roteiro de esqueci a senha            refs #179
```

## 8. Para a pessoa revisar

- No painel do Supabase, em **Authentication > URL Configuration > Redirect URLs**, incluir `oncheck://redefinir-senha`. Sem isso o link do e-mail não abre o app.
- Com uma conta descartável, em Entrar tocar em **Esqueci a senha**, pedir o link, abri-lo **neste aparelho** e salvar uma senha nova. Entrar com a senha nova. A senha antiga falha.
- Pedir o link para um e-mail que não tem conta: a tela mostra o mesmo texto de sucesso.
- Abrir de novo o mesmo link, ou um link antigo: "Este link expirou ou não é mais válido" e **Pedir novo link**.
