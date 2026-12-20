begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(8);

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'family-owner@example.test'),
  ('33333333-3333-4333-8333-333333333333', 'family-member@example.test'),
  ('44444444-4444-4444-8444-444444444444', 'family-stranger@example.test');

set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';
set local role authenticated;

select lives_ok(
  $$ insert into public.families (id, name, creator_id)
     values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111')
     on conflict (id) do update
       set name = excluded.name, creator_id = excluded.creator_id
     returning 1 $$,
  'creator can upsert the family when the statement returns the row'
);

select results_eq(
  $$ select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  $$ values ('Casa'::text) $$,
  'creator can read the family before the owner row exists'
);

select lives_ok(
  $$ insert into public.families (id, name, creator_id)
     values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111')
     on conflict (id) do update
       set name = excluded.name, creator_id = excluded.creator_id
     returning 1 $$,
  'creator can upsert the family again before the owner row exists'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c1111111-1111-4111-8111-111111111111',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       '11111111-1111-4111-8111-111111111111',
       'OWNER', 'ACTIVE'
     )
     on conflict (id) do update set role = excluded.role, status = excluded.status
     returning 1 $$,
  'creator can upsert the owner row when the statement returns it'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c3333333-3333-4333-8333-333333333333',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       '33333333-3333-4333-8333-333333333333',
       'MEMBER', 'ACTIVE'
     )
     on conflict (id) do update set role = excluded.role, status = excluded.status
     returning 1 $$,
  'owner can upsert another member when the statement returns the row'
);

select lives_ok(
  $$ insert into public.family_members (id, family_id, user_id, role, status)
     values (
       'c1111111-1111-4111-8111-111111111111',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       '11111111-1111-4111-8111-111111111111',
       'OWNER', 'ACTIVE'
     )
     on conflict (id) do update set role = excluded.role, status = excluded.status
     returning 1 $$,
  'creator can upsert the owner row again after it already exists'
);

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';
set local role authenticated;

select is_empty(
  $$ select name from public.families where id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  'a stranger still cannot read the family'
);

select is_empty(
  $$ select id from public.family_members where family_id = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa' $$,
  'a stranger still cannot read the members'
);

select * from finish();
rollback;
