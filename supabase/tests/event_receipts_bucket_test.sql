begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(30);

-- Bucket privado, JPEG de até 2 MB, como o bucket dos comprovantes.

select is(
  (select public from storage.buckets where id = 'event-receipts'),
  false,
  'event-receipts bucket is private'
);

select is(
  (select file_size_limit from storage.buckets where id = 'event-receipts'),
  2097152::bigint,
  'event-receipts bucket limits the file size'
);

select is(
  (select allowed_mime_types from storage.buckets where id = 'event-receipts'),
  array['image/jpeg']::text[],
  'event-receipts bucket accepts only jpeg'
);

select ok(
  not exists (
    select 1 from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname like 'event_receipts_update%'
  ),
  'event-receipts bucket has no update policy'
);

select ok(
  not exists (
    select 1 from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname like 'event_receipts_%'
      and roles::text like '%anon%'
  ),
  'event-receipts policies are not granted to anon'
);

select is(
  (select relrowsecurity from pg_class where relname = 'event_expense_photos'),
  true,
  'event_expense_photos has row level security'
);

select ok(
  not exists (
    select 1 from information_schema.role_table_grants
    where grantee = 'anon' and table_name = 'event_expense_photos'
  ),
  'anon has no grant on event_expense_photos'
);

-- A lógica que a policy do bucket usa: só conta a foto da despesa incluída nesta família.

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'photo-owner@example.test'),
  ('22222222-2222-4222-8222-222222222222', 'photo-member@example.test'),
  ('33333333-3333-4333-8333-333333333333', 'photo-other@example.test'),
  ('44444444-4444-4444-8444-444444444444', 'photo-stranger@example.test');

insert into public.families (id, name, creator_id)
values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111');

insert into public.family_members (id, family_id, user_id, role, status) values
  (
    'c1111111-1111-4111-8111-111111111111',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    '11111111-1111-4111-8111-111111111111',
    'OWNER', 'ACTIVE'
  );

insert into public.family_members (id, family_id, user_id, role, status) values
  (
    'c2222222-2222-4222-8222-222222222222',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    '22222222-2222-4222-8222-222222222222',
    'MEMBER', 'ACTIVE'
  );

insert into public.family_members (id, family_id, user_id, role, status) values
  (
    'c3333333-3333-4333-8333-333333333333',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    '33333333-3333-4333-8333-333333333333',
    'ADMIN', 'ACTIVE'
  );

insert into public.event_series (id, name, scope, family_id, recurrence)
values (
  'e1111111-1111-4111-8111-111111111111',
  'Churrasco', 'FAMILIA',
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  'UNICA'
);

insert into public.event_editions (id, series_id, starts_at, ends_at, status)
values (
  'd1111111-1111-4111-8111-111111111111',
  'e1111111-1111-4111-8111-111111111111',
  now(), now(), 'PLANEJANDO'
);

-- b1 é do dono, b2 do membro, b3 do admin. b4 é do membro, mas nunca chegou a ter foto.
insert into public.event_links (expense_id, edition_id) values
  ('b1111111-1111-4111-8111-111111111111', 'd1111111-1111-4111-8111-111111111111'),
  ('b2222222-2222-4222-8222-222222222222', 'd1111111-1111-4111-8111-111111111111'),
  ('b3333333-3333-4333-8333-333333333333', 'd1111111-1111-4111-8111-111111111111'),
  ('b4444444-4444-4444-8444-444444444444', 'd1111111-1111-4111-8111-111111111111');

insert into public.event_expense_photos (
  expense_id, family_id, edition_id, owner_user_id, photo_path, merchant_name, amount_cents, date
)
select
  photo.expense_id,
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
  'd1111111-1111-4111-8111-111111111111'::uuid,
  photo.owner_user_id,
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa/' || photo.expense_id::text || '.jpg',
  photo.merchant_name,
  photo.amount_cents,
  now()
from (values
  (
    'b1111111-1111-4111-8111-111111111111'::uuid,
    '11111111-1111-4111-8111-111111111111'::uuid,
    'Padaria',
    1250::bigint
  ),
  (
    'b2222222-2222-4222-8222-222222222222'::uuid,
    '22222222-2222-4222-8222-222222222222'::uuid,
    'Açougue',
    4800::bigint
  ),
  (
    'b3333333-3333-4333-8333-333333333333'::uuid,
    '33333333-3333-4333-8333-333333333333'::uuid,
    'Mercado',
    990::bigint
  )
) as photo (expense_id, owner_user_id, merchant_name, amount_cents);

-- A despesa de b4 existe no servidor por causa da sincronização das despesas.
insert into public.categories (owner_id, id, label)
values ('22222222-2222-4222-8222-222222222222', 'cat-1', 'Mercado');

insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id)
values (
  'b4444444-4444-4444-8444-444444444444',
  '22222222-2222-4222-8222-222222222222',
  'Feira', 1500, now(), 'cat-1'
);

select throws_ok(
  $$ insert into public.event_expense_photos (
       expense_id, family_id, edition_id, merchant_name, amount_cents, date
     ) values (
       'b5555555-5555-4555-8555-555555555555',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'd1111111-1111-4111-8111-111111111111',
       'Sem dono', 10, now()
     ) $$,
  '23502',
  null,
  'an event photo row must say whose expense it is'
);

