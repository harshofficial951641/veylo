// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Every pop-up in tvOS form, drawn entirely by Home (no Android dialog chrome, no Android
 * keyboard): alerts with a centred title, message and stacked buttons; action lists; and a
 * full-screen tvOS text-entry page with the linear on-screen keyboard. Built through the
 * familiar AlertDialog.Builder calls so existing code keeps working.
 */
final class TvDialogs {
    private TvDialogs() { }

    static final class Spec {
        CharSequence title, message;
        View view;
        CharSequence[] items;
        int mode = -1;  // 0 single, 1 multi, 2 plain items
        int checked = -1;
        boolean[] on;
        DialogInterface.OnClickListener click, pos, neg, neu;
        DialogInterface.OnMultiChoiceClickListener multi;
        CharSequence posText, negText, neuText;
        DialogInterface.OnDismissListener dismissed;
        boolean cancelable = true;
    }

    /** Drop-in builder: records the AlertDialog calls and presents them the tvOS way. */
    static class Builder extends AlertDialog.Builder {
        final Spec s = new Spec();
        final Context ctx;

        Builder(Context c) {
            super(c);
            ctx = c;
        }

        @Override public AlertDialog.Builder setTitle(CharSequence t) { s.title = t; return this; }
        @Override public AlertDialog.Builder setTitle(int id) { s.title = ctx.getString(id); return this; }
        @Override public AlertDialog.Builder setMessage(CharSequence m) { s.message = m; return this; }
        @Override public AlertDialog.Builder setMessage(int id) { s.message = ctx.getString(id); return this; }
        @Override public AlertDialog.Builder setView(View v) { s.view = v; return this; }
        @Override public AlertDialog.Builder setCancelable(boolean c) { s.cancelable = c; return this; }
        @Override public AlertDialog.Builder setOnDismissListener(DialogInterface.OnDismissListener l) { s.dismissed = l; return this; }

