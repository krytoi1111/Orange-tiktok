import html
import secrets
import threading
import time

use = {}

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
PARTS = 3
PART = 4
FAILS_MOST = 8
FAILS_WINDOW = 3600

_fails = {}
_fails_lock = threading.Lock()


def prepare(db):
    db.executescript("""
        CREATE TABLE IF NOT EXISTS gift (
            code     TEXT PRIMARY KEY,
            badges   TEXT NOT NULL DEFAULT '',
            frames   TEXT NOT NULL DEFAULT '',
            uses_max INTEGER NOT NULL DEFAULT 1,
            uses     INTEGER NOT NULL DEFAULT 0,
            note     TEXT NOT NULL DEFAULT '',
            made     INTEGER NOT NULL DEFAULT 0,
            off      INTEGER NOT NULL DEFAULT 0
        );
        CREATE TABLE IF NOT EXISTS gift_used (
            code TEXT NOT NULL,
            uid  TEXT NOT NULL,
            at   INTEGER NOT NULL DEFAULT 0,
            PRIMARY KEY (code, uid)
        );
        CREATE TABLE IF NOT EXISTS supporter_invite (
            uid  TEXT PRIMARY KEY,
            link TEXT NOT NULL DEFAULT '',
            made INTEGER NOT NULL DEFAULT 0
        );
    """)
    columns = [row[1] for row in db.execute("PRAGMA table_info(mail)")]
    if columns and "action" not in columns:
        db.execute("ALTER TABLE mail ADD COLUMN action TEXT NOT NULL DEFAULT ''")
    db.commit()


def fresh_code():
    raw = "".join(secrets.choice(ALPHABET) for _ in range(PARTS * PART))
    return "-".join(raw[i:i + PART] for i in range(0, len(raw), PART))


def tidy(code):
    plain = "".join(ch for ch in str(code or "").upper() if ch.isalnum())
    if len(plain) != PARTS * PART:
        return ""
    return "-".join(plain[i:i + PART] for i in range(0, len(plain), PART))


def make(db, badges, frames, uses_max, count, note):
    badges = [b for b in badges if db.execute("SELECT 1 FROM badge WHERE id = ?", (b,)).fetchone()]
    frames = [f for f in frames if db.execute("SELECT 1 FROM frame WHERE id = ?", (f,)).fetchone()]
    if not badges and not frames:
        return []
    uses_max = max(0, min(1000000, int(uses_max)))
    count = max(1, min(500, int(count)))
    now = int(time.time())
    made = []
    while len(made) < count:
        code = fresh_code()
        try:
            db.execute("INSERT INTO gift (code, badges, frames, uses_max, uses, note, made, off)"
                       " VALUES (?,?,?,?,0,?,?,0)",
                       (code, ",".join(badges), ",".join(frames), uses_max, note[:200], now))
            made.append(code)
        except Exception:
            continue
    db.commit()
    return made


def _failed(keys):
    now = time.time()
    with _fails_lock:
        for key in keys:
            stamps = [t for t in _fails.get(key, []) if now - t < FAILS_WINDOW]
            stamps.append(now)
            _fails[key] = stamps


def _blocked(keys):
    now = time.time()
    with _fails_lock:
        for key in keys:
            if len([t for t in _fails.get(key, []) if now - t < FAILS_WINDOW]) >= FAILS_MOST:
                return True
    return False


