package com.termux.app;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Environment;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.termux.R;
import com.termux.app.terminal.TermuxTerminalSessionActivityClient;
import com.termux.app.terminal.TermuxTerminalViewClient;
import com.termux.shared.termux.TermuxConstants;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Sahra user interface: a header, three tabs (Sahra chat, IDE terminal, Files) and a
 * rounded bottom navigation, all drawn over the Termux terminal view.
 */
public class SahraUi {

    private static final int TAB_SAHRA = 0;
    private static final int TAB_IDE = 1;
    private static final int TAB_FILES = 2;

    private static final String PREFS = "sahra_prefs";
    private static final String DEFAULT_MODEL = "gemini-2.5-flash";
    private static final String SYSTEM_PROMPT =
        "Sen Sahra'sın, Android üzerinde çalışan bir terminal (IDE) asistanısın. "
            + "Kullanıcıya Türkçe, kısa ve net yanıt ver. Komut önerirken her komutu ayrı bir ``` kod bloğunda ver. "
            + "Hiçbir komut otomatik çalıştırılmaz, kullanıcı kendisi çalıştırır.";

    private static final String[] THEME_NAMES = {
        "Mor", "Kırmızı", "Yeşil", "Mavi", "Turuncu", "Deve tüyü", "Dark Black", "Gri"};
    private static final int[] THEME_ACCENTS = {
        0xFF8E5CC6, 0xFFE53935, 0xFF43A047, 0xFF1E88E5, 0xFFFB8C00, 0xFFC19A6B, 0xFF616161, 0xFF9E9E9E};
    private static final float[] THEME_SAT = {0.55f, 0.65f, 0.60f, 0.60f, 0.60f, 0.50f, 0f, 0f};
    private static final float[] THEME_DARK = {1f, 1f, 1f, 1f, 1f, 1f, 0.35f, 0.8f};

    private static final String[][] KEYS = {
        {"esc", "\u001b"}, {"tab", "\t"}, {"^C", "\u0003"}, {"^D", "\u0004"},
        {"↑", "\u001b[A"}, {"↓", "\u001b[B"}, {"←", "\u001b[D"}, {"→", "\u001b[C"},
        {"home", "\u001b[H"}, {"end", "\u001b[F"}, {"pgup", "\u001b[5~"}, {"pgdn", "\u001b[6~"}};

    private static final class Palette {
        int top, mid, bottom, surface, border, status, accL, accR, accStroke;
    }

    private final TermuxActivity mActivity;
    private final float mDensity;
    private final SharedPreferences mPrefs;

    private int mTab = TAB_IDE;
    private int mThemeIndex;
    private Palette mPal;
    private boolean mFullscreen;
    private float mChatSp = 14f;
    private float mFilesSp = 15f;

    private View mRoot;
    private View mHeader;
    private View mNav;
    private View mTerminalCard;
    private View mIdePanel;
    private View mChatPanel;
    private View mFilesPanel;
    private TextView mTitle;
    private TextView[] mNavButtons;
    private final List<TextView> mPills = new ArrayList<>();
    private final List<TextView> mAccentButtons = new ArrayList<>();
    private final List<EditText> mInputs = new ArrayList<>();

    private EditText mIdeCommand;
    private LinearLayout mChatMessages;
    private ScrollView mChatScroll;
    private EditText mChatInput;
    private final List<TextView> mBubbles = new ArrayList<>();
    private final List<String[]> mHistory = new ArrayList<>();
    private boolean mWaiting;

    private ListView mFilesList;
    private FileAdapter mFileAdapter;
    private File mDir;
    private final List<File> mFiles = new ArrayList<>();

