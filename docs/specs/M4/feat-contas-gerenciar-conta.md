# Spec — `feat/contas/gerenciar-conta`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho G |
| Depende de | `feat/contas/perfil` (já na `main`), `feat/contas/modo-visitante` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.23 (#170), M4.24 (#171), M4.25 (#172) |
| Adequado para | ZCode com a pessoa no loop. Reautenticação e exclusão são irreversíveis; a confirmação de e-mail e a exclusão dependem do Supabase de avaliação. |

## 1. Resultado esperado

Quem está logado encontra **Gerenciar conta** no Perfil, troca e-mail com reautenticação e
confirmação no novo endereço, troca a senha pedindo a atual, sai da conta escolhendo manter ou
apagar os dados locais e exclui a conta e os dados — na nuvem e no aparelho — depois de confirmar e
reautenticar, voltando ao modo visitante.

## 2. Contexto

O roadmap (M4.23 a M4.25) fecha a gestão da conta exigida pela Google Play: mudar e-mail e senha,
sair com clareza sobre os dados locais e excluir conta e dados dentro do app. O Perfil já tem nome,
foto, vínculo Google e o diálogo de saída da M4.12; não há tela para e-mail/senha nem exclusão.

**Leia antes de começar** (nesta ordem):

1. `docs/specs/M4/feat-contas-modo-visitante.md` (M4.12) e `feat-contas-login-google.md` (M4.19):
   o diálogo de saída já implementado e o padrão de reautenticação com `signInWithEmail`.
2. `domain/repository/AuthRepository.kt`, `data/repository/AuthRepositoryImpl.kt`,
   `domain/remote/RemoteAuthDataSource.kt`, `data/remote/SupabaseAuthDataSource.kt`:
   onde entram `changeEmail`, `changePassword`, `reauthenticateWithGoogle` e `updateUser`.
3. `domain/remote/RemoteException.kt`, `data/remote/SupabaseErrorMapper.kt`,
   `ui/common/RemoteErrorMessages.kt`: todo erro do SDK vira `RemoteError` com texto em português.
4. `data/remote/SupabasePostgrestDataSource.kt`, `domain/remote/RemoteDataSource.kt`,
   `domain/remote/RemoteStorageDataSource.kt`, `data/remote/SupabaseStorageDataSource.kt`:
   a RPC de exclusão e a listagem dos objetos do dono no bucket `avatars`.
5. `data/remote/SessionManagerImpl.kt`, `data/repository/SyncRepositoryImpl.kt`
   (`clearLocalData`), `di/DatabaseModule.kt`, `di/RemoteModule.kt`.
6. `ui/screens/profile/ProfileScreen.kt`, `ProfileViewModel.kt`;
   `ui/screens/auth/SignUpViewModel.kt`, `SignUpScreen.kt`, `AuthFields.kt`,
   `PasswordChecklist.kt`, `domain/validation/EmailValidator.kt`, `PasswordPolicy.kt`.
7. `ui/navigation/Routes.kt`, `ui/navigation/NavGraph.kt`: rotas tipadas fora das abas.
8. `supabase/migrations/20261209120200_keys_indexes_updated_at.sql`,
   `20261214120000_avatars_bucket.sql`, `supabase/tests/rls_test.sql` e `avatars_bucket_test.sql`.
9. `docs/AVALIACAO.md` (seção 4 e AV-66) e as issues #170, #171 e #172.

**Estado atual:** o Perfil tem "Sair" com o diálogo de escolha (`SignOutChoiceDialog`) e
confirmação para apagar (`EraseConfirmationDialog`), já sem apagar nada antes da confirmação
(M4.12). Não existe rota `ui/screens/account/`, nem operação de alterar e-mail/senha/excluir
conta. `RemoteAuthDataSource` não tem `updateUser`; `RemoteStorageDataSource` não lista objetos;
não há RPC para excluir `auth.users`.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **M4.24 já está implementada pela M4.12.** O fluxo atual no Perfil (manter/apagar/cancelar,
  ordem dados locais → `signOut()`, bloqueio durante sync) atende à #171. Esta tarefa só confere,
  testa e documenta; se a conferência achar lacuna, corrige só ela. Não criar outro diálogo de
  saída nem reutilizar o de exclusão de conta.
- **Telas novas em `ui/screens/account/`:** `AccountSettingsScreen` (entrada "Gerenciar conta" no
  Perfil), `ChangeEmailScreen`, `ChangePasswordScreen` e `DeleteAccountScreen`, com rotas tipadas
  `AccountSettingsRoute`, `ChangeEmailRoute`, `ChangePasswordRoute` e `DeleteAccountRoute` no
  `NavHost` raiz, fora das abas. Cada tela com ViewModel Hilt.
- **Reautenticação por senha:** antes de alterar e-mail, senha ou excluir, o repositório confere a
  senha atual com `remote.signInWithEmail(EmailValidator.normalize(session.email), password)`,
  como `unlinkGoogle` já faz. Senha errada interrompe antes de qualquer mudança. Na troca de senha,
  `currentPassword` também vai para `UserUpdateBuilder` (o servidor só exige se estiver
  configurado para isso). A sessão continua na mesma conta.
- **Contas só Google:** alterar e-mail e senha exigem `AuthProvider.EMAIL` na sessão; para conta só
  Google as telas mostram explicação de que a ação está disponível só para contas com e-mail e
  senha. Criar senha para conta só Google não é critério da #170 e fica fora (registrado em
  "Decisões tomadas por conta própria" no PR).
