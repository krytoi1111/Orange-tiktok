-- TikTok Click: бейджи. Выполнить целиком в Supabase -> SQL Editor.

create table if not exists public.badge (
  id      text primary key,            -- 'sponsor', 'developer', ...
  title   text not null default '',    -- заголовок окна бейджа
  text    text not null default '',    -- текст в окне бейджа
  button  text not null default '',    -- подпись кнопки (пусто = «Закрыть»)
  colour  text not null default '',    -- hex без #, пусто = картинка как есть
  image   text not null default '',    -- 'builtin:sponsor' или путь в bucket 'badges'
  sort    int  not null default 0
);

create table if not exists public.held (
  badge_id   text not null references public.badge(id) on delete cascade,
  uid        text not null check (uid ~ '^[0-9]{10,25}$'),   -- числовой ID аккаунта TikTok
  granted_at timestamptz not null default now(),
  note       text not null default '',
  primary key (badge_id, uid)
);

-- кто админ: пользователи из Authentication, добавленные сюда
create table if not exists public.admins (
  user_id uuid primary key references auth.users(id) on delete cascade
);

alter table public.badge  enable row level security;
alter table public.held   enable row level security;
alter table public.admins enable row level security;

create or replace function public.is_admin() returns boolean
language sql stable security definer set search_path = public as $$
  select exists (select 1 from public.admins where user_id = auth.uid());
$$;

-- читать и писать бейджи может только админ; приложение читает через Edge Function
drop policy if exists badge_admin  on public.badge;
drop policy if exists held_admin   on public.held;
drop policy if exists admins_self  on public.admins;
create policy badge_admin on public.badge for all using (public.is_admin()) with check (public.is_admin());
create policy held_admin  on public.held  for all using (public.is_admin()) with check (public.is_admin());
create policy admins_self on public.admins for select using (user_id = auth.uid());

-- Окно «Вышло новое обновление» (включается из админки в приложении или из веб-панели)
create table if not exists public.notice (
  id        int primary key default 1 check (id = 1),     -- всегда одна строка
  update_on boolean not null default false,
  title     text not null default 'Вышло новое обновление',
  text      text not null default 'Мод пора обновить для обновления - @ttclickmod',
  link      text not null default 'https://t.me/ttclickmod'
);
alter table public.notice enable row level security;
drop policy if exists notice_admin on public.notice;
create policy notice_admin on public.notice for all using (public.is_admin()) with check (public.is_admin());
insert into public.notice (id) values (1) on conflict (id) do nothing;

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

create table if not exists public.gradients (
  uid        text primary key check (uid ~ '^[0-9]{10,25}$'),
  colours    jsonb not null,                       -- ["FF8A00","FFD400", ...]
  updated_at timestamptz not null default now()
);
alter table public.gradients enable row level security;
drop policy if exists gradients_admin on public.gradients;
create policy gradients_admin on public.gradients for all using (public.is_admin()) with check (public.is_admin());

insert into public.badge (id, title, text, button, image, sort) values
  ('developer', 'Разработчик', 'Разработчик TikTok Click', '', 'builtin:developer', 0),
  ('sponsor',   'Спонсор',     'Спонсор TikTok Click',     '', 'builtin:sponsor',   1),
  ('first',     'Первый пользователь', 'Первый пользователь! Этот аккаунт поддержал и скачал TikTok Click', '', 'builtin:first', 2),
  ('fake',      'Чорт', 'Делает оскорбительные видео про мод, выдаёт себя за разработчика или распространяет фейковую информацию о TikTok Click.', '', 'builtin:fake', 3)
on conflict (id) do nothing;

-- ПОСЛЕ создания своего пользователя в Authentication -> Users:
--   insert into public.admins (user_id)
--   select id from auth.users where email = 'ВАШ_EMAIL';
