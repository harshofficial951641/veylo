// Modified for Veylo by Harsh, 2026. Based on Hume Launcher (Apache-2.0).
package com.harsh.veylo;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * tvOS Settings artwork and theme: the Apple TV box shown beside every Settings list, the
 * Apple mark as a vector path, the thin list chevron, and the automatic light/dark appearance.
 * Personal-device adaptation; Apple marks belong to Apple Inc.
 */
final class AppleArt {
    private AppleArt() { }

    static final String K_MODE = "appearance_mode";  // auto | light | dark
    static final String[] MODE_KEYS = {"auto", "light", "dark"};
    static final String[] MODE_NAMES = {"Automatic", "Light", "Dark"};

    static String mode(Context c) {
        return c.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString(K_MODE, "auto");
    }

    static void setMode(Context c, String m) {
        c.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString(K_MODE, m).apply();
    }

    static String modeName(Context c) {
        int i = java.util.Arrays.asList(MODE_KEYS).indexOf(mode(c));
        return MODE_NAMES[Math.max(0, i)];
    }

    /** Automatic follows the day: light from 7:00 to 18:59, dark otherwise (tvOS Automatic). */
    static boolean light(Context c) {
        String m = mode(c);
        if (m.equals("light")) return true;
        if (m.equals("dark")) return false;
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return h >= 7 && h < 19;
    }

    /** Colors for one appearance. */
    static final class Palette {
        final boolean light;
        final int title, label, value, chevron, rowFill, section, focusFill, focusLabel, focusValue;

        Palette(boolean light) {
            this.light = light;
            title = light ? 0xFF58585D : 0xE6EBEBF0;
            label = light ? 0xFF1D1D1F : 0xFFF2F2F7;
            value = light ? 0xFF475666 : 0xCDEBFAFF;
            chevron = light ? 0xFF98989D : 0x8CEBEBF5;
            rowFill = light ? 0x70FFFFFF : 0x1CFFFFFF;
            section = light ? 0xFF465767 : 0xC2E4F7FF;
            focusFill = 0xFFFFFFFF;
            focusLabel = 0xFF1D1D1F;
            focusValue = 0xFF6E6E73;
        }
    }

