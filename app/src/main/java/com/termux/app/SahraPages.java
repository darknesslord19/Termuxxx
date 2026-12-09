package com.termux.app;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.termux.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Full-screen pages (Bağlantılar, Ayarlar) drawn into the overlay of the main screen. */
public class SahraPages {

    private static final int SEG_API = 0;
    private static final int SEG_CLI = 1;
    private static final int SEG_MCP = 2;

    private final TermuxActivity mActivity;
    private final SahraUi mUi;
    private final FrameLayout mOverlay;

    private String mPage; // "connections", "settings" or null
    private int mSeg = SEG_API;
    private String mExpanded = "";
    private LinearLayout mContent;
    private String mMcpKind = "http";

    SahraPages(TermuxActivity activity, SahraUi ui) {
        mActivity = activity;
        mUi = ui;
        mOverlay = (FrameLayout) activity.findViewById(R.id.sahra_overlay);
    }

    boolean isOpen() {
        return mPage != null;
    }

    void close() {
        mPage = null;
        mOverlay.removeAllViews();
        mOverlay.setVisibility(View.GONE);
        mUi.onConnectionsChanged();
    }

    void refresh() {
        if (mPage == null) return;
        if (mPage.equals("connections")) showConnections();
        else if (mPage.equals("projects")) showProjects();
        else if (mPage.equals("fonts")) showFonts();
        else if (mPage.equals("guide")) showGuide();
        else if (mPage.equals("memory")) showMemory();
        else showSettings();
    }

    // ---------------------------------------------------------------- pages

