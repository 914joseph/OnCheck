-- Evento da família: o mesmo desenho do Room, só com escopo FAMILIA.
-- Série pessoal não entra neste schema. event_links.expense_id não aponta para expenses:
-- a despesa pessoal continua no dono; o outro membro vê o instantâneo em event_expense_photos (M9.17).

create table if not exists public.event_series (
  id uuid primary key,
  name text not null check (char_length(btrim(name)) between 1 and 60),
  scope text not null check (scope = 'FAMILIA'),
  family_id uuid not null references public.families (id) on delete cascade,
  recurrence text not null check (recurrence in ('UNICA', 'MENSAL', 'ANUAL')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create table if not exists public.event_editions (
  id uuid primary key,
  series_id uuid not null references public.event_series (id) on delete cascade,
  starts_at timestamptz not null,
  ends_at timestamptz not null,
  status text not null check (status in ('PLANEJANDO', 'EM_ANDAMENTO', 'ENCERRADO', 'CANCELADO')),
  frozen_planned_cents bigint,
  frozen_raised_cents bigint,
  frozen_spent_cents bigint,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  constraint event_editions_interval_ck check (ends_at >= starts_at)
);

create table if not exists public.event_stages (
  id uuid primary key,
  edition_id uuid not null references public.event_editions (id) on delete cascade,
  name text not null check (char_length(btrim(name)) between 1 and 60),
  planned_amount_cents bigint not null check (planned_amount_cents >= 0),
  due_at timestamptz not null,
  status text not null check (status in ('PLANEJADA', 'COM_NOTA', 'PAGA')),
  shared_expense_id uuid references public.shared_expenses (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create table if not exists public.event_limits (
  id uuid primary key,
  edition_id uuid not null references public.event_editions (id) on delete cascade,
  kind text not null check (kind in ('TETO', 'META')),
  amount_cents bigint not null check (amount_cents >= 0),
  category_id text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create table if not exists public.event_links (
  expense_id uuid primary key,
  edition_id uuid not null references public.event_editions (id) on delete cascade,
  stage_id uuid references public.event_stages (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create table if not exists public.event_contributions (
  id uuid primary key,
  edition_id uuid not null references public.event_editions (id) on delete cascade,
  amount_cents bigint not null check (amount_cents >= 0),
  photo_path text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create index if not exists event_series_family_updated_at_idx
  on public.event_series (family_id, updated_at);
create index if not exists event_editions_series_updated_at_idx
  on public.event_editions (series_id, updated_at);
create index if not exists event_stages_edition_updated_at_idx
  on public.event_stages (edition_id, updated_at);
create index if not exists event_limits_edition_updated_at_idx
  on public.event_limits (edition_id, updated_at);
create index if not exists event_links_edition_updated_at_idx
  on public.event_links (edition_id, updated_at);
create index if not exists event_contributions_edition_updated_at_idx
  on public.event_contributions (edition_id, updated_at);

drop trigger if exists set_event_series_updated_at on public.event_series;
create trigger set_event_series_updated_at
  before insert or update on public.event_series
  for each row execute function public.set_updated_at();

drop trigger if exists set_event_editions_updated_at on public.event_editions;
create trigger set_event_editions_updated_at
  before insert or update on public.event_editions
  for each row execute function public.set_updated_at();

drop trigger if exists set_event_stages_updated_at on public.event_stages;
create trigger set_event_stages_updated_at
  before insert or update on public.event_stages
  for each row execute function public.set_updated_at();

drop trigger if exists set_event_limits_updated_at on public.event_limits;
create trigger set_event_limits_updated_at
  before insert or update on public.event_limits
  for each row execute function public.set_updated_at();

drop trigger if exists set_event_links_updated_at on public.event_links;
create trigger set_event_links_updated_at
  before insert or update on public.event_links
  for each row execute function public.set_updated_at();

drop trigger if exists set_event_contributions_updated_at on public.event_contributions;
create trigger set_event_contributions_updated_at
  before insert or update on public.event_contributions
  for each row execute function public.set_updated_at();