- **E-mail só muda depois da confirmação:** o app nunca troca o e-mail localmente. O Supabase envia
  o link para o novo endereço (e, com *secure email change*, também para o atual). A tela de
  sucesso diz que o link foi enviado e que o e-mail só muda depois da confirmação. A sessão
  continua válida com o e-mail atual até a confirmação.
- **Senha nunca fica guardada:** os campos de senha novas telas vivem só em `remember` local do
  composable (nunca `rememberSaveable`, `UiState`, `SavedStateHandle` ou log) e são limpos depois
  do sucesso. Nos logs e em `RemoteException` nunca vai e-mail ou senha. O ViewModel recebe a
  senha como parâmetro da ação e não a guarda em estado.
- **Exclusão na ordem:** reautenticar → listar e apagar os objetos do dono em `avatars/<uid>/` →
  chamar a RPC `delete_account()` → `clearLocalData()` → `signOut()`. Falha antes da RPC aborta
  sem apagar a conta e mantém a sessão. Depois que a RPC deu certo, a limpeza local e o
  `signOut()` rodam em `NonCancellable`; se a limpeza local falhar, a sessão ainda é encerrada
  (volta ao modo visitante) e o resultado é `SERVER_DELETED_LOCAL_FAILED`, mostrado como falha
  parcial — nunca como sucesso.
- **Reautenticação Google na exclusão:** conta só Google não tem senha. O seletor de contas Google
  é aberto de novo; o ID token é validado no Supabase (`signInWith(IDToken)`) e o usuário retornado
  precisa ser o mesmo `userId` da sessão. Se for outra conta, a sessão anterior é restaurada
  (`importSession`) e nada é excluído (`GOOGLE_WRONG_ACCOUNT`). Conta só Google sem confirmação
  válida não é excluída.
- **Objetos do Storage:** o app só grava em `avatars/<uid>/<uuid>.jpg`. Antes da RPC, o cliente
  lista `avatars` na pasta `<uid>` (paginado) e apaga todos os arquivos encontrados, inclusive
  sobras de trocas antigas de foto. Assim a exclusão não deixa objeto órfão mesmo quando a RPC
  apaga o usuário.
- **RPC `delete_account()` no Postgres:** função `security definer` com
  `set search_path = ''` que usa `auth.uid()` e apaga explicitamente `expenses`, `categories`,
  `profiles` e `auth.users` (a FK `expenses_owner_id_category_id_fkey` é `on delete restrict`).
  `execute` só para `authenticated`; `anon` não executa. Sem Edge Function nem `service_role` no
  app.
- **Migração:** a migration da RPC não é aplicada automaticamente pelo agente. A pessoa precisa
  aplicar no projeto de avaliação; sem ela, excluir conta falha com mensagem em português e nada
  é apagado no aparelho.

## 4. Tarefas

