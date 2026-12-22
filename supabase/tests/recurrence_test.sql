begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(19);

insert into auth.users (id, email) values
  ('11111111-1111-4111-8111-111111111111', 'recur-owner@example.test'),
  ('22222222-2222-4222-8222-222222222222', 'recur-admin@example.test'),
  ('33333333-3333-4333-8333-333333333333', 'recur-member@example.test');

insert into public.families (id, name, creator_id) values
  ('aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa', 'Casa', '11111111-1111-4111-8111-111111111111');

insert into public.family_members (id, family_id, user_id, role, status) values
  (
    'c1111111-1111-4111-8111-111111111111',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    '11111111-1111-4111-8111-111111111111',
    'OWNER', 'ACTIVE'
  ),
  (
    'c2222222-2222-4222-8222-222222222222',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    '22222222-2222-4222-8222-222222222222',
    'ADMIN', 'ACTIVE'
  ),
  (
    'c3333333-3333-4333-8333-333333333333',
    'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
    '33333333-3333-4333-8333-333333333333',
    'MEMBER', 'ACTIVE'
  );

insert into public.shared_expenses (
  id, family_id, title, amount_cents, recurrence, due_day, registration_mode,
  recording_permission, split_method, created_by
) values (
  'd1111111-1111-4111-8111-111111111111',
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  'Aluguel', 100000, 'MONTHLY', 10, 'ONE_PAYS_FOR_ALL', 'CREATOR_ONLY', 'EQUAL',
  '11111111-1111-4111-8111-111111111111'
);

select is(
  public.generate_recurring_expense_cycles('2026-03-05 15:00:00-03'::timestamptz),
  1,
  '5 mar generates the march cycle'
);

select results_eq(
  $$ select competence_year, competence_month
     from public.shared_expense_cycles
     where shared_expense_id = 'd1111111-1111-4111-8111-111111111111' $$,
  $$ values (2026, 3) $$,
  'the competence is march'
);

select is(
  public.generate_recurring_expense_cycles('2026-03-05 15:00:00-03'::timestamptz),
  0,
  'the same competence is not duplicated'
);

select is(
  public.generate_recurring_expense_cycles('2026-03-11 15:00:00-03'::timestamptz),
  1,
  '11 mar generates april and keeps march'
);

select results_eq(
  $$ select competence_month
     from public.shared_expense_cycles
     where shared_expense_id = 'd1111111-1111-4111-8111-111111111111'
     order by competence_month $$,
  $$ values (3), (4) $$,
  'march stays and april is added'
);

insert into public.shared_expenses (
  id, family_id, title, amount_cents, recurrence, due_day, registration_mode,
  recording_permission, split_method, created_by
) values (
  'd2222222-2222-4222-8222-222222222222',
  'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa',
  'Atrasada', 100, 'MONTHLY', 10, 'ONE_PAYS_FOR_ALL', 'ALL_MEMBERS', 'EQUAL',
  '11111111-1111-4111-8111-111111111111'
);

select is(
  public.generate_recurring_expense_cycles('2026-03-11 15:00:00-03'::timestamptz),
  1,
  'a missed march is not backfilled'
);

select results_eq(
  $$ select competence_month
     from public.shared_expense_cycles
     where shared_expense_id = 'd2222222-2222-4222-8222-222222222222' $$,
  $$ values (4) $$,
  'only april exists when march was never created'
);

insert into public.shares (id, cycle_id, member_id, amount_cents, status)
select
  '51111111-1111-4111-8111-111111111111',
  id,
  'c3333333-3333-4333-8333-333333333333',
  100000,
  'PENDING'
from public.shared_expense_cycles
where shared_expense_id = 'd1111111-1111-4111-8111-111111111111'
  and competence_month = 4;

update public.shared_expenses
set recurrence_status = 'PAUSED'
where id = 'd2222222-2222-4222-8222-222222222222';

select public.generate_recurring_expense_cycles('2026-04-11 15:00:00-03'::timestamptz);

select is(
  (
    select count(*)
    from public.shared_expense_cycles
    where shared_expense_id = 'd2222222-2222-4222-8222-222222222222'
  ),
  1::bigint,
  'a paused expense does not gain a cycle'
);

select results_eq(
  $$ select status, amount_cents
     from public.shares
     where cycle_id = (
       select id from public.shared_expense_cycles
       where shared_expense_id = 'd1111111-1111-4111-8111-111111111111'
         and competence_month = 5
     ) $$,
  $$ values ('PENDING'::text, 100000::bigint) $$,
  'the new cycle copies the previous share as pending'
);

update public.shared_expenses
set recurrence_status = 'ENDED'
where id = 'd2222222-2222-4222-8222-222222222222';

select is(
  (
    select count(*)
    from public.shared_expense_cycles
    where shared_expense_id = 'd2222222-2222-4222-8222-222222222222'
  ),
  1::bigint,
  'ending keeps the cycle that already exists'
);

select throws_ok(
  $$ update public.shared_expenses
     set recurrence_status = 'ACTIVE'
     where id = 'd2222222-2222-4222-8222-222222222222' $$,
  '42501',
  'Recorrência encerrada não volta.',
  'an ended recurrence does not resume'
);

alter table public.shared_expense_cycles
  add constraint cycles_test_fail check (competence_year <> 2099);

select is(
  public.generate_recurring_expense_cycles('2099-01-05 15:00:00-03'::timestamptz),
  0,
  'a failed expense does not abort the run'
);

select results_eq(
  $$ select status
     from public.recurrence_generation_runs
     order by finished_at desc
     limit 1 $$,
  $$ values ('FAILED'::text) $$,
  'the failed run is visible'
);

alter table public.shared_expense_cycles drop constraint cycles_test_fail;

select ok(
  public.generate_recurring_expense_cycles('2099-01-05 15:00:00-03'::timestamptz) >= 1,
  'running again creates the cycle that failed'
);

select ok(
  exists (select 1 from cron.job where jobname = 'generate-recurring-cycles'),
  'pg_cron schedules the daily job'
);

set local request.jwt.claims = '{"sub":"22222222-2222-4222-8222-222222222222","role":"authenticated"}';
set local role authenticated;

select throws_ok(
  $$ update public.shared_expenses
     set recording_permission = 'ALL_MEMBERS'
     where id = 'd1111111-1111-4111-8111-111111111111' $$,
  '42501',
  'Só o criador altera a recorrência.',
  'an admin who did not create the expense cannot change the permission'
);

set local request.jwt.claims = '{"sub":"33333333-3333-4333-8333-333333333333","role":"authenticated"}';
set local role authenticated;

select throws_ok(
  $$ insert into public.payments (id, cycle_id, member_id, amount_cents, paid_at)
     select '71111111-1111-4111-8111-111111111111', id,
            'c3333333-3333-4333-8333-333333333333', 100000, now()
     from public.shared_expense_cycles
     where shared_expense_id = 'd1111111-1111-4111-8111-111111111111'
       and competence_month = 3 $$,
  '42501',
  null,
  'a member cannot record when only the creator may'
);

select throws_ok(
  $$ insert into public.shared_expense_recorders (id, shared_expense_id, member_id)
     values (
       '81111111-1111-4111-8111-111111111111',
       'd1111111-1111-4111-8111-111111111111',
       'c3333333-3333-4333-8333-333333333333'
     ) $$,
  '42501',
  null,
  'a member cannot add themselves to the recorder list'
);

select throws_ok(
  $$ select public.generate_recurring_expense_cycles(now()) $$,
  '42501',
  null,
  'authenticated cannot run generation for every family'
);

select * from finish();
rollback;
