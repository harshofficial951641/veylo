// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * tvOS-style notification banner (a dark glass capsule at the top right) in place of Android's
 * grey toast. Falls back to a plain toast only when there is no activity window to draw in.
 */
final class TvToast {
    private TvToast() { }

    private static final Object TAG = new Object();

    static void show(Context c, CharSequence text) {
        Activity a = c instanceof Activity ? (Activity) c : null;
        if (a == null || a.isFinishing() || a.getWindow() == null) {
            android.widget.Toast.makeText(c.getApplicationContext(), text, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        a.runOnUiThread(() -> attach(a, text));
    }

    private static void attach(Activity a, CharSequence text) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        View old = decor.findViewWithTag(TAG);
        if (old != null) decor.removeView(old);

        TextView t = new TextView(a);
        t.setTag(TAG);
        t.setText(text);
        t.setTextColor(0xFFF5F5F7);
        t.setTypeface(Ui.font(a, "medium"));
        Ui.textSize(t, 13);
        t.setMaxWidth(Ui.px(a, 340));
        t.setMaxLines(3);
        int h = Ui.px(a, 16), v = Ui.px(a, 10);
        t.setPadding(h, v, h, v);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(Ui.px(a, 18));
        bg.setColor(0xE62C2C30);
        bg.setStroke(Math.max(1, Ui.px(a, 0.6f)), 0x33FFFFFF);
        t.setBackground(bg);
        t.setElevation(Ui.px(a, 12));
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lp.topMargin = Ui.px(a, 28);
        lp.rightMargin = Ui.px(a, 34);
        decor.addView(t, lp);
        t.setAlpha(0f);
        t.setTranslationY(-Ui.px(a, 16));
        t.animate().alpha(1f).translationY(0).setDuration(Motion.d(260)).start();
        int duration = Math.min(5000, 2200 + text.length() * 30);
        t.postDelayed(() -> t.animate().alpha(0f).translationY(-Ui.px(a, 12)).setDuration(Motion.d(220))
                .withEndAction(() -> decor.removeView(t)).start(), duration);
    }
}
