# Spike — Contas com Supabase (SDK Kotlin)

- **Data:** 2026-12-09
- **Branch:** `spike/contas-prova-de-conceito`
- **Issues:** M4.1 (#148), M4.2 (#149)
- **Ambiente:** emulador `Medium_Phone_API_37.0` (Android 17, API 37, `x86_64`, 6 GB de RAM, Google Play Services 26.45.31), Windows 11, Docker Desktop 29.9.2, Supabase CLI 3.5.0 via `npx`
- **Protótipo:** projeto Android descartável fora do repositório, pacote `com.oncheck.spike.contas`; não entra no Gradle da raiz nem em `app/`
- **Status:** todos os passos verificados: e-mail/senha, PostgREST, RLS, sessão, Storage e login Google por token nativo

## 1. O que foi montado

O spike usou uma stack **local** do Supabase, subida com a CLI e o Docker, para não depender de projeto na nuvem nem de cartão. O banco recebeu uma migration própria do spike (`20261208000000_spike_notes.sql`), aplicada pela CLI:

- tabela `public.spike_notes` com `owner_id` e RLS ligado;
- policies de `select`, `insert`, `update` e `delete` restritas a `auth.uid() = owner_id`;
- bucket privado `spike-receipts`, com policies de `select`, `insert` e `delete` que exigem a pasta `<uid>/` no caminho do objeto.

O protótipo Android tem uma tela com um botão por passo e um log copiável. Cada passo também grava o resultado no logcat com a tag `SpikeContas`. Tokens nunca são impressos: o log mostra só um prefixo de 8 caracteres do SHA-256, o `expiresAt` e o resultado. E-mails aparecem mascarados (`s***@…`) e os usuários de e-mail são citados como `conta-a` e `conta-b`; a conta Google é citada só pelo prefixo do id.

### Versões

| Componente | Versão |
|---|---|
| BOM do SDK Kotlin (`io.github.jan-tennert.supabase`) | 3.9.0 |
| `auth-kt`, `postgrest-kt`, `storage-kt` | 3.9.0 (BOM) |
| Ktor (`ktor-client-okhttp`) | 3.6.0 |
| Credential Manager | 1.6.0 |
| `com.google.android.libraries.identity.googleid` | 1.2.1 |
| AGP / Kotlin / Gradle | 9.5.3 / 2.4.21 / 9.6.0 |
| `compileSdk` / `targetSdk` / `minSdk` | 37 / 36 / 26 |
| Supabase CLI | 3.5.0 |
| Docker Desktop | 29.9.2 |
| Emulador | `Medium_Phone_API_37.0`, Android 17 (API 37), 6 GB de RAM |
| Google Play Services | 26.45.31 |

## 2. Comandos usados

Na pasta do spike, com a stack local:

```shell
npx --yes supabase start
npx --yes supabase db reset          # reaplica a migration e limpa os dados de teste
npx --yes supabase status
```

Build e instalação do protótipo (o Gradle é o da raiz do app, apontando para o projeto descartável):

```shell
./gradlew -p <diretório-do-protótipo> :app:assembleDebug
adb install -r <diretório-do-protótipo>/app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.oncheck.spike.contas/.MainActivity --es step <passo>
```

Passos executados, na ordem em que produziram a evidência final:

```text
loginA · insertA · selectA · refreshA · storageA
loginB · rlsReadB · rlsWriteB · storageRlsB
loginA2 · checkSession
(force-stop) · abertura sem passo
google · (force-stop) · abertura sem passo
```

As capturas ficam em `capturas/spike-contas-prova-de-conceito/` (pasta local, ignorada pelo Git). Foram tiradas com `adb shell screencap -p /sdcard/spike.png` + `adb pull`, porque o redirecionamento `>` do PowerShell corrompe PNG.

## 3. Resultados medidos

Tempos de relógio de parede no emulador, com a stack local na mesma máquina. A primeira conta de cada usuário passa por cadastro; as seguintes usam login normal.

| Passo | Resultado | Duração |
|---|---|---|
| `loginA` (cadastro + login) | ok, `conta-a` criada e sessão ativa | 2.155 ms |
| `insertA` (PostgREST) | ok, linha `id=1`, `owner_id` = `conta-a` | 329 ms |
| `selectA` (PostgREST) | ok, 1 linha de `conta-a` | 132 ms |
| `refreshA` | ok, `expiresAt` avançou e o token mudou | 228 ms |
| `storageA` | ok, upload e download de 25 B; metadados com `size=25` | 624 ms |
| `loginB` (cadastro + login) | ok, `conta-b` criada | 483 ms |
| `rlsReadB` | ok, 0 linhas de `conta-a` visíveis; total visível para B = 0 | — |
| `rlsWriteB` | ok, `insert` com `owner_id` de A recusado pelo RLS (`42501`) | — |
| `storageRlsB` | ok, download e upload na pasta de A bloqueados | — |
| `loginA2` (login de conta existente) | ok, 442 ms | 442 ms |
| `checkSession` | ok, mesma sessão de A | — |
| reinício do processo | sessão de A preservada, sem novo login; 2.844 ms até a leitura | 2.844 ms |
| `google` (Credential Manager → Supabase) | ok, ID token nativo aceito; usuário Google `bb690b4d…` autenticado | 984 ms na troca pelo Supabase; a escolha da conta não entra no tempo |
| reinício após o Google | sessão Google preservada, mesmo `expiresAt`, sem novo login | 591 ms |

### RLS com duas contas

O teste não se limitou a “a consulta de B não retornou nada”. Ele tentou as duas operações que o RLS precisa barrar:

1. **Leitura:** B consultou `spike_notes` filtrando pelo `uid` de A e também sem filtro. Nos dois casos, 0 linhas — o RLS esconde as linhas de A e B não tem linhas próprias.
2. **Escrita:** B tentou inserir uma linha com `owner_id` explícito de A. O PostgREST devolveu `new row violates row-level security policy for table "spike_notes"` (`42501`), provando que a policy de `insert` com `WITH CHECK` funciona.
3. **Storage:** B tentou baixar o objeto que A enviou em `<uid-de-A>/...` e sobrescrevê-lo. As duas operações falharam; as policies do bucket usam `storage.foldername(name)[1] = auth.uid()::text`.

A policy de `update` do bucket não foi exercitada porque o upload de A cria um caminho novo e o teste de B usa `upsert` para tentar sobrescrever — operação que já é barrada pela policy de `insert`. Não foi criada policy de `update` no bucket.

### Sessão

- O SDK usou o `SettingsSessionManager` padrão no Android. A sessão é gravada no armazenamento do app, não em memória.
- `refreshCurrentSession()` devolveu um token novo e um `expiresAt` novo; o prefixo do SHA-256 mudou, confirmando que o token não foi reaproveitado.
- Depois de `adb shell am force-stop com.oncheck.spike.contas`, a abertura seguinte encontrou a sessão de A ativa em 2.844 ms desde o início do processo, com o mesmo `expiresAt` e o mesmo prefixo de token. Não houve novo login.

### Storage

- Upload de 25 B em `spike-receipts/<uid>/spike-<timestamp>.txt`.
- Download do mesmo caminho devolveu os mesmos 25 B (`iguais=true`).
- `list(<uid>)` devolveu 1 item e `metadata.size=25`.
- O bucket é privado; o download usa `downloadAuthenticated`.

## 4. Login Google

O passo `google` foi executado com o caminho completo: Credential Manager → `GetGoogleIdOption` com o Web Client ID → `GoogleIdTokenCredential` → `supabase.auth.signInWith(IDToken) { provider = Google }`.

### Configuração externa

1. **Cliente OAuth Android** no Google Cloud com o pacote `com.oncheck.spike.contas` e o SHA-1 do keystore de debug usado no APK. Esse cliente não tem segredo.
2. **Cliente OAuth Web** para o Supabase. O ID foi usado no `serverClientId` do Credential Manager e no provedor Google da stack local; o segredo ficou apenas na configuração local do Supabase, fora do APK e do Git. A redirect URI configurada no Google foi `http://127.0.0.1:54321/auth/v1/callback`.
3. **Provedor Google habilitado** na stack local, com `skip_nonce_check=true`. Essa opção é só do spike local; em produção a verificação de nonce deve ficar ligada.
4. **Conta Google de teste** adicionada ao emulador e à lista de *test users* do OAuth consent screen. O consent screen estava em modo de teste, então a conta precisava estar nessa lista.

### Resultado

Com a conta no emulador, o Credential Manager abriu o seletor, o consentimento do Google foi aceito e o Supabase criou a sessão:

```text
google: ID token recebido para n***@…
google: Supabase ok, user=bb690b4d…, email=n***@…, expiresAt=2026-12-09T10:24:31.180943Z
```

A troca do ID token pelo Supabase levou 984 ms (do recebimento do token até a sessão). O tempo total do passo depende da interação no seletor e no consentimento, por isso não foi medido como latência do SDK.

No banco local, `auth.users` mostra o usuário `bb690b4d…` com provedor `google` e e-mail confirmado; `auth.identities` tem uma identidade `google`. A sessão também sobreviveu a um `force-stop`: a reabertura encontrou o mesmo usuário e o mesmo `expiresAt`, sem novo login.

### Problema do emulador

Na primeira tentativa, o Credential Manager falhava com `NoCredentialException: No credentials available`. O logcat mostrava `Remote provider response timed out for ... GoogleIdService` e ANRs recorrentes do Play Services (`GeoTimeZoneService`, espera de 35 s). O emulador estava com 2 GB de RAM, e o GMS não conseguia responder dentro do timeout de 3 s do Credential Manager.

A correção foi subir o AVD para 6 GB (`hw.ramSize=6144`) e fazer cold boot com `-no-snapshot-load`. Depois disso o GMS respondeu em cerca de 610 ms e o seletor abriu. É uma limitação do emulador, não do SDK; aparelhos reais têm mais memória, mas o ambiente de teste precisa ser dimensionado.

A captura `06-google-token-supabase.png` mostra o log do token e da sessão. Ela foi recortada para não exibir o campo com o Web Client ID nem o e-mail completo da conta; o e-mail no log já aparece mascarado.

## 5. O que custou mais e o que falhou

| Item | O que aconteceu | Impacto |
|---|---|---|
| Stack local com `project_id` divergente | Os containers antigos tinham sido criados como `OnCheck-spike`; o `config.jsonc` passou a usar `oncheck-spike`. O `supabase stop` não enxergou os antigos e o `start` falhava com a porta 54322 ocupada. | Ambiental. Como o spike não tinha dados, os containers e volumes antigos foram removidos e a stack subiu limpa. Não afetou o SDK. |
| Import inválido no protótipo | `import io.github.jan.supabase.postgrest.query.filter` gerou `PACKAGE_CANNOT_BE_IMPORTED`; `filter` é membro do request builder, não um pacote importável. | Corrigido removendo o import. |
| Serialização das colunas | O `Postgrest` só aplica `CAMEL_CASE_TO_SNAKE_CASE` em filtros e updates via `KProperty`; o corpo do `insert` e o `decode` usam o serializador e os nomes das propriedades. Sem `@SerialName("owner_id")`, a coluna não casava. | Corrigido com `@SerialName` em `owner_id` e `updated_at`. É o cuidado que o cliente de produção precisa repetir. |
| Capturas no PowerShell | `adb exec-out screencap -p > arquivo.png` corrompe o binário no PowerShell. | Ferramenta, não SDK; passou a usar `screencap` no aparelho + `adb pull`. |
| Google Cloud | Exigiu dois clientes OAuth (Android e Web), consent screen em modo de teste, inclusão da conta como *test user* e redirect URI. O segredo do cliente Web ficou só na stack local; `skip_nonce_check=true` foi usado apenas no spike. | Configuração manual, sem impacto no código do app. Em produção, a verificação de nonce deve ficar ligada e o consent screen precisa ser publicado. |
| GMS no emulador | Com 2 GB de RAM, o Play Services entrou em ANR (`GeoTimeZoneService`) e o Credential Manager estourou o timeout de 3 s (`GoogleIdService`). Com 6 GB e cold boot, o provedor respondeu em cerca de 610 ms. | Ambiental, não foi o SDK. O emulador de teste precisa de RAM suficiente para a API 37 com Play Store. |

O SDK Kotlin 3.9.0 não apresentou mudança de pacote durante o spike. Os nomes usados (`io.github.jan.supabase.auth`, `postgrest`, `storage`) compilaram e funcionaram no BOM 3.9.0.

## 6. Segurança

- Nenhuma chave, token ou senha foi commitada. A URL local, a `anon` key e a configuração da stack ficam fora do repositório, em arquivos locais ignorados.
- A `service_role` não foi usada no app; a stack local a expõe, mas o protótipo só usa a chave anônima.
- O log imprime apenas prefixo de SHA-256 do token, `expiresAt` e identificadores truncados. E-mails são mascarados. O ID token do Google não é impresso.
- O ID do cliente Web não é segredo, mas a captura 06 foi recortada para não exibi-lo nem ao e-mail completo da conta. O segredo do cliente Web ficou apenas no `config.jsonc` local do Supabase e no arquivo `google-oauth.txt`, ambos fora do Git; os dois foram apagados com o protótipo.
- A conta Google do teste não aparece no relatório nem nas capturas. O ADR cita apenas `conta-a`, `conta-b` e “conta Google de teste”.
- O relatório não usa dados reais de despesas; o arquivo enviado ao Storage é a string `recibo-sintetico-do-spike`.

## 7. Exclusão

A stack local e o protótipo foram apagados em **2026-12-09**, depois de o relatório e o ADR estarem escritos:

```shell
npx --yes supabase stop --no-backup
```

Foram removidos o diretório do protótipo fora do repositório, o arquivo `google-oauth.txt` com o ID e o segredo do cliente Web, a configuração local do Supabase e as capturas temporárias com a conta Google. O APK do protótipo também foi desinstalado do emulador; o app de produção e o banco dele não foram tocados.

## 8. Critérios de aceitação (M4.1)

- [x] Auth por e-mail/senha, PostgREST, RLS, refresh, persistência e Storage funcionam no emulador, com log e capturas.
- [x] O RLS impede leitura e escrita de A por B, inclusive no Storage.
- [x] A sessão é renovada e sobrevive a reiniciar o processo.
- [x] O protótipo é descartável e não entra no app de produção.
- [x] Nenhuma chave, token ou senha aparece no relatório, no log ou no Git.
- [x] Login Google por token nativo executado e registrado.

## 9. Referências

- `docs/specs/M4/spike-contas-prova-de-conceito.md`
- `docs/ROADMAP.md`, seções 2.2 e M4
- `docs/adr/0001-backend-supabase.md`, `docs/adr/0002-modo-padrao-de-extracao.md` e `docs/adr/0003-entrega-apk-avaliadores.md`
- SDK Kotlin do Supabase 3.9.0 (`io.github.jan-tennert.supabase`)
- Supabase CLI 3.5.0 e documentação de Auth, PostgREST, RLS e Storage
- Credential Manager com Google ID: <https://developer.android.com/identity/sign-in/credential-manager-siwg>
- Login com Google no Supabase: <https://supabase.com/docs/guides/auth/social-login/auth-google>
- Ambiente local do Supabase: <https://supabase.com/docs/guides/local-development>
