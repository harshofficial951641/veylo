// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.app.Activity;
import android.content.Context;
import android.graphics.Point;
import android.os.Build;
import android.util.TypedValue;
import android.view.Display;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * Resolution-independent sizing. The launcher is designed on a 960x540 grid (tvOS points / 2);
 * every size scales with the connected display's actual resolution, not its declared density,
 * so 720p, 1080p and 4K outputs (and any density setting) get the same proportions.
 */
public final class Ui {
    private Ui() { }

    /** Display size in pixels for the window this context is shown on. */
    static Point screen(Context c) {
        Point p = new Point();
        WindowManager wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        Display d = Build.VERSION.SDK_INT >= 30 && c instanceof Activity ? ((Activity) c).getDisplay() : wm.getDefaultDisplay();
        if (d == null) d = wm.getDefaultDisplay();
        d.getRealSize(p);
        if (p.x < p.y) p.set(p.y, p.x);  // TVs are landscape; guard against a transient portrait report
        return p;
    }

    /** Pixels per design unit (1 unit = 1/960 of the screen width, capped by height for odd aspect ratios). */
    static float unit(Context c) {
        Point p = screen(c);
        return Math.min(p.x / 960f, p.y / 540f);
    }

    public static int px(Context c, float units) {
        return Math.round(units * unit(c));
    }

    private static final java.util.Map<String, android.graphics.Typeface> FONTS = new java.util.HashMap<>();

    /**
     * Inter (OFL, bundled): the closest open font to Apple's SF. "display" is Inter Display Bold for
     * large titles; "regular", "medium", "semibold" for UI and body text.
     */
    // ------------------------------------------------------------ SF-matched tracking for Inter
    // Measured against tvOS 26.6.1's system font (its per-size tracking table and advance widths,
    // re/spec/match_inter_sf.py): the letter spacing, in em, that makes Inter set the same line
    // length as tvOS text at each point size. Only numbers are used; no Apple font ships.
    private static final float[] TRACK_PT = {17, 20, 23, 25, 29, 31, 38, 48, 57, 76};
    private static final float[] TRACK_REGULAR = {-.0279f, -.0386f, -.0459f, -.0470f, -.0471f, -.0476f, -.0507f, -.0532f, -.0554f, -.0597f};
    private static final float[] TRACK_MEDIUM = {-.0225f, -.0328f, -.0394f, -.0401f, -.0399f, -.0404f, -.0435f, -.0460f, -.0482f, -.0524f};
    private static final float[] TRACK_SEMIBOLD = {-.0172f, -.0271f, -.0327f, -.0332f, -.0327f, -.0332f, -.0364f, -.0388f, -.0410f, -.0453f};
    private static final float[] TRACK_DISPLAY = {.0170f, .0074f, .0025f, .0025f, .0033f, .0028f, -.0004f, -.0028f, -.0050f, -.0093f};

    /** Letter spacing (em) for Inter at a tvOS point size (1920x1080 points). */
    static float trackingEm(String weight, float pt) {
        float[] t = "display".equals(weight) ? TRACK_DISPLAY : "semibold".equals(weight) ? TRACK_SEMIBOLD
                : "medium".equals(weight) ? TRACK_MEDIUM : TRACK_REGULAR;
        if (pt <= TRACK_PT[0]) return t[0];
        for (int i = 1; i < TRACK_PT.length; i++) {
            if (pt <= TRACK_PT[i]) {
                float f = (pt - TRACK_PT[i - 1]) / (TRACK_PT[i] - TRACK_PT[i - 1]);
                return t[i - 1] + (t[i] - t[i - 1]) * f;
            }
        }
        return t[t.length - 1];
    }

    private static String weightOf(android.graphics.Typeface tf) {
        if (tf == null) return null;
        for (java.util.Map.Entry<String, android.graphics.Typeface> e : FONTS.entrySet()) {
            if (e.getValue() == tf) return e.getKey();
        }
        return null;
    }

    /** Values this pass set, so later passes can update them while leaving hand-set spacing alone. */
    private static final java.util.WeakHashMap<android.widget.TextView, Float> AUTO_TRACK = new java.util.WeakHashMap<>();