select is(
  private.event_photo_is_included(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b1111111-1111-4111-8111-111111111111'
  ),
  true,
  'an expense included in the family event has its photo allowed'
);

select is(
  private.event_photo_is_included(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b9999999-9999-4999-8999-999999999999'
  ),
  false,
  'an expense that was never included does not release a photo'
);

select is(
  private.event_photo_is_included(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'nao-e-um-uuid'
  ),
  false,
  'a guessed file name that is not a uuid is refused instead of failing'
);

-- Quem está fora da família não lê a linha, mesmo com o id.

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';
set local role authenticated;

select is_empty(
  $$ select expense_id from public.event_expense_photos $$,
  'someone outside the family cannot read the event photo row'
);

select throws_ok(
  $$ insert into public.event_expense_photos (
       expense_id, family_id, edition_id, owner_user_id, merchant_name, amount_cents, date
     ) values (
       'b6666666-6666-4666-8666-666666666666',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'd1111111-1111-4111-8111-111111111111',
       '44444444-4444-4444-8444-444444444444',
       'Intruso', 10, now()
     ) $$,
  '42501',
  null,
  'someone outside the family cannot publish an event photo row'
);

-- Membro comum: publica a própria linha, não a dos outros, e não apaga a dos outros.

set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';

select is(
  (select count(*) from public.event_expense_photos),
  3::bigint,
  'a member reads every photo row of the family event'
);

select throws_ok(
  $$ insert into public.event_expense_photos (
       expense_id, family_id, edition_id, owner_user_id, merchant_name, amount_cents, date
     ) values (
       'b7777777-7777-4777-8777-777777777777',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'd1111111-1111-4111-8111-111111111111',
       '11111111-1111-4111-8111-111111111111',
       'No nome do outro', 10, now()
     ) $$,
  '42501',
  null,
  'a member cannot publish a photo row as another member'
);

select lives_ok(
  $$ delete from public.event_expense_photos where expense_id = 'b1111111-1111-4111-8111-111111111111' $$,
  'deleting another member''s row does not fail'
);

select is(
  (select deleted_at is null from public.event_expense_photos
    where expense_id = 'b1111111-1111-4111-8111-111111111111'),
  true,
  'another member''s photo row is still there'
);

select is(
  private.event_photo_can_delete(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b2222222-2222-4222-8222-222222222222'
  ),
  true,
  'a member can delete the photo of their own expense'
);

select is(
  private.event_photo_can_delete(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b3333333-3333-4333-8333-333333333333'
  ),
  false,
  'a member cannot delete the photo of a member who is still in the family'
);

-- O dono remove o membro: os vínculos e as fotos das despesas dele são desfeitos no servidor,
-- inclusive o da despesa que nunca teve foto. O do dono e o do admin ficam.

set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';

select lives_ok(
  $$ update public.family_members
       set status = 'LEFT'
     where id = 'c2222222-2222-4222-8222-222222222222' $$,
  'the owner removes the member'
);

select results_eq(
  $$ select expense_id::text from public.event_expense_photos where deleted_at is not null $$,
  $$ values ('b2222222-2222-4222-8222-222222222222'::text) $$,
  'only the photo of the removed member is revoked'
);

select results_eq(
  $$ select expense_id::text from public.event_links where deleted_at is not null order by 1 $$,
  $$ values
     ('b2222222-2222-4222-8222-222222222222'::text),
     ('b4444444-4444-4444-8444-444444444444'::text)
    order by 1 $$,
  'the links of the removed member''s expenses are undone'
);

select is(
  (select count(*) from public.event_expense_photos
    where deleted_at is null and owner_user_id <> '22222222-2222-4222-8222-222222222222'::uuid),
  2::bigint,
  'the photos of the members who stayed keep releasing their photos'
);

-- A despesa é pessoal: o dono não a vê (RLS). Confere sem papel.
reset role;

select is(
  (select count(*) from public.expenses where id = 'b4444444-4444-4444-8444-444444444444'),
  1::bigint,
  'the expense of the removed member is not touched'
);

set local role authenticated;

select is(
  private.event_photo_is_included(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b2222222-2222-4222-8222-222222222222'
  ),
  false,
  'the photo of who left no longer opens, even for the ones who stayed'
);

select is(
  private.event_photo_can_delete(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b2222222-2222-4222-8222-222222222222'
  ),
  true,
  'a member who stayed can delete the revoked object from the bucket'
);

-- Troca de papel não é saída: a foto do admin continua liberada.

select lives_ok(
  $$ update public.family_members
       set role = 'MEMBER'
     where id = 'c3333333-3333-4333-8333-333333333333' $$,
  'the owner demotes the admin'
);

select is(
  private.event_photo_is_included(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b3333333-3333-4333-8333-333333333333'
  ),
  true,
  'changing a role does not revoke photos'
);

-- Quem sai entra de novo: o que foi desfeito não volta sozinho.

select lives_ok(
  $$ update public.family_members
       set status = 'ACTIVE'
     where id = 'c2222222-2222-4222-8222-222222222222' $$,
  'the owner lets the member back in'
);

select is(
  private.event_photo_is_included(
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid,
    'b2222222-2222-4222-8222-222222222222'
  ),
  false,
  'coming back does not restore the undone link'
);

select * from finish();
rollback;
