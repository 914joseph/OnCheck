-- As funções ficam em private para o PostgREST não expô-las. São security definer
-- porque uma policy de family_members que lesse a própria tabela entraria em recursão.

create schema if not exists private;
revoke all on schema private from public, anon;
grant usage on schema private to authenticated;

create or replace function private.is_family_member(target_family uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.family_members
    where family_id = target_family
      and user_id = (select auth.uid())
      and status = 'ACTIVE'
      and deleted_at is null
  );
$$;

create or replace function private.family_member_role(target_family uuid)
returns text
language sql
stable
security definer
set search_path = ''
as $$
  select role
  from public.family_members
  where family_id = target_family
    and user_id = (select auth.uid())
    and status = 'ACTIVE'
    and deleted_at is null
  limit 1;
$$;

create or replace function private.family_creator(target_family uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select creator_id from public.families where id = target_family;
$$;

create or replace function private.family_creator_unchanged(target_family uuid, new_creator uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.families
    where id = target_family and creator_id = new_creator
  );
$$;

create or replace function private.family_member_identity_unchanged(
  member_id uuid,
  new_family uuid,
  new_user uuid
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.family_members
    where id = member_id and family_id = new_family and user_id = new_user
  );
$$;

create or replace function private.shared_expense_family(expense_id uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select family_id from public.shared_expenses where id = expense_id;
$$;

create or replace function private.can_write_shared_expense(expense_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.shared_expenses expense
    where expense.id = expense_id
      and private.is_family_member(expense.family_id)
      and (
        expense.created_by = (select auth.uid())
        or private.family_member_role(expense.family_id) in ('OWNER', 'ADMIN')
      )
  );
$$;

create or replace function private.shared_expense_identity_unchanged(
  expense_id uuid,
  new_family uuid,
  new_created_by uuid
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.shared_expenses
    where id = expense_id and family_id = new_family and created_by = new_created_by
  );
$$;

create or replace function private.cycle_family(cycle_id uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select private.shared_expense_family(shared_expense_id)
  from public.shared_expense_cycles
  where id = cycle_id;
$$;

create or replace function private.cycle_expense_unchanged(cycle_id uuid, new_expense uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.shared_expense_cycles
    where id = cycle_id and shared_expense_id = new_expense
  );
$$;

create or replace function private.cycle_expense_created_by(cycle_id uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select expense.created_by
  from public.shared_expense_cycles cycle
  join public.shared_expenses expense on expense.id = cycle.shared_expense_id
  where cycle.id = cycle_id;
$$;

create or replace function private.member_belongs_to_current_user(member_id uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.family_members
    where id = member_id
      and user_id = (select auth.uid())
      and status = 'ACTIVE'
      and deleted_at is null
  );
$$;

create or replace function private.payment_identity_unchanged(
  payment_id uuid,
  new_cycle uuid,
  new_member uuid
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.payments
    where id = payment_id and cycle_id = new_cycle and member_id = new_member
  );
$$;

create or replace function private.invite_family_unchanged(invite_id uuid, new_family uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.family_invites
    where id = invite_id and family_id = new_family
  );
$$;

create or replace function private.cycle_expense_id(target_cycle uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select shared_expense_id from public.shared_expense_cycles where id = target_cycle;
$$;

create or replace function private.can_write_payment(target_cycle uuid, target_member uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select private.is_family_member(private.cycle_family(target_cycle))
    and (
      private.member_belongs_to_current_user(target_member)
      or private.family_member_role(private.cycle_family(target_cycle)) in ('OWNER', 'ADMIN')
      or private.cycle_expense_created_by(target_cycle) = (select auth.uid())
    );
$$;

revoke all on all functions in schema private from public, anon;
grant execute on all functions in schema private to authenticated;

alter table public.families enable row level security;
alter table public.family_members enable row level security;
alter table public.family_invites enable row level security;
alter table public.shared_expenses enable row level security;
alter table public.shared_expense_cycles enable row level security;
alter table public.shares enable row level security;
alter table public.payments enable row level security;

revoke all on public.families from anon, public;
revoke all on public.family_members from anon, public;
revoke all on public.family_invites from anon, public;
revoke all on public.shared_expenses from anon, public;
revoke all on public.shared_expense_cycles from anon, public;
revoke all on public.shares from anon, public;
revoke all on public.payments from anon, public;

grant select, insert, update, delete on public.families to authenticated;
grant select, insert, update, delete on public.family_members to authenticated;
grant select, insert, update, delete on public.family_invites to authenticated;
grant select, insert, update, delete on public.shared_expenses to authenticated;
grant select, insert, update, delete on public.shared_expense_cycles to authenticated;
grant select, insert, update, delete on public.shares to authenticated;
grant select, insert, update, delete on public.payments to authenticated;

drop policy if exists families_select on public.families;
create policy families_select on public.families
  for select to authenticated
  using (private.is_family_member(id));

drop policy if exists families_insert on public.families;
create policy families_insert on public.families
  for insert to authenticated
  with check (creator_id = (select auth.uid()));

drop policy if exists families_update on public.families;
create policy families_update on public.families
  for update to authenticated
  using (private.family_member_role(id) in ('OWNER', 'ADMIN'))
  with check (
    private.family_creator_unchanged(id, creator_id)
    and (
      private.family_member_role(id) = 'OWNER'
      or (private.family_member_role(id) = 'ADMIN' and deleted_at is null)
    )
  );

drop policy if exists families_delete on public.families;
create policy families_delete on public.families
  for delete to authenticated
  using (private.family_member_role(id) = 'OWNER');

drop policy if exists family_members_select on public.family_members;
create policy family_members_select on public.family_members
  for select to authenticated
  using (private.is_family_member(family_id));

drop policy if exists family_members_insert on public.family_members;
create policy family_members_insert on public.family_members
  for insert to authenticated
  with check (
    (
      user_id = (select auth.uid())
      and role = 'OWNER'
      and status = 'ACTIVE'
      and private.family_creator(family_id) = (select auth.uid())
      and not private.is_family_member(family_id)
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

drop policy if exists family_members_update on public.family_members;
create policy family_members_update on public.family_members
  for update to authenticated
  using (
    private.family_member_role(family_id) = 'OWNER'
    or (private.family_member_role(family_id) = 'ADMIN' and role = 'MEMBER')
    or user_id = (select auth.uid())
  )
  with check (
    private.family_member_identity_unchanged(id, family_id, user_id)
    and (
      (
        private.family_member_role(family_id) = 'OWNER'
        and (
          (role = 'OWNER' and user_id = private.family_creator(family_id))
          or (role in ('ADMIN', 'MEMBER') and user_id <> private.family_creator(family_id))
        )
      )
      or (
        private.family_member_role(family_id) = 'ADMIN'
        and role = 'MEMBER'
        and user_id <> (select auth.uid())
      )
      or (
        user_id = (select auth.uid())
        and role = private.family_member_role(family_id)
        and status = 'LEFT'
        and deleted_at is null
      )
    )
  );

drop policy if exists family_members_delete on public.family_members;
create policy family_members_delete on public.family_members
  for delete to authenticated
  using (
    private.family_member_role(family_id) = 'OWNER'
    and user_id <> private.family_creator(family_id)
  );

drop policy if exists family_invites_select on public.family_invites;
create policy family_invites_select on public.family_invites
  for select to authenticated
  using (private.is_family_member(family_id));

drop policy if exists family_invites_insert on public.family_invites;
create policy family_invites_insert on public.family_invites
  for insert to authenticated
  with check (private.family_member_role(family_id) in ('OWNER', 'ADMIN'));

drop policy if exists family_invites_update on public.family_invites;
create policy family_invites_update on public.family_invites
  for update to authenticated
  using (private.family_member_role(family_id) in ('OWNER', 'ADMIN'))
  with check (
    private.family_member_role(family_id) in ('OWNER', 'ADMIN')
    and private.invite_family_unchanged(id, family_id)
  );

drop policy if exists family_invites_delete on public.family_invites;
create policy family_invites_delete on public.family_invites
  for delete to authenticated
  using (private.family_member_role(family_id) in ('OWNER', 'ADMIN'));

drop policy if exists shared_expenses_select on public.shared_expenses;
create policy shared_expenses_select on public.shared_expenses
  for select to authenticated
  using (private.is_family_member(family_id));

drop policy if exists shared_expenses_insert on public.shared_expenses;
create policy shared_expenses_insert on public.shared_expenses
  for insert to authenticated
  with check (
    private.is_family_member(family_id)
    and created_by = (select auth.uid())
  );

drop policy if exists shared_expenses_update on public.shared_expenses;
create policy shared_expenses_update on public.shared_expenses
  for update to authenticated
  using (private.can_write_shared_expense(id))
  with check (
    private.can_write_shared_expense(id)
    and private.shared_expense_identity_unchanged(id, family_id, created_by)
  );

drop policy if exists shared_expenses_delete on public.shared_expenses;
create policy shared_expenses_delete on public.shared_expenses
  for delete to authenticated
  using (private.can_write_shared_expense(id));

drop policy if exists shared_expense_cycles_select on public.shared_expense_cycles;
create policy shared_expense_cycles_select on public.shared_expense_cycles
  for select to authenticated
  using (private.is_family_member(private.shared_expense_family(shared_expense_id)));

drop policy if exists shared_expense_cycles_insert on public.shared_expense_cycles;
create policy shared_expense_cycles_insert on public.shared_expense_cycles
  for insert to authenticated
  with check (private.can_write_shared_expense(shared_expense_id));

drop policy if exists shared_expense_cycles_update on public.shared_expense_cycles;
create policy shared_expense_cycles_update on public.shared_expense_cycles
  for update to authenticated
  using (private.can_write_shared_expense(shared_expense_id))
  with check (
    private.can_write_shared_expense(shared_expense_id)
    and private.cycle_expense_unchanged(id, shared_expense_id)
  );

drop policy if exists shared_expense_cycles_delete on public.shared_expense_cycles;
create policy shared_expense_cycles_delete on public.shared_expense_cycles
  for delete to authenticated
  using (private.can_write_shared_expense(shared_expense_id));

drop policy if exists shares_select on public.shares;
create policy shares_select on public.shares
  for select to authenticated
  using (private.is_family_member(private.cycle_family(cycle_id)));

drop policy if exists shares_insert on public.shares;
create policy shares_insert on public.shares
  for insert to authenticated
  with check (private.can_write_shared_expense(private.cycle_expense_id(cycle_id)));

drop policy if exists shares_update on public.shares;
create policy shares_update on public.shares
  for update to authenticated
  using (private.can_write_shared_expense(private.cycle_expense_id(cycle_id)))
  with check (private.can_write_shared_expense(private.cycle_expense_id(cycle_id)));

drop policy if exists shares_delete on public.shares;
create policy shares_delete on public.shares
  for delete to authenticated
  using (private.can_write_shared_expense(private.cycle_expense_id(cycle_id)));

drop policy if exists payments_select on public.payments;
create policy payments_select on public.payments
  for select to authenticated
  using (private.is_family_member(private.cycle_family(cycle_id)));

drop policy if exists payments_insert on public.payments;
create policy payments_insert on public.payments
  for insert to authenticated
  with check (private.can_write_payment(cycle_id, member_id));

drop policy if exists payments_update on public.payments;
create policy payments_update on public.payments
  for update to authenticated
  using (private.can_write_payment(cycle_id, member_id))
  with check (
    private.can_write_payment(cycle_id, member_id)
    and private.payment_identity_unchanged(id, cycle_id, member_id)
  );

drop policy if exists payments_delete on public.payments;
create policy payments_delete on public.payments
  for delete to authenticated
  using (private.can_write_payment(cycle_id, member_id));
