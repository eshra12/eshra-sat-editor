-- One-time migration for the global app on/off switch.
create table if not exists public.app_settings (
  setting_key text primary key,
  setting_value jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now(),
  updated_by uuid null
);

insert into public.app_settings (setting_key, setting_value)
values ('app_status', '{"app_enabled": true, "message": "التطبيق متوقف مؤقتًا من الإدارة."}'::jsonb)
on conflict (setting_key) do nothing;

alter table public.app_settings enable row level security;
revoke all on public.app_settings from anon, authenticated;
