// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * tvOS-style settings: a main list of sections, each opening its own page, with the page's icon
 * and title on the left and its rows on the right; Back returns one level and restores focus.
 *
 * A TMDB token can also be supplied over adb:
 *   adb shell am start -n com.harsh.veylo/.SettingsActivity --es tmdb_token &lt;token&gt;
 */
public class SettingsActivity extends Activity {

    LinearLayout list;
    final List<Runnable> refreshers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        displayConfiguration = new Configuration(getResources().getConfiguration());
        Clicks.init(this);
        Motion.init(this);
        String token = getIntent().getStringExtra("tmdb_token");
        if (token != null && !token.trim().isEmpty()) {
            Suggestions.prefs(this).edit().putString(Suggestions.K_TOKEN, token.trim()).apply();
            Suggestions.changed(this);
            TvToast.show(this, "TMDB connected");
        }
        build();
        if (b != null) {
            ArrayList<String> savedPath = b.getStringArrayList("settings.path");
            if (savedPath != null) backStack.addAll(savedPath);
            Bundle savedFocus = b.getBundle("settings.focus");
            if (savedFocus != null) for (String key : savedFocus.keySet()) focusedRows.put(key, savedFocus.getString(key));
            Bundle savedScroll = b.getBundle("settings.scroll");
            float oldUnit = b.getFloat("settings.unit", layoutUnit);
            float scrollScale = oldUnit > 0 ? layoutUnit / oldUnit : 1f;
            if (savedScroll != null) for (String key : savedScroll.keySet()) {
                scrollPositions.put(key, Math.round(savedScroll.getInt(key) * scrollScale));
            }
            restoringState = true;
            try { render(b.getString("settings.page", ROOT), false); }
            finally { restoringState = false; }
        } else {
            String pg = getIntent().getStringExtra("page");
            if (pg != null) show(pg);
        }
    }

    // Pages keep a native navigation path; rebuilding a page never adds a history entry.
    static final String ROOT = "root", PROFILES = "Profiles and Accounts", SHELF = "Top Shelf", PRESENT = "Presentation",
            INPUTS = "Inputs", WEATHER = "Weather", WATCHING = "Continue Watching", HOME = "Home",
            PERMS = "Permissions", ABOUT = "About", LICENSES = "Open Source";

    FrameLayout leftPane;
    ScrollView scroller;
    String page = ROOT, lastPage = null;
    final Deque<String> backStack = new ArrayDeque<>();
    final Map<String, String> focusedRows = new HashMap<>();
    final Map<String, Integer> scrollPositions = new HashMap<>();
    int renderVersion;
    boolean restoringState;
    Configuration displayConfiguration;
    float layoutUnit;
    final java.util.Map<String, android.view.View> navRows = new java.util.HashMap<>();

    // tvOS Settings geometry on the 960x540 design grid, measured from tvOS 26 references.
    static final float ROW_H = 34f, ROW_GAP = 5f, ROW_RADIUS = 6f, ROW_TEXT = 15.5f;
    static final float LIST_LEFT = 524f, LIST_RIGHT = 46f, LIST_TOP = 86f, ART = 262f;

    AppleArt.Palette pal;
    boolean lightTheme;
    TextView pageTitle;
    FrameLayout root;

    void build() {
        layoutUnit = Ui.unit(this);
        lightTheme = AppleArt.light(this);
        pal = new AppleArt.Palette(lightTheme);
        android.graphics.Point screen = Ui.screen(this);
        root = new FrameLayout(this);
        root.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(),
                AppleArt.backdrop(screen.x, screen.y, lightTheme)));
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(lightTheme ? 0xFFE4E4E8 : 0xFF111113));

        // Left: device artwork (or the app's icon), centred in the left half like tvOS.
        leftPane = new FrameLayout(this);
        FrameLayout.LayoutParams lpLeft = new FrameLayout.LayoutParams(Ui.px(this, LIST_LEFT - 24), ViewGroup.LayoutParams.MATCH_PARENT);
        root.addView(leftPane, lpLeft);

        // Right: the list, scrolling up under the centred title with a soft fade.
        scroller = new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(false);
        scroller.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        scroller.setClipToPadding(false);
        scroller.setClipChildren(false);
        scroller.setVerticalFadingEdgeEnabled(true);
        scroller.setFadingEdgeLength(Ui.px(this, 34));
        scroller.setSmoothScrollingEnabled(true);
        scroller.setPadding(0, Ui.px(this, 12), 0, Ui.px(this, 48));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setPadding(Ui.px(this, 10), 0, Ui.px(this, 10), 0);
        scroller.addView(list);
        FrameLayout.LayoutParams lpList = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lpList.leftMargin = Ui.px(this, LIST_LEFT - 10);
        lpList.rightMargin = Ui.px(this, LIST_RIGHT - 10);
        lpList.topMargin = Ui.px(this, LIST_TOP);
        root.addView(scroller, lpList);

        // Centred page title at the top.
        pageTitle = new TextView(this);
        pageTitle.setTextColor(pal.title);
        pageTitle.setTypeface(Ui.font(this, "display"));
        // Tracking comes from Ui.installTracking (SF-matched).
        Ui.textSize(pageTitle, 23);
        pageTitle.setGravity(Gravity.CENTER);
        pageTitle.setSingleLine(true);
        pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams lpTitle = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, 98), Gravity.TOP);
        lpTitle.leftMargin = lpTitle.rightMargin = Ui.px(this, 120);
        root.addView(pageTitle, lpTitle);

        setContentView(root);
        Ui.installTracking(getWindow());
        Clicks.quiet(root);
        show(ROOT);
    }

    /** Builds one page: its icon and title on the left, its rows on the right. */
    void show(String p) {
        render(p, true);
    }

    private void rememberPage() {
        if (restoringState || list == null || scroller == null) return;
        for (Map.Entry<String, android.view.View> entry : rowsByLabel.entrySet()) {
            if (entry.getValue().hasFocus()) {
                focusedRows.put(page, entry.getKey());
                break;
            }
        }
        scrollPositions.put(page, scroller.getScrollY());
    }

    private void render(String p, boolean navigate) {
        if ("Profiles".equals(p)) p = PROFILES;
        rememberPage();
        if (navigate && !p.equals(page)) {
            if (ROOT.equals(p)) backStack.clear();
            else backStack.addLast(page);
        }
        if (p.startsWith(CHOICE) && !choices.containsKey(p)) {
            // A choice list rebuilt without its options (e.g. after recreation): return to its parent.
            String parent = backStack.isEmpty() ? ROOT : backStack.removeLast();
            render(parent, false);
            return;
        }
        boolean forward = navigate;
        lastPage = page;
        page = p;
        final int version = ++renderVersion;
        list.removeAllViews();
        rowsByLabel.clear();
        refreshers.clear();
        leavePage();
        navRows.clear();
        buildLeft(p);
        if (p.startsWith(CHOICE)) pageChoice(choices.get(p));
        else switch (p) {
            case PROFILES: pageProfiles(); break;
            case SHELF: pageShelf(); break;
            case PRESENT: pagePresentation(); break;
            case INPUTS: pageInputs(); break;
            case WEATHER: pageWeather(); break;
            case WATCHING: pageShelf(); break;  // older deep links: Continue Watching now lives in Top Shelf
            case HOME: pageHome(); break;
            case PERMS: pagePermissions(); break;
            case ABOUT: pageAbout(); break;
            case LICENSES: pageLicenses(); break;
            default:
                if (!DevicePages.show(this, p)) {
                    page = ROOT;
                    backStack.clear();
                    buildLeft(ROOT);
                    pageRoot();
                }
                break;
        }
        // A rebuilt page and every level of Back return to the row that opened the child.
        android.view.View focus = rowsByLabel.get(focusedRows.get(page));
        if (focus == null && page.equals(ROOT) && lastPage != null) focus = navRows.get(lastPage);
        if (focus == null) {
            for (int i = 0; i < list.getChildCount(); i++) {
                if (list.getChildAt(i).isFocusable()) {
                    focus = list.getChildAt(i);
                    break;
                }
            }
        }
        if (LICENSES.equals(page)) scroller.requestFocus();
        else if (focus != null) focus.requestFocus();
        final int scrollY = scrollPositions.getOrDefault(page, 0);
        scroller.post(() -> {
            if (version == renderVersion) scroller.scrollTo(0, scrollY);
        });
        if (restoringState) return;
        // tvOS pushes the new list in from the right and pops it back from the left.
        list.setAlpha(0f);
        list.setTranslationX(Motion.dist(Ui.px(this, forward ? 20 : -20)));
        list.animate().alpha(1f).translationX(0).setDuration(Motion.d(215))
                .setInterpolator(Motion.SETTLE).start();
        pageTitle.setAlpha(0.2f);
        pageTitle.animate().alpha(1f).setDuration(Motion.d(215)).start();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String pg = intent.getStringExtra("page");
        if (pg != null && !pg.equals(page)) {
            backStack.clear();
            render(ROOT, false);
            show(pg);
        }
    }

    @Override
    public void onBackPressed() {
        if (page.startsWith(CHOICE)) {
            Choice c = choices.get(page);
            if (c != null) c.leave(true);
            return;
        }
        popPage();
    }

    void popPage() {
        String from = page;
        if (!backStack.isEmpty()) render(backStack.removeLast(), false);
        else if (!page.equals(ROOT)) render(ROOT, false);
        else { super.onBackPressed(); return; }
        if (from.startsWith(CHOICE)) choices.remove(from);
    }

    // ---------------------------------------------------------------- choice lists as pages

    /**
     * tvOS shows choices as their own Settings page (rows with a trailing checkmark), not as
     * pop-up dialogs. Builders created by {@link #dialog} that only carry a list of items are
     * shown that way; anything with a message or custom view stays a real dialog.
     */
    static final String CHOICE = "choice:";
    final Map<String, Choice> choices = new HashMap<>();

    final class Choice implements android.content.DialogInterface {
        String key;
        CharSequence[] items;
        int mode;  // 0 = single, 1 = multi, 2 = plain items
        int checked = -1;
        boolean[] on;
        android.content.DialogInterface.OnClickListener click, positive, negative;
        android.content.DialogInterface.OnMultiChoiceClickListener multi;
        boolean done;

        @Override public void cancel() { leave(false); }
        @Override public void dismiss() { leave(false); }

        /** Leaves this list once; Back on a multi-choice list applies it (like tvOS, no Done button). */
        void leave(boolean applyMulti) {
            if (done) return;
            done = true;
            if (applyMulti && mode == 1 && positive != null) positive.onClick(this, BUTTON_POSITIVE);
            if (key.equals(page)) popPage();
            else choices.remove(key);
            refreshAll();
        }
    }

    void pageChoice(Choice c) {
        for (int i = 0; i < c.items.length; i++) {
            final int index = i;
            String label = String.valueOf(c.items[i]).replace("  (default)", " (Default)");
            android.view.View r = row(label, () -> "", () -> {
                if (c.mode == 0) {
                    c.checked = index;
                    for (Runnable x : refreshers) x.run();
                    if (c.click != null) c.click.onClick(c, index);
                } else if (c.mode == 1) {
                    c.on[index] = !c.on[index];
                    if (c.multi != null) c.multi.onClick(c, index, c.on[index]);
                    for (Runnable x : refreshers) x.run();
                } else {
                    c.dismiss();
                    if (c.click != null) c.click.onClick(c, index);
                }
            });
            ImageView mark = r.findViewWithTag("check");
            if (mark != null) {
                Runnable refresh = () -> mark.setVisibility(c.mode == 0 && c.checked == index
                        || c.mode == 1 && c.on[index] ? android.view.View.VISIBLE : android.view.View.INVISIBLE);
                refresh.run();
                refreshers.add(refresh);
            }
            if (i == Math.max(0, c.checked) && c.mode == 0) focusedRows.put(c.key, label);
        }
    }

    /** Builder that becomes a choice page when it only lists items, else a tvOS alert or keyboard. */
    final class ChoiceBuilder extends TvDialogs.Builder {
        final Choice c = new Choice();
        CharSequence title;

        ChoiceBuilder(String title) {
            super(SettingsActivity.this);
            this.title = title;
            setTitle(title);
        }

        @Override public AlertDialog.Builder setSingleChoiceItems(CharSequence[] items, int checked,
                android.content.DialogInterface.OnClickListener l) {
            c.items = items; c.mode = 0; c.checked = checked; c.click = l;
            return super.setSingleChoiceItems(items, checked, l);
        }

        @Override public AlertDialog.Builder setMultiChoiceItems(CharSequence[] items, boolean[] on,
                android.content.DialogInterface.OnMultiChoiceClickListener l) {
            c.items = items; c.mode = 1; c.on = on; c.multi = l;
            return super.setMultiChoiceItems(items, on, l);
        }

        @Override public AlertDialog.Builder setItems(CharSequence[] items, android.content.DialogInterface.OnClickListener l) {
            c.items = items; c.mode = 2; c.click = l;
            return super.setItems(items, l);
        }

        @Override public AlertDialog.Builder setPositiveButton(CharSequence text, android.content.DialogInterface.OnClickListener l) {
            c.positive = l;
            return super.setPositiveButton(text, l);
        }

        @Override public AlertDialog show() {
            if (c.items == null || s.view != null || s.message != null || isFinishing()) return super.show();
            if (c.mode == 1 && c.on == null) c.on = new boolean[c.items.length];
            String key = CHOICE + title;
            Choice old = choices.get(key);
            if (old != null) old.done = true;
            c.key = key;
            choices.put(key, c);
            focusedRows.remove(key);
            scrollPositions.remove(key);
            SettingsActivity.this.show(key);
            return null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        rememberPage();
        out.putString("settings.page", page);
        out.putStringArrayList("settings.path", new ArrayList<>(backStack));
        Bundle focus = new Bundle(), scroll = new Bundle();
        for (Map.Entry<String, String> entry : focusedRows.entrySet()) focus.putString(entry.getKey(), entry.getValue());
        for (Map.Entry<String, Integer> entry : scrollPositions.entrySet()) scroll.putInt(entry.getKey(), entry.getValue());
        out.putBundle("settings.focus", focus);
        out.putBundle("settings.scroll", scroll);
        out.putFloat("settings.unit", layoutUnit);
        super.onSaveInstanceState(out);
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        int changed = displayConfiguration == null ? 0 : displayConfiguration.diff(configuration);
        displayConfiguration = new Configuration(configuration);
        int layoutChanges = ActivityInfo.CONFIG_ORIENTATION | ActivityInfo.CONFIG_SCREEN_SIZE
                | ActivityInfo.CONFIG_SMALLEST_SCREEN_SIZE | ActivityInfo.CONFIG_SCREEN_LAYOUT
                | ActivityInfo.CONFIG_DENSITY | ActivityInfo.CONFIG_UI_MODE;
        // Rebuild pixel-sized geometry through the existing saved page/path/focus state.
        // Keyboard and accessory changes alone must not dismiss an open settings dialog.
        if ((changed & layoutChanges) != 0) recreate();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pal != null && AppleArt.light(this) != lightTheme) { recreate(); return; }
        if ("Bluetooth".equals(page) || "Manage Apps".equals(page) || page.startsWith("app:")) show(page);
        else refreshAll();
        if ("AirPlay".equals(page)) AirPlaySettings.read(this);
    }

    /** True while Settings has opened a screen of its own (Android Wi-Fi setup, a permission page...). */
    boolean openedChild;

    @Override
    public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
        openedChild = true;
        super.startActivityForResult(intent, requestCode, options);
    }

    @Override
    protected void onPostResume() {
        super.onPostResume();
        openedChild = false;
    }

    /**
     * Leaving with Home closes Settings (tvOS reopens Settings at its top level), so each visit
     * doesn't leave another copy of this screen in memory behind the Home Screen.
     */
    @Override
    protected void onStop() {
        super.onStop();
        // Leaving for Home closes Settings (tvOS reopens it at the top level) so copies don't pile up.
        if (!openedChild && !isChangingConfigurations() && !isFinishing()) finish();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (SHELF.equals(page) || (code == 52 && "Bluetooth".equals(page))) show(page);
        else refreshAll();
    }

    /** Large section artwork and a centred title, without launcher branding in the normal flow. */
    android.graphics.Bitmap deviceArt;
    String leftKind;

    void buildLeft(String p) {
        String netTitle = NetPages.title(this, p);
        String title = p.equals(ROOT) ? "Settings" : p.startsWith(CHOICE) ? p.substring(CHOICE.length())
                : netTitle != null ? netTitle : DevicePages.title(this, p);
        pageTitle.setText(title);
        // The maker credit belongs to About only. Do not reuse it on other settings pages.
        if (ABOUT.equals(p)) {
            leftKind = ABOUT;
            leftPane.removeAllViews();
            addMakerCredit();
            return;
        }
        String kind = p.startsWith("app:") ? p : p.equals(PRESENT) ? PRESENT : "device";
        if (kind.equals(leftKind) && leftPane.getChildCount() > 0) return;
        leftKind = kind;
        leftPane.removeAllViews();
        ImageView art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int artSize = Ui.px(this, ART);
        FrameLayout.LayoutParams lp;
        if (kind.equals("device")) {
            if (deviceArt == null) deviceArt = AppleArt.device(artSize, lightTheme);
            art.setImageBitmap(deviceArt);
            int padded = deviceArt.getWidth();
            lp = new FrameLayout.LayoutParams(padded, padded);
        } else {
            int w = Ui.px(this, 250), h = Ui.px(this, 150);
            art.setImageBitmap(pageIcon(p, w, h));
            art.setClipToOutline(true);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(Ui.px(this, 14));
            art.setBackground(shape);
            art.setElevation(Ui.px(this, 10));
            lp = new FrameLayout.LayoutParams(w, h);
        }
        // Centre at ~27% across and ~47% down the screen (tvOS reference).
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.leftMargin = Math.round(Ui.px(this, 960 * 0.268f) - lp.width / 2f);
        lp.topMargin = Math.round(Ui.px(this, 540 * 0.473f) - lp.height / 2f);
        leftPane.addView(art, lp);
        art.setAlpha(0f);
        art.animate().alpha(1f).setDuration(Motion.d(240)).start();
    }

    /** A 5:3 icon for a section page: a gradient tile with a white glyph (or the section's own art). */
    android.graphics.Bitmap pageIcon(String p, int w, int h) {
        if (p.equals(PRESENT)) return com.harsh.veylo.present.PresentIcon.banner(w, h);
        int[] grad;
        String glyph;
        switch (p) {
            case PROFILES: grad = new int[]{0xFFBF5AF2, 0xFF7D3CCB}; glyph = null; break;
            case SHELF: grad = new int[]{0xFF64D2FF, 0xFF0A84FF}; glyph = "shelf"; break;
            case INPUTS: grad = new int[]{0xFF6E6E73, 0xFF2C2C2E}; glyph = "input"; break;
            case WEATHER: grad = new int[]{0xFF5AC8FA, 0xFF2D6BD8}; glyph = null; break;
            case WATCHING: grad = new int[]{0xFFFF6482, 0xFFD6305A}; glyph = "present"; break;
            case HOME: grad = new int[]{0xFF30D158, 0xFF1E9E48}; glyph = "house"; break;
            case PERMS: grad = new int[]{0xFF8E8E93, 0xFF48484A}; glyph = "shield"; break;
            case "Network":
            case "Wi-Fi": grad = new int[]{0xFF5AC8FA, 0xFF007AFF}; glyph = "wifi"; break;
            case "Video and Audio":
            case "AirPlay": grad = new int[]{0xFF5AC8FA, 0xFF007AFF}; glyph = "audio"; break;
            case "Remotes and Devices":
            case "Bluetooth": grad = new int[]{0xFF8E8E93, 0xFF48484A}; glyph = "gamepad"; break;
            case "Accessibility": grad = new int[]{0xFF5AC8FA, 0xFF007AFF}; glyph = "accessibility"; break;
            case "Apps":
            case "Manage Apps": grad = new int[]{0xFF64D2FF, 0xFF0A66E9}; glyph = null; break;
            default: grad = new int[]{0xFF8E8E93, 0xFF3A3A3C}; glyph = "gear"; break;
        }
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new android.graphics.LinearGradient(0, 0, 0, h, grad[0], grad[1], android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, paint);
        if (p.startsWith("app:")) {
            Integer art = MainActivity.TVOS_ART.get(p.substring(4));
            if (art != null) {
                android.graphics.drawable.Drawable d = getDrawable(art);
                d.setBounds(0, 0, w, h);
                d.draw(c);
                return b;
            }
            try {
                android.graphics.drawable.Drawable appIcon = getPackageManager().getApplicationIcon(p.substring(4));
                int size = Math.round(h * 0.68f);
                appIcon.setBounds((w - size) / 2, (h - size) / 2, (w + size) / 2, (h + size) / 2);
                appIcon.draw(c);
                return b;
            } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        }
        if (p.equals("Apps") || p.equals("Manage Apps")) {
            paint.setShader(null);
            paint.setColor(Color.WHITE);
            float size = h * 0.16f, gap = h * 0.055f;
            float left = (w - 3 * size - 2 * gap) / 2f, top = (h - 3 * size - 2 * gap) / 2f;
            for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) {
                float sx = left + x * (size + gap), sy = top + y * (size + gap);
                c.drawRoundRect(sx, sy, sx + size, sy + size, size * 0.2f, size * 0.2f, paint);
            }
            return b;
        }
        android.graphics.Bitmap g;
        if (p.equals(PROFILES)) g = Profiles.avatar(this, Profiles.current(this), (int) (h * 0.62f));
        else if (p.equals(WEATHER)) g = WeatherIcons.get(0, true, (int) (h * 0.7f));
        else g = Glyphs.get(glyph, (int) (h * 0.56f), Color.WHITE);
        c.drawBitmap(g, (w - g.getWidth()) / 2f, (h - g.getHeight()) / 2f, null);
        return b;
    }

    // ---------------------------------------------------------------- pages

    void pageRoot() {
        nav("General", () -> "");
        nav(PROFILES, () -> Profiles.current(this).name);
        nav("Video and Audio", () -> "");
        nav("Screen Saver", this::dreamLabel);
        nav("AirPlay", () -> "");
        nav("Remotes and Devices", () -> "");
        nav("Accessibility", () -> "");
        nav("Apps", () -> "");
        nav("Network", () -> DevicePages.connection(this));
        nav("System", () -> "");
        row("Sleep Now", () -> "", () -> {
            if (!SleepReceiver.sleepNow(this)) Perms.requestAccessibility(this, "Allow the Home accessibility service to put the TV to sleep.");
        });
    }

    void pageProfiles() {
        row("Current profile", () -> Profiles.current(this).name, () -> {
            startActivity(new Intent(this, MainActivity.class).putExtra("pick_profile", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        });
        row("Show profiles on wake", () -> Profiles.askOnWake(this) ? "On" : "Off",
                () -> Profiles.setAskOnWake(this, !Profiles.askOnWake(this)));
    }

    /** Continue Watching shows for this profile (switched on and allowed). */
    boolean cwOn() {
        return Profiles.homePrefs(this).getBoolean("cw_enabled", true) && WatchNext.granted(this);
    }

    boolean appRowsOn() {
        return Profiles.homePrefs(this).getBoolean("app_rows", true) && WatchNext.granted(this);
    }

    /** On / Off for a source that reads the TV's lists, or what it still needs. */
    String tvSourceState(String key) {
        if (!WatchNext.supported()) return "Not on this TV";
        if (!WatchNext.granted(this)) return "Allow\u2026";
        return Profiles.homePrefs(this).getBoolean(key, true) ? "On" : "Off";
    }

    /** Toggles a TV-list source; asks for the TV-listings permission first when it's missing. */
    void toggleTvSource(String key, String label) {
        if (!WatchNext.supported()) {
            TvToast.show(this, label + " needs Android TV 8 or later.");
            return;
        }
        if (!WatchNext.granted(this)) {
            Profiles.homePrefs(this).edit().putBoolean(key, true).apply();
            Perms.requestTvListings(this);
            return;
        }
        Profiles.homePrefs(this).edit().putBoolean(key, !Profiles.homePrefs(this).getBoolean(key, true)).apply();
        AppRows.invalidate();
        showAndFocus(SHELF, label);  // each source's options appear or go
    }

    /**
     * Top Shelf: every source of the carousel as a switch, in the carousel's own order, then each
     * one's options. (Continue Watching used to have its own page; it plays here, so it lives here.)
     */
    void pageShelf() {
        row("Continue Watching", () -> tvSourceState("cw_enabled"), () -> toggleTvSource("cw_enabled", "Continue Watching"));
        row("From Your Apps", () -> tvSourceState("app_rows"), () -> toggleTvSource("app_rows", "From Your Apps"));
        row("Recommendations", () -> Suggestions.showRecs(this) ? "On" : "Off", () -> {
            Suggestions.setShelf(this, !Suggestions.showRecs(this), Suggestions.showNews(this));
            showAndFocus(SHELF, "Recommendations");
        });
        row("News", () -> Suggestions.showNews(this) ? "On" : "Off", () -> {
            Suggestions.setShelf(this, Suggestions.showRecs(this), !Suggestions.showNews(this));
            showAndFocus(SHELF, "News");
        });
        if (cwOn()) {
            section("Continue Watching");
            row("Clear history", () -> "", () -> {
                WatchNext.dismissAll(this);
                TvToast.show(this, "Continue Watching cleared");
            });
        }
        if (appRowsOn()) {
            section("From Your Apps");
            row("Apps", () -> {
                int n = AppRows.hidden(this).size();
                return n == 0 ? "All" : n + " hidden";
            }, this::chooseRowApps);
        }
        if (Suggestions.showRecs(this)) {
            section("Recommendations");
            row("Source", () -> Suggestions.sourceName(Suggestions.source(this)), this::chooseSource);
            row("Content", () -> {
                String t = Suggestions.types(this);
                return t.equals("movie") ? "Movies" : t.equals("tv") ? "TV Series" : "Movies & Series";
            }, this::chooseTypes);
        }
        if (Suggestions.showRecs(this) && Suggestions.source(this).equals(Suggestions.SRC_STREMIO)) {
            row("Opens in", () -> {
                Suggestions.Provider p = Suggestions.stremioApp(this);
                return Suggestions.installed(this, p.pkg) ? p.name : "Stremio (not installed)";
            }, () -> TvToast.show(this, "Titles open in Stremio, or in Nuvio when only Nuvio is installed."));
        } else if (Suggestions.showRecs(this)) {
            row("Streaming services", () -> {
                int n = Suggestions.providers(this).size();
                return n == Suggestions.PROVIDERS.size() ? "All" : n + " selected";
            }, this::chooseProviders);
            row("Languages", () -> {
                Set<String> l = Suggestions.languages(this);
                if (l.isEmpty()) return "Any";
                List<String> names = new ArrayList<>();
                for (int i = 0; i < Suggestions.LANG_CODES.length; i++) {
                    if (l.contains(Suggestions.LANG_CODES[i])) names.add(Suggestions.LANG_NAMES[i]);
                }
                return names.size() > 2 ? names.size() + " languages" : String.join(", ", names);
            }, this::chooseLanguages);
            row("TMDB token", () -> Suggestions.hasToken(this) ? "Connected" : "Not set", this::enterToken);
        }
        if (Suggestions.showNews(this)) {
            section("News");
            row("Newsrooms", () -> {
                int n = News.sources(this).size();
                return n == News.SOURCES.size() ? "All" : n + " selected";
            }, this::chooseNewsrooms);
            row("Local news for", () -> News.city(this).isEmpty() ? "Unknown" : News.city(this), () ->
                    TvToast.show(this, "Local news follows the weather location (Settings \u2192 Weather \u2192 Location)."));
            row("Update news every", () -> News.refreshMinutes(this) + " minutes", () -> {
                int[] mins = News.REFRESH_CHOICES;
                String[] names = new String[mins.length];
                int sel = 1;
                for (int i = 0; i < mins.length; i++) {
                    names[i] = mins[i] + " minutes" + (mins[i] == 30 ? "  (default)" : "");
                    if (mins[i] == News.refreshMinutes(this)) sel = i;
                }
                dialog("Update news every").setSingleChoiceItems(names, sel, (d, w) -> {
                    Suggestions.prefs(this).edit().putInt(News.K_REFRESH, mins[w]).apply();
                    refreshAll();
                    d.dismiss();
                }).show();
            });
        }
        if (Suggestions.enabled(this)) {
            section("Carousel");
            row("Auto-advance", () -> {
                int sec = Suggestions.advanceSeconds(this);
                return sec == 0 ? "Off" : "Every " + sec + " s";
            }, this::chooseAdvance);
            row("Refresh now", () -> "", () -> {
                Suggestions.changed(this);
                TvToast.show(this, "The carousel will refresh on Home");
            });
        }
    }

    /** Which apps' rows the carousel uses (apps that publish rows on this TV). */
    void chooseRowApps() {
        new Thread(() -> {
            List<String> pkgs = new ArrayList<>(AppRows.load(this).byApp.keySet());
            runOnUiThread(() -> {
                if (pkgs.isEmpty()) {
                    TvToast.show(this, "None of your apps publish rows on this TV yet. Open them once and check again.");
                    return;
                }
                String[] names = new String[pkgs.size()];
                boolean[] on = new boolean[names.length];
                Set<String> hidden = AppRows.hidden(this);
                for (int i = 0; i < names.length; i++) {
                    try {
                        names[i] = String.valueOf(getPackageManager().getApplicationLabel(
                                getPackageManager().getApplicationInfo(pkgs.get(i), 0)));
                    } catch (Exception e) {
                        names[i] = pkgs.get(i);
                    }
                    on[i] = !hidden.contains(pkgs.get(i));
                }
                dialog("Apps in the carousel").setMultiChoiceItems(names, on, (d, w, checked) -> on[w] = checked)
                        .setPositiveButton("Done", (d, w) -> {
                            for (int i = 0; i < on.length; i++) AppRows.setHidden(this, pkgs.get(i), !on[i]);
                            refreshAll();
                        }).setNegativeButton("Cancel", null).show();
            });
        }).start();
    }

    void chooseNewsrooms() {
        String[] names = new String[News.SOURCES.size()];
        boolean[] on = new boolean[names.length];
        Set<String> cur = News.sources(this);
        for (int i = 0; i < names.length; i++) {
            names[i] = News.SOURCES.get(i).name;
            on[i] = cur.contains(News.SOURCES.get(i).id);
        }
        dialog("Newsrooms").setMultiChoiceItems(names, on, (d, w, checked) -> on[w] = checked)
                .setPositiveButton("Done", (d, w) -> {
                    Set<String> ids = new java.util.HashSet<>();
                    for (int i = 0; i < on.length; i++) if (on[i]) ids.add(News.SOURCES.get(i).id);
                    if (ids.isEmpty()) ids.add("toi");
                    News.setSources(this, ids);
                    Suggestions.changed(this);
                    refreshAll();
                }).setNegativeButton("Cancel", null).show();
    }

    void pagePresentation() {
        row("Presentation mode", () -> com.harsh.veylo.present.Presenter.enabled(this) ? "On" : "Off", () -> {
            boolean on = !com.harsh.veylo.present.Presenter.enabled(this);
            com.harsh.veylo.present.Presenter.set(this, com.harsh.veylo.present.Presenter.KEY_ENABLED, on);
            if (on) TvToast.show(this, "Presentation is on. Send content from a browser.");
        });
        row("Start on boot", () -> com.harsh.veylo.present.Presenter.startOnBoot(this) ? "On" : "Off", () ->
                com.harsh.veylo.present.Presenter.set(this, com.harsh.veylo.present.Presenter.KEY_BOOT,
                        !com.harsh.veylo.present.Presenter.startOnBoot(this)));
        row("Keep screen awake", () -> com.harsh.veylo.present.Presenter.keepAwake(this) ? "On" : "Off", () ->
                com.harsh.veylo.present.Presenter.set(this, com.harsh.veylo.present.Presenter.KEY_AWAKE,
                        !com.harsh.veylo.present.Presenter.keepAwake(this)));
        row("Address & pairing code", () -> com.harsh.veylo.present.Presenter.enabled(this)
                ? com.harsh.veylo.present.Presenter.address().replace("http://", "") : "Turn on first", this::showPresentInfo);
        row("Start presentation now", () -> "", () -> {
            if (!com.harsh.veylo.present.Presenter.enabled(this)) {
                com.harsh.veylo.present.Presenter.set(this, com.harsh.veylo.present.Presenter.KEY_ENABLED, true);
            }
            com.harsh.veylo.present.Presenter.open(this);
        });
    }

    void pageInputs() {
        row("Inputs card on Home", () -> Inputs.showCard(this) ? "On" : "Off", () ->
                Inputs.prefs(this).edit().putBoolean(Inputs.K_CARD, !Inputs.showCard(this)).apply());
        section("This TV");
        for (Inputs.Input in : Inputs.list(this)) {
            row(in.label, () -> in.disconnected ? "Not connected" : "", () -> {
                if (!Inputs.open(this, in)) TvToast.show(this, "Can't switch to " + in.label);
            });
        }
    }

    void pageWeather() {
        row("Show weather", () -> Weather.enabled(this) ? "On" : "Off", () -> {
            Weather.prefs(this).edit().putBoolean(Weather.K_ENABLED, !Weather.enabled(this)).apply();
            Weather.changed(this);
        });
        row("Location", () -> Weather.manual(this) ? Weather.place(this)
                : Weather.place(this).isEmpty() ? "Automatic" : "Automatic \u00b7 " + Weather.place(this), this::chooseLocation);
        row("Temperature", () -> {
            String u = Weather.prefs(this).getString(Weather.K_UNITS, "auto");
            return u.equals("c") ? "Celsius" : u.equals("f") ? "Fahrenheit" : "Automatic";
        }, () -> {
            String[] keys = {"auto", "c", "f"};
            String[] names = {"Automatic", "Celsius (\u00b0C)", "Fahrenheit (\u00b0F)"};
            String cur = Weather.prefs(this).getString(Weather.K_UNITS, "auto");
            int sel = cur.equals("c") ? 1 : cur.equals("f") ? 2 : 0;
            dialog("Temperature").setSingleChoiceItems(names, sel, (d, w) -> {
                Weather.prefs(this).edit().putString(Weather.K_UNITS, keys[w]).apply();
                Weather.changed(this);
                refreshAll();
                d.dismiss();
            }).show();
        });
        section("Updates");
        row("Source", () -> Weather.sourceName(Weather.source(this)), () -> {
            String[] keys = Weather.SOURCES;
            String[] names = {"Open-Meteo", "MET Norway (Yr)", "wttr.in  (3 days)"};
            int sel = java.util.Arrays.asList(keys).indexOf(Weather.source(this));
            dialog("Weather source").setSingleChoiceItems(names, Math.max(0, sel), (d, w) -> {
                Weather.prefs(this).edit().putString(Weather.K_SOURCE, keys[w]).apply();
                Weather.changed(this);
                refreshAll();
                d.dismiss();
                TvToast.show(this, "If it can't be reached, the other sources are used.");
            }).show();
        });
        row("Update every", () -> Weather.refreshMinutes(this) + " minutes", () -> {
            int[] mins = Weather.REFRESH_CHOICES;
            String[] names = new String[mins.length];
            int sel = 1;
            for (int i = 0; i < mins.length; i++) {
                names[i] = mins[i] + " minutes" + (mins[i] == 15 ? "  (default)" : "");
                if (mins[i] == Weather.refreshMinutes(this)) sel = i;
            }
            dialog("Update weather every").setSingleChoiceItems(names, sel, (d, w) -> {
                Weather.prefs(this).edit().putInt(Weather.K_REFRESH, mins[w]).apply();
                refreshAll();
                d.dismiss();
            }).show();
        });
    }

    void pageHome() {
        row("Home screen", () -> Perms.isDefaultHome(this) ? "Veylo" : "Use Veylo as Home\u2026",
                () -> Perms.requestDefaultHome(this));
        row("Background", () -> {
            String k = Profiles.homePrefs(this).getString("wallpaper", "deep");
            int i = java.util.Arrays.asList(MainActivity.WALL_KEYS).indexOf(k);
            return MainActivity.WALL_NAMES[Math.max(0, i)];
        }, () -> {
            String k = Profiles.homePrefs(this).getString("wallpaper", "deep");
            int cur = Math.max(0, java.util.Arrays.asList(MainActivity.WALL_KEYS).indexOf(k));
            dialog("Background").setSingleChoiceItems(MainActivity.WALL_NAMES, cur, (d, w) -> {
                Profiles.homePrefs(this).edit().putString("wallpaper", MainActivity.WALL_KEYS[w]).apply();
                refreshAll();
                d.dismiss();
            }).show();
        });
        row("Home button opens Home", () -> PowerService.HomeButton.isDefaultHome(this) ? "Not needed"
                : !PowerService.HomeButton.enabled(this) ? "Off"
                : Perms.hasAccessibility(this) ? "On" : "Needs Home\u2019s switch\u2026", this::toggleHomeButton);
        section("Start with the TV");
        row("Open", () -> Startup.label(this), this::chooseStartup);
        if (!Startup.target(this).isEmpty()) {
            row("When", () -> Startup.onWake(this) ? "When the TV starts or wakes" : "When the TV starts", () -> {
                String[] names = {"When the TV starts", "When the TV starts or wakes from standby"};
                dialog("Open it").setSingleChoiceItems(names, Startup.onWake(this) ? 1 : 0, (d, w) -> {
                    Startup.setOnWake(this, w == 1);
                    d.dismiss();
                    refreshAll();
                    if (w == 1 && !Perms.hasAccessibility(this)) {
                        Perms.requestAccessibility(this, "Android lets Home open an app when the TV wakes only "
                                + "with Home\u2019s accessibility switch on.");
                    }
                }).show();
            });
            if (Startup.onWake(this) && !Perms.hasAccessibility(this)) {
                row("Waking into it", () -> "Needs Home\u2019s switch\u2026", () -> Perms.requestAccessibility(this,
                        "Android lets Home open an app when the TV wakes only with Home\u2019s accessibility switch on."));
            }
            if (com.harsh.veylo.present.Presenter.enabled(this) && com.harsh.veylo.present.Presenter.startOnBoot(this)) {
                row("At boot", () -> "Presentation starts instead", () -> show(PRESENT));
            }
        }
        section("Motion & Sound");
        row("Motion", () -> Motion.NAMES[Motion.level()], () -> {
            String[] names = {"Full  (default)", "Reduced \u2014 shorter, no drifting or swaying", "Off \u2014 changes are instant"};
            dialog("Motion").setSingleChoiceItems(names, Motion.level(), (d, w) -> {
                Motion.set(this, w);
                d.dismiss();
                refreshAll();
            }).show();
        });
        row("Navigation sounds", () -> Clicks.enabled(this) ? "On" : "Off",
                () -> Clicks.setEnabled(this, !Clicks.enabled(this)));
        section("Home Screen");
        row("Full-screen carousel when idle", () -> {
            int sec = Profiles.homePrefs(this).getInt("idle_sec", 20);
            return sec == 0 ? "Off" : "After " + sec + " s";
        }, () -> {
            int[] secs = {0, 10, 20, 30, 60};
            String[] names = {"Off", "After 10 seconds", "After 20 seconds  (default)", "After 30 seconds", "After 1 minute"};
            int cur = Profiles.homePrefs(this).getInt("idle_sec", 20), sel = 2;
            for (int i = 0; i < secs.length; i++) if (secs[i] == cur) sel = i;
            dialog("Full-screen carousel").setMessage(null).setSingleChoiceItems(names, sel, (d, w) -> {
                Profiles.homePrefs(this).edit().putInt("idle_sec", secs[w]).apply();
                refreshAll();
                d.dismiss();
            }).show();
        });
        section("Screensaver");
        row("Screensaver on Home", () -> screensaverAllowed() ? "System screensaver" : "Home carousel", () -> {
            String[] names = {"System screensaver  (" + dreamLabel() + ")", "Home full-screen carousel"};
            dialog("Screensaver on Home").setSingleChoiceItems(names, screensaverAllowed() ? 0 : 1, (d, w) -> {
                getSharedPreferences("screensaver", MODE_PRIVATE).edit().putBoolean("allow", w == 0).apply();
                refreshAll();
                d.dismiss();
                TvToast.show(this, w == 0 ? "The TV's screensaver starts when Home is idle"
                        : "Home stays on and plays the carousel full screen instead");
            }).show();
        });
        row("Screensaver", () -> dreamLabel(), this::openDreamSettings);
        row("Start screensaver now", () -> "", () -> {
            Intent i = new Intent(Intent.ACTION_MAIN).setClassName("com.android.systemui", "com.android.systemui.Somnambulator")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (!Suggestions.start(this, i)) TvToast.show(this, "This TV can't start the screensaver from an app");
        });
        section("Search");
        row("Movies & TV in search", () -> Search.titlesEnabled(this) ? "On" : "Off", () -> {
            Search.prefs(this).edit().putBoolean(Search.K_TITLES, !Search.titlesEnabled(this)).apply();
            refreshAll();
        });
        row("Recent searches", () -> Search.recent(this).isEmpty() ? "None" : "Clear", () -> {
            Search.clearRecent(this);
            refreshAll();
        });
        section("Setup");
        row("Run setup again", () -> "", () -> startActivity(new Intent(this, SetupActivity.class)));
        row("Reset app layout", () -> "", () -> {
            Profiles.homePrefs(this).edit().remove("order").apply();
            TvToast.show(this, "Layout reset");
        });
    }

    /** Home button override: on/off, asking for the accessibility switch when it's needed. */
    void toggleHomeButton() {
        if (PowerService.HomeButton.isDefaultHome(this)) {
            TvToast.show(this, "Home is already the home app, so the Home button opens it.");
            return;
        }
        boolean on = PowerService.HomeButton.enabled(this);
        if (on && !Perms.hasAccessibility(this)) {
            Perms.requestAccessibility(this, "This TV keeps its own home screen. With Home\u2019s switch on, Home opens "
                    + "whenever that home screen appears, so the Home button brings you here.");
            return;
        }
        PowerService.HomeButton.setEnabled(this, !on);
        refreshAll();
    }

    /** Start with the TV: Home Screen, a TV input, or an app. */
    void chooseStartup() {
        List<String> targets = new ArrayList<>(), names = new ArrayList<>();
        targets.add("");
        names.add("Home Screen  (default)");
        for (Inputs.Input in : Inputs.list(this)) {
            if (in.usb) continue;
            targets.add("input:" + in.id);
            names.add(in.label);
        }
        for (String[] app : Startup.apps(this)) {
            targets.add("app:" + app[0]);
            names.add(app[1]);
        }
        int sel = Math.max(0, targets.indexOf(Startup.target(this)));
        dialog("When the TV turns on, open").setSingleChoiceItems(names.toArray(new String[0]), sel, (d, w) -> {
            Startup.set(this, targets.get(w), w == 0 ? "" : names.get(w));
            d.dismiss();
            showAndFocus(HOME, "Open");
        }).show();
    }

    void pagePermissions() {
        perm("Home button & Start with the TV", () -> Perms.hasAccessibility(this));
        perm("Continue Watching", () -> Perms.hasTvListings(this));
        perm("Do Not Disturb", () -> Perms.hasListener(this));
        perm("Power Off & Sleep Timer", () -> Perms.hasAdmin(this));
        perm("Home Screen", () -> Perms.isDefaultHome(this));
        perm("Wi-Fi Name", () -> Perms.hasLocation(this));
    }

    interface Check { boolean ok(); }

    /** Read-only permission status; granting is done once during setup, never through Android screens. */
    void perm(String label, Check c) {
        android.view.View r = row(label, () -> c.ok() ? "Allowed" : "Not Allowed", () -> { });
        r.setClickable(false);
    }

    void pageAbout() {
        row("Name", () -> {
            String name = Settings.Global.getString(getContentResolver(), "device_name");
            return name == null ? android.os.Build.MODEL : name;
        }, () -> { });
        row("Model", () -> android.os.Build.MODEL, () -> { });
        row("Software Version", () -> "Veylo " + version().replace("-local.1", ""), () -> { });
        row("Based on", () -> "Hume Launcher", () -> { });
        row("Original developer", () -> "Petrobot", () -> { });
        nav(LICENSES, () -> "Licenses");
    }

    private void addMakerCredit() {
        LinearLayout credit = new LinearLayout(this);
        credit.setOrientation(LinearLayout.VERTICAL);
        credit.setGravity(Gravity.CENTER);
        credit.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        credit.setContentDescription(getString(R.string.maker_accessible));
        credit.addView(creditImage(lightTheme ? R.drawable.harsh_mark : R.drawable.harsh_mark_white),
                Ui.px(this, 98), Ui.px(this, 90));

        TextView name = new TextView(this);
        name.setText(R.string.maker_credit);
        name.setTypeface(Ui.font(this, "semibold"));
        name.setTextColor(pal.label);
        name.setGravity(Gravity.CENTER);
        name.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        Ui.textSize(name, 21);
        name.setPadding(0, Ui.px(this, 15), 0, Ui.px(this, 10));
        credit.addView(name);
        credit.addView(creditImage(lightTheme ? R.drawable.harsh_signature : R.drawable.harsh_signature_white),
                Ui.px(this, 144), Ui.px(this, 89));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        leftPane.addView(credit, lp);
        if (Motion.level() != Motion.OFF) {
            credit.setAlpha(0f);
            credit.animate().alpha(1f).setDuration(Motion.d(220)).setInterpolator(Motion.SETTLE).start();
        }
    }

    private ImageView creditImage(int resource) {
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageResource(resource);
        image.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private void pageLicenses() {
        addNotice("Attribution", "licenses/NOTICE.txt");
        addNotice("Apache License 2.0", "licenses/Apache-2.0.txt");
        addNotice("QR Code generator", "licenses/Nayuki-MIT.txt");
        addNotice("Inter", "fonts/Inter-LICENSE.txt");
    }

    private void addNotice(String title, String asset) {
        section(title);
        TextView text = new TextView(this);
        text.setTypeface(Ui.font(this, "regular"));
        text.setTextColor(pal.label);
        Ui.textSize(text, 14);
        text.setLineSpacing(0, 1.13f);
        int pad = Ui.px(this, 14);
        text.setPadding(pad, 0, pad, pad);
        try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(
                getAssets().open(asset), java.nio.charset.StandardCharsets.UTF_8))) {
            StringBuilder content = new StringBuilder();
            String line;
            while ((line = in.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) content.append("\n\n");
                else content.append(trimmed).append(' ');
            }
            text.setText(content.toString().trim());
        } catch (java.io.IOException e) {
            android.util.Log.e("Veylo", "Missing notice " + asset, e);
            text.setText("Unable to read " + asset);
        }
        list.addView(text);
    }

    boolean screensaverAllowed() {
        return getSharedPreferences("screensaver", MODE_PRIVATE).getBoolean("allow", true);
    }

    /** The TV's chosen screensaver (readable without permission), e.g. "Aerial Views". */
    String dreamLabel() {
        String comp = Settings.Secure.getString(getContentResolver(), "screensaver_components");
        if ("0".equals(Settings.Secure.getString(getContentResolver(), "screensaver_enabled"))) return "Off in TV settings";
        if (comp == null || comp.isEmpty()) return "TV default";
        android.content.ComponentName cn = android.content.ComponentName.unflattenFromString(comp.split(",")[0]);
        if (cn == null) return "TV default";
        try {
            if (cn.getPackageName().equals("com.neilturner.aerialviews")) return "Aerial";
            if (cn.getPackageName().equals("com.android.dreams.basic")) return "Colors";
            return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(cn.getPackageName(), 0)).toString();
        } catch (Exception e) {
            return "TV default";
        }
    }

    /** Choose / set up the screensaver: the TV's screensaver settings, else the screensaver app itself. */
    void openDreamSettings() {
        show("Screen Saver");
    }

    String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    void section(String name) {
        TextView t = new TextView(this);
        t.setText(name.toUpperCase(java.util.Locale.getDefault()));
        t.setTextColor(pal.section);
        t.setTypeface(Ui.font(this, "semibold"));
        t.setLetterSpacing(0.02f);
        Ui.textSize(t, 11f);
        t.setPadding(Ui.px(this, 14), Ui.px(this, 16), 0, Ui.px(this, 6));
        t.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        list.addView(t);
    }

    interface Value {
        String get();
    }

    /** A row that opens a section page: label, current value and a chevron. */
    void nav(String target, Value value) {
        android.view.View r = row(target, value, () -> show(target), true);
        navRows.put(target, r);
    }

    /** This page's rows by label, so a page rebuilt after a choice can keep focus on that row. */
    final java.util.Map<String, android.view.View> rowsByLabel = new java.util.HashMap<>();

    /** Rebuilds a page (its rows can change after a choice) and keeps focus on the row just used. */
    void showAndFocus(String p, String label) {
        show(p);
        android.view.View v = rowsByLabel.get(label);
        if (v != null) v.requestFocus();
    }

    android.view.View row(String label, Value value, Runnable action) {
        return row(label, value, action, false);
    }

    /**
     * A tvOS Settings row: translucent plate with label left and value right (grey), a thin
     * chevron for rows that open a page and a checkmark slot for choice lists. Focus turns the
     * plate solid white with dark text and lifts it slightly.
     */
    android.view.View row(String label, Value value, Runnable action, boolean chevron) {
        LinearLayout r = new LinearLayout(this);
        rowsByLabel.put(label, r);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        int padH = Ui.px(this, 14);
        r.setPadding(padH, 0, padH, 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.px(this, ROW_RADIUS));
        bg.setColor(pal.rowFill);
        r.setBackground(bg);
        r.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);

        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(pal.label);
        l.setTypeface(Ui.font(this, "medium"));
        Ui.textSize(l, ROW_TEXT);
        l.setSingleLine(true);
        l.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView v = new TextView(this);
        v.setTextColor(pal.value);
        v.setTypeface(Ui.font(this, "regular"));
        Ui.textSize(v, ROW_TEXT);
        v.setSingleLine(true);
        v.setMaxWidth(Ui.px(this, 190));
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = Ui.px(this, 12);
        r.addView(v, vlp);

        int chevH = Ui.px(this, 12);
        android.graphics.Bitmap chevIdle = chevron ? AppleArt.chevron(chevH, pal.chevron) : null;
        android.graphics.Bitmap chevFocus = chevron ? AppleArt.chevron(chevH, pal.focusValue) : null;
        ImageView chev = null;
        if (chevron) {
            chev = new ImageView(this);
            chev.setImageBitmap(chevIdle);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(chevIdle.getWidth(), chevH);
            clp.leftMargin = Ui.px(this, 10);
            r.addView(chev, clp);
        }
        int checkH = Ui.px(this, 11);
        android.graphics.Bitmap checkIdle = AppleArt.check(checkH, pal.label);
        android.graphics.Bitmap checkFocus = AppleArt.check(checkH, pal.focusLabel);
        ImageView check = new ImageView(this);
        check.setTag("check");
        check.setImageBitmap(checkIdle);
        check.setVisibility(android.view.View.GONE);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(checkIdle.getWidth(), checkH);
        klp.leftMargin = Ui.px(this, 10);
        r.addView(check, klp);
        if (page.startsWith(CHOICE)) check.setVisibility(android.view.View.INVISIBLE);

        Runnable refresh = () -> {
            String state = value.get();
            v.setText(state);
            v.setVisibility(state == null || state.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
            String spoken = state == null ? "" : state.trim();
            r.setContentDescription(label + (spoken.isEmpty() ? "" : ", " + spoken));
        };
        refresh.run();
        refreshers.add(refresh);

        final ImageView chevView = chev;
        float lift = Ui.px(this, 6);
        r.setOnFocusChangeListener((view, has) -> {
            bg.setColor(has ? pal.focusFill : pal.rowFill);
            l.setTextColor(has ? pal.focusLabel : pal.label);
            v.setTextColor(has ? pal.focusValue : pal.value);
            if (chevView != null) chevView.setImageBitmap(has ? chevFocus : chevIdle);
            check.setImageBitmap(has ? checkFocus : checkIdle);
            view.animate().scaleX(has ? 1.045f : 1f).scaleY(has ? 1.045f : 1f).translationZ(has ? lift : 0)
                    .setInterpolator(Motion.SETTLE)
                    .setDuration(Motion.d(has ? 160 : 140)).start();
        });
        r.setOnClickListener(view -> {
            // A pointer click should return to this row just like a D-pad selection.
            view.requestFocusFromTouch();
            // tvOS select: a brief press-in before the action.
            view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(Motion.d(70)).withEndAction(() ->
                    view.animate().scaleX(view.hasFocus() ? 1.045f : 1f).scaleY(view.hasFocus() ? 1.045f : 1f)
                            .setDuration(Motion.d(110)).start()).start();
            action.run();
            for (Runnable x : refreshers) x.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(this, ROW_H));
        lp.bottomMargin = Ui.px(this, ROW_GAP);
        list.addView(r, lp);
        return r;
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent ev) {
        MainActivity.navSound(this, ev);
        return super.dispatchKeyEvent(ev) || Clicks.moveFocus(getWindow(), ev);
    }

    AlertDialog.Builder dialog(String title) {
        return new ChoiceBuilder(title);
    }

    final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    final List<android.content.BroadcastReceiver> pageReceivers = new ArrayList<>();
    final List<Runnable> leaveActions = new ArrayList<>();

    /** Rebuilds the current page in place (live lists), keeping focus on the same row. */
    void rerender() {
        if (isFinishing() || isDestroyed() || page.startsWith(CHOICE)) return;
        android.view.View f = getCurrentFocus();
        if (f != null && f.hasFocus()) {
            for (Map.Entry<String, android.view.View> e : rowsByLabel.entrySet()) {
                if (e.getValue() == f) { focusedRows.put(page, e.getKey()); break; }
            }
        }
        restoringState = true;
        try { render(page, false); } finally { restoringState = false; }
    }

    /** A receiver that lives only while this page is shown. */
    void pageReceiver(android.content.BroadcastReceiver r, android.content.IntentFilter f) {
        try {
            registerReceiver(r, f);
            pageReceivers.add(r);
        } catch (RuntimeException ignored) { }
    }

    void onLeave(Runnable r) {
        leaveActions.add(r);
    }

    void leavePage() {
        for (android.content.BroadcastReceiver r : pageReceivers) {
            try { unregisterReceiver(r); } catch (RuntimeException ignored) { }
        }
        pageReceivers.clear();
        for (Runnable r : leaveActions) r.run();
        leaveActions.clear();
    }

    @Override
    protected void onDestroy() {
        leavePage();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Shows the row's checkmark (the joined network, the chosen option). */
    void checked(android.view.View row, boolean on) {
        android.view.View c = row.findViewWithTag("check");
        if (c != null) c.setVisibility(on ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    /** Adds a small trailing glyph (lock, Wi-Fi strength) before the row's chevron/check. */
    void trailing(android.view.View row, android.graphics.Bitmap[] idleAndFocus) {
        LinearLayout r = (LinearLayout) row;
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(idleAndFocus[0]);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(idleAndFocus[0].getWidth(), idleAndFocus[0].getHeight());
        lp.leftMargin = Ui.px(this, 8);
        r.addView(iv, 2, lp);
        android.view.View.OnFocusChangeListener prev = r.getOnFocusChangeListener();
        r.setOnFocusChangeListener((v, has) -> {
            if (prev != null) prev.onFocusChange(v, has);
            iv.setImageBitmap(idleAndFocus[has ? 1 : 0]);
        });
    }

    void refreshAll() {
        for (Runnable x : refreshers) x.run();
    }

    void chooseSource() {
        String[] keys = {Suggestions.SRC_JUSTWATCH, Suggestions.SRC_TMDB, Suggestions.SRC_STREMIO};
        String[] names = {"JustWatch  (no setup needed)", "TMDB  (needs a free token)", "Stremio  (opens in Stremio or Nuvio)"};
        int cur = Math.max(0, java.util.Arrays.asList(keys).indexOf(Suggestions.source(this)));
        dialog("Recommendation source").setSingleChoiceItems(names, cur, (d, w) -> {
            Suggestions.prefs(this).edit().putString(Suggestions.K_SOURCE, keys[w]).apply();
            Suggestions.changed(this);
            refreshAll();
            d.dismiss();
            showAndFocus(SHELF, "Source");
            if (w == 1 && !Suggestions.hasToken(this)) enterToken();
        }).show();
    }

    /** Token entry on the TV itself (no adb needed). Accepts the v4 read token or the short v3 API key. */
    void enterToken() {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setHint("v3 API key (32 characters) or read-access token");
        in.setText(Suggestions.prefs(this).getString(Suggestions.K_TOKEN, ""));
        in.setSelection(in.getText().length());
        in.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        int pad = Ui.px(this, 14);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(in);
        dialog("TMDB token")
                .setMessage("Get it free at themoviedb.org \u2192 Settings \u2192 API. The short \"API Key\" is easiest to type.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    Suggestions.prefs(this).edit().putString(Suggestions.K_TOKEN, in.getText().toString().trim()).apply();
                    Suggestions.changed(this);
                    refreshAll();
                })
                .setNeutralButton("Clear", (d, w) -> {
                    Suggestions.prefs(this).edit().remove(Suggestions.K_TOKEN).apply();
                    Suggestions.changed(this);
                    refreshAll();
                })
                .setNegativeButton("Cancel", null)
                .show();
        in.requestFocus();
    }

    /** Automatic (from the internet address) or a city found by name. */
    void chooseLocation() {
        String[] names = {"Automatic", "Choose City\u2026"};
        dialog("Weather location").setSingleChoiceItems(names, Weather.manual(this) ? 1 : 0, (d, w) -> {
            d.dismiss();
            if (w == 0) {
                Weather.setPlace(this, null);
                refreshAll();
            } else {
                searchCity();
            }
        }).show();
    }

    void searchCity() {
        android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setHint("City name, e.g. Bengaluru");
        in.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        int pad = Ui.px(this, 14);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(in);
        dialog("Choose City")
                .setView(box)
                .setPositiveButton("Search", (d, w) -> {
                    String q = in.getText().toString().trim();
                    if (q.isEmpty()) return;
                    new Thread(() -> {
                        List<Weather.Place> found;
                        try {
                            found = Weather.search(q);
                        } catch (Exception e) {
                            found = null;
                        }
                        List<Weather.Place> res = found;
                        runOnUiThread(() -> showCities(q, res));
                    }).start();
                })
                .setNegativeButton("Cancel", null)
                .show();
        in.requestFocus();
    }

    void showCities(String q, List<Weather.Place> res) {
        // A viewport change can destroy this instance while the search is running.
        if (isFinishing() || isDestroyed()) return;
        if (res == null) {
            TvToast.show(this, "Couldn't search. Check the internet connection.");
            return;
        }
        if (res.isEmpty()) {
            TvToast.show(this, "No city called \u201c" + q + "\u201d");
            return;
        }
        String[] names = new String[res.size()];
        for (int i = 0; i < names.length; i++) {
            Weather.Place pl = res.get(i);
            names[i] = pl.detail.isEmpty() ? pl.name : pl.name + "  \u00b7  " + pl.detail;
        }
        dialog("Choose City").setItems(names, (d, w) -> {
            Weather.setPlace(this, res.get(w));
            refreshAll();
        }).setNegativeButton("Cancel", null).show();
    }

    /** Address, QR and pairing code for sending content from a phone or computer. */
    void showPresentInfo() {
        if (!com.harsh.veylo.present.Presenter.enabled(this)) {
            TvToast.show(this, "Turn on Presentation mode first");
            return;
        }
        com.harsh.veylo.present.Presenter.ensureRunning(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.px(this, 16);
        box.setPadding(pad, pad, pad, pad / 2);
        android.widget.ImageView qr = new android.widget.ImageView(this);
        qr.setImageBitmap(com.harsh.veylo.present.Presenter.qr(Ui.px(this, 110)));
        qr.setBackgroundColor(Color.WHITE);
        qr.setPadding(Ui.px(this, 6), Ui.px(this, 6), Ui.px(this, 6), Ui.px(this, 6));
        box.addView(qr, new LinearLayout.LayoutParams(Ui.px(this, 122), Ui.px(this, 122)));
        TextView info = new TextView(this);
        String pin = com.harsh.veylo.present.Presenter.pin(this);
        info.setText("Open on a phone or computer on the same Wi-Fi:\n\n"
                + com.harsh.veylo.present.Presenter.address() + "\n\nPairing code\n"
                + pin.substring(0, 3) + " " + pin.substring(3));
        info.setTextColor(Color.WHITE);
        info.setTypeface(Ui.font(this, "medium"));
        Ui.textSize(info, 14);
        info.setPadding(Ui.px(this, 18), 0, 0, 0);
        box.addView(info);
        dialog("Send to this TV").setView(box).setPositiveButton("Done", null).show();
    }

    void chooseTypes() {
        String[] keys = {"both", "movie", "tv"};
        String[] names = {"Movies & Series", "Movies", "TV Series"};
        int cur = java.util.Arrays.asList(keys).indexOf(Suggestions.types(this));
        dialog("Content").setSingleChoiceItems(names, cur, (d, w) -> {
            Suggestions.prefs(this).edit().putString(Suggestions.K_TYPES, keys[w]).apply();
            Suggestions.changed(this);
            refreshAll();
            d.dismiss();
        }).show();
    }

    void chooseProviders() {
        int n = Suggestions.PROVIDERS.size();
        String[] names = new String[n];
        boolean[] on = new boolean[n];
        Set<String> cur = Suggestions.providers(this);
        for (int i = 0; i < n; i++) {
            Suggestions.Provider p = Suggestions.PROVIDERS.get(i);
            names[i] = p.name + (Suggestions.installed(this, p.pkg) ? "" : "  (not installed)");
            on[i] = cur.contains(String.valueOf(p.id));
        }
        dialog("Streaming services").setMultiChoiceItems(names, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Done", (d, w) -> {
                    Set<String> sel = new java.util.HashSet<>();
                    for (int i = 0; i < n; i++) if (on[i]) sel.add(String.valueOf(Suggestions.PROVIDERS.get(i).id));
                    if (sel.isEmpty()) {
                        TvToast.show(this, "Keep at least one service");
                        return;
                    }
                    Suggestions.prefs(this).edit().putStringSet(Suggestions.K_PROVIDERS, sel).apply();
                    Suggestions.changed(this);
                    refreshAll();
                }).setNegativeButton("Cancel", null).show();
    }

    void chooseLanguages() {
        int n = Suggestions.LANG_CODES.length;
        boolean[] on = new boolean[n];
        Set<String> cur = Suggestions.languages(this);
        for (int i = 0; i < n; i++) on[i] = cur.contains(Suggestions.LANG_CODES[i]);
        dialog(Suggestions.source(this).equals(Suggestions.SRC_TMDB) ? "Languages (none = any)" : "Languages (TMDB source only)")
                .setMultiChoiceItems(Suggestions.LANG_NAMES, on, (d, w, c) -> on[w] = c)
                .setPositiveButton("Done", (d, w) -> {
                    Set<String> sel = new java.util.HashSet<>();
                    for (int i = 0; i < n; i++) if (on[i]) sel.add(Suggestions.LANG_CODES[i]);
                    Suggestions.prefs(this).edit().putStringSet(Suggestions.K_LANGS, sel).apply();
                    Suggestions.changed(this);
                    refreshAll();
                }).setNegativeButton("Cancel", null).show();
    }

    void chooseAdvance() {
        int[] secs = {0, 6, 8, 12};
        String[] names = {"Off", "Every 6 s", "Every 8 s", "Every 12 s"};
        int cur = 0;
        for (int i = 0; i < secs.length; i++) if (secs[i] == Suggestions.advanceSeconds(this)) cur = i;
        dialog("Auto-advance").setSingleChoiceItems(names, cur, (d, w) -> {
            Suggestions.prefs(this).edit().putInt(Suggestions.K_ADVANCE, secs[w]).apply();
            refreshAll();
            d.dismiss();
        }).show();
    }
}
