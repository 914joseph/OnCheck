-- A policy de leitura de shared-receipts consultava expense_share_links.
-- anon não tem SELECT nessa tabela, e authenticated só lê as próprias linhas.
-- Sem esta função, o visitante e a outra conta recebiam 403 ao baixar a foto.

grant usage on schema private to anon;

create or replace function private.shared_receipt_is_readable(object_name text)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.expense_share_links share
    where share.token = pg_catalog.regexp_replace(object_name, '\.jpg$', '')
      and share.revoked_at is null
      and share.expires_at > pg_catalog.now()
      and coalesce((share.snapshot ->> 'has_photo')::boolean, false)
  );
$$;

revoke all on function private.shared_receipt_is_readable(text) from public;
grant execute on function private.shared_receipt_is_readable(text) to anon, authenticated;

drop policy if exists shared_receipts_select_active on storage.objects;
create policy shared_receipts_select_active on storage.objects
  for select to anon, authenticated
  using (
    bucket_id = 'shared-receipts'
    and private.shared_receipt_is_readable(name)
  );
