-- Foto do recibo no evento da família. A foto só sai do aparelho quando a despesa é incluída
-- numa edição da família (event_links). Esta tabela guarda o instantâneo mínimo que o outro
-- membro vê: estabelecimento, valor, data e o caminho da foto. A despesa em si não vem.
-- Estar na mesma família não basta: a policy do bucket exige a linha aqui.
--
-- owner_user_id diz de quem é a foto. Sem ele, o servidor não saberia desfazer os vínculos de
-- quem foi removido: quem saiu deixou de ser membro e o RLS não o deixa apagar nada.

create table if not exists public.event_expense_photos (
  expense_id uuid primary key,
  family_id uuid not null references public.families (id) on delete cascade,
  edition_id uuid not null references public.event_editions (id) on delete cascade,
  owner_user_id uuid not null references auth.users (id) on delete cascade,
  photo_path text,
  merchant_name text not null,
  amount_cents bigint not null check (amount_cents >= 0),
  date timestamptz not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz
);

create index if not exists event_expense_photos_family_updated_at_idx
  on public.event_expense_photos (family_id, updated_at);
create index if not exists event_expense_photos_edition_updated_at_idx
  on public.event_expense_photos (edition_id, updated_at);
create index if not exists event_expense_photos_owner_idx
  on public.event_expense_photos (family_id, owner_user_id) where deleted_at is null;

drop trigger if exists set_event_expense_photos_updated_at on public.event_expense_photos;
create trigger set_event_expense_photos_updated_at
  before insert or update on public.event_expense_photos
  for each row execute function public.set_updated_at();

-- Quem sai ou é removido perde os vínculos das próprias despesas nas edições da família, e as
-- fotos deixam de ser liberadas na hora. A linha não é apagada aqui: ela é o aviso para os
-- membros que ficarem apagarem o objeto do Storage na próxima sincronização (policy de delete).
-- A despesa, que é pessoal, não é tocada.
create or replace function private.event_member_left()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if old.status = 'ACTIVE' and new.status = 'LEFT' then
    with removed as (
      update public.event_expense_photos
         set deleted_at = now(), updated_at = now()
       where family_id = old.family_id
         and owner_user_id = old.user_id
         and deleted_at is null
      returning expense_id
    )
    update public.event_links
       set deleted_at = now(), updated_at = now()
     where deleted_at is null
       and edition_id in (
         select edition.id from public.event_editions edition
         inner join public.event_series series on series.id = edition.series_id
         where series.family_id = old.family_id
       )
       and (
         expense_id in (select expense_id from removed)
         or expense_id in (select id from public.expenses where owner_id = old.user_id)
       );
  end if;
  return new;
end;
$$;

revoke all on function private.event_member_left() from public, anon, authenticated;

drop trigger if exists event_member_left on public.family_members;
create trigger event_member_left
  after update of status on public.family_members
  for each row execute function private.event_member_left();

-- Security definer para a policy do Storage ler a tabela sem depender do SELECT do papel
-- (mesma razão de shared_receipt_is_readable). Compara como texto: um nome de arquivo
-- adivinhado que não é uuid dá "não incluído", e não um erro de conversão.
create or replace function private.event_photo_is_included(
  target_family uuid,
  target_expense text
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.event_expense_photos
    where family_id = target_family
      and expense_id::text = target_expense
      and deleted_at is null
  );
$$;

revoke all on function private.event_photo_is_included(uuid, text) from public, anon;
grant execute on function private.event_photo_is_included(uuid, text) to authenticated;

-- Cada um apaga a própria foto. A linha já desfeita (de quem saiu) pode ser apagada por
-- qualquer membro: é assim que o objeto sai do bucket depois que o dono deixou a família.
create or replace function private.event_photo_can_delete(
  target_family uuid,
  target_expense text
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.event_expense_photos
    where family_id = target_family
      and expense_id::text = target_expense
      and (deleted_at is not null or owner_user_id = (select auth.uid()))
  );
$$;

revoke all on function private.event_photo_can_delete(uuid, text) from public, anon;
grant execute on function private.event_photo_can_delete(uuid, text) to authenticated;

alter table public.event_expense_photos enable row level security;

revoke all on table public.event_expense_photos from anon, authenticated;
grant select, insert, update, delete on table public.event_expense_photos to authenticated;

-- Membro lê tudo da família, inclusive a linha já desfeita, que ele precisa apagar. Só escreve
-- a própria linha, e só apaga a própria ou a já desfeita.
drop policy if exists event_expense_photos_select_member on public.event_expense_photos;
create policy event_expense_photos_select_member on public.event_expense_photos
  for select to authenticated
  using (private.is_family_member(family_id));

drop policy if exists event_expense_photos_insert_member on public.event_expense_photos;
create policy event_expense_photos_insert_member on public.event_expense_photos
  for insert to authenticated
  with check (
    private.is_family_member(family_id)
    and owner_user_id = (select auth.uid())
  );

drop policy if exists event_expense_photos_update_member on public.event_expense_photos;
create policy event_expense_photos_update_member on public.event_expense_photos
  for update to authenticated
  using (
    private.is_family_member(family_id)
    and owner_user_id = (select auth.uid())
  )
  with check (
    private.is_family_member(family_id)
    and owner_user_id = (select auth.uid())
  );

drop policy if exists event_expense_photos_delete_member on public.event_expense_photos;
create policy event_expense_photos_delete_member on public.event_expense_photos
  for delete to authenticated
  using (private.event_photo_can_delete(family_id, expense_id::text));

-- Bucket privado dos recibos incluídos no evento da família. Cada objeto fica em
-- <familyId>/<expenseId>.jpg. Sem policy de update: o objeto nasce com o vínculo e sai com ele.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('event-receipts', 'event-receipts', false, 2097152, array['image/jpeg'])
on conflict (id) do update
set
  public = false,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists event_receipts_select_member on storage.objects;
create policy event_receipts_select_member on storage.objects
  for select to authenticated
  using (
    bucket_id = 'event-receipts'
    and (storage.foldername(name))[1] ~ '^[0-9a-fA-F-]{36}$'
    and private.is_family_member(((storage.foldername(name))[1])::uuid)
    and private.event_photo_is_included(
      ((storage.foldername(name))[1])::uuid,
      split_part(storage.filename(name), '.', 1)
    )
  );

drop policy if exists event_receipts_insert_member on storage.objects;
create policy event_receipts_insert_member on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'event-receipts'
    and (storage.foldername(name))[1] ~ '^[0-9a-fA-F-]{36}$'
    and private.is_family_member(((storage.foldername(name))[1])::uuid)
    and private.event_photo_is_included(
      ((storage.foldername(name))[1])::uuid,
      split_part(storage.filename(name), '.', 1)
    )
  );

-- Apagar aceita também a linha já desfeita: senão o objeto de quem saiu ficaria no bucket
-- para sempre, sem ninguém autorizado a removê-lo. A linha ativa de outro membro, não.
drop policy if exists event_receipts_delete_member on storage.objects;
create policy event_receipts_delete_member on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'event-receipts'
    and (storage.foldername(name))[1] ~ '^[0-9a-fA-F-]{36}$'
    and private.is_family_member(((storage.foldername(name))[1])::uuid)
    and private.event_photo_can_delete(
      ((storage.foldername(name))[1])::uuid,
      split_part(storage.filename(name), '.', 1)
    )
  );
