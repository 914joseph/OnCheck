# ADR 0001 — Backend de contas: Supabase

- **Status:** Aceito
- **Data:** 2026-12-09
- **Spike de origem:** `spike/contas-prova-de-conceito` (M4.1, M4.2)
- **Relatório:** [`docs/spikes/contas-supabase.md`](../spikes/contas-supabase.md)

## Contexto

A seção 2.2 do roadmap escolheu o Supabase para contas, dados, fotos e tempo real por
comparação de documentação, não por execução. Antes de comprometer o app em M4.3, era preciso
provar quatro pontos: o SDK Kotlin da comunidade, o login Google por token nativo, o RLS como
única barreira entre usuários e o Storage para as fotos dos recibos.

O spike M4.1 montou um protótipo Android descartável, fora do repositório, contra uma stack local
do Supabase. O protótipo não usa o módulo `:app`, não entra no Gradle da raiz e foi apagado ao fim
do spike. A stack também era descartável e local; nenhum projeto na nuvem foi necessário.

## Evidências do spike

Versões usadas: BOM do SDK Kotlin `3.9.0` (`auth-kt`, `postgrest-kt`, `storage-kt`), Ktor
`3.6.0`, Credential Manager `1.6.0`, `com.google.android.libraries.identity.googleid` `1.2.1`,
AGP `9.5.3`, Kotlin `2.4.21`, Gradle `9.6.0`, `compileSdk` 37, `targetSdk` 36 e `minSdk` 26.
O emulador foi o `Medium_Phone_API_37.0` (Android 17, API 37, x86_64, 6 GB de RAM) com Google
Play Services `26.45.31`.

Tempos medidos no emulador, com a stack local na mesma máquina. São um piso, não uma previsão
para a nuvem:

| Passo | Resultado | Tempo |
|---|---|---|
| Cadastro + login de A por e-mail/senha | ok | 2.155 ms |
| Insert no PostgREST | ok | 329 ms |
| Select no PostgREST | ok | 132 ms |
| Renovação da sessão | ok, token e `expiresAt` novos | 228 ms |
| Upload + download no Storage | ok, 25 B, metadados `size=25` | 624 ms |
| Cadastro + login de B | ok | 483 ms |
| Login de A existente | ok | 442 ms |
| Reabertura com sessão de A | ok, sem novo login | 2.844 ms |
| Credential Manager → Supabase (Google) | ok, ID token nativo aceito | 984 ms na troca pelo Supabase |
| Reabertura com sessão Google | ok, mesmo `expiresAt` | 591 ms |

**RLS.** B consultou `spike_notes` filtrando pelo `uid` de A e sem filtro; nos dois casos viu
0 linhas. B tentou inserir uma linha com o `owner_id` de A e o PostgREST recusou com
`new row violates row-level security policy for table "spike_notes"` (`42501`). As policies de
`select`, `insert`, `update` e `delete` usam `(select auth.uid()) = owner_id`.

**Storage.** O bucket `spike-receipts` é privado e as policies exigem a pasta `<uid>/` no caminho.
A enviou um arquivo de 25 B, baixou o mesmo conteúdo e leu os metadados. B não conseguiu baixar
nem sobrescrever o objeto de A. A policy de `update` do bucket não foi exercitada porque o teste
de B usou `upsert`, barrado pela policy de `insert`; o bucket não tem policy de `update`.

**Sessão.** O SDK usou o `SettingsSessionManager`, que grava a sessão no armazenamento do app.
`refreshCurrentSession()` devolveu token e `expiresAt` novos. Depois de `force-stop`, a reabertura
encontrou a mesma sessão, sem novo login, tanto para A quanto para a conta Google.

**Google.** O caminho foi Credential Manager → `GetGoogleIdOption` com o Web Client ID →
`GoogleIdTokenCredential` → `supabase.auth.signInWith(IDToken) { provider = Google }`. O Supabase
aceitou o token e criou a sessão; no banco local, `auth.users` registrou o usuário com provedor
`google` e e-mail confirmado. O cliente Android foi identificado pelo pacote e pelo SHA-1 do
keystore de debug; o segredo do cliente Web ficou só na configuração local do Supabase.

