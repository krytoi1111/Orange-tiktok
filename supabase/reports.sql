-- Отчёты об ошибках из приложения. Выполнить в SQL Editor (если schema.sql уже был выполнен ранее).
create table if not exists public.reports (
  id         uuid primary key,
  created_at timestamptz not null default now(),
  version    text not null default '',
  summary    text not null default '',   -- первая строка стека: что именно упало
  payload    jsonb not null              -- весь отчёт: стек, устройство, память
);
alter table public.reports enable row level security;
drop policy if exists reports_admin on public.reports;
create policy reports_admin on public.reports for all using (public.is_admin()) with check (public.is_admin());
create index if not exists reports_created_idx on public.reports (created_at desc);
