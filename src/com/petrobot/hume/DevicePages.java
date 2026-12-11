// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.provider.Settings;
import android.widget.Toast;

/** Device controls backed by actual platform state; privileged configuration stays with Android. */
final class DevicePages {
    private DevicePages() { }

    static boolean show(SettingsActivity s, String page) {
        if (page.startsWith("app:")) { app(s, page.substring(4)); return true; }
        if (page.startsWith("wifi:")) { NetPages.networkPage(s, page.substring(5)); return true; }
        if (page.startsWith("bt:")) { NetPages.devicePage(s, page.substring(3)); return true; }
        switch (page) {
            case "General": general(s); break;
            case "Video and Audio": videoAudio(s); break;
            case "Remotes and Devices": remotes(s); break;
            case "Accessibility": accessibility(s); break;
            case "Apps": apps(s); break;
            case "Network": network(s); break;
            case "System": system(s); break;
            case "AirPlay": airplay(s); break;
            case "Bluetooth": NetPages.bluetoothPage(s); break;
            case "Wi-Fi": NetPages.wifiPage(s); break;
            case "Manage Apps": manageApps(s); break;
            case "Screen Saver": screenSaver(s); break;
            default: return false;
        }
        return true;
    }

    static String title(Context c, String page) {
        if (!page.startsWith("app:")) return page;
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(page.substring(4), 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { return "App"; }
    }

    static String connection(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "Not Available";
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            if (caps == null) return "Not Connected";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            return "Connected";
        } catch (SecurityException | IllegalStateException e) { return "Not Available"; }
    }

    static String address(Context c) {
        return address(c, false);
    }