    public SahraUi(TermuxActivity activity) {
        mActivity = activity;
        mDensity = activity.getResources().getDisplayMetrics().density;
        mPrefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public void init() {
        mThemeIndex = mPrefs.getInt("theme", 0);
        if (mThemeIndex < 0 || mThemeIndex >= THEME_NAMES.length) mThemeIndex = 0;
        mPal = buildPalette(mThemeIndex);

        mRoot = mActivity.findViewById(R.id.activity_termux_root_view);
        mHeader = mActivity.findViewById(R.id.sahra_header);
        mNav = mActivity.findViewById(R.id.sahra_bottom_nav);
        mTerminalCard = mActivity.findViewById(R.id.terminal_card);
        mIdePanel = mActivity.findViewById(R.id.ide_panel);
        mChatPanel = mActivity.findViewById(R.id.chat_panel);
        mFilesPanel = mActivity.findViewById(R.id.files_panel);
        mTitle = (TextView) mActivity.findViewById(R.id.sahra_title);
        mIdeCommand = (EditText) mActivity.findViewById(R.id.ide_command);
        mChatInput = (EditText) mActivity.findViewById(R.id.chat_input);
        mChatMessages = (LinearLayout) mActivity.findViewById(R.id.chat_messages);
        mChatScroll = (ScrollView) mActivity.findViewById(R.id.chat_scroll);
        mFilesList = (ListView) mActivity.findViewById(R.id.files_list);

        int[] pillIds = {R.id.btn_theme, R.id.btn_font_minus, R.id.btn_font_plus, R.id.btn_refresh,
            R.id.ide_add, R.id.ide_close, R.id.ide_full, R.id.chat_clear,
            R.id.files_home, R.id.files_up, R.id.files_phone};
        for (int id : pillIds) mPills.add((TextView) mActivity.findViewById(id));
        int[] accentIds = {R.id.ide_send, R.id.chat_send, R.id.files_open_terminal};
        for (int id : accentIds) mAccentButtons.add((TextView) mActivity.findViewById(id));
        mInputs.add(mIdeCommand);
        mInputs.add(mChatInput);

        mNavButtons = new TextView[]{
            (TextView) mActivity.findViewById(R.id.nav_sahra),
            (TextView) mActivity.findViewById(R.id.nav_ide),
            (TextView) mActivity.findViewById(R.id.nav_files)};

        setupKeys();
        setupClicks();

        File home = new File(TermuxConstants.TERMUX_HOME_DIR_PATH);
        mDir = home.isDirectory() ? home : mActivity.getFilesDir();
        mFileAdapter = new FileAdapter(mActivity, mFiles);
        mFilesList.setAdapter(mFileAdapter);
        mFilesList.setOnItemClickListener((parent, view, position, id) -> {
            File f = mFiles.get(position);
            if (f.isDirectory()) loadDir(f);
            else toast(f.getName());
        });

        addBubble("✦ Sahra hazır. Sorunu yaz. Önerdiği hiçbir komut kendiliğinden çalışmaz.", false);

        applyTheme();
        showTab(TAB_IDE);
    }

    // ---------------------------------------------------------------- setup

    private void setupKeys() {
        LinearLayout keys = (LinearLayout) mActivity.findViewById(R.id.ide_keys);
        for (final String[] k : KEYS) {
            TextView t = new TextView(mActivity);
            t.setText(k[0]);
            t.setTextColor(0xFFF3EEFA);
            t.setTextSize(14f);
            t.setGravity(Gravity.CENTER);
            t.setClickable(true);
            t.setFocusable(true);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setOnClickListener(v -> writeToSession(k[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38));
            lp.setMargins(dp(3), 0, dp(3), 0);
            keys.addView(t, lp);
            mPills.add(t);
        }
    }

    private void setupClicks() {
        click(R.id.nav_sahra, () -> showTab(TAB_SAHRA));
        click(R.id.nav_ide, () -> showTab(TAB_IDE));
        click(R.id.nav_files, () -> showTab(TAB_FILES));

        click(R.id.btn_theme, this::showThemeDialog);
        click(R.id.btn_font_minus, () -> changeFont(false));
        click(R.id.btn_font_plus, () -> changeFont(true));
        click(R.id.btn_refresh, this::refresh);

        click(R.id.ide_add, () -> {
            TermuxTerminalSessionActivityClient c = mActivity.getTermuxTerminalSessionClient();
            if (c != null) c.addNewSession(false, null);
            else toast("Terminal henüz hazır değil");
        });
        click(R.id.ide_close, () -> {
            TerminalSession s = mActivity.getCurrentSession();
            if (s != null) s.finishIfRunning();
        });
        click(R.id.ide_full, () -> {
            mFullscreen = !mFullscreen;
            mHeader.setVisibility(mFullscreen ? View.GONE : View.VISIBLE);
            mNav.setVisibility(mFullscreen ? View.GONE : View.VISIBLE);
        });
        click(R.id.ide_send, this::sendCommand);
        mIdeCommand.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCommand();
                return true;
            }
            return false;
        });

        click(R.id.chat_send, this::sendChat);
        mActivity.findViewById(R.id.chat_send).setOnLongClickListener(v -> {
            showKeyDialog();
            return true;
        });
        click(R.id.chat_clear, () -> {
            mHistory.clear();
            mChatMessages.removeAllViews();
            mBubbles.clear();
            addBubble("✦ Sohbet temizlendi.", false);
        });

