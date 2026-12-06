package com.termux.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.widget.TextView;
import android.os.Build;

import java.util.HashMap;
import java.util.Map;

/** The 20 bundled monospace fonts and which one each area (terminal, chat, files) uses. */
public final class SahraFonts {

    public static final String[][] LIST = {
        {"jetbrains_mono", "JetBrains Mono", "Kod için tasarlanmış, çok net", "v"},
        {"fira_code", "Fira Code", "Popüler, güçlü rakam ayrımı", "v"},
        {"source_code_pro", "Source Code Pro", "Adobe, sakin ve dengeli", "v"},
        {"ibm_plex_mono", "IBM Plex Mono", "Kurumsal, ciddi görünüm", ""},
        {"roboto_mono", "Roboto Mono", "Android'e uyumlu, temiz", "v"},
        {"ubuntu_mono", "Ubuntu Mono", "Dar, çok satır sığar", ""},
        {"inconsolata", "Inconsolata", "İnce ve zarif", "v"},
        {"space_mono", "Space Mono", "Karakterli, geometrik", ""},
        {"red_hat_mono", "Red Hat Mono", "Yumuşak hatlar", "v"},
        {"dm_mono", "DM Mono", "Modern, hafif", ""},
        {"overpass_mono", "Overpass Mono", "Geniş, çok okunaklı", "v"},
        {"noto_sans_mono", "Noto Sans Mono", "Tüm Türkçe harfler tam", "v"},
        {"anonymous_pro", "Anonymous Pro", "Klasik terminal havası", ""},
        {"cousine", "Cousine", "Courier'e modern alternatif", ""},
        {"victor_mono", "Victor Mono", "Dar, eğik harfli", "v"},
        {"martian_mono", "Martian Mono", "Geniş, güçlü duruş", "v"},
        {"geist_mono", "Geist Mono", "Vercel, minimal", "v"},
        {"azeret_mono", "Azeret Mono", "Net, orta kalınlık", "v"},
        {"spline_sans_mono", "Spline Sans Mono", "Yuvarlak, rahat", "v"},
        {"pt_mono", "PT Mono", "Sade, kalın çizgili", ""}};

    public static final String AREA_TERM = "term";
    public static final String AREA_CHAT = "chat";
    public static final String AREA_FILES = "files";

    private static final String PREFS = "sahra_prefs";
    private static final Map<String, Typeface> CACHE = new HashMap<>();

    private SahraFonts() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Selected font id for an area. "system" means the old behaviour (monospace / ~/.termux/font.ttf). */
    public static String selected(Context c, String area) {
        String def = area.equals(AREA_TERM) ? "jetbrains_mono" : "system";
        return prefs(c).getString("font_" + area, def);
    }

    public static void select(Context c, String area, String id) {
        prefs(c).edit().putString("font_" + area, id).apply();
    }

    public static String nameOf(String id) {
        for (String[] f : LIST) if (f[0].equals(id)) return f[1];
        return "Sistem";
    }

