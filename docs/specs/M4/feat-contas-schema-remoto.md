# Spec — `feat/contas/schema-remoto`

| | |
|---|---|
| Fase | M4 · Prioridade P1 · Tamanho M |
| Depende de | `spike/contas-prova-de-conceito` (já na `main`; ver ADR 0001) |
| Épico | Contas e sincronização |
| Issues | M4.3 (#150), M4.4 (#151), M4.5 (#152), M4.6 (#153) |
| Adequado para | ZCode com a pessoa no loop. O schema e o RLS são a fronteira de segurança do backend; a pessoa confere as políticas e o projeto que receberá a migration. |

## 1. Resultado esperado

O schema do Supabase deixa de ser criado à mão no painel: passa a existir uma pasta `supabase/`
versionada, com migrations reproduzíveis para `profiles`, `expenses` e `categories`, RLS por
usuário, chaves e índices de sincronização, testes pgTAP e um check semanal que mantém o projeto
gratuito ativo.

## 2. Contexto

O ADR 0001 confirmou o Supabase como backend, mas o spike foi descartável: ele provou o caminho,
não entregou o schema de produção. Antes de escrever o cliente Kotlin (`feat/contas/cliente-supabase`)
e o motor de sincronização (`feat/contas/sincronizacao`), o banco precisa existir de forma
reproduzível, com a mesma autorização provada no spike e com os campos que o Room já usa.

Sem migrations versionadas, o ambiente local, o CI e o projeto de avaliação divergem; sem RLS,
qualquer usuário autenticado leria dados dos outros; sem `updated_at` confiável e índice, a coleta
incremental do M4.26 não tem como funcionar.

**Leia antes de começar** (nesta ordem):

1. `docs/adr/0001-backend-supabase.md`: formato das policies, `owner_id uuid not null default
   auth.uid()`, bucket privado e o que o spike provou. O schema deste branch segue esse formato.
2. `docs/ROADMAP.md`, seções 2.2 e M4: decisão do backend, sincronização por `updated_at` e o
   escopo de cada issue deste branch.
3. `docs/spikes/contas-supabase.md`: comandos e resultados do SQL do spike.
4. `app/src/main/java/com/oncheck/app/data/local/ExpenseEntity.kt`,
   `CategoryEntity.kt`, `ExpenseItemEntity.kt`, `SyncStatus.kt` e `AppDatabase.kt`: colunas e tipos
   do modelo local, inclusive a versão 7 do banco.
5. `app/src/main/java/com/oncheck/app/domain/model/ExpenseCategory.kt` e `ExpenseSource.kt`: ids
   de categoria (`ALIMENTACAO`, `custom:<uuid>`) e valores de `source` (`MANUAL`, `SCANNED`).
6. `.github/workflows/android-ci.yml` e `.gitignore`: estilo dos workflows e o que não entra no Git.
7. `docs/specs/M0/refactor-modelo-de-dados-sync.md`, seções 3 e M0.21: significado de `LOCAL`,
   `PENDING` e `SYNCED`.

**Estado atual:** não existe `supabase/` nem dependência do SDK no app. O Room está na versão 7
com `ownerId`, `createdAt`, `updatedAt`, `deletedAt` e `syncStatus` em `expenses`; `categories`
tem só `id`, `label` e `isDefault`; `expense_items` não tem colunas de sincronização. O `date` e
os timestamps locais são epoch millis em `Long`. A CLI do Supabase não está instalada nesta
máquina; o Docker está. O projeto Supabase em nuvem ainda não existe.

## 3. Decisões já tomadas

- **A migration é a fonte da verdade.** O schema é criado por arquivos em `supabase/migrations/`;
  o painel do Supabase não é editado à mão. O `supabase/config.toml` é versionado e
  `supabase/.temp/` não.
- **CLI 3.5.0.** A versão usada no desenvolvimento e no CI é a 3.5.0, executada por
  `npx --yes supabase@3.5.0` para não depender de instalação global. A documentação fixa a versão.
- **Nomes remotos em snake_case**, espelhando o Room: `merchant_name`, `amount_cents`,
  `category_id`, `created_at`, `updated_at`, `deleted_at`, `sync_status`, `receipt_photo_path`,
  `location_address`, `location_latitude` e `location_longitude`. O cliente do M4.7 repete
  `@SerialName` nas colunas com `_`, como o ADR 0001 já avisa.
- **Dinheiro em `bigint` de centavos**, nunca `numeric` ou `double`; `amount_cents >= 0`.
- **Datas em `timestamptz`.** O Room guarda epoch millis; o mapeamento para o remote é
  responsabilidade do cliente de sync (M4.26/M4.7). O servidor usa `now()` para
  `created_at`/`updated_at`, e o cliente não manda o relógio para o servidor.
- **`expenses.id` e todo `owner_id` são UUID.** `profiles.id` é o mesmo UUID de `auth.users.id`.
  `categories.id` continua `text` porque o modelo local usa ids estáveis e legíveis
  (`ALIMENTACAO`, `custom:<uuid>`); para não colidir entre usuários, a chave de `categories` é
  composta `(owner_id, id)`. Trocar o id da categoria por UUID agora obrigaria um mapa
  local→remoto que nenhum outro branch pediu.
- **`expenses.category_id` é `text` e referencia `categories(owner_id, id)`.** A FK composta
  impede que uma despesa use categoria de outro usuário e impede órfãos, mesmo antes do RLS.
- **As três tabelas têm `created_at`, `updated_at`, `deleted_at` e `sync_status`.** Em `profiles`
  esses campos existem para manter a mesma forma de sincronização; a exclusão da conta continua
  sendo o cascade de `auth.users`. O valor remoto padrão de `sync_status` é `SYNCED`; a máquina
  local continua usando `LOCAL/PENDING/SYNCED`.
- **RLS é a barreira de autorização.** `alter table ... enable row level security` e quatro
  policies por tabela (`select`, `insert`, `update`, `delete`) com `(select auth.uid()) = owner_id`
  (em `profiles`, `= id`). `insert` e `update` têm `with check`; `update` não pode trocar o dono.
  O papel `anon` não recebe `grant` e não tem policy.
- **`updated_at` é do servidor.** Um gatilho `before insert or update` grava `now()` em todas as
  três tabelas, inclusive quando o cliente tenta mandar um valor antigo.
- **Testes pgTAP rodam localmente e no CI.** O CI usa o mesmo `supabase/config.toml`, sobe o stack
  local com Docker e executa `supabase test db`. Nenhum teste acessa o projeto em nuvem.
- **Ping semanal sem `service_role`.** A Action usa a URL e a chave `anon` do projeto de avaliação,
  guardadas em secrets do GitHub, e faz uma consulta real no PostgREST. A chave `anon` é pública
  por desenho; mesmo assim não entra no repositório. A Action falha quando segredo faltar ou a
  resposta não for 2xx. O projeto em nuvem e os secrets são configuração da pessoa (M8.17); até
  existirem, o run manual da Action fica registrado como pendência.

## 4. Tarefas

Uma issue por tarefa, nesta ordem. Ao fim de cada uma, rode a verificação dela antes de seguir.

### M4.3 — Versionar o schema remoto no repositório

- **O que:** criar a pasta `supabase/` com a CLI fixada, a primeira migration das três tabelas e
  a documentação de uso local.
- **Arquivos:** criar `supabase/config.toml`,
  `supabase/migrations/20261209120000_create_remote_schema.sql` e `supabase/README.md`; alterar
  `.gitignore` e `README.md` (link para a documentação do backend).
- **Como:**
  1. Na raiz, rode `npx --yes supabase@3.5.0 init`. Confira que nasceu `supabase/config.toml`.
     O comando pode criar `supabase/.gitignore`; mantenha o que ignorar `.temp/` e segredos.
  2. Ajuste o `project_id` para `oncheck` e deixe o restante do `config.toml` nos padrões do CLI.
     Não habilite seed nem serviços que os testes não usam.
  3. Crie a migration com as tabelas abaixo. Use `create table if not exists` e defaults
     explícitos. Não crie RLS, índices, FKs nem trigger aqui: são as tarefas seguintes.

     ```sql
     create table if not exists public.profiles (
       id uuid primary key,
       display_name text,
       avatar_path text,
       created_at timestamptz not null default now(),
       updated_at timestamptz not null default now(),
       deleted_at timestamptz,
       sync_status text not null default 'SYNCED'
         check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
     );

     create table if not exists public.categories (
       owner_id uuid not null default auth.uid(),
       id text not null,
       label text not null check (char_length(btrim(label)) between 1 and 40),
       is_default boolean not null default false,
       created_at timestamptz not null default now(),
       updated_at timestamptz not null default now(),
       deleted_at timestamptz,
       sync_status text not null default 'SYNCED'
         check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
       primary key (owner_id, id)
     );

     create table if not exists public.expenses (
       id uuid primary key,
       owner_id uuid not null default auth.uid(),
       merchant_name text not null,
       amount_cents bigint not null check (amount_cents >= 0),
       date timestamptz not null,
       category_id text not null,
       notes text,
       receipt_photo_path text,
       source text not null default 'MANUAL'
         check (source in ('MANUAL', 'SCANNED')),
       location_address text,
       location_latitude double precision
         check (location_latitude between -90 and 90),
       location_longitude double precision
         check (location_longitude between -180 and 180),
       created_at timestamptz not null default now(),
       updated_at timestamptz not null default now(),
       deleted_at timestamptz,
       sync_status text not null default 'SYNCED'
         check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
     );
     ```

     `expense_items` fica fora: o transporte dos itens pertence ao branch de sincronização
     (M4.26), que decide se vira tabela remota ou JSONB.
  4. Escreva `supabase/README.md` com: pré-requisitos (Docker Desktop, Node 20+), comandos
     `npx --yes supabase@3.5.0 start`, `db reset`, `migration list`, `test db`, portas padrão,
     como criar migration (`migration new nome`) e a regra de nunca editar o painel. Diga que o
     projeto em nuvem, a URL e as chaves são configuração da pessoa e não entram no Git.
  5. Em `.gitignore`, ignore `supabase/.temp/`, `supabase/.branches/` e arquivos `.env` locais do
     Supabase. Confira que `supabase/config.toml` e as migrations continuam versionáveis.
  6. No `README.md`, acrescente em "Configuração para desenvolvimento" um item curto apontando
     para `supabase/README.md`; não cole URL, chave ou token.
- **Critérios de aceitação:**
  - [ ] `supabase/` contém `config.toml` e a migration da versão inicial.
  - [ ] As tabelas têm os campos do modelo local: ids, `amount_cents`, timestamps,
    `deleted_at` e `sync_status`.
  - [ ] `supabase db reset` aplica do zero sem erro.
  - [ ] Nenhuma chave, URL de projeto ou dado real está versionado.
- **Verificação:**
  - `npx --yes supabase@3.5.0 start` (primeira execução baixa as imagens; Docker precisa estar
    aberto).
  - `npx --yes supabase@3.5.0 db reset`; a última linha deve indicar que as migrations foram
    aplicadas.
  - `npx --yes supabase@3.5.0 migration list`; a migration deve aparecer como aplicada no local.
  - `npx --yes supabase@3.5.0 db diff --local` não deve acusar diferença entre as migrations e o
    banco local.
  - `git grep -nE "eyJ|service_role|postgresql://|supabase\\.co" -- supabase README.md` não deve
    achar segredo.
- **Não fazer:** criar RLS, índices, FKs, gatilhos ou pgTAP nesta tarefa; semear categorias no
  banco; criar `expense_items`; usar `service_role`; editar o schema pelo painel.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest` (o branch não altera o app, mas o
  comando continua sendo o portão).

### M4.4 — Aplicar RLS por usuário

- **O que:** habilitar RLS nas três tabelas e criar as quatro policies por tabela, sem acesso
  anônimo.
- **Arquivos:** criar `supabase/migrations/20261209120100_enable_rls.sql`; alterar
  `supabase/README.md` com o roteiro de conferência manual.
- **Como:**
  1. Para cada tabela, `alter table ... enable row level security`.
  2. Crie as policies com `to authenticated`:
     - `profiles`: `(select auth.uid()) = id`.
     - `categories` e `expenses`: `(select auth.uid()) = owner_id`.
     - `select` e `delete` usam `using`; `insert` usa `with check`; `update` usa `using` e
       `with check`.
  3. Use nomes previsíveis (`profiles_select_own`, `categories_insert_own`, ...) e
     `drop policy if exists` antes de `create policy` para a migration poder ser reaplicada.
  4. Não dê policy para `anon`. Revogue os privilégios de tabela de `anon` e de `public`, e dê
     `select, insert, update, delete` a `authenticated` nas três tabelas. O `service_role`
     continua fora do app e não precisa de grant explícito.
  5. No `supabase/README.md`, registre como conferir manualmente com `psql`/`set role` e diga que
     a prova automatizada completa é a M4.6.
- **Critérios de aceitação:**
  - [ ] Cada usuário só lê e escreve as próprias linhas.
  - [ ] Anônimo não acessa nada.
  - [ ] As políticas cobrem as três tabelas e as quatro operações.
  - [ ] O isolamento é demonstrado antes de encerrar o branch (manual nesta tarefa e pgTAP na
    M4.6).
- **Verificação:**
  - `npx --yes supabase@3.5.0 db reset` sem erro.
  - No SQL local, com dois UUIDs fictícios e `request.jwt.claims`, conferir que o usuário B não
    vê nem altera a linha de A e que `anon` recebe `42501`. Registre a saída no PR.
  - `npx --yes supabase@3.5.0 migration list`.
- **Não fazer:** policies de família (M6.2), `using (true)`, acesso público, policy para `anon`,
  `service_role` no app ou no teste.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`.

### M4.5 — Criar chaves, índices e gatilho de updated_at

- **O que:** completar o schema com FKs, unicidade de categoria, índices de coleta incremental e
  o gatilho que garante `updated_at` do servidor.
- **Arquivos:** criar `supabase/migrations/20261209120200_keys_indexes_updated_at.sql`; alterar
  `supabase/README.md` com a consulta incremental e o teste de idempotência.
- **Como:**
  1. Adicione as FKs em blocos `do $$ ... $$` que consultam `pg_constraint` antes de criar, para a
     migration ser reaplicável:
     - `profiles.id -> auth.users(id) on delete cascade`;
     - `categories.owner_id -> auth.users(id) on delete cascade`;
     - `expenses.owner_id -> auth.users(id) on delete cascade`;
     - `expenses(owner_id, category_id) -> categories(owner_id, id) on delete restrict`.
  2. Crie a unicidade de rótulo por dono com índice parcial (ignora linhas excluídas):
     `create unique index if not exists categories_owner_label_unique on public.categories
     (owner_id, lower(label)) where deleted_at is null;`.
  3. Crie `categories_owner_updated_at_idx` e `expenses_owner_updated_at_idx`, ambos em
     `(owner_id, updated_at)`.
  4. Crie `public.set_updated_at()` com `security invoker`, `set search_path = ''`, que faz
     `new.updated_at = now()` e devolve `new`. Crie o trigger `before insert or update` nas três
     tabelas; use `drop trigger if exists` antes de `create trigger`.
  5. A consulta que o sync vai usar é:
     `select * from public.expenses where owner_id = auth.uid() and updated_at > $1 order by
     updated_at;`. Registre no README o `explain (analyze, buffers)` com
     `set enable_seqscan = off` para provar o uso do índice.
- **Critérios de aceitação:**
  - [ ] Chaves e FKs impedem órfãos e duplicidade onde a spec definiu.
  - [ ] O índice composto acelera a coleta incremental.
  - [ ] O gatilho atualiza `updated_at` em insert e update.
  - [ ] A migration é idempotente e testada do zero.
- **Verificação:**
  - `npx --yes supabase@3.5.0 db reset`.
  - Aplicar o arquivo da migration uma segunda vez com `psql -f` no banco local: não pode haver
    erro de objeto duplicado. Depois, `db reset` de novo para deixar o banco limpo.
  - `explain (analyze, buffers)` da consulta incremental mostrando o índice
    `expenses_owner_updated_at_idx`.
  - `npx --yes supabase@3.5.0 db diff --local` sem diferença.
- **Não fazer:** motor de sync (M4.26), particionamento, índices fora dos definidos, trigger para
  `created_at` ou exclusão lógica.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`.

### M4.6 — Testar RLS com pgTAP e manter o projeto ativo

- **O que:** cobrir schema, RLS, FKs, unicidade e gatilho com pgTAP, rodar os testes no CI e criar
  a Action semanal de keep-alive.
- **Arquivos:** criar `supabase/tests/schema_test.sql`, `supabase/tests/rls_test.sql`,
  `.github/workflows/supabase-tests.yml` e `.github/workflows/supabase-ping.yml`; alterar
  `supabase/README.md` e `README.md`.
- **Como, pgTAP:**
  1. Use um arquivo por assunto, cada um com `begin`, `create extension if not exists pgtap with
     schema extensions`, `set local search_path = public, extensions`, `select plan(n)`,
     asserções, `select * from finish(); rollback;`.
  2. `schema_test.sql`: tabelas, colunas e tipos principais (`amount_cents` é `bigint`, datas são
     `timestamptz`), PKs, FKs (`fk_ok`), índices `has_index`, unicidade
     `categories_owner_label_unique`, RLS habilitado nas três tabelas e gatilho presente.
  3. Teste o gatilho inserindo com `updated_at = '2000-01-01'` e conferindo que o valor gravado é
     maior que essa data; repita no update.
  4. `rls_test.sql`: crie dois usuários fictícios em `auth.users` dentro da transação (e-mails
     `@example.test`, nunca reais). Troque de usuário com
     `set local request.jwt.claims = '{"sub":"<uuid>","role":"authenticated"}'` e
     `set local role authenticated`.
  5. Cubra, para as três tabelas: A cria e lê as próprias linhas; B lê zero linhas de A; B não
     insere com `owner_id` de A (`42501`); B não atualiza nem apaga linhas de A (zero linhas
     afetadas); A atualiza e apaga as próprias; A não consegue transferir `owner_id` para B;
     `anon` recebe `42501` em select e insert.
  6. Inclua casos de integridade: despesa com categoria inexistente falha por FK (`23503`),
     categoria com usuário inexistente falha por FK, rótulo duplicado do mesmo dono falha por
     unicidade (`23505`) e o mesmo rótulo em outro dono é aceito.
- **Como, CI:**
  1. Crie `.github/workflows/supabase-tests.yml` disparado em `pull_request` e `push` na `main`
     quando `supabase/**` ou o próprio workflow mudar. Use `actions/checkout@v7`,
     `supabase/setup-cli@v1` com `version: 3.5.0`, `supabase db start` e `supabase test db`.
     Encerre com `supabase stop --no-backup` em `if: always()`. Permissão só de leitura.
  2. Crie `.github/workflows/supabase-ping.yml` com `schedule` semanal (por exemplo, segunda
     06:17 UTC) e `workflow_dispatch`. Leia `SUPABASE_URL` e `SUPABASE_ANON_KEY` de
     `secrets`, valide que não estão vazios e chame
     `GET $SUPABASE_URL/rest/v1/profiles?select=id&limit=1` com `apikey` e `Authorization:
     Bearer`. Use `curl --fail-with-body --silent --show-error`; qualquer status fora de 2xx
     derruba o job. Deixe claro no README que a chave é a `anon` (pública), nunca a
     `service_role`.
  3. Documente no `supabase/README.md`: como rodar os testes, como configurar os dois secrets e
     como disparar a Action manualmente. Registre que a atividade que evita a pausa é a consulta
     ao Postgres feita pelo PostgREST; uma requisição sem autenticação não serve.
- **Critérios de aceitação:**
  - [ ] `supabase test db` passa localmente e no CI.
  - [ ] Os testes cobrem leitura/escrita permitida e negada para dois usuários.
  - [ ] A Action semanal faz ping no projeto e falha de forma visível.
  - [ ] As instruções de ambiente local estão documentadas.
- **Verificação:**
  - `npx --yes supabase@3.5.0 test db` com todos os planos e asserções passando; cole a saída no
    PR.
  - Rodar localmente o mesmo `curl` da Action contra o stack local, com a `anon` key que o CLI
    imprime, e conferir `200` e `[]`; isso prova a consulta, não os secrets do GitHub.
  - `gh workflow run supabase-ping.yml` e conferir o log exige os secrets do projeto em nuvem.
    Enquanto eles não existirem, registre a pendência no PR com o comando que a pessoa deve
    executar.
  - Conferir que o workflow de testes do CI foi executado no PR; se o branch ainda não foi
    enviado, registre como pendência.
- **Não fazer:** testes contra o projeto em nuvem, `service_role` na Action ou no repositório,
  dados reais, e-mail real ou captura de conta.
- **Ponto de verificação:** `./gradlew :app:testDebugUnitTest`, `:app:assembleDebug` e
  `ktlintCheck`.

## 5. Fora do escopo

- Cliente Supabase no app, sessão, Hilt e mapeamento de erros: `feat/contas/cliente-supabase`
  (M4.7 a M4.9).
- Motor de sincronização, transporte de `expense_items` e resolução de conflitos:
  `feat/contas/sincronizacao` (M4.26 a M4.30).
- Policies de família e tabelas do M6: `feat/familia/modelo-de-dados` (M6.1 a M6.4).
- Bucket de fotos e policies de Storage: entram com o uso das fotos na nuvem (M4.21/M6.18); o
  ADR 0001 já fixa o formato privado com pasta `<uid>/`.
- Projeto Supabase de avaliação, deploy, dados fictícios e monitoramento: `chore/backend-avaliacao`
  (M8.17 a M8.19). Este branch não faz `db push` em projeto nenhum.

## 6. Pegadinhas

- `supabase db reset` apaga o banco local; não rode com dados que você queira manter.
- A CLI não está no PATH desta máquina. Use `npx --yes supabase@3.5.0` em todos os comandos e
  documente isso, em vez de assumir uma instalação global.
- O `supabase start` sobe vários containers; sem Docker aberto, o erro é de conexão, não de SQL.
- `supabase test db` sem o stack local no ar falha. Suba o banco antes (`supabase start` ou
  `db start`, conforme o que o CLI aceitar) e pare no fim.
- RLS habilitado sem policy não libera nada; policy com `using (true)` libera tudo. Revise as
  quatro operações de cada tabela.
- O papel `authenticated` precisa de `grant` explícito nas tabelas; revogar de `anon` sem conceder
  a `authenticated` faz o app autenticado falhar.
- `auth.uid()` só devolve o UUID quando `request.jwt.claims` está definido. Nos testes, defina as
  claims antes de trocar para `authenticated`.
- `create policy` não tem `if not exists`; use `drop policy if exists` antes.
- `alter table ... add constraint` não tem `if not exists`; use o bloco `do` com `pg_constraint`.
- O gatilho deve sobrescrever `updated_at` mesmo quando o cliente manda um valor; se ele usar
  `coalesce(new.updated_at, now())`, o relógio do cliente vence e o sync quebra.
- `categories` usa chave composta. Uma FK simples para `categories(id)` falharia porque o mesmo
  `id` existe para vários donos; a FK tem de ser `(owner_id, id)`.
- O `anon` key é pública, mas não deve ser commitada; no GitHub, use secrets. O `service_role`
  nunca entra em workflow, teste ou APK.
- O projeto gratuito pausa por inatividade. O ping precisa executar uma consulta no Postgres;
  um GET no site ou no health check sem consulta pode não contar.
- O CI de pgTAP baixa imagens do Supabase e pode demorar; não aumente o timeout sem necessidade.
- Não rode `supabase db push` neste branch: não há projeto em nuvem e a migration é para nascer
  local/CI.

## 7. Commits sugeridos

```text
docs(spec): especificar schema remoto e RLS do Supabase          refs #150 #151 #152 #153
chore(supabase): versionar o schema de contas                    refs #150
feat(supabase): aplicar RLS por usuario                          refs #151
feat(supabase): adicionar chaves indices e gatilho de updated_at refs #152
test(supabase): cobrir schema e RLS com pgTAP                    refs #153
ci(supabase): testar migrations e manter o projeto ativo         refs #153
```

## 8. Para a pessoa revisar

- Ler as policies de `supabase/migrations/20261209120100_enable_rls.sql` e confirmar que não há
  `using (true)`, policy para `anon` nem `with check` frouxo.
- Conferir no `supabase/README.md` os comandos locais e o nome dos dois secrets da Action.
- Criar o projeto Supabase de avaliação e configurar `SUPABASE_URL`/`SUPABASE_ANON_KEY` quando o
  M8.17 chegar; até lá, a Action fica sem execução real.
- Se o projeto em nuvem já existir, aplicar as migrations com `supabase link` + `db push` e
  rodar a Action manualmente; registrar a saída no PR.
- Validar que nenhum segredo, URL de projeto ou e-mail real entrou no diff.
