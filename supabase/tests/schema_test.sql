begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(21);

-- Table existence checks
select has_table('profiles', 'profiles table should exist');
select has_table('categories', 'categories table should exist');
select has_table('expenses', 'expenses table should exist');

-- Column types checks
select col_type_is('expenses', 'amount_cents', 'bigint', 'amount_cents should be bigint');
select col_type_is('expenses', 'date', 'timestamp with time zone', 'date should be timestamptz');
select col_type_is('expenses', 'created_at', 'timestamp with time zone', 'created_at should be timestamptz');
select col_type_is('expenses', 'updated_at', 'timestamp with time zone', 'updated_at should be timestamptz');

-- Primary keys checks
select has_pk('profiles', 'profiles should have primary key');
select has_pk('categories', 'categories should have primary key');
select has_pk('expenses', 'expenses should have primary key');

-- Foreign keys checks
select fk_ok('public', 'profiles', 'id', 'auth', 'users', 'id', 'profiles.id references auth.users(id)');
select fk_ok('public', 'categories', 'owner_id', 'auth', 'users', 'id', 'categories.owner_id references auth.users(id)');
select fk_ok('public', 'expenses', 'owner_id', 'auth', 'users', 'id', 'expenses.owner_id references auth.users(id)');
select fk_ok('public', 'expenses', array['owner_id', 'category_id'], 'public', 'categories', array['owner_id', 'id'], 'expenses(owner_id, category_id) references categories(owner_id, id)');

-- Indexes checks
select has_index('categories', 'categories_owner_updated_at_idx', array['owner_id', 'updated_at'], 'categories_owner_updated_at_idx exists');
select has_index('expenses', 'expenses_owner_updated_at_idx', array['owner_id', 'updated_at'], 'expenses_owner_updated_at_idx exists');
select has_index('categories', 'categories_owner_label_unique', array['owner_id', 'lower(label)'], 'categories_owner_label_unique exists');

-- RLS enabled checks
select ok((select relrowsecurity from pg_class where relname = 'profiles'), 'RLS is enabled on profiles');
select ok((select relrowsecurity from pg_class where relname = 'categories'), 'RLS is enabled on categories');
select ok((select relrowsecurity from pg_class where relname = 'expenses'), 'RLS is enabled on expenses');

-- Trigger updated_at test
insert into auth.users (id, email) values ('00000000-0000-0000-0000-000000000001', 'trigger_schema@example.test');
insert into public.profiles (id, display_name, updated_at)
values ('00000000-0000-0000-0000-000000000001', 'Test Schema User', '2000-01-01 00:00:00+00');

select cmp_ok(
  (select updated_at from public.profiles where id = '00000000-0000-0000-0000-000000000001'),
  '>',
  '2000-01-01 00:00:00+00'::timestamptz,
  'updated_at trigger overwrites client timestamp with server time'
);

select * from finish();
rollback;
