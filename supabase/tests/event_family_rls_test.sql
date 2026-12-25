begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(11);

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'event-owner@example.test'),
  ('22222222-2222-4222-8222-222222222222', 'event-member@example.test'),
  ('44444444-4444-4444-8444-444444444444', 'event-stranger@example.test');

set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';
set local role authenticated;

insert into public.families (id, name, creator_id)
values ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111');

-- O dono entra primeiro: a policy de insert em family_members só aceita o segundo membro
-- quando já existe um dono. Numa sentença só, a segunda linha é recusada.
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

select lives_ok(
  $$ insert into public.event_series (id, name, scope, family_id, recurrence)
     values (
       'e1111111-1111-4111-8111-111111111111',
       'Churrasco', 'FAMILIA',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'UNICA'
     ) $$,
  'member can create a family event'
);

select throws_ok(
  $$ insert into public.event_series (id, name, scope, family_id, recurrence)
     values (
       'e2222222-2222-4222-8222-222222222222',
       'Pessoal', 'PESSOAL',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'UNICA'
     ) $$,
  '42501',
  null,
  'a member cannot send a personal event through the policy'
);

select results_eq(
  $$ select name from public.event_series where id = 'e1111111-1111-4111-8111-111111111111' $$,
  $$ values ('Churrasco'::text) $$,
  'owner can read the family event'
);

set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';

select results_eq(
  $$ select name from public.event_series where id = 'e1111111-1111-4111-8111-111111111111' $$,
  $$ values ('Churrasco'::text) $$,
  'the other member can read the family event'
);

set local request.jwt.claims = '{"sub":"44444444-4444-4444-8444-444444444444","role":"authenticated"}';

select is_empty(
  $$ select name from public.event_series where id = 'e1111111-1111-4111-8111-111111111111' $$,
  'stranger cannot read the family event'
);

select throws_ok(
  $$ insert into public.event_series (id, name, scope, family_id, recurrence)
     values (
       'e3333333-3333-4333-8333-333333333333',
       'Intruso', 'FAMILIA',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'UNICA'
     ) $$,
  '42501',
  null,
  'stranger cannot create a family event'
);

set local role anon;
set local request.jwt.claims = '{"role":"anon"}';

select throws_ok(
  $$ select name from public.event_series $$,
  '42501',
  null,
  'anon cannot read family events'
);

set local role authenticated;
set local request.jwt.claims = '{"sub":"11111111-1111-4111-8111-111111111111","role":"authenticated"}';

select lives_ok(
  $$ insert into public.event_editions (id, series_id, starts_at, ends_at, status)
     values (
       'd1111111-1111-4111-8111-111111111111',
       'e1111111-1111-4111-8111-111111111111',
       now(), now(), 'PLANEJANDO'
     ) $$,
  'member can create the first edition'
);

set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';

select results_eq(
  $$ select status from public.event_editions where id = 'd1111111-1111-4111-8111-111111111111' $$,
  $$ values ('PLANEJANDO'::text) $$,
  'the other member can read the edition'
);

select ok(
  (select relrowsecurity from pg_class where relname = 'event_series'),
  'event_series has row level security'
);

-- Sem o RLS no caminho, a tabela em si ainda recusa série pessoal.
reset role;

select throws_ok(
  $$ insert into public.event_series (id, name, scope, family_id, recurrence)
     values (
       'e2222222-2222-4222-8222-222222222222',
       'Pessoal', 'PESSOAL',
       'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
       'UNICA'
     ) $$,
  '23514',
  null,
  'the table itself refuses a personal series'
);

select * from finish();
rollback;
