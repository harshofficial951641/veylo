// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Native Wi-Fi and Bluetooth pages (tvOS Network > Wi-Fi, Remotes and Devices > Bluetooth), so
 * joining networks and pairing accessories never leaves for Android's settings app. Uses the
 * WifiManager/BluetoothAdapter calls available to this app's legacy target SDK.
 */
@SuppressWarnings("deprecation")
final class NetPages {
    private NetPages() { }

    // ------------------------------------------------------------------ Wi-Fi

    static WifiManager wifi(Context c) {
        return (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    static String unquote(String s) {
        if (s == null) return "";
        return s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"") ? s.substring(1, s.length() - 1) : s;
    }

    static String currentSsid(WifiManager w) {
        try {
            WifiInfo info = w.getConnectionInfo();
            if (info == null || info.getNetworkId() == -1) return "";
            String ssid = unquote(info.getSSID());
            return ssid.contains("unknown ssid") ? "" : ssid;
        } catch (SecurityException e) {
            return "";
        }
    }

    static boolean secured(ScanResult r) {
        String c = r.capabilities == null ? "" : r.capabilities;
        return c.contains("WEP") || c.contains("PSK") || c.contains("SAE") || c.contains("EAP");
    }

    static void wifiPage(SettingsActivity s) {
        WifiManager w = wifi(s);
        if (w == null) {
            DevicePages.info(s, "Wi-Fi", () -> "Not Available");
            return;
        }
        s.row("Wi-Fi", () -> w.isWifiEnabled() ? "On" : "Off", () -> {
            boolean on = !w.isWifiEnabled();
            if (!w.setWifiEnabled(on)) DevicePages.denied(s);
            s.handler.postDelayed(s::rerender, 1500);
        });
        if (!w.isWifiEnabled()) return;

        String current = currentSsid(w);
        Map<String, ScanResult> best = new LinkedHashMap<>();
        List<ScanResult> results;
        try { results = w.getScanResults(); } catch (SecurityException e) { results = new ArrayList<>(); }
        results.sort((a, b) -> Integer.compare(b.level, a.level));
        for (ScanResult r : results) {
            if (r.SSID == null || r.SSID.trim().isEmpty() || best.containsKey(r.SSID)) continue;
            best.put(r.SSID, r);
        }

        if (!current.isEmpty()) {
            ScanResult cr = best.remove(current);
            android.view.View row = s.row(current, () -> "", () -> s.show("wifi:" + current), false);
            s.checked(row, true);
            s.trailing(row, AppleArt.wifi(s, levelOf(w, cr), s.pal));
        }
        s.section("Other Networks");
        for (ScanResult r : best.values()) {
            String ssid = r.SSID;
            boolean lock = secured(r);
            android.view.View row = s.row(ssid, () -> "", () -> join(s, w, r));
            s.trailing(row, AppleArt.wifi(s, WifiManager.calculateSignalLevel(r.level, 4), s.pal));
            if (lock) s.trailing(row, AppleArt.lock(s, s.pal));
        }
        if (best.isEmpty()) DevicePages.info(s, "Searching…", () -> "");
        s.row("Other Network…", () -> "", () -> otherNetwork(s, w));

        // Live list: rescan now and refresh when results or the connection change.
        s.pageReceiver(new BroadcastReceiver() {
            long last;
            @Override public void onReceive(Context c, Intent i) {
                long now = System.currentTimeMillis();
                if (now - last < 1200) return;
                last = now;
                s.handler.post(s::rerender);
            }
        }, filter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION,
                WifiManager.WIFI_STATE_CHANGED_ACTION));
        try { w.startScan(); } catch (SecurityException ignored) { }
    }

    static int levelOf(WifiManager w, ScanResult r) {
        try {
            WifiInfo info = w.getConnectionInfo();
            int rssi = info != null && info.getRssi() > -127 ? info.getRssi() : r != null ? r.level : -70;
            return WifiManager.calculateSignalLevel(rssi, 4);
        } catch (SecurityException e) {
            return 3;
        }
    }

    static IntentFilter filter(String... actions) {
        IntentFilter f = new IntentFilter();
        for (String a : actions) f.addAction(a);
        return f;
    }

