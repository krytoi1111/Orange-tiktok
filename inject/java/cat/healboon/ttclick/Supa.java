package cat.healboon.ttclick;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.Set;

/**
 * The admin's way into the Supabase project: sign in with the admin's own
 * email and password, then read and write who holds which badge.
 *
 * Nothing here is a secret. The key is the project's public (publishable) one;
 * what an account may do is decided by the database's row security, where
 * only the users listed in `admins` may write. The password is never stored,
 * only the session's refresh token, in the mod's private preferences.
 */
final class Supa {

    private Supa() {}

    static final String URL_BASE = "https://gxyxjlqtzqpmnvycrmco.supabase.co";
    private static final String KEY = "sb_publishable_y8IQ6jQRjXx-0rh0W3GdZw_PaDl-9-f";
    private static final String PREFS = "click_admin";

    /** The server does not let this account do that (not signed in, or not an admin). */
    static final class Denied extends Exception {
        Denied(String why) {
            super(why);
        }
    }

    private static final class Reply {
        int code;
        String text = "";
    }

    private static String access;
    private static long until;

    // ----------------------------------------------------------- session

    static boolean signedIn(Context c) {
        return access != null || refreshOf(c) != null;
    }

    static void signOut(Context c) {
        access = null;
        until = 0;
        c.getSharedPreferences(PREFS, 0).edit().remove("refresh").apply();
    }

    static void signIn(Context c, String email, String password) throws Exception {
        JSONObject body = new JSONObject().put("email", email).put("password", password);
        Reply reply = send("POST", "/auth/v1/token?grant_type=password", body.toString(), null, null);
        if (reply.code != 200) throw new Denied("login");
        session(c, new JSONObject(reply.text));
    }

    private static String refreshOf(Context c) {
        return c.getSharedPreferences(PREFS, 0).getString("refresh", null);
    }

    private static void session(Context c, JSONObject json) throws Exception {
        access = json.getString("access_token");
        until = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000L - 60000L;
        String refresh = json.optString("refresh_token", "");
        if (refresh.length() > 0) c.getSharedPreferences(PREFS, 0).edit().putString("refresh", refresh).apply();
    }

    private static void ensure(Context c) throws Exception {
        if (access != null && System.currentTimeMillis() < until) return;
        String refresh = refreshOf(c);
        if (refresh == null) throw new Denied("none");
        Reply reply = send("POST", "/auth/v1/token?grant_type=refresh_token",
                new JSONObject().put("refresh_token", refresh).toString(), null, null);
        if (reply.code != 200) {
            signOut(c);
            throw new Denied("refresh");
        }
        session(c, new JSONObject(reply.text));
    }

    // ------------------------------------------------------------- badges

    /** The ids of the badges one account holds. */
    static Set<String> held(Context c, String uid) throws Exception {
        Reply reply = authed(c, "GET", "/rest/v1/held?select=badge_id&uid=eq." + enc(uid), null, null);
        Set<String> out = new HashSet<String>();
        JSONArray rows = new JSONArray(reply.text);
        for (int i = 0; i < rows.length(); i++) {
            JSONObject one = rows.optJSONObject(i);
            if (one != null) out.add(one.optString("badge_id"));
        }
        return out;
    }

    /** Whether the "new update" window is switched on for everybody. */
    static boolean updateOn(Context c) throws Exception {
        Reply reply = authed(c, "GET", "/rest/v1/notice?select=update_on&id=eq.1", null, null);
        JSONArray rows = new JSONArray(reply.text);
        return rows.length() > 0 && rows.getJSONObject(0).optBoolean("update_on", false);
    }

    static void setUpdate(Context c, boolean on) throws Exception {
        JSONObject row = new JSONObject().put("id", 1).put("update_on", on);
        authed(c, "POST", "/rest/v1/notice?on_conflict=id", row.toString(),
                "resolution=merge-duplicates,return=minimal");
    }

    static void grant(Context c, String badge, String uid) throws Exception {
        JSONObject row = new JSONObject().put("badge_id", badge).put("uid", uid);
        authed(c, "POST", "/rest/v1/held?on_conflict=badge_id,uid", row.toString(),
                "resolution=ignore-duplicates,return=minimal");
    }

    static void takeAway(Context c, String badge, String uid) throws Exception {
        authed(c, "DELETE", "/rest/v1/held?badge_id=eq." + enc(badge) + "&uid=eq." + enc(uid), null, "return=minimal");
    }

    // --------------------------------------------------------------- http

    private static String enc(String text) throws Exception {
        return URLEncoder.encode(text, "UTF-8");
    }

    private static Reply authed(Context c, String method, String path, String body, String prefer) throws Exception {
        ensure(c);
        Reply reply = send(method, path, body, access, prefer);
        if (reply.code == 401 || reply.code == 403) throw new Denied("denied");
        if (reply.code >= 300) throw new IOException("http " + reply.code + " " + reply.text);
        return reply;
    }

    private static Reply send(String method, String path, String body, String token, String prefer) throws Exception {
        HttpURLConnection http = (HttpURLConnection) new URL(URL_BASE + path).openConnection();
        try {
            http.setRequestMethod(method);
            http.setConnectTimeout(15000);
            http.setReadTimeout(20000);
            http.setRequestProperty("apikey", KEY);
            if (token != null) http.setRequestProperty("Authorization", "Bearer " + token);
            http.setRequestProperty("Content-Type", "application/json");
            if (prefer != null) http.setRequestProperty("Prefer", prefer);
            if (body != null) {
                http.setDoOutput(true);
                OutputStream out = http.getOutputStream();
                try {
                    out.write(body.getBytes("UTF-8"));
                } finally {
                    out.close();
                }
            }
            Reply reply = new Reply();
            reply.code = http.getResponseCode();
            InputStream in = reply.code >= 400 ? http.getErrorStream() : http.getInputStream();
            if (in != null) {
                try {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int n;
                    while ((n = in.read(buffer)) > 0) bytes.write(buffer, 0, n);
                    reply.text = new String(bytes.toByteArray(), "UTF-8");
                } finally {
                    in.close();
                }
            }
            return reply;
        } finally {
            http.disconnect();
        }
    }
}