Uma issue por tarefa, nesta ordem. Ao fim de cada uma, rode a verificação dela antes de seguir.

### M4.23 — Alterar e-mail e senha

- **O que:** criar a tela "Gerenciar conta" com atalhos para alterar e-mail e senha, e os dois
  fluxos com reautenticação, validação, erros, cancelamento e sessão preservada.
- **Arquivos:**
  - criar `domain/model/ReauthenticationProof.kt`, `domain/repository/AccountRepository.kt`
    (a exclusão da M4.25 entra aqui), `domain/validation/AccountValidation.kt`;
  - alterar `domain/repository/AuthRepository.kt`, `data/repository/AuthRepositoryImpl.kt`,
    `domain/remote/RemoteAuthDataSource.kt`, `data/remote/SupabaseAuthDataSource.kt`,
    `domain/remote/RemoteException.kt`, `data/remote/SupabaseErrorMapper.kt`,
    `ui/common/RemoteErrorMessages.kt`;
  - criar `ui/screens/account/AccountSettingsScreen.kt` + `AccountSettingsViewModel.kt`,
    `ChangeEmailScreen.kt` + `ChangeEmailViewModel.kt`,
    `ChangePasswordScreen.kt` + `ChangePasswordViewModel.kt`;
  - alterar `ui/screens/profile/ProfileScreen.kt`, `ProfileViewModel.kt` (só o botão de entrada),
    `ui/navigation/Routes.kt`, `ui/navigation/NavGraph.kt`, `res/values/strings.xml`;
  - testes: `AccountValidationTest.kt`, `AuthRepositoryImplTest.kt`,
    `FakeRemoteAuthDataSource.kt`, `ChangeEmailViewModelTest.kt`,
    `ChangePasswordViewModelTest.kt`, `AccountSettingsViewModelTest.kt`.
- **Como:**
  1. `AccountValidation` (puro): valida o novo e-mail (`EMPTY`, `INVALID`, `SAME_AS_CURRENT`) e a
     nova senha reaproveitando `EmailValidator` e `PasswordPolicy`; nova senha igual à atual é
     `SAME_PASSWORD`.
  2. `RemoteAuthDataSource` ganha:
     ```kotlin
     suspend fun updateEmail(newEmail: String)
     suspend fun updatePassword(newPassword: String, currentPassword: String)
     suspend fun reauthenticateWithGoogle(idToken: String, rawNonce: String)
     ```
     `SupabaseAuthDataSource.updateEmail` chama `auth.updateUser { email = newEmail }` (o servidor
     envia a confirmação; não chamar `retrieveUser` para fingir mudança).
     `updatePassword` chama `auth.updateUser { password = newPassword; currentPassword = current }`.
  3. `AuthRepository` ganha `changeEmail(newEmail, currentPassword)` e
     `changePassword(currentPassword, newPassword)`. Ambos exigem sessão autenticada com
     `AuthProvider.EMAIL` (senão `RemoteError.EMAIL_PROVIDER_REQUIRED`), reafirmam a senha atual
     com `remote.signInWithEmail`, validam os dados no repositório com `require(...)` em português
     e chamam a operação remota. `changePassword` recusa nova igual à atual com
     `RemoteError.SAME_PASSWORD`, antes do servidor.
  4. `RemoteError` ganha `SAME_PASSWORD`, `EMAIL_PROVIDER_REQUIRED` e (M4.25)
     `GOOGLE_WRONG_ACCOUNT`; `SupabaseErrorMapper` mapeia `AuthErrorCode.SamePassword` e
     `ReauthenticationNeeded`/`ReauthenticationNotValid` (para `INVALID_CREDENTIALS`).
     `RemoteErrorMessages` traduz os novos erros.
  5. `AccountSettingsScreen`: título "Gerenciar conta", e-mail atual, cartão de e-mail com
     "Alterar e-mail" (ou explicação para conta só Google) e cartão de senha com "Alterar senha"
     (ou explicação). O cartão destrutivo "Excluir conta" e a `DeleteAccountRoute` entram na
     M4.25, para esta etapa compilar e testar sozinha.
     Se a sessão deixar de ser `Authenticated`, volta para a Home/Perfil.
     O Perfil logado ganha o botão "Gerenciar conta" que navega para `AccountSettingsRoute`.
  6. `ChangeEmailScreen`: campo "Novo e-mail" e "Senha atual" (mostrar/ocultar, `remember`),
     validação do novo e-mail no blur/envio, botão desabilitado enquanto inválido ou enviando.
     Enviar limpa o campo de senha e chama `viewModel.changeEmail(currentPassword)`.
     Sucesso substitui o formulário por painel "Confirme o novo e-mail" com o endereço novo,
     aviso de que o e-mail só muda depois do clique no link e botão "Voltar".
     Erros do servidor (senha errada, e-mail em uso, limite, rede) aparecem em português; voltar
     cancela sem chamar o servidor.
  7. `ChangePasswordScreen`: "Senha atual" e "Nova senha", checklist e medidor de força de
     `PasswordPolicy`, erros de campo como no cadastro. Nova senha inválida ou igual à atual não
     envia. Enviar limpa os campos só depois do sucesso; sucesso mostra "Senha alterada" e
     "Voltar". A sessão continua autenticada.
