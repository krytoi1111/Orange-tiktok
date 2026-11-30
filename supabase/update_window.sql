-- Только окно обновления. Если schema.sql уже выполнен, выполни ТОЛЬКО это.
create table if not exists public.notice (
  id        int primary key default 1 check (id = 1),
  update_on boolean not null default false,
  title     text not null default 'Вышло новое обновление',
  text      text not null default 'Мод пора обновить для обновления - @ttclickmod',
  link      text not null default 'https://t.me/ttclickmod'
);
alter table public.notice enable row level security;
drop policy if exists notice_admin on public.notice;
create policy notice_admin on public.notice for all using (public.is_admin()) with check (public.is_admin());
insert into public.notice (id) values (1) on conflict (id) do nothing;
