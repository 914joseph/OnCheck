-- Link da nota: token opaco, validade de 7 dias e instantâneo com lista fechada.
-- anon não lê a tabela. A visualização passa só por resolve_expense_share.

create table if not exists public.expense_share_links (
  id uuid primary key default gen_random_uuid(),
  expense_id uuid not null references public.expenses (id) on delete cascade,
  owner_id uuid not null references auth.users (id) on delete cascade,
  token text not null,
  snapshot jsonb not null,
  expires_at timestamptz not null,
  revoked_at timestamptz,
  created_at timestamptz not null default now(),
  constraint expense_share_links_token_format check (token ~ '^[A-Za-z0-9_-]{43}$'),
  constraint expense_share_links_snapshot_object check (jsonb_typeof(snapshot) = 'object')
);

create unique index if not exists expense_share_links_token_key
  on public.expense_share_links (token);

create unique index if not exists expense_share_links_one_active
  on public.expense_share_links (expense_id)
  where revoked_at is null;

create index if not exists expense_share_links_owner_id_idx
  on public.expense_share_links (owner_id);

alter table public.expense_share_links enable row level security;

revoke all on public.expense_share_links from anon, public;
grant select on public.expense_share_links to authenticated;

drop policy if exists expense_share_links_select_own on public.expense_share_links;
create policy expense_share_links_select_own on public.expense_share_links
  for select to authenticated
  using ((select auth.uid()) = owner_id);

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('shared-receipts', 'shared-receipts', false, 2097152, array['image/jpeg'])
on conflict (id) do update
set
  public = false,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists shared_receipts_insert_own on storage.objects;
create policy shared_receipts_insert_own on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'shared-receipts'
    and name ~ '^[A-Za-z0-9_-]{43}\.jpg$'
  );

drop policy if exists shared_receipts_select_active on storage.objects;
create policy shared_receipts_select_active on storage.objects
  for select to anon, authenticated
  using (
    bucket_id = 'shared-receipts'
    and exists (
      select 1
      from public.expense_share_links share
      where share.token = regexp_replace(name, '\.jpg$', '')
        and share.revoked_at is null
        and share.expires_at > now()
        and coalesce((share.snapshot ->> 'has_photo')::boolean, false)
    )
  );

drop policy if exists shared_receipts_delete_own on storage.objects;
create policy shared_receipts_delete_own on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'shared-receipts'
    and owner = (select auth.uid())
  );

create or replace function public.create_expense_share(
  p_expense_id uuid,
  p_token text,
  p_snapshot jsonb
)
returns table (
  token text,
  expires_at timestamptz,
  created_at timestamptz
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  expense public.expenses%rowtype;
  previous public.expense_share_links%rowtype;
  new_expires timestamptz := pg_catalog.now() + interval '7 days';
  new_created timestamptz := pg_catalog.now();
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = '28000';
  end if;
  if p_token is null or p_token !~ '^[A-Za-z0-9_-]{43}$' then
    raise exception 'invalid_token' using errcode = '22023';
  end if;
  if p_snapshot is null or jsonb_typeof(p_snapshot) <> 'object' then
    raise exception 'invalid_snapshot' using errcode = '22023';
  end if;
  if p_snapshot ? 'owner_id' or p_snapshot ? 'expense_id' or p_snapshot ? 'id' then
    raise exception 'invalid_snapshot' using errcode = '22023';
  end if;

  select * into expense
  from public.expenses
  where id = p_expense_id and deleted_at is null
  for update;

  if not found or expense.owner_id <> uid then
    raise exception 'not_owner' using errcode = '42501';
  end if;

  select * into previous
  from public.expense_share_links
  where expense_id = p_expense_id and revoked_at is null
  for update;

  if found then
    update public.expense_share_links
      set revoked_at = pg_catalog.now()
      where id = previous.id;
  end if;

  insert into public.expense_share_links (
    expense_id, owner_id, token, snapshot, expires_at, created_at
  ) values (
    p_expense_id, uid, p_token, p_snapshot, new_expires, new_created
  );

  token := p_token;
  expires_at := new_expires;
  created_at := new_created;
  return next;
end;
$$;

create or replace function public.revoke_expense_share(p_expense_id uuid)
returns table (
  token text
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  expense public.expenses%rowtype;
  active public.expense_share_links%rowtype;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = '28000';
  end if;

  select * into expense
  from public.expenses
  where id = p_expense_id
  for update;

  if not found or expense.owner_id <> uid then
    raise exception 'not_owner' using errcode = '42501';
  end if;

  select * into active
  from public.expense_share_links
  where expense_id = p_expense_id and revoked_at is null
  for update;

  if not found then
    return;
  end if;

  update public.expense_share_links
    set revoked_at = pg_catalog.now()
    where id = active.id;

  token := active.token;
  return next;
end;
$$;

create or replace function public.current_expense_share(p_expense_id uuid)
returns table (
  token text,
  expires_at timestamptz,
  created_at timestamptz
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  expense public.expenses%rowtype;
  active public.expense_share_links%rowtype;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = '28000';
  end if;

  select * into expense
  from public.expenses
  where id = p_expense_id and deleted_at is null;

  if not found or expense.owner_id <> uid then
    raise exception 'not_owner' using errcode = '42501';
  end if;

  select * into active
  from public.expense_share_links
  where expense_share_links.expense_id = p_expense_id
    and expense_share_links.revoked_at is null
    and expense_share_links.expires_at > pg_catalog.now();

  if not found then
    return;
  end if;

  token := active.token;
  expires_at := active.expires_at;
  created_at := active.created_at;
  return next;
end;
$$;

create or replace function public.resolve_expense_share(p_token text)
returns table (
  outcome text,
  token text,
  expires_at timestamptz,
  snapshot jsonb
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  share public.expense_share_links%rowtype;
begin
  outcome := 'NOT_FOUND';
  token := null;
  expires_at := null;
  snapshot := null;

  if p_token is null or p_token !~ '^[A-Za-z0-9_-]{43}$' then
    return next;
    return;
  end if;

  select * into share
  from public.expense_share_links
  where expense_share_links.token = p_token;

  if not found then
    return next;
    return;
  end if;

  if share.revoked_at is not null then
    outcome := 'REVOKED';
    return next;
    return;
  end if;

  if share.expires_at <= pg_catalog.now() then
    outcome := 'EXPIRED';
    return next;
    return;
  end if;

  outcome := 'OPEN';
  token := share.token;
  expires_at := share.expires_at;
  snapshot := share.snapshot;
  return next;
end;
$$;

revoke all on function public.create_expense_share(uuid, text, jsonb) from public, anon;
revoke all on function public.revoke_expense_share(uuid) from public, anon;
revoke all on function public.current_expense_share(uuid) from public, anon;
revoke all on function public.resolve_expense_share(text) from public;
grant execute on function public.create_expense_share(uuid, text, jsonb) to authenticated;
grant execute on function public.revoke_expense_share(uuid) to authenticated;
grant execute on function public.current_expense_share(uuid) to authenticated;
grant execute on function public.resolve_expense_share(text) to anon, authenticated;
