# TikTok Click

**TikTok Click** — клиент TikTok для Android с чёрно-белым оформлением и настройками мода. Основан на **[MargyT](https://git.narez.xyz/narezany/MargyT)** (автор narezany) и является его изменённой версией, лицензия GPL-3.0 + дополнительные условия (`LICENSE`, `ADDITIONAL-TERMS.md`).

Канал: https://t.me/ttclickmod · Поддержать: https://dalink.to/healboon

## Сборка через GitHub

1. В репозитории: *Releases → Draft a new release*, тег `tiktok-apk`, прикрепи универсальный TikTok APK (**arm64-v8a**, тип **APK**, не BUNDLE). Либо укажи прямую ссылку в поле `apk_url` при запуске.
2. *Actions → Build TikTok Click → Run workflow*.
3. Скачай артефакт **click-apk** (внутри `orange.apk` — имя файла внутреннее).

Репозиторий лучше держать приватным: в релизе лежит чужой APK.

## Бейджи и админка (Supabase)

Бейджи хранятся в Supabase, проект `gxyxjlqtzqpmnvycrmco`.

1. SQL Editor → выполнить `supabase/schema.sql`.
2. Edge Functions → задеплоить `supabase/functions/badges` и **выключить Verify JWT** (или `supabase functions deploy badges --no-verify-jwt`).
3. Authentication → Users → создать своего пользователя, затем в SQL Editor:
   `insert into public.admins (user_id) values ('<UUID пользователя>');`
4. Отчёты об ошибках: выполнить `supabase/reports.sql`, задеплоить функцию `supabase/functions/crash` (Verify JWT выключить). Отчёты приходят только от тех, кто согласился в окне при первом запуске; смотреть их можно в веб-панели (вкладка «Отчёты») или в Table Editor, таблица `reports`.
5. Окно обновления: `supabase/update_window.sql` (если `schema.sql` выполнялся раньше).
6. Бейдж **Разработчик** зашит в приложение (`BadgeArt.java`, два UID). Бейдж **Спонсор** выдаётся через админку:
   в приложении (Настройки мода → «Выдать бейдж по ID», только для разработчиков) или в веб-панели (`supabase/BOLT_PROMPT.md`).

Публичный ключ в приложении безопасен: писать в базу может только пользователь из таблицы `admins` (row level security).

## Сборка у себя

Нужны JDK 17+ и Python 3 с `pip install pillow numpy`:

```bash
./build.sh path/to/tiktok.apk          # результат: build/orange.apk
./build.sh path/to/tiktok.apk --accent FF6A00   # другой оттенок
python3 -m unittest discover tests     # тесты без сети (часть требует javac)
```
