package com.termux.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.shared.shell.ShellUtils;
import com.termux.terminal.TerminalSession;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Opens a link or local address (like http://127.0.0.1:8765) in a themed browser inside the app. */
final class SahraBrowser {

    private static final Pattern URL = Pattern.compile(
        "(?i)(https?://[^\\s\"'<>`|]+|(?:localhost|127\\.0\\.0\\.1|0\\.0\\.0\\.0|\\[::1\\])(?::\\d{2,5})?(?:/[^\\s\"'<>`|]*)?)");

    static String normalize(String u) {
        u = u.trim().replaceAll("[.,;:)\\]}]+$", "");
        if (u.isEmpty()) return u;
        if (!u.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) u = "http://" + u;
        return u.replace("://0.0.0.0", "://127.0.0.1");
    }

    static List<String> find(String text) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (text != null) {
            Matcher m = URL.matcher(text);
            while (m.find()) {
                String u = normalize(m.group());
                if (u.length() > 8) set.add(u);
            }
        }
        List<String> out = new ArrayList<>(set);
        java.util.Collections.reverse(out); // latest first
        return out;
    }

    /** Selected text first, then links on screen; asks when there are several, offers typing when none. */
    static void openFromTerminal(final Activity a, String selected, TerminalSession session, final boolean external) {
        List<String> found = find(selected);
        if (found.isEmpty() && session != null) {
            try {
                found = find(ShellUtils.getTerminalSessionTranscriptText(session, true, true));
            } catch (Exception ignored) {
            }
        }
        if (found.size() == 1) {
            go(a, found.get(0), external);
        } else if (found.isEmpty()) {
            SahraDialog.input(a, "Açılacak adres (örn. 127.0.0.1:8765)", "127.0.0.1:", "Aç", v -> {
                String u = normalize(v);
                if (u.length() > 8) go(a, u, external);
            });
        } else {
            List<SahraDialog.Row> rows = new ArrayList<>();
            for (final String u : found.subList(0, Math.min(found.size(), 12))) {
                rows.add(new SahraDialog.Row(u, external ? "Dış tarayıcıda aç" : "Uygulama içinde aç", false, true, null, () -> go(a, u, external)));
            }
            SahraDialog.menuSheet(a, "Hangi adres?", rows);
        }
    }

    static void go(Activity a, String url, boolean external) {
        if (!external) {
            open(a, url);
            return;
        }
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(a, "Dış tarayıcı bulunamadı", Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "ClickableViewAccessibility"})
    static void open(final Activity a, String url) {
        final SahraTheme.Palette p = SahraTheme.get(a);
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(p.bottom));
            w.setStatusBarColor(p.status);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(p.bottom);

        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(p.top);
        int pad = SahraTheme.dp(a, 6);
        bar.setPadding(pad, pad, pad, pad);

        final WebView web = new WebView(a);
        final EditText addr = new EditText(a);
        final ProgressBar prog = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        prog.setMax(100);

        bar.addView(barBtn(a, p, "←", () -> {
            if (web.canGoBack()) web.goBack();
        }));
        addr.setSingleLine(true);
        addr.setTextSize(13f);
        addr.setTextColor(SahraTheme.TEXT);
        addr.setText(url);
        addr.setSelectAllOnFocus(true);
        addr.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        addr.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        addr.setPadding(SahraTheme.dp(a, 12), 0, SahraTheme.dp(a, 12), 0);
        addr.setBackground(SahraTheme.shape(a, p.surface, p.border, 12));
        addr.setOnEditorActionListener((v, id, e) -> {
            web.loadUrl(normalize(addr.getText().toString()));
            web.requestFocus();
            return true;
        });
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, SahraTheme.dp(a, 40), 1);
        al.setMargins(SahraTheme.dp(a, 4), 0, SahraTheme.dp(a, 4), 0);
        bar.addView(addr, al);
        bar.addView(barBtn(a, p, "⟳", web::reload));
        bar.addView(barBtn(a, p, "↗", () -> {
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(web.getUrl() == null ? "about:blank" : web.getUrl())));
            } catch (Exception e) {
                Toast.makeText(a, "Dış tarayıcı bulunamadı", Toast.LENGTH_SHORT).show();
            }
        }));
        bar.addView(barBtn(a, p, "✕", d::dismiss));
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(prog, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, SahraTheme.dp(a, 3)));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        web.setBackgroundColor(Color.WHITE);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String sch = r.getUrl().getScheme();
                if (sch != null && (sch.equals("http") || sch.equals("https"))) return false;
                try {
                    a.startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageStarted(WebView v, String u, Bitmap f) {
                if (!addr.hasFocus()) addr.setText(u);
            }

            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) {
                    String html = "<meta name=viewport content='width=device-width'><body style='font-family:sans-serif;padding:24px;background:#111;color:#eee'>"
                        + "<h3>Sayfa açılamadı</h3><p>" + android.text.TextUtils.htmlEncode(r.getUrl().toString()) + "</p>"
                        + "<p>" + android.text.TextUtils.htmlEncode(String.valueOf(e.getDescription())) + "</p>"
                        + "<p>Sunucu çalışıyor mu? Termux'ta programın açık olduğundan ve portun doğru olduğundan emin ol.</p>";
                    v.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int n) {
                prog.setProgress(n);
                prog.setVisibility(n >= 100 ? View.INVISIBLE : View.VISIBLE);
            }
        });
        web.setDownloadListener((u, ua, cd, mime, len) -> {
            try {
                a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
            } catch (Exception ignored) {
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        d.setContentView(root);
        d.setOnKeyListener((di, code, ev) -> {
            if (code == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                if (web.canGoBack()) web.goBack();
                else d.dismiss();
                return true;
            }
            return false;
        });
        d.setOnDismissListener(x -> {
            web.stopLoading();
            web.destroy();
        });
        d.show();
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        web.loadUrl(url);
    }

    private static TextView barBtn(Activity a, SahraTheme.Palette p, String glyph, final Runnable r) {
        TextView t = new TextView(a);
        t.setText(glyph);
        t.setTextSize(18f);
        t.setGravity(Gravity.CENTER);
        t.setTextColor(SahraTheme.TEXT);
        t.setBackground(SahraTheme.shape(a, p.surface, p.border, 12));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(SahraTheme.dp(a, 40), SahraTheme.dp(a, 40));
        lp.setMargins(SahraTheme.dp(a, 2), 0, SahraTheme.dp(a, 2), 0);
        t.setLayoutParams(lp);
        return t;
    }
}
