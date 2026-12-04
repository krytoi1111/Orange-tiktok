package cat.healboon.ttclick;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Giving and taking badges from inside TikTok, for the developers only.
 *
 * Offered to the accounts listed in BadgeArt.DEVELOPERS. That only decides
 * whether the buttons are shown: the real lock is on the server, where the
 * admin signs in with an email and password and the database lets only the
 * users in `admins` write (see supabase/schema.sql).
 */
final class AdminPanel {
    private AdminPanel() {}

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** Whether the one looking is one of the developers: only then is any of this offered. */
    static boolean owner() {
        try {
            String me = Account.id();
            if (me == null) return false;
            for (String one : BadgeArt.DEVELOPERS) if (one.equals(me)) return true;
            // or anybody who has been given the developer badge
            Badges.Badge[] own = Badges.of(me);
            if (own != null) for (Badges.Badge badge : own) if (badge != null && "developer".equals(badge.id)) return true;
        } catch (Throwable ignored) {
        }
        return false;
    }

    /** From the settings: ask for an account's id, then show what can be done to it. */
    static void askTarget(final Context c) {
        final Panel panel = Panel.with(c, Skin.remembered(c), "Выдать бейдж")
                .text("Вставь числовой ID аккаунта TikTok");
        final android.widget.EditText id = panel.field("ID аккаунта");
        id.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        panel.primary("Дальше", () -> {
            String typed = id.getText().toString().trim();
            if (!typed.matches("[0-9]{10,25}")) {
                Screen.say("Нужен числовой ID: от 10 до 25 цифр");
                return;
            }
            open(c, typed, null);
        });
        panel.quiet(Text.CANCEL, null).show();
    }

    /** What the badges of one account are, and a switch for each. `block` is redrawn after a change. */
    static void open(final Context c, final String target, final View block) {
        Net.away("admin open", () -> {
            try {
                if (!Supa.signedIn(c)) {
                    MAIN.post(() -> login(c, () -> open(c, target, block)));
                    return;
                }
                final Set<String> held = Supa.held(c, target);
                MAIN.post(() -> sheet(c, target, held, block));
            } catch (Supa.Denied denied) {
                Supa.signOut(c);
                MAIN.post(() -> login(c, () -> open(c, target, block)));
            } catch (Throwable error) {
                Diary.note("admin open: " + error);
                MAIN.post(() -> Screen.say(Text.ADMIN_FAILED));
            }
        });
    }

    // ---------------------------------------------------- the update window

    /** The switch for the "new update" window that every phone with the mod shows at start. */
    static void updateSheet(final Context c) {
        Net.away("admin update", () -> {
            try {
                if (!Supa.signedIn(c)) {
                    MAIN.post(() -> login(c, () -> updateSheet(c)));
                    return;
                }
                final boolean on = Supa.updateOn(c);
                MAIN.post(() -> showUpdate(c, on));
            } catch (Supa.Denied denied) {
                Supa.signOut(c);
                MAIN.post(() -> login(c, () -> updateSheet(c)));
            } catch (Throwable error) {
                Diary.note("admin update: " + error);
                MAIN.post(() -> Screen.say(Text.ADMIN_FAILED));
            }
        });
    }

    private static void showUpdate(final Context c, final boolean on) {
        Panel panel = Panel.with(c, Skin.remembered(c), "Окно обновления");
        panel.text("Пока включено, при каждом запуске TikTok у всех с этим модом появляется окно "
                + "«Вышло новое обновление» с кнопкой «Скачать».");
        panel.option("Показывать окно", on, false, () -> changeUpdate(c, !on));
        panel.quiet(Text.CLOSE, null).show();
    }

    private static void changeUpdate(final Context c, final boolean on) {
        Net.away("admin update set", () -> {
            try {
                Supa.setUpdate(c, on);
                MAIN.post(() -> {
                    Screen.say(on ? "Окно включено" : "Окно выключено");
                    updateSheet(c);
                });
            } catch (Supa.Denied denied) {
                Supa.signOut(c);
                MAIN.post(() -> login(c, () -> changeUpdate(c, on)));
            } catch (Throwable error) {
                Diary.note("admin update set: " + error);
                MAIN.post(() -> Screen.say(Text.ADMIN_FAILED));
            }
        });
    }

