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

    public static void confirm(Context c, String title, String message, String okLabel, Runnable yes) {
        show(builder(c).setTitle(title).setMessage(message)
            .setPositiveButton(okLabel, (d, w) -> yes.run())
            .setNegativeButton("Vazgeç", null));
    }
}