def redeem(body, ip):
    uid = str(body.get("uid") or "")
    keys = ["uid:" + uid, "ip:" + ip]
    if _blocked(keys):
        return 429, {"error": "too many wrong codes, try again in an hour"}
    db = use["connect"]()
    try:
        if use["vouched"](db, body) != uid or not uid:
            return 403, {"error": "prove"}
        code = tidy(body.get("code"))
        row = db.execute("SELECT badges, frames, uses_max, uses, off FROM gift WHERE code = ?",
                         (code,)).fetchone() if code else None
        if not row or row[4]:
            _failed(keys)
            return 404, {"error": "no such code"}
        if db.execute("SELECT 1 FROM gift_used WHERE code = ? AND uid = ?", (code, uid)).fetchone():
            return 409, {"error": "already used"}
        if row[2] and row[3] >= row[2]:
            return 410, {"error": "used up"}
        now = int(time.time())
        cur = db.execute("UPDATE gift SET uses = uses + 1 WHERE code = ? AND (uses_max = 0 OR uses < uses_max)",
                         (code,))
        if cur.rowcount != 1:
            db.rollback()
            return 410, {"error": "used up"}
        db.execute("INSERT INTO gift_used (code, uid, at) VALUES (?,?,?)", (code, uid, now))
        got_badges, got_frames = [], []
        for badge in [b for b in row[0].split(",") if b]:
            title = db.execute("SELECT COALESCE(NULLIF(title_ru, ''), title, id) FROM badge WHERE id = ?",
                               (badge,)).fetchone()
            if not title:
                continue
            db.execute("INSERT OR IGNORE INTO held (uid, badge, given_at) VALUES (?, ?, ?)", (uid, badge, now))
            got_badges.append({"id": badge, "title": title[0]})
            granted(db, uid, badge)
        for frame in [f for f in row[1].split(",") if f]:
            title = db.execute("SELECT COALESCE(NULLIF(title_ru, ''), title, id) FROM frame WHERE id = ?",
                               (frame,)).fetchone()
            if not title:
                continue
            db.execute("INSERT OR IGNORE INTO frame_given (uid, frame, given_at) VALUES (?,?,?)", (uid, frame, now))
            got_frames.append({"id": frame, "title": title[0]})
        db.commit()
        if use.get("tell"):
            try:
                use["tell"]("Подарочный код <code>%s</code> активирован: <code>%s</code>" % (code, uid))
            except Exception:
                pass
        return 200, {"badges": got_badges, "frames": got_frames}
    finally:
        db.close()


WELCOME_TITLE = "Спасибо за поддержку MargyT!"
WELCOME_BODY = (
    "Привет! Ты получил значок саппортера. Огромное спасибо, что поддерживаешь MargyT: "
    "благодаря тебе мод живёт и обновляется.\n\n"
    "Для саппортеров есть закрытый чат в Telegram: там бета-версии раньше всех, новости и общение. "
    "Нажми кнопку ниже, и я дам тебе личную ссылку-приглашение. Она одноразовая и работает только для тебя.")


def granted(db, uid, badge):
    if badge != use.get("supporter"):
        return
    if db.execute("SELECT 1 FROM mail WHERE to_uid = ? AND action = 'supporter_chat'", (uid,)).fetchone():
        return
    db.execute("INSERT INTO mail (to_uid, version, title, body, sender, sent, until, action)"
               " VALUES (?, '', ?, ?, ?, ?, 0, 'supporter_chat')",
               (uid, WELCOME_TITLE, WELCOME_BODY, "Нарезанный", int(time.time())))


def invite(body, ip):
    uid = str(body.get("uid") or "")
    db = use["connect"]()
    try:
        if use["vouched"](db, body) != uid or not uid:
            return 403, {"error": "prove"}
        if not db.execute("SELECT 1 FROM held WHERE uid = ? AND badge = ?", (uid, use["supporter"])).fetchone():
            return 403, {"error": "supporters only"}
        group = use["group"]()
        if not group:
            return 503, {"error": "no group"}
        row = db.execute("SELECT link, made FROM supporter_invite WHERE uid = ?", (uid,)).fetchone()
        if row and row[0]:
            return 200, {"link": row[0]}
        answer = use["telegram"]("createChatInviteLink", chat_id=group, member_limit=1,
                                 name=("MargyT " + uid)[:32])
        link = (answer.get("result") or {}).get("invite_link")
        if not link:
            return 502, {"error": "telegram did not give a link"}
        db.execute("INSERT INTO supporter_invite (uid, link, made) VALUES (?,?,?)"
                   " ON CONFLICT(uid) DO UPDATE SET link = excluded.link, made = excluded.made",
                   (uid, link, int(time.time())))
        db.commit()
        if use.get("tell"):
            try:
                use["tell"]("Ссылка в чат саппортеров выдана: <code>%s</code>" % uid)
            except Exception:
                pass
        return 200, {"link": link}
    finally:
        db.close()


