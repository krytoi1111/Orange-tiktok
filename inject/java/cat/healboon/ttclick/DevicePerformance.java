package cat.healboon.ttclick;
// Из ttcuz (автор tremorttcuz), перенесено в TikTok Click с разрешения автора.

import android.app.ActivityManager;
import android.content.Context;

final class DevicePerformance {
    private static volatile Boolean limited;

    DevicePerformance() {
    }

    /* JADX WARN: Code restructure failed: missing block: B:16:0x0023, code lost:
    
        if (r2.getMemoryClass() <= 128) goto L16;
     */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
    */
    static boolean limited(Context context) {
        Boolean bool = limited;
        if (bool != null) {
            return bool.booleanValue();
        }
        boolean z = light();
        if (z) {
            limited = Boolean.TRUE;
            return true;
        }
        if (context == null) {
            return false;
        }
        try {
            ActivityManager activityManager = (ActivityManager) context.getSystemService("activity");
            // a low-RAM device, or one that gives an app 128 MB of heap or less
            if (activityManager != null) {
                z = activityManager.isLowRamDevice() || activityManager.getMemoryClass() <= 128;
            }
        } catch (Throwable unused) {
        }
        limited = Boolean.valueOf(z);
        return z;
    }

    private static volatile Boolean only32;
    private static volatile Boolean light;
    static final String KEY = "performance_mode";

    static boolean light() {
        Boolean known = light;
        if (known != null) return known;
        Context context = TTClick.context();
        if (context == null) return only32();
        boolean answer = context.getSharedPreferences(TTClick.PREFS, Context.MODE_PRIVATE).getBoolean(KEY, only32());
        light = answer;
        return answer;
    }

    static void setLight(boolean on) {
        Context context = TTClick.context();
        if (context != null) context.getSharedPreferences(TTClick.PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
        light = on;
        limited = null;
    }

    static boolean only32() {
        Boolean known = only32;
        if (known != null) return known;
        boolean answer;
        try {
            answer = android.os.Build.SUPPORTED_64_BIT_ABIS == null || android.os.Build.SUPPORTED_64_BIT_ABIS.length == 0;
        } catch (Throwable error) {
            answer = false;
        }
        only32 = answer;
        return answer;
    }

    static int previewEdge() {
        return limited(TTClick.context()) ? 480 : 720;
    }
}