- **Critérios de aceitação:**
  - [ ] Alterar e-mail pede reautenticação e confirma no novo endereço.
  - [ ] Alterar senha pede a senha atual e valida a nova política.
  - [ ] Erros e cancelamento são tratados.
  - [ ] A sessão continua válida após a mudança.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `AccountValidationTest` | novo e-mail vazio, inválido, igual ao atual (maiúsculas/espaços), válido | `EMPTY`, `INVALID`, `SAME_AS_CURRENT`, `null` |
  | `AccountValidationTest` | nova senha fraca, longa demais, igual à atual, válida | erro de política, `SAME_PASSWORD`, `null` |
  | `AuthRepositoryImplTest` | `changeEmail` com senha errada | `INVALID_CREDENTIALS`; 0 pedidos de update |
  | `AuthRepositoryImplTest` | `changeEmail` válido | e-mail normalizado vai ao servidor; conta pede confirmação; sessão continua `Authenticated` com o e-mail atual |
  | `AuthRepositoryImplTest` | `changeEmail` em conta só Google | `EMAIL_PROVIDER_REQUIRED`; 0 chamadas remotas |
  | `AuthRepositoryImplTest` | `changePassword` com senha atual errada | `INVALID_CREDENTIALS`; senha antiga continua valendo |
  | `AuthRepositoryImplTest` | `changePassword` com nova fraca ou igual à atual | recusa no repositório; 0 chamadas ao update |
  | `AuthRepositoryImplTest` | `changePassword` válido | senha muda; entrar com a nova funciona; sessão continua `Authenticated` |
  | `ChangeEmailViewModelTest` | e-mail inválido, igual ao atual, envio válido, erro de rede, nova tentativa após erro | erros de campo/`errorRes` em recursos; sucesso mostra o novo endereço; sessão intacta |
  | `ChangeEmailViewModelTest` | toque duplo durante envio com latência | 1 chamada ao servidor |
  | `ChangePasswordViewModelTest` | nova senha não cumpre política ou igual à atual | não envia; `errorRes`/checklist corretos |
  | `ChangePasswordViewModelTest` | senha atual errada, rede, sucesso | `profile_error_credentials`, `profile_error_network`, estado de sucesso; sessão intacta |
  | `AccountSettingsViewModelTest` | sessão autenticada / visitante | mostra e-mail e ações; visitante não vê ações |
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador: Perfil → Gerenciar conta mostra os cartões; alterar senha
  com senha atual errada mostra erro; cancelar/voltar não muda nada; trocar e-mail envia o link
  (a caixa de entrada e o projeto Supabase de avaliação são da pessoa). A confirmação real do
  e-mail só fecha com SMTP/confirm mail configurado (seção 8).
- **Não fazer:** excluir conta (M4.25), recuperar senha (M4.32), criar senha para conta só Google,
  guardar senha em `UiState`/`rememberSaveable`, pular a confirmação de e-mail com
  `retrieveUser`/update local, trocar o diálogo de saída.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.24 — Sair da conta com aviso sobre dados locais (conferir e fechar)

- **O que:** conferir que o fluxo de saída já existente atende à #171, cobrir lacunas se houver e
  documentar no roteiro de avaliação.
