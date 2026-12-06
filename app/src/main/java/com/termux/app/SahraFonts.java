package com.termux.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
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

    public static String titleStyle(Context c) {
        return prefs(c).getString("title_style", TITLE_ORBITRON);
    }

    public static void setTitleStyle(Context c, String id) {
        prefs(c).edit().putString("title_style", id).apply();
    }

    private static final Map<String, Typeface> TITLE_CACHE = new HashMap<>();

    /** The header title typeface: Orbitron (bold) or Montserrat (semi-bold). */
    public static synchronized Typeface title(Context c, String id) {
        Typeface t = TITLE_CACHE.get(id);
        if (t != null) return t;
        boolean orb = id.equals(TITLE_ORBITRON);
        String path = "fonts/title_" + (orb ? "orbitron" : "montserrat") + ".ttf";
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                t = new Typeface.Builder(c.getAssets(), path)
                    .setFontVariationSettings(orb ? "'wght' 700" : "'wght' 600").build();
            }
            if (t == null) t = Typeface.createFromAsset(c.getAssets(), path);
            TITLE_CACHE.put(id, t);
            return t;
        } catch (Exception e) {
            return Typeface.DEFAULT_BOLD;
        }
    }

    // ---------------------------------------------------------------- terminal padding

    public static int terminalPadding(Context c) {
        return prefs(c).getInt("term_pad", 12);
    }

    public static void setTerminalPadding(Context c, int dp) {
        prefs(c).edit().putInt("term_pad", Math.max(0, Math.min(32, dp))).apply();
    }
}
