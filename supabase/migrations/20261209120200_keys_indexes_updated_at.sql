-- Foreign Key Constraints
do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'profiles_id_fkey'
  ) then
    alter table public.profiles
      add constraint profiles_id_fkey
      foreign key (id) references auth.users(id) on delete cascade;
  end if;
end $$;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'categories_owner_id_fkey'
  ) then
    alter table public.categories
      add constraint categories_owner_id_fkey
      foreign key (owner_id) references auth.users(id) on delete cascade;
  end if;
end $$;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'expenses_owner_id_fkey'
  ) then
    alter table public.expenses
      add constraint expenses_owner_id_fkey
      foreign key (owner_id) references auth.users(id) on delete cascade;
  end if;
end $$;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'expenses_owner_id_category_id_fkey'
  ) then
    alter table public.expenses
      add constraint expenses_owner_id_category_id_fkey
      foreign key (owner_id, category_id) references public.categories(owner_id, id) on delete restrict;
  end if;
end $$;

-- Partial unique index for category label uniqueness per owner
create unique index if not exists categories_owner_label_unique
  on public.categories (owner_id, lower(label))
  where deleted_at is null;

-- Composite indexes for incremental synchronization
create index if not exists categories_owner_updated_at_idx
  on public.categories (owner_id, updated_at);

create index if not exists expenses_owner_updated_at_idx
  on public.expenses (owner_id, updated_at);

-- Function and triggers to update updated_at to server time (now())
create or replace function public.set_updated_at()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists set_profiles_updated_at on public.profiles;
create trigger set_profiles_updated_at
  before insert or update on public.profiles
  for each row
  execute function public.set_updated_at();

drop trigger if exists set_categories_updated_at on public.categories;
create trigger set_categories_updated_at
  before insert or update on public.categories
  for each row
  execute function public.set_updated_at();

drop trigger if exists set_expenses_updated_at on public.expenses;
create trigger set_expenses_updated_at
  before insert or update on public.expenses
  for each row
  execute function public.set_updated_at();
