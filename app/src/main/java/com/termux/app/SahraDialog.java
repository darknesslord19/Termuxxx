package com.termux.app;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Dialogs in the Sahra theme (dark card, accent buttons). */
public final class SahraDialog {

    public interface TextCallback {
        void onText(String text);
    }

    private SahraDialog() {
    }

    public static AlertDialog.Builder builder(Context c) {
        return new AlertDialog.Builder(c, android.R.style.Theme_DeviceDefault_Dialog_Alert);
    }

    /** Shows the dialog and paints it with the current theme. */
    public static AlertDialog show(AlertDialog.Builder b) {
        AlertDialog d = b.create();
        d.setOnShowListener(x -> style(d));
        d.show();
        return d;
    }

    private static void style(AlertDialog d) {
        Context c = d.getContext();
        SahraTheme.Palette p = SahraTheme.get(c);
        if (d.getWindow() != null) {
            d.getWindow().setBackgroundDrawable(SahraTheme.shape(c, SahraTheme.blend(p.mid, p.surface, 0.6f), p.border, 18));
        }
        int[] btns = {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL};
        for (int id : btns) {
            TextView t = d.getButton(id);
            if (t != null) t.setTextColor(SahraTheme.blend(p.accL, android.graphics.Color.WHITE, 0.35f));
        }
        int titleId = c.getResources().getIdentifier("alertTitle", "id", "android");
        TextView title = titleId != 0 ? (TextView) d.findViewById(titleId) : null;
        if (title != null) title.setTextColor(SahraTheme.TEXT);
        TextView msg = (TextView) d.findViewById(android.R.id.message);
        if (msg != null) msg.setTextColor(SahraTheme.MUTED);
    }

    public static void input(Context c, String title, String initial, String okLabel, TextCallback cb) {
        final EditText e = new EditText(c);
        e.setText(initial == null ? "" : initial);
        e.setSingleLine(true);
        e.setTextColor(SahraTheme.TEXT);
        e.setHintTextColor(0x80FFFFFF);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        int pad = SahraTheme.dp(c, 12);
        e.setPadding(pad, 0, pad, 0);
        e.setMinHeight(SahraTheme.dp(c, 44));
        SahraTheme.Palette p = SahraTheme.get(c);
        e.setBackground(SahraTheme.shape(c, p.mid, p.border, 10));
        FrameLayout box = new FrameLayout(c);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int m = SahraTheme.dp(c, 20);
        lp.setMargins(m, SahraTheme.dp(c, 8), m, 0);
        box.addView(e, lp);
        AlertDialog d = show(builder(c).setTitle(title).setView(box)
            .setPositiveButton(okLabel, (dd, w) -> cb.onText(e.getText().toString()))
            .setNegativeButton("İptal", null));
        e.requestFocus();
        if (d.getWindow() != null) d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        e.setSelection(e.getText().length());
    }

    /** A rounded panel that slides up from the bottom (a "drawer"), with a title and a scrolling body. */
    public static com.google.android.material.bottomsheet.BottomSheetDialog sheet(Context c, String title, android.view.View body) {
        final com.google.android.material.bottomsheet.BottomSheetDialog d = new com.google.android.material.bottomsheet.BottomSheetDialog(c);
        SahraTheme.Palette p = SahraTheme.get(c);
        android.widget.LinearLayout root = new android.widget.LinearLayout(c);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(SahraTheme.blend(p.mid, p.surface, 0.5f));
        bg.setStroke(SahraTheme.dp(c, 1), p.border);
        float r = SahraTheme.dp(c, 24);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(bg);
        int pad = SahraTheme.dp(c, 16);
        root.setPadding(pad, SahraTheme.dp(c, 10), pad, pad);

        android.view.View handle = new android.view.View(c);
        android.graphics.drawable.GradientDrawable hb = new android.graphics.drawable.GradientDrawable();
        hb.setColor(p.border);
        hb.setCornerRadius(SahraTheme.dp(c, 3));
        handle.setBackground(hb);
        android.widget.LinearLayout.LayoutParams hl = new android.widget.LinearLayout.LayoutParams(SahraTheme.dp(c, 40), SahraTheme.dp(c, 4));
        hl.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        root.addView(handle, hl);

        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(18f);
        t.setTextColor(SahraTheme.TEXT);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(SahraTheme.dp(c, 4), SahraTheme.dp(c, 12), 0, SahraTheme.dp(c, 8));
        root.addView(t);

        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setNestedScrollingEnabled(true);
        sv.addView(body);
        int h = "compact".equals(body.getTag()) ? ViewGroup.LayoutParams.WRAP_CONTENT
            : (int) (c.getResources().getDisplayMetrics().heightPixels * 0.62f);
        root.addView(sv, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));

