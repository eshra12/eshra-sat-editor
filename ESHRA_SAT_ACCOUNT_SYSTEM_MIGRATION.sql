-- ESHRA SAT PRO account-bound subscriptions (isolated additive migration)
-- Run in the SAME Supabase project that will host the account Edge Function.
-- This creates new tables only; it does not alter or migrate existing device licenses.
-- Review project ref and backup existing data before execution.

begin;
create extension if not exists pgcrypto;

create table if not exists public.eshra_account_profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  display_name text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.eshra_account_devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  device_fingerprint text not null,
  device_model text not null default '',
  app_version text not null default '',
  last_seen_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  revoked_at timestamptz,
  unique(user_id, device_fingerprint)
);
create index if not exists eshra_account_devices_user_idx
  on public.eshra_account_devices(user_id, last_seen_at desc);

create table if not exists public.eshra_account_subscriptions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  plan_name text not null default 'اشتراك',
  status text not null default 'active'
    check (status in ('active','expired','cancelled','revoked')),
  starts_at timestamptz not null default now(),
  expires_at timestamptz not null,
  max_devices integer not null default 1 check (max_devices between 1 and 100),
  source text not null default 'admin'
    check (source in ('admin','activation_code','payment')),
  created_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (expires_at > starts_at)
);
create index if not exists eshra_account_subscriptions_user_active_idx
  on public.eshra_account_subscriptions(user_id, status, expires_at desc);

create table if not exists public.eshra_account_activation_codes (
  id uuid primary key default gen_random_uuid(),
  code_hash text not null unique,
  duration_days integer not null check (duration_days between 1 and 36500),
  max_devices integer not null default 1 check (max_devices between 1 and 100),
  status text not null default 'unused'
    check (status in ('unused','redeemed','revoked')),
  redeemed_by uuid references auth.users(id) on delete set null,
  redeemed_at timestamptz,
  created_by uuid references auth.users(id) on delete set null,
  created_at timestamptz not null default now()
);

-- Clients can only read their own account profile/subscription/device data.
-- All writes that grant/revoke subscription access must be performed by Edge Functions
-- using service_role kept server-side, never from the APK.
alter table public.eshra_account_profiles enable row level security;
alter table public.eshra_account_devices enable row level security;
alter table public.eshra_account_subscriptions enable row level security;
alter table public.eshra_account_activation_codes enable row level security;

drop policy if exists "eshra account profile own read" on public.eshra_account_profiles;
create policy "eshra account profile own read" on public.eshra_account_profiles
  for select to authenticated using (user_id = auth.uid());
drop policy if exists "eshra account profile own insert" on public.eshra_account_profiles;
create policy "eshra account profile own insert" on public.eshra_account_profiles
  for insert to authenticated with check (user_id = auth.uid());
drop policy if exists "eshra account profile own update" on public.eshra_account_profiles;
create policy "eshra account profile own update" on public.eshra_account_profiles
  for update to authenticated using (user_id = auth.uid()) with check (user_id = auth.uid());

drop policy if exists "eshra account devices own read" on public.eshra_account_devices;
create policy "eshra account devices own read" on public.eshra_account_devices
  for select to authenticated using (user_id = auth.uid());

drop policy if exists "eshra account subscriptions own read" on public.eshra_account_subscriptions;
create policy "eshra account subscriptions own read" on public.eshra_account_subscriptions
  for select to authenticated using (user_id = auth.uid());

-- No client policies on activation codes: redemption is atomic/server-only.
revoke all on public.eshra_account_activation_codes from anon, authenticated;
revoke insert, update, delete on public.eshra_account_profiles from anon, authenticated;
revoke insert, update, delete on public.eshra_account_devices from anon, authenticated;
revoke insert, update, delete on public.eshra_account_subscriptions from anon, authenticated;

commit;
