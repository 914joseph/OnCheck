begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(28);

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'family-owner@example.test'),
  ('22222222-2222-4222-8222-222222222222', 'family-admin@example.test'),
  ('33333333-3333-4333-8333-333333333333', 'family-member@example.test'),
  ('44444444-4444-4444-8444-444444444444', 'family-stranger@example.test');

set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ insert into public.families (id, name, creator_id)
     values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111') $$,
  'owner can create a family'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c1111111-1111-4111-8111-111111111111',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       '11111111-1111-4111-8111-111111111111',
       'OWNER', 'ACTIVE'
     ) $$,
  'creator becomes the owner'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c2222222-2222-4222-8222-222222222222',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       '22222222-2222-4222-8222-222222222222',
       'ADMIN', 'ACTIVE'
     ) $$,
  'owner can add an admin'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c3333333-3333-4333-8333-333333333333',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       '33333333-3333-4333-8333-333333333333',
       'MEMBER', 'ACTIVE'
     ) $$,
  'owner can add a member'
);

select results_eq(
  $$ select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  $$ values ('Casa'::text) $$,
  'owner can read the family'
);

select lives_ok(
  $$ insert into public.shared_expenses (
       id, family_id, title, amount_cents, recurrence, registration_mode,
       recording_permission, split_method, created_by
     ) values (
       'd1111111-1111-4111-8111-111111111111',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'Aluguel', 100000, 'ONCE', 'ONE_PAYS_FOR_ALL', 'ALL_MEMBERS', 'EQUAL',
       '11111111-1111-4111-8111-111111111111'
     ) $$,
  'owner can create a shared expense'
);

select lives_ok(
  $$ insert into public.shared_expense_cycles (
       id, shared_expense_id, competence_year, competence_month, due_at, status
     ) values (
       'e1111111-1111-4111-8111-111111111111',
       'd1111111-1111-4111-8111-111111111111',
       2026, 12, now() + interval '5 days', 'OPEN'
     ) $$,
  'owner can create a cycle'
);

select lives_ok(
  $$ insert into public.family_invites (id, family_id, code, expires_at, created_by, status)
     values (
       'ab111111-1111-4111-8111-111111111111',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'Casa12', now() + interval '7 days',
       '11111111-1111-4111-8111-111111111111', 'PENDING'
     ) $$,
  'owner can create an invite'
);

set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ update public.families set name = 'Casa Azul' where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  'admin can rename the family'
);

select is(
  (select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'),
  'Casa Azul',
  'admin sees the new name'
);

delete from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
select is(
  (select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'),
  'Casa Azul',
  'admin cannot delete the family'
);

select throws_ok(
  $$ update public.family_members set role = 'ADMIN'
     where id = 'c3333333-3333-4333-8333-333333333333' $$,
  '42501',
  null,
  'admin cannot promote a member'
);

set local request.jwt.claims = '{"sub":"33333333-3333-4333-8333-333333333333","role":"authenticated"}';
set local role authenticated;

select results_eq(
  $$ select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  $$ values ('Casa Azul'::text) $$,
  'member can read the family'
);

update public.families set name = 'Hack' where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
select is(
  (select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'),
  'Casa Azul',
  'member cannot rename the family'
);

select throws_ok(
  $$ insert into public.family_invites (id, family_id, code, expires_at, created_by, status)
     values (
       'ab222222-2222-4222-8222-222222222222',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'Outro1', now() + interval '7 days',
       '33333333-3333-4333-8333-333333333333', 'PENDING'
     ) $$,
  '42501',
  null,
  'member cannot create an invite'
);

select lives_ok(
  $$ insert into public.payments (id, cycle_id, member_id, amount_cents, paid_at)
     values (
       'f3333333-3333-4333-8333-333333333333',
       'e1111111-1111-4111-8111-111111111111',
       'c3333333-3333-4333-8333-333333333333',
       1000, now()
     ) $$,
  'member can record a payment for their own row'
);

select throws_ok(
  $$ insert into public.payments (id, cycle_id, member_id, amount_cents, paid_at)
     values (
       'f1111111-1111-4111-8111-111111111111',
       'e1111111-1111-4111-8111-111111111111',
       'c1111111-1111-4111-8111-111111111111',
       1000, now()
     ) $$,
  '42501',
  null,
  'member cannot record a payment for someone else'
);

select results_eq(
  $$ select id from public.shared_expenses $$,
  $$ values ('d1111111-1111-4111-8111-111111111111'::uuid) $$,
  'member can read the shared expense'
);

select results_eq(
  $$ select code from public.family_invites $$,
  $$ values ('Casa12'::text) $$,
  'member can read the invite'
);

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';
set local role authenticated;

select is_empty(
  $$ select * from public.families $$,
  'stranger sees no family'
);

select throws_ok(
  $$ insert into public.shared_expenses (
       id, family_id, title, amount_cents, recurrence, registration_mode,
       recording_permission, split_method, created_by
     ) values (
       'd4444444-4444-4444-8444-444444444444',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'Hack', 1, 'ONCE', 'ONE_PAYS_FOR_ALL', 'ALL_MEMBERS', 'EQUAL',
       '44444444-4444-4444-8444-444444444444'
     ) $$,
  '42501',
  null,
  'stranger cannot write into the family'
);

select lives_ok(
  $$ insert into public.families (id, name, creator_id)
     values ('bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb', 'Outra', '44444444-4444-4444-8444-444444444444') $$,
  'stranger can create their own family'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c4444444-4444-4444-8444-444444444444',
       'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb',
       '44444444-4444-4444-8444-444444444444',
       'OWNER', 'ACTIVE'
     ) $$,
  'stranger becomes owner of their own family'
);

set local request.jwt.claims = '{"sub":"33333333-3333-4333-8333-333333333333","role":"authenticated"}';
set local role authenticated;

select results_eq(
  $$ select id from public.families order by id $$,
  $$ values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa'::uuid) $$,
  'member still sees only their family'
);

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';
set local role authenticated;

select is_empty(
  $$ select * from public.family_invites where family_id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  'stranger cannot read the other family invite'
);

set local role anon;

select throws_ok(
  $$ select * from public.families $$,
  '42501',
  null,
  'anon cannot read families'
);

select throws_ok(
  $$ select * from public.family_members $$,
  '42501',
  null,
  'anon cannot read members'
);

select throws_ok(
  $$ select * from public.shared_expenses $$,
  '42501',
  null,
  'anon cannot read shared expenses'
);

set local role authenticated;
select * from finish();
rollback;
