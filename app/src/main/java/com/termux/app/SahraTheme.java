package com.termux.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;

import com.termux.shared.termux.extrakeys.ExtraKeysView;

/** The Sahra colour themes. All colours are derived from one accent colour. */
public final class SahraTheme {

    // name, accent, saturation, darkness. The first eight are the original defaults.
    private static final Object[][] T = {
        {"Mor", 0xFF8E5CC6, 0.55f, 1f},
        {"Kırmızı", 0xFFE53935, 0.65f, 1f},
        {"Yeşil", 0xFF43A047, 0.60f, 1f},
        {"Mavi", 0xFF1E88E5, 0.60f, 1f},
        {"Turuncu", 0xFFFB8C00, 0.60f, 1f},
        {"Deve tüyü", 0xFFC19A6B, 0.50f, 1f},
        {"Dark Black", 0xFF616161, 0f, 0.35f},
        {"Gri", 0xFF9E9E9E, 0f, 0.8f},
        {"Altın", 0xFFD4AF37, 0.72f, 0.95f},
        {"Gümüş", 0xFFB8C0CC, 0.10f, 0.9f},
        {"Monet (sistem)", 0xFF6750A4, 0.45f, 1f},
        {"Gece", 0xFF5C6BC0, 0.35f, 0.45f},
        {"Okyanus", 0xFF00ACC1, 0.65f, 0.9f},
        {"Zümrüt", 0xFF00C853, 0.70f, 0.85f},
        {"Gül", 0xFFEC407A, 0.60f, 1f},
        {"Lavanta", 0xFF9575CD, 0.38f, 1f},
        {"Gün batımı", 0xFFFF7043, 0.65f, 1f},
        {"Bakır", 0xFFB87333, 0.60f, 0.95f},
        {"Bordo", 0xFF8E1B3A, 0.72f, 0.9f},
        {"Orman", 0xFF2E7D32, 0.60f, 0.8f},
        {"Buz", 0xFF4FC3F7, 0.32f, 1f},
        {"Nane", 0xFF26A69A, 0.50f, 0.95f},
        {"Mürekkep", 0xFF283593, 0.70f, 0.8f},
        {"Kehribar", 0xFFFFB300, 0.70f, 0.95f},
        {"Şeftali", 0xFFFF8A65, 0.42f, 1f},
        {"Toprak", 0xFF8D6E63, 0.38f, 0.85f},
        {"Siber", 0xFF76FF03, 0.80f, 0.7f},
        {"Kuzey ışığı", 0xFF1DE9B6, 0.60f, 0.8f},
        // Added from colour palettes. Always append at the end so saved theme indexes stay valid.
        {"Zeytin altını", 0xFFA4955B, 0.50f, 0.95f},
        {"Pudra pembe", 0xFFF3A8B5, 0.40f, 1f},
        {"Kiremit", 0xFFE97451, 0.62f, 1f},
        {"Yağ yeşili", 0xFFB5C267, 0.65f, 0.85f},
        {"Şarap", 0xFFC8325F, 0.75f, 0.9f},
        {"Kızıl turuncu", 0xFFD9630A, 0.75f, 0.95f},
        {"Vista Blue", 0xFF84ABD6, 0.45f, 1f},
        {"Mindaro", 0xFFFEFFB9, 0.40f, 0.9f},
        {"Cocoa Dust", 0xFF9C7F88, 0.22f, 0.9f},
        {"Oat Silk", 0xFFF3E7D9, 0.18f, 0.95f},
        {"Lavender Blush", 0xFFFFE8EE, 0.30f, 1f},
        {"Blush", 0xFFD37E91, 0.45f, 1f},
        {"Dun", 0xFFD8C7B5, 0.22f, 0.95f},
        {"Walnut Brown", 0xFFA39B91, 0.12f, 0.9f},
        {"Moss", 0xFF8FA05E, 0.55f, 0.85f},
        {"Eggshell", 0xFFF0EADC, 0.20f, 0.95f},
        {"Vanilla", 0xFFF7E8B1, 0.40f, 0.95f},
        {"Rose Taupe", 0xFF937181, 0.30f, 0.95f},
        {"Kömür", 0xFF6B7C88, 0.16f, 0.5f}};
    private static final int MONET = 10;

    public static final String[] NAMES = new String[T.length];
    public static final int[] ACCENTS = new int[T.length];

    static {
        for (int i = 0; i < T.length; i++) {
            NAMES[i] = (String) T[i][0];
            ACCENTS[i] = (Integer) T[i][1];
        }
    }

