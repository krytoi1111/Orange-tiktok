-- Градиент на ник для спонсоров. Выполнить в Supabase → SQL Editor (можно повторно).
create table if not exists public.gradients (
  uid        text primary key check (uid ~ '^[0-9]{10,25}$'),
  colours    jsonb not null,                       -- ["FF8A00","FFD400", ...]
  updated_at timestamptz not null default now()
);
alter table public.gradients enable row level security;
drop policy if exists gradients_admin on public.gradients;
create policy gradients_admin on public.gradients for all using (public.is_admin()) with check (public.is_admin());
