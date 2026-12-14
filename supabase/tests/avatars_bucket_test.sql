begin;
create extension if not exists pgtap with schema extensions;
set local search_path = public, extensions;

select plan(7);

select is(
  (select public from storage.buckets where id = 'avatars'),
  false,
  'avatars bucket is private'
);

select is(
  (select file_size_limit from storage.buckets where id = 'avatars'),
  524288::bigint,
  'avatars bucket limits the file size'
);

select is(
  (select allowed_mime_types from storage.buckets where id = 'avatars'),
  array['image/jpeg']::text[],
  'avatars bucket accepts only jpeg'
);

select is(
  (select cmd from pg_policies where schemaname = 'storage' and tablename = 'objects' and policyname = 'avatars_select_own'),
  'SELECT',
  'avatars_select_own is a select policy'
);

select is(
  (select cmd from pg_policies where schemaname = 'storage' and tablename = 'objects' and policyname = 'avatars_insert_own'),
  'INSERT',
  'avatars_insert_own is an insert policy'
);

select is(
  (select cmd from pg_policies where schemaname = 'storage' and tablename = 'objects' and policyname = 'avatars_delete_own'),
  'DELETE',
  'avatars_delete_own is a delete policy'
);

select ok(
  not exists (
    select 1 from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname like 'avatars_update%'
  ),
  'avatars bucket has no update policy'
);

select * from finish();
rollback;