- **Arquivos:** conferir `ui/screens/profile/ProfileScreen.kt`, `ProfileViewModel.kt`,
  `ProfileViewModelTest.kt`; alterar só se a conferência achar lacuna; alterar
  `docs/AVALIACAO.md`.
- **Como:**
  1. Conferir por teste e no emulador: o aviso explica manter ou apagar; cancelar em qualquer
     etapa não chama o ViewModel nem apaga nada; "Sair e manter" volta ao modo visitante com os
     dados; "Sair e apagar" só apaga após a segunda confirmação; a saída não usa o diálogo de
     exclusão de conta; erro deixa a sessão aberta.
  2. Não refazer o diálogo nem mover "Sair" para outra tela sem necessidade.
- **Critérios de aceitação:**
  - [ ] O aviso explica que os dados locais podem ser mantidos ou apagados.
  - [ ] Confirmar encerra a sessão e volta ao modo visitante.
  - [ ] Cancelar mantém a sessão.
  - [ ] Nenhum dado é apagado sem escolha explícita.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `ProfileViewModelTest` (existente) | `signOut(keepData = true)` | `Guest`, dados mantidos |
  | `ProfileViewModelTest` (existente) | `signOut(keepData = false)` | `Guest`, dados apagados |
  | `ProfileViewModelTest` (existente) | sem chamar `signOut` | sessão e dados intactos |
  | Emulador | Sair → Cancelar / Sair e apagar → Cancelar | nada muda |
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
  `./gradlew ktlintCheck`. No emulador, repetir o roteiro de saída (manter, apagar e cancelar).
- **Não fazer:** reimplementar o fluxo de saída, apagar dados antes da escolha, reutilizar o
  diálogo de exclusão de conta, mudar `SessionManager`.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.25 — Excluir a conta e os dados

- **O que:** excluir a conta com confirmação explícita e reautenticação, apagando Storage, dados
  no servidor e no aparelho, encerrando a sessão e voltando ao modo visitante; falhas parciais
  são reportadas.
- **Arquivos:**
  - criar `supabase/migrations/20261214130000_delete_account.sql` e
    `supabase/tests/delete_account_test.sql`;
  - alterar `domain/model/ReauthenticationProof.kt` (se ainda não estiver completo),
    `domain/remote/RemoteDataSource.kt`, `data/remote/SupabasePostgrestDataSource.kt`,
    `domain/remote/RemoteStorageDataSource.kt`, `data/remote/SupabaseStorageDataSource.kt`;
  - criar `data/repository/AccountRepositoryImpl.kt` (implementa `AccountRepository` da M4.23),
    ligar em `di/DatabaseModule.kt`;
  - criar `ui/screens/account/DeleteAccountViewModel.kt` + `DeleteAccountScreen.kt`; alterar
    `ui/navigation/Routes.kt`, `NavGraph.kt`, `strings.xml`;
  - testes: `AccountRepositoryImplTest.kt`, `DeleteAccountViewModelTest.kt`,
    `FakeRemoteDataSource.kt`, `FakeRemoteStorageDataSource.kt`, `FakeRemoteAuthDataSource.kt`,
    `FakeRemoteDataSourcesTest.kt`.
