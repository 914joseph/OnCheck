# Backend Supabase — OnCheck

Este diretório contém o schema remoto do banco de dados PostgreSQL do Supabase, migrations reproduzíveis, políticas de Row Level Security (RLS), índices para sincronização e testes de integração com pgTAP.

## Regra de Ouro

**A migration é a fonte da verdade.**
Nunca altere o schema, tabelas, colunas ou políticas diretamente pelo painel do Supabase em nuvem. Qualquer mudança de banco deve ser criada em `supabase/migrations/` e versionada no Git.

---

## Pré-requisitos

1. **Docker Desktop**: Ativo e rodando localmente (necessário para subir os contêineres do Postgres, Auth e PostgREST).
2. **Node.js**: Versão 20 ou superior (para executar a CLI do Supabase sem necessidade de instalação global).

---

## CLI do Supabase

Utilizamos a CLI do Supabase fixada na versão **3.5.0** via `npx` para garantir reproduzibilidade em qualquer ambiente de desenvolvimento ou CI:

```shell
npx --yes supabase@3.5.0 <comando>
```

---

## Comandos Principais

| Comando | Descrição |
|---|---|
| `npx --yes supabase@3.5.0 start` | Inicia os contêineres locais do Supabase. |
| `npx --yes supabase@3.5.0 stop` | Para os contêineres locais (`--no-backup` descarta o estado). |
| `npx --yes supabase@3.5.0 db reset` | Aplica todas as migrations do zero e reinicia o banco local. |
| `npx --yes supabase@3.5.0 migration list` | Lista as migrations e confirma se foram aplicadas. |
| `npx --yes supabase@3.5.0 migration new <nome>` | Cria um novo arquivo de migration em `supabase/migrations/`. |
| `npx --yes supabase@3.5.0 test db` | Executa a suíte de testes em pgTAP (`supabase/tests/`). |
| `npx --yes supabase@3.5.0 db diff --local` | Compara o banco local rodando com as migrations em arquivo. |

---

## Portas Locais Padrão

- **API REST (PostgREST)**: `http://127.0.0.1:54321`
- **PostgreSQL**: `127.0.0.1:54322` (`postgres://postgres:postgres@127.0.0.1:54322/postgres`)
- **Supabase Studio**: `http://127.0.0.1:54323`

---

## Estrutura de Migrations

1. `20261209120000_create_remote_schema.sql`: Tabelas `profiles`, `categories` e `expenses` espelhando o modelo local Room.
2. `20261209120100_enable_rls.sql`: Ativa RLS e cria as políticas de autorização por usuário (`authenticated`) para `select`, `insert`, `update` e `delete`. Revoga acessos de `anon`.
3. `20261209120200_keys_indexes_updated_at.sql`: Adiciona Foreign Keys (`on delete cascade`/`restrict`), índice de unicidade de rótulo `categories_owner_label_unique`, índices compostos `(owner_id, updated_at)` e gatilho `set_updated_at()`.
4. `20261214120000_avatars_bucket.sql`: Bucket privado `avatars` (JPEG, até 512 KB) e policies de `select`, `insert` e `delete` na pasta `<uid>/`. Não há policy de `update`: a foto nova usa outro caminho.
5. `20261218120000_family_schema.sql`: Tabelas da família (`families`, `family_members`, `family_invites`, `shared_expenses`, `shared_expense_cycles`, `shares`, `payments`), FKs e o gatilho `set_updated_at()`.
6. `20261218120100_family_rls.sql`: RLS por membro ativo. As funções ficam no schema `private`, fora da API, para a policy de `family_members` não consultar a própria tabela com o RLS do chamador.
7. `20261218190000_family_invite_rpc.sql`: Coluna `inviter_name` e a função `resolve_family_invite`, para quem ainda não é membro ler um código sem `select` na tabela.
8. `20261220120000_receipts_bucket.sql`: Bucket privado `receipts` (JPEG, até 2 MB) e policies de `select`, `insert` e `delete` para membro ativo da família da pasta `<familyId>/`. Não há policy de `update`.
9. `20261220130000_families_select_creator.sql`: O criador lê a própria família antes da linha de dono. O upsert do PostgREST devolve a linha, e sem isso a publicação para o Storage falha.
10. `20261220140000_family_members_select_self.sql`: Cada pessoa lê a própria linha de membro. O upsert do dono usa `ON CONFLICT` e precisa enxergar essa linha antes de `is_family_member` valer.
11. `20261220150000_families_update_creator.sql`: O criador atualiza a família que já publicou, mesmo antes da linha de dono. Sem isso, a nova tentativa de envio do comprovante falha no `UPDATE`.
12. `20261220160000_family_members_owner_upsert.sql`: O criador republica a própria linha de dono. O upsert confere o `INSERT` mesmo quando a linha já existe; a unicidade `(family_id, user_id)` impede a segunda linha.
13. `20261221120000_recurring_expense_cycles.sql`: Status da recorrência, lista de quem pode registrar e a função `generate_recurring_expense_cycles`, agendada todo dia às 03:15 UTC pelo `pg_cron` (incluso no plano gratuito). A competência usa `America/Sao_Paulo`.
14. `20261222100000_expense_share_links.sql`: Link da nota com token opaco, validade de 7 dias, instantâneo e bucket privado `shared-receipts`. `anon` resolve o token e lê a foto só enquanto o link está ativo.
15. `20261222110000_current_expense_share_columns.sql`: Qualifica `expires_at` em `current_expense_share`. Sem isso, o Postgres recusa a função com coluna ambígua e o detalhe não lê o link ativo.
16. `20261222120000_shared_receipts_anon_read.sql`: A leitura da foto compartilhada passa por `private.shared_receipt_is_readable`. Sem isso, `anon` e a outra conta recebiam 403, porque a policy consultava `expense_share_links` sem `SELECT` para esses papéis.
17. `20261224120000_event_family_schema.sql`: Tabelas do evento da família (`event_series`, `event_editions`, `event_stages`, `event_limits`, `event_links`, `event_contributions`). Série pessoal não entra.
18. `20261224120100_event_family_rls.sql`: RLS por membro ativo da família da série. `anon` não lê.
19. `20261224120200_event_receipts_bucket.sql`: Foto do recibo incluída no evento da família. Tabela `event_expense_photos` (instantâneo e dono), bucket privado `event-receipts` e o gatilho `event_member_left`: quando alguém sai ou é removido, o servidor desfaz os vínculos das despesas dessa pessoa e revoga as fotos dela. Sem isso, incluir uma nota em evento da família falha ao publicar a foto, e quem saiu continuava com a foto visível.
20. `20270101120000_event_stage_shared_expense_pointer.sql`: Tira a FK de `event_stages.shared_expense_id` para `shared_expenses`. A despesa compartilhada ainda fica só no Room; com a FK, o upsert da etapa falhava e a edição, o vínculo e a foto do evento da família não chegavam ao remoto.