    /** Applies SF-matched tracking to every Inter TextView under root that has no spacing of its own. */
    static void applyTracking(android.view.View v, float pxPerPt) {
        if (v instanceof android.widget.TextView) {
            android.widget.TextView tv = (android.widget.TextView) v;
            String w = weightOf(tv.getTypeface());
            if (w != null) {
                Float auto = AUTO_TRACK.get(tv);
                float cur = tv.getLetterSpacing();
                if (cur == 0f || (auto != null && cur == auto)) {
                    float em = trackingEm(w, tv.getTextSize() / pxPerPt);
                    if (cur != em) tv.setLetterSpacing(em);
                    AUTO_TRACK.put(tv, em);
                }
            }
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) applyTracking(g.getChildAt(i), pxPerPt);
        }
    }

    /** Keeps a window's text tracked as views are added or resized (at most every 200 ms). */
    static void installTracking(android.view.Window window) {
        final android.view.View decor = window.getDecorView();
        final float pxPerPt = screen(decor.getContext()).x / 1920f;
        final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
        final boolean[] queued = {false};
        final Runnable pass = () -> { queued[0] = false; applyTracking(decor, pxPerPt); };
        decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (!queued[0]) { queued[0] = true; h.postDelayed(pass, 200); }
        });
        decor.post(pass);
    }

    public static android.graphics.Typeface font(Context c, String weight) {
        android.graphics.Typeface t = FONTS.get(weight);
        if (t == null) {
            String file = weight.equals("display") ? "InterDisplay-Bold" : weight.equals("medium") ? "Inter-Medium"
                    : weight.equals("semibold") ? "Inter-SemiBold" : "Inter-Regular";
            try {
                t = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/" + file + ".ttf");
            } catch (RuntimeException e) {
                t = android.graphics.Typeface.DEFAULT;
            }
            FONTS.put(weight, t);
        }
        return t;
    }

    /**
     * Small, heavily blurred copy of an image (box blur, several passes). Used as the backdrop
     * that Liquid Glass surfaces sample; at this size it costs a few milliseconds.
     */
    static android.graphics.Bitmap blur(android.graphics.Bitmap src, int w, int h, int radius, int passes) {
        if (src == null) return null;
        android.graphics.Bitmap scaled = android.graphics.Bitmap.createScaledBitmap(src, w, h, true);
        android.graphics.Bitmap b;
        try {
            b = scaled.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
        } finally {
            // Scaling may return src itself when its dimensions already match.
            if (scaled != src) scaled.recycle();
        }
        int[] px = new int[w * h], tmp = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int p = 0; p < passes; p++) {
            boxBlur(px, tmp, w, h, radius, true);
            boxBlur(tmp, px, w, h, radius, false);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
        return b;
    }

    /** Liquid Glass backdrop: blurred image with boosted saturation and a slight lift, baked once. */
    static android.graphics.Bitmap glassBackdrop(android.graphics.Bitmap src, int w, int h) {
        android.graphics.Bitmap blurred = blur(src, w, h, 3, 3);
        if (blurred == null) return null;
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        cm.setSaturation(1.6f);
        cm.postConcat(new android.graphics.ColorMatrix(new float[]{
                1.05f, 0, 0, 0, 14, 0, 1.05f, 0, 0, 14, 0, 0, 1.05f, 0, 14, 0, 0, 0, 1, 0}));
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        p.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
        new android.graphics.Canvas(out).drawBitmap(blurred, 0, 0, p);
        blurred.recycle();
        return out;
    }

    private static void boxBlur(int[] in, int[] out, int w, int h, int r, boolean horizontal) {
        int len = horizontal ? w : h, lines = horizontal ? h : w;
        for (int l = 0; l < lines; l++) {
            int ra = 0, ga = 0, ba = 0, n = 0;
            for (int i = -r; i <= r; i++) {
                int k = Math.max(0, Math.min(len - 1, i));
                int c = in[horizontal ? l * w + k : k * w + l];
                ra += (c >> 16) & 0xFF; ga += (c >> 8) & 0xFF; ba += c & 0xFF; n++;
            }
            for (int i = 0; i < len; i++) {
                out[horizontal ? l * w + i : i * w + l] = 0xFF000000 | ((ra / n) << 16) | ((ga / n) << 8) | (ba / n);
                int outI = Math.max(0, Math.min(len - 1, i - r)), inI = Math.max(0, Math.min(len - 1, i + r + 1));
                int co = in[horizontal ? l * w + outI : outI * w + l], ci = in[horizontal ? l * w + inI : inI * w + l];
                ra += ((ci >> 16) & 0xFF) - ((co >> 16) & 0xFF);
                ga += ((ci >> 8) & 0xFF) - ((co >> 8) & 0xFF);
                ba += (ci & 0xFF) - (co & 0xFF);
            }
        }
    }

    /** Text sized in design units so type scales with the display like everything else. */
    public static void textSize(TextView t, float units) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, units * unit(t.getContext()));
    }
}
