-- Два новых значка. Выполнить в Supabase → SQL Editor (можно повторно).
insert into public.badge (id, title, text, button, image, sort) values
  ('first', 'Первый пользователь',
   'Первый пользователь! Этот аккаунт поддержал и скачал TikTok Click', '', 'builtin:first', 2),
  ('fake', 'Чорт',
   'Делает оскорбительные видео про мод, выдаёт себя за разработчика или распространяет фейковую информацию о TikTok Click.', '', 'builtin:fake', 3)
on conflict (id) do update
  set title = excluded.title, text = excluded.text, image = excluded.image, sort = excluded.sort;