---

## Row Level Security (RLS) e Isolamento de Dados

O RLS é a barreira de autorização do backend.
- Cada tabela possui RLS ativado (`alter table ... enable row level security`).
- O papel `authenticated` possui 4 políticas por tabela (`select`, `insert`, `update`, `delete`).
- Apenas linhas com `owner_id = (select auth.uid())` (ou `id = (select auth.uid())` para `profiles`) são acessíveis.
- Nas tabelas da família, quem lê e escreve é membro ativo. O criador também lê a família que criou, antes de existir a linha de dono. Dono e admin editam a família; só o dono apaga. Um estranho não vê a família dos outros.
- O papel `anon` não lê tabelas (`42501`). No link da nota, `anon` só executa `resolve_expense_share` e lê o objeto `shared-receipts/<token>.jpg` enquanto o link está ativo.

### Conferência Manual no SQL

Para validar o RLS manualmente via `psql` / `npx --yes supabase@3.5.0 db reset`:

```sql
-- Em um psql conectado a 127.0.0.1:54322/postgres como postgres:
begin;
-- Simular usuário Authenticated A:
set local request.jwt.claims = '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}';
set local role authenticated;
insert into public.profiles (id, display_name) values ('11111111-1111-1111-1111-111111111111', 'User A');

-- Simular usuário Authenticated B:
set local request.jwt.claims = '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}';
set local role authenticated;
select * from public.profiles; -- Retorna 0 linhas (não enxerga User A)

-- Simular usuário Anonymous:
set local role anon;
select * from public.profiles; -- Retorna erro de permissão (42501)
rollback;
```

---

## Coleta Incremental e Desempenho

A consulta de sincronização incremental executada pelo app é:

```sql
select *
from public.expenses
where owner_id = auth.uid()
  and updated_at > $1
order by updated_at;
```

O índice `expenses_owner_updated_at_idx` em `(owner_id, updated_at)` garante a aceleração dessa busca. Para verificar o plano de execução:

```sql
set enable_seqscan = off;
explain (analyze, buffers)
select *
from public.expenses
where owner_id = '11111111-1111-1111-1111-111111111111'
  and updated_at > now() - interval '1 day'
order by updated_at;
```

A saída deve indicar `Index Scan using expenses_owner_updated_at_idx`.

---

## Testes pgTAP e CI

Os testes automatizados do banco ficam em `supabase/tests/`:
- `schema_test.sql`: Valida presença de tabelas, tipos, chaves, índices, RLS habilitado e funcionamento do gatilho `set_updated_at`.
- `rls_test.sql`: Valida o isolamento de leitura e escrita entre múltiplos usuários e papéis (`authenticated`, `anon`).

Para executar localmente:

```shell
npx --yes supabase@3.5.0 start
npx --yes supabase@3.5.0 test db
```

O workflow do GitHub Actions `.github/workflows/supabase-tests.yml` roda a cada PR e push em `main` contendo alterações na pasta `supabase/`.

---

## Manutenção do Projeto Remoto (Keep-Alive)

Projetos Supabase no plano gratuito pausam automaticamente após 7 dias sem atividade. Para evitar
essa pausa, o workflow `.github/workflows/supabase-keep-alive.yml` roda a cada 3 dias (03:00 UTC,
meia-noite em Brasília) e também aceita disparo manual:

1. Ele chama `GET /auth/v1/health` e exige HTTP 200.
2. Ele consulta `profiles?select=id&limit=1` no PostgREST. A RLS responde 401/403 para o papel
   anônimo; a consulta chega ao Postgres e conta como atividade do projeto.
3. Configure os secrets no repositório do GitHub (em **Settings > Secrets and variables > Actions**):
   - `SUPABASE_URL`: A URL do projeto Supabase de avaliação (ex: `https://xxxx.supabase.co`).
   - `SUPABASE_ANON_KEY`: A chave pública `anon`/publishable do projeto.

> [!CAUTION]
> NUNCA coloque a chave `service_role` ou credenciais administrativas no repositório, em workflows ou no APK. Apenas a chave `anon` pública é permitida nos Secrets.