- **Como:**
  1. Migration `delete_account()`:
     ```sql
     create or replace function public.delete_account()
     returns void
     language plpgsql
     security definer
     set search_path = ''
     as $$
     declare
       uid uuid := auth.uid();
     begin
       if uid is null then
         raise exception 'not_authenticated' using errcode = '28000';
       end if;
       delete from public.expenses where owner_id = uid;
       delete from public.categories where owner_id = uid;
       delete from public.profiles where id = uid;
       delete from auth.users where id = uid;
     end;
     $$;
     revoke all on function public.delete_account() from public, anon;
     grant execute on function public.delete_account() to authenticated;
     ```
     O teste pgtap cria dois usuários, dados dos dois, chama a RPC como A e confere que só A e
     os dados de A sumiram, que B ficou intacto e que `anon` não executa.
  2. `RemoteDataSource.deleteAccount()` chama `client.postgrest.rpc("delete_account")`.
     `RemoteStorageDataSource.listPaths(bucket, folder)` lista os arquivos da pasta em páginas
     (`limit`/`offset`, pulando itens que são subpasta) e devolve os caminhos completos
     `"<folder>/<nome>"`. `SupabaseStorageDataSource` demonstra a chamada paginada.
  3. `RemoteAuthDataSource.reauthenticateWithGoogle(idToken, rawNonce)`: guarda a sessão atual,
     entra com `signInWith(IDToken)` (Google + nonce), compara o `userId`; se for a mesma conta,
     segue; se for outra, restaura com `importSession(previousSession, autoRefresh = true)` e
     lança `RemoteException(GOOGLE_WRONG_ACCOUNT)`; se restaurar falhar, `clearSession()` e
     `SESSION_EXPIRED`. O fake simula o mesmo sem trocar a sessão.
  4. `AccountRepository.deleteAccount(proof): DeleteAccountResult` (`DELETED` ou
     `SERVER_DELETED_LOCAL_FAILED`):
     - sessão `Authenticated`, senão `NOT_AUTHENTICATED`;
     - `Password` exige `EMAIL` e reafirma com `signInWithEmail`; `Google` exige `GOOGLE` e chama
       `reauthenticateWithGoogle`;
     - confere que a sessão continua no mesmo `userId`;
     - `listPaths(ProfilePhoto.BUCKET, userId)` e, se houver caminhos, `delete`;
     - `remoteData.deleteAccount()`;
     - em `NonCancellable`, `syncRepository.clearLocalData()` e `sessionManager.signOut()`,
       capturando falhas para devolver `SERVER_DELETED_LOCAL_FAILED` sem esconder que a conta já
       sumiu no servidor.
  5. `DeleteAccountScreen`: explica o que será apagado (conta, despesas e categorias na nuvem,
     perfil e foto no Storage, dados e fotos neste aparelho) e que não pode ser desfeito.
     A `AccountSettingsScreen` ganha o cartão destrutivo "Excluir conta", que abre
     `DeleteAccountRoute`.
     Exige marcar "Entendo que a exclusão é permanente e não pode ser desfeita." e reautenticar:
     senha atual (contas com e-mail) ou aviso de que o seletor Google será aberto (contas só
     Google). O botão "Excluir conta" abre diálogo final "Excluir conta permanentemente?" com
     "Excluir definitivamente" e "Cancelar"; cancelar não chama o ViewModel. O campo de senha é
     limpo ao confirmar. Confirmar no diálogo chama o ViewModel (para Google, depois de
     `prepareGoogleSignIn(context)`). Cancelar o seletor Google não mostra erro.
     Resultado:
     - `DELETED`: painel "Conta excluída" com texto de que conta e dados na nuvem e no aparelho
       foram apagados e está no modo visitante; botão "Continuar" volta para a Home/Perfil.
     - `SERVER_DELETED_LOCAL_FAILED`: painel de aviso dizendo que a conta e os dados na nuvem
       foram apagados, mas os dados deste aparelho não foram todos apagados (orienta limpar os
       dados do app nas configurações do Android ou reinstalar); botão "Continuar" volta ao app.
     - Erro antes da RPC (senha errada, Storage, rede, RPC ausente): mensagem em português, nada
       apagado no aparelho, sessão continua aberta.
  6. `ui/state`: resultado e erro em `UiState`; nunca senha, token ou ID token em estado/log.
- **Critérios de aceitação:**
  - [ ] A exclusão exige confirmação explícita e reautenticação.
  - [ ] Dados no servidor e no aparelho são apagados.
  - [ ] A sessão é encerrada e o app volta ao modo visitante.
  - [ ] Falhas parciais são reportadas sem fingir sucesso.
