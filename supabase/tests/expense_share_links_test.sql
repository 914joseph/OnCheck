begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(20);

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'share-owner@example.test'),
  ('22222222-2222-4222-8222-222222222222', 'share-other@example.test');

insert into public.categories (owner_id, id, label, is_default)
values ('11111111-1111-4111-8111-111111111111', 'ALIMENTACAO', 'Alimentação', true);

insert into public.expenses (
  id, owner_id, merchant_name, amount_cents, date, category_id
) values (
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  '11111111-1111-4111-8111-111111111111',
  'Padaria',
  1250,
  now(),
  'ALIMENTACAO'
);

set local role anon;

select throws_ok(
  $$ select public.create_expense_share(
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
       '{"merchant_name":"Padaria"}'::jsonb
     ) $$,
  '42501',
  null,
  'anon cannot create a share'
);

reset role;
set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';
set local role authenticated;

select throws_ok(
  $$ select public.create_expense_share(
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb',
       '{"merchant_name":"Padaria"}'::jsonb
     ) $$,
  '42501',
  null,
  'another account cannot create a share'
);

reset role;
set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ select public.create_expense_share(
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'ccccccccccccccccccccccccccccccccccccccccccc',
       '{"merchant_name":"Padaria","amount_cents":1250,"date":1,"category_label":"Alimentação","has_photo":false}'::jsonb
     ) $$,
  'owner creates a share'
);

select is(
  (select outcome from public.resolve_expense_share('ccccccccccccccccccccccccccccccccccccccccccc')),
  'OPEN',
  'resolve returns the open share'
);

select is(
  (select snapshot ->> 'merchant_name' from public.resolve_expense_share('ccccccccccccccccccccccccccccccccccccccccccc')),
  'Padaria',
  'open share exposes the merchant'
);

select is(
  (select token from public.current_expense_share('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa')),
  'ccccccccccccccccccccccccccccccccccccccccccc',
  'owner reads the active share'
);

select ok(
  (select snapshot ->> 'owner_id' is null from public.resolve_expense_share('ccccccccccccccccccccccccccccccccccccccccccc')),
  'snapshot does not include owner_id'
);

select is(
  (select outcome from public.resolve_expense_share('ddddddddddddddddddddddddddddddddddddddddddd')),
  'NOT_FOUND',
  'unknown token is not found'
);

select lives_ok(
  $$ select public.create_expense_share(
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee',
       '{"merchant_name":"Padaria Nova","amount_cents":1250,"date":1,"category_label":"Alimentação","has_photo":false}'::jsonb
     ) $$,
  'creating again revokes the previous token'
);

select is(
  (select outcome from public.resolve_expense_share('ccccccccccccccccccccccccccccccccccccccccccc')),
  'REVOKED',
  'previous token is revoked'
);

select lives_ok(
  $$ select public.revoke_expense_share('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa') $$,
  'owner revokes the active share'
);

select is(
  (select outcome from public.resolve_expense_share('eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee')),
  'REVOKED',
  'revoked token stays closed'
);

select is(
  (select count(*)::integer from public.current_expense_share('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa')),
  0,
  'revoked share is no longer current'
);

reset role;
set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';
set local role authenticated;

select throws_ok(
  $$ select public.revoke_expense_share('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa') $$,
  '42501',
  null,
  'another account cannot revoke'
);

reset role;
set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ select public.create_expense_share(
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'fffffffffffffffffffffffffffffffffffffffffff',
       '{"merchant_name":"Padaria","amount_cents":1250,"date":1,"category_label":"Alimentação","has_photo":true}'::jsonb
     ) $$,
  'owner creates a share with photo'
);

reset role;

insert into storage.objects (bucket_id, name, owner)
values (
  'shared-receipts',
  'fffffffffffffffffffffffffffffffffffffffffff.jpg',
  '11111111-1111-4111-8111-111111111111'
);

set local role anon;

select throws_ok(
  $$ select token from public.expense_share_links $$,
  '42501',
  null,
  'anon cannot select share links'
);

select is(
  (select count(*)::integer from storage.objects
    where bucket_id = 'shared-receipts'
      and name = 'fffffffffffffffffffffffffffffffffffffffffff.jpg'),
  1,
  'anon reads the active shared photo'
);

reset role;
set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';
set local role authenticated;

select is(
  (select count(*)::integer from storage.objects
    where bucket_id = 'shared-receipts'
      and name = 'fffffffffffffffffffffffffffffffffffffffffff.jpg'),
  1,
  'another account reads the active shared photo'
);

reset role;
set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ select public.revoke_expense_share('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa') $$,
  'owner revokes the photo share'
);

reset role;
set local role anon;

select is(
  (select count(*)::integer from storage.objects
    where bucket_id = 'shared-receipts'
      and name = 'fffffffffffffffffffffffffffffffffffffffffff.jpg'),
  0,
  'anon cannot read the photo after revoke'
);

select * from finish();
rollback;
