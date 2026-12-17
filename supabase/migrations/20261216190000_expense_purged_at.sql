-- Tombstone da exclusão permanente. A linha permanece para o pull incremental
-- enxergar o purge; apagá-la faria outro aparelho reenviar a despesa.

alter table public.expenses add column if not exists purged_at timestamptz;

-- Um upsert posterior (inclusive de um app que não envia a coluna) não desfaz o purge.
create or replace function public.keep_expense_purged()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
  if old.purged_at is not null then
    new.purged_at = old.purged_at;
    if new.deleted_at is null then
      new.deleted_at = coalesce(old.deleted_at, old.purged_at);
    end if;
  end if;
  return new;
end;
$$;

-- O nome vem antes de set_expenses_updated_at: os dois são BEFORE UPDATE e disparam em ordem alfabética.
drop trigger if exists keep_expenses_purged on public.expenses;
create trigger keep_expenses_purged
  before update on public.expenses
  for each row
  execute function public.keep_expense_purged();
