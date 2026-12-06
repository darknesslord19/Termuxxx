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

    public static final String[] NAMES = {
        "Mor", "Kırmızı", "Yeşil", "Mavi", "Turuncu", "Deve tüyü", "Dark Black", "Gri"};
    public static final int[] ACCENTS = {
        0xFF8E5CC6, 0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFFFB8C00, 0xFFC19A6B, 0xFF616161, 0xFF9E9E9E};
    private static final float[] SAT = {0.55f, 0.65f, 0.60f, 0.60f, 0.60f, 0.50f, 0f, 0f};
    private static final float[] DARK = {1f, 1f, 1f, 1f, 1f, 1f, 0.35f, 0.8f};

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
        if (sPalette == null) sPalette = build(index(c));
        return sPalette;
    }

    public static synchronized void set(Context c, int index) {
        sIndex = index;
        sPalette = build(index);
        SharedPreferences prefs = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        prefs.edit().putInt("theme", index).apply();
    }

    private static Palette build(int index) {
        int accent = ACCENTS[index];
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        float h = hsv[0];
        float s = SAT[index];
        float d = DARK[index];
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
}
