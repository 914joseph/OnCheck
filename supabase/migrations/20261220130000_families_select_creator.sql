-- O upsert do PostgREST faz RETURNING mesmo quando a resposta é vazia.
-- families_select só via is_family_member impede o criador de gravar a família
-- antes da própria linha de dono, e o comprovante nunca sobe.
drop policy if exists families_select on public.families;
create policy families_select on public.families
  for select to authenticated
  using (
    private.is_family_member(id)
    or creator_id = (select auth.uid())
  );