        click(R.id.files_home, () -> {
            File home = new File(TermuxConstants.TERMUX_HOME_DIR_PATH);
            loadDir(home.isDirectory() ? home : mActivity.getFilesDir());
        });
        click(R.id.files_up, () -> {
            File parent = mDir.getParentFile();
            if (parent != null) loadDir(parent);
        });
        click(R.id.files_phone, () -> loadDir(Environment.getExternalStorageDirectory()));
        click(R.id.files_open_terminal, () -> {
            String path = mDir.getAbsolutePath().replace("'", "'\\''");
            if (writeToSession("cd '" + path + "'\r")) showTab(TAB_IDE);
        });
    }

    private void click(int id, Runnable r) {
        mActivity.findViewById(id).setOnClickListener(v -> r.run());
    }

    // ---------------------------------------------------------------- tabs

    private void showTab(int tab) {
        mTab = tab;
        mIdePanel.setVisibility(tab == TAB_IDE ? View.VISIBLE : View.GONE);
        mChatPanel.setVisibility(tab == TAB_SAHRA ? View.VISIBLE : View.GONE);
        mFilesPanel.setVisibility(tab == TAB_FILES ? View.VISIBLE : View.GONE);
        mTitle.setText(tab == TAB_SAHRA ? "Sahra" : tab == TAB_IDE ? "IDE" : "Dosyalar");
        if (tab == TAB_FILES) loadDir(mDir);
        if (tab != TAB_IDE && mFullscreen) {
            mFullscreen = false;
            mHeader.setVisibility(View.VISIBLE);
            mNav.setVisibility(View.VISIBLE);
        }
        InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(mRoot.getWindowToken(), 0);
        updateNav();
    }

    private void updateNav() {
        for (int i = 0; i < mNavButtons.length; i++) {
            mNavButtons[i].setBackground(i == mTab ? accent(14) : shape(mPal.surface, mPal.border, 14));
        }
    }

    private void refresh() {
        if (mTab == TAB_IDE) {
            TerminalView tv = mActivity.getTerminalView();
            if (tv != null) tv.onScreenUpdated();
        } else if (mTab == TAB_FILES) {
            loadDir(mDir);
        } else {
            mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private void changeFont(boolean increase) {
        float delta = increase ? 1f : -1f;
        if (mTab == TAB_IDE) {
            TermuxTerminalViewClient c = mActivity.getTermuxTerminalViewClient();
            if (c != null && mActivity.getTerminalView() != null) c.changeFontSize(increase);
        } else if (mTab == TAB_SAHRA) {
            mChatSp = Math.max(11f, Math.min(30f, mChatSp + delta));
            for (TextView b : mBubbles) b.setTextSize(mChatSp);
        } else {
            mFilesSp = Math.max(12f, Math.min(30f, mFilesSp + delta));
            mFileAdapter.notifyDataSetChanged();
        }
    }

    // ---------------------------------------------------------------- IDE

    private boolean writeToSession(String text) {
        TerminalSession s = mActivity.getCurrentSession();
        if (s == null) {
            toast("Terminal oturumu yok");
            return false;
        }
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        s.write(b, 0, b.length);
        return true;
    }

    private void sendCommand() {
        String cmd = mIdeCommand.getText().toString();
        if (writeToSession(cmd + "\r")) mIdeCommand.setText("");
    }

    // ---------------------------------------------------------------- chat

    private void addBubble(String text, boolean user) {
        TextView t = new TextView(mActivity);
        t.setText(text);
        t.setTextColor(0xFFF3EEFA);
        t.setTextSize(mChatSp);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setTag(Boolean.valueOf(user));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), 0, dp(6));
        if (user) lp.setMarginStart(dp(40)); else lp.setMarginEnd(dp(24));
        t.setOnLongClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Sahra", ((TextView) v).getText()));
            toast("Kopyalandı");
            return true;
        });
        if (!user) {
            t.setOnClickListener(v -> {
                Matcher m = Pattern.compile("```[a-zA-Z]*\\n?([\\s\\S]*?)```").matcher(((TextView) v).getText());
                if (m.find()) {
                    mIdeCommand.setText(m.group(1).trim());
                    showTab(TAB_IDE);
                    toast("Komut kutuya konuldu, çalıştırılmadı");
                }
            });
        }
        mChatMessages.addView(t, lp);
        mBubbles.add(t);
        styleBubble(t);
        mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void styleBubble(TextView t) {
        boolean user = Boolean.TRUE.equals(t.getTag());
        t.setBackground(user ? accent(14) : shape(withAlpha(mPal.surface, 170), mPal.border, 14));
    }

    private void sendChat() {
        String text = mChatInput.getText().toString().trim();
        if (text.isEmpty() || mWaiting) return;
        final String key = mPrefs.getString("gemini_key", "");
        if (key.isEmpty()) {
            showKeyDialog();
            return;
        }
        final String model = mPrefs.getString("gemini_model", DEFAULT_MODEL);
        mChatInput.setText("");
        addBubble(text, true);
        mHistory.add(new String[]{"user", text});
        addBubble("…", false);
        final TextView pending = mBubbles.get(mBubbles.size() - 1);
        final List<String[]> snapshot = new ArrayList<>(mHistory);
        mWaiting = true;
        new Thread(() -> {
            String answer;
            boolean ok = true;
            try {
                answer = callGemini(key, model, snapshot);
            } catch (Exception e) {
                ok = false;
                answer = "⚠ " + e.getMessage();
            }
            final String finalAnswer = answer;
            final boolean finalOk = ok;
            mActivity.runOnUiThread(() -> {
                mWaiting = false;
                pending.setText(finalAnswer);
                if (finalOk) mHistory.add(new String[]{"model", finalAnswer});
                else if (!mHistory.isEmpty()) mHistory.remove(mHistory.size() - 1);
                mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
            });
        }).start();
    }

    private String callGemini(String key, String model, List<String[]> history) throws Exception {
        JSONObject body = new JSONObject();
        JSONArray contents = new JSONArray();
        for (String[] m : history) {
            JSONObject c = new JSONObject();
            c.put("role", m[0]);
            c.put("parts", new JSONArray().put(new JSONObject().put("text", m[1])));
            contents.put(c);
        }
        body.put("contents", contents);
        body.put("systemInstruction", new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text", SYSTEM_PROMPT))));

        URL url = new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent");
        HttpURLConnection con = (HttpURLConnection) url.openConnection();
        try {
            con.setRequestMethod("POST");
            con.setConnectTimeout(15000);
            con.setReadTimeout(60000);
            con.setRequestProperty("Content-Type", "application/json");
            con.setRequestProperty("x-goog-api-key", key);
            con.setDoOutput(true);
            OutputStream os = con.getOutputStream();
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            os.close();

            int code = con.getResponseCode();
            InputStream is = code >= 400 ? con.getErrorStream() : con.getInputStream();
            String resp = readAll(is);
            if (code >= 400) {
                String msg = resp;
                try {
                    msg = new JSONObject(resp).getJSONObject("error").getString("message");
                } catch (Exception ignored) {
                }
                throw new Exception("HTTP " + code + ": " + msg);
            }
            JSONArray parts = new JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                .getJSONObject("content").getJSONArray("parts");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text", ""));
            String out = sb.toString().trim();
            return out.isEmpty() ? "(boş yanıt)" : out;
        } finally {
            con.disconnect();
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close();
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }

    private void showKeyDialog() {
        LinearLayout box = new LinearLayout(mActivity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText key = new EditText(mActivity);
        key.setHint("Gemini API anahtarı");
        key.setSingleLine(true);
        key.setText(mPrefs.getString("gemini_key", ""));
        final EditText model = new EditText(mActivity);
        model.setHint("Model");
        model.setSingleLine(true);
        model.setText(mPrefs.getString("gemini_model", DEFAULT_MODEL));
        box.addView(key);
        box.addView(model);
        new AlertDialog.Builder(mActivity)
            .setTitle("Gemini ayarları")
            .setView(box)
            .setPositiveButton("Kaydet", (d, w) -> {
                String m = model.getText().toString().trim();
                mPrefs.edit()
                    .putString("gemini_key", key.getText().toString().trim())
                    .putString("gemini_model", m.isEmpty() ? DEFAULT_MODEL : m)
                    .apply();
            })
            .setNegativeButton("İptal", null)
            .show();
    }

    // ---------------------------------------------------------------- files

    private void loadDir(File dir) {
        mDir = dir;
        File[] list = dir.listFiles();
        mFiles.clear();
        if (list == null) {
            toast("Klasör okunamadı");
            String path = dir.getAbsolutePath();
            if (path.startsWith("/storage") || path.startsWith("/sdcard")) {
                mActivity.requestStoragePermission(false);
            }
        } else {
            List<File> sorted = new ArrayList<>(Arrays.asList(list));
            Collections.sort(sorted, (a, b) -> {
                if (a.isDirectory() != b.isDirectory()) return a.isDirectory() ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            });
            mFiles.addAll(sorted);
        }
        mFileAdapter.notifyDataSetChanged();
        mFilesList.setSelection(0);
    }

    private final class FileAdapter extends ArrayAdapter<File> {
        private final SimpleDateFormat mFormat = new SimpleDateFormat("yy-MM-dd HH:mm", Locale.getDefault());

        FileAdapter(Context context, List<File> files) {
            super(context, 0, files);
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            FrameLayout outer;
            LinearLayout inner;
            TextView name;
            TextView meta;
            if (convertView == null) {
                outer = new FrameLayout(getContext());
                outer.setPadding(0, dp(4), 0, dp(4));
                inner = new LinearLayout(getContext());
                inner.setOrientation(LinearLayout.VERTICAL);
                inner.setPadding(dp(14), dp(10), dp(14), dp(10));
                name = new TextView(getContext());
                name.setTextColor(0xFFF3EEFA);
                name.setSingleLine(true);
                meta = new TextView(getContext());
                meta.setTextColor(0xFFB8AEC8);
                inner.addView(name);
                inner.addView(meta);
                outer.addView(inner, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                outer.setTag(new TextView[]{name, meta});
            } else {
                outer = (FrameLayout) convertView;
            }
            inner = (LinearLayout) outer.getChildAt(0);
            TextView[] tv = (TextView[]) outer.getTag();
            name = tv[0];
            meta = tv[1];
            File f = getItem(position);
            name.setTextSize(mFilesSp);
            meta.setTextSize(Math.max(10f, mFilesSp - 5f));
            name.setText((f.isDirectory() ? "▸ " : "") + f.getName());
            String date = mFormat.format(new Date(f.lastModified()));
            meta.setText(f.isDirectory() ? date : date + "  " + Formatter.formatShortFileSize(getContext(), f.length()));
            inner.setBackground(shape(withAlpha(mPal.surface, 150), 0, 10));
            return outer;
        }
    }

    // ---------------------------------------------------------------- theme

    private void showThemeDialog() {
        new AlertDialog.Builder(mActivity)
            .setTitle("Tema rengi")
            .setSingleChoiceItems(THEME_NAMES, mThemeIndex, (dialog, which) -> {
                mThemeIndex = which;
                mPrefs.edit().putInt("theme", which).apply();
                applyTheme();
                dialog.dismiss();
            })
            .show();
    }

    private Palette buildPalette(int index) {
        int accent = THEME_ACCENTS[index];
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        float h = hsv[0];
        float s = THEME_SAT[index];
        float d = THEME_DARK[index];
        Palette p = new Palette();
        p.top = Color.HSVToColor(new float[]{h, s, 0.24f * d});
        p.mid = Color.HSVToColor(new float[]{h, s, 0.08f * d});
        p.bottom = Color.HSVToColor(new float[]{h, s, 0.20f * d});
        p.surface = Color.HSVToColor(new float[]{h, s * 0.8f, 0.22f * d + 0.04f});
        p.border = Color.HSVToColor(new float[]{h, s * 0.7f, 0.42f * Math.max(d, 0.6f)});
        p.status = Color.HSVToColor(new float[]{h, s * 0.5f, 0.62f * Math.max(d, 0.5f)});
        p.accL = accent;
        p.accR = Color.HSVToColor(new float[]{h, hsv[1], hsv[2] * 0.72f});
        p.accStroke = blend(accent, Color.WHITE, 0.55f);
        return p;
    }

    private void applyTheme() {
        mPal = buildPalette(mThemeIndex);
        mRoot.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{mPal.top, mPal.mid, mPal.bottom}));
        Window w = mActivity.getWindow();
        w.setStatusBarColor(mPal.status);
        w.setNavigationBarColor(mPal.bottom);
        for (TextView t : mPills) t.setBackground(shape(mPal.surface, mPal.border, 12));
        for (TextView t : mAccentButtons) t.setBackground(accent(12));
        for (EditText e : mInputs) e.setBackground(shape(mPal.mid, mPal.border, 12));
        mNav.setBackground(shape(withAlpha(mPal.surface, 140), mPal.border, 18));
        mTerminalCard.setBackground(shape(Color.BLACK, mPal.border, 14));
        for (TextView b : mBubbles) styleBubble(b);
        if (mFileAdapter != null) mFileAdapter.notifyDataSetChanged();
        updateNav();
    }

    // ---------------------------------------------------------------- helpers

    private GradientDrawable shape(int fill, int stroke, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        if (stroke != 0) g.setStroke(dp(1f), stroke);
        return g;
    }

    private GradientDrawable accent(float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{mPal.accL, mPal.accR});
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1f), mPal.accStroke);
        return g;
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static int blend(int a, int b, float t) {
        return Color.rgb(
            Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
            Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
            Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    private int dp(float v) {
        return Math.round(v * mDensity);
    }

    private void toast(String text) {
        Toast.makeText(mActivity, text, Toast.LENGTH_SHORT).show();
    }
}
