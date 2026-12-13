# Spec — `feat/contas/cadastro-email-senha`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho M |
| Depende de | `feat/contas/modo-visitante` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.13 (#160), M4.14 (#161), M4.15 (#162), M4.16 (#163), M4.17 (#164) |
| Adequado para | ZCode com a pessoa no loop. A M4.16 depende de uma decisão sobre o provedor de e-mail, que é da pessoa, e os estados das telas precisam de conferência no emulador. |

## 1. Resultado esperado

Criar conta e entrar com e-mail e senha acontece em duas telas próprias (`SignInRoute` e
`SignUpRoute`). O cadastro valida o e-mail (formato, obrigatório e confirmação) e a senha (8
caracteres, maiúscula, minúscula, número e símbolo, com checklist e medidor de força) no próprio
campo, antes de chamar o servidor. Os erros do servidor (e-mail já usado, senha incorreta, rede)
aparecem em português, o botão não dispara duas vezes e a conta criada sem sessão (confirmação de
e-mail ligada) tem um caminho claro, com reenvio. O Perfil mostra se o e-mail da conta está
verificado e permite reenviar a confirmação.

## 2. Contexto

A seção M4 do roadmap separa o cadastro (M4.13 a M4.17) do modo visitante. O branch anterior
(`feat/contas/modo-visitante`) deixou a tela de entrar com o formulário antigo do Perfil, "sem
mudança de comportamento" e com uma validação provisória (`contains("@")`, senha de 6 caracteres).
Este branch troca essa tela pelas definitivas e põe a regra de e-mail e senha em classes puras.

**Leia antes de começar** (nesta ordem):

1. `ui/screens/signin/SignInViewModel.kt`, `SignInScreen.kt` e `SignInViewModelTest.kt`: o padrão
   de formulário, de envio (`submit`) e de erro que as telas novas herdam.
2. `ui/common/RemoteErrorMessages.kt` e `domain/remote/RemoteException.kt`: o que cada falha
   remota vira na tela. O texto cru do SDK nunca chega à UI.
3. `domain/remote/RemoteAuthDataSource.kt`, `data/remote/SupabaseAuthDataSource.kt`,
   `data/remote/SessionManagerImpl.kt` e `domain/model/Session.kt`: de onde vem o estado de
   verificação do e-mail.
4. `ui/navigation/NavGraph.kt`, `Routes.kt` e `ui/screens/welcome/WelcomeScreen.kt`: hoje "Entrar" e
   "Criar conta" abrem a mesma `SignInRoute`.
5. `ui/screens/profile/ProfileViewModel.kt` e `ProfileScreen.kt`.
6. `app/src/test/.../testing/FakeRemoteAuthDataSource.kt` e `ArchitectureTest.kt`.
7. `docs/ROADMAP.md` (M4.13 a M4.17 e a tabela de riscos), `docs/adr/0001-backend-supabase.md`
   (consequência "E-mail"), `README.md` (passo 9) e `docs/AVALIACAO.md` (seção 5.6).

**Estado atual:** `SignInViewModel` guarda e-mail e senha, valida com `profile_error_email` e
`profile_error_password` e expõe `signIn()` e `signUp()` na mesma tela. `Session.Authenticated`
só tem `userId` e `email`; nada diz se o e-mail foi verificado. O Supabase estava com **Confirm
email** desligado no projeto de avaliação (README, passo 9) quando a spec foi escrita.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Duas telas, duas rotas:** `SignInRoute` (entrar) e `SignUpRoute` (criar conta), no pacote novo
  `ui/screens/auth/`. O pacote `ui/screens/signin/` some. O Bem-vindo manda "Entrar" para
  `SignInRoute` e "Criar conta" para `SignUpRoute`; cada tela tem o atalho para a outra, que
  **troca** a rota (`popUpTo` da atual, `inclusive`) para o voltar do sistema não empilhar as duas.
  O `SignInViewModel` não sabe de cadastro e o `SignUpViewModel` não sabe de login.
- **Validadores são objetos puros em `domain/validation/`:** `EmailValidator` e `PasswordPolicy`.
  Sem Android, sem `Context`, sem `R`. Devolvem enums de erro; o texto em português vem de
  `strings.xml`, mapeado na camada de UI. O `ArchitectureTest` passa a proibir `android.` e
  `androidx.` nesse pacote.
- **E-mail sem regex gigante:** a validação é um conjunto de regras pequenas e nomeadas (uma `@`,
  parte local, domínio e rótulos), em ASCII. Não é a RFC 5322 inteira: aceita o que o Supabase
  aceita na prática e recusa espaço, emoji, acento e ponto duplo.
- **E-mail normalizado no cliente:** `EmailValidator.normalize` faz `trim()` e `lowercase(Locale.ROOT)`
  e é o valor enviado ao servidor em login, cadastro e reenvio. A comparação com a confirmação usa a
  mesma normalização. O servidor continua normalizando; o cliente não depende disso.
- **Política de senha do cadastro:** mínimo de 8 caracteres, uma maiúscula, uma minúscula, um
  número e um símbolo (qualquer caractere que não seja letra, número nem espaço). Máximo de 72
  bytes em UTF-8, porque o servidor usa bcrypt, que ignora o que passa disso; essa regra aparece como
  erro do campo, não como item do checklist. Espaços são permitidos e a senha **nunca** passa por
  `trim()`. A política vale só para **criar** senha: o **login** exige apenas senha não vazia, para
  não trancar para fora quem criou a conta com a regra antiga de 6 caracteres.
- **Medidor de força** é função pura de `PasswordPolicy`: `NONE` (vazia), `WEAK` (até 2 requisitos),
  `FAIR` (3 ou 4), `GOOD` (todos os 5, menos de 12 caracteres) e `STRONG` (todos os 5, a partir de
  12). Toda senha que cumpre a política é pelo menos `GOOD`: o medidor nunca chama de fraca uma
  senha que o app aceita.
- **Quando o erro aparece:** no cadastro, o campo mostra erro depois de perder o foco (`touched`) ou
  quando a pessoa tenta enviar, nunca no primeiro desenho da tela nem a cada letra, e o erro some assim
  que o valor fica válido. No login os erros só aparecem depois de uma tentativa de entrar. O
  botão de cadastro fica desabilitado enquanto qualquer campo está inválido; o `ViewModel` valida de
  novo em `signUp()` (o teclado "Concluir" chama a mesma função).
- **A senha não é guardada:** vive só no `StateFlow` do `ViewModel` (memória), nunca em
  `SavedStateHandle`, `rememberSaveable`, `SharedPreferences` ou log, e é apagada depois de enviar.
  Mostrar/ocultar é um `remember` local ao campo, que volta a ocultar ao recriar a tela.
- **Erros de servidor** continuam passando por `Throwable.toAccountMessageRes()`. Não há texto cru do
  SDK na tela. "Senha incorreta" e "e-mail inexistente" são a mesma mensagem (o servidor já não
  diferencia), e o reenvio de confirmação responde igual exista o e-mail ou não.
- **Verificação de e-mail (M4.16):** `RemoteUser` e `Session.Authenticated` ganham `emailVerified`
  (padrão `true`, para não quebrar quem constrói esses tipos). O reenvio é
  `RemoteAuthDataSource.resendConfirmationEmail(email)` (`auth.resendEmail(OtpType.Email.SIGNUP, email)`),
  exposto por `AuthRepository`. O `SessionManager` só carrega o estado, pelo `Session`. Reenviar
  tem uma **espera de 60 s** no cliente (o provedor também recusa envios em menos de 60 s), que
  começa depois de um envio aceito ou de uma recusa por limite (`RATE_LIMITED`, que mostra a
  mensagem própria de limite). Falha de rede ou do servidor não força espera. O botão "Já confirmei" renova
  a sessão (`SessionManager.refresh()`) para o Perfil ler o estado novo.
- **Decisão do provedor de e-mail (M4.16):** o responsável ligou **Confirm email** no projeto de
  avaliação; o SMTP próprio e a Site URL ficam como pendência do M8.17. Os motivos e as consequências
  estão em `docs/adr/0004-confirmacao-de-email.md`. O app suporta os dois estados; nada no código
  depende da escolha.
- **Sem migração de schema.** Nenhuma `@Entity` muda.

## 4. Tarefas

Uma issue por tarefa, nesta ordem. A M4.17 (testes dos validadores) é escrita **junto** das
M4.13 e M4.14, e o commit dela fecha a issue; o ponto de verificação roda tudo.

### M4.13 — Validar e-mail no cadastro

- **O que:** validar formato, obrigatoriedade e confirmação do e-mail, com erro no campo.
- **Arquivos:**
  - criar `domain/validation/EmailValidator.kt`;
  - criar `ui/screens/auth/SignUpViewModel.kt`, `SignUpScreen.kt` e `AuthFields.kt` (campo de e-mail);
  - `res/values/strings.xml`.
- **Como:**
  1. `EmailValidator`:

     ```kotlin
     enum class EmailError { EMPTY, INVALID }
     enum class EmailConfirmationError { EMPTY, MISMATCH }

     object EmailValidator {
         const val MAX_LENGTH = 254
         fun normalize(raw: String): String
         fun validate(raw: String): EmailError?
         fun validateConfirmation(email: String, confirmation: String): EmailConfirmationError?
     }
     ```

     `validate` normaliza antes de olhar. Regras: vazio (depois do `trim`) é `EMPTY`; tudo o que
     segue é `INVALID`: mais de 254 caracteres; qualquer espaço ou caractere de controle dentro do
     texto; qualquer caractere fora de ASCII; não ter exatamente uma `@`; parte local vazia, com mais
     de 64 caracteres, começando ou terminando em `.`, com `..` ou com caractere fora de
     ``A-Za-z0-9.!#$%&'*+/=?^_`{|}~-``; domínio sem ponto, com rótulo vazio ou maior que 63, rótulo que
     começa ou termina em `-` ou tem caractere fora de `A-Za-z0-9-`, ou último rótulo com menos de 2
     caracteres ou só números.
  2. `validateConfirmation` devolve `EMPTY` se a confirmação está em branco e `MISMATCH` se os
     normalizados diferem.
  3. `SignUpViewModel` (padrão do `SignInViewModel`: `StateFlow`, `combine`, `submit`): estado com
     `email`, `emailConfirmation`, `password`, `touched`, `isSubmitting`, `errorRes` do servidor;
     campos derivados `emailError`, `confirmationError`, `canSubmit`. Funções `onEmailChange`,
     `onEmailConfirmationChange`, `onFieldBlur(field)`.
  4. Em `SignUpScreen`, `EmailField` com `isError` e `supportingText`, e o botão **Criar conta**
     `enabled = state.canSubmit && !state.isSubmitting`.
- **Critérios de aceitação:**
  - [ ] E-mail vazio, inválido ou diferente da confirmação mostra erro no campo.
  - [ ] O erro some ao corrigir.
  - [ ] O botão de cadastro fica desabilitado enquanto inválido.
  - [ ] A validação é uma classe pura testada.
- **Casos de teste** (`EmailValidatorTest`, M4.17):

  | Entrada | Saída |
  |---|---|
  | `""`, `"   "` | `EMPTY` |
  | `"ana@exemplo.com"`, `"  Ana@Exemplo.COM  "`, `"a.b+tag@sub.exemplo.com.br"`, `"a_b-c@x-y.io"` | `null` |
  | `"ana"`, `"ana@"`, `"@exemplo.com"`, `"ana@exemplo"`, `"ana@@exemplo.com"`, `"a@b@c.com"` | `INVALID` |
  | `"ana @exemplo.com"`, `"ana@exem plo.com"`, `"ana\t@exemplo.com"` | `INVALID` (espaço dentro) |
  | `".ana@exemplo.com"`, `"ana.@exemplo.com"`, `"a..na@exemplo.com"` | `INVALID` |
  | `"ana@-exemplo.com"`, `"ana@exemplo-.com"`, `"ana@exemplo..com"`, `"ana@exemplo.c"`, `"ana@exemplo.123"` | `INVALID` |
  | `"ana😀@exemplo.com"`, `"ana@exemplo😀.com"`, `"joão@exemplo.com"` | `INVALID` |
  | parte local de 65 caracteres; e-mail de 255 caracteres | `INVALID` |
  | confirmação igual, ou igual com caixa e espaços diferentes | `null` |
  | confirmação vazia; confirmação diferente | `EMPTY`; `MISMATCH` |

- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.validation.EmailValidatorTest"`.
  No emulador, em "Criar conta": e-mail vazio, `ana`, `ana@exemplo.com` com confirmação
  diferente e depois igual.
- **Não fazer:** validar a senha aqui (M4.14), regex de RFC 5322, normalizar só no servidor.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.14 — Aplicar a política de senha

- **O que:** a política de 8 caracteres, maiúscula, minúscula, número e símbolo, com checklist e
  medidor de força que mudam enquanto a pessoa digita.
- **Arquivos:**
  - criar `domain/validation/PasswordPolicy.kt`;
  - criar `ui/screens/auth/PasswordChecklist.kt` (checklist e medidor) e o `PasswordField` com
    mostrar/ocultar em `AuthFields.kt`;
  - alterar `SignUpViewModel` e `SignUpScreen`; `strings.xml`.
- **Como:**
  1. `PasswordPolicy`:

     ```kotlin
     enum class PasswordRequirement { MIN_LENGTH, UPPERCASE, LOWERCASE, DIGIT, SYMBOL }
     enum class PasswordStrength { NONE, WEAK, FAIR, GOOD, STRONG }

     data class PasswordCheck(
         val met: Set<PasswordRequirement>,
         val tooLong: Boolean,
         val strength: PasswordStrength,
     ) {
         val isValid: Boolean
     }

     object PasswordPolicy {
         const val MIN_LENGTH = 8
         const val MAX_BYTES = 72
         fun evaluate(password: String): PasswordCheck
     }
     ```

     `isValid` é "os 5 requisitos cumpridos e não `tooLong`". Contagem de caracteres por pontos de
     código (um emoji conta 1). Maiúscula e minúscula usam `Character.isUpperCase/isLowerCase`
     (acentuadas contam); número é `Character.isDigit`; símbolo é qualquer ponto de código que não
     seja letra, número nem espaço (`Character.isWhitespace`).
  2. `PasswordChecklist` desenha uma linha por `PasswordRequirement`, na ordem do enum, com ícone e
     cor de `MaterialTheme` (cumprido: `primary`; pendente: `onSurfaceVariant`; senha vazia: todos
     pendentes, sem erro), e `PasswordStrengthMeter` com barra segmentada e o rótulo da força.
     Ambos são só desenho: recebem o `PasswordCheck` pronto.
  3. `PasswordField`: `visualTransformation` alternado por um `remember { mutableStateOf(false) }`
     e `IconButton` com `contentDescription` ("Mostrar senha" e "Ocultar senha").
  4. Senha fora da política: o botão fica desabilitado e o campo mostra o erro
     `auth_error_password_policy` ("A senha não cumpre todos os requisitos abaixo.") depois de
     `touched`; senha acima de 72 bytes mostra `auth_error_password_too_long`.
- **Critérios de aceitação:**
  - [ ] Cada requisito aparece no checklist e atualiza ao digitar.
  - [ ] Senha fora da política bloqueia o cadastro com mensagem clara.
  - [ ] Mostrar/ocultar senha funciona.
  - [ ] A regra é uma classe pura testada.
- **Casos de teste** (`PasswordPolicyTest`, M4.17):

  | Entrada | Requisitos cumpridos | Válida | Força |
  |---|---|---|---|
  | `""` | nenhum | não | `NONE` |
  | `"abc"` | `LOWERCASE` | não | `WEAK` |
  | `"abcdefgh"` | `MIN_LENGTH`, `LOWERCASE` | não | `WEAK` |
  | `"Abcdefgh"` | `MIN_LENGTH`, `UPPERCASE`, `LOWERCASE` | não | `FAIR` |
  | `"Abcdefg1"` | tudo menos `SYMBOL` | não | `FAIR` |
  | `"abcdefg1!"` | tudo menos `UPPERCASE` | não | `FAIR` |
  | `"ABCDEFG1!"` | tudo menos `LOWERCASE` | não | `FAIR` |
  | `"Abcdef!!"` | tudo menos `DIGIT` | não | `FAIR` |
  | `"Ab1!"` | tudo menos `MIN_LENGTH` | não | `FAIR` |
  | `"Abcdef1!"` | todos | sim | `GOOD` |
  | `"Abcdef1!Abcdef1!"` | todos | sim | `STRONG` |
  | `"Abcdef1 "` (espaço no fim) | tudo menos `SYMBOL` | não | `FAIR` |
  | `"Abcde 1!"` (espaço no meio) | todos | sim | `GOOD` |
  | `"Ábcdef1!"` (acento) | todos | sim | `GOOD` |
  | `"Abcdef1😀"` | todos (emoji é símbolo) | sim | `GOOD` |
  | 7 caracteres com os 5 tipos | tudo menos `MIN_LENGTH` | não | `FAIR` |
  | válida com 73 bytes | todos | **não** (`tooLong`) | `STRONG` |
  | válida com exatamente 72 bytes | todos | sim | `STRONG` |

  Mais: a senha não é alterada (`"  Abcdef1!  "` é avaliada com os espaços) e a política é
  monotônica (acrescentar caractere nunca tira um requisito já cumprido).
- **Verificação:** `./gradlew :app:testDebugUnitTest --tests "com.oncheck.app.domain.validation.PasswordPolicyTest"`.
  No emulador: digitar `abc`, `Abcdefg1`, `Abcdef1!`, `Abcdef1!Abcdef1!` e ver o checklist e o
  medidor mudarem; o olho mostra e oculta; o botão só habilita com a política cumprida.
- **Não fazer:** lista de senhas comuns, exigir confirmação de senha, mudar a regra do login,
  recuperar senha (M4.32).
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.15 — Construir as telas de login e cadastro

- **O que:** as telas definitivas de entrar e de criar conta, com carregando, sucesso e erro.
- **Arquivos:**
  - mover `ui/screens/signin/*` para `ui/screens/auth/` (`git mv`) e reescrever `SignInViewModel`
    e `SignInScreen`; criar `SignUpScreen.kt` e `SignUpViewModel.kt` (já iniciados nas tarefas
    anteriores);
  - alterar `ui/navigation/Routes.kt` (`SignUpRoute`), `NavGraph.kt`, `welcome/WelcomeScreen.kt`;
  - `ui/common/RemoteErrorMessages.kt` (textos novos), `strings.xml`;
  - testes: mover `SignInViewModelTest.kt` para `ui/screens/auth/` e criar `SignUpViewModelTest.kt`;
    atualizar `ArchitectureTest.kt` (`/screens/auth/`).
- **Como:**
  1. `SignInViewModel`: campos `email` e `password`; `signIn()` valida só e-mail (`EmailValidator`) e
     senha não vazia, normaliza o e-mail, chama `authRepository.signIn` e limpa a senha; erro de servidor
     vira `errorRes` por `toAccountMessageRes()`. `submit` ignora toque enquanto `isSubmitting`
     (o botão também fica desabilitado). Sucesso: a sessão vira `Authenticated` e a tela chama
     `onSignedIn` (a navegação é a mesma de hoje, `enterMain()`).
  2. `SignUpViewModel.signUp()`: se `canSubmit` é falso, marca todos os campos como `touched` e
     para (0 chamadas ao servidor). Se passa, normaliza o e-mail, chama `authRepository.signUp`, limpa a
     senha e, conforme `authRepository.currentUserId()`: com sessão, a tela navega; sem sessão
     (confirmação ligada), o estado vira `pendingConfirmationEmail` e a tela mostra o painel
     "Confirme seu e-mail" (M4.16).
  3. Mensagens (todas em `strings.xml`, nenhuma do SDK): e-mail já usado
     (`profile_error_email_exists`), senha incorreta (`profile_error_credentials`, que já cobre
     e-mail inexistente), rede (`profile_error_network`), limite (`profile_error_rate_limit`),
     genérico (`profile_error_generic`). Os `profile_error_email` e `profile_error_password` do
     formulário antigo saem. `profile_error_weak_password` ("Use pelo menos 6 caracteres") passa a
     dizer que a senha é fraca para o servidor, sem número.
  4. Os dois formulários têm: indicador no botão enquanto envia, campos desabilitados
     durante o envio, `imeAction` Next/Done, o texto "Modo visitante: os dados ficam neste aparelho" só
     como nota, e o atalho para a outra tela (`auth_go_to_sign_up` e `auth_go_to_sign_in`).
  5. `NavGraph`: `composable<SignUpRoute>`; o atalho entre as duas telas usa
     `navigate(...) { popUpTo<SignInRoute/SignUpRoute> { inclusive = true } }`. `WelcomeScreen` ganha
     `onSignUp`. `enterMain()` não muda.
  6. Um login que volta `EMAIL_NOT_CONFIRMED` mostra a mensagem e o botão "Reenviar e-mail de
     confirmação" (M4.16).
- **Critérios de aceitação:**
  - [ ] Login e cadastro têm estados de carregando, sucesso e erro.
  - [ ] Erros de e-mail já usado, senha incorreta e rede aparecem em português.
  - [ ] O botão não dispara duas vezes durante o carregamento.
  - [ ] Após sucesso, a navegação vai para a Home/Perfil.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `SignInViewModelTest` | e-mail e senha corretos | sessão `Authenticated`, senha limpa, sem erro, `isSubmitting` falso |
  | `SignInViewModelTest` | senha errada | `profile_error_credentials`, sessão continua `Guest` |
  | `SignInViewModelTest` | e-mail ` A@Example.TEST ` | o servidor recebe `a@example.test` |
  | `SignInViewModelTest` | e-mail inválido; senha vazia | erro no campo, 0 chamadas ao servidor |
  | `SignInViewModelTest` | senha de 6 caracteres de uma conta antiga | entra (login não aplica a política) |
  | `SignInViewModelTest` | sem rede | `profile_error_network` |
  | `SignInViewModelTest` | dois `signIn()` seguidos com o servidor lento | 1 chamada ao servidor |
  | `SignInViewModelTest` | servidor responde `EMAIL_NOT_CONFIRMED` | erro `profile_error_email_not_confirmed` e `canResend` verdadeiro |
  | `SignUpViewModelTest` | dados válidos | conta criada, sessão `Authenticated`, senha limpa |
  | `SignUpViewModelTest` | e-mail já usado | `profile_error_email_exists`, sem sessão |
  | `SignUpViewModelTest` | sem rede | `profile_error_network` |
  | `SignUpViewModelTest` | dados inválidos e `signUp()` direto | 0 chamadas ao servidor, todos `touched` |
  | `SignUpViewModelTest` | campos vazios sem toque | nenhum erro mostrado; depois do `onFieldBlur`, erro de vazio |
  | `SignUpViewModelTest` | e-mail inválido, depois corrigido | erro aparece e some |
  | `SignUpViewModelTest` | confirmação diferente, depois igual | `MISMATCH` e some |
  | `SignUpViewModelTest` | senha fora da política, depois dentro | `canSubmit` falso e depois verdadeiro |
  | `SignUpViewModelTest` | dois `signUp()` seguidos | 1 chamada ao servidor |
  | `SignUpViewModelTest` | confirmação de e-mail ligada | `pendingConfirmationEmail` preenchido, sessão continua `Guest` |
  | `ArchitectureTest` | `domain/validation` | sem `android.` nem `androidx.` |

- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`. No
  emulador: entrar com senha errada, criar conta com e-mail já usado, repetir sem rede (modo
  avião), criar uma conta válida e voltar na Home; o voltar do sistema sai do app.
- **Não fazer:** login com Google (M4.18), recuperar senha (M4.32), validar a senha atual no
  login, guardar a senha em estado salvo.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.16 — Verificar e-mail e permitir reenvio

- **O que:** mostrar no Perfil se o e-mail está verificado, reenviar a confirmação com feedback e
  registrar a decisão sobre o provedor de e-mail.
- **Arquivos:**
  - alterar `domain/remote/RemoteAuthDataSource.kt` (`RemoteUser.emailVerified`,
    `resendConfirmationEmail`), `data/remote/SupabaseAuthDataSource.kt`,
    `domain/model/Session.kt` (`emailVerified`), `data/remote/SessionManagerImpl.kt`,
    `domain/repository/AuthRepository.kt` e `data/repository/AuthRepositoryImpl.kt`;
  - criar `ui/common/ConfirmationResender.kt` (com o `ResendCooldown`) e
    `ui/common/ResendConfirmationUi.kt` (botão e feedback);
  - alterar `ProfileViewModel`, `ProfileScreen`, `SignUpViewModel`, `SignUpScreen`,
    `SignInViewModel`, `SignInScreen`; `strings.xml`;
  - alterar `testing/FakeRemoteAuthDataSource.kt`;
  - criar `docs/adr/0004-confirmacao-de-email.md`; alterar `README.md` (passo 9) e
    `docs/AVALIACAO.md`.
- **Como:**
  1. `RemoteUser(id, email, emailVerified = true)`. No Supabase, `emailVerified =
     user.emailConfirmedAt != null`. `SessionManagerImpl` repassa para `Session.Authenticated`.
  2. `ResendCooldown(scope, seconds = 60)`: `remaining: StateFlow<Int>` e `start()` que conta de
     60 a 0 por `delay(1_000)`.
  3. `ConfirmationResender(scope, authRepository)` concentra a regra do reenvio e é usado pelos três
     `ViewModel`: ignora o pedido se já há envio em andamento ou espera; chama
     `authRepository.resendConfirmationEmail(email)`; sucesso: mensagem
     `auth_message_confirmation_resent` e inicia a espera; `RATE_LIMITED`: `auth_error_resend_limit` e
     inicia a espera; outro erro: `toAccountMessageRes()`, sem espera. A mensagem não diz se o e-mail
     existe.
  4. `ProfileScreen` (conta logada): uma linha de estado, "E-mail verificado" ou "E-mail não
     verificado", e, se não verificado, o texto explicando, os botões "Reenviar e-mail de
     confirmação" (desabilitado durante a espera, com os segundos restantes) e "Já confirmei"
     (`SessionManager.refresh()`). O restante do Perfil continua funcionando: **a verificação não bloqueia
     nada local** nem a sincronização.
  5. `ADR 0004`: o que foi decidido (confirmação desligada no projeto de avaliação, SMTP próprio
     como caminho de produção), o limite de 2 e-mails por hora do provedor embutido, o que o app faz
     nos dois estados e o que muda na configuração. O passo 9 do README e o AV-26 apontam para ele.
- **Critérios de aceitação:**
  - [ ] O Perfil mostra o estado de verificação.
  - [ ] O reenvio tem feedback e respeita o limite do provedor.
  - [ ] A decisão sobre desligar a confirmação ou usar SMTP está registrada.
  - [ ] O fluxo não bloqueia o uso local quando a verificação está desligada.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `SessionManagerImplTest` | usuário com `emailVerified = false` | `Session.Authenticated(..., emailVerified = false)` |
  | `AuthRepositoryImplTest` | `resendConfirmationEmail` | o servidor recebe o e-mail normalizado uma vez |
  | `ProfileViewModelTest` | reenviar com sucesso | mensagem de reenvio e espera de 60 s |
  | `ProfileViewModelTest` | reenviar duas vezes seguidas | 1 chamada ao servidor |
  | `ProfileViewModelTest` | servidor com limite | `auth_error_resend_limit` e espera iniciada |
  | `ProfileViewModelTest` | falha de rede ao reenviar | `profile_error_network`, sem espera |
  | `ProfileViewModelTest` | "Já confirmei" depois que o servidor confirma | sessão com `emailVerified = true` |
  | `ProfileViewModelTest` | usuário não verificado | sync e sair continuam funcionando |
  | `SignUpViewModelTest` | reenviar no painel de confirmação | igual ao Perfil |
  | `ConfirmationResenderTest` | `start()` e 60 s virtuais | `remaining` vai de 60 a 0; novo `start()` reinicia |
  | `ConfirmationResenderTest` | reenvio durante a espera | 0 chamadas ao servidor |

- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug`, `ktlintCheck`. No
  emulador com **Confirm email ligado** (estado atual do projeto): o cadastro termina em "Confirme
  seu e-mail", entrar antes de confirmar mostra o aviso e o reenvio, e entrar depois de confirmar
  mostra "E-mail verificado" no Perfil. O estado "não verificado" do Perfil exige uma sessão aberta
  antes da confirmação e fica coberto só por teste unitário; isso vai registrado no PR.
- **Não fazer:** backend de avaliação e SMTP de produção (M8.17), redefinição de senha (M4.32),
  bloquear o app inteiro até verificar, mensagem que revele se o e-mail existe.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.17 — Testar os validadores de e-mail e senha

- **O que:** testes de unidade puros das duas classes, cobrindo válidos, inválidos e borda.
- **Arquivos:** criar `app/src/test/java/com/oncheck/app/domain/validation/EmailValidatorTest.kt` e
  `PasswordPolicyTest.kt`; `ArchitectureTest.kt`.
- **Como:** as tabelas das tarefas M4.13 e M4.14 viram os testes. Cada requisito da senha tem um
  teste que o isola (a única regra violada) e um que combina violações. Os testes de e-mail incluem
  espaço, maiúsculas e emoji. Rode o mutante de verificação à mão: relaxar uma regra (por exemplo
  `MIN_LENGTH = 6`, ou aceitar `..`) tem de derrubar pelo menos um teste; registre no PR que foi feito.
- **Critérios de aceitação:**
  - [ ] Casos de e-mail válido/inválido e confirmação estão cobertos.
  - [ ] Casos de senha por requisito e combinação estão cobertos.
  - [ ] Testes falham se a regra for relaxada.
  - [ ] Nenhum teste depende de Android.
- **Verificação:** `./gradlew :app:testDebugUnitTest`.
- **Não fazer:** testar telas aqui (M4.15), usar Robolectric, mockar os validadores.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`.

## 5. Fora do escopo

- Login com Google: `feat/contas/login-google` (M4.18).
- Recuperar senha ("Esqueci a senha"): `feat/contas/recuperar-senha` (M4.32).
- Perfil completo (foto, nome, trocar e-mail ou senha): `feat/contas/perfil` (M4.20).
- Projeto de avaliação, SMTP de produção e dados de demonstração: `chore/backend-avaliacao` (M8.17).
- Levar os dados do visitante para a conta: `feat/contas/migrar-dados-visitante` (M4.31).

## 6. Pegadinhas

- Com **Confirm email** ligado, o Supabase responde ao `signUp` com sucesso e **sem sessão**; com o
  e-mail já cadastrado e confirmado ele também responde sem erro (para não revelar a conta). Com a
  confirmação desligada, o e-mail repetido volta `user_already_exists`, que é o caso
  `EMAIL_ALREADY_USED`. Os dois comportamentos têm de funcionar.
- O limite do provedor embutido é de **2 e-mails por hora** e o Supabase recusa reenvio em menos de
  60 s: no teste manual, o `RATE_LIMITED` aparece cedo. Não é bug do app.
- `Throwable.toAccountMessageRes()` devolve a mesma mensagem para falhas diferentes de sync. Não
  crie textos novos para coisas que ele já cobre.
- `PasswordVisualTransformation` sozinho nunca mostra a senha: o estado de mostrar/ocultar precisa
  trocar a transformação por `VisualTransformation.None`. O ícone troca junto, e o
  `contentDescription` descreve a ação.
- `String.length` conta unidades UTF-16: um emoji vale 2. Contagem de senha usa pontos de código; o
  teto de 72 usa bytes UTF-8.
- `lowercase()` sem `Locale.ROOT` depende do idioma do aparelho (o turco muda o `I`).
- O `ktlint` reformata raw strings; confira o diff depois do `ktlintFormat`.
- `ArchitectureTest.only the account screens depend on the session` lista as pastas das telas de
  conta: troque `/screens/signin/` por `/screens/auth/`, senão o teste acusa as telas novas.
- `rememberSaveable` com senha grava a senha no `Bundle` do estado salvo. Não use.

## 7. Commits sugeridos

```text
docs(spec): especificar cadastro com e-mail e senha                      refs #160 #161 #162 #163 #164
feat(contas): validar e-mail no cadastro                                 refs #160 #164
feat(contas): aplicar a politica de senha com checklist e medidor        refs #161 #164
feat(contas): construir as telas de login e cadastro                     refs #162
feat(contas): verificar e-mail e permitir reenvio                        refs #163
docs(avaliacao): atualizar roteiro de cadastro e verificacao de e-mail   refs #162 #163
```

## 8. Para a pessoa revisar

- **Decisão da M4.16:** a confirmação de e-mail está ligada no projeto (ADR 0004). Falta SMTP próprio
  e a Site URL no painel; sem o SMTP, o limite do provedor embutido bloqueia cadastros por cerca de
  uma hora. O código serve aos dois estados. O `PLANO-CORE-FINAL` ainda assume a confirmação
  desligada e precisa ser alinhado por quem o mantém.
- Em "Criar conta": o erro não pode aparecer antes de a pessoa mexer no campo, e o checklist tem
  de acompanhar cada letra.
- Se o estado "não verificado" for conferido de verdade, é preciso ligar **Confirm email** no painel
  do Supabase (ou criar a conta sem sessão) e ter um e-mail de teste.
- A política vale só ao criar conta: contas antigas com senha de 6 caracteres entram normalmente.