def page_body(db, made=()):
    badges = db.execute("SELECT id, COALESCE(NULLIF(title_ru, ''), title, id), image FROM badge ORDER BY id").fetchall()
    frames = db.execute("SELECT id, COALESCE(NULLIF(title_ru, ''), title, id) FROM frame ORDER BY place, id").fetchall()
    codes = db.execute("SELECT code, badges, frames, uses_max, uses, note, made, off FROM gift"
                       " ORDER BY made DESC, code LIMIT 300").fetchall()
    ticks = "".join(
        "<label class=tick><input type=checkbox name=badge value='%s'> <img class=dot src='/icon/%s'> %s</label>"
        % (html.escape(b[0]), html.escape((b[2] or "note.png").split("?")[0]), html.escape(b[1])) for b in badges)
    rings = "".join(
        "<label class=tick><input type=checkbox name=frame value='%s'> %s</label>"
        % (html.escape(f[0]), html.escape(f[1])) for f in frames)
    rows = []
    for c in codes:
        what = ", ".join([x for x in c[1].split(",") if x] + ["рамка " + x for x in c[2].split(",") if x])
        limit = "%d / %s" % (c[4], c[3] if c[3] else "∞")
        rows.append(
            "<tr%s><td><code>%s</code></td><td>%s</td><td class=dim>%s</td><td class=dim>%s</td>"
            "<td><form method=post action='/admin/gifts/off' style='display:inline'>"
            "<input type=hidden name=code value='%s'><button class=quiet>%s</button></form></td></tr>"
            % (" class=dim" if c[7] else "", html.escape(c[0]), html.escape(what), limit, html.escape(c[5]),
               html.escape(c[0]), "Включить" if c[7] else "Выключить"))
    fresh = ""
    if made:
        fresh = ("<h2>Только что созданы</h2><div class=card><textarea rows=%d readonly style='width:100%%'>%s</textarea></div>"
                 % (min(20, len(made) + 1), html.escape("\n".join(made))))
    return """
        <h1>Подарочные коды</h1>
        <p class=dim>Код вводят в MargyT: Настройки, Профиль, «Подарочный код». Один человек может активировать код один раз.
        Коды случайные, 12 знаков, подобрать нельзя: после 8 неверных попыток за час ввод закрывается.</p>
        %s
        <h2>Создать</h2>
        <form class=card method=post action="/admin/gifts/new">
          <p><b>Значки</b></p><div class=ticks>%s</div>
          <p><b>Рамки</b></p><div class=ticks>%s</div>
          <div class=row>
            <div><label>активаций у одного кода (0 = без ограничений)</label><input name=uses_max type=number value=1 min=0></div>
            <div><label>сколько кодов создать</label><input name=count type=number value=1 min=1 max=500></div>
          </div>
          <p><label>заметка для себя</label><input name=note placeholder="розыгрыш, мерч, ..."></p>
          <p><button>Создать</button></p>
        </form>
        <h2>Все коды</h2>
        <div class=card><table>
          <tr><th>код</th><th>что даёт</th><th>активаций</th><th>заметка</th><th></th></tr>
          %s
        </table></div>
        <p><a class='button quiet' href="/admin">Назад</a></p>
        <style>.ticks{display:flex;flex-wrap:wrap;gap:6px 14px}.tick{display:flex;align-items:center;gap:6px}</style>
    """ % (fresh, ticks or "<span class=dim>нет значков</span>", rings or "<span class=dim>нет рамок</span>",
           "".join(rows) or "<tr><td class=dim>пока пусто</td></tr>")


def toggle(db, code):
    db.execute("UPDATE gift SET off = 1 - off WHERE code = ?", (code,))
    db.commit()
