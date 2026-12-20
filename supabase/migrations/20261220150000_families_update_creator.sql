-- Se a família já foi publicada e a linha de dono ainda não, o upsert seguinte
-- vira UPDATE. families_update exige papel de dono, e o criador ainda não é membro.
drop policy if exists families_update on public.families;
create policy families_update on public.families
  for update to authenticated
  using (
    private.family_member_role(id) in ('OWNER', 'ADMIN')
    or creator_id = (select auth.uid())
  )
  with check (
    private.family_creator_unchanged(id, creator_id)
    and (
      private.family_member_role(id) = 'OWNER'
      or (private.family_member_role(id) = 'ADMIN' and deleted_at is null)
      or creator_id = (select auth.uid())
    )
  );
