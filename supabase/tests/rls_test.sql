begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(32);

-- Create test users in auth.users
insert into auth.users (id, email) values
  ('11111111-1111-1111-1111-111111111111', 'usera@example.test'),
  ('22222222-2222-2222-2222-222222222222', 'userb@example.test');

-- 1. User A creates own profile, category, and expense
set local request.jwt.claims = '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ insert into public.profiles (id, display_name) values ('11111111-1111-1111-1111-111111111111', 'User A') $$,
  'User A can insert own profile'
);

select lives_ok(
  $$ insert into public.categories (owner_id, id, label) values ('11111111-1111-1111-1111-111111111111', 'cat-a', 'Alimentação') $$,
  'User A can insert own category'
);

select lives_ok(
  $$ insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id)
     values ('a1111111-1111-1111-1111-111111111111', '11111111-1111-1111-1111-111111111111', 'Mercado A', 5000, now(), 'cat-a') $$,
  'User A can insert own expense'
);

-- 2. User A can select own profile, category, and expense
select results_eq(
  $$ select id from public.profiles where id = '11111111-1111-1111-1111-111111111111' $$,
  $$ values ('11111111-1111-1111-1111-111111111111'::uuid) $$,
  'User A can select own profile'
);

select results_eq(
  $$ select id from public.categories where owner_id = '11111111-1111-1111-1111-111111111111' $$,
  $$ values ('cat-a'::text) $$,
  'User A can select own category'
);

select results_eq(
  $$ select id from public.expenses where owner_id = '11111111-1111-1111-1111-111111111111' $$,
  $$ values ('a1111111-1111-1111-1111-111111111111'::uuid) $$,
  'User A can select own expense'
);

-- 3. User B cannot see User A data
set local request.jwt.claims = '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}';
set local role authenticated;

select is_empty(
  $$ select * from public.profiles $$,
  'User B sees zero profiles from User A'
);

select is_empty(
  $$ select * from public.categories $$,
  'User B sees zero categories from User A'
);

select is_empty(
  $$ select * from public.expenses $$,
  'User B sees zero expenses from User A'
);

-- 4. User B cannot insert data with owner_id of User A (RLS check 42501)
select throws_ok(
  $$ insert into public.profiles (id, display_name) values ('11111111-1111-1111-1111-111111111111', 'Hack A Profile') $$,
  '42501',
  null,
  'User B cannot insert profile for User A'
);

select throws_ok(
  $$ insert into public.categories (owner_id, id, label) values ('11111111-1111-1111-1111-111111111111', 'cat-hack', 'Hack') $$,
  '42501',
  null,
  'User B cannot insert category for User A'
);

select throws_ok(
  $$ insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id)
     values ('b2222222-2222-2222-2222-222222222222', '11111111-1111-1111-1111-111111111111', 'Hack Expense', 100, now(), 'cat-a') $$,
  '42501',
  null,
  'User B cannot insert expense for User A'
);

-- 5. User B update and delete on User A rows affect zero rows
update public.profiles set display_name = 'Hacked' where id = '11111111-1111-1111-1111-111111111111';
select is_empty(
  $$ select * from public.profiles where display_name = 'Hacked' $$,
  'User B update on User A profile affects zero rows'
);

update public.categories set label = 'Hacked' where id = 'cat-a';
select is_empty(
  $$ select * from public.categories where label = 'Hacked' $$,
  'User B update on User A category affects zero rows'
);

update public.expenses set merchant_name = 'Hacked' where id = 'a1111111-1111-1111-1111-111111111111';
select is_empty(
  $$ select * from public.expenses where merchant_name = 'Hacked' $$,
  'User B update on User A expense affects zero rows'
);

delete from public.expenses where id = 'a1111111-1111-1111-1111-111111111111';
set local request.jwt.claims = '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}';
set local role authenticated;
select results_eq(
  $$ select id from public.expenses where id = 'a1111111-1111-1111-1111-111111111111' $$,
  $$ values ('a1111111-1111-1111-1111-111111111111'::uuid) $$,
  'User B delete on User A expense affected zero rows (expense still exists)'
);
set local request.jwt.claims = '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}';
set local role authenticated;