    /** The typeface for a bundled font id, or null for "system" or when it cannot be loaded. */
    public static synchronized Typeface load(Context c, String id) {
        if (id == null) return null;
        Typeface cached = CACHE.get(id);
        if (cached != null) return cached;
        for (String[] f : LIST) {
            if (!f[0].equals(id)) continue;
            try {
                Typeface t = null;
                String path = "fonts/" + id + ".ttf";
                if (f[3].equals("v") && Build.VERSION.SDK_INT >= 26) {
                    t = new Typeface.Builder(c.getAssets(), path).setFontVariationSettings("'wght' 400").build();
                }
                if (t == null) t = Typeface.createFromAsset(c.getAssets(), path);
                CACHE.put(id, t);
                return t;
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    /** Typeface for an area, or the given fallback when the area uses the system font. */
    public static Typeface forArea(Context c, String area, Typeface fallback) {
        Typeface t = load(c, selected(c, area));
        return t != null ? t : fallback;
    }

    // ---------------------------------------------------------------- header title

    public static final String TITLE_ORBITRON = "orbitron";
    public static final String TITLE_MONTSERRAT = "montserrat";

    /** id, name, variable ("v") or static (""), weight, size in sp, letter spacing, caps ("c"), glow ("g") */
    public static final String[][] TITLES = {
        {"orbitron", "Orbitron", "v", "700", "24", "0.10", "", "g"},
        {"montserrat", "Montserrat", "v", "600", "22", "0.30", "c", ""},
        {"sora", "Sora", "v", "700", "27", "0.02", "", ""},
        {"outfit", "Outfit", "v", "600", "28", "0.04", "", ""},
        {"space_grotesk", "Space Grotesk", "v", "700", "28", "-0.01", "", ""},
        {"unbounded", "Unbounded", "v", "600", "21", "0.01", "", ""},
        {"cinzel", "Cinzel", "v", "600", "24", "0.16", "", ""},
        {"playfair", "Playfair Display", "v", "700", "29", "0.01", "", ""},
        {"cormorant", "Cormorant Garamond", "v", "700", "33", "0.02", "", ""},
        {"syne", "Syne", "v", "800", "28", "0.01", "", ""},
        {"bricolage", "Bricolage Grotesque", "v", "700", "28", "0.0", "", ""},
        {"manrope", "Manrope", "v", "800", "27", "0.02", "", ""},
        {"raleway", "Raleway", "v", "700", "27", "0.04", "", ""},
        {"lexend", "Lexend", "v", "600", "26", "0.02", "", ""},
        {"exo2", "Exo 2", "v", "700", "26", "0.05", "", "g"},
        {"urbanist", "Urbanist", "v", "700", "29", "0.02", "", ""},
        {"oxanium", "Oxanium", "v", "700", "26", "0.06", "", "g"},
        {"rajdhani", "Rajdhani", "", "700", "30", "0.06", "", ""},
        {"chakra_petch", "Chakra Petch", "", "700", "25", "0.06", "", "g"},
        {"audiowide", "Audiowide", "", "400", "23", "0.05", "", "g"},
        {"russo_one", "Russo One", "", "400", "25", "0.04", "", ""},
        {"dm_serif", "DM Serif Display", "", "400", "28", "0.01", "", ""}};

    public static String titleStyle(Context c) {
        return prefs(c).getString("title_style", TITLE_ORBITRON);
    }

    public static void setTitleStyle(Context c, String id) {
        prefs(c).edit().putString("title_style", id).apply();
    }

    public static String[] titleInfo(String id) {
        for (String[] t : TITLES) if (t[0].equals(id)) return t;
        return TITLES[0];
    }

    private static final Map<String, Typeface> TITLE_CACHE = new HashMap<>();

    /** The header title typeface for a title font id. */
    public static synchronized Typeface title(Context c, String id) {
        Typeface t = TITLE_CACHE.get(id);
        if (t != null) return t;
        String[] info = titleInfo(id);
        String path = "fonts/title_" + info[0] + ".ttf";
        try {
            if (info[2].equals("v") && Build.VERSION.SDK_INT >= 26) {
                t = new Typeface.Builder(c.getAssets(), path)
                    .setFontVariationSettings("'wght' " + info[3]).build();
            }
            if (t == null) t = Typeface.createFromAsset(c.getAssets(), path);
            TITLE_CACHE.put(id, t);
            return t;
        } catch (Exception e) {
            return Typeface.DEFAULT_BOLD;
        }
    }

    /** Styles a text view like the header title: font, size, spacing, capitals and an optional glow. */
    public static void styleTitle(Context c, TextView v, String id, int glowColor, float density, float scale) {
        String[] info = titleInfo(id);
        v.setTypeface(title(c, id));
        v.setTextSize(Float.parseFloat(info[4]) * scale);
        v.setAllCaps(info[6].equals("c"));
        v.setLetterSpacing(Float.parseFloat(info[5]));
        v.setTextColor(info[7].equals("g") ? 0xFFFFFFFF : 0xFFF3EEFA);
        if (info[7].equals("g")) v.setShadowLayer(9 * density, 0, 0, glowColor);
        else v.setShadowLayer(0, 0, 0, 0);
    }

    // ---------------------------------------------------------------- terminal padding

    public static int terminalPadding(Context c) {
        return prefs(c).getInt("term_pad", 12);
    }

    public static void setTerminalPadding(Context c, int dp) {
        prefs(c).edit().putInt("term_pad", Math.max(0, Math.min(32, dp))).apply();
    }
}
