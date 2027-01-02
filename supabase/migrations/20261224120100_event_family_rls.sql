-- RLS do evento da família: membro ativo lê e escreve. anon não lê.
-- As funções ficam em private, como no RLS da família.

create or replace function private.event_series_family(target_series uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select family_id from public.event_series where id = target_series;
$$;

create or replace function private.event_edition_family(target_edition uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select private.event_series_family(series_id)
  from public.event_editions
  where id = target_edition;
$$;

create or replace function private.event_series_identity_unchanged(
  target_series uuid,
  new_family uuid,
  new_scope text
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.event_series
    where id = target_series and family_id = new_family and scope = new_scope
  );
$$;

alter table public.event_series enable row level security;
alter table public.event_editions enable row level security;
alter table public.event_stages enable row level security;
alter table public.event_limits enable row level security;
alter table public.event_links enable row level security;
alter table public.event_contributions enable row level security;

revoke all on table public.event_series from anon, authenticated;
revoke all on table public.event_editions from anon, authenticated;
revoke all on table public.event_stages from anon, authenticated;
revoke all on table public.event_limits from anon, authenticated;
revoke all on table public.event_links from anon, authenticated;
revoke all on table public.event_contributions from anon, authenticated;

grant select, insert, update, delete on table public.event_series to authenticated;
grant select, insert, update, delete on table public.event_editions to authenticated;
grant select, insert, update, delete on table public.event_stages to authenticated;
grant select, insert, update, delete on table public.event_limits to authenticated;
grant select, insert, update, delete on table public.event_links to authenticated;
grant select, insert, update, delete on table public.event_contributions to authenticated;

drop policy if exists event_series_select_member on public.event_series;
create policy event_series_select_member on public.event_series
  for select to authenticated
  using (private.is_family_member(family_id));

drop policy if exists event_series_insert_member on public.event_series;
create policy event_series_insert_member on public.event_series
  for insert to authenticated
  with check (scope = 'FAMILIA' and private.is_family_member(family_id));

drop policy if exists event_series_update_member on public.event_series;
create policy event_series_update_member on public.event_series
  for update to authenticated
  using (private.is_family_member(family_id))
  with check (
    private.is_family_member(family_id)
    and private.event_series_identity_unchanged(id, family_id, scope)
  );

drop policy if exists event_series_delete_member on public.event_series;
create policy event_series_delete_member on public.event_series
  for delete to authenticated
  using (private.is_family_member(family_id));

drop policy if exists event_editions_select_member on public.event_editions;
create policy event_editions_select_member on public.event_editions
  for select to authenticated
  using (private.is_family_member(private.event_series_family(series_id)));

drop policy if exists event_editions_insert_member on public.event_editions;
create policy event_editions_insert_member on public.event_editions
  for insert to authenticated
  with check (private.is_family_member(private.event_series_family(series_id)));

drop policy if exists event_editions_update_member on public.event_editions;
create policy event_editions_update_member on public.event_editions
  for update to authenticated
  using (private.is_family_member(private.event_series_family(series_id)))
  with check (private.is_family_member(private.event_series_family(series_id)));

drop policy if exists event_editions_delete_member on public.event_editions;
create policy event_editions_delete_member on public.event_editions
  for delete to authenticated
  using (private.is_family_member(private.event_series_family(series_id)));

drop policy if exists event_stages_select_member on public.event_stages;
create policy event_stages_select_member on public.event_stages
  for select to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_stages_insert_member on public.event_stages;
create policy event_stages_insert_member on public.event_stages
  for insert to authenticated
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_stages_update_member on public.event_stages;
create policy event_stages_update_member on public.event_stages
  for update to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)))
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_stages_delete_member on public.event_stages;
create policy event_stages_delete_member on public.event_stages
  for delete to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_limits_select_member on public.event_limits;
create policy event_limits_select_member on public.event_limits
  for select to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_limits_insert_member on public.event_limits;
create policy event_limits_insert_member on public.event_limits
  for insert to authenticated
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_limits_update_member on public.event_limits;
create policy event_limits_update_member on public.event_limits
  for update to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)))
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_limits_delete_member on public.event_limits;
create policy event_limits_delete_member on public.event_limits
  for delete to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_links_select_member on public.event_links;
create policy event_links_select_member on public.event_links
  for select to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_links_insert_member on public.event_links;
create policy event_links_insert_member on public.event_links
  for insert to authenticated
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_links_update_member on public.event_links;
create policy event_links_update_member on public.event_links
  for update to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)))
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_links_delete_member on public.event_links;
create policy event_links_delete_member on public.event_links
  for delete to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_contributions_select_member on public.event_contributions;
create policy event_contributions_select_member on public.event_contributions
  for select to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_contributions_insert_member on public.event_contributions;
create policy event_contributions_insert_member on public.event_contributions
  for insert to authenticated
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_contributions_update_member on public.event_contributions;
create policy event_contributions_update_member on public.event_contributions
  for update to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)))
  with check (private.is_family_member(private.event_edition_family(edition_id)));

drop policy if exists event_contributions_delete_member on public.event_contributions;
create policy event_contributions_delete_member on public.event_contributions
  for delete to authenticated
  using (private.is_family_member(private.event_edition_family(edition_id)));
