begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(8);

select is(
  (select public from storage.buckets where id = 'receipts'),
  false,
  'receipts bucket is private'
);

select is(
  (select file_size_limit from storage.buckets where id = 'receipts'),
  2097152::bigint,
  'receipts bucket limits the file size'
);

select is(
  (select allowed_mime_types from storage.buckets where id = 'receipts'),
  array['image/jpeg']::text[],
  'receipts bucket accepts only jpeg'
);

select is(
  (select cmd from pg_policies where schemaname = 'storage' and tablename = 'objects' and policyname = 'receipts_select_member'),
  'SELECT',
  'receipts_select_member is a select policy'
);

select is(
  (select cmd from pg_policies where schemaname = 'storage' and tablename = 'objects' and policyname = 'receipts_insert_member'),
  'INSERT',
  'receipts_insert_member is an insert policy'
);

select is(
  (select cmd from pg_policies where schemaname = 'storage' and tablename = 'objects' and policyname = 'receipts_delete_member'),
  'DELETE',
  'receipts_delete_member is a delete policy'
);

select ok(
  not exists (
    select 1 from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname like 'receipts_update%'
  ),
  'receipts bucket has no update policy'
);

select ok(
  not exists (
    select 1 from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname like 'receipts_%'
      and roles::text like '%anon%'
  ),
  'receipts policies are not granted to anon'
);

select * from finish();
rollback;
