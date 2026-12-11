// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.json.JSONObject;

/** Narrow client for the installed AirPlay receiver's documented, permission-protected API. */
final class AirPlaySettings {
    static final String PACKAGE = "io.github.jqssun.airplay";
    private static final String[] KEYS = {"server_name", "allow_new_conn", "require_pin", "boot_auto_start"};
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Set<String> pending = new HashSet<>();
    private static Map<String, String> values = Collections.emptyMap();
    private static String state = "Checking\u2026";
    private static long readSequence;
    private AirPlaySettings() { }

    static String value(String key) { return values.getOrDefault(key, state); }
    static boolean hasValue(String key) { return values.containsKey(key); }

    static String enabled(String key) {
        if (pending.contains(key)) return "Updating\u2026";
        String value = value(key);
        return "true".equals(value) ? "On" : "false".equals(value) ? "Off" : value;
    }

    private static Intent request(String action) {
        return new Intent(PACKAGE + "." + action)
                .setComponent(new ComponentName(PACKAGE, PACKAGE + ".SettingsReceiver"))
                .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
    }

    static boolean allowed(Context c) {
        return c.checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean visible(SettingsActivity s) {
        return !s.isFinishing() && !s.isDestroyed() && "AirPlay".equals(s.page);
    }

    private static void refresh(SettingsActivity s) {
        if (visible(s)) s.refreshAll();
    }

    private static void invalidate() {
        ++readSequence;
        values = Collections.emptyMap();
        state = "Checking\u2026";
    }

    private static boolean validValue(String key, String value) {
        if (value == null) return false;
        if ("server_name".equals(key)) return !value.trim().isEmpty() && value.length() <= 64;
        return "true".equals(value) || "false".equals(value);
    }

    static void read(SettingsActivity s) {
        final long sequence = ++readSequence;
        values = Collections.emptyMap();
        state = allowed(s) ? "Checking\u2026" : "Setup Required";
        if (!allowed(s)) { refresh(s); return; }
        Runnable timeout = () -> {
            if (sequence != readSequence) return;
            ++readSequence;
            state = "Unavailable";
            refresh(s);
        };
        MAIN.postDelayed(timeout, 5000);
        try {
            s.sendOrderedBroadcast(request("LIST_SETTINGS"), null, new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    MAIN.removeCallbacks(timeout);
                    if (sequence != readSequence) return;
                    state = "Unavailable";
                    if (getResultCode() == Activity.RESULT_OK && getResultData() != null) {
                        try {
                            JSONObject response = new JSONObject(getResultData());
                            Map<String, String> next = new HashMap<>();
                            for (String key : KEYS) {
                                JSONObject setting = response.optJSONObject(key);
                                String value = setting == null || setting.isNull("value") ? null : setting.optString("value", null);
                                if (validValue(key, value)) next.put(key, value);
                            }
                            values = Collections.unmodifiableMap(next);
                        } catch (org.json.JSONException ignored) {
                            // Never retain a stale success value after a failed refresh.
                        }
                    }
                    refresh(s);
                }
            }, null, Activity.RESULT_CANCELED, null, null);
        } catch (SecurityException | IllegalArgumentException e) {
            MAIN.removeCallbacks(timeout);
            if (sequence == readSequence) { state = "Unavailable"; refresh(s); }
        }
    }

    static void set(SettingsActivity s, String key, String value) {
        boolean valid = Arrays.asList(KEYS).contains(key) && validValue(key, value);
        if (!valid || !allowed(s)) {
            if (visible(s)) TvToast.show(s, "AirPlay setup is required for this control.");
            return;
        }
        if (!pending.add(key)) return;
        invalidate();
        refresh(s);
        final boolean[] complete = {false};
        Runnable timeout = () -> {
            if (complete[0]) return;
            complete[0] = true;
            pending.remove(key);
            invalidate();
            if (visible(s)) TvToast.show(s, "AirPlay didn't respond. Check the receiver and try again.");
            if (visible(s)) read(s);
        };
        MAIN.postDelayed(timeout, 5000);
        try {
            s.sendOrderedBroadcast(request("SET_SETTING").putExtra("key", key).putExtra("value", value), null,
                    new BroadcastReceiver() {
                        @Override public void onReceive(Context c, Intent i) {
                            if (complete[0]) return;
                            complete[0] = true;
                            MAIN.removeCallbacks(timeout);
                            pending.remove(key);
                            invalidate();
                            if (getResultCode() != Activity.RESULT_OK && visible(s)) {
                                TvToast.show(s, "AirPlay didn't accept this change.");
                            }
                            if (visible(s)) read(s);
                        }
                    }, null, Activity.RESULT_CANCELED, null, null);
        } catch (SecurityException | IllegalArgumentException e) {
            complete[0] = true;
            MAIN.removeCallbacks(timeout);
            pending.remove(key);
            invalidate();
            if (visible(s)) TvToast.show(s, "This AirPlay control isn't available.");
            if (visible(s)) read(s);
        }
    }

    static void toggle(SettingsActivity s, String key) {
        String current = value(key);
        if ("true".equals(current) || "false".equals(current)) set(s, key, "true".equals(current) ? "false" : "true");
        else {
            if (visible(s)) TvToast.show(s, "Wait for AirPlay settings to load.");
            read(s);
        }
    }
}
