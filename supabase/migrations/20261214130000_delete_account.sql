-- Exclusão da conta pelo próprio app. O cliente já apagou os objetos do Storage antes de chamar
-- esta função; aqui saem as linhas do usuário e, por último, a conta em auth.users.
--
-- A FK expenses_owner_id_category_id_fkey é ON DELETE RESTRICT, então as despesas precisam sair
-- antes das categorias. O search_path fixo evita que um schema do chamador troque as tabelas.
create or replace function public.delete_account()
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
begin
  if uid is null then
    raise exception 'not_authenticated' using errcode = '28000';
  end if;

  delete from public.expenses where owner_id = uid;
  delete from public.categories where owner_id = uid;
  delete from public.profiles where id = uid;
  delete from auth.users where id = uid;
end;
$$;

revoke all on function public.delete_account() from public, anon;
grant execute on function public.delete_account() to authenticated;
