-- Família: o mesmo desenho do Room (versão 10), com dinheiro em centavos e exclusão lógica.
-- creator_id e family_members.user_id apontam para auth.users e caem junto com a conta.
-- created_by de despesa e convite não tem FK: apagar quem criou a despesa não apaga a despesa da família.

create table if not exists public.families (
  id uuid primary key,
  name text not null check (char_length(btrim(name)) between 1 and 60),
  photo_path text,
  creator_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create table if not exists public.family_members (
  id uuid primary key,
  family_id uuid not null references public.families (id) on delete cascade,
  user_id uuid not null references auth.users (id) on delete cascade,
  role text not null check (role in ('OWNER', 'ADMIN', 'MEMBER')),
  status text not null check (status in ('ACTIVE', 'LEFT')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint family_members_family_user_key unique (family_id, user_id)
);

create table if not exists public.family_invites (
  id uuid primary key,
  family_id uuid not null references public.families (id) on delete cascade,
  code text not null check (code ~ '^[A-Za-z0-9]{1,32}$'),
  expires_at timestamptz not null,
  created_by uuid not null,
  status text not null check (status in ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'REVOKED')),
  accepted_by uuid,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint family_invites_code_key unique (code)
);

create table if not exists public.shared_expenses (
  id uuid primary key,
  family_id uuid not null references public.families (id) on delete cascade,
  title text not null check (char_length(btrim(title)) between 1 and 80),
  amount_cents bigint not null check (amount_cents >= 0),
  recurrence text not null check (recurrence in ('ONCE', 'MONTHLY')),
  due_day integer,
  registration_mode text not null check (registration_mode in ('ONE_PAYS_FOR_ALL', 'EACH_PAYS_OWN')),
  recording_permission text not null
    check (recording_permission in ('CREATOR_ONLY', 'ALL_MEMBERS', 'SPECIFIC_MEMBERS')),
  split_method text not null check (split_method in ('EQUAL', 'BY_AMOUNT', 'BY_PERCENT')),
  created_by uuid not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint shared_expenses_due_day_ck check (
    (recurrence = 'ONCE' and due_day is null)
    or (recurrence = 'MONTHLY' and due_day between 1 and 31)
  )
);

create table if not exists public.shared_expense_cycles (
  id uuid primary key,
  shared_expense_id uuid not null references public.shared_expenses (id) on delete cascade,
  competence_year integer not null check (competence_year between 2000 and 2100),
  competence_month integer not null check (competence_month between 1 and 12),
  due_at timestamptz not null,
  status text not null check (status in ('OPEN', 'OVERDUE', 'PAID')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint shared_expense_cycles_competence_key unique (shared_expense_id, competence_year, competence_month)
);

create table if not exists public.shares (
  id uuid primary key,
  cycle_id uuid not null references public.shared_expense_cycles (id) on delete cascade,
  member_id uuid not null references public.family_members (id) on delete cascade,
  amount_cents bigint not null check (amount_cents >= 0),
  status text not null check (status in ('PENDING', 'PAID')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint shares_cycle_member_key unique (cycle_id, member_id)
);

create table if not exists public.payments (
  id uuid primary key,
  cycle_id uuid not null references public.shared_expense_cycles (id) on delete cascade,
  member_id uuid not null references public.family_members (id) on delete cascade,
  amount_cents bigint not null check (amount_cents >= 0),
  paid_at timestamptz not null,
  receipt_photo_path text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create index if not exists families_updated_at_idx on public.families (updated_at);
create index if not exists family_members_family_updated_at_idx on public.family_members (family_id, updated_at);
create index if not exists family_invites_family_updated_at_idx on public.family_invites (family_id, updated_at);
create index if not exists shared_expenses_family_updated_at_idx on public.shared_expenses (family_id, updated_at);
create index if not exists shared_expense_cycles_expense_updated_at_idx
  on public.shared_expense_cycles (shared_expense_id, updated_at);
create index if not exists shares_cycle_updated_at_idx on public.shares (cycle_id, updated_at);
create index if not exists payments_cycle_updated_at_idx on public.payments (cycle_id, updated_at);

drop trigger if exists set_families_updated_at on public.families;
create trigger set_families_updated_at
  before insert or update on public.families
  for each row execute function public.set_updated_at();

drop trigger if exists set_family_members_updated_at on public.family_members;
create trigger set_family_members_updated_at
  before insert or update on public.family_members
  for each row execute function public.set_updated_at();

drop trigger if exists set_family_invites_updated_at on public.family_invites;
create trigger set_family_invites_updated_at
  before insert or update on public.family_invites
  for each row execute function public.set_updated_at();

drop trigger if exists set_shared_expenses_updated_at on public.shared_expenses;
create trigger set_shared_expenses_updated_at
  before insert or update on public.shared_expenses
  for each row execute function public.set_updated_at();

drop trigger if exists set_shared_expense_cycles_updated_at on public.shared_expense_cycles;
create trigger set_shared_expense_cycles_updated_at
  before insert or update on public.shared_expense_cycles
  for each row execute function public.set_updated_at();

drop trigger if exists set_shares_updated_at on public.shares;
create trigger set_shares_updated_at
  before insert or update on public.shares
  for each row execute function public.set_updated_at();

drop trigger if exists set_payments_updated_at on public.payments;
create trigger set_payments_updated_at
  before insert or update on public.payments
  for each row execute function public.set_updated_at();
