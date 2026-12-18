begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(28);

select has_table('families', 'families table should exist');
select has_table('family_members', 'family_members table should exist');
select has_table('family_invites', 'family_invites table should exist');
select has_table('shared_expenses', 'shared_expenses table should exist');
select has_table('shared_expense_cycles', 'shared_expense_cycles table should exist');
select has_table('shares', 'shares table should exist');
select has_table('payments', 'payments table should exist');

select col_type_is('shared_expenses', 'amount_cents', 'bigint', 'shared expense amount is bigint cents');
select col_type_is('shares', 'amount_cents', 'bigint', 'share amount is bigint cents');
select col_type_is('payments', 'amount_cents', 'bigint', 'payment amount is bigint cents');
select col_type_is(
  'shared_expense_cycles',
  'due_at',
  'timestamp with time zone',
  'cycle deadline is timestamptz'
);
select col_type_is('families', 'created_at', 'timestamp with time zone', 'family created_at is timestamptz');

select has_pk('families', 'families should have a primary key');
select has_pk('family_members', 'family_members should have a primary key');
select has_pk('shared_expenses', 'shared_expenses should have a primary key');

select fk_ok(
  'public', 'family_members', 'family_id', 'public', 'families', 'id',
  'family_members.family_id references families'
);
select fk_ok(
  'public', 'family_members', 'user_id', 'auth', 'users', 'id',
  'family_members.user_id references auth.users'
);
select fk_ok(
  'public', 'families', 'creator_id', 'auth', 'users', 'id',
  'families.creator_id references auth.users'
);
select fk_ok(
  'public', 'shared_expenses', 'family_id', 'public', 'families', 'id',
  'shared_expenses.family_id references families'
);
select fk_ok(
  'public', 'shared_expense_cycles', 'shared_expense_id', 'public', 'shared_expenses', 'id',
  'cycles reference the shared expense'
);
select fk_ok(
  'public', 'shares', 'member_id', 'public', 'family_members', 'id',
  'shares reference the member'
);
select fk_ok(
  'public', 'payments', 'cycle_id', 'public', 'shared_expense_cycles', 'id',
  'payments reference the cycle'
);

select has_index(
  'family_members',
  'family_members_family_user_key',
  array['family_id', 'user_id'],
  'one membership row per user in a family'
);
select has_index(
  'families',
  'families_updated_at_idx',
  array['updated_at'],
  'families can be synced by updated_at'
);

select ok(
  (select relrowsecurity from pg_class c join pg_namespace n on n.oid = c.relnamespace
   where n.nspname = 'public' and c.relname = 'families'),
  'RLS is enabled on families'
);
select ok(
  (select count(*) = 4 from pg_policy p
   join pg_class c on c.oid = p.polrelid
   join pg_namespace n on n.oid = c.relnamespace
   where n.nspname = 'public' and c.relname = 'families'),
  'families has select, insert, update and delete policies'
);
select ok(
  exists (
    select 1 from pg_proc p
    join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'private' and p.proname = 'is_family_member' and p.prosecdef
  ),
  'membership helper is security definer and not in public'
);

insert into auth.users (id, email) values
  ('00000000-0000-0000-0000-0000000000f1', 'family-schema@example.test');
insert into public.families (id, name, creator_id, updated_at) values
  (
    '00000000-0000-0000-0000-0000000000f2',
    'Casa',
    '00000000-0000-0000-0000-0000000000f1',
    '2000-01-01 00:00:00+00'
  );

select cmp_ok(
  (select updated_at from public.families where id = '00000000-0000-0000-0000-0000000000f2'),
  '>',
  '2000-01-01 00:00:00+00'::timestamptz,
  'updated_at trigger overwrites the client clock'
);

select * from finish();
rollback;
