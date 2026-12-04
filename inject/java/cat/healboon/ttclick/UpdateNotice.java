package cat.healboon.ttclick;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

/**
 * The window that says a new version of the mod is out.
 *
 * The developer switches it on from the admin panel; it lands in the badge list
 * as "update": {"on": true, ...}. While it is on, every start of TikTok shows
 * it once on the home screen: a black DOWNLOAD button that opens the channel,
 * and a grey glass OK that closes it. Starting TikTok again shows it again.
 */
final class UpdateNotice {
    private UpdateNotice() {}

    private static final String CHANNEL = "https://t.me/ttclickmod";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** {title, text, link} while the window is switched on, else null. */
    private static volatile String[] info;
    private static boolean shown;

    /** From the badge list, as it came from the server. */
    static void learn(JSONObject update) {
        if (update == null || !update.optBoolean("on", false)) {
            info = null;
            return;
        }
        String link = update.optString("link", CHANNEL);
        // only the channel or the payment page: a link from the server is never taken on trust
        if (!link.startsWith("https://t.me/") && !link.startsWith("https://dalink.to/")) link = CHANNEL;
        info = new String[] {
                update.optString("title", "Вышло новое обновление"),
                update.optString("text", "Мод пора обновить для обновления - @ttclickmod"),
                link};
        MAIN.post(() -> maybeShow(Screen.now()));
    }

    /** Called whenever a screen comes to the front. Only the home screen, only once per start. */
    static void maybeShow(final Activity activity) {
        if (info == null || shown || activity == null) return;
        if (!"com.ss.android.ugc.aweme.main.MainActivity".equals(activity.getClass().getName())) return;
        if (activity.isFinishing() || activity.isDestroyed() || activity.getWindow() == null) return;
        activity.getWindow().getDecorView().postDelayed(() -> {
            String[] now = info;
            if (now == null || shown || activity != Screen.now()
                    || activity.isFinishing() || activity.isDestroyed()) return;
            shown = true;
            try {
                show(activity, now);
            } catch (Throwable error) {
                Diary.note("update window: " + error);
            }
        }, 1200L);
    }

    private static int dp(Activity a, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, a.getResources().getDisplayMetrics()));
    }

    private static void show(final Activity a, final String[] what) {
        final Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(a, 24), dp(a, 26), dp(a, 24), dp(a, 20));
        GradientDrawable cardBack = new GradientDrawable();
        cardBack.setColor(0xFFF7F7F8);
        cardBack.setCornerRadius(dp(a, 28));
        card.setBackground(cardBack);

        TextView title = new TextView(a);
        title.setText(what[0]);
        title.setTextColor(0xFF111113);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        card.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView text = new TextView(a);
        text.setText(what[1]);
        text.setTextColor(0xFF55555A);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        text.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams textSize = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        textSize.topMargin = dp(a, 10);
        card.addView(text, textSize);

        // black: DOWNLOAD
        TextView download = button(a, "СКАЧАТЬ", 0xFFFFFFFF);
        GradientDrawable black = new GradientDrawable();
        black.setColor(0xFF000000);
        black.setCornerRadius(dp(a, 18));
        download.setBackground(black);
        final String link = what[2];
        download.setOnClickListener(v -> {
            try {
                Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(link));
                open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                a.startActivity(open);
            } catch (Throwable ignored) {
            }
        });
        LinearLayout.LayoutParams downloadSize = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 52));
        downloadSize.topMargin = dp(a, 22);
        card.addView(download, downloadSize);

        // grey glass: OK
        TextView ok = button(a, "ОК", 0xFF2B2B2F);
        GradientDrawable glass = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFFEDEEF2, 0xFFD3D5DC});
        glass.setCornerRadius(dp(a, 18));
        glass.setStroke(dp(a, 1), 0xAAFFFFFF);
        ok.setBackground(glass);
        ok.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams okSize = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 52));
        okSize.topMargin = dp(a, 10);
        card.addView(ok, okSize);

        dialog.setContentView(card);
        dialog.setCancelable(true);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.6f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            int width = Math.min(dp(a, 340), Math.round(a.getResources().getDisplayMetrics().widthPixels * 0.88f));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.CENTER);
        }
        dialog.show();
    }

    private static TextView button(Activity a, String label, int colour) {
        TextView view = new TextView(a);
        view.setText(label);
        view.setTextColor(colour);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setGravity(Gravity.CENTER);
        view.setLetterSpacing(0.06f);
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }
}
