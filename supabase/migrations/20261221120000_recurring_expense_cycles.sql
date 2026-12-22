-- Recorrência mensal: status, quem pode registrar e geração diária do próximo ciclo.
-- O dia é calculado em America/Sao_Paulo. pg_cron faz parte do plano gratuito do Supabase.

alter table public.shared_expenses
  add column if not exists recurrence_status text not null default 'ACTIVE'
    check (recurrence_status in ('ACTIVE', 'PAUSED', 'ENDED'));

alter table public.shared_expenses
  drop constraint if exists shared_expenses_recurrence_status_ck;

alter table public.shared_expenses
  add constraint shared_expenses_recurrence_status_ck check (
    recurrence_status = 'ACTIVE' or recurrence = 'MONTHLY'
  );

create table if not exists public.shared_expense_recorders (
  id uuid primary key,
  shared_expense_id uuid not null references public.shared_expenses (id) on delete cascade,
  member_id uuid not null references public.family_members (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint shared_expense_recorders_expense_member_key unique (shared_expense_id, member_id)
);

create index if not exists shared_expense_recorders_expense_updated_at_idx
  on public.shared_expense_recorders (shared_expense_id, updated_at);

drop trigger if exists set_shared_expense_recorders_updated_at on public.shared_expense_recorders;
create trigger set_shared_expense_recorders_updated_at
  before insert or update on public.shared_expense_recorders
  for each row execute function public.set_updated_at();

create table if not exists public.recurrence_generation_runs (
  id uuid primary key default gen_random_uuid(),
  started_at timestamptz not null default now(),
  finished_at timestamptz,
  status text not null check (status in ('SUCCESS', 'FAILED')),
  cycles_created integer not null default 0 check (cycles_created >= 0),
  error_message text
);

alter table public.shared_expense_recorders enable row level security;
alter table public.recurrence_generation_runs enable row level security;

revoke all on public.shared_expense_recorders from anon, public;
revoke all on public.recurrence_generation_runs from anon, public, authenticated;
grant select, insert, update, delete on public.shared_expense_recorders to authenticated;

create or replace function private.shared_expense_created_by(expense_id uuid)
returns uuid
language sql
stable
security definer
set search_path = ''
as $$
  select created_by from public.shared_expenses where id = expense_id;
$$;

create or replace function private.respects_recording_permission(target_cycle uuid)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select
    not exists (
      select 1
      from public.shared_expense_cycles cycle
      join public.shared_expenses expense on expense.id = cycle.shared_expense_id
      where cycle.id = target_cycle
        and expense.deleted_at is null
        and expense.recurrence = 'MONTHLY'
        and expense.registration_mode = 'ONE_PAYS_FOR_ALL'
    )
    or exists (
      select 1
      from public.shared_expense_cycles cycle
      join public.shared_expenses expense on expense.id = cycle.shared_expense_id
      join public.family_members actor
        on actor.family_id = expense.family_id
       and actor.user_id = (select auth.uid())
       and actor.status = 'ACTIVE'
       and actor.deleted_at is null
      where cycle.id = target_cycle
        and (
          expense.recording_permission = 'ALL_MEMBERS'
          or (
            expense.recording_permission = 'CREATOR_ONLY'
            and expense.created_by = (select auth.uid())
          )
          or (
            expense.recording_permission = 'SPECIFIC_MEMBERS'
            and exists (
              select 1
              from public.shared_expense_recorders recorder
              where recorder.shared_expense_id = expense.id
                and recorder.member_id = actor.id
                and recorder.deleted_at is null
            )
          )
        )
    );
$$;

create or replace function private.guard_shared_expense_recurrence()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.recurrence <> 'MONTHLY' and new.recurrence_status <> 'ACTIVE' then
    raise exception 'Despesa única não tem recorrência para pausar.' using errcode = '42501';
  end if;
  if old.recurrence_status = 'ENDED' and new.recurrence_status is distinct from 'ENDED' then
    raise exception 'Recorrência encerrada não volta.' using errcode = '42501';
  end if;
  if (select auth.uid()) is not null and (
    new.recording_permission is distinct from old.recording_permission
    or new.recurrence_status is distinct from old.recurrence_status
    or new.recurrence is distinct from old.recurrence
    or new.due_day is distinct from old.due_day
  ) and old.created_by is distinct from (select auth.uid()) then
    raise exception 'Só o criador altera a recorrência.' using errcode = '42501';
  end if;
  return new;
end;
$$;

drop trigger if exists guard_shared_expense_recurrence on public.shared_expenses;
create trigger guard_shared_expense_recurrence
  before update on public.shared_expenses
  for each row execute function private.guard_shared_expense_recurrence();

revoke all on function private.shared_expense_created_by(uuid) from public, anon;
revoke all on function private.respects_recording_permission(uuid) from public, anon;
revoke all on function private.guard_shared_expense_recurrence() from public, anon, authenticated;
grant execute on function private.shared_expense_created_by(uuid) to authenticated;
grant execute on function private.respects_recording_permission(uuid) to authenticated;

drop policy if exists shared_expense_recorders_select on public.shared_expense_recorders;
create policy shared_expense_recorders_select on public.shared_expense_recorders
  for select to authenticated
  using (private.is_family_member(private.shared_expense_family(shared_expense_id)));

drop policy if exists shared_expense_recorders_insert on public.shared_expense_recorders;
create policy shared_expense_recorders_insert on public.shared_expense_recorders
  for insert to authenticated
  with check (
    private.shared_expense_created_by(shared_expense_id) = (select auth.uid())
    and exists (
      select 1
      from public.family_members member
      join public.shared_expenses expense on expense.id = shared_expense_id
      where member.id = member_id
        and member.family_id = expense.family_id
        and member.status = 'ACTIVE'
        and member.deleted_at is null
    )
  );

drop policy if exists shared_expense_recorders_update on public.shared_expense_recorders;
create policy shared_expense_recorders_update on public.shared_expense_recorders
  for update to authenticated
  using (private.shared_expense_created_by(shared_expense_id) = (select auth.uid()))
  with check (private.shared_expense_created_by(shared_expense_id) = (select auth.uid()));

drop policy if exists shared_expense_recorders_delete on public.shared_expense_recorders;
create policy shared_expense_recorders_delete on public.shared_expense_recorders
  for delete to authenticated
  using (private.shared_expense_created_by(shared_expense_id) = (select auth.uid()));

drop policy if exists payments_insert on public.payments;
create policy payments_insert on public.payments
  for insert to authenticated
  with check (
    private.can_write_payment(cycle_id, member_id)
    and private.respects_recording_permission(cycle_id)
  );

create or replace function public.generate_recurring_expense_cycles(p_now timestamptz default now())
returns integer
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_created integer := 0;
  v_errors text := '';
  v_today date;
  expense record;
  v_year integer;
  v_month integer;
  v_next date;
  v_last integer;
  v_day integer;
  v_due date;
  v_due_at timestamptz;
  v_cycle uuid;
  v_prev uuid;
  v_status text;
begin
  v_today := (p_now at time zone 'America/Sao_Paulo')::date;
  for expense in
    select id, due_day
    from public.shared_expenses
    where recurrence = 'MONTHLY'
      and recurrence_status = 'ACTIVE'
      and deleted_at is null
      and due_day between 1 and 31
  loop
    begin
      v_last := extract(
        day from (date_trunc('month', v_today) + interval '1 month - 1 day')
      )::integer;
      v_day := least(expense.due_day, v_last);
      if make_date(extract(year from v_today)::integer, extract(month from v_today)::integer, v_day) >= v_today then
        v_year := extract(year from v_today)::integer;
        v_month := extract(month from v_today)::integer;
      else
        v_next := (date_trunc('month', v_today) + interval '1 month')::date;
        v_year := extract(year from v_next)::integer;
        v_month := extract(month from v_next)::integer;
      end if;
      v_last := extract(
        day from (make_date(v_year, v_month, 1) + interval '1 month - 1 day')
      )::integer;
      v_due := make_date(v_year, v_month, least(expense.due_day, v_last));
      v_due_at := (v_due::timestamp + time '23:59:59.999') at time zone 'America/Sao_Paulo';
      select id into v_cycle
      from public.shared_expense_cycles
      where shared_expense_id = expense.id
        and competence_year = v_year
        and competence_month = v_month;
      if v_cycle is null then
        v_cycle := gen_random_uuid();
        v_status := case when p_now > v_due_at then 'OVERDUE' else 'OPEN' end;
        insert into public.shared_expense_cycles (
          id, shared_expense_id, competence_year, competence_month, due_at, status, sync_status
        ) values (
          v_cycle, expense.id, v_year, v_month, v_due_at, v_status, 'SYNCED'
        );
        select id into v_prev
        from public.shared_expense_cycles
        where shared_expense_id = expense.id
          and deleted_at is null
          and id <> v_cycle
        order by competence_year desc, competence_month desc
        limit 1;
        if v_prev is not null then
          insert into public.shares (id, cycle_id, member_id, amount_cents, status, sync_status)
          select gen_random_uuid(), v_cycle, member_id, amount_cents, 'PENDING', 'SYNCED'
          from public.shares
          where cycle_id = v_prev and deleted_at is null;
        end if;
        v_created := v_created + 1;
      elsif exists (
        select 1 from public.shared_expense_cycles where id = v_cycle and deleted_at is not null
      ) then
        update public.shared_expense_cycles
        set deleted_at = null, due_at = v_due_at, updated_at = now()
        where id = v_cycle;
        v_created := v_created + 1;
      end if;
    exception when others then
      v_errors := v_errors || expense.id::text || ': ' || sqlerrm || E'\n';
    end;
  end loop;
  insert into public.recurrence_generation_runs (status, cycles_created, error_message, finished_at)
  values (
    case when v_errors = '' then 'SUCCESS' else 'FAILED' end,
    v_created,
    nullif(v_errors, ''),
    clock_timestamp()
  );
  return v_created;
end;
$$;

revoke all on function public.generate_recurring_expense_cycles(timestamptz) from public, anon, authenticated;

create extension if not exists pg_cron with schema pg_catalog;

do $cron$
declare
  existing bigint;
begin
  select jobid into existing from cron.job where jobname = 'generate-recurring-cycles';
  if existing is not null then
    perform cron.unschedule(existing);
  end if;
  perform cron.schedule(
    'generate-recurring-cycles',
    '15 3 * * *',
    'select public.generate_recurring_expense_cycles(now())'
  );
end
$cron$;