- **Casos de teste:**

  | Teste | Entrada | Saída |
  |---|---|---|
  | `AccountRepositoryImplTest` | exclusão com senha errada | `INVALID_CREDENTIALS`; Storage, RPC, dados locais e sessão intactos |
  | `AccountRepositoryImplTest` | exclusão com senha certa e objetos em `avatars/u1/` | objetos apagados antes da RPC; RPC 1x; `clearLocalData` 1x; `signOut` 1x; resultado `DELETED`; sessão `Guest` |
  | `AccountRepositoryImplTest` | conta com dois avatares (um antigo sobrando) | todos os objetos de `u1` apagados; objetos de outro usuário intactos |
  | `AccountRepositoryImplTest` | falha ao listar ou apagar no Storage | erro; RPC 0x; dados locais intactos; sessão `Authenticated` |
  | `AccountRepositoryImplTest` | falha na RPC (ex.: rede/função ausente) | erro; dados locais intactos; sessão `Authenticated` |
  | `AccountRepositoryImplTest` | RPC ok e `clearLocalData` falha | `SERVER_DELETED_LOCAL_FAILED`; `signOut` ainda chamado; sessão `Guest` |
  | `AccountRepositoryImplTest` | conta só Google com token da conta certa | reautenticação aceita e exclusão concluída |
  | `AccountRepositoryImplTest` | conta só Google com token de outra conta | `GOOGLE_WRONG_ACCOUNT`; sessão continua na conta original; nada apagado |
  | `AccountRepositoryImplTest` | `Password` em conta só Google ou `Google` em conta só e-mail | recusa antes de qualquer chamada remota |
  | `DeleteAccountViewModelTest` | confirmação com senha errada / erro de rede / sucesso / falha parcial | `errorRes` ou painel final correspondente; `isSubmitting` volta a `false` |
  | `DeleteAccountViewModelTest` | seletor Google cancelado | sem erro, nada apagado, `isSubmitting = false` |
  | `DeleteAccountViewModelTest` | toque duplo durante exclusão | 1 chamada ao repositório |
  | `FakeRemoteDataSourcesTest` | `storage.listPaths` com pasta e outro dono; `deleteAccount` | só caminhos do prefixo; dados do dono removidos |
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug`,
  `./gradlew ktlintCheck` e, se o ambiente tiver Supabase local/pgtap, o teste SQL. No emulador,
  com uma conta descartável: excluir com senha errada mostra erro e não apaga; cancelar diálogo
  mantém tudo; excluir com senha certa volta ao modo visitante, Home sem despesas da conta e,
  no Supabase de avaliação, usuário e linhas removidos. Se a migration não estiver aplicada, a
  exclusão falha com erro em português e a sessão continua (registrar como pendência externa).
- **Não fazer:** Edge Function, `service_role` no app, exclusão sem reautenticação, apagar dados
  locais antes de a conta ser excluída no servidor, apagar dados de outro usuário no Storage,
  apagar dados locais em Configurações do app (M7.8), reutilizar o diálogo de saída.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

## 5. Fora do escopo

- Recuperar/redefinir senha por e-mail: `feat/contas/recuperar-senha` (M4.32).
- Criar senha para conta só Google (não é critério da #170).
- Exclusão de dados locais nas configurações do app: M7.8.
- Sincronização automática e lixeira de despesas: `feat/contas/sincronizacao` e
  `feat/contas/lixeira-despesas`.
- Migrar dados do visitante para a conta: `feat/contas/migrar-dados-visitante` (M4.31).
- Exclusão de conta por fora do app (painel/portal web): a exigência da Google Play é o fluxo
  dentro do app.

## 6. Pegadinhas

- SDK `supabase-kt` 3.9.0: `updateUser` é `auth.updateUser { email = ...; password = ...; currentPassword = ... }`.
  `currentPassword` só é exigido pelo servidor quando `GOTRUE_SECURITY_UPDATE_PASSWORD_REQUIRE_CURRENT_PASSWORD`
  está ligado; por isso o app sempre reautentica antes com `signInWithEmail`.
- Trocar e-mail com confirmação ligada **não** altera a sessão na hora; não atualize o e-mail
  localmente nem force `retrieveUser` esperando mudança. O texto não pode prometer mudança
  imediata.
- `AuthErrorCode.SamePassword` chega como `same_password`, não como falha genérica. Erros de
  `AuthRestException` sem mapeamento caem em `UNKNOWN`; confira os códigos novos.
- `delete_account()` precisa apagar `expenses` antes de `categories` por causa da FK
  `on delete restrict`; e `auth.users` por último. `security definer` sem `search_path` fixo é
  falha de segurança; use `set search_path = ''` e nomes qualificados.
- `storage.from(bucket).list(path, filter)` devolve `FileObject`; subpastas têm `id` nulo. Pagine
  com `limit`/`offset` até a página vir vazia/menor que o limite. O caminho para `delete` é
  completo (`<uid>/<arquivo>`), não só o nome.
- Falha no Storage **antes** da RPC não pode apagar nada local; falha local **depois** da RPC
  precisa encerrar a sessão mesmo assim, sob `NonCancellable`, e devolver resultado parcial.
- O `sessionStatus` do SDK pode emitir `NotAuthenticated` brevemente durante `signInWith` do
  Google; não use a sessão para navegar automaticamente no meio da exclusão.
- `remember` de senha é por tela; não use `rememberSaveable` (grava em disco) nem coloque senha
  em `UiState`/data class com `toString`.
- Nonce cru x hash do nonce: no `signInWith(IDToken)` vai o nonce cru, como no login.
- `auth.importSession(previous, autoRefresh = true)` restaura a sessão se o Google escolhido for
  outra conta; se falhar, limpe a sessão em vez de deixar a conta errada logada.
- Windows/Git Bash: `java` pode não estar no PATH; exporte `JAVA_HOME` antes do Gradle. Evite
  `grep`/`tail`/`jar` (não estão no PATH) e use ferramentas/`Select-String`.
- `ktlint` reformata raw strings; confira o diff depois de `ktlintFormat`.

## 7. Commits sugeridos

```text
docs(spec): especificar gerenciamento de conta                         refs #170 #171 #172
feat(auth): alterar e-mail e senha com reautenticação                  refs #170
feat(account): telas de gerenciar conta, alterar e-mail e senha        refs #170
docs(avaliacao): conferir saída da conta e dados locais                refs #171
feat(account): excluir conta, Storage e dados locais                   refs #172
docs(avaliacao): adicionar casos de gerenciamento e exclusão de conta  refs #170 #171 #172
```

## 8. Para a pessoa revisar

- **Migração e configuração no Supabase de avaliação (fora do Git):**
  - Aplicar `supabase/migrations/20261214130000_delete_account.sql` no projeto de avaliação
    (`supabase db push` ou SQL editor). Sem ela, excluir conta mostra erro em português e mantém
    a sessão; não finge sucesso.
  - Confirmar **Confirm email** ligado (ou SMTP próprio) e o comportamento de troca de e-mail do
    projeto (*Secure email change*/*double confirm changes*): o link chega ao novo endereço e,
    se ligado, também ao atual. Sem SMTP/recebimento, a tela de sucesso aparece mas o e-mail não
    muda — teste com uma caixa descartável.
  - Verificar que o bucket `avatars` e suas policies (`20261214120000_avatars_bucket.sql`) estão
    aplicados; sem eles, a limpeza do Storage falha e a exclusão é abortada (seguro, mas
    bloqueia).
- **Na tela:** Perfil → Gerenciar conta. Trocar senha com senha atual errada não muda nada; com
  senha certa a sessão continua e a próxima entrada usa a nova. Trocar e-mail envia o link; antes
  de confirmar, a conta e a sessão seguem com o e-mail antigo. Conta só Google mostra explicação
  no lugar de alterar e-mail/senha e consegue excluir a conta confirmando com o Google.
- **Exclusão:** usar conta descartável. Senha errada e cancelar diálogo não apagam nada; sucesso
  volta ao modo visitante; conferir no painel do Supabase que `auth.users`, `profiles`,
  `categories`, `expenses` e os objetos em `avatars/<uid>/` sumiram. Testar offline no meio para
  ver a mensagem e a sessão preservada. A falha parcial (`SERVER_DELETED_LOCAL_FAILED`) é difícil
  de reproduzir manualmente; os testes unitários cobrem.
- **Teste SQL:** `supabase/tests/delete_account_test.sql` precisa rodar com pgtap no ambiente
  local/CI de banco, se existir; se não houver Supabase local nesta máquina, registrar como
  pendência e validar a migration no projeto de avaliação.
- **Documentação:** `docs/AVALIACAO.md` deve trocar o texto que diz que alterar senha ainda não
  está disponível (AV-66) e listar os casos novos de gerenciar/excluir conta.
