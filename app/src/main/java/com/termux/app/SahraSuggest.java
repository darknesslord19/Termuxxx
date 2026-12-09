package com.termux.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Suggestions for the Termux command box: history, commands in PATH, files and the guide. */
final class SahraSuggest {

    static final class Item {
        final String label;
        final String text;

        Item(String label, String text) {
            this.label = label;
            this.text = text;
        }
    }

    private static final String PREFS = "sahra_prefs";
    private static final int MAX_HISTORY = 200;
    private static List<String> sBins;

    private SahraSuggest() {
    }

    static void invalidate() {
        sBins = null;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static List<String> history(Context c) {
        String raw = prefs(c).getString("cmd_history", "");
        List<String> out = new ArrayList<>();
        for (String s : raw.split("\n")) if (!s.trim().isEmpty()) out.add(s);
        return out;
    }

    static void remember(Context c, String cmd) {
        String t = cmd.trim();
        if (t.isEmpty() || t.contains("\n")) return;
        List<String> h = history(c);
        h.remove(t);
        h.add(t);
        while (h.size() > MAX_HISTORY) h.remove(0);
        prefs(c).edit().putString("cmd_history", android.text.TextUtils.join("\n", h)).apply();
    }

    private static synchronized List<String> bins() {
        if (sBins == null) {
            File[] f = new File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH).listFiles();
            List<String> l = new ArrayList<>();
            if (f != null) for (File x : f) l.add(x.getName());
            Collections.sort(l, (a, b) -> a.length() != b.length() ? a.length() - b.length() : a.compareTo(b));
            sBins = l;
        }
        return sBins;
    }

    static List<Item> suggest(Context c, String text, File cwd) {
        Map<String, Item> out = new LinkedHashMap<>();
        if (text == null || text.trim().isEmpty()) return new ArrayList<>(out.values());
        String lower = text.toLowerCase(Locale.ROOT);

        // 1. history, most recent first
        List<String> h = history(c);
        int n = 0;
        for (int i = h.size() - 1; i >= 0 && n < 3; i--) {
            String s = h.get(i);
            if (!s.equals(text) && s.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.put(s, new Item(s, s));
                n++;
            }
        }

        // 2. the word being typed: command names (first word) or file names (later words)
        int sp = text.lastIndexOf(' ');
        String head = sp < 0 ? "" : text.substring(0, sp + 1);
        String tok = sp < 0 ? text : text.substring(sp + 1);
        n = 0;
        if (head.isEmpty()) {
            for (String b : bins()) {
                if (b.startsWith(tok) && !b.equals(tok) && n < 5) {
                    out.put(head + b + " ", new Item(b, head + b + " "));
                    n++;
                }
            }
        } else {
            String home = TermuxConstants.TERMUX_HOME_DIR_PATH;
            String dirPart = tok.contains("/") ? tok.substring(0, tok.lastIndexOf('/') + 1) : "";
            String prefix = tok.substring(dirPart.length());
            File dir;
            if (dirPart.startsWith("~/")) dir = new File(home, dirPart.substring(2));
            else if (dirPart.startsWith("/")) dir = new File(dirPart);
            else dir = new File(cwd != null ? cwd : new File(home), dirPart);
            String[] names = dir.list();
            if (names != null) {
                Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
                for (String name : names) {
                    if (n >= 6) break;
                    if (name.startsWith(".") && !prefix.startsWith(".")) continue;
                    if (!name.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT))) continue;
                    boolean isDir = new File(dir, name).isDirectory();
                    String t = head + dirPart + name + (isDir ? "/" : " ");
                    out.put(t, new Item(name + (isDir ? "/" : ""), t));
                    n++;
                }
            }
        }

        // 3. the guide
        n = 0;
        for (String[] g : SahraGuide.ITEMS) {
            if (n >= 4) break;
            if (g[2].contains("→")) continue;
            String cmd = g[2];
            String cl = cmd.toLowerCase(Locale.ROOT);
            if (cl.equals(lower)) continue;
            if (cl.startsWith(lower) || (lower.length() >= 3 && cl.contains(lower))) {
                out.put(cmd, new Item(cmd, cmd));
                n++;
            }
        }
        return new ArrayList<>(out.values());
    }
}
