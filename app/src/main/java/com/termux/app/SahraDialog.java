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
        sv.addView(body);
        int h = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.62f);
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

    public static void confirm(Context c, String title, String message, String okLabel, Runnable yes) {
        show(builder(c).setTitle(title).setMessage(message)
            .setPositiveButton(okLabel, (d, w) -> yes.run())
            .setNegativeButton("Vazgeç", null));
    }
}
