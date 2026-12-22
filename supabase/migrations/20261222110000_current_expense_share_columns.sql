-- current_expense_share: RETURNS TABLE declara expires_at, e o WHERE sem
-- qualificar a coluna falhava com 42702. O detalhe não lia o link ativo.

create or replace function public.current_expense_share(p_expense_id uuid)
returns table (
  token text,
  expires_at timestamptz,
  created_at timestamptz
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  expense public.expenses%rowtype;
  active public.expense_share_links%rowtype;
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = '28000';
  end if;

  select * into expense
  from public.expenses
  where id = p_expense_id and deleted_at is null;

  if not found or expense.owner_id <> uid then
    raise exception 'not_owner' using errcode = '42501';
  end if;

  select * into active
  from public.expense_share_links
  where expense_share_links.expense_id = p_expense_id
    and expense_share_links.revoked_at is null
    and expense_share_links.expires_at > pg_catalog.now();

  if not found then
    return;
  end if;

  token := active.token;
  expires_at := active.expires_at;
  created_at := active.created_at;
  return next;
end;
$$;

revoke all on function public.current_expense_share(uuid) from public, anon;
grant execute on function public.current_expense_share(uuid) to authenticated;