    public static final int TEXT = 0xFFF3EEFA;
    public static final int MUTED = 0xFFB8AEC8;

    public static final class Palette {
        public int top, mid, bottom, surface, border, status, accL, accR, accStroke;
    }

    private static final String PREFS = "sahra_prefs";
    private static Palette sPalette;
    private static int sIndex = -1;

    private SahraTheme() {
    }

    public static synchronized int index(Context c) {
        if (sIndex < 0) {
            sIndex = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("theme", 0);
            if (sIndex < 0 || sIndex >= NAMES.length) sIndex = 0;
        }
        return sIndex;
    }

    public static synchronized Palette get(Context c) {
        if (sPalette == null) sPalette = build(c, index(c));
        return sPalette;
    }

    public static synchronized void set(Context c, int index) {
        sIndex = index;
        sPalette = build(c, index);
        SharedPreferences prefs = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putInt("theme", index).apply();
    }

    /** The accent for a theme. "Monet" follows the phone's wallpaper colours on Android 12+. */
    public static int accentOf(Context c, int index) {
        if (index == MONET && android.os.Build.VERSION.SDK_INT >= 31) {
            try {
                return c.getColor(android.R.color.system_accent1_500);
            } catch (Exception ignored) {
            }
        }
        return ACCENTS[index];
    }

    private static Palette build(Context c, int index) {
        int accent = accentOf(c, index);
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        float h = hsv[0];
        float s = (Float) T[index][2];
        float d = (Float) T[index][3];
        Palette p = new Palette();
        p.top = Color.HSVToColor(new float[]{h, s, 0.24f * d});
        p.mid = Color.HSVToColor(new float[]{h, s, 0.08f * d});
        p.bottom = Color.HSVToColor(new float[]{h, s, 0.20f * d});
        p.surface = Color.HSVToColor(new float[]{h, s * 0.8f, 0.22f * d + 0.04f});
        p.border = Color.HSVToColor(new float[]{h, s * 0.7f, 0.42f * Math.max(d, 0.6f)});
        p.status = Color.HSVToColor(new float[]{h, s * 0.5f, 0.62f * Math.max(d, 0.5f)});
        p.accL = accent;
        p.accR = Color.HSVToColor(new float[]{h, hsv[1], hsv[2] * 0.72f});
        p.accStroke = blend(accent, Color.WHITE, 0.55f);
        return p;
    }

    // ---------------------------------------------------------------- drawables

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable shape(Context c, int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        if (stroke != 0) g.setStroke(dp(c, 1f), stroke);
        return g;
    }

    public static GradientDrawable accent(Context c, float radiusDp) {
        Palette p = get(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{p.accL, p.accR});
        g.setCornerRadius(dp(c, radiusDp));
        g.setStroke(dp(c, 1f), p.accStroke);
        return g;
    }

    public static GradientDrawable background(Context c) {
        Palette p = get(c);
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{p.top, p.mid, p.bottom});
    }

    /** Background for a row in the sessions drawer: highlighted when it is the current session. */
    public static StateListDrawable sessionBackground(Context c) {
        Palette p = get(c);
        int h = dp(c, 12);
        int v = dp(c, 4);
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_activated},
            new InsetDrawable(shape(c, blend(p.surface, p.accL, 0.35f), p.accStroke, 12), h, v, h, v));
        sl.addState(new int[]{},
            new InsetDrawable(shape(c, withAlpha(p.surface, 170), p.border, 12), h, v, h, v));
        return sl;
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    public static int blend(int a, int b, float t) {
        return Color.rgb(
            Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
            Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
            Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    /** Colours the Termux extra keys with the current theme. The caller reloads the view afterwards. */
    public static void styleExtraKeys(Context c, ExtraKeysView view) {
        Palette p = get(c);
        view.setButtonColors(TEXT, Color.WHITE, p.surface, p.accL);
    }

    /** Colors a plain screen (settings, help) from the chosen theme: gradient background, status bar, bar. */
    public static void styleScreen(android.app.Activity a) {
        Palette p = get(a);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{p.top, p.mid, p.bottom});
        a.getWindow().setBackgroundDrawable(bg);
        a.getWindow().setStatusBarColor(p.status);
        a.getWindow().setNavigationBarColor(p.bottom);
        android.view.View tb = a.findViewById(com.termux.shared.R.id.toolbar);
        if (tb != null) tb.setBackgroundColor(p.top);
        android.view.View tc = a.findViewById(com.termux.shared.R.id.toolbar_container);
        if (tc != null) tc.setBackgroundColor(p.top);
    }
}