## Decisão

**Manter o Supabase como backend de contas, dados, fotos e tempo real**, com o SDK Kotlin
`3.9.0` e os módulos `auth-kt`, `postgrest-kt` e `storage-kt`. O app continua falando com o SDK
por trás de interfaces próprias, como previsto na seção 2.2, para que uma mudança de pacote ou de
biblioteca não se espalhe pela UI.

O login Google usa o Credential Manager e entrega o ID token nativo ao Supabase. O cliente Web é
o `serverClientId` do Credential Manager e o provedor Google do Supabase; o cliente Android serve
para autorizar o pacote e a assinatura do APK. A verificação de nonce fica ligada em produção.

O RLS é a barreira de autorização: as tabelas de dados do usuário usam `owner_id` com
`default auth.uid()` e policies `(select auth.uid()) = owner_id`; o bucket de fotos é privado e
usa a pasta `<uid>/`. A chave `service_role` nunca entra no APK.

## O que funcionou

- O BOM `3.9.0` compilou e executou Auth, PostgREST e Storage sem mudança de pacote durante o
  spike. Os nomes usados (`io.github.jan.supabase.auth`, `postgrest`, `storage`) funcionaram.
- O login Google por token nativo funcionou no emulador e o Supabase aceitou o token.
- O RLS isolou leitura e escrita entre duas contas, inclusive no Storage.
- A sessão persistiu em disco e foi renovada sem imprimir tokens.
- O Storage privado atendeu ao upload, download e leitura de metadados de um arquivo pequeno.

## O que custou mais

- **Configuração do Google Cloud.** Foram necessários dois clientes OAuth (Android e Web),
  consent screen em modo de teste, inclusão da conta como *test user* e a redirect URI
  `http://127.0.0.1:54321/auth/v1/callback`. No spike local, o provedor Google precisou de
  `skip_nonce_check=true`; em produção essa opção não pode ser usada. Nada disso é código do app,
  mas é configuração manual que precisa ser documentada para M4.3.
- **Emulador com pouca memória.** Com 2 GB de RAM, o Google Play Services entrou em ANR
  (`GeoTimeZoneService`) e o Credential Manager estourou o timeout de 3 s do `GoogleIdService`,
  devolvendo `NoCredentialException`. Com 6 GB e cold boot, o provedor respondeu em cerca de
  610 ms. O problema era do ambiente, não do SDK, mas o emulador de teste da API 37 precisa ser
  dimensionado.
- **Serialização do PostgREST.** O SDK só aplica a conversão camelCase → snake_case em filtros e
  updates feitos com `KProperty`. O corpo do `insert` e o `decode` usam o serializador e os nomes
  das propriedades; sem `@SerialName("owner_id")` e `@SerialName("updated_at")`, as colunas não
  casam. O cliente de produção precisa repetir esse cuidado.
- **Stack local com `project_id` divergente.** Containers antigos com outro nome não eram vistos
  pelo `supabase stop` e ocupavam a porta 54322. Como o spike não tinha dados, a stack foi
  recriada limpa. Não afetou o SDK.

## O que falhou

O primeiro teste do Google no emulador falhou enquanto o GMS estava em ANR com 2 GB de RAM.
Não houve falha do SDK Kotlin, do RLS, da sessão ou do Storage. O protótipo não foi promovido a
código de produção e nenhuma decisão da seção 2.2 foi alterada.

## Alternativas e plano B