    // -------------------------------------------------------------- login

    private static void login(final Context c, final Runnable then) {
        final Panel panel = Panel.with(c, Skin.remembered(c), Text.ADMIN)
                .text("Войди своим админским аккаунтом Supabase");
        final android.widget.EditText email = panel.field("Email");
        email.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        final android.widget.EditText password = panel.field("Пароль");
        password.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        panel.primaryKeepOpen("Войти", () -> {
            final String mail = email.getText().toString().trim();
            final String pass = password.getText().toString();
            panel.busy(true, null);
            Net.away("admin login", () -> {
                String trouble = null;
                try {
                    Supa.signIn(c, mail, pass);
                } catch (Supa.Denied denied) {
                    trouble = "Неверный email или пароль";
                } catch (Throwable error) {
                    Diary.note("admin login: " + error);
                    trouble = Text.ADMIN_FAILED;
                }
                final String said = trouble;
                MAIN.post(() -> {
                    if (said != null) {
                        panel.busy(false, said);
                        return;
                    }
                    panel.close();
                    then.run();
                });
            });
        });
        panel.quiet(Text.CANCEL, null).show();
    }

    // -------------------------------------------------------------- sheet

    private static void sheet(final Context c, final String target, Set<String> held, final View block) {
        Panel panel = Panel.with(c, Skin.remembered(c), Text.ADMIN);
        panel.subtitle(target);
        panel.section("Бейджи");

        // the sponsor always, then whatever else the list names (the developers are built in)
        Map<String, String> choices = new LinkedHashMap<String, String>();
        choices.put("sponsor", "Спонсор");
        choices.put("first", "Первый пользователь");
        choices.put("fake", "Чорт");
        try {
            for (Badges.Badge badge : Badges.all()) {
                if (badge == null || "developer".equals(badge.id) || choices.containsKey(badge.id)) continue;
                choices.put(badge.id, badge.title != null && badge.title.length() > 0 ? badge.title : badge.id);
            }
        } catch (Throwable ignored) {
        }
        for (final Map.Entry<String, String> one : choices.entrySet()) {
            final boolean has = held.contains(one.getKey());
            panel.option(one.getValue(), has, false, () -> change(c, target, one.getKey(), !has, block));
        }

        panel.section(null);
        panel.item("update", "Окно обновления", null, () -> updateSheet(c));
        panel.item("link", Text.ADMIN_COPY_ID, target, () -> {
            android.content.ClipboardManager clip =
                    (android.content.ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clip != null) clip.setPrimaryClip(android.content.ClipData.newPlainText("id", target));
            Screen.say(Text.ADMIN_COPIED);
        });
        panel.item("close", "Выйти из админки", null, () -> {
            Supa.signOut(c);
            Screen.say("Вышел");
        });
        panel.quiet(Text.CLOSE, null).show();
    }

    private static void change(final Context c, final String target, final String badge,
                               final boolean give, final View block) {
        Net.away("admin change", () -> {
            try {
                if (give) Supa.grant(c, badge, target);
                else Supa.takeAway(c, badge, target);
                Badges.refresh();
                MAIN.post(() -> {
                    Screen.say(give ? "Выдано" : "Забрано");
                    open(c, target, block);
                    if (block != null) {
                        // the badges are read again in the background; look once they are in
                        block.postDelayed(() -> ProfileVerdict.apply(block), 1500);
                        block.postDelayed(() -> ProfileVerdict.apply(block), 4000);
                    }
                });
            } catch (Supa.Denied denied) {
                Supa.signOut(c);
                MAIN.post(() -> login(c, () -> change(c, target, badge, give, block)));
            } catch (Throwable error) {
                Diary.note("admin change: " + error);
                MAIN.post(() -> Screen.say(Text.ADMIN_FAILED));
            }
        });
    }
}