        @Override public AlertDialog.Builder setSingleChoiceItems(CharSequence[] items, int checked, DialogInterface.OnClickListener l) {
            s.items = items; s.mode = 0; s.checked = checked; s.click = l; return this;
        }
        @Override public AlertDialog.Builder setMultiChoiceItems(CharSequence[] items, boolean[] on, DialogInterface.OnMultiChoiceClickListener l) {
            s.items = items; s.mode = 1; s.on = on; s.multi = l; return this;
        }
        @Override public AlertDialog.Builder setItems(CharSequence[] items, DialogInterface.OnClickListener l) {
            s.items = items; s.mode = 2; s.click = l; return this;
        }
        @Override public AlertDialog.Builder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) { s.posText = t; s.pos = l; return this; }
        @Override public AlertDialog.Builder setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) { s.negText = t; s.neg = l; return this; }
        @Override public AlertDialog.Builder setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) { s.neuText = t; s.neu = l; return this; }
        @Override public AlertDialog.Builder setPositiveButton(int id, DialogInterface.OnClickListener l) { return setPositiveButton(ctx.getString(id), l); }
        @Override public AlertDialog.Builder setNegativeButton(int id, DialogInterface.OnClickListener l) { return setNegativeButton(ctx.getString(id), l); }
        @Override public AlertDialog.Builder setNeutralButton(int id, DialogInterface.OnClickListener l) { return setNeutralButton(ctx.getString(id), l); }

        /** Shows the tvOS presentation. Returns null: callers never need the Android dialog. */
        @Override public AlertDialog show() {
            present(ctx, s);
            return null;
        }
    }

    // ------------------------------------------------------------------ presentation

    static final class Handle implements DialogInterface {
        Dialog d;
        @Override public void cancel() { dismiss(); }
        @Override public void dismiss() {
            if (d != null && d.isShowing()) {
                try { d.dismiss(); } catch (RuntimeException ignored) { }
            }
        }
    }

    static EditText findEdit(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                EditText e = findEdit(g.getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    static void present(Context c, Spec s) {
        Handle h = new Handle();
        Dialog d = new Dialog(c, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        h.d = d;
        d.setCancelable(s.cancelable);
        d.setOnDismissListener(x -> { if (s.dismissed != null) s.dismissed.onDismiss(h); });
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0f);
        }
        FrameLayout root = new FrameLayout(c);
        root.setBackground(backdrop(c));
        EditText edit = s.view == null ? null : findEdit(s.view);
        View content = edit != null ? keyboard(c, s, h, edit) : alert(c, s, h);
        root.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        d.setContentView(root);
        Ui.installTracking(d.getWindow());
        d.setOnKeyListener((dd, keyCode, ev) -> {
            MainActivity.navSound(c, ev);
            return false;
        });
        Clicks.quiet(root);
        root.setAlpha(0f);
        d.show();
        root.animate().alpha(1f).setDuration(Motion.d(200)).start();
    }

    /** tvOS presents pop-ups over a blurred, darkened copy of the screen behind them. */
    static android.graphics.drawable.Drawable backdrop(Context c) {
        try {
            if (c instanceof android.app.Activity) {
                View decor = ((android.app.Activity) c).getWindow().getDecorView();
                int f = 8, w = Math.max(2, decor.getWidth() / f), h = Math.max(2, decor.getHeight() / f);
                android.graphics.Bitmap small = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas cv = new android.graphics.Canvas(small);
                cv.scale(1f / f, 1f / f);
                decor.draw(cv);
                android.graphics.Bitmap blurred = Ui.blur(small, w, h, 3, 3);
                small.recycle();
                android.graphics.drawable.BitmapDrawable bd = new android.graphics.drawable.BitmapDrawable(c.getResources(), blurred);
                bd.setFilterBitmap(true);
                return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
                        bd, new ColorDrawable(0xA6000000)});
            }
        } catch (RuntimeException ignored) {
            // fall back to a plain dim
        }
        return new ColorDrawable(0xE6000000);
    }

    // ------------------------------------------------------------------ alert / action list

    static View alert(Context c, Spec s, Handle h) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int width = Ui.px(c, 330);

        if (!TextUtils.isEmpty(s.title)) {
            TextView t = text(c, s.title, 20, "display", 0xFFF5F5F7);
            t.setGravity(Gravity.CENTER);
            t.setMaxWidth(Ui.px(c, 520));
            col.addView(t, wrap());
        }
        if (!TextUtils.isEmpty(s.message)) {
            TextView m = text(c, s.message, 13, "regular", 0xB3EBEBF5);
            m.setGravity(Gravity.CENTER);
            m.setMaxWidth(Ui.px(c, 480));
            m.setLineSpacing(0, 1.15f);
            LinearLayout.LayoutParams lp = wrap();
            lp.topMargin = Ui.px(c, 10);
            col.addView(m, lp);
        }

        LinearLayout buttons = new LinearLayout(c);
        buttons.setOrientation(LinearLayout.VERTICAL);
        buttons.setClipChildren(false);
        buttons.setClipToPadding(false);
        List<View> all = new ArrayList<>();
        if (s.items != null) {
            for (int i = 0; i < s.items.length; i++) {
                final int idx = i;
                View b = button(c, String.valueOf(s.items[i]).replace("  (default)", " (Default)"),
                        () -> s.mode == 0 && s.checked == idx || s.mode == 1 && s.on != null && s.on[idx], v -> {
                            if (s.mode == 0) {
                                s.checked = idx;
                                refresh(all);
                                if (s.click != null) s.click.onClick(h, idx);
                            } else if (s.mode == 1) {
                                s.on[idx] = !s.on[idx];
                                if (s.multi != null) s.multi.onClick(h, idx, s.on[idx]);
                                refresh(all);
                            } else {
                                h.dismiss();
                                if (s.click != null) s.click.onClick(h, idx);
                            }
                        });
                buttons.addView(b, buttonLp(c));
                all.add(b);
            }
        }
        if (s.posText != null) all.add(addButton(c, buttons, s.posText, h, s.pos, DialogInterface.BUTTON_POSITIVE));
        if (s.neuText != null) all.add(addButton(c, buttons, s.neuText, h, s.neu, DialogInterface.BUTTON_NEUTRAL));
        if (s.negText != null) all.add(addButton(c, buttons, s.negText, h, s.neg, DialogInterface.BUTTON_NEGATIVE));
        if (all.isEmpty()) all.add(addButton(c, buttons, "OK", h, null, DialogInterface.BUTTON_POSITIVE));

        View list = buttons;
        if (all.size() > 6) {
            ScrollView sv = new ScrollView(c);
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipToPadding(false);
            sv.setClipChildren(false);
            sv.setFadingEdgeLength(Ui.px(c, 24));
            sv.setVerticalFadingEdgeEnabled(true);
            sv.addView(buttons);
            list = sv;
        }
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(width + Ui.px(c, 24),
                all.size() > 6 ? Ui.px(c, 300) : ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.px(c, 26);
        buttons.setPadding(Ui.px(c, 12), Ui.px(c, 4), Ui.px(c, 12), Ui.px(c, 4));
        col.addView(list, blp);

        FrameLayout box = new FrameLayout(c);
        box.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        // Start on the checked option (choice lists) or the first button.
        View first = all.get(0);
        if (s.mode == 0 && s.checked >= 0 && s.checked < all.size()) first = all.get(s.checked);
        View f = first;
        box.post(f::requestFocus);
        return box;
    }

    interface Checked { boolean get(); }

    static void refresh(List<View> all) {
        for (View v : all) if (v.getTag() instanceof Runnable) ((Runnable) v.getTag()).run();
    }

    static View addButton(Context c, LinearLayout parent, CharSequence label, Handle h,
            DialogInterface.OnClickListener l, int which) {
        View b = button(c, label, null, v -> {
            h.dismiss();
            if (l != null) l.onClick(h, which);
        });
        parent.addView(b, buttonLp(c));
        return b;
    }

    static LinearLayout.LayoutParams buttonLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(c, 34));
        lp.bottomMargin = Ui.px(c, 6);
        return lp;
    }

    /** A tvOS alert button: translucent plate, white and lifted when focused, optional check. */
    static View button(Context c, CharSequence label, Checked checked, View.OnClickListener click) {
        FrameLayout b = new FrameLayout(c);
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(label);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.px(c, 8));
        bg.setColor(0x26FFFFFF);
        b.setBackground(bg);
        TextView t = text(c, label, 14.5f, "medium", 0xFFF5F5F7);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        tlp.leftMargin = tlp.rightMargin = Ui.px(c, 34);
        b.addView(t, tlp);
        android.widget.ImageView mark = new android.widget.ImageView(c);
        int mh = Ui.px(c, 11);
        android.graphics.Bitmap idle = AppleArt.check(mh, 0xFFF5F5F7), lit = AppleArt.check(mh, 0xFF1D1D1F);
        mark.setImageBitmap(idle);
        FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(idle.getWidth(), mh, Gravity.CENTER_VERTICAL | Gravity.END);
        mlp.rightMargin = Ui.px(c, 14);
        b.addView(mark, mlp);
        Runnable sync = () -> {
            boolean on = checked != null && checked.get();
            mark.setVisibility(on ? View.VISIBLE : View.INVISIBLE);
            b.setContentDescription(label + (on ? ", selected" : ""));
        };
        b.setTag(sync);
        sync.run();
        b.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0xFFFFFFFF : 0x26FFFFFF);
            t.setTextColor(has ? 0xFF1D1D1F : 0xFFF5F5F7);
            mark.setImageBitmap(has ? lit : idle);
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).translationZ(has ? Ui.px(c, 6) : 0)
                    .setDuration(Motion.d(150)).start();
        });
        b.setOnClickListener(v -> {
            Clicks.select(c);
            click.onClick(v);
        });
        return b;
    }

    // ------------------------------------------------------------------ keyboard

    static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    static final String SYMBOLS = "1234567890.-_@#$%&*!?/:;'\"()+=,~";

    /** tvOS text entry: title, the field, a single linear row of characters and the mode keys. */
    static View keyboard(Context c, Spec s, Handle h, EditText edit) {
        boolean password = (edit.getInputType() & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_PASSWORD;
        StringBuilder value = new StringBuilder(edit.getText());
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.px(c, 60), Ui.px(c, 70), Ui.px(c, 60), 0);

        TextView title = text(c, s.title == null ? "" : s.title, 20, "display", 0xFFF5F5F7);
        title.setGravity(Gravity.CENTER);
        col.addView(title, wrap());
        if (!TextUtils.isEmpty(s.message)) {
            TextView m = text(c, s.message, 12.5f, "regular", 0x99EBEBF5);
            m.setGravity(Gravity.CENTER);
            m.setMaxWidth(Ui.px(c, 560));
            LinearLayout.LayoutParams lp = wrap();
            lp.topMargin = Ui.px(c, 8);
            col.addView(m, lp);
        }

        TextView field = text(c, "", 17, "regular", 0xFFF5F5F7);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setSingleLine(true);
        field.setEllipsize(TextUtils.TruncateAt.START);
        field.setPadding(Ui.px(c, 16), 0, Ui.px(c, 16), 0);
        GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(Ui.px(c, 8));
        fb.setColor(0x26FFFFFF);
        field.setBackground(fb);
        CharSequence hint = edit.getHint();
        Runnable show = () -> {
            if (value.length() == 0) {
                field.setText(hint == null ? "" : hint);
                field.setTextColor(0x66EBEBF5);
            } else {
                field.setText(password ? repeat('•', value.length()) : value.toString());
                field.setTextColor(0xFFF5F5F7);
            }
            field.append("|");
        };
        show.run();
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(Ui.px(c, 560), Ui.px(c, 38));
        flp.topMargin = Ui.px(c, 26);
        col.addView(field, flp);

        // Character row (scrolls with focus, like tvOS).
        HorizontalScrollView scroller = new HorizontalScrollView(c);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setClipToPadding(false);
        scroller.setClipChildren(false);
        scroller.setFadingEdgeLength(Ui.px(c, 40));
        scroller.setHorizontalFadingEdgeEnabled(true);
        LinearLayout chars = new LinearLayout(c);
        chars.setOrientation(LinearLayout.HORIZONTAL);
        chars.setClipChildren(false);
        chars.setPadding(Ui.px(c, 20), Ui.px(c, 8), Ui.px(c, 20), Ui.px(c, 8));
        scroller.addView(chars);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.px(c, 58));
        slp.topMargin = Ui.px(c, 26);
        col.addView(scroller, slp);

        String[] mode = {LOWER};
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            int focusIndex = -1;
            for (int i = 0; i < chars.getChildCount(); i++) if (chars.getChildAt(i).hasFocus()) focusIndex = i;
            chars.removeAllViews();
            for (int i = 0; i < mode[0].length(); i++) {
                char ch = mode[0].charAt(i);
                View k = key(c, String.valueOf(ch), Ui.px(c, 30), v -> {
                    value.append(ch);
                    show.run();
                });
                LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(Ui.px(c, 30), Ui.px(c, 40));
                klp.rightMargin = Ui.px(c, 4);
                chars.addView(k, klp);
            }
            if (focusIndex >= 0) chars.getChildAt(Math.min(focusIndex, chars.getChildCount() - 1)).requestFocus();
        };
        fill[0].run();

        // Mode and action keys.
        LinearLayout actions = new LinearLayout(c);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        actions.setClipChildren(false);
        String[][] defs = {{"abc", "a"}, {"ABC", "A"}, {"123", "1"}, {"space", " "}, {"delete", "\b"}, {"Done", "\n"}};
        for (String[] def : defs) {
            View k = key(c, def[0], Ui.px(c, def[0].equals("Done") ? 110 : 84), v -> {
                switch (def[1]) {
                    case "a": mode[0] = LOWER; fill[0].run(); break;
                    case "A": mode[0] = UPPER; fill[0].run(); break;
                    case "1": mode[0] = SYMBOLS; fill[0].run(); break;
                    case " ": value.append(' '); show.run(); break;
                    case "\b": if (value.length() > 0) value.setLength(value.length() - 1); show.run(); break;
                    default:
                        edit.setText(value.toString());
                        h.dismiss();
                        if (s.pos != null) s.pos.onClick(h, DialogInterface.BUTTON_POSITIVE);
                        break;
                }
            });
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.px(c, def[0].equals("Done") ? 110 : 84), Ui.px(c, 36));
            alp.leftMargin = alp.rightMargin = Ui.px(c, 5);
            actions.addView(k, alp);
        }
        LinearLayout.LayoutParams aclp = wrap();
        aclp.topMargin = Ui.px(c, 14);
        col.addView(actions, aclp);

        TextView hintText = text(c, "Press Back to cancel", 11, "regular", 0x66EBEBF5);
        LinearLayout.LayoutParams hlp = wrap();
        hlp.topMargin = Ui.px(c, 18);
        col.addView(hintText, hlp);

        // Back cancels the entry.
        h.d.setOnCancelListener(x -> { if (s.neg != null) s.neg.onClick(h, DialogInterface.BUTTON_NEGATIVE); });
        // Hardware/IR keyboard and remote number keys type directly.
        col.setFocusable(false);
        h.d.setOnKeyListener((dd, keyCode, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN) return false;
            int u = ev.getUnicodeChar();
            if (keyCode == KeyEvent.KEYCODE_DEL) {
                if (value.length() > 0) value.setLength(value.length() - 1);
                show.run();
                return true;
            }
            if (u >= 32 && keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER) {
                value.append((char) u);
                show.run();
                return true;
            }
            return false;
        });
        chars.post(() -> chars.getChildAt(0).requestFocus());
        return col;
    }

    static View key(Context c, String label, int width, View.OnClickListener click) {
        TextView k = text(c, label, label.length() == 1 ? 16 : 12.5f, label.length() == 1 ? "regular" : "medium", 0xFFF5F5F7);
        k.setGravity(Gravity.CENTER);
        k.setFocusable(true);
        k.setClickable(true);
        k.setContentDescription(label.equals(" ") ? "space" : label);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.px(c, 7));
        bg.setColor(label.length() == 1 ? Color.TRANSPARENT : 0x1FFFFFFF);
        k.setBackground(bg);
        int idle = label.length() == 1 ? Color.TRANSPARENT : 0x1FFFFFFF;
        k.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0xFFFFFFFF : idle);
            k.setTextColor(has ? 0xFF1D1D1F : 0xFFF5F5F7);
            v.animate().scaleX(has ? 1.18f : 1f).scaleY(has ? 1.18f : 1f).translationZ(has ? Ui.px(c, 6) : 0)
                    .setDuration(Motion.d(120)).start();
        });
        k.setOnClickListener(v -> {
            Clicks.select(c);
            click.onClick(v);
        });
        return k;
    }

    static String repeat(char ch, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(ch);
        return b.toString();
    }

    static TextView text(Context c, CharSequence s, float size, String weight, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTypeface(Ui.font(c, weight));
        Ui.textSize(t, size);
        t.setIncludeFontPadding(false);
        return t;
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