        d.setContentView(root);
        d.setOnShowListener(x -> {
            android.view.View sh = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sh != null) {
                sh.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                com.google.android.material.bottomsheet.BottomSheetBehavior<android.view.View> b =
                    com.google.android.material.bottomsheet.BottomSheetBehavior.from(sh);
                b.setSkipCollapsed(true);
                b.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
            }
        });
        d.show();
        return d;
    }

    public interface FileAction {
        void on(String action, String name);
    }

    /** The "file received" dialog: name field plus Save / Edit / Run / Open folder / Cancel. */
    public static void fileSave(Context c, String folder, String name, boolean runnable, FileAction cb) {
        SahraTheme.Palette p = SahraTheme.get(c);
        android.widget.LinearLayout box = new android.widget.LinearLayout(c);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        int m = SahraTheme.dp(c, 20);
        box.setPadding(m, SahraTheme.dp(c, 6), m, SahraTheme.dp(c, 4));

        final EditText e = new EditText(c);
        e.setText(name == null ? "" : name);
        e.setSingleLine(true);
        e.setTextColor(SahraTheme.TEXT);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setPadding(SahraTheme.dp(c, 12), 0, SahraTheme.dp(c, 12), 0);
        e.setMinHeight(SahraTheme.dp(c, 44));
        e.setBackground(SahraTheme.shape(c, p.mid, p.border, 10));
        box.addView(e, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog[] d = new AlertDialog[1];
        String[][] acts = runnable
            ? new String[][]{{"run", "Kaydet ve çalıştır"}, {"edit", "Düzenle"}, {"save", "Sadece kaydet"}, {"open", "Klasörü aç"}}
            : new String[][]{{"edit", "Düzenle"}, {"save", "Sadece kaydet"}, {"open", "Klasörü aç"}};
        for (final String[] a : acts) {
            TextView b = new TextView(c);
            b.setText(a[1]);
            b.setTextSize(14f);
            b.setTextColor(SahraTheme.TEXT);
            b.setGravity(android.view.Gravity.CENTER);
            b.setBackground(a[0].equals(acts[0][0]) ? SahraTheme.accent(c, 12) : SahraTheme.shape(c, p.surface, p.border, 12));
            b.setOnClickListener(v -> {
                d[0].dismiss();
                cb.on(a[0], e.getText().toString().trim());
            });
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, SahraTheme.dp(c, 44));
            lp.setMargins(0, SahraTheme.dp(c, 8), 0, 0);
            box.addView(b, lp);
        }
        d[0] = show(builder(c).setTitle("Dosya kaydet · " + folder).setView(box)
            .setNegativeButton("İptal", (dd, w) -> cb.on("cancel", ""))
            .setOnCancelListener(dd -> cb.on("cancel", "")));
    }

    public static final class Row {
        final String title;
        final String sub;
        final boolean danger;
        final boolean enabled;
        final Boolean checked;
        final Runnable action;

        public Row(String title, String sub, boolean danger, boolean enabled, Boolean checked, Runnable action) {
            this.title = title;
            this.sub = sub;
            this.danger = danger;
            this.enabled = enabled;
            this.checked = checked;
            this.action = action;
        }
    }

    /** A drawer with a list of actions, each with a title and a small description. */
    public static com.google.android.material.bottomsheet.BottomSheetDialog menuSheet(Context c, String title, java.util.List<Row> rows) {
        SahraTheme.Palette p = SahraTheme.get(c);
        android.widget.LinearLayout col = new android.widget.LinearLayout(c);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        final com.google.android.material.bottomsheet.BottomSheetDialog[] d = new com.google.android.material.bottomsheet.BottomSheetDialog[1];
        for (final Row r : rows) {
            android.widget.LinearLayout card = new android.widget.LinearLayout(c);
            card.setOrientation(android.widget.LinearLayout.VERTICAL);
            card.setPadding(SahraTheme.dp(c, 16), SahraTheme.dp(c, 11), SahraTheme.dp(c, 16), SahraTheme.dp(c, 11));
            card.setBackground(SahraTheme.shape(c, p.surface, r.danger ? 0xFF8E2B2B : p.border, 14));
            TextView t = new TextView(c);
            t.setText((r.checked != null ? (r.checked ? "☑  " : "☐  ") : "") + r.title);
            t.setTextSize(15f);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setTextColor(r.danger ? 0xFFFF8A80 : SahraTheme.TEXT);
            card.addView(t);
            if (r.sub != null && !r.sub.isEmpty()) {
                TextView s = new TextView(c);
                s.setText(r.sub);
                s.setTextSize(12f);
                s.setTextColor(SahraTheme.MUTED);
                card.addView(s);
            }
            card.setAlpha(r.enabled ? 1f : 0.4f);
            if (r.enabled) {
                card.setOnClickListener(v -> {
                    r.action.run();
                    d[0].dismiss();
                });
            }
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(SahraTheme.dp(c, 2), SahraTheme.dp(c, 4), SahraTheme.dp(c, 2), SahraTheme.dp(c, 4));
            col.addView(card, lp);
        }
        d[0] = sheet(c, title, col);
        return d[0];
    }

    public static void confirm(Context c, String title, String message, String okLabel, Runnable yes) {
        show(builder(c).setTitle(title).setMessage(message)
            .setPositiveButton(okLabel, (d, w) -> yes.run())
            .setNegativeButton("Vazgeç", null));
    }
}
