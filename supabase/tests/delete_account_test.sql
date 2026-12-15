begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(15);

insert into auth.users (id, email) values
  ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'delete-a@example.test'),
  ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'delete-b@example.test');

insert into public.profiles (id, display_name) values
  ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'User A'),
  ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'User B');

insert into public.categories (owner_id, id, label) values
  ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'cat-a', 'Alimentação'),
  ('bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb', 'cat-b', 'Transporte');

insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id) values
  ('a1111111-1111-1111-1111-111111111111', 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
   'Mercado A', 1000, now(), 'cat-a'),
  ('b1111111-1111-1111-1111-111111111111', 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb',
   'Mercado B', 2000, now(), 'cat-b');

select ok(
  exists (
    select 1 from pg_proc p
    join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public' and p.proname = 'delete_account'
  ),
  'delete_account exists'
);

select ok(
  (
    select p.prosecdef from pg_proc p
    join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'public' and p.proname = 'delete_account'
  ),
  'delete_account is security definer'
);

select ok(
  has_function_privilege('authenticated', 'public.delete_account()', 'execute'),
  'authenticated can execute delete_account'
);

select ok(
  not has_function_privilege('anon', 'public.delete_account()', 'execute'),
  'anon cannot execute delete_account'
);

set local request.jwt.claims = '{"sub":"aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ select public.delete_account() $$,
  'User A deletes own account'
);

reset role;

select is(
  (select count(*) from auth.users where id = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'),
  0::bigint,
  'User A is gone from auth.users'
);

select is(
  (select count(*) from public.profiles where id = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'),
  0::bigint,
  'User A profile is gone'
);

select is(
  (select count(*) from public.categories where owner_id = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'),
  0::bigint,
  'User A categories are gone'
);

select is(
  (select count(*) from public.expenses where owner_id = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'),
  0::bigint,
  'User A expenses are gone'
);

select is(
  (select count(*) from auth.users where id = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'),
  1::bigint,
  'User B is untouched in auth.users'
);

select is(
  (select count(*) from public.profiles where id = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'),
  1::bigint,
  'User B profile is untouched'
);

select is(
  (select count(*) from public.categories where owner_id = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'),
  1::bigint,
  'User B categories are untouched'
);

select is(
  (select count(*) from public.expenses where owner_id = 'bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb'),
  1::bigint,
  'User B expenses are untouched'
);

set local role anon;

select throws_like(
  $$ select public.delete_account() $$,
  'permission denied%',
  'anon cannot call delete_account'
);

reset role;

set local request.jwt.claims = '{}';
set local role authenticated;

select throws_ok(
  $$ select public.delete_account() $$,
  '28000',
  'not_authenticated',
  'authenticated without a sub claim cannot delete'
);

reset role;

select * from finish();
rollback;
