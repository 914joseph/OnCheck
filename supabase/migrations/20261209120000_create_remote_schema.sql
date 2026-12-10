create table if not exists public.profiles (
  id uuid primary key,
  display_name text,
  avatar_path text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);

create table if not exists public.categories (
  owner_id uuid not null default auth.uid(),
  id text not null,
  label text not null check (char_length(btrim(label)) between 1 and 40),
  is_default boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED')),
  primary key (owner_id, id)
);

create table if not exists public.expenses (
  id uuid primary key,
  owner_id uuid not null default auth.uid(),
  merchant_name text not null,
  amount_cents bigint not null check (amount_cents >= 0),
  date timestamptz not null,
  category_id text not null,
  notes text,
  receipt_photo_path text,
  source text not null default 'MANUAL'
    check (source in ('MANUAL', 'SCANNED')),
  location_address text,
  location_latitude double precision
    check (location_latitude between -90 and 90),
  location_longitude double precision
    check (location_longitude between -180 and 180),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  sync_status text not null default 'SYNCED'
    check (sync_status in ('LOCAL', 'PENDING', 'SYNCED'))
);
