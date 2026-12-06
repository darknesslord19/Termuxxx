package com.termux.app;

import android.content.Context;
import android.graphics.Color;

import java.util.Properties;

/** Optional terminal background and text colours. 0 = Termux default (black background, white text). */
public final class SahraTermColors {

    /** name, colour */
    public static final Object[][] BG = {
        {"Siyah (varsayılan)", 0}, {"Kömür", 0xFF121417}, {"Koyu gri", 0xFF1E1E1E}, {"Gece mavisi", 0xFF0B1020},
        {"Lacivert", 0xFF0A1A33}, {"Koyu mor", 0xFF140A1E}, {"Koyu yeşil", 0xFF08140E}, {"Koyu turkuaz", 0xFF06191A},
        {"Koyu kahve", 0xFF1A120B}, {"Bordo", 0xFF1F0A12}, {"Solarized", 0xFF002B36}, {"Nord", 0xFF2E3440},
        {"Dracula", 0xFF282A36}, {"Monokai", 0xFF272822}, {"Krem", 0xFFFDF6E3}, {"Beyaz", 0xFFFFFFFF}};

    public static final Object[][] FG = {
        {"Beyaz (varsayılan)", 0}, {"Açık gri", 0xFFD0D0D0}, {"Yeşil", 0xFF33FF66}, {"Amber", 0xFFFFB000},
        {"Turkuaz", 0xFF5CE1E6}, {"Mavi", 0xFF7AA2FF}, {"Pembe", 0xFFFF79C6}, {"Sarı", 0xFFF1FA8C},
        {"Altın", 0xFFD4AF37}, {"Lavanta", 0xFFBD93F9}, {"Kırmızı", 0xFFFF6B6B}, {"Nord", 0xFFD8DEE9},
        {"Solarized", 0xFF839496}, {"Koyu gri", 0xFF333333}, {"Siyah", 0xFF000000}};

    private static final String PREFS = "sahra_prefs";

    private SahraTermColors() {
    }

    public static int bg(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("term_bg", 0);
    }

    public static int fg(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("term_fg", 0);
    }

    public static void set(Context c, int bg, int fg) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("term_bg", bg).putInt("term_fg", fg).apply();
    }

    private static boolean light(int color) {
        return (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) > 150;
    }

    /** The background actually shown (default black). */
    public static int effectiveBg(Context c) {
        int b = bg(c);
        return b == 0 ? Color.BLACK : b;
    }

    /** The text colour actually shown. A light background with no chosen text colour gets black text. */
    public static int effectiveFg(Context c) {
        int f = fg(c);
        if (f != 0) return f;
        return light(effectiveBg(c)) ? Color.BLACK : Color.WHITE;
    }

    private static String hex(int color) {
        return String.format("#%06x", color & 0xFFFFFF);
    }

    /** Adds the chosen colours to the colour properties Termux applies to the terminal. */
    public static void override(Context c, Properties props) {
        if (bg(c) == 0 && fg(c) == 0) return;
        props.setProperty("background", hex(effectiveBg(c)));
        props.setProperty("foreground", hex(effectiveFg(c)));
        props.setProperty("cursor", hex(effectiveFg(c)));
    }
}
