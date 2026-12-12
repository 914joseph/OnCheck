# Spec — `feat/contas/cliente-supabase`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho M |
| Depende de | `feat/contas/schema-remoto` (já na `main`) |
| Épico | Contas e sincronização |
| Issues | M4.7 (#154), M4.8 (#155), M4.9 (#156) |
| Adequado para | ZCode com a pessoa no loop. A sessão guarda credenciais e a verificação final (entrar, reiniciar, sair) é no emulador. |

## 1. Resultado esperado

O app deixa de falar com o SDK Kotlin do Supabase fora de `data/remote`: auth, dados e storage
passam por interfaces próprias do `domain`, a sessão fica cifrada no aparelho e é exposta por um
`SessionManager`, e os testes de unidade usam fakes dessas interfaces, sem rede.

## 2. Contexto

A seção 2.2 do roadmap e o ADR 0001 fixaram que o app não conversa com o SDK da comunidade
diretamente, para que uma mudança de pacote ou de biblioteca não se espalhe pela UI. O corte
rápido do core (`PLANO-CORE-FINAL.md`, §4) entregou login e sync usando o `SupabaseClient`
direto em `data/repository`, no `SupabaseModule` e até no `ProfileViewModel` (que importa
`AuthRestException`). Este branch paga essa dívida sem mudar o comportamento visível.

**Leia antes de começar** (nesta ordem):

1. `docs/adr/0001-backend-supabase.md`: versões do SDK, o cuidado com `@SerialName` e o que o
   spike provou sobre a sessão.
2. `app/src/main/java/com/oncheck/app/data/repository/SupabaseAuthRepository.kt`,
   `SupabaseSyncRepository.kt`, `di/SupabaseModule.kt` e
   `ui/screens/profile/ProfileViewModel.kt`: os quatro pontos que hoje tocam o SDK.
3. `app/src/main/java/com/oncheck/app/data/remote/RemoteSyncModels.kt` e
   `data/sync/ExpenseSyncMapping.kt`: o formato de fio das tabelas.
4. `docs/specs/M4/feat-contas-schema-remoto.md`: colunas, RLS e o formato de pasta `<uid>/`.
5. `app/src/main/java/com/oncheck/app/domain/repository/ReceiptAnalyzer.kt` e
   `data/remote/GeminiReceiptAnalyzer.kt`: o padrão "interface no domain, implementação em
   `data/remote`, Hilt liga os dois".

**Estado atual:** `SupabaseModule` cria o `SupabaseClient` com `Auth` e `Postgrest` e usa o
armazenamento padrão do SDK para a sessão. Na Android, esse padrão é o `SettingsSessionManager`,
que grava o JSON da sessão (com `access_token` e `refresh_token`) em `SharedPreferences` comum:
texto puro. O módulo `storage-kt` não está declarado. `AuthRepository` e `SyncRepository` já
existem como interfaces, mas as implementações usam o SDK; o `ProfileViewModel` traduz
`AuthRestException` direto.

## 3. Decisões já tomadas

Não redecida estas escolhas.

- **Pacote novo `domain/remote`** para as interfaces remotas, o modelo de erro e os DTOs de fio
  (movidos de `data/remote/RemoteSyncModels.kt`). Eles só dependem de `kotlinx.serialization`,
  nunca do SDK. A tabela do `AGENTS.md` ganha a linha correspondente.
- **Três interfaces**, uma por capacidade, para que um fake de cada uma seja pequeno:
  `RemoteAuthDataSource`, `RemoteDataSource` (tabelas PostgREST, tipada para categorias e
  despesas) e `RemoteStorageDataSource`. A `RemoteDataSource` é tipada, não genérica: o próximo
  branch que precisar de outra tabela acrescenta uma operação.
- **Erros:** toda falha remota vira `RemoteException(error: RemoteError)`, com mensagem em
  português fixa por tipo. A mensagem **nunca** repete o texto do SDK e a exceção **não carrega a
  causa**: o texto original pode trazer URL, cabeçalho ou token. A UI continua traduzindo
  `RemoteError` para `strings.xml`.
- **Sessão:** `Session` (`Loading`, `Guest`, `Authenticated(userId, email)`) substitui
  `AuthSessionState` (`Loading`, `SignedOut`, `SignedIn`). `Guest` é o "visitante": o app é
  utilizável sem conta. A tela "Bem-vindo" e a rota inicial são da M4.10.
- **Armazenamento da sessão:** o SDK usa `SharedPreferences` comum por padrão e isso viola o
  critério da M4.8. A sessão passa a ser gravada por um `SessionManager` do SDK próprio
  (`EncryptedSessionManager`): JSON da sessão cifrado com AES-256-GCM, chave no Android Keystore
  (não exportável), gravado em arquivo de preferências privado. Sem dependência nova
  (`javax.crypto` e `AndroidKeyStore` são da plataforma). Se a decifragem falhar (chave
  invalidada, dado corrompido), o dado é apagado e o usuário volta a visitante, nunca trava.
- **Logout:** `signOut` pede a revogação ao servidor, mas a sessão local é limpa **sempre**, mesmo
  offline. A revogação é de melhor esforço; o token do servidor expira sozinho.
- **Logs:** o cliente é criado com `defaultLogLevel = NONE`. O Ktor não instala `Logging`, então
  nenhuma requisição com `Authorization` é impressa.
- **Fakes só em `src/test`.** Nada de fake em `src/main`.
- **Storage:** declarar `storage-kt` (mesmo BOM `3.9.0`) e instalar o plugin. O bucket e as
  policies continuam fora do escopo (M4.21/M6.18); a interface só prepara o caminho `<uid>/...`.
- **Nomes:** `SupabaseAuthRepository` vira `AuthRepositoryImpl` e `SupabaseSyncRepository` vira
  `SyncRepositoryImpl` (padrão do `ExpenseRepositoryImpl`): já não dependem do Supabase.

## 4. Tarefas

Uma issue por tarefa, nesta ordem. Ao fim de cada uma, rode a verificação dela antes de seguir.

### M4.7 — Isolar o SDK Kotlin atrás de interfaces

- **O que:** criar as interfaces remotas, as implementações com o SDK em `data/remote`, o
  mapeamento de erros e o módulo Hilt, e tirar todo `import io.github.jan.supabase` de fora de
  `data/remote`.
- **Arquivos:**
  - criar em `domain/remote/`: `RemoteAuthDataSource.kt`, `RemoteDataSource.kt`,
    `RemoteStorageDataSource.kt`, `RemoteException.kt`; mover `RemoteSyncModels.kt` de
    `data/remote` para cá;
  - criar em `data/remote/`: `SupabaseConfig.kt`, `SupabaseClientProvider.kt`,
    `SupabaseAuthDataSource.kt`, `SupabasePostgrestDataSource.kt`,
    `SupabaseStorageDataSource.kt`, `SupabaseErrorMapper.kt`;
  - criar `di/RemoteModule.kt`; apagar `di/SupabaseModule.kt`;
  - renomear `SupabaseAuthRepository` → `AuthRepositoryImpl` e `SupabaseSyncRepository` →
    `SyncRepositoryImpl`, usando só as interfaces; ajustar `di/DatabaseModule.kt`;
  - alterar `ui/screens/profile/ProfileViewModel.kt` para traduzir `RemoteError`;
  - alterar `app/build.gradle.kts` (`storage-kt`) e `AGENTS.md` (tabela de pacotes);
  - testes: `data/remote/SupabaseErrorMapperTest.kt`, `ArchitectureTest.kt`.
- **Como:**
  1. `RemoteError` é um `enum` com a mensagem em português:
     `INVALID_CREDENTIALS`, `EMAIL_ALREADY_USED`, `WEAK_PASSWORD`, `EMAIL_NOT_CONFIRMED`,
     `RATE_LIMITED`, `SIGNUP_DISABLED`, `SESSION_EXPIRED`, `NOT_AUTHENTICATED`,
     `PERMISSION_DENIED`, `NOT_FOUND`, `CONFLICT`, `NETWORK`, `SERVER_UNAVAILABLE`, `UNKNOWN`.
  2. Interfaces:

     ```kotlin
     interface RemoteAuthDataSource {
         val status: Flow<RemoteAuthStatus> // Initializing, NotAuthenticated, Authenticated(user)
         fun currentUser(): RemoteUser?
         suspend fun signInWithEmail(email: String, password: String)
         suspend fun signUpWithEmail(email: String, password: String)
         suspend fun refreshSession()
         suspend fun signOut()
     }

     interface RemoteDataSource {
         suspend fun fetchCategories(): List<RemoteCategory>
         suspend fun upsertCategories(rows: List<RemoteCategoryWrite>)
         suspend fun markCategoryDeleted(ownerId: String, id: String, deletedAt: String)
         suspend fun fetchExpenses(): List<RemoteExpense>
         suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>)
     }

     interface RemoteStorageDataSource {
         suspend fun upload(bucket: String, path: String, data: ByteArray, upsert: Boolean = false)
         suspend fun download(bucket: String, path: String): ByteArray
         suspend fun delete(bucket: String, paths: List<String>)
     }
     ```
  3. `SupabaseClientProvider` (`@Singleton`) cria o cliente uma vez, de forma preguiçosa, com
     `SupabaseConfig(url, publishableKey)` lido do `BuildConfig` pelo `RemoteModule`. Instala
     `Auth` (com o `EncryptedSessionManager` da M4.8), `Postgrest` e `Storage`, com
     `defaultLogLevel = LogLevel.NONE`. Nenhum outro arquivo cria `SupabaseClient`.
  4. Cada implementação envolve as chamadas do SDK num helper que relança
     `CancellationException` e converte o resto com `SupabaseErrorMapper`.
  5. Mapeamento (a tabela é a spec do teste):

     | Origem | `RemoteError` |
     |---|---|
     | Auth `InvalidCredentials` | `INVALID_CREDENTIALS` |
     | Auth `EmailExists`, `UserAlreadyExists` | `EMAIL_ALREADY_USED` |
     | Auth `WeakPassword` | `WEAK_PASSWORD` |
     | Auth `EmailNotConfirmed` | `EMAIL_NOT_CONFIRMED` |
     | Auth `OverRequestRateLimit`, `OverEmailSendRateLimit`, HTTP 429 | `RATE_LIMITED` |
     | Auth `SignupDisabled` | `SIGNUP_DISABLED` |
     | Auth `SessionNotFound`, `SessionExpired`, `BadJwt`, `NoAuthorization`, HTTP 401 | `SESSION_EXPIRED` |
     | Postgres `42501`, HTTP 403 | `PERMISSION_DENIED` |
     | HTTP 404 | `NOT_FOUND` |
     | Postgres `23505`, `23503`, HTTP 409 | `CONFLICT` |
     | `IOException` (inclui `HttpRequestException`), timeout do Ktor | `NETWORK` |
     | HTTP 5xx | `SERVER_UNAVAILABLE` |
     | `RemoteException` | ela mesma |
     | qualquer outra | `UNKNOWN` |

  6. `ProfileViewModel` deixa de importar o SDK: `Throwable.toMessageRes()` faz `when` em
     `RemoteError`; `IllegalStateException` (sync sem sessão) continua com a mensagem própria.
  7. `ArchitectureTest` (JUnit puro) percorre `app/src/main` e falha se algum `.kt` fora de
     `data/remote` contém `io.github.jan.supabase`, e se algum arquivo de `src/main` se chama
     `Fake*`.
  8. A `SyncRepositoryImpl` usa só `RemoteDataSource` e `SessionManager` (M4.8); até a M4.8 existir,
     use o `RemoteAuthDataSource.currentUser()`. A lógica de merge não muda.
- **Critérios de aceitação:**
  - [ ] O app não depende do SDK diretamente fora de `data/remote`.
  - [ ] As interfaces expõem as operações de auth, dados e storage.
  - [ ] Erros do SDK viram mensagens em português sem vazar token.
  - [ ] O módulo Hilt inicializa o cliente com a configuração de build.
- **Verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e `ktlintCheck`;
  `rg "io.github.jan.supabase" app/src/main` só acha arquivos em `data/remote`; no emulador,
  entrar e sincronizar continuam funcionando.
- **Não fazer:** sessão persistida e `SessionManager` (M4.8), fakes (M4.9), login Google, bucket
  e policies de Storage, mudar o merge ou o formato das tabelas.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.8 — Persistir a sessão e expor o SessionManager

- **O que:** gravar a sessão cifrada e expor `SessionManager` com `Flow<Session>`, refresh e
  logout.
- **Arquivos:**
  - criar `domain/model/Session.kt` (substitui `AuthSessionState.kt`, que é apagado);
  - criar `domain/repository/SessionManager.kt`;
  - criar em `data/remote/`: `SessionCipher.kt` (interface + `KeystoreSessionCipher`),
    `EncryptedSessionManager.kt`, `SessionManagerImpl.kt`;
  - alterar `SupabaseClientProvider`, `AuthRepositoryImpl`, `SyncRepositoryImpl`,
    `RemoteModule`, `ProfileViewModel` e `ProfileScreen` (troca de tipo);
  - testes: `EncryptedSessionManagerTest.kt` (o `SessionManagerImplTest.kt` precisa do fake de
    auth e entra na M4.9).
- **Como:**
  1. Interface:

     ```kotlin
     interface SessionManager {
         val session: Flow<Session>
         fun currentUserId(): String?
         suspend fun refresh()
         suspend fun signOut()
     }
     ```
  2. `SessionManagerImpl` (`@Singleton`) deriva `Session` de `RemoteAuthDataSource.status`:
     `Initializing` → `Loading`; `NotAuthenticated` → `Guest`; `Authenticated` →
     `Authenticated(userId, email)`. `refresh()` e `signOut()` delegam à fonte remota.
  3. `AuthRepository.session` e `currentUserId()` passam a delegar ao `SessionManager`; o
     repositório continua dono de `signIn`/`signUp`.
  4. `EncryptedSessionManager` implementa o `SessionManager` **do SDK** (`saveSession`,
     `loadSession`, `deleteSession`): serializa `UserSession` com `kotlinx.serialization`, cifra
     com `SessionCipher`, grava em Base64 no arquivo `oncheck_session` (modo privado, `commit()`
     para sobreviver a um `force-stop`). Falha de decifragem → apaga e devolve `null`.
  5. `KeystoreSessionCipher`: `AES/GCM/NoPadding`, chave de 256 bits gerada no `AndroidKeyStore`
     com alias `oncheck_session_key`, IV de 12 bytes aleatório antes do texto cifrado.
  6. Quem já tinha sessão do `SettingsSessionManager` (chave `session` nas preferências padrão do
     app) não é deslogado: no primeiro `loadSession`, a sessão antiga é migrada para o formato
     cifrado e a cópia em texto puro é apagada.
  7. Falha de refresh (`RefreshFailure`) é tratada como visitante enquanto o SDK tenta de novo;
     ao voltar a rede, o auto-refresh promove a `Authenticated`. Limitação registrada.
  8. `signOut` na fonte remota: tenta `auth.signOut()`, e **sempre** chama `auth.clearSession()`
     depois, mesmo se a revogação falhar.
- **Critérios de aceitação:**
  - [ ] A sessão sobrevive a reiniciar o app.
  - [ ] Tokens não aparecem em logs nem em texto puro fora do armazenamento seguro do SDK.
  - [ ] `SessionManager` expõe os estados autenticado, visitante e carregando.
  - [ ] Logout limpa a sessão.
- **Verificação:** testes unitários e `assembleDebug`. No emulador: entrar, `force-stop`,
  reabrir (continua logado), conferir com `run-as com.oncheck.app` que o arquivo
  `shared_prefs/oncheck_session.xml` não contém `access_token`, `refresh_token` nem o e-mail em
  texto puro, e sair (o arquivo some do conteúdo).
- **Não fazer:** `SharedPreferences` comum para o token, `MemorySessionManager`, modo visitante
  formal e tela "Bem-vindo" (M4.10), `androidx.security:security-crypto` (descontinuada).
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` e só continue se passar.

### M4.9 — Criar fakes das interfaces remotas

- **O que:** criar fakes em memória das três interfaces e usá-los nos testes de repositório e de
  ViewModel, cobrindo sucesso, erro e offline.
- **Arquivos:** criar em `app/src/test/java/com/oncheck/app/testing/`: `FakeRemote.kt` (base com
  `offline` e `failNextWith`), `FakeRemoteAuthDataSource.kt`, `FakeRemoteDataSource.kt`,
  `FakeRemoteStorageDataSource.kt`; testes `testing/FakeRemoteDataSourcesTest.kt`,
  `data/remote/SessionManagerImplTest.kt`, `data/repository/AuthRepositoryImplTest.kt`,
  `data/repository/SyncRepositoryImplTest.kt` e `ui/screens/profile/ProfileViewModelTest.kt`.
- **Como:**
  1. A base `FakeRemote` guarda `offline: Boolean` (toda chamada lança
     `RemoteException(NETWORK)`) e `failNextWith(error)` (só a próxima chamada falha) e registra o
     número de chamadas.
  2. `FakeRemoteAuthDataSource`: usuários em memória; `signIn` com senha errada →
     `INVALID_CREDENTIALS`; `signUp` repetido → `EMAIL_ALREADY_USED`; opção
     `requireEmailConfirmation`; `status` é um `MutableStateFlow`; `signOut` limpa.
  3. `FakeRemoteDataSource` e `FakeRemoteStorageDataSource`: armazenam as linhas e os bytes;
     `upload` sem `upsert` sobre objeto existente → `CONFLICT`; `download` de ausente →
     `NOT_FOUND`.
  4. Os testes de `SyncRepositoryImpl` usam Room em memória (Robolectric) e os fakes: push e pull
     com sucesso, sem sessão, offline (as despesas locais continuam `PENDING`) e erro do
     servidor.
  5. O `ProfileViewModelTest` usa `AuthRepositoryImpl` sobre o fake e um `SyncRepository` falso:
     entrar, senha errada, e-mail repetido, offline e sair.
- **Critérios de aceitação:**
  - [ ] Fakes implementam as mesmas interfaces e cobrem sucesso, erro e offline.
  - [ ] Testes de ViewModel/repositório usam fakes, sem rede.
  - [ ] Nenhum fake é incluído no APK de release.
- **Verificação:** `./gradlew :app:testDebugUnitTest`; `rg -l "Fake" app/src/main` sem resultado
  (o `ArchitectureTest` já cobre).
- **Não fazer:** fake em `src/main`, testes de UI (M8.3), mockar o `SupabaseClient`.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e
  `ktlintCheck`.

## 5. Fora do escopo

- Tela "Bem-vindo", rota inicial por sessão e selo "Modo visitante": `feat/contas/modo-visitante`
  (M4.10 a M4.12).
- Login com Google (`signInWith(IDToken)`): `feat/contas/login-google` (M4.18).
- Validadores de e-mail e senha: `feat/contas/cadastro-email-senha` (M4.13, M4.14, M4.17).
- Bucket de fotos, policies de Storage e upload real: M4.21 e M6.18.
- Mudança do motor de sync, `expense_items` e sync automático: `feat/contas/sincronizacao`
  (M4.26 em diante).

## 6. Pegadinhas

- O SDK é da comunidade: confira os nomes na versão `3.9.0` (`io.github.jan.supabase.*`). Não
  copie exemplos de versões antigas.
- `AuthRestException`, `PostgrestRestException` e `StorageRestException` são `RestException`;
  trate a mais específica primeiro. `HttpRequestException` é `IOException`.
- `CancellationException` não é erro: relance antes de converter. `TimeoutCancellationException`
  também é uma `CancellationException`.
- `SharedPreferences` na Robolectric funciona; o `AndroidKeyStore` não. Os testes usam um
  `SessionCipher` falso; a cifra real só se prova no emulador.
- Não inclua `e.message` do SDK na `RemoteException`: pode conter URL ou cabeçalho.
- `allowBackup` já é `false`; mesmo assim, uma chave do Keystore não é restaurada em outro
  aparelho, por isso a decifragem falha de forma graciosa.
- Mover `RemoteSyncModels.kt` muda o pacote: ajuste os imports de `ExpenseSyncMapping` e do teste.
- O `ktlint` reformata raw strings; confira o diff depois do `ktlintFormat`.

## 7. Commits sugeridos

```text
docs(spec): especificar cliente Supabase atras de interfaces   refs #154 #155 #156
refactor(contas): isolar o SDK Supabase atras de interfaces    refs #154
feat(contas): persistir a sessao cifrada e expor o SessionManager   refs #155
test(contas): criar fakes das interfaces remotas               refs #156
```

## 8. Para a pessoa revisar

- Ler `domain/remote/*.kt`: são o contrato que os próximos branches (login Google, perfil, sync)
  vão usar.
- Conferir que `SupabaseErrorMapper` não repassa texto do SDK.
- No emulador: entrar, reiniciar, sair; confirmar que o arquivo de sessão não tem token legível.
- A mudança de `AuthSessionState` para `Session` renomeia `SignedOut` para `Guest`.
