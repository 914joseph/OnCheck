-- O upsert do PostgREST confere a policy de INSERT mesmo quando a linha já existe
-- e o comando vira UPDATE. Com "ainda não é membro", a segunda publicação do dono
-- falha e o comprovante remoto não é apagado. A unicidade (family_id, user_id)
-- continua impedindo uma segunda linha.
drop policy if exists family_members_insert on public.family_members;
create policy family_members_insert on public.family_members
  for insert to authenticated
  with check (
    (
      user_id = (select auth.uid())
      and role = 'OWNER'
      and status = 'ACTIVE'
      and private.family_creator(family_id) = (select auth.uid())
    )
    or (
      private.family_member_role(family_id) = 'OWNER'
      and role in ('ADMIN', 'MEMBER')
      and status = 'ACTIVE'
      and user_id <> (select auth.uid())
    )
    or (
      private.family_member_role(family_id) = 'ADMIN'
      and role = 'MEMBER'
      and status = 'ACTIVE'
    )
  );