    void showConnections() {
        mPage = "connections";
        LinearLayout list = begin("Bağlantılar");
        // segmented control
        LinearLayout seg = row();
        String[] names = {"API", "CLI", "MCP"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = text(names[i], 14, SahraTheme.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setBackground(idx == mSeg ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
            t.setOnClickListener(v -> {
                mSeg = idx;
                mExpanded = "";
                showConnections();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            seg.addView(t, lp);
        }
        list.addView(seg, matchWrap(0, 0, 0, dp(10)));

        if (mSeg == SEG_API) buildApi(list);
        else if (mSeg == SEG_CLI) buildCli(list);
        else buildMcp(list);
    }

    void showProjects() {
        mPage = "projects";
        LinearLayout list = begin("Projeler");
        list.addView(muted("Ana dizindeki klasörler, betikler (.py .js .sh) ve eklediğin yollar. Dokununca seçenekleri açılır.", 12), matchWrap(0, 0, 0, dp(8)));
        java.io.File home = new java.io.File(com.termux.shared.termux.TermuxConstants.TERMUX_HOME_DIR_PATH);
        List<java.io.File> dirs = new ArrayList<>();
        java.io.File[] kids = home.listFiles();
        if (kids != null) for (java.io.File f : kids) {
            if (f.isDirectory() && !f.getName().startsWith(".") && !f.getName().equals("storage")) dirs.add(f);
        }
        android.content.SharedPreferences sp = mActivity.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE);
        final java.util.Set<String> extra = new java.util.TreeSet<>(sp.getStringSet("project_paths", new java.util.HashSet<String>()));
        for (String p : extra) {
            java.io.File f = new java.io.File(p);
            if (f.isDirectory() && !dirs.contains(f)) dirs.add(f);
        }
        Collections.sort(dirs, (a, b) -> {
            int sa = projectKinds(a).isEmpty() ? 1 : 0, sb = projectKinds(b).isEmpty() ? 1 : 0;
            if (sa != sb) return sa - sb;
            return a.getName().compareToIgnoreCase(b.getName());
        });
        if (dirs.isEmpty()) list.addView(muted("Henüz klasör yok. Termux'ta bir klasör oluşturunca burada görünür.", 13));
        for (final java.io.File d : dirs) {
            final String kinds = projectKinds(d);
            LinearLayout card = card();
            LinearLayout head = row();
            LinearLayout names = new LinearLayout(mActivity);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(bold(d.getName(), 16));
            names.addView(muted(d.getAbsolutePath().replace(home.getAbsolutePath(), "~"), 11));
            head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (!kinds.isEmpty()) head.addView(tag(kinds, true));
            card.addView(head);
            head.setOnClickListener(v -> {
                mExpanded = mExpanded.equals(d.getPath()) ? "" : d.getPath();
                showProjects();
            });
            if (mExpanded.equals(d.getPath())) {
                LinearLayout btns = row();
                btns.addView(smallBtn("Terminalde aç", true, () -> mUi.openInTerminal(d)));
                btns.addView(smallBtn("Dosyalar", false, () -> mUi.openInFiles(d)));
                if (extra.contains(d.getPath())) btns.addView(smallBtn("Listeden çıkar", false, () -> {
                    extra.remove(d.getPath());
                    sp.edit().putStringSet("project_paths", extra).apply();
                    showProjects();
                }));
                card.addView(btns, matchWrap(0, dp(8), 0, 0));
                List<String> cmds = suggestions(d);
                if (!cmds.isEmpty()) {
                    card.addView(muted("Önerilen komutlar (kutuya konur, çalıştırılmaz)", 11), matchWrap(0, dp(10), 0, dp(4)));
                    LinearLayout cr = row();
                    android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(mActivity);
                    hs.setHorizontalScrollBarEnabled(false);
                    for (final String c : cmds) cr.addView(smallBtn(c, false, () -> mUi.openInTerminalWithCommand(d, c)));
                    hs.addView(cr);
                    card.addView(hs);
                }
            }
            list.addView(card, cardLp());
        }
        // Loose scripts in the home folder (.py, .js, .sh).
        List<java.io.File> scripts = new ArrayList<>();
        if (kids != null) for (java.io.File f : kids) {
            String n = f.getName();
            if (f.isFile() && !n.startsWith(".") && (n.endsWith(".py") || n.endsWith(".js") || n.endsWith(".sh"))) scripts.add(f);
        }
        Collections.sort(scripts, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        if (!scripts.isEmpty()) {
            list.addView(label("Betikler"));
            for (final java.io.File f : scripts) {
                final String n = f.getName();
                final String run = n.endsWith(".py") ? "python " + n : n.endsWith(".js") ? "node " + n : "bash " + n;
                LinearLayout card = card();
                LinearLayout head = row();
                LinearLayout names = new LinearLayout(mActivity);
                names.setOrientation(LinearLayout.VERTICAL);
                names.addView(bold(n, 16));
                names.addView(muted("~/" + n + " · " + android.text.format.Formatter.formatShortFileSize(mActivity, f.length()), 11));
                head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                head.addView(tag(n.substring(n.lastIndexOf('.') + 1), true));
                card.addView(head);
                head.setOnClickListener(v -> {
                    mExpanded = mExpanded.equals(f.getPath()) ? "" : f.getPath();
                    showProjects();
                });
                if (mExpanded.equals(f.getPath())) {
                    LinearLayout btns = row();
                    btns.addView(smallBtn("Çalıştır", true, () -> mUi.openInTerminalWithCommand(home, run)));
                    btns.addView(smallBtn("Düzenle", false, () -> mUi.openInTerminalWithCommand(home, "nano " + n)));
                    btns.addView(smallBtn("İçeriği göster", false, () -> mUi.openInTerminalWithCommand(home, "cat " + n)));
                    android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(mActivity);
                    hs.setHorizontalScrollBarEnabled(false);
                    hs.addView(btns);
                    card.addView(hs, matchWrap(0, dp(8), 0, 0));
                    card.addView(muted("Komut kutuya konur, Gönder'e basınca çalışır.", 11), matchWrap(0, dp(6), 0, 0));
                }
                list.addView(card, cardLp());
            }
        }

        list.addView(label("Klasör ekle"));
        final EditText path = field("/data/data/com.termux/files/home/nexus", "", false);
        list.addView(path, fieldLp());
        list.addView(wideBtn("Ekle", true, () -> {
            java.io.File f = new java.io.File(path.getText().toString().trim());
            if (!f.isDirectory()) {
                toast("Klasör bulunamadı");
                return;
            }
            extra.add(f.getAbsolutePath());
            sp.edit().putStringSet("project_paths", extra).apply();
            showProjects();
        }));
    }

    private static boolean has(java.io.File d, String n) {
        return new java.io.File(d, n).exists();
    }

    private String projectKinds(java.io.File d) {
        List<String> k = new ArrayList<>();
        if (has(d, ".git")) k.add("git");
        if (has(d, "package.json")) k.add("node");
        if (has(d, "requirements.txt") || has(d, "pyproject.toml") || has(d, "main.py") || has(d, "app.py")) k.add("python");
        if (has(d, "Cargo.toml")) k.add("rust");
        if (has(d, "go.mod")) k.add("go");
        if (has(d, "Makefile")) k.add("make");
        return android.text.TextUtils.join(" · ", k);
    }

    private List<String> suggestions(java.io.File d) {
        List<String> c = new ArrayList<>();
        if (has(d, ".git")) c.add("git status");
        if (has(d, "package.json")) {
            c.add("npm install");
            try {
                java.io.File pj = new java.io.File(d, "package.json");
                String txt = new String(java.nio.file.Files.readAllBytes(pj.toPath()), java.nio.charset.StandardCharsets.UTF_8);
                org.json.JSONObject scripts = new org.json.JSONObject(txt).optJSONObject("scripts");
                if (scripts != null) {
                    java.util.Iterator<String> it = scripts.keys();
                    int n = 0;
                    while (it.hasNext() && n++ < 6) {
                        String s = it.next();
                        c.add(s.equals("start") ? "npm start" : "npm run " + s);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        if (has(d, "requirements.txt")) c.add("pip install -r requirements.txt");
        if (has(d, "main.py")) c.add("python main.py");
        if (has(d, "app.py")) c.add("python app.py");
        if (has(d, "Cargo.toml")) c.add("cargo run");
        if (has(d, "Makefile")) c.add("make");
        c.add("ls -la");
        return c;
    }

    private String mFontArea = SahraFonts.AREA_TERM;

    void showFonts() {
        mPage = "fonts";
        LinearLayout list = begin("Yazı tipi");
        LinearLayout seg = row();
        final String[] areas = {SahraFonts.AREA_TERM, SahraFonts.AREA_CHAT, SahraFonts.AREA_FILES};
        String[] names = {"Termux", "Sahra", "Dosyalar"};
        for (int i = 0; i < 3; i++) {
            final String a = areas[i];
            TextView t = text(names[i], 14, SahraTheme.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setBackground(a.equals(mFontArea) ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
            t.setOnClickListener(v -> {
                mFontArea = a;
                showFonts();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            seg.addView(t, lp);
        }
        list.addView(seg, matchWrap(0, 0, 0, dp(8)));

        if (mFontArea.equals(SahraFonts.AREA_TERM)) {
            LinearLayout c = card();
            LinearLayout r = row();
            r.addView(bold("Kenar boşluğu", 15), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final int cur = SahraFonts.terminalPadding(mActivity);
            r.addView(smallBtn("−", false, () -> {
                SahraFonts.setTerminalPadding(mActivity, cur - 2);
                mUi.fontsChanged();
                showFonts();
            }));
            TextView val = text(cur + " dp", 14, SahraTheme.TEXT);
            val.setGravity(Gravity.CENTER);
            r.addView(val, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));
            r.addView(smallBtn("+", false, () -> {
                SahraFonts.setTerminalPadding(mActivity, cur + 2);
                mUi.fontsChanged();
                showFonts();
            }));
            c.addView(r);
            c.addView(muted("Terminal yazısının ekranın kenarına yapışmasını önler.", 12));
            list.addView(c, cardLp());
        }

        String sel = SahraFonts.selected(mActivity, mFontArea);
        list.addView(fontCard("system", "Sistem yazı tipi", "Android'in varsayılanı", sel, null));
        for (String[] f : SahraFonts.LIST) {
            list.addView(fontCard(f[0], f[1], f[2], sel, SahraFonts.load(mActivity, f[0])));
        }
        list.addView(muted("Ligatürler (=> gibi işaretlerin birleşmesi) Termux terminalinde çalışmaz.", 12), matchWrap(dp(4), dp(10), 0, dp(24)));
    }

    private View fontCard(final String id, String name, String desc, String selected, Typeface face) {
        boolean on = id.equals(selected);
        LinearLayout c = card();
        c.setBackground(on ? SahraTheme.accent(mActivity, 14) : SahraTheme.shape(mActivity, SahraTheme.withAlpha(pal().surface, 190), pal().border, 14));
        LinearLayout h = row();
        h.addView(bold(name, 15), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (on) h.addView(tag("Seçili", false));
        c.addView(h);
        TextView sample = text("ls -la ~/nexus  {0O1lI}  ığüşöç", 14, SahraTheme.TEXT);
        if (face != null) sample.setTypeface(face); else sample.setTypeface(Typeface.MONOSPACE);
        sample.setSingleLine(true);
        c.addView(sample, matchWrap(0, dp(6), 0, dp(2)));
        c.addView(muted(desc, 11));
        c.setOnClickListener(v -> {
            SahraFonts.select(mActivity, mFontArea, id);
            mUi.fontsChanged();
            showFonts();
        });
        c.setLayoutParams(cardLp());
        return c;
    }

    private String mGuideCat = "Tümü";
    private String mGuideQuery = "";

    void showGuide() {
        mPage = "guide";
        mGuideCat = "Tümü";
        mGuideQuery = "";
        LinearLayout list = begin("Kılavuz");

        final EditText search = field("Komut veya açıklama ara…", "", false);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        list.addView(search, matchWrap(0, 0, 0, dp(8)));

        final android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(mActivity);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout chips = row();
        hs.addView(chips);
        list.addView(hs, matchWrap(0, 0, 0, dp(4)));

        final LinearLayout results = new LinearLayout(mActivity);
        results.setOrientation(LinearLayout.VERTICAL);
        list.addView(results);

        final List<String> cats = new ArrayList<>();
        cats.add("Tümü");
        for (String[] g : SahraGuide.ITEMS) if (!cats.contains(g[0])) cats.add(g[0]);

        final Runnable[] draw = new Runnable[1];
        final Runnable drawChips = () -> {
            chips.removeAllViews();
            for (final String c : cats) {
                TextView t = text(c, 13, SahraTheme.TEXT);
                t.setGravity(Gravity.CENTER);
                t.setPadding(dp(12), 0, dp(12), 0);
                t.setBackground(c.equals(mGuideCat) ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
                t.setOnClickListener(v -> {
                    mGuideCat = c;
                    refreshChips(chips, cats);
                    draw[0].run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
                lp.setMargins(0, 0, dp(6), 0);
                chips.addView(t, lp);
            }
        };
        draw[0] = () -> drawGuide(results);
        drawChips.run();
        draw[0].run();
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                mGuideQuery = s.toString().trim().toLowerCase();
                draw[0].run();
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
            }
        });
    }

    private void refreshChips(LinearLayout chips, List<String> cats) {
        for (int i = 0; i < chips.getChildCount(); i++) {
            boolean on = cats.get(i).equals(mGuideCat);
            chips.getChildAt(i).setBackground(on ? SahraTheme.accent(mActivity, 12)
                : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
        }
    }

    private void drawGuide(LinearLayout results) {
        results.removeAllViews();
        final List<String[]> found = new ArrayList<>();
        for (String[] g : SahraGuide.ITEMS) {
            if (!mGuideCat.equals("Tümü") && !g[0].equals(mGuideCat)) continue;
            if (!mGuideQuery.isEmpty() && !(g[1] + " " + g[2]).toLowerCase().contains(mGuideQuery)) continue;
            found.add(g);
        }
        if (found.isEmpty()) {
            TextView t = muted("Sonuç yok", 14);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(40), 0, 0);
            results.addView(t);
            return;
        }
        String last = "";
        for (final String[] g : found) {
            if (!g[0].equals(last)) {
                last = g[0];
                final String cat = g[0];
                LinearLayout head = row();
                TextView l = text(cat.toUpperCase(), 12, SahraTheme.MUTED);
                head.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                head.addView(smallBtn("Tümünü kopyala", false, () -> {
                    StringBuilder sb = new StringBuilder();
                    for (String[] x : found) {
                        if (x[0].equals(cat)) sb.append("# ").append(x[1]).append('\n').append(x[2]).append("\n\n");
                    }
                    copyText(sb.toString().trim());
                }));
                results.addView(head, matchWrap(dp(2), dp(14), 0, dp(6)));
            }
            LinearLayout card = card();
            card.addView(muted(g[1], 12));
            TextView code = text(g[2], 13, SahraTheme.TEXT);
            code.setTypeface(Typeface.MONOSPACE);
            code.setTextIsSelectable(true);
            code.setPadding(dp(10), dp(8), dp(10), dp(8));
            code.setBackground(SahraTheme.shape(mActivity, 0xFF000000, pal().border, 10));
            card.addView(code, matchWrap(0, dp(6), 0, 0));
            LinearLayout btns = row();
            btns.addView(smallBtn("Kopyala", false, () -> copyText(g[2])));
            if (!g[2].contains("→")) btns.addView(smallBtn("Kutuya koy", true, () -> mUi.putCommand(g[2])));
            if (g[3].equals("w")) {
                TextView w = text("⚠ geri alınamaz", 11, 0xFFFFD37A);
                w.setPadding(dp(4), 0, 0, 0);
                btns.addView(w);
            }
            card.addView(btns, matchWrap(0, dp(8), 0, 0));
            results.addView(card, cardLp());
        }
    }

    private void copyText(String t) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("Sahra", t));
        toast("Kopyalandı");
    }

    private String mGenderFilter = "";

    /** Gemini voices with gender labels; tapping one reads the test sentence in it and selects it. */
    private void askElevenKey(final com.google.android.material.bottomsheet.BottomSheetDialog dlg) {
        SahraDialog.input(mActivity, "ElevenLabs API anahtarı (elevenlabs.io/app/settings/api-keys)", SahraGemini.elevenKey(mActivity), "Kaydet", v -> {
            if (v.trim().isEmpty()) return;
            SahraGemini.setElevenKey(mActivity, v);
            SahraGemini.setEngine(mActivity, "eleven");
            dlg.dismiss();
            mActivity.runOnUiThread(this::showVoiceSheet);
        });
    }

    private void showGeminiVoices(final LinearLayout col, final String test, final boolean eleven) {
        final LinearLayout box = new LinearLayout(mActivity);
        box.setOrientation(LinearLayout.VERTICAL);
        col.addView(box);
        box.addView(muted("Sesler yükleniyor…", 13));
        new Thread(() -> {
            List<SahraGemini.Voice> l;
            String error = null;
            try {
                l = SahraGemini.piperOn(mActivity) ? SahraPiper.voices() : SahraGemini.edgeOn(mActivity) ? SahraEdge.voices() : eleven ? SahraGemini.fetchElevenVoices(mActivity) : SahraGemini.fetchVoices(mActivity);
            } catch (Exception e) {
                l = new java.util.ArrayList<>();
                error = SahraGemini.friendly(e.getMessage());
            }
            final List<SahraGemini.Voice> list = l;
            final String err = error;
            mActivity.runOnUiThread(() -> {
                if (err != null) {
                    box.removeAllViews();
                    box.addView(muted("Sesler alınamadı: " + err, 13));
                } else {
                    renderGemini(box, list, test, eleven);
                }
            });
        }).start();
    }

    private void renderGemini(final LinearLayout box, final List<SahraGemini.Voice> list, final String test, final boolean eleven) {
        box.removeAllViews();
        final boolean edge = SahraGemini.edgeOn(mActivity);
        final boolean piper = SahraGemini.piperOn(mActivity);
        final String cur = piper ? SahraGemini.piperVoice(mActivity) : edge ? SahraGemini.edgeVoice(mActivity) : eleven ? SahraGemini.elevenVoice(mActivity) : SahraGemini.selected(mActivity);
        LinearLayout f = row();
        for (final String g : new String[]{"", "Kadın", "Erkek"}) {
            boolean on = g.equals(mGenderFilter);
            TextView b = text(g.isEmpty() ? "Hepsi" : g, 13, SahraTheme.TEXT);
            b.setGravity(android.view.Gravity.CENTER);
            b.setPadding(dp(12), dp(8), dp(12), dp(8));
            b.setBackground(on ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
            b.setOnClickListener(x -> {
                mGenderFilter = g;
                renderGemini(box, list, test, eleven);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(dp(2), dp(2), dp(2), dp(6));
            f.addView(b, lp);
        }
        box.addView(f);
        for (final SahraGemini.Voice v : list) {
            if (!mGenderFilter.isEmpty() && !v.gender.equals(mGenderFilter)) continue;
            boolean on = v.id.equals(cur);
            LinearLayout card = new LinearLayout(mActivity);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(10), dp(16), dp(10));
            card.setBackground(on ? SahraTheme.accent(mActivity, 14) : SahraTheme.shape(mActivity, pal().surface, pal().border, 14));
            TextView t = text((on ? "✓ " : "") + v.name + " · " + v.gender, 15, SahraTheme.TEXT);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            card.addView(t);
            if (!v.desc.isEmpty()) card.addView(muted(v.desc, 12));
            card.setOnClickListener(x -> {
                if (piper) SahraGemini.selectPiper(mActivity, v.id);
                else if (edge) SahraGemini.selectEdge(mActivity, v.id);
                else if (eleven) SahraGemini.selectEleven(mActivity, v.id);
                else SahraGemini.select(mActivity, v.name);
                SahraSpeech.get(mActivity).stop();
                toast(v.name + " (" + v.gender + ") okuyor…");
                SahraGemini.speak(mActivity, test, piper || edge || eleven ? v.id : v.name, SahraSpeech.rate(mActivity), null,
                    msg -> mActivity.runOnUiThread(() -> toast("Gemini ses hatası: " + msg)));
                renderGemini(box, list, test, eleven);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), dp(4), dp(2), dp(4));
            box.addView(card, lp);
        }
        box.addView(muted((piper ? "Bir sese dokununca örnek cümleyi o sesle okur ve seçer. Ücretsiz ve çevrimdışı çalışır, kota yok. Ses telefonda üretilir, ilk okuma yavaş olabilir. Ton kaydırıcısı etkisizdir." : edge ? "Bir sese dokununca örnek cümleyi o sesle okur ve seçer. Ücretsiz, anahtar gerekmez, internet gerekir. Resmî olmayan bir yol olduğu için Microsoft değiştirirse çalışmayabilir. Hız ve ton kaydırıcıları profile eklenir." : eleven ? "Bir sese dokununca örnek cümleyi o sesle okur ve seçer. İnternet gerekir; her okuma ElevenLabs kredinden düşer (ücretsiz planda ayda 10.000 karakter). Ücretsiz planda yalnızca hazır (premade) ve kendi seslerin çalışır. Ses tonu kaydırıcısı etkisizdir." : "Bir sese dokununca örnek cümleyi o sesle okur ve seçer. İnternet ve Gemini anahtarı gerekir; kullanım Gemini kotandan düşer. Ses tonu kaydırıcısı Gemini'de etkisizdir."), 12));
    }



    /** Drawer to back up and restore the home folder at a location the user picks. */
    private void showBackupSheet() {
        final LinearLayout col = new LinearLayout(mActivity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(muted("Projelerin ve ayarların Termux ana dizininde durur; uygulama silinince onlar da silinir. Yedeği telefon belleğinde ya da bulut klasöründe istediğin yere kaydet, uygulama silinse bile kalır.", 13), matchWrap(0, 0, 0, dp(10)));
        col.addView(wideBtn("Yedekle (yer seç)", true, () -> SahraBackup.pickSave(mActivity)));
        col.addView(wideBtn("Geri yükle (dosya seç)", false, () -> SahraBackup.pickOpen(mActivity)));
        col.addView(label("Otomatik yedek"));
        final LinearLayout auto = new LinearLayout(mActivity);
        auto.setOrientation(LinearLayout.VERTICAL);
        col.addView(auto);
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            auto.removeAllViews();
            String folder = SahraBackup.treeName(mActivity);
            auto.addView(wideBtn(folder.isEmpty() ? "Yedek klasörünü seç" : "Klasör: " + folder + " (değiştir)", folder.isEmpty(), () -> SahraBackup.pickFolder(mActivity)));
            for (final Object[] k : SahraBackup.KINDS) {
                final String key = (String) k[0];
                boolean on = SahraBackup.autoOn(mActivity, key);
                LinearLayout card = new LinearLayout(mActivity);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(16), dp(10), dp(16), dp(10));
                card.setBackground(on ? SahraTheme.accent(mActivity, 14) : SahraTheme.shape(mActivity, pal().surface, pal().border, 14));
                TextView t = text((on ? "✓ " : "") + k[1] + " yedek", 15, SahraTheme.TEXT);
                t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                card.addView(t);
                card.addView(muted(SahraBackup.when(mActivity, key) + " · son " + k[2] + " yedek tutulur", 12));
                card.setOnClickListener(x -> {
                    if (!SahraBackup.autoOn(mActivity, key) && SahraBackup.treeName(mActivity).isEmpty()) {
                        toast("Önce yedek klasörünü seç");
                        return;
                    }
                    SahraBackup.setAuto(mActivity, key, !SahraBackup.autoOn(mActivity, key));
                    draw[0].run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(dp(2), dp(4), dp(2), dp(4));
                auto.addView(card, lp);
            }
            auto.addView(wideBtn("Saat: " + SahraBackup.timeText(mActivity) + " (değiştir)", false, () ->
                new android.app.TimePickerDialog(mActivity, (v, h, m) -> {
                    SahraBackup.setTime(mActivity, h, m);
                    draw[0].run();
                }, SahraBackup.hour(mActivity), SahraBackup.minute(mActivity), true).show()));
            auto.addView(wideBtn("Haftalık gün: " + SahraBackup.DAYS[SahraBackup.weekday(mActivity) - 1] + " (değiştir)", false, () ->
                new android.app.AlertDialog.Builder(mActivity).setTitle("Haftalık yedek günü")
                    .setSingleChoiceItems(SahraBackup.DAYS, SahraBackup.weekday(mActivity) - 1, (d, which) -> {
                        SahraBackup.setWeekday(mActivity, which + 1);
                        d.dismiss();
                        draw[0].run();
                    }).show()));
            final String[] md = new String[28];
            for (int i = 0; i < 28; i++) md[i] = (i + 1) + ". gün";
            auto.addView(wideBtn("Aylık gün: ayın " + SahraBackup.monthDay(mActivity) + ". günü (değiştir)", false, () ->
                new android.app.AlertDialog.Builder(mActivity).setTitle("Aylık yedek günü")
                    .setSingleChoiceItems(md, SahraBackup.monthDay(mActivity) - 1, (d, which) -> {
                        SahraBackup.setMonthDay(mActivity, which + 1);
                        d.dismiss();
                        draw[0].run();
                    }).show()));
            auto.addView(wideBtn("Şimdi seçili klasöre yedekle", false, () -> SahraBackup.runNow(mActivity)));
            auto.addView(muted(SahraBackup.lastStatus(mActivity), 12), matchWrap(0, dp(6), 0, 0));
        };
        draw[0].run();
        col.addView(muted("Yedeğe ana dizinindeki her şey girer; ~/.cache, ~/.npm ve ~/storage hariç tutulur (bunlar yeniden oluşur). Otomatik yedek seçtiğin saatte alınır (Android pil tasarrufu nedeniyle birkaç dakika geç kalabilir). Telefon o saatte kapalıysa, açılıp uygulama başladığında kaçan yedek alınır. Geri yükleme aynı adlı dosyaların üstüne yazar; eski Termux yedekleri (home/ klasörlü .tar.gz) de geri yüklenir.", 12), matchWrap(0, dp(10), 0, 0));
        SahraDialog.sheet(mActivity, "Yedekle / Geri yükle", col);
    }

    /** Drawer to pick the shell prompt style, with a live coloured preview. */
    private void showPromptSheet() {
        final LinearLayout col = new LinearLayout(mActivity);
        col.setOrientation(LinearLayout.VERTICAL);
        final TextView preview = new TextView(mActivity);
        preview.setTextSize(13f);
        preview.setTextColor(0xFFECE6FA);
        preview.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_TERM, android.graphics.Typeface.MONOSPACE));
        preview.setPadding(dp(14), dp(12), dp(14), dp(12));
        preview.setMinLines(5);
        preview.setBackground(SahraTheme.shape(mActivity, 0xFF000000, pal().border, 14));
        col.addView(label("Önizleme"));
        col.addView(preview, matchWrap(0, 0, 0, dp(8)));
        col.addView(label("Stil seç"));
        final LinearLayout box = new LinearLayout(mActivity);
        box.setOrientation(LinearLayout.VERTICAL);
        col.addView(box);
        col.addView(muted("Seçtiğin stil yeni açılan oturumlarda kullanılır; açık oturumlar eski haliyle kalır. Ayar ~/.sahra klasörüne yazılır, ~/.bashrc dosyasına tek satırlık bir blok eklenir (eski dosyanın yedeği ~/.bashrc.sahra-yedek). Şimdiki'yi seçersen Termux'un kendi görünümü döner.", 12));
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            String cur = SahraPrompt.current(mActivity);
            box.removeAllViews();
            for (final String[] st : SahraPrompt.STYLES) {
                boolean on = st[0].equals(cur);
                if (on) preview.setText(SahraPrompt.preview(st[3]));
                LinearLayout card = new LinearLayout(mActivity);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(16), dp(10), dp(16), dp(10));
                card.setBackground(on ? SahraTheme.accent(mActivity, 14) : SahraTheme.shape(mActivity, pal().surface, pal().border, 14));
                TextView t = text((on ? "✓ " : "") + st[1], 15, SahraTheme.TEXT);
                t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                card.addView(t);
                card.addView(muted(st[2], 12));
                card.setOnClickListener(x -> {
                    String err = SahraPrompt.apply(mActivity, st[0]);
                    if (err != null) {
                        toast("Kaydedilemedi: " + err);
                        return;
                    }
                    preview.setText(SahraPrompt.preview(st[3]));
                    toast(st[1] + " seçildi · yeni oturumda geçerli");
                    draw[0].run();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(dp(2), dp(4), dp(2), dp(4));
                box.addView(card, lp);
            }
        };
        draw[0].run();
        SahraDialog.sheet(mActivity, "Komut satırı stili", col);
    }

    /** Drawer to choose the speaking voice, speed and pitch, with a listen button. */
    private void showVoiceSheet() {
        final LinearLayout col = new LinearLayout(mActivity);
        col.setOrientation(LinearLayout.VERTICAL);
        final SahraSpeech sp = SahraSpeech.get(mActivity);
        final TextView loading = muted("Sesler yükleniyor…", 13);
        col.addView(loading);
        final com.google.android.material.bottomsheet.BottomSheetDialog dlg = SahraDialog.sheet(mActivity, "Ses ayarı", col);
        dlg.setOnDismissListener(d -> sp.stop());

        sp.loadVoices(mActivity, voices -> {
            col.removeAllViews();
            final String test = "Merhaba, ben Sahra. Bugün sana nasıl yardımcı olabilirim?";

            col.addView(label("Ses motoru"));
            LinearLayout eng = row();
            final String engNow = SahraGemini.engine(mActivity);
            final boolean gem = !engNow.equals("phone");
            String[][] engs = {{"phone", "Telefon"}, {"gemini", "Gemini"}, {"eleven", "Eleven"}, {"edge", "Edge"}, {"piper", "Yerel"}};
            for (final String[] g : engs) {
                boolean on = g[0].equals(engNow);
                TextView b = text((on ? "✓ " : "") + g[1], 12, SahraTheme.TEXT);
                b.setGravity(android.view.Gravity.CENTER);
                b.setPadding(dp(4), dp(10), dp(4), dp(10));
                b.setBackground(on ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
                b.setOnClickListener(x -> {
                    if (g[0].equals("gemini") && !SahraGemini.hasKey(mActivity)) {
                        toast("Önce Bağlantılar'dan Gemini anahtarı ekle");
                        return;
                    }
                    if (g[0].equals("eleven") && SahraGemini.elevenKey(mActivity).isEmpty()) {
                        askElevenKey(dlg);
                        return;
                    }
                    SahraGemini.setEngine(mActivity, g[0]);
                    dlg.dismiss();
                    mActivity.runOnUiThread(this::showVoiceSheet);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                lp.setMargins(dp(2), dp(2), dp(2), dp(6));
                if (eng.getChildCount() == 3) {
                    col.addView(eng);
                    eng = row();
                }
                eng.addView(b, lp);
            }
            col.addView(eng);
            if (engNow.equals("piper")) {
                col.addView(muted(SahraPiper.installed()
                    ? "Yerel ses kurulu. Seçince Termux içinde arka planda kendi açılır (ilk okumada birkaç saniye sürer)."
                    : "Yerel ses henüz kurulu değil. Aşağıdaki düğme Termux'ta kurulumu başlatır (birkaç dakika, internet gerekir, ~1 GB yer).", 12));
                col.addView(wideBtn(SahraPiper.installed() ? "Yeniden kur / güncelle" : "Kurulumu başlat", false, () -> {
                    try {
                        dlg.dismiss();
                        SahraPiper.startSetup(mActivity);
                    } catch (Exception e) {
                        toast("Kurulum başlatılamadı: " + e.getMessage());
                    }
                }));
            }
            if (engNow.equals("eleven")) {
                String k = SahraGemini.elevenKey(mActivity);
                col.addView(wideBtn("ElevenLabs anahtarı: …" + k.substring(Math.max(0, k.length() - 4)) + " (değiştir)", false, () -> askElevenKey(dlg)));
            }

            col.addView(label("Konuşma hızı"));
            final TextView rl = muted("", 12);
            final android.widget.SeekBar rate = new android.widget.SeekBar(mActivity);
            rate.setMax(100);
            rate.setProgress((int) ((SahraSpeech.rate(mActivity) - 0.5f) * 100));
            col.addView(rl);
            col.addView(rate);
            col.addView(label("Ses tonu"));
            final TextView pl = muted("", 12);
            final android.widget.SeekBar pitch = new android.widget.SeekBar(mActivity);
            pitch.setMax(100);
            pitch.setProgress((int) ((SahraSpeech.pitch(mActivity) - 0.7f) / 0.8f * 100));
            col.addView(pl);
            col.addView(pitch);
            final Runnable labels = () -> {
                rl.setText(String.format(java.util.Locale.US, "%.2fx", 0.5f + rate.getProgress() / 100f));
                pl.setText(String.format(java.util.Locale.US, "%.2f", 0.7f + pitch.getProgress() / 100f * 0.8f));
            };
            labels.run();
            android.widget.SeekBar.OnSeekBarChangeListener l = new android.widget.SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(android.widget.SeekBar s, int p, boolean user) {
                    labels.run();
                }

                @Override
                public void onStartTrackingTouch(android.widget.SeekBar s) {
                }

                @Override
                public void onStopTrackingTouch(android.widget.SeekBar s) {
                    SahraSpeech.setRatePitch(mActivity, 0.5f + rate.getProgress() / 100f, 0.7f + pitch.getProgress() / 100f * 0.8f);
                    if (!gem) sp.speakWith(test, null);
                }
            };
            rate.setOnSeekBarChangeListener(l);
            pitch.setOnSeekBarChangeListener(l);

            if (gem) {
                showGeminiVoices(col, test, engNow.equals("eleven"));
                return;
            }
            col.addView(label("Sesler (" + voices.size() + ")"));
            if (voices.isEmpty()) {
                col.addView(muted("Türkçe ses bulunamadı. Aşağıdan ses indir.", 13));
            }
            String cur = SahraSpeech.voiceName(mActivity);
            int n = 0;
            for (final android.speech.tts.Voice v : voices) {
                n++;
                boolean on = v.getName().equals(cur) || (cur.isEmpty() && n == 1);
                String q = v.getQuality() >= android.speech.tts.Voice.QUALITY_VERY_HIGH ? "çok yüksek kalite"
                    : v.getQuality() >= android.speech.tts.Voice.QUALITY_HIGH ? "yüksek kalite" : "normal kalite";
                String code = v.getName().replace("tr-tr-x-", "").replace("tr-TR-", "");
                String sub = q + (v.isNetworkConnectionRequired() ? " · internet gerekir" : " · çevrimdışı") + " · " + code;
                LinearLayout card = new LinearLayout(mActivity);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(16), dp(10), dp(16), dp(10));
                card.setBackground(on ? SahraTheme.accent(mActivity, 14) : SahraTheme.shape(mActivity, pal().surface, pal().border, 14));
                TextView t = text((on ? "✓ " : "") + "Ses " + n, 15, SahraTheme.TEXT);
                t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                card.addView(t);
                card.addView(muted(sub, 12));
                card.setOnClickListener(x -> {
                    SahraSpeech.setVoiceName(mActivity, v.getName());
                    sp.speakWith(test, v.getName());
                    dlg.dismiss();
                    mActivity.runOnUiThread(this::showVoiceSheet);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.setMargins(dp(2), dp(4), dp(2), dp(4));
                col.addView(card, lp);
            }
            col.addView(muted("Bir sese dokununca örnek cümleyi okur ve onu seçer. Telefon sesin kadın mı erkek mi olduğunu bildirmiyor, dinleyerek seç.", 12));
            col.addView(wideBtn("Daha fazla / daha doğal ses indir", false, () -> {
                try {
                    mActivity.startActivity(new android.content.Intent("com.android.settings.TTS_SETTINGS"));
                } catch (Exception e) {
                    try {
                        mActivity.startActivity(new android.content.Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA));
                    } catch (Exception e2) {
                        toast("Telefon ayarları > Ek ayarlar > Metin okuma bölümüne bak");
                    }
                }
            }));
        });
    }

    /** Drawer to pick the terminal background and text colour, with a live preview. */
    private void showTermColorsSheet() {
        LinearLayout col = new LinearLayout(mActivity);
        col.setOrientation(LinearLayout.VERTICAL);

        final TextView preview = new TextView(mActivity);
        preview.setText("~ $ ls\nSahra  nexus.py  notlar.txt\n~ $ _");
        preview.setTextSize(13f);
        preview.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_TERM, android.graphics.Typeface.MONOSPACE));
        preview.setPadding(dp(14), dp(10), dp(14), dp(10));
        col.addView(preview, matchWrap(0, 0, 0, dp(6)));

        final LinearLayout bgRow = new LinearLayout(mActivity);
        bgRow.setOrientation(LinearLayout.VERTICAL);
        final LinearLayout fgRow = new LinearLayout(mActivity);
        fgRow.setOrientation(LinearLayout.VERTICAL);
        final Runnable[] redraw = new Runnable[1];
        redraw[0] = () -> {
            preview.setBackground(SahraTheme.shape(mActivity, SahraTermColors.effectiveBg(mActivity), pal().border, 12));
            preview.setTextColor(SahraTermColors.effectiveFg(mActivity));
            fillSwatches(bgRow, SahraTermColors.BG, true, redraw[0]);
            fillSwatches(fgRow, SahraTermColors.FG, false, redraw[0]);
        };
        col.addView(label("Arka plan rengi"));
        col.addView(bgRow);
        col.addView(label("Yazı rengi"));
        col.addView(fgRow);
        col.addView(wideBtn("Varsayılana dön (siyah / beyaz)", false, () -> {
            SahraTermColors.set(mActivity, 0, 0);
            mUi.applyFonts();
            redraw[0].run();
        }));
        redraw[0].run();
        SahraDialog.sheet(mActivity, "Terminal renkleri", col);
    }

    private void fillSwatches(LinearLayout holder, Object[][] list, final boolean background, final Runnable redraw) {
        holder.removeAllViews();
        int cur = background ? SahraTermColors.bg(mActivity) : SahraTermColors.fg(mActivity);
        int perRow = 5;
        for (int i = 0; i < list.length; i += perRow) {
            LinearLayout r = row();
            for (int j = i; j < i + perRow; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                if (j >= list.length) {
                    r.addView(new android.view.View(mActivity), lp);
                    continue;
                }
                final int color = (Integer) list[j][1];
                final boolean on = color == cur;
                int shown = color != 0 ? color : (background ? android.graphics.Color.BLACK : android.graphics.Color.WHITE);
                TextView sw = new TextView(mActivity);
                sw.setGravity(Gravity.CENTER);
                sw.setText(on ? "✓" : "");
                sw.setTextSize(16f);
                sw.setTextColor(background ? (shown == android.graphics.Color.WHITE || shown == 0xFFFDF6E3 ? android.graphics.Color.BLACK : android.graphics.Color.WHITE)
                    : (shown == android.graphics.Color.BLACK || shown == 0xFF333333 ? android.graphics.Color.WHITE : android.graphics.Color.BLACK));
                sw.setBackground(SahraTheme.shape(mActivity, shown, on ? SahraTheme.TEXT : pal().border, 12));
                sw.setOnClickListener(v -> {
                    int b = background ? color : SahraTermColors.bg(mActivity);
                    int f = background ? SahraTermColors.fg(mActivity) : color;
                    SahraTermColors.set(mActivity, b, f);
                    mUi.applyFonts();
                    redraw.run();
                });
                r.addView(sw, lp);
            }
            holder.addView(r);
        }
    }

    /** Bottom drawer with all themes in two columns. */
    private void showThemeSheet() {
        LinearLayout grid = new LinearLayout(mActivity);
        grid.setOrientation(LinearLayout.VERTICAL);
        final com.google.android.material.bottomsheet.BottomSheetDialog[] dlg = new com.google.android.material.bottomsheet.BottomSheetDialog[1];
        int cur = SahraTheme.index(mActivity);
        for (int i = 0; i < SahraTheme.NAMES.length; i += 2) {
            LinearLayout r = row();
            for (int j = i; j < Math.min(i + 2, SahraTheme.NAMES.length); j++) {
                final int idx = j;
                android.text.SpannableString sp = new android.text.SpannableString("● " + (idx == cur ? "✓ " : "") + SahraTheme.NAMES[idx]);
                sp.setSpan(new android.text.style.ForegroundColorSpan(SahraTheme.accentOf(mActivity, idx)), 0, 1, 0);
                TextView t = text("", 14, SahraTheme.TEXT);
                t.setText(sp);
                t.setSingleLine(true);
                t.setGravity(Gravity.CENTER);
                t.setBackground(idx == cur ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
                t.setOnClickListener(v -> {
                    dlg[0].dismiss();
                    mUi.setTheme(idx);
                    showSettings();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                r.addView(t, lp);
            }
            grid.addView(r);
        }
        dlg[0] = SahraDialog.sheet(mActivity, "Tema rengi", grid);
    }

    /** Bottom drawer with every header-title font, each drawn in its own typeface. */
    private void showTitleSheet() {
        LinearLayout col = new LinearLayout(mActivity);
        col.setOrientation(LinearLayout.VERTICAL);
        final com.google.android.material.bottomsheet.BottomSheetDialog[] dlg = new com.google.android.material.bottomsheet.BottomSheetDialog[1];
        String cur = SahraFonts.titleStyle(mActivity);
        float density = mActivity.getResources().getDisplayMetrics().density;
        for (final String[] f : SahraFonts.TITLES) {
            boolean on = f[0].equals(cur);
            LinearLayout card = new LinearLayout(mActivity);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(16), dp(10), dp(16), dp(10));
            card.setBackground(on ? SahraTheme.accent(mActivity, 14) : SahraTheme.shape(mActivity, pal().surface, pal().border, 14));
            TextView sample = new TextView(mActivity);
            sample.setText(on ? "✓ Termux" : "Termux");
            SahraFonts.styleTitle(mActivity, sample, f[0], pal().accL, density, 0.9f);
            card.addView(sample);
            TextView name = text(f[1] + (f[0].equals("orbitron") ? " (varsayılan)" : ""), 12, SahraTheme.MUTED);
            card.addView(name);
            card.setOnClickListener(v -> {
                dlg[0].dismiss();
                SahraFonts.setTitleStyle(mActivity, f[0]);
                mUi.applyTitleStyle();
                showSettings();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), dp(4), dp(2), dp(4));
            col.addView(card, lp);
        }
        dlg[0] = SahraDialog.sheet(mActivity, "Başlık yazısı", col);
    }

    void showMemory() {
        mPage = "memory";
        LinearLayout list = begin("Kişilik ve hafıza");
        list.addView(label("Kişilik"));
        list.addView(muted("Sahra her konuşmada bunu okur. Adını, tarzını, seni nasıl tanıdığını yaz.", 12));
        final EditText persona = field("Kişilik", SahraMemory.persona(mActivity), false);
        persona.setSingleLine(false);
        persona.setMinLines(6);
        persona.setGravity(Gravity.TOP);
        persona.setPadding(dp(12), dp(10), dp(12), dp(10));
        persona.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        list.addView(persona, matchWrap(0, dp(6), 0, dp(6)));
        LinearLayout pr = row();
        pr.addView(smallBtn("Arkadaş (varsayılan)", false, () -> persona.setText(SahraMemory.DEFAULT_PERSONA)), matchWrap(0, 0, dp(6), 0));
        pr.addView(smallBtn("Kısa ve ciddi", false, () -> persona.setText(
            "Adın Sahra. Çok kısa, net ve teknik konuş. Süs ve sohbet yok, doğrudan çözüm ver.")), matchWrap(0, 0, 0, 0));
        list.addView(pr);
        list.addView(wideBtn("Kişiliği kaydet", true, () -> {
            SahraMemory.setPersona(mActivity, persona.getText().toString());
            toast("Kaydedildi");
        }));

        list.addView(label("Hafıza"));
        list.addView(muted("Sahra öğrendiği kalıcı şeyleri buraya yazar (~/.sahra/memory.md). Sohbeti temizlesen de unutmaz. İstediğini silebilirsin.", 12));
        final EditText add = field("Sahra'ya bir şey hatırlat…", "", false);
        list.addView(add, matchWrap(0, dp(6), 0, dp(6)));
        list.addView(wideBtn("Hatırla", false, () -> {
            String t = add.getText().toString().trim();
            if (t.isEmpty()) return;
            SahraMemory.add(t);
            showMemory();
        }));
        List<String> items = SahraMemory.list();
        if (items.isEmpty()) list.addView(muted("Henüz bir şey hatırlamıyor.", 13));
        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            list.addView(item("", items.get(i), "Sil", () -> {
                SahraMemory.remove(idx);
                showMemory();
            }));
        }
        if (!items.isEmpty()) {
            list.addView(wideBtn("Tüm hafızayı sil", false, () -> {
                SahraMemory.clear();
                showMemory();
            }));
        }
    }

    void showSettings() {
        mPage = "settings";
        LinearLayout list = begin("Ayarlar");

        list.addView(label("Görünüm"));
        list.addView(item("Tema rengi", SahraTheme.NAMES[SahraTheme.index(mActivity)] + " · " + SahraTheme.NAMES.length + " tema", "Seç", this::showThemeSheet));
        list.addView(item("Başlık yazısı", SahraFonts.titleInfo(SahraFonts.titleStyle(mActivity))[1] + " · " + SahraFonts.TITLES.length + " yazı tipi", "Seç", this::showTitleSheet));

        list.addView(label("Sahra'nın karakteri"));
        list.addView(item("Kişilik ve hafıza", SahraMemory.list().size() + " şey hatırlıyor · kişiliği sen yazarsın", "Aç", this::showMemory));
        final boolean vr = SahraUi.voiceReply(mActivity);
        list.addView(item("Ses ayarı", "Ses, konuşma hızı ve ton seç · önce dinle", "Seç", this::showVoiceSheet));
        list.addView(item("Sesli yanıt", vr ? "Açık · Sahra cevaplarını sesli okur" : "Kapalı · Mikrofon düğmesi her zaman çalışır", vr ? "Kapat" : "Aç", () -> {
            mUi.setVoiceReply(!vr);
            showSettings();
        }));

        list.addView(label("Terminal"));
        list.addView(item("Terminal renkleri", "Arka plan ve yazı rengi · şu an " + (SahraTermColors.bg(mActivity) == 0 && SahraTermColors.fg(mActivity) == 0 ? "siyah / beyaz (varsayılan)" : "özel"), "Seç", this::showTermColorsSheet));
        list.addView(item("Komut satırı stili", SahraPrompt.nameOf(SahraPrompt.current(mActivity)) + " · " + (SahraPrompt.STYLES.length - 1) + " stil · yeni oturumlarda geçerli", "Seç", this::showPromptSheet));
        list.addView(item("Ekstra tuşlar", "ESC, CTRL, ALT, oklar, HOME, END, PGUP, PGDN", "Aç / Kapat", () -> {
            mActivity.toggleTerminalToolbar();
            toast("Ekstra tuşlar değiştirildi");
        }));
        list.addView(item("Oturumlar", "Oturum listesi, yeni ve güvenli oturum", "Aç", () -> {
            close();
            mUi.openDrawer();
        }));
        list.addView(item("Termux ayarları", "Resmi Termux ayar sayfası (stil, tuşlar, davranış)", "Aç", () -> {
            View b = mActivity.findViewById(R.id.settings_button);
            if (b != null) b.performClick();
        }));
        list.addView(item("Yazı tipi", "Termux: " + SahraFonts.nameOf(SahraFonts.selected(mActivity, SahraFonts.AREA_TERM)) + " · 20 seçenek, kenar boşluğu", "Aç", this::showFonts));
        list.addView(item("Yazı boyutu", "Üst çubuktaki A− / A+ düğmeleri aktif sekmeyi büyütür", null, null));

        list.addView(label("Yardım"));
        list.addView(item("Kılavuz", "Termux komutları, kopyalanabilir", "Aç", this::showGuide));

        list.addView(label("Arka plan"));
        final boolean ka = SahraUi.keepAlive(mActivity);
        list.addView(item("Sunucu modu", (ka ? "Açık" : "Kapalı") + " · Sen Termux'u kapatana kadar işlemler (nexus, ttyd, tmux) çalışmaya devam eder. Bildirimdeki Çıkış ile kapatırsın.", ka ? "Kapat" : "Aç", () -> {
            mUi.setKeepAlive(!ka);
            toast(!ka ? "Sunucu modu açıldı" : "Sunucu modu kapatıldı");
            showSettings();
        }));
        list.addView(item("Pil kısıtlaması", "Sistem Sahra'yı uyutmasın diye pil optimizasyonunu kapat", "Aç", () -> {
            try {
                android.content.Intent i = new android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + mActivity.getPackageName()));
                mActivity.startActivity(i);
            } catch (Exception e) {
                mActivity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        }));
        list.addView(item("Telefon ayarı (Android 12+)", "Geliştirici seçenekleri → \"Alt işlem kısıtlamalarını devre dışı bırak\" açık olsun, yoksa sistem arka plan işlemlerini öldürebilir", "Aç", () -> {
            try {
                mActivity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
            } catch (Exception e) {
                toast("Ayarlar > Telefon hakkında > Yapı numarasına 7 kez dokun");
            }
        }));

        list.addView(label("Projeler"));
        list.addView(item("Projeler", "Termux'taki projelerin listesi", "Aç", this::showProjects));
        list.addView(item("Yedekle / Geri yükle", "Ana dizinini seçtiğin yere .tar.gz olarak kaydet", "Aç", this::showBackupSheet));

        list.addView(label("Yapay zekâ"));
        list.addView(item("Bağlantılar", "API anahtarları, CLI araçları ve MCP sunucuları", "Aç", this::showConnections));
        final boolean ag = SahraProviders.agentOn(mActivity);
        list.addView(item("Tam yetki (Termux kontrolü)", ag
            ? "Açık · Yapay zekâ komut çalıştırır, dosya yazar, sonucu görüp devam eder (en fazla 8 adım). Sohbette \"Dur\" ile kesersin."
            : "Kapalı · Yapay zekâ sadece komut önerir, sen çalıştırırsın", ag ? "Kapat" : "Aç", () -> {
            mActivity.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).edit().putBoolean("agent_mode", !ag).apply();
            showSettings();
        }));

        list.addView(label("Hakkında"));
        String v = "";
        try {
            v = mActivity.getPackageManager().getPackageInfo(mActivity.getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        list.addView(item("Sahra", "Termux tabanlı arayüz · sürüm " + v + "\nAnahtarlar bu cihazda düz metin olarak saklanır.", null, null));

        list.addView(label("Geliştirici"));
        list.addView(item("Darknes Lord", "Yazılım · tasarım · özel sürüm · Telegram", "Aç", () -> SahraAbout.show(mActivity)));
    }

    // ---------------------------------------------------------------- API

    private void buildApi(LinearLayout list) {
        String active = SahraProviders.active(mActivity);
        for (final SahraProviders.Provider p : SahraProviders.API) {
            boolean ready = SahraProviders.isReady(mActivity, p);
            boolean isActive = active.equals("api:" + p.id);
            LinearLayout card = card();
            LinearLayout head = row();
            LinearLayout names = new LinearLayout(mActivity);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(bold(p.name, 16));
            names.addView(muted(p.by + " · " + SahraProviders.model(mActivity, p), 12));
            head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(tag(isActive ? "Aktif" : ready ? "Hazır" : p.needsKey ? "Anahtar yok" : "Kurulu değil", isActive));
            card.addView(head);
            head.setOnClickListener(v -> {
                mExpanded = mExpanded.equals(p.id) ? "" : p.id;
                showConnections();
            });
            if (mExpanded.equals(p.id)) {
                final EditText key = field(p.needsKey ? "API anahtarı" : "API anahtarı (gerekmez)", SahraProviders.key(mActivity, p), true);
                final EditText model = field("Model", SahraProviders.model(mActivity, p), false);
                final EditText url = field("Adres", SahraProviders.url(mActivity, p), false);
                card.addView(key, fieldLp());
                card.addView(model, fieldLp());
                if (p.editUrl) card.addView(url, fieldLp());
                final TextView status = muted("", 12);
                LinearLayout btns = row();
                btns.addView(smallBtn("Kaydet", false, () -> {
                    save(p, key, model, url);
                    toast("Kaydedildi");
                    showConnections();
                }));
                btns.addView(smallBtn("Bağlantıyı dene", false, () -> {
                    save(p, key, model, url);
                    status.setText("Deneniyor…");
                    new Thread(() -> {
                        String r;
                        try {
                            List<String[]> h = new ArrayList<>();
                            h.add(new String[]{"user", "Tek kelimeyle yanıtla: merhaba"});
                            String a = SahraProviders.chat(mActivity, p, h);
                            r = "✓ Çalışıyor: " + (a.length() > 60 ? a.substring(0, 60) + "…" : a);
                        } catch (Exception e) {
                            r = "⚠ " + e.getMessage();
                        }
                        final String out = r;
                        mActivity.runOnUiThread(() -> status.setText(out));
                    }).start();
                }));
                btns.addView(smallBtn("Modelleri getir", false, () -> {
                    save(p, key, model, url);
                    status.setText("Modeller alınıyor…");
                    new Thread(() -> {
                        try {
                            final List<String> models = SahraProviders.listModels(mActivity, p);
                            mActivity.runOnUiThread(() -> {
                                if (models.isEmpty()) {
                                    status.setText("Bu anahtarla kullanılabilir model bulunamadı");
                                    return;
                                }
                                status.setText(models.size() + " model bulundu");
                                SahraDialog.show(SahraDialog.builder(mActivity)
                                    .setTitle("Model seç")
                                    .setItems(models.toArray(new String[0]), (d, which) -> {
                                        SahraProviders.setModel(mActivity, p, models.get(which));
                                        showConnections();
                                    }));
                            });
                        } catch (Exception e) {
                            final String m = "⚠ " + e.getMessage();
                            mActivity.runOnUiThread(() -> status.setText(m));
                        }
                    }).start();
                }));
                btns.addView(smallBtn("Kullan", true, () -> {
                    save(p, key, model, url);
                    SahraProviders.setActive(mActivity, "api:" + p.id);
                    toast(p.name + " seçildi");
                    showConnections();
                }));
                android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(mActivity);
                hs.setHorizontalScrollBarEnabled(false);
                hs.addView(btns);
                card.addView(hs, matchWrap(0, dp(8), 0, 0));
                card.addView(status, matchWrap(0, dp(6), 0, 0));
            }
            list.addView(card, cardLp());
        }
    }

    private void save(SahraProviders.Provider p, EditText key, EditText model, EditText url) {
        SahraProviders.setKey(mActivity, p, key.getText().toString().trim());
        String m = model.getText().toString().trim();
        SahraProviders.setModel(mActivity, p, m.isEmpty() ? p.defModel : m);
        if (p.editUrl) {
            String u = url.getText().toString().trim();
            SahraProviders.setUrl(mActivity, p, u.isEmpty() ? p.defUrl : u);
        }
    }

    // ---------------------------------------------------------------- CLI

    private void buildCli(LinearLayout list) {
        list.addView(muted("Araçlar Termux içinde çalışır. Kur ve Çalıştır komutu Termux sekmesindeki kutuya konur; sen Gönder'e basınca çalışır.", 12), matchWrap(0, 0, 0, dp(8)));
        String active = SahraProviders.active(mActivity);
        for (final SahraProviders.Cli c : SahraProviders.CLI) {
            final boolean installed = SahraProviders.isInstalled(c);
            boolean isActive = active.equals("cli:" + c.id);
            LinearLayout card = card();
            LinearLayout head = row();
            LinearLayout names = new LinearLayout(mActivity);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(bold(c.name, 16));
            names.addView(muted(c.by, 12));
            head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(tag(isActive ? "Sohbette" : installed ? "Kurulu" : "Kurulu değil", isActive));
            card.addView(head);
            head.setOnClickListener(v -> {
                mExpanded = mExpanded.equals(c.id) ? "" : c.id;
                showConnections();
            });
            if (mExpanded.equals(c.id)) {
                TextView cmd = text(c.install, 12, SahraTheme.TEXT);
                cmd.setTypeface(Typeface.MONOSPACE);
                cmd.setPadding(dp(10), dp(8), dp(10), dp(8));
                cmd.setBackground(SahraTheme.shape(mActivity, pal().mid, pal().border, 10));
                card.addView(cmd, matchWrap(0, dp(8), 0, 0));
                final String req = SahraProviders.missingRequirement(c);
                LinearLayout btns = row();
                if (req != null) {
                    btns.addView(smallBtn("Önce " + req + " kur", false, () -> mUi.putCommand("pkg install -y " + req)));
                }
                if (!installed) {
                    btns.addView(smallBtn("Kur", false, () -> mUi.putCommand(c.install)));
                } else {
                    btns.addView(smallBtn("Çalıştır", false, () -> mUi.putCommand(c.bin)));
                    btns.addView(smallBtn("Sohbette kullan", true, () -> {
                        SahraProviders.setCliUse(mActivity, c, true);
                        SahraProviders.setActive(mActivity, "cli:" + c.id);
                        toast(c.name + " seçildi");
                        showConnections();
                    }));
                }
                card.addView(btns, matchWrap(0, dp(8), 0, 0));
            }
            list.addView(card, cardLp());
        }
    }

    // ---------------------------------------------------------------- MCP

    private void buildMcp(LinearLayout list) {
        list.addView(muted("MCP sunucuları burada kayıtlıdır ve denenebilir. Sohbetin sunucu araçlarını kendiliğinden çağırması henüz bağlı değil.", 12), matchWrap(0, 0, 0, dp(8)));
        final List<SahraProviders.Mcp> servers = SahraProviders.mcpList(mActivity);
        for (final SahraProviders.Mcp m : servers) {
            LinearLayout card = card();
            LinearLayout head = row();
            LinearLayout names = new LinearLayout(mActivity);
            names.setOrientation(LinearLayout.VERTICAL);
            names.addView(bold(m.name, 16));
            names.addView(muted(m.kind + " · " + m.addr, 12));
            head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            head.addView(tag(m.on ? "Açık" : "Kapalı", m.on));
            card.addView(head);
            final TextView status = muted("", 12);
            LinearLayout btns = row();
            btns.addView(smallBtn(m.on ? "Kapat" : "Aç", false, () -> {
                m.on = !m.on;
                SahraProviders.saveMcp(mActivity, servers);
                showConnections();
            }));
            btns.addView(smallBtn("Dene", false, () -> {
                if (m.kind.equals("http")) {
                    status.setText("Deneniyor…");
                    new Thread(() -> {
                        String r;
                        try {
                            r = SahraProviders.mcpTest(m);
                        } catch (Exception e) {
                            r = "⚠ " + e.getMessage();
                        }
                        final String out = r;
                        mActivity.runOnUiThread(() -> status.setText(out));
                    }).start();
                } else {
                    mUi.putCommand(m.addr);
                }
            }));
            btns.addView(smallBtn("Sil", false, () -> {
                servers.remove(m);
                SahraProviders.saveMcp(mActivity, servers);
                showConnections();
            }));
            card.addView(btns, matchWrap(0, dp(8), 0, 0));
            card.addView(status, matchWrap(0, dp(6), 0, 0));
            list.addView(card, cardLp());
        }

        list.addView(label("Hazır sunucular"));
        LinearLayout presets = new LinearLayout(mActivity);
        presets.setOrientation(LinearLayout.VERTICAL);
        for (final String[] p : SahraProviders.MCP_PRESETS) {
            presets.addView(item(p[0], p[1] + " · " + p[2], "Ekle", () -> {
                servers.add(new SahraProviders.Mcp(p[0], p[1], p[2], true));
                SahraProviders.saveMcp(mActivity, servers);
                showConnections();
            }));
        }
        list.addView(presets);

        list.addView(label("Özel sunucu"));
        final EditText name = field("Ad", "", false);
        final EditText addr = field(mMcpKind.equals("http") ? "https://..." : "komut (ör. npx -y paket)", "", false);
        LinearLayout kinds = row();
        kinds.addView(smallBtn(mMcpKind.equals("http") ? "● http" : "http", mMcpKind.equals("http"), () -> {
            mMcpKind = "http";
            showConnections();
        }));
        kinds.addView(smallBtn(mMcpKind.equals("stdio") ? "● stdio" : "stdio", mMcpKind.equals("stdio"), () -> {
            mMcpKind = "stdio";
            showConnections();
        }));
        list.addView(kinds, matchWrap(0, 0, 0, dp(4)));
        list.addView(name, fieldLp());
        list.addView(addr, fieldLp());
        list.addView(wideBtn("Ekle", true, () -> {
            String n = name.getText().toString().trim();
            String a = addr.getText().toString().trim();
            if (n.isEmpty() || a.isEmpty()) {
                toast("Ad ve adres gerekli");
                return;
            }
            servers.add(new SahraProviders.Mcp(n, mMcpKind, a, true));
            SahraProviders.saveMcp(mActivity, servers);
            showConnections();
        }));
    }

    // ---------------------------------------------------------------- building blocks

    private LinearLayout begin(String title) {
        mOverlay.removeAllViews();
        mOverlay.setVisibility(View.VISIBLE);
        mOverlay.setBackground(SahraTheme.background(mActivity));

        LinearLayout page = new LinearLayout(mActivity);
        page.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = row();
        bar.setPadding(dp(10), dp(10), dp(10), dp(8));
        TextView back = text("← Geri", 14, SahraTheme.TEXT);
        back.setGravity(Gravity.CENTER);
        back.setBackground(SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
        back.setOnClickListener(v -> onBack());
        bar.addView(back, new LinearLayout.LayoutParams(dp(84), dp(38)));
        TextView t = text(title, 22, SahraTheme.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(14), 0, 0, 0);
        bar.addView(t);
        page.addView(bar);

        ScrollView sv = new ScrollView(mActivity);
        mContent = new LinearLayout(mActivity);
        mContent.setOrientation(LinearLayout.VERTICAL);
        mContent.setPadding(dp(12), dp(4), dp(12), dp(16));
        sv.addView(mContent, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        mOverlay.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return mContent;
    }

    /** Back inside a page: a sub-page goes back to Ayarlar, the rest closes. */
    boolean onBack() {
        if (mPage == null) return false;
        close();
        return true;
    }

    private SahraTheme.Palette pal() {
        return SahraTheme.get(mActivity);
    }

    private int dp(float v) {
        return SahraTheme.dp(mActivity, v);
    }

    private void toast(String s) {
        android.widget.Toast.makeText(mActivity, s, android.widget.Toast.LENGTH_SHORT).show();
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(mActivity);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(mActivity);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        c.setBackground(SahraTheme.shape(mActivity, SahraTheme.withAlpha(pal().surface, 190), pal().border, 14));
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        return matchWrap(0, dp(4), 0, dp(4));
    }

    private LinearLayout.LayoutParams fieldLp() {
        return matchWrap(0, dp(6), 0, 0);
    }

    private LinearLayout.LayoutParams matchWrap(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(l, t, r, b);
        return lp;
    }

    private TextView text(String s, float sp, int color) {
        TextView t = new TextView(mActivity);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private TextView bold(String s, float sp) {
        TextView t = text(s, sp, SahraTheme.TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView muted(String s, float sp) {
        return text(s, sp, SahraTheme.MUTED);
    }

    private TextView label(String s) {
        TextView t = text(s.toUpperCase(), 12, SahraTheme.MUTED);
        t.setPadding(dp(4), dp(16), 0, dp(6));
        return t;
    }

    private TextView tag(String s, boolean on) {
        TextView t = text(s, 11, SahraTheme.TEXT);
        t.setPadding(dp(10), dp(4), dp(10), dp(4));
        t.setBackground(on ? SahraTheme.accent(mActivity, 10) : SahraTheme.shape(mActivity, pal().mid, pal().border, 10));
        return t;
    }

    private TextView smallBtn(String s, boolean primary, Runnable r) {
        TextView t = text(s, 13, SahraTheme.TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), 0, dp(14), 0);
        t.setClickable(true);
        t.setBackground(primary ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.setMargins(0, 0, dp(6), 0);
        t.setLayoutParams(lp);
        return t;
    }

    /** A full-width action button with a proper height (used under forms). */
    private TextView wideBtn(String s, boolean primary, Runnable r) {
        TextView t = text(s, 14, SahraTheme.TEXT);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setBackground(primary ? SahraTheme.accent(mActivity, 12) : SahraTheme.shape(mActivity, pal().surface, pal().border, 12));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        lp.setMargins(0, dp(10), 0, dp(24));
        t.setLayoutParams(lp);
        return t;
    }

    private EditText field(String hint, String value, boolean secret) {
        EditText e = new EditText(mActivity);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextSize(14);
        e.setTextColor(SahraTheme.TEXT);
        e.setHintTextColor(0x80FFFFFF);
        e.setPadding(dp(12), 0, dp(12), 0);
        e.setMinHeight(dp(42));
        e.setBackground(SahraTheme.shape(mActivity, pal().mid, pal().border, 10));
        e.setInputType(secret ? (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD)
            : (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI));
        return e;
    }

    /** A settings-style row: title, description and an optional action button. */
    private View item(String title, String desc, String action, Runnable r) {
        LinearLayout c = card();
        LinearLayout h = row();
        LinearLayout names = new LinearLayout(mActivity);
        names.setOrientation(LinearLayout.VERTICAL);
        if (!title.isEmpty()) names.addView(bold(title, 15));
        names.addView(muted(desc, 12));
        h.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            if (r != null) h.addView(smallBtn(action, false, r)); else h.addView(tag(action, false));
        }
        c.addView(h);
        LinearLayout.LayoutParams lp = cardLp();
        c.setLayoutParams(lp);
        return c;
    }
}