    /** Saved networks are rejoined directly; open ones join at once; secured ones ask for the password. */
    static void join(SettingsActivity s, WifiManager w, ScanResult r) {
        String quoted = "\"" + r.SSID + "\"";
        try {
            List<WifiConfiguration> saved = w.getConfiguredNetworks();
            if (saved != null) {
                for (WifiConfiguration c : saved) {
                    if (quoted.equals(c.SSID) && w.enableNetwork(c.networkId, true)) {
                        w.reconnect();
                        TvToast.show(s, "Joining " + r.SSID + "…");
                        return;
                    }
                }
            }
        } catch (SecurityException ignored) { }
        if (!secured(r)) {
            connect(s, w, r.SSID, null, r.capabilities);
            return;
        }
        askPassword(s, r.SSID, pw -> connect(s, w, r.SSID, pw, r.capabilities));
    }

    interface Text { void done(String value); }

    static void askPassword(SettingsActivity s, String ssid, Text done) {
        EditText in = new EditText(s);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        in.setHint("Password");
        FrameLayout box = new FrameLayout(s);
        int pad = Ui.px(s, 14);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(in);
        s.dialog("Enter the password for “" + ssid + "”").setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Join", (d, x) -> {
                    String pw = in.getText().toString();
                    if (pw.length() < 8) {
                        TvToast.show(s, "Wi-Fi passwords have at least 8 characters.");
                        return;
                    }
                    done.done(pw);
                }).show();
        in.requestFocus();
    }

    static void otherNetwork(SettingsActivity s, WifiManager w) {
        EditText in = new EditText(s);
        in.setSingleLine(true);
        in.setHint("Network Name");
        FrameLayout box = new FrameLayout(s);
        int pad = Ui.px(s, 14);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(in);
        s.dialog("Other Network").setView(box).setNegativeButton("Cancel", null)
                .setPositiveButton("Next", (d, x) -> {
                    String ssid = in.getText().toString().trim();
                    if (ssid.isEmpty()) return;
                    askPassword(s, ssid, pw -> connect(s, w, ssid, pw, "[WPA2-PSK]"));
                }).show();
        in.requestFocus();
    }

    static void connect(SettingsActivity s, WifiManager w, String ssid, String password, String caps) {
        WifiConfiguration c = new WifiConfiguration();
        c.SSID = "\"" + ssid + "\"";
        caps = caps == null ? "" : caps;
        if (password == null) {
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        } else if (caps.contains("WEP")) {
            c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN);
            c.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.SHARED);
            c.wepKeys[0] = "\"" + password + "\"";
            c.wepTxKeyIndex = 0;
        } else {
            if (caps.contains("SAE") && !caps.contains("PSK") && android.os.Build.VERSION.SDK_INT >= 30) {
                c.setSecurityParams(WifiConfiguration.SECURITY_TYPE_SAE);
            }
            c.preSharedKey = "\"" + password + "\"";
        }
        int id = -1;
        try { id = w.addNetwork(c); } catch (SecurityException ignored) { }
        if (id == -1) {
            TvToast.show(s, "Couldn't join “" + ssid + "”.");
            return;
        }
        w.disconnect();
        w.enableNetwork(id, true);
        w.reconnect();
        TvToast.show(s, "Joining " + ssid + "…");
    }

    /** The joined network: its details and Forget. */
    static void networkPage(SettingsActivity s, String ssid) {
        WifiManager w = wifi(s);
        DevicePages.info(s, "Status", () -> ssid.equals(currentSsid(w)) ? "Connected" : "Not Connected");
        DevicePages.info(s, "IP Address", () -> DevicePages.address(s, true));
        DevicePages.info(s, "Signal Strength", () -> new String[]{"Weak", "Fair", "Good", "Excellent"}[levelOf(w, null)]);
        DevicePages.info(s, "Link Speed", () -> {
            WifiInfo i = w.getConnectionInfo();
            return i == null || i.getLinkSpeed() < 0 ? "Not Available" : i.getLinkSpeed() + " Mbps";
        });
        s.row("Forget Network", () -> "", () -> {
            boolean done = false;
            try {
                List<WifiConfiguration> saved = w.getConfiguredNetworks();
                if (saved != null) for (WifiConfiguration c : saved) {
                    if (("\"" + ssid + "\"").equals(c.SSID)) done |= w.removeNetwork(c.networkId);
                }
            } catch (SecurityException ignored) { }
            if (done) {
                TvToast.show(s, "Forgot " + ssid);
                s.onBackPressed();
            } else {
                TvToast.show(s, "This network was saved by the TV's setup and can't be forgotten here.");
            }
        });
    }

    // ------------------------------------------------------------------ Bluetooth

    static final Map<String, BluetoothDevice> found = new LinkedHashMap<>();

    static String name(BluetoothDevice d) {
        return DevicePages.deviceName(d);
    }

    static void bluetoothPage(SettingsActivity s) {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null) {
            DevicePages.info(s, "Bluetooth", () -> "Not Available");
            return;
        }
        s.row("Bluetooth", () -> a.isEnabled() ? "On" : "Off", () -> {
            boolean ok;
            try { ok = a.isEnabled() ? a.disable() : a.enable(); } catch (SecurityException e) { ok = false; }
            if (!ok) DevicePages.denied(s);
            s.handler.postDelayed(s::rerender, 1800);
        });
        if (!a.isEnabled()) return;
        List<BluetoothDevice> bonded;
        try { bonded = new ArrayList<>(a.getBondedDevices()); } catch (SecurityException e) { bonded = new ArrayList<>(); }
        bonded.sort((x, y) -> name(x).compareToIgnoreCase(name(y)));
        s.section("My Devices");
        for (BluetoothDevice d : bonded) {
            s.row(name(d), () -> connected(d) ? "Connected" : "Not Connected", () -> s.show("bt:" + d.getAddress()), true);
            found.remove(d.getAddress());
        }
        if (bonded.isEmpty()) DevicePages.info(s, "No Devices", () -> "");
        s.section("Other Devices");
        for (BluetoothDevice d : new ArrayList<>(found.values())) {
            if (d.getBondState() == BluetoothDevice.BOND_BONDED) continue;
            s.row(name(d), () -> d.getBondState() == BluetoothDevice.BOND_BONDING ? "Pairing…" : "", () -> {
                try {
                    if (!d.createBond()) DevicePages.denied(s);
                } catch (SecurityException e) {
                    DevicePages.denied(s);
                }
            });
        }
        if (found.isEmpty()) DevicePages.info(s, "Searching…", () -> "");

        s.pageReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (BluetoothDevice.ACTION_FOUND.equals(i.getAction()) && d != null) {
                    String n;
                    try { n = d.getName(); } catch (SecurityException e) { n = null; }
                    if (n == null || n.trim().isEmpty() || found.containsKey(d.getAddress())) return;
                    found.put(d.getAddress(), d);
                }
                s.handler.removeCallbacks(s::rerender);
                s.handler.postDelayed(s::rerender, 400);
            }
        }, filter(BluetoothDevice.ACTION_FOUND, BluetoothDevice.ACTION_BOND_STATE_CHANGED,
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED,
                BluetoothAdapter.ACTION_STATE_CHANGED, BluetoothAdapter.ACTION_DISCOVERY_FINISHED));
        try {
            if (!a.isDiscovering()) android.util.Log.i("TVHome", "bt startDiscovery=" + a.startDiscovery());
        } catch (SecurityException e) {
            android.util.Log.w("TVHome", "bt discovery denied", e);
        }
        s.onLeave(() -> {
            try { a.cancelDiscovery(); } catch (SecurityException ignored) { }
        });
    }

    static boolean connected(BluetoothDevice d) {
        try {
            return (Boolean) BluetoothDevice.class.getMethod("isConnected").invoke(d);
        } catch (Exception e) {
            return false;
        }
    }

    static void devicePage(SettingsActivity s, String address) {
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        BluetoothDevice d = a == null ? null : a.getRemoteDevice(address);
        if (d == null) return;
        DevicePages.info(s, "Status", () -> connected(d) ? "Connected" : "Not Connected");
        DevicePages.info(s, "Address", () -> address);
        s.row("Forget Device", () -> "", () -> {
            boolean ok;
            try { ok = (Boolean) BluetoothDevice.class.getMethod("removeBond").invoke(d); }
            catch (Exception e) { ok = false; }
            if (ok) {
                TvToast.show(s, "Forgot " + name(d));
                s.onBackPressed();
            } else {
                DevicePages.denied(s);
            }
        });
    }

    static String title(Context c, String page) {
        if (page.startsWith("wifi:")) return page.substring(5);
        if (page.startsWith("bt:")) {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            try { return a == null ? "Device" : name(a.getRemoteDevice(page.substring(3))); }
            catch (IllegalArgumentException e) { return "Device"; }
        }
        return null;
    }
}
