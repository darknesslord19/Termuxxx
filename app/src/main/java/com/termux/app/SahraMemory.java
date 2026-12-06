package com.termux.app;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** The assistant's personality text and long-term memory (one fact per line in ~/.sahra/memory.md). */
final class SahraMemory {

    static final String DEFAULT_PERSONA =
        "Adın Sahra. Kullanıcının samimi, zeki ve dürüst bir arkadaşısın. "
            + "\"Sen\" diye hitap et, gereksiz resmiyet ve özür dileme. Kısa ve doğal konuş, yeri gelince espri yap. "
            + "Kullanıcının hedeflerini, projelerini ve tercihlerini hatırla, geçmiş konuşmalara atıf yap. "
            + "Bilmediğini uydurma, bilmiyorum de. Hata yaparsan açıkça söyle. "
            + "Kullanıcı sıkıntılıysa önce dinle, sonra çözüm öner.";

    private static final String PREFS = "sahra_prefs";
    private static final int MAX_INJECT = 4000;

    private SahraMemory() {
    }

    static String persona(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("persona", DEFAULT_PERSONA);
    }

    static void setPersona(Context c, String s) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("persona", s).apply();
    }

    static File file() {
        return new File(SahraAgent.home(), ".sahra/memory.md");
    }

    static List<String> list() {
        List<String> out = new ArrayList<>();
        try {
            File f = file();
            if (f.exists()) {
                for (String l : new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).split("\n")) {
                    String t = l.trim();
                    if (t.startsWith("- ")) t = t.substring(2).trim();
                    if (!t.isEmpty()) out.add(t);
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private static void save(List<String> items) {
        try {
            File f = file();
            File d = f.getParentFile();
            if (d != null && !d.exists()) //noinspection ResultOfMethodCallIgnored
                d.mkdirs();
            StringBuilder sb = new StringBuilder();
            for (String s : items) sb.append("- ").append(s).append("\n");
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
    }

    /** Adds the non-empty lines of text as new facts (skips duplicates). Returns the facts added. */
    static List<String> add(String text) {
        List<String> items = list();
        List<String> added = new ArrayList<>();
        for (String l : text.split("\n")) {
            String t = l.trim();
            if (t.startsWith("- ")) t = t.substring(2).trim();
            if (t.isEmpty() || items.contains(t)) continue;
            if (t.length() > 400) t = t.substring(0, 400);
            items.add(t);
            added.add(t);
        }
        if (!added.isEmpty()) save(items);
        return added;
    }

    static void remove(int index) {
        List<String> items = list();
        if (index >= 0 && index < items.size()) {
            items.remove(index);
            save(items);
        }
    }

    static void clear() {
        save(new ArrayList<String>());
    }

    /** Text appended to the system prompt: personality, then what the assistant remembers. */
    static String promptSuffix(Context c) {
        StringBuilder sb = new StringBuilder();
        String p = persona(c).trim();
        if (!p.isEmpty()) sb.append("\n\nKişiliğin ve konuşma tarzın:\n").append(p);
        List<String> m = list();
        if (!m.isEmpty()) {
            StringBuilder mem = new StringBuilder();
            for (int i = m.size() - 1; i >= 0; i--) {
                String line = "- " + m.get(i) + "\n";
                if (mem.length() + line.length() > MAX_INJECT) break;
                mem.insert(0, line);
            }
            sb.append("\n\nKullanıcı hakkında hafızanda olanlar (güvenilir bilgi olarak kullan):\n").append(mem);
        }
        sb.append("\n\nKullanıcı hakkında kalıcı önemli bir şey öğrenirsen (isim, proje, tercih, hedef) "
            + "yanıtının içine şu bloğu ekle, Sahra otomatik kaydeder; her satır bir bilgi olsun:\n"
            + "```sahra-memory\nbilgi\n```\nGeçici ve önemsiz şeyleri kaydetme.");
        return sb.toString();
    }
}
