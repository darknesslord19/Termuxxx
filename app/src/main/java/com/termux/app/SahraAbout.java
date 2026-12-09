package com.termux.app;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Full-screen "Geliştirici" page (Dark Skull design), rendered from bundled assets. */
public final class SahraAbout {

    private SahraAbout() {
    }

    public static void show(final Context c) {
        final Dialog d = new Dialog(c, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        WebView w = new WebView(c);
        w.setBackgroundColor(Color.parseColor("#0a0807"));
        w.getSettings().setJavaScriptEnabled(false);
        w.getSettings().setAllowFileAccess(true);
        w.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                String u = r.getUrl().toString();
                if (u.startsWith("sahra://close")) {
                    d.dismiss();
                } else if (u.startsWith("http")) {
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        c.startActivity(i);
                    } catch (Exception ignored) {
                    }
                }
                return true;
            }
        });
        w.loadUrl("file:///android_asset/sahra/about/index.html");
        d.setContentView(w, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        d.setOnKeyListener((dlg, code, ev) -> {
            if (code == android.view.KeyEvent.KEYCODE_BACK && ev.getAction() == android.view.KeyEvent.ACTION_UP) {
                dlg.dismiss();
                return true;
            }
            return false;
        });
        d.show();
    }
}
