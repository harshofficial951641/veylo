// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.content.Context;
import android.media.AudioManager;
import android.view.KeyEvent;

/**
 * Navigation sounds using Android TV's own system sounds (the same clicks Google's launcher and
 * Settings use): a per-direction focus sound when moving and the key click on select and Back,
 * played at 60% of the normal sound-effect level. Settings -> Home -> Navigation sounds.
 */
final class Clicks {
    static final float VOLUME = 0.6f;
    private static AudioManager audio;

    private Clicks() {
    }

    static boolean enabled(Context c) {
        return c.getSharedPreferences("sounds", Context.MODE_PRIVATE).getBoolean("nav_sounds", true);
    }

    static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences("sounds", Context.MODE_PRIVATE).edit().putBoolean("nav_sounds", on).apply();
    }

    static void init(Context c) {
        if (audio == null) audio = c.getApplicationContext().getSystemService(AudioManager.class);
    }

    private static void play(Context c, int effect) {
        init(c);
        if (audio != null && enabled(c)) audio.playSoundEffect(effect, VOLUME);
    }

    /** Focus moved: Android's focus sound for that direction. */
    static void move(Context c, int keyCode) {
        int fx;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: fx = AudioManager.FX_FOCUS_NAVIGATION_UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: fx = AudioManager.FX_FOCUS_NAVIGATION_DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: fx = AudioManager.FX_FOCUS_NAVIGATION_LEFT; break;
            default: fx = AudioManager.FX_FOCUS_NAVIGATION_RIGHT; break;
        }
        play(c, fx);
    }

    /** Something was chosen. */
    static void select(Context c) {
        play(c, AudioManager.FX_KEY_CLICK);
    }

    /** Back. */
    static void back(Context c) {
        play(c, AudioManager.FX_KEY_CLICK);
    }

    // ------------------------------------------------------------ Android's own sounds

    /*
     * Android plays its own click (on every View click) and focus sounds (when it moves focus for a
     * D-pad press) according to the TV's system setting, not Veylo's. So Veylo silences them on its
     * views and moves focus itself; its own sounds above, governed by the Sounds switch, are then
     * the only ones (and there are no double clicks when it is on).
     */

    private static final android.view.ViewGroup.OnHierarchyChangeListener QUIET =
            new android.view.ViewGroup.OnHierarchyChangeListener() {
                @Override public void onChildViewAdded(android.view.View parent, android.view.View child) {
                    quiet(child);
                }

                @Override public void onChildViewRemoved(android.view.View parent, android.view.View child) {
                }
            };

    /** Silences Android's click sound on a view tree, including views added to it later. */
    static void quiet(android.view.View v) {
        v.setSoundEffectsEnabled(false);
        if (!(v instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup g = (android.view.ViewGroup) v;
        // These widgets rely on their own hierarchy listener; their children are still silenced.
        if (!(g instanceof android.widget.RadioGroup) && !(g instanceof android.widget.TableLayout)) {
            g.setOnHierarchyChangeListener(QUIET);
        }
        for (int i = 0; i < g.getChildCount(); i++) quiet(g.getChildAt(i));
    }

    /**
     * A D-pad press nothing else used: move focus here, so Android doesn't (with its own sound).
     * Returns true when focus moved.
     */
    static boolean moveFocus(android.view.Window w, KeyEvent ev) {
        if (ev.getAction() != KeyEvent.ACTION_DOWN || w == null) return false;
        int dir;
        switch (ev.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP: dir = android.view.View.FOCUS_UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: dir = android.view.View.FOCUS_DOWN; break;
            case KeyEvent.KEYCODE_DPAD_LEFT: dir = android.view.View.FOCUS_LEFT; break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: dir = android.view.View.FOCUS_RIGHT; break;
            default: return false;
        }
        android.view.View f = w.getDecorView().findFocus();
        if (f == null) return false;
        android.view.View n = f.focusSearch(dir);
        return n != null && n != f && n.requestFocus(dir);
    }

    /** Every pop-up is presented the tvOS way (alert, action list or keyboard page). */
    static android.app.AlertDialog.Builder dialog(Context c) {
        return new TvDialogs.Builder(c);
    }

    /** A dialog that follows the Sounds switch too (its own window). */
    static void quiet(android.app.Dialog d) {
        d.setOnKeyListener((dialog, keyCode, event) -> {
            MainActivity.navSound(d.getContext(), event);
            return false;
        });
        d.setOnShowListener(x -> {
            if (d.getWindow() != null) {
                android.view.View decor = d.getWindow().getDecorView();
                quiet(decor);
                styleDialogText(decor);
                if (d instanceof android.app.AlertDialog) {
                    android.widget.ListView choices = ((android.app.AlertDialog) d).getListView();
                    if (choices != null && choices.getAdapter() instanceof ChoiceAdapter) {
                        choices.setSelector(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
                        choices.setDivider(null);
                        choices.setOnFocusChangeListener((v, focused) -> {
                            for (int i = 0; i < choices.getChildCount(); i++) {
                                android.view.View child = choices.getChildAt(i);
                                if (child instanceof ChoiceRow) ((ChoiceRow) child).updateVisual();
                            }
                        });
                        for (int i = 0; i < choices.getChildCount(); i++) {
                            android.view.View child = choices.getChildAt(i);
                            if (child instanceof ChoiceRow) ((ChoiceRow) child).updateVisual();
                        }
                    }
                }
            }
        });
    }

    private static final class ChoiceAdapter extends android.widget.ArrayAdapter<CharSequence> {
        ChoiceAdapter(Context context, CharSequence[] items) {
            super(context, 0, items);
        }

        @Override public android.view.View getView(int position, android.view.View recycled, android.view.ViewGroup parent) {
            ChoiceRow row = recycled instanceof ChoiceRow ? (ChoiceRow) recycled : new ChoiceRow(getContext());
            row.bind(getItem(position));
            return row;
        }
    }

    /** ListView owns selection and checked state; the row changes only their visual treatment. */
    private static final class ChoiceRow extends android.widget.LinearLayout implements android.widget.Checkable {
        private final android.widget.TextView label;
        private final android.widget.TextView check;
        private final android.graphics.drawable.GradientDrawable plate;
        private boolean checked;

        ChoiceRow(Context context) {
            super(context);
            setOrientation(HORIZONTAL);
            setGravity(android.view.Gravity.CENTER_VERTICAL);
            setLayoutParams(new android.widget.AbsListView.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(context, 48)));
            setPadding(Ui.px(context, 18), Ui.px(context, 8), Ui.px(context, 18), Ui.px(context, 8));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            plate = new android.graphics.drawable.GradientDrawable();
            plate.setCornerRadius(Ui.px(context, 10));
            setBackground(plate);
            label = new android.widget.TextView(context);
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setTypeface(Ui.font(context, "regular"));
            label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            Ui.textSize(label, 16);
            addView(label, new LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            check = new android.widget.TextView(context);
            check.setText("\u2713");
            check.setTypeface(Ui.font(context, "semibold"));
            check.setGravity(android.view.Gravity.CENTER);
            check.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            Ui.textSize(check, 17);
            LayoutParams mark = new LayoutParams(Ui.px(context, 22), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            mark.leftMargin = Ui.px(context, 16);
            addView(check, mark);
            updateVisual();
        }

        void bind(CharSequence text) {
            label.setText(text);
            setContentDescription(text);
            updateVisual();
        }

        @Override public void setChecked(boolean value) {
            checked = value;
            updateVisual();
        }
        @Override public boolean isChecked() { return checked; }
        @Override public void toggle() { setChecked(!checked); }

        @Override protected void drawableStateChanged() {
            super.drawableStateChanged();
            updateVisual();
        }

        void updateVisual() {
            if (label == null || check == null || plate == null) return;
            boolean focused = isPressed() || isFocused() || (isSelected()
                    && getParent() instanceof android.view.View && ((android.view.View) getParent()).hasFocus());
            plate.setColor(focused ? 0xFFF5F5F7 : android.graphics.Color.TRANSPARENT);
            int color = focused ? 0xFF161619 : 0xFFF5F5F7;
            label.setTextColor(color);
            check.setTextColor(color);
            check.setVisibility(checked ? VISIBLE : INVISIBLE);
        }

        @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.CheckedTextView");
            info.setCheckable(true);
            info.setChecked(checked);
        }
    }

    private static void styleDialogText(android.view.View view) {
        if (view instanceof android.widget.TextView) {
            android.widget.TextView text = (android.widget.TextView) view;
            boolean button = text instanceof android.widget.Button;
            int titleId = view.getResources().getIdentifier("alertTitle", "id", "android");
            if (!(view.getParent() instanceof ChoiceRow)) {
                text.setTypeface(Ui.font(view.getContext(), button || view.getId() == titleId ? "semibold" : "regular"));
                Ui.textSize(text, view.getId() == titleId ? 20 : button ? 14 : 15);
            }
            if (button) {
                android.widget.Button action = (android.widget.Button) text;
                action.setAllCaps(false);
                android.graphics.drawable.GradientDrawable plate = new android.graphics.drawable.GradientDrawable();
                plate.setCornerRadius(Ui.px(view.getContext(), 22));
                plate.setColor(0x1FFFFFFF);
                action.setBackground(plate);
                int horizontal = Ui.px(view.getContext(), 16), vertical = Ui.px(view.getContext(), 6);
                action.setPadding(horizontal, vertical, horizontal, vertical);
                action.setOnFocusChangeListener((v, focused) -> {
                    plate.setColor(focused ? 0xFFF5F5F7 : 0x1FFFFFFF);
                    action.setTextColor(focused ? 0xFF161619 : 0xFFF5F5F7);
                });
                boolean focused = action.hasFocus();
                plate.setColor(focused ? 0xFFF5F5F7 : 0x1FFFFFFF);
                action.setTextColor(focused ? 0xFF161619 : 0xFFF5F5F7);
            }
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) styleDialogText(group.getChildAt(i));
        }
    }
}