| Ponto de falha | Plano B | Custo |
|---|---|---|
| O SDK Kotlin quebrar ou for abandonado | Manter as interfaces e trocar a implementação por chamadas HTTP diretas (Ktor) ao GoTrue, PostgREST e Storage | Implementar e testar o cliente HTTP; o banco, o RLS e o Storage continuam iguais |
| O login Google não funcionar em aparelho real | Entregar e-mail/senha e recuperação de senha primeiro; Google por OAuth no navegador com PKCE ou adiado | Uma etapa a mais no login e mais configuração de redirect; não muda o backend |
| O RLS não isolar os dados | Mover a autorização para uma Edge Function ou servidor próprio, mantendo o Postgres | Backend adicional e testes de autorização; o Supabase deixa de ser suficiente sozinho |
| O Storage não atender | Guardar as fotos em outro armazenamento compatível com S3 ou mantê-las só no aparelho até a sincronização | Mais um serviço e credenciais; o app precisa de um adaptador de Storage |
| O projeto gratuito pausar ou estourar cota | App offline-first e check periódico (M4.6); se necessário, plano pago | Custo mensal ou indisponibilidade temporária da sincronização |
| O Supabase inteiro não servir | Firebase com Blaze/cartão, ou NeonDB + backend próprio | Migração de Auth, dados, fotos e regras; o Firebase exige cartão para Storage/Functions, e o NeonDB não tem SDK Kotlin nem Storage confirmado |

O plano B não é “voltar para o Firebase” de graça: o Storage e as Functions do Firebase exigem o
plano Blaze, com cartão. Por isso a decisão continua no Supabase enquanto o spike se mantiver
válido.

## Consequências para os branches seguintes

- **M4.3 (`feat/contas/schema-remoto`):** criar o schema de produção com RLS no mesmo formato
  provado aqui (`owner_id uuid not null default auth.uid()`, policies por `auth.uid()`) e o bucket
  privado com pasta `<uid>/`. Não usar `service_role` no app.
- **M4.4 (`feat/contas/cliente-supabase`):** declarar o BOM e os módulos nas versões do relatório;
  usar `SettingsSessionManager`; repetir `@SerialName` nas colunas com `_`; converter erros do SDK
  em mensagens em português e nunca imprimir tokens.
- **M4.5/M4.6:** manter o modo visitante e o offline-first; a sincronização depende de
  `updated_at` e do RLS, não de uma cópia integral do banco.
- **Login Google:** o cliente Android precisa do pacote e do SHA-1 de cada keystore (debug e
  release); o cliente Web e o segredo ficam no painel do Supabase, nunca no APK. O consent screen
  precisa sair do modo de teste antes da avaliação.
- **Teste:** o emulador da API 37 precisa de pelo menos 6 GB de RAM; a verificação do login Google
  em aparelho real com Google Play Services continua obrigatória antes da release.
- **E-mail:** a confirmação desativada no spike não vale para produção; o limite de 2 e-mails por
  hora do provedor embutido continua sendo um risco para M4.16.

## Validação

A decisão é considerada comprovada pelas evidências do relatório M4.1: os passos de e-mail/senha,
PostgREST, RLS, renovação e persistência de sessão, Storage e Google foram executados no emulador,
com capturas em `capturas/spike-contas-prova-de-conceito/` (pasta local, ignorada pelo Git). Os
comandos `./gradlew :app:testDebugUnitTest`, `./gradlew :app:assembleDebug` e
`./gradlew ktlintCheck` passam no branch, que não altera código de produção.

Esta decisão deve ser reaberta se:

1. o SDK Kotlin deixar de compilar ou de receber manutenção para as versões usadas;
2. o login Google falhar em um aparelho real com Google Play Services;
3. for encontrada uma forma de burlar o RLS ou as policies do Storage;
4. o Storage ou a cota gratuita não atenderem ao volume de fotos da avaliação;
5. a pausa do projeto gratuito ou o custo do plano pago inviabilizarem a janela de avaliação.

## Referências

- Relatório do spike: [`docs/spikes/contas-supabase.md`](../spikes/contas-supabase.md)
- Spec: [`docs/specs/M4/spike-contas-prova-de-conceito.md`](../specs/M4/spike-contas-prova-de-conceito.md)
- Roadmap, seções 2.2 e M4: [`docs/ROADMAP.md`](../ROADMAP.md)
- SDK Kotlin do Supabase: <https://github.com/supabase-community/supabase-kt>
- Login com Google no Supabase: <https://supabase.com/docs/guides/auth/social-login/auth-google>
- Credential Manager com Google ID: <https://developer.android.com/identity/sign-in/credential-manager-siwg>
- Ambiente local do Supabase: <https://supabase.com/docs/guides/local-development>