-- 6. User B can create own category and expense
select lives_ok(
  $$ insert into public.categories (owner_id, id, label) values ('22222222-2222-2222-2222-222222222222', 'cat-b', 'Transporte') $$,
  'User B can insert own category'
);

select lives_ok(
  $$ insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id)
     values ('b2222222-2222-2222-2222-222222222222', '22222222-2222-2222-2222-222222222222', 'Posto B', 12000, now(), 'cat-b') $$,
  'User B can insert own expense'
);

-- 7. User B cannot transfer owner_id on update
select throws_ok(
  $$ update public.expenses set owner_id = '11111111-1111-1111-1111-111111111111' where id = 'b2222222-2222-2222-2222-222222222222' $$,
  '42501',
  null,
  'User B cannot transfer expense owner_id to User A'
);

select throws_ok(
  $$ update public.categories set owner_id = '11111111-1111-1111-1111-111111111111' where id = 'cat-b' $$,
  '42501',
  null,
  'User B cannot transfer category owner_id to User A'
);

-- 8. Anon role tests
set local role anon;

select throws_ok(
  $$ select * from public.profiles $$,
  '42501',
  null,
  'Anon role cannot select profiles'
);

select throws_ok(
  $$ select * from public.categories $$,
  '42501',
  null,
  'Anon role cannot select categories'
);

select throws_ok(
  $$ select * from public.expenses $$,
  '42501',
  null,
  'Anon role cannot select expenses'
);

select throws_ok(
  $$ insert into public.profiles (id, display_name) values ('33333333-3333-3333-3333-333333333333', 'Anon User') $$,
  '42501',
  null,
  'Anon role cannot insert profiles'
);

select throws_ok(
  $$ insert into public.categories (owner_id, id, label) values ('33333333-3333-3333-3333-333333333333', 'cat-anon', 'Anon') $$,
  '42501',
  null,
  'Anon role cannot insert categories'
);

select throws_ok(
  $$ insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id)
     values ('33333333-3333-3333-3333-333333333333', '33333333-3333-3333-3333-333333333333', 'Anon Expense', 500, now(), 'cat-a') $$,
  '42501',
  null,
  'Anon role cannot insert expenses'
);

-- 9. Integrity checks (FK and Unique constraints)
set local request.jwt.claims = '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}';
set local role authenticated;

-- Expense with non-existent category fails FK (23503)
select throws_ok(
  $$ insert into public.expenses (id, owner_id, merchant_name, amount_cents, date, category_id)
     values ('a9999999-9999-9999-9999-999999999999', '11111111-1111-1111-1111-111111111111', 'Invalid Cat', 1000, now(), 'non-existent') $$,
  '23503',
  null,
  'Expense with non-existent category fails FK'
);

-- Duplicate label for same owner fails unique index (23505)
select throws_ok(
  $$ insert into public.categories (owner_id, id, label) values ('11111111-1111-1111-1111-111111111111', 'cat-dup', 'alimentação') $$,
  '23505',
  null,
  'Duplicate label for same owner (case-insensitive) fails unique index'
);

-- Same label for different owner is accepted
set local request.jwt.claims = '{"sub":"22222222-2222-2222-2222-222222222222","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ insert into public.categories (owner_id, id, label) values ('22222222-2222-2222-2222-222222222222', 'cat-b2', 'Alimentação') $$,
  'Same category label for different owner is accepted'
);

-- Category with non-matching owner_id fails RLS (42501)
select throws_ok(
  $$ insert into public.categories (owner_id, id, label) values ('99999999-9999-9999-9999-999999999999', 'cat-orphan', 'Orphan') $$,
  '42501',
  null,
  'Category with non-matching owner_id fails RLS'
);

-- 10. User A update and delete own rows
set local request.jwt.claims = '{"sub":"11111111-1111-1111-1111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ update public.expenses set merchant_name = 'Mercado Updated' where id = 'a1111111-1111-1111-1111-111111111111' $$,
  'User A can update own expense'
);

select lives_ok(
  $$ delete from public.expenses where id = 'a1111111-1111-1111-1111-111111111111' $$,
  'User A can delete own expense'
);

select * from finish();
rollback;
