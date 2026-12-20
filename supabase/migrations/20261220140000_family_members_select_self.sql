-- O upsert do PostgREST usa ON CONFLICT e precisa enxergar a linha.
-- family_members_select só via is_family_member impede o criador de gravar
-- a própria linha de dono, e o comprovante não sobe.
drop policy if exists family_members_select on public.family_members;
create policy family_members_select on public.family_members
  for select to authenticated
  using (
    private.is_family_member(family_id)
    or user_id = (select auth.uid())
  );