    static String address(Context c, boolean wifiOnly) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return "Not Available";
            Network n = cm.getActiveNetwork();
            NetworkCapabilities caps = n == null ? null : cm.getNetworkCapabilities(n);
            if (wifiOnly && (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))) return "Not Available";
            LinkProperties props = n == null ? null : cm.getLinkProperties(n);
            if (props != null) {
                for (LinkAddress a : props.getLinkAddresses()) {
                    if (a.getAddress() instanceof java.net.Inet4Address) return a.getAddress().getHostAddress();
                }
            }
            return "Not Available";
        } catch (SecurityException | IllegalStateException e) { return "Not Available"; }
    }

    static void open(SettingsActivity s, String action) {
        if (!Suggestions.start(s, new Intent(action))) {
            TvToast.show(s, "This setting isn't available on this TV.");
        }
    }

    /** Read-only data keeps keyboard focus but does not pretend to be an actionable control. */
    static void info(SettingsActivity s, String label, SettingsActivity.Value value) {
        android.view.View row = s.row(label, () -> {
            try { return value.get(); }
            catch (SecurityException | IllegalStateException e) { return "Not Available"; }
        }, () -> { });
        row.setClickable(false);
        row.setLongClickable(false);
    }

    static void general(SettingsActivity s) {
        s.nav(SettingsActivity.ABOUT, () -> "");
        s.row("Appearance", () -> AppleArt.modeName(s), () -> {
            int current = Math.max(0, java.util.Arrays.asList(AppleArt.MODE_KEYS).indexOf(AppleArt.mode(s)));
            s.dialog("Appearance").setSingleChoiceItems(AppleArt.MODE_NAMES, current, (d, which) -> {
                boolean wasLight = AppleArt.light(s);
                AppleArt.setMode(s, AppleArt.MODE_KEYS[which]);
                d.dismiss();
                if (AppleArt.light(s) != wasLight) s.recreate();
                else s.refreshAll();
            }).show();
        });
        s.row("Wallpaper", () -> {
            String key = Profiles.homePrefs(s).getString("wallpaper", "deep");
            int i = java.util.Arrays.asList(MainActivity.WALL_KEYS).indexOf(key);
            return MainActivity.WALL_NAMES[Math.max(0, i)];
        }, () -> {
            String key = Profiles.homePrefs(s).getString("wallpaper", "deep");
            int current = Math.max(0, java.util.Arrays.asList(MainActivity.WALL_KEYS).indexOf(key));
            s.dialog("Wallpaper").setSingleChoiceItems(MainActivity.WALL_NAMES, current, (d, which) -> {
                Profiles.homePrefs(s).edit().putString("wallpaper", MainActivity.WALL_KEYS[which]).apply();
                d.dismiss();
                s.refreshAll();
            }).show();
        });
        s.nav("Screen Saver", s::dreamLabel);
        s.row("Sleep After", () -> durationName(secureLong(s, "sleep_timeout", -1)), () -> {
            long[] values = {-1, 15 * 60000L, 30 * 60000L, 60 * 60000L, 5 * 3600000L, 10 * 3600000L};
            String[] names = {"Never", "15 Minutes", "30 Minutes", "1 Hour", "5 Hours", "10 Hours"};
            int current = indexOf(values, secureLong(s, "sleep_timeout", -1));
            s.dialog("Sleep After").setSingleChoiceItems(names, Math.max(0, current), (d, w) -> {
                if (!putSecure(s, "sleep_timeout", String.valueOf(values[w]))) denied(s);
                d.dismiss();
            }).show();
        });
        info(s, "Language", () -> java.util.Locale.getDefault().getDisplayLanguage());
        s.nav(SettingsActivity.SHELF, () -> "");
    }

    static void videoAudio(SettingsActivity s) {
        info(s, "Format", () -> {
            android.view.Display.Mode mode = s.getWindowManager().getDefaultDisplay().getMode();
            int h = mode.getPhysicalHeight();
            String res = h >= 2160 ? "4K" : h >= 1080 ? "1080p" : h >= 720 ? "720p" : h + "p";
            return res + " SDR " + Math.round(mode.getRefreshRate()) + "Hz";
        });
        AudioManager audio = (AudioManager) s.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) {
            info(s, "Audio", () -> "Not Available");
            return;
        }
        s.row("Volume", () -> volume(audio), () -> {
            if (audio.isVolumeFixed()) {
                s.dialog("Volume").setMessage("Volume is controlled by your TV or audio receiver.").setPositiveButton("Done", null).show();
                return;
            }
            int max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            CharSequence[] values = new CharSequence[max + 1];
            for (int i = 0; i <= max; i++) values[i] = Math.round(100f * i / Math.max(1, max)) + "%";
            s.dialog("Volume").setSingleChoiceItems(values, audio.getStreamVolume(AudioManager.STREAM_MUSIC), (d, value) -> {
                try { audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0); }
                catch (SecurityException | IllegalArgumentException e) {
                    TvToast.show(s, "Volume couldn't be changed on this TV.");
                }
                d.dismiss();
                s.refreshAll();
            }).show();
        });
        s.row("Navigation Clicks", () -> Clicks.enabled(s) ? "On" : "Off",
                () -> Clicks.setEnabled(s, !Clicks.enabled(s)));
        info(s, "Audio Output", () -> audioOutput(audio));
    }

    /** tvOS delete confirmation; Android retains final confirmation. */
    static void confirmDelete(android.app.Activity a, String pkg, String label) {
        Clicks.dialog(a).setTitle("Delete \u201c" + label + "\u201d?")
                .setMessage("Deleting this app will also delete its data.")
                .setPositiveButton("Delete", (d, w) -> {
                    // Android asks for final confirmation.
                    Suggestions.start(a, new Intent(Intent.ACTION_DELETE, android.net.Uri.parse("package:" + pkg)));
                })
                .setNegativeButton("Cancel", null).show();
    }

    static long secureLong(Context c, String key, long fallback) {
        try { return Long.parseLong(Settings.Secure.getString(c.getContentResolver(), key)); }
        catch (RuntimeException e) { return fallback; }
    }

    static boolean putSecure(Context c, String key, String value) {
        try { return Settings.Secure.putString(c.getContentResolver(), key, value); }
        catch (SecurityException e) { return false; }
    }

    static boolean putSystemInt(Context c, String key, int value) {
        try { return Settings.System.putInt(c.getContentResolver(), key, value); }
        catch (SecurityException | IllegalArgumentException e) { return false; }
    }

    static void denied(Context c) {
        TvToast.show(c, "This TV didn't allow that change.");
    }

    static int indexOf(long[] values, long v) {
        for (int i = 0; i < values.length; i++) if (values[i] == v) return i;
        return -1;
    }

    static String durationName(long ms) {
        if (ms <= 0 || ms >= Integer.MAX_VALUE) return "Never";
        long min = ms / 60000;
        if (min < 60) return min + (min == 1 ? " Minute" : " Minutes");
        long h = min / 60;
        return h + (h == 1 ? " Hour" : " Hours");
    }

    /** tvOS Screen Saver page: type, start delay and a preview, backed by the system screensaver settings. */
    static void screenSaver(SettingsActivity s) {
        final String aerial = "com.neilturner.aerialviews/.ui.screensaver.DreamActivity";
        final String basic = "com.android.dreams.basic/.Colors";
        s.row("Type", s::dreamLabel, () -> {
            String[] names = {"Aerial", "Colors", "None"};
            String comp = Settings.Secure.getString(s.getContentResolver(), "screensaver_components");
            boolean on = !"0".equals(Settings.Secure.getString(s.getContentResolver(), "screensaver_enabled"));
            int cur = !on ? 2 : comp != null && comp.startsWith("com.neilturner") ? 0 : 1;
            s.dialog("Type").setSingleChoiceItems(names, cur, (d, w) -> {
                boolean ok = putSecure(s, "screensaver_enabled", w == 2 ? "0" : "1");
                if (w < 2) ok &= putSecure(s, "screensaver_components", w == 0 ? aerial : basic);
                if (!ok) denied(s);
                d.dismiss();
            }).show();
        });
        s.row("Start After", () -> durationName(Settings.System.getLong(s.getContentResolver(),
                Settings.System.SCREEN_OFF_TIMEOUT, -1)), () -> {
            int[] mins = {2, 5, 10, 15, 30, 60};
            String[] names = new String[mins.length];
            for (int i = 0; i < mins.length; i++) names[i] = durationName(mins[i] * 60000L);
            long cur = Settings.System.getLong(s.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, -1);
            int sel = 0;
            for (int i = 0; i < mins.length; i++) if (mins[i] * 60000L == cur) sel = i;
            s.dialog("Start After").setSingleChoiceItems(names, sel, (d, w) -> {
                if (!putSystemInt(s, Settings.System.SCREEN_OFF_TIMEOUT, mins[w] * 60000)) denied(s);
                d.dismiss();
            }).show();
        });
        s.row("Preview", () -> "", () -> {
            Intent i = new Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!Suggestions.start(s, i)) denied(s);
        });
    }

    static String volume(AudioManager a) {
        if (a.isVolumeFixed()) return "Controlled by TV";
        return Math.round(100f * a.getStreamVolume(AudioManager.STREAM_MUSIC)
                / Math.max(1, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC))) + "%";
    }

    static String audioOutput(AudioManager a) {
        java.util.Set<String> outputs = new java.util.LinkedHashSet<>();
        for (android.media.AudioDeviceInfo d : a.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (d.getType() == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) outputs.add(d.getProductName().toString());
            if (d.getType() == android.media.AudioDeviceInfo.TYPE_HDMI
                    || d.getType() == android.media.AudioDeviceInfo.TYPE_HDMI_ARC) outputs.add("HDMI");
            if (d.getType() == android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) outputs.add("TV Speakers");
            if (d.getType() == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES
                    || d.getType() == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET) outputs.add("Headphones");
            if (d.getType() == android.media.AudioDeviceInfo.TYPE_USB_DEVICE
                    || d.getType() == android.media.AudioDeviceInfo.TYPE_USB_HEADSET) outputs.add(d.getProductName().toString());
        }
        return outputs.isEmpty() ? "Not Available" : String.join(", ", outputs);
    }

    static void remotes(SettingsActivity s) {
        s.row("Remote App and Devices", () -> "iPhone", () ->
                s.dialog("Remote App and Devices").setMessage("Open Control Center on your iPhone, choose Apple TV Remote, then select this TV. Both devices must be on the same network.\n\nThe remote receiver runs separately from Home and starts with the TV.")
                        .setPositiveButton("Done", null).show());
        s.nav("Bluetooth", () -> "");
        info(s, "Home Button", () -> "Home Screen");
    }

    static void accessibility(SettingsActivity s) {
        s.row("Reduce Motion", () -> Motion.level() == 0 ? "Off" : "On", () -> {
            Motion.set(s, Motion.level() == 0 ? 1 : 0);
        });
        s.row("Motion", () -> Motion.NAMES[Motion.level()], () ->
                s.dialog("Motion").setSingleChoiceItems(Motion.NAMES, Motion.level(), (d, value) -> {
                    Motion.set(s, value);
                    d.dismiss();
                    s.refreshAll();
                }).show());
        s.row("Navigation Clicks", () -> Clicks.enabled(s) ? "On" : "Off",
                () -> Clicks.setEnabled(s, !Clicks.enabled(s)));
    }

    static void apps(SettingsActivity s) {
        s.nav(SettingsActivity.SHELF, () -> "");
        s.nav("Manage Apps", () -> "");
        s.row("Reset Home Screen Layout", () -> "", () ->
                s.dialog("Reset Home Screen Layout?").setMessage("Restore the default app order. Your apps and their data are kept.")
                        .setNegativeButton("Cancel", null).setPositiveButton("Reset", (d, w) -> {
                            Profiles.homePrefs(s).edit().remove("order").remove("hidden").remove("curated_layout_version").apply();
                        }).show());
    }

    static void network(SettingsActivity s) {
        info(s, "Connection", () -> connection(s));
        info(s, "IP Address", () -> address(s));
        s.nav("Wi-Fi", () -> wifiName(s));
    }

    @SuppressWarnings("deprecation")
    static String wifiName(Context c) {
        try {
            android.net.wifi.WifiManager wifi = (android.net.wifi.WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return "Not Available";
            if (!wifi.isWifiEnabled()) return "Off";
            android.net.wifi.WifiInfo current = wifi.getConnectionInfo();
            if (current == null) return "Not Available";
            String name = current.getSSID();
            if (name == null || name.isEmpty() || name.equals("\"\"") || name.contains("unknown ssid"))
                return "Wi-Fi".equals(connection(c)) ? "Name Not Available" : "Not Available";
            return name.length() >= 2 && name.startsWith("\"") && name.endsWith("\"") ? name.substring(1, name.length() - 1) : name;
        } catch (SecurityException | IllegalStateException e) { return "Not Available"; }
    }

    static String deviceName(android.bluetooth.BluetoothDevice d) {
        String name;
        try { name = d.getName(); } catch (SecurityException e) { name = null; }
        return name == null || name.trim().isEmpty() ? "Bluetooth Accessory" : name;
    }

    static void manageApps(SettingsActivity s) {
        PackageManager pm = s.getPackageManager();
        java.util.Map<String, android.content.pm.ResolveInfo> unique = new java.util.TreeMap<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(s.getPackageName()) || pkg.equals("com.petrobot.hume")
                        || pkg.startsWith("com.ref.") || pkg.equals("com.apps.updater")
                        || pkg.equals("com.firmware.update") || pkg.equals("com.sdapp.emailsender")
                        || pkg.equals("com.corvofeng.fakeatv") || pkg.equals("com.tataelxsi.icx")
                        || pkg.equals("com.neilturner.aerialviews")) continue;
                if (!unique.containsKey(pkg)) unique.put(pkg, r);
            }
        }
        java.util.List<android.content.pm.ResolveInfo> apps = new java.util.ArrayList<>(unique.values());
        apps.sort((a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
        for (android.content.pm.ResolveInfo r : apps) {
            String pkg = r.activityInfo.packageName;
            s.row(r.loadLabel(pm).toString(), () -> "›", () -> s.show("app:" + pkg));
        }
        if (apps.isEmpty()) info(s, "Apps", () -> "No Launchable Apps");
    }

    static void app(SettingsActivity s, String pkg) {
        try {
            android.content.pm.PackageInfo info = s.getPackageManager().getPackageInfo(pkg, 0);
            s.row("Open", () -> "", () -> {
                Intent launch = s.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                if (launch == null) launch = s.getPackageManager().getLaunchIntentForPackage(pkg);
                if (launch == null || !Suggestions.start(s, launch)) {
                    TvToast.show(s, "This app couldn't be opened.");
                }
            });
            info(s, "Version", () -> {
                try {
                    String version = s.getPackageManager().getPackageInfo(pkg, 0).versionName;
                    return version == null ? "Not Available" : version;
                } catch (PackageManager.NameNotFoundException e) { return "No Longer Installed"; }
            });
            s.row("Force Quit", () -> "", () -> {
                android.app.ActivityManager am = (android.app.ActivityManager) s.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) am.killBackgroundProcesses(pkg);
                TvToast.show(s, "Closed");
            });
            boolean system = (info.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
            if (!system) s.row("Delete App", () -> "", () -> confirmDelete(s, pkg, title(s, "app:" + pkg)));
        } catch (PackageManager.NameNotFoundException e) {
            info(s, "App", () -> "No Longer Installed");
        }
    }

    static void system(SettingsActivity s) {
        s.nav(SettingsActivity.ABOUT, () -> "");
        s.row("Home Screen", () -> Perms.isDefaultHome(s) ? "Veylo" : "Set Default",
                () -> Perms.requestDefaultHome(s));
        s.row("Sleep Now", () -> "", () -> {
            if (!SleepReceiver.sleepNow(s)) Perms.requestAccessibility(s, "Allow the Home accessibility service to put the TV to sleep.");
        });
        s.nav(SettingsActivity.PERMS, () -> "");
    }

    static void airplay(SettingsActivity s) {
        Intent launch = s.getPackageManager().getLaunchIntentForPackage("io.github.jqssun.airplay");
        if (launch == null) launch = s.getPackageManager().getLeanbackLaunchIntentForPackage("io.github.jqssun.airplay");
        final Intent target = launch;
        boolean installed;
        try { s.getPackageManager().getApplicationInfo(AirPlaySettings.PACKAGE, 0); installed = true; }
        catch (PackageManager.NameNotFoundException e) { installed = false; }
        final boolean receiverInstalled = installed;
        if (receiverInstalled) {
            AirPlaySettings.read(s);
            s.row("Allow Connections", () -> AirPlaySettings.enabled("allow_new_conn"),
                    () -> AirPlaySettings.toggle(s, "allow_new_conn"));
            s.row("Name", () -> AirPlaySettings.value("server_name"), () -> {
                if (!AirPlaySettings.hasValue("server_name")) {
                    TvToast.show(s, "Wait for AirPlay settings to load.");
                    AirPlaySettings.read(s);
                    return;
                }
                android.widget.EditText input = new android.widget.EditText(s);
                input.setSingleLine(true);
                input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
                input.setText(AirPlaySettings.value("server_name"));
                s.dialog("Name").setView(input).setNegativeButton("Cancel", null)
                        .setPositiveButton("Done", (d, w) -> {
                            String name = input.getText().toString().trim();
                            if (!name.isEmpty() && name.length() <= 64) AirPlaySettings.set(s, "server_name", name);
                            else TvToast.show(s, "Enter a name using 1 to 64 characters.");
                        }).show();
            });
            s.row("Require Code", () -> AirPlaySettings.enabled("require_pin"),
                    () -> AirPlaySettings.toggle(s, "require_pin"));
            s.row("Start Automatically", () -> AirPlaySettings.enabled("boot_auto_start"),
                    () -> AirPlaySettings.toggle(s, "boot_auto_start"));
        }
        s.row("Advanced Receiver Settings", () -> receiverInstalled ? "" : "Not Installed", () -> {
            if (target != null && Suggestions.start(s, target)) return;
            s.dialog("AirPlay").setMessage(receiverInstalled ? "The receiver's settings screen isn't available. The controls above use its protected settings connection."
                    : "No AirPlay receiver is installed on this TV.").setPositiveButton("Done", null).show();
        });
    }
}
