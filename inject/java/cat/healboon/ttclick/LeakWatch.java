package cat.healboon.ttclick;

import android.app.Activity;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

final class LeakWatch {
    private LeakWatch() {}

    private static final List<WeakReference<Activity>> DESTROYED = new ArrayList<>();
    private static int created;

    static void created(Activity activity) {
        synchronized (DESTROYED) { created++; }
    }

    static void destroyed(Activity activity) {
        synchronized (DESTROYED) {
            for (int i = DESTROYED.size() - 1; i >= 0; i--) if (DESTROYED.get(i).get() == null) DESTROYED.remove(i);
            if (DESTROYED.size() < 200) DESTROYED.add(new WeakReference<>(activity));
        }
    }

    static org.json.JSONObject report() {
        org.json.JSONObject out = new org.json.JSONObject();
        try {
            java.util.Map<String, Integer> alive = new java.util.TreeMap<>();
            int count = 0;
            synchronized (DESTROYED) {
                for (WeakReference<Activity> held : DESTROYED) {
                    Activity one = held.get();
                    if (one == null) continue;
                    count++;
                    String name = one.getClass().getName();
                    name = name.substring(name.lastIndexOf('.') + 1);
                    alive.put(name, alive.containsKey(name) ? alive.get(name) + 1 : 1);
                }
                out.put("created", created);
            }
            out.put("destroyedButAlive", count).put("which", new org.json.JSONObject(alive));
        } catch (Throwable ignored) {
        }
        return out;
    }
}
