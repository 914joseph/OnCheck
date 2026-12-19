-- Convite para quem ainda não é membro. O select em family_invites continua só para membro:
-- esta função devolve uma linha do código pedido, sem listar os outros.
-- action: preview | accept | decline. A entrada só vira ACCEPTED depois de gravar o membro.

alter table public.family_invites
  add column if not exists inviter_name text not null default '';

alter table public.family_invites
  drop constraint if exists family_invites_inviter_name_len;

alter table public.family_invites
  add constraint family_invites_inviter_name_len check (char_length(inviter_name) <= 60);

create or replace function public.resolve_family_invite(invite_code text, action text)
returns table (
  outcome text,
  family_id uuid,
  family_name text,
  creator_id uuid,
  inviter_name text,
  invite_id uuid,
  accepted_by uuid
)
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  invite public.family_invites%rowtype;
  family public.families%rowtype;
  member public.family_members%rowtype;
  shown_name text;
  effective text;
begin
  outcome := 'NOT_FOUND';
  if uid is null or action not in ('preview', 'accept', 'decline') then
    return next;
    return;
  end if;

  if invite_code is null or invite_code !~ '^[A-Za-z0-9]{1,32}$' then
    return next;
    return;
  end if;

  select * into invite
  from public.family_invites
  where code = invite_code and deleted_at is null
  for update;

  if not found then
    return next;
    return;
  end if;

  select * into family
  from public.families
  where id = invite.family_id and deleted_at is null;

  if not found then
    outcome := 'FAMILY_GONE';
    return next;
    return;
  end if;

  shown_name := nullif(btrim(invite.inviter_name), '');
  select coalesce(nullif(btrim(p.display_name), ''), shown_name, '')
    into shown_name
  from public.profiles p
  where p.id = invite.created_by;
  if shown_name is null then
    shown_name := coalesce(nullif(btrim(invite.inviter_name), ''), '');
  end if;

  effective := invite.status;
  if invite.status = 'PENDING' and invite.expires_at <= pg_catalog.now() then
    update public.family_invites
      set status = 'EXPIRED'
      where id = invite.id;
    effective := 'EXPIRED';
  end if;

  family_id := family.id;
  family_name := family.name;
  creator_id := family.creator_id;
  inviter_name := shown_name;
  invite_id := invite.id;
  accepted_by := invite.accepted_by;

  if action = 'preview' or effective <> 'PENDING' then
    outcome := case effective
      when 'PENDING' then 'OPEN'
      when 'ACCEPTED' then 'USED'
      when 'DECLINED' then 'DECLINED'
      when 'EXPIRED' then 'EXPIRED'
      when 'REVOKED' then 'REVOKED'
      else 'NOT_FOUND'
    end;
    if effective = 'ACCEPTED' then
      accepted_by := invite.accepted_by;
    end if;
    return next;
    return;
  end if;

  if action = 'decline' then
    update public.family_invites
      set status = 'DECLINED'
      where id = invite.id;
    outcome := 'DECLINED';
    accepted_by := null;
    return next;
    return;
  end if;

  select * into member
  from public.family_members
  where family_members.family_id = family.id and user_id = uid
  for update;

  if found and member.deleted_at is null and member.status = 'ACTIVE' then
    outcome := 'ALREADY_MEMBER';
    return next;
    return;
  end if;

  if found then
    update public.family_members
      set role = 'MEMBER', status = 'ACTIVE', deleted_at = null
      where id = member.id;
  else
    insert into public.family_members (id, family_id, user_id, role, status)
    values (pg_catalog.gen_random_uuid(), family.id, uid, 'MEMBER', 'ACTIVE');
  end if;

  update public.family_invites
    set status = 'ACCEPTED', accepted_by = uid
    where id = invite.id;

  outcome := 'ACCEPTED';
  accepted_by := uid;
  return next;
end;
$$;

revoke all on function public.resolve_family_invite(text, text) from public, anon;
grant execute on function public.resolve_family_invite(text, text) to authenticated;
