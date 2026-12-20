-- Bucket privado dos comprovantes da família. Cada objeto fica em <familyId>/<paymentId>.jpg.
-- Sem policy de update: o caminho é estável por pagamento. Sem leitura pública.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('receipts', 'receipts', false, 2097152, array['image/jpeg'])
on conflict (id) do update
set
  public = false,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists receipts_select_member on storage.objects;
create policy receipts_select_member on storage.objects
  for select to authenticated
  using (
    bucket_id = 'receipts'
    and (storage.foldername(name))[1] ~ '^[0-9a-fA-F-]{36}$'
    and private.is_family_member(((storage.foldername(name))[1])::uuid)
  );

drop policy if exists receipts_insert_member on storage.objects;
create policy receipts_insert_member on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'receipts'
    and (storage.foldername(name))[1] ~ '^[0-9a-fA-F-]{36}$'
    and private.is_family_member(((storage.foldername(name))[1])::uuid)
  );

drop policy if exists receipts_delete_member on storage.objects;
create policy receipts_delete_member on storage.objects
  for delete to authenticated
  using (
    bucket_id = 'receipts'
    and (storage.foldername(name))[1] ~ '^[0-9a-fA-F-]{36}$'
    and private.is_family_member(((storage.foldername(name))[1])::uuid)
  );
