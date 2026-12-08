package com.termux.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Selectable shell prompt styles. The styles themselves live in assets/sahra/prompt.sh. */
final class SahraPrompt {
    private SahraPrompt() {}

    /** id, name, description, preview markup ({g}text{/} colours). */
    static final String[][] STYLES = {
        {"default", "Şimdiki", "Termux'un kendi görünümü, hiçbir şey değişmez.", "{g}~{/} $ ▌"},
        {"sade", "Sade ok", "Tek satır, temiz. Yeşil yol, mor ok.", "{g}~{/} {p}❯{/} ls\nbin  proje  notlar\n{g}~{/} {p}❯{/} ▌"},
        {"cerceve", "İki satırlı çerçeve", "Komut yazan satır ayrı, uzun yollar sıkışmaz.", "{p}╭─{/} {c}~/proje{/}\n{p}╰─❯{/} git status\n{p}╭─{/} {c}~/proje{/}\n{p}╰─❯{/} ▌"},
        {"sahra", "Sahra imzalı", "Marka rengiyle; ✦ Sahra'nın simgesi.", "{l}✦ sahra{/} {c}~{/} {p}›{/} pkg update\n{l}✦ sahra{/} {c}~{/} {p}›{/} ▌"},
        {"hacker", "Klasik hacker", "Yeşil kullanıcı@cihaz, eski usul.", "{g}sahra@termux{/}{d}:{/}{b}~{/}{d}${/} whoami\nu0_a312\n{g}sahra@termux{/}{d}:{/}{b}~{/}{d}${/} ▌"},
        {"neon", "Neon", "Camgöbeği ve pembe; koyu zeminde canlı.", "{y}sahra{/}{m}⟫{/}{y}~{/} {m}❯❯{/} ls -la\n{y}sahra{/}{m}⟫{/}{y}~{/} {m}❯❯{/} ▌"},
        {"kali", "Kali çerçeve", "Ünlü iki satırlı çerçeve görünümü.", "{b}┌──({/}{r}sahra㉿termux{/}{b})-[{/}{d}~{/}{b}]{/}\n{b}└─{/}{r}${/} nmap -h\n{b}┌──({/}{r}sahra㉿termux{/}{b})-[{/}{d}~{/}{b}]{/}\n{b}└─{/}{r}${/} ▌"},
        {"karsilama", "Karşılama + sade", "Açılışta kısa Sahra başlığı, sonra sade komut satırı.", "{l}✦ Sahra{/} {d}· hazır{/}\n{d}pkg install <paket>{/}\n\n{g}~{/} {p}❯{/} ▌"},
        {"altin", "Altın", "Sıcak altın tonu, lüks his.", "{a}~ ❯{/} ls\nbin  proje  notlar\n{a}~ ❯{/} ▌"},
        {"matrix", "Matrix", "Tamamen yeşil, blok imleç.", "{g}[sahra]~▌{/} pkg list\n{g}[sahra]~▌{/}▌"},
        {"gunbatimi", "Gün batımı", "Turuncudan pembeye geçen yazı.", "{o}sahra ~{/} {m}➤{/} ls\n{o}sahra ~{/} {m}➤{/} ▌"},
        {"kalin", "Kalın çerçeve", "Kalın köşeli çerçeve, git dalı gösterir.", "{p}┏━{/} {c}~/proje{/} {w}⎇ main{/}\n{p}┗━▶{/} make build\n{p}┏━{/} {c}~/proje{/} {w}⎇ main{/}\n{p}┗━▶{/} ▌"},
        {"sure", "Süre göstergeli", "Uzun süren komutun süresini gösterir.", "{c}~/proje{/} {d}took 12s{/}\n{p}❯{/} pkg upgrade\n{c}~/proje{/} {d}took 3s{/}\n{p}❯{/} ▌"},
        {"kose", "Köşeli çizgi", "Köşeli parantezli yol ve uzun ok.", "{d}[{/}{c}~/proje{/}{d}]{/}{p}──▶{/} ls\n{d}[{/}{c}~/proje{/}{d}]{/}{p}──▶{/} ▌"},
    };

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE);
    }

    static String current(Context c) {
        String id = prefs(c).getString("prompt_style", "default");
        for (String[] s : STYLES) if (s[0].equals(id)) return id;
        return "default";
    }

    static String nameOf(String id) {
        for (String[] s : STYLES) if (s[0].equals(id)) return s[1];
        return STYLES[0][1];
    }

    private static File dir() {
        File d = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".sahra");
        d.mkdirs();
        return d;
    }

    private static final String MARK_BEGIN = "# >>> sahra komut satiri >>>";
    private static final String MARK_END = "# <<< sahra komut satiri <<<";

    /** Saves the choice and (re)writes the shell files. Returns null on success, else an error text. */
    static String apply(Context c, String id) {
        try {
            File d = dir();
            try (InputStream in = c.getAssets().open("sahra/prompt.sh"); OutputStream os = new FileOutputStream(new File(d, "prompt.sh"))) {
                byte[] b = new byte[8192];
                int r;
                while ((r = in.read(b)) > 0) os.write(b, 0, r);
            }
            Files.write(new File(d, "prompt.style").toPath(), (id + "\n").getBytes(StandardCharsets.UTF_8));

            File rc = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".bashrc");
            String text = rc.exists() ? new String(Files.readAllBytes(rc.toPath()), StandardCharsets.UTF_8) : "";
            if (!text.contains(MARK_BEGIN)) {
                if (rc.exists()) {
                    File backup = new File(TermuxConstants.TERMUX_HOME_DIR_PATH, ".bashrc.sahra-yedek");
                    if (!backup.exists()) Files.write(backup.toPath(), text.getBytes(StandardCharsets.UTF_8));
                }
                String block = (text.isEmpty() || text.endsWith("\n") ? "" : "\n")
                    + MARK_BEGIN + "\n[ -f \"$HOME/.sahra/prompt.sh\" ] && . \"$HOME/.sahra/prompt.sh\"\n" + MARK_END + "\n";
                Files.write(rc.toPath(), (text + block).getBytes(StandardCharsets.UTF_8));
            }
            prefs(c).edit().putString("prompt_style", id).apply();
            return null;
        } catch (Exception e) {
            return String.valueOf(e.getMessage());
        }
    }

    /** Turns preview markup into coloured text. */
    static CharSequence preview(String markup) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        int color = 0;
        int start = 0;
        int i = 0;
        while (i < markup.length()) {
            if (markup.charAt(i) == '{') {
                int e = markup.indexOf('}', i);
                if (e > 0 && e - i <= 3) {
                    String tag = markup.substring(i + 1, e);
                    if (tag.equals("/")) {
                        if (color != 0) sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        color = 0;
                    } else {
                        color = colorOf(tag);
                        start = sb.length();
                    }
                    i = e + 1;
                    continue;
                }
            }
            sb.append(markup.charAt(i));
            i++;
        }
        return sb;
    }

    private static int colorOf(String t) {
        switch (t) {
            case "g": return Color.rgb(74, 222, 128);
            case "p": return Color.rgb(180, 140, 255);
            case "c": return Color.rgb(94, 234, 212);
            case "w": return Color.rgb(251, 191, 36);
            case "r": return Color.rgb(248, 113, 113);
            case "b": return Color.rgb(96, 165, 250);
            case "d": return Color.rgb(138, 130, 166);
            case "y": return Color.rgb(34, 211, 238);
            case "m": return Color.rgb(244, 114, 182);
            case "a": return Color.rgb(224, 178, 79);
            case "o": return Color.rgb(251, 146, 60);
            case "l": return Color.rgb(196, 160, 255);
            default: return 0;
        }
    }
}