    /** The full-screen Settings backdrop: soft neutral gradient with faint colour, like tvOS. */
    static Bitmap backdrop(int w, int h, boolean light) {
        int sw = Math.max(2, w / 4), sh = Math.max(2, h / 4);
        Bitmap b = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        if (light) {
            p.setShader(new LinearGradient(0, 0, sw, sh, 0xFFF2FAFF, 0xFFCBDFEB, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, sw, sh, p);
            glow(c, p, sw * 0.88f, sh * 0.12f, sw * 0.55f, 0x40C9D6EA);
            glow(c, p, sw * 0.18f, sh * 0.92f, sw * 0.6f, 0x38E6D5CC);
            glow(c, p, sw * 0.62f, sh * 0.55f, sw * 0.45f, 0x26FFFFFF);
        } else {
            p.setShader(new LinearGradient(0, 0, sw, sh, 0xFF102D41, 0xFF04111F, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, sw, sh, p);
            glow(c, p, sw * 0.15f, sh * 0.08f, sw * 0.6f, 0x1CFFFFFF);
            glow(c, p, sw * 0.85f, sh * 0.95f, sw * 0.5f, 0x12708090);
        }
        Bitmap out = Bitmap.createScaledBitmap(b, w, h, true);
        if (out != b) b.recycle();
        return out;
    }

    private static void glow(Canvas c, Paint p, float x, float y, float r, int color) {
        p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    // ------------------------------------------------------------------ artwork

    static Bitmap device(int size, boolean light) {
        int pad = Math.round(size * 0.08f);
        Bitmap b = Bitmap.createBitmap(size + pad * 2, size + pad * 2, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        RectF box = new RectF(pad, pad, pad + size, pad + size);
        float r = size * 0.225f;
        // Contact shadow.
        p.setShadowLayer(size * 0.045f, 0, size * 0.025f, light ? 0x40000000 : 0x80000000);
        p.setColor(light ? 0xFFA9A8AD : 0xFFAEACB1);
        c.drawRoundRect(box, r, r, p);
        p.clearShadowLayer();
        // Brushed-aluminium top: lighter at the top-left, a faint diagonal sheen.
        p.setShader(new LinearGradient(box.left, box.top, box.right, box.bottom,
                light ? new int[]{0xFFC2C1C6, 0xFFAEADB2, 0xFF9C9BA0} : new int[]{0xFFC4C2C7, 0xFFB2B0B5, 0xFF9E9CA1},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, r, r, p);
        p.setShader(new LinearGradient(box.left, box.top, box.left + size * 0.6f, box.top + size * 0.6f,
                0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(box, r, r, p);
        // Thin bevel.
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, size * 0.004f));
        p.setColor(0x33FFFFFF);
        RectF inner = new RectF(box);
        inner.inset(p.getStrokeWidth(), p.getStrokeWidth());
        c.drawRoundRect(inner, r, r, p);
        p.setStyle(Paint.Style.FILL);
        // Veylo glint-O symbol, slightly glossy black, where Apple TV carries its logo.
        p.setColor(0xFF000000);
        float s = size * 0.27f;
        float[] w = new float[1];
        Path probe = Brand.fit(Brand.SYMBOL, 0, 0, s, w);
        Path mark = Brand.fit(Brand.SYMBOL, box.centerX() - w[0] / 2f, box.centerY() - s / 2f, s, null);
        p.setShader(new LinearGradient(0, box.centerY() - s / 2f, 0, box.centerY() + s / 2f,
                0xFF2A2A2D, 0xFF0E0E10, Shader.TileMode.CLAMP));
        c.drawPath(mark, p);
        return b;
    }

    /** A thin tvOS chevron (›) of the given height. */
    static Bitmap chevron(int h, int color) {
        int w = Math.max(2, Math.round(h * 0.6f));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float sw = Math.max(1.5f, h * 0.12f);
        p.setStrokeWidth(sw);
        p.setColor(color);
        Path path = new Path();
        path.moveTo(sw, sw);
        path.lineTo(w - sw, h / 2f);
        path.lineTo(sw, h - sw);
        c.drawPath(path, p);
        return b;
    }

    /** Wi-Fi strength glyph (0-3 lit arcs) for idle and focused rows. */
    static Bitmap[] wifi(Context c, int level, Palette pal) {
        return new Bitmap[]{wifiGlyph(Ui.px(c, 12), level, pal.label, pal.light ? 0x33000000 : 0x40FFFFFF),
                wifiGlyph(Ui.px(c, 12), level, pal.focusLabel, 0x33000000)};
    }

    static Bitmap wifiGlyph(int h, int level, int on, int off) {
        int w = Math.round(h * 1.3f);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float cx = w / 2f, cy = h * 0.95f;
        p.setColor(level >= 0 ? on : off);
        cv.drawCircle(cx, cy - h * 0.07f, h * 0.1f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(h * 0.13f);
        for (int i = 1; i <= 3; i++) {
            float r = h * 0.28f * i;
            p.setColor(level >= i ? on : off);
            cv.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), 225, 90, false, p);
        }
        return b;
    }

    /** Padlock glyph for secured networks. */
    static Bitmap[] lock(Context c, Palette pal) {
        return new Bitmap[]{lockGlyph(Ui.px(c, 11), pal.value), lockGlyph(Ui.px(c, 11), pal.focusValue)};
    }

    static Bitmap lockGlyph(int h, int color) {
        int w = Math.round(h * 0.8f);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        cv.drawRoundRect(new RectF(0, h * 0.45f, w, h), h * 0.1f, h * 0.1f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(h * 0.12f);
        float m = w * 0.22f;
        cv.drawArc(new RectF(m, h * 0.06f, w - m, h * 0.75f), 180, 180, false, p);
        cv.drawLine(m, h * 0.42f, m, h * 0.5f, p);
        cv.drawLine(w - m, h * 0.42f, w - m, h * 0.5f, p);
        return b;
    }

    /** A tvOS checkmark (✓) of the given height. */
    static Bitmap check(int h, int color) {
        int w = Math.round(h * 1.15f);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float sw = Math.max(2f, h * 0.14f);
        p.setStrokeWidth(sw);
        p.setColor(color);
        Path path = new Path();
        path.moveTo(sw, h * 0.55f);
        path.lineTo(w * 0.38f, h - sw);
        path.lineTo(w - sw, sw);
        c.drawPath(path, p);
        return b;
    }

    // ------------------------------------------------------------------ SVG path data

    /** Minimal SVG path-data parser (M L H V C S Q T Z, absolute and relative). */
    static Path parse(String d) {
        Path path = new Path();
        int[] pos = {0};
        float cx = 0, cy = 0, sx = 0, sy = 0, lcx = 0, lcy = 0;
        char cmd = 'M', prev = ' ';
        int n = d.length();
        while (true) {
            skip(d, pos);
            if (pos[0] >= n) break;
            char ch = d.charAt(pos[0]);
            if (Character.isLetter(ch)) {
                cmd = ch;
                pos[0]++;
            } else if (cmd == 'M') {
                cmd = 'L';
            } else if (cmd == 'm') {
                cmd = 'l';
            }
            boolean rel = Character.isLowerCase(cmd);
            float ox = rel ? cx : 0, oy = rel ? cy : 0;
            switch (Character.toUpperCase(cmd)) {
                case 'M':
                    cx = ox + num(d, pos); cy = oy + num(d, pos);
                    path.moveTo(cx, cy);
                    sx = cx; sy = cy;
                    break;
                case 'L':
                    cx = ox + num(d, pos); cy = oy + num(d, pos);
                    path.lineTo(cx, cy);
                    break;
                case 'H':
                    cx = ox + num(d, pos);
                    path.lineTo(cx, cy);
                    break;
                case 'V':
                    cy = oy + num(d, pos);
                    path.lineTo(cx, cy);
                    break;
                case 'C': {
                    float x1 = ox + num(d, pos), y1 = oy + num(d, pos);
                    float x2 = ox + num(d, pos), y2 = oy + num(d, pos);
                    cx = ox + num(d, pos); cy = oy + num(d, pos);
                    path.cubicTo(x1, y1, x2, y2, cx, cy);
                    lcx = x2; lcy = y2;
                    break;
                }
                case 'S': {
                    char pu = Character.toUpperCase(prev);
                    float x1 = (pu == 'C' || pu == 'S') ? 2 * cx - lcx : cx;
                    float y1 = (pu == 'C' || pu == 'S') ? 2 * cy - lcy : cy;
                    float x2 = ox + num(d, pos), y2 = oy + num(d, pos);
                    cx = ox + num(d, pos); cy = oy + num(d, pos);
                    path.cubicTo(x1, y1, x2, y2, cx, cy);
                    lcx = x2; lcy = y2;
                    break;
                }
                case 'Q': {
                    float x1 = ox + num(d, pos), y1 = oy + num(d, pos);
                    cx = ox + num(d, pos); cy = oy + num(d, pos);
                    path.quadTo(x1, y1, cx, cy);
                    lcx = x1; lcy = y1;
                    break;
                }
                case 'T': {
                    char pu = Character.toUpperCase(prev);
                    float x1 = (pu == 'Q' || pu == 'T') ? 2 * cx - lcx : cx;
                    float y1 = (pu == 'Q' || pu == 'T') ? 2 * cy - lcy : cy;
                    cx = ox + num(d, pos); cy = oy + num(d, pos);
                    path.quadTo(x1, y1, cx, cy);
                    lcx = x1; lcy = y1;
                    break;
                }
                case 'Z':
                    path.close();
                    cx = sx; cy = sy;
                    break;
                default:
                    return path;  // unsupported command: stop rather than loop
            }
            prev = cmd;
        }
        return path;
    }

    private static void skip(String d, int[] pos) {
        while (pos[0] < d.length()) {
            char ch = d.charAt(pos[0]);
            if (ch == ' ' || ch == ',' || ch == '\n' || ch == '\t' || ch == '\r') pos[0]++;
            else break;
        }
    }

    private static float num(String d, int[] pos) {
        skip(d, pos);
        int start = pos[0], i = start, n = d.length();
        if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
        boolean dot = false, exp = false;
        while (i < n) {
            char ch = d.charAt(i);
            if (Character.isDigit(ch)) { i++; continue; }
            if (ch == '.' && !dot && !exp) { dot = true; i++; continue; }
            if ((ch == 'e' || ch == 'E') && !exp) {
                exp = true; i++;
                if (i < n && (d.charAt(i) == '-' || d.charAt(i) == '+')) i++;
                continue;
            }
            break;
        }
        pos[0] = i;
        if (i == start) throw new IllegalArgumentException("Bad path data at " + start);
        return Float.parseFloat(d.substring(start, i));
    }
}
