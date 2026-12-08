package com.termux.app;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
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

import androidx.drawerlayout.widget.DrawerLayout;

import com.google.android.material.textview.MaterialTextView;
import com.termux.R;
import com.termux.app.terminal.TermuxTerminalSessionActivityClient;
import com.termux.app.terminal.TermuxTerminalViewClient;
import com.termux.shared.termux.TermuxConstants;
import com.termux.terminal.TerminalSession;
import com.termux.view.TerminalView;
import com.termux.shared.termux.extrakeys.ExtraKeysView;

import java.io.File;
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
 * The Sahra user interface: a header, three tabs (Sahra chat, Termux terminal, Files), a rounded
 * bottom navigation, a sessions drawer and full-screen pages for connections and settings.
 */
public class SahraUi {

    private static final int TAB_SAHRA = 0;
    private static final int TAB_IDE = 1;
    private static final int TAB_FILES = 2;

    private final TermuxActivity mActivity;
    private final float mDensity;
    private SahraPages mPages;
    private final Handler mHandler = new Handler(Looper.getMainLooper());

    private int mTab = TAB_IDE;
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
    private View mDrawerView;
    private DrawerLayout mDrawer;
    private TextView mTitle;
    private TextView mSessionName;
    private TextView mChatProvider;
    private TextView[] mNavButtons;
    private final List<TextView> mPills = new ArrayList<>();
    private final List<TextView> mAccentButtons = new ArrayList<>();
    private final List<EditText> mInputs = new ArrayList<>();

    private EditText mIdeCommand;
    private LinearLayout mSuggest;
    private View mSuggestScroll;
    private File mCwd;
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
    }

    /** Server mode: keeps the CPU and Wi-Fi awake (service wake lock) so background programs stay alive. */
    static boolean keepAlive(android.content.Context c) {
        return c.getSharedPreferences("sahra_prefs", android.content.Context.MODE_PRIVATE).getBoolean("keep_alive", false);
    }

    void setKeepAlive(boolean on) {
        mActivity.getSharedPreferences("sahra_prefs", android.content.Context.MODE_PRIVATE).edit().putBoolean("keep_alive", on).apply();
        sendWakeAction(on);
    }

    private void sendWakeAction(boolean on) {
        try {
            android.content.Intent i = new android.content.Intent(mActivity, TermuxService.class);
            i.setAction(on ? com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE.ACTION_WAKE_LOCK
                : com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE.ACTION_WAKE_UNLOCK);
            mActivity.startService(i);
        } catch (Exception ignored) {
        }
    }

    public void init() {
        if (keepAlive(mActivity)) {
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> sendWakeAction(true), 1500);
        }
        mRoot = mActivity.findViewById(R.id.activity_termux_root_view);
        mHeader = mActivity.findViewById(R.id.sahra_header);
        mNav = mActivity.findViewById(R.id.sahra_bottom_nav);
        mTerminalCard = mActivity.findViewById(R.id.terminal_card);
        mIdePanel = mActivity.findViewById(R.id.ide_panel);
        mChatPanel = mActivity.findViewById(R.id.chat_panel);
        mFilesPanel = mActivity.findViewById(R.id.files_panel);
        mDrawerView = mActivity.findViewById(R.id.left_drawer);
        mDrawer = (DrawerLayout) mActivity.findViewById(R.id.drawer_layout);
        mTitle = (TextView) mActivity.findViewById(R.id.sahra_title);
        mSessionName = (TextView) mActivity.findViewById(R.id.ide_session_name);
        mChatProvider = (TextView) mActivity.findViewById(R.id.chat_provider);
        mIdeCommand = (EditText) mActivity.findViewById(R.id.ide_command);
        mChatInput = (EditText) mActivity.findViewById(R.id.chat_input);
        mSuggest = (LinearLayout) mActivity.findViewById(R.id.ide_suggest);
        mSuggestScroll = mActivity.findViewById(R.id.ide_suggest_scroll);
        mChatMessages = (LinearLayout) mActivity.findViewById(R.id.chat_messages);
        mChatScroll = (ScrollView) mActivity.findViewById(R.id.chat_scroll);
        mFilesList = (ListView) mActivity.findViewById(R.id.files_list);
        mPages = new SahraPages(mActivity, this);

        int[] pillIds = {R.id.btn_theme, R.id.btn_font_minus, R.id.btn_font_plus, R.id.btn_refresh,
            R.id.ide_drawer, R.id.ide_add, R.id.ide_close, R.id.ide_full, R.id.chat_clear,
            R.id.chat_provider, R.id.chat_connections,
            R.id.files_projects, R.id.files_home, R.id.files_up, R.id.files_phone,
            R.id.toggle_keyboard_button, R.id.new_session_button, R.id.failsafe_session_button, R.id.projects_button};
        for (int id : pillIds) mPills.add((TextView) mActivity.findViewById(id));
        int[] accentIds = {R.id.ide_send, R.id.chat_send, R.id.files_open_terminal};
        for (int id : accentIds) mAccentButtons.add((TextView) mActivity.findViewById(id));
        mInputs.add(mIdeCommand);
        mInputs.add(mChatInput);

        mNavButtons = new TextView[]{
            (TextView) mActivity.findViewById(R.id.nav_sahra),
            (TextView) mActivity.findViewById(R.id.nav_ide),
            (TextView) mActivity.findViewById(R.id.nav_files)};

        setupClicks();
        applyTitleStyle();
        mSessionName.setOnClickListener(v -> {
            TermuxTerminalSessionActivityClient c = mActivity.getTermuxTerminalSessionClient();
            TerminalSession cur = mActivity.getCurrentSession();
            if (c != null && cur != null) c.renameSession(cur);
        });
        setIconLabel(R.id.nav_sahra, R.drawable.ic_nav_sahra, "Sahra", 20);
        setIconLabel(R.id.nav_ide, R.drawable.ic_nav_termux, "Termux", 20);
        setIconLabel(R.id.nav_files, R.drawable.ic_nav_files, "Dosyalar", 20);
        setIcon(R.id.btn_theme, R.drawable.ic_palette);
        setIcon(R.id.btn_refresh, R.drawable.ic_refresh);
        setIconLabel(R.id.toggle_keyboard_button, R.drawable.ic_keyboard, "Klavye");
        setIconLabel(R.id.new_session_button, R.drawable.ic_add, "Yeni oturum");
        setIconLabel(R.id.projects_button, R.drawable.ic_folder, "Projeler");
        setIconLabel(R.id.failsafe_session_button, R.drawable.ic_shield, "Güvenli oturum (failsafe)");
        setIcon(R.id.chat_mic, R.drawable.ic_mic);
        mPills.add((TextView) mActivity.findViewById(R.id.chat_mic));
        mPills.add((TextView) mActivity.findViewById(R.id.chat_voice));
        click(R.id.chat_mic, () -> startVoice(true));
        setIcon(R.id.chat_attach, R.drawable.ic_add);
        mPills.add((TextView) mActivity.findViewById(R.id.chat_attach));
        click(R.id.chat_attach, this::openAttachMenu);
        click(R.id.chat_voice, () -> {
            setVoiceReply(!voiceReply(mActivity));
            toast(voiceReply(mActivity) ? "Sesli yanıt açık" : "Sesli yanıt kapalı");
        });
        updateVoiceIcon();

        File home = new File(TermuxConstants.TERMUX_HOME_DIR_PATH);
        mDir = home.isDirectory() ? home : mActivity.getFilesDir();
        mFileAdapter = new FileAdapter(mActivity, mFiles);
        mFilesList.setAdapter(mFileAdapter);
        mFilesList.setOnItemClickListener((parent, view, position, id) -> {
            File f = mFiles.get(position);
            if (f.isDirectory()) loadDir(f);
            else toast(f.getName());
        });

        addBubble("✦ Sahra hazır. Üstten bir yapay zekâ seç, sorunu yaz. Önerdiği hiçbir komut kendiliğinden çalışmaz.", false);

        applyTheme();
        showTab(TAB_IDE);
        updateChip();

        // The drawer's settings button opens the Sahra settings page (Termux's own settings are inside it).
        mActivity.findViewById(R.id.settings_button).post(() -> {
            mActivity.findViewById(R.id.settings_button).setOnClickListener(v -> {
                mDrawer.closeDrawers();
                mPages.showSettings();
            });
        });
        mHandler.post(mSessionLoop);
        mActivity.findViewById(R.id.projects_button).setOnClickListener(v -> {
            mDrawer.closeDrawers();
            mPages.showProjects();
        });
    }

    private final Runnable mSessionLoop = new Runnable() {
        @Override
        public void run() {
            TerminalSession s = mActivity.getCurrentSession();
            if (s != null && mSessionName != null) {
                String n = s.mSessionName;
                String t = s.getTitle();
                String label = (n == null || n.isEmpty()) ? (t == null ? "" : t) : n;
                mSessionName.setText(label);
            }
            mHandler.postDelayed(this, 1500);
        }
    };

    // ---------------------------------------------------------------- hooks used by the pages

    boolean onBackPressed() {
        if (mPages != null && mPages.isOpen()) return mPages.onBack();
        if (mFullscreen) {
            setFullscreen(false);
            return true;
        }
        return false;
    }

    void onConnectionsChanged() {
        updateChip();
    }

    void setTheme(int index) {
        SahraTheme.set(mActivity, index);
        applyTheme();
        mPages.refresh();
    }

    void fontsChanged() {
        applyFonts();
    }

    void openDrawer() {
        showTab(TAB_IDE);
        mDrawer.openDrawer(Gravity.LEFT);
    }

    void openInTerminal(File dir) {
        mCwd = dir;
        if (mPages.isOpen()) mPages.close();
        if (writeToSession("cd '" + dir.getAbsolutePath().replace("'", "'\\''") + "'\r")) showTab(TAB_IDE);
    }

    void openInTerminalWithCommand(File dir, String cmd) {
        openInTerminal(dir);
        mIdeCommand.setText(cmd);
        mIdeCommand.setSelection(cmd.length());
        toast("Komut kutuda, çalıştırılmadı");
    }

    void openInFiles(File dir) {
        if (mPages.isOpen()) mPages.close();
        mDir = dir;
        showTab(TAB_FILES);
    }

    /** Puts a command into the Termux command box and switches there. It is never run automatically. */
    void putCommand(String cmd) {
        if (mPages.isOpen()) mPages.close();
        mIdeCommand.setText(cmd);
        mIdeCommand.setSelection(mIdeCommand.getText().length());
        showTab(TAB_IDE);
        toast("Komut kutuya konuldu, çalıştırılmadı");
    }

    // ---------------------------------------------------------------- setup

    private void setupClicks() {
        click(R.id.nav_sahra, () -> showTab(TAB_SAHRA));
        click(R.id.nav_ide, () -> showTab(TAB_IDE));
        click(R.id.nav_files, () -> showTab(TAB_FILES));

        click(R.id.btn_theme, this::showThemeDialog);
        click(R.id.btn_font_minus, () -> changeFont(false));
        click(R.id.btn_font_plus, () -> changeFont(true));
        click(R.id.btn_refresh, this::refresh);

        click(R.id.ide_drawer, () -> mDrawer.openDrawer(Gravity.LEFT));
        click(R.id.ide_add, () -> {
            TermuxTerminalSessionActivityClient c = mActivity.getTermuxTerminalSessionClient();
            if (c != null) c.addNewSession(false, null);
            else toast("Terminal henüz hazır değil");
        });
        click(R.id.ide_close, () -> {
            TerminalSession s = mActivity.getCurrentSession();
            if (s != null) s.finishIfRunning();
        });
        click(R.id.ide_full, () -> setFullscreen(!mFullscreen));
        click(R.id.ide_guide, () -> mPages.showGuide());
        click(R.id.ide_send, this::sendCommand);
        mIdeCommand.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (count == 1 && before == 0 && applyModifier(s.charAt(start), start)) return;
                updateSuggestions();
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
            }
        });
        mIdeCommand.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCommand();
                return true;
            }
            return false;
        });

        click(R.id.failsafe_session_button, () -> {
            TermuxTerminalSessionActivityClient c = mActivity.getTermuxTerminalSessionClient();
            if (c != null) c.addNewSession(true, null);
            mDrawer.closeDrawers();
        });

        click(R.id.chat_send, this::sendChat);
        click(R.id.chat_provider, this::showProviderPicker);
        click(R.id.chat_connections, () -> mPages.showConnections());
        click(R.id.chat_clear, () -> {
            mStop = true;
            mHistory.clear();
            mChatMessages.removeAllViews();
            mBubbles.clear();
            addBubble("✦ Sohbet temizlendi.", false);
        });

        click(R.id.files_projects, () -> mPages.showProjects());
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

    /** Label with a small icon right before the text, centred together (like the old "⌨ Klavye" look). */
    /** Styles the header title: Orbitron with a soft glow (default) or Montserrat in spaced capitals. */
    void applyTitleStyle() {
        if (mTitle == null) return;
        SahraFonts.styleTitle(mActivity, mTitle, SahraFonts.titleStyle(mActivity),
            SahraTheme.get(mActivity).accL, mActivity.getResources().getDisplayMetrics().density, 1f);
    }

    private void setIconLabel(int id, int drawable, String label) {
        setIconLabel(id, drawable, label, 17);
    }

    private void setIconLabel(int id, int drawable, String label, int sizeDp) {
        TextView t = (TextView) mActivity.findViewById(id);
        android.graphics.drawable.Drawable d = mActivity.getDrawable(drawable).mutate();
        d.setTint(SahraTheme.TEXT);
        int s = dp(sizeDp);
        d.setBounds(0, 0, s, s);
        android.text.SpannableString sp = new android.text.SpannableString("  " + label);
        int align = android.os.Build.VERSION.SDK_INT >= 29
            ? android.text.style.ImageSpan.ALIGN_CENTER : android.text.style.ImageSpan.ALIGN_BASELINE;
        sp.setSpan(new android.text.style.ImageSpan(d, align), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setCompoundDrawables(null, null, null, null);
        t.setText(sp);
    }

    private void setIcon(int id, int drawable) {
        TextView t = (TextView) mActivity.findViewById(id);
        android.graphics.drawable.Drawable d = mActivity.getDrawable(drawable).mutate();
        d.setTint(SahraTheme.TEXT);
        t.setText("");
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(d, null, null, null);
    }

    // ---------------------------------------------------------------- voice

    private static final int REQ_VOICE_CHAT = 7711;
    private static final int REQ_VOICE_CMD = 7712;

    /** Opens the phone's speech recogniser (Turkish). The result fills the chat (and sends) or the command box. */
    private void startVoice(boolean chat) {
        try {
            android.content.Intent i = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, chat ? "Sahra'ya söyle" : "Komutu söyle");
            mActivity.startActivityForResult(i, chat ? REQ_VOICE_CHAT : REQ_VOICE_CMD);
        } catch (Exception e) {
            toast("Ses tanıma yok. Google uygulamasını yükle veya güncelle");
        }
    }

    boolean onVoiceResult(int req, int result, android.content.Intent data) {
        if (req != REQ_VOICE_CHAT && req != REQ_VOICE_CMD) return false;
        if (result != android.app.Activity.RESULT_OK || data == null) return true;
        List<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (r == null || r.isEmpty()) return true;
        String said = r.get(0);
        if (req == REQ_VOICE_CHAT) {
            mChatInput.setText(said);
            mChatInput.setSelection(said.length());
            sendChat();
        } else {
            mIdeCommand.setText(said.toLowerCase(Locale.ROOT));
            mIdeCommand.setSelection(mIdeCommand.getText().length());
        }
        return true;
    }

    static boolean voiceReply(Context c) {
        return c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).getBoolean("voice_reply", false);
    }

    void setVoiceReply(boolean on) {
        mActivity.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).edit().putBoolean("voice_reply", on).apply();
        if (!on) SahraSpeech.get(mActivity).stop();
        updateVoiceIcon();
    }

    private void updateVoiceIcon() {
        setIcon(R.id.chat_voice, voiceReply(mActivity) ? R.drawable.ic_volume_on : R.drawable.ic_volume_off);
    }

    /** Keeps only what is worth hearing: no code, links, paths or symbols. */
    private static String speakable(String text) {
        String t = text.replaceAll("(?s)```.*?```", " ")
            .replaceAll("`[^`]*`", " ")
            .replaceAll("https?://\\S+", " ")
            .replaceAll("(?<=\\s|^)[~/.][\\w./~-]*/[\\w./~-]*", " ")
            .replaceAll("[*#_>|\\[\\]{}<>=+\\\\^~$&@%↳▶✦●]", " ")
            .replaceAll("\\s+", " ").trim();
        if (t.length() > 700) {
            int cut = t.lastIndexOf('.', 700);
            t = t.substring(0, cut > 200 ? cut + 1 : 700);
        }
        return t;
    }

    /** Reads an answer aloud when "Sesli yanıt" is on. */
    private void speak(final String text) {
        if (!voiceReply(mActivity)) return;
        final String clean = speakable(text);
        if (clean.isEmpty()) return;
        SahraSpeech.get(mActivity).speak(clean);
    }

    private void click(int id, Runnable r) {
        mActivity.findViewById(id).setOnClickListener(v -> r.run());
    }

    private void setFullscreen(boolean on) {
        mFullscreen = on;
        mHeader.setVisibility(on ? View.GONE : View.VISIBLE);
        mNav.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    // ---------------------------------------------------------------- tabs

    private void showTab(int tab) {
        mTab = tab;
        mIdePanel.setVisibility(tab == TAB_IDE ? View.VISIBLE : View.GONE);
        mChatPanel.setVisibility(tab == TAB_SAHRA ? View.VISIBLE : View.GONE);
        mFilesPanel.setVisibility(tab == TAB_FILES ? View.VISIBLE : View.GONE);
        mTitle.setText(tab == TAB_SAHRA ? "Sahra" : tab == TAB_IDE ? "Termux" : "Dosyalar");
        if (tab == TAB_FILES) loadDir(mDir);
        if (tab != TAB_IDE && mFullscreen) setFullscreen(false);
        mDrawer.setDrawerLockMode(tab == TAB_IDE ? DrawerLayout.LOCK_MODE_UNLOCKED : DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        if (tab != TAB_IDE) mDrawer.closeDrawers();
        InputMethodManager imm = (InputMethodManager) mActivity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(mRoot.getWindowToken(), 0);
        updateNav();
    }

    private void updateNav() {
        for (int i = 0; i < mNavButtons.length; i++) {
            mNavButtons[i].setBackground(i == mTab ? accent(14) : shape(pal().surface, pal().border, 14));
        }
    }

    private void refresh() {
        SahraSuggest.invalidate();
        if (mTab == TAB_IDE) {
            TerminalSession cur = mActivity.getCurrentSession();
            TermuxTerminalSessionActivityClient sc = mActivity.getTermuxTerminalSessionClient();
            if ((cur == null || !cur.isRunning()) && sc != null) {
                // The shell has ended (e.g. killed): start a fresh one and drop the dead one.
                sc.addNewSession(false, null);
                TerminalSession fresh = mActivity.getCurrentSession();
                if (cur != null && cur != fresh) {
                    sc.removeFinishedSession(cur);
                    if (fresh != null) sc.setCurrentSession(fresh);
                }
                toast("Terminal yenilendi");
            } else {
                TerminalView tv = mActivity.getTerminalView();
                if (tv != null) {
                    tv.onScreenUpdated();
                    tv.invalidate();
                }
                toast("Yenilendi");
            }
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

    // ---------------------------------------------------------------- Termux tab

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

    /**
     * When CTRL or ALT is active in the extra keys, the next letter typed in the command box is sent
     * to the terminal as Ctrl+letter / Alt+letter instead of being added to the text.
     */
    private boolean applyModifier(final char ch, final int index) {
        com.termux.shared.termux.extrakeys.ExtraKeysView ek = mActivity.getExtraKeysView();
        if (ek == null) return false;
        boolean ctrl = Boolean.TRUE.equals(ek.readSpecialButton(com.termux.shared.termux.extrakeys.SpecialButton.CTRL, false));
        boolean alt = Boolean.TRUE.equals(ek.readSpecialButton(com.termux.shared.termux.extrakeys.SpecialButton.ALT, false));
        if (!ctrl && !alt) return false;
        String out;
        if (ctrl) {
            char up = Character.toUpperCase(ch);
            if (up == ' ') out = "\0";
            else if (up >= '@' && up <= '_') out = String.valueOf((char) (up & 0x1f));
            else return false;
            if (alt) out = "\u001b" + out;
        } else {
            out = "\u001b" + ch;
        }
        if (!writeToSession(out)) return false;
        if (ctrl) ek.readSpecialButton(com.termux.shared.termux.extrakeys.SpecialButton.CTRL, true);
        if (alt) ek.readSpecialButton(com.termux.shared.termux.extrakeys.SpecialButton.ALT, true);
        mIdeCommand.post(() -> {
            android.text.Editable e = mIdeCommand.getText();
            if (index < e.length()) e.delete(index, index + 1);
        });
        return true;
    }

    private void sendCommand() {
        String cmd = mIdeCommand.getText().toString();
        if (writeToSession(cmd + "\r")) {
            SahraSuggest.remember(mActivity, cmd);
            mIdeCommand.setText("");
        }
    }

    /** Shows suggestion chips for what is typed in the command box. Tapping one fills the box. */
    private void updateSuggestions() {
        if (mSuggest == null) return;
        String text = mIdeCommand.getText().toString();
        List<SahraSuggest.Item> items = SahraSuggest.suggest(mActivity, text, mCwd);
        mSuggest.removeAllViews();
        if (items.isEmpty()) {
            mSuggestScroll.setVisibility(View.GONE);
            return;
        }
        Typeface face = SahraFonts.forArea(mActivity, SahraFonts.AREA_TERM, Typeface.MONOSPACE);
        for (final SahraSuggest.Item it : items) {
            TextView t = new TextView(mActivity);
            t.setText(it.label.length() > 40 ? it.label.substring(0, 39) + "…" : it.label);
            t.setTypeface(face);
            t.setTextSize(13f);
            t.setTextColor(SahraTheme.TEXT);
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(12), 0, dp(12), 0);
            t.setBackground(shape(pal().surface, pal().border, 12));
            t.setOnClickListener(v -> {
                mIdeCommand.setText(it.text);
                mIdeCommand.setSelection(mIdeCommand.getText().length());
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            lp.setMargins(0, 0, dp(6), 0);
            mSuggest.addView(t, lp);
        }
        mSuggestScroll.setVisibility(View.VISIBLE);
    }

    // ---------------------------------------------------------------- chat

    private void addBubble(String text, boolean user) {
        TextView t = new TextView(mActivity);
        t.setText(text);
        t.setTextColor(SahraTheme.TEXT);
        t.setTextSize(mChatSp);
        t.setPadding(dp(14), dp(10), dp(14), dp(10));
        t.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_CHAT, Typeface.DEFAULT));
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
                if (m.find()) putCommand(m.group(1).trim());
            });
        }
        mChatMessages.addView(t, lp);
        mBubbles.add(t);
        styleBubble(t);
        mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void styleBubble(TextView t) {
        boolean user = Boolean.TRUE.equals(t.getTag());
        t.setBackground(user ? accent(14) : shape(SahraTheme.withAlpha(pal().surface, 170), pal().border, 14));
    }

    private void updateChip() {
        if (mChatProvider == null) return;
        String act = SahraProviders.active(mActivity);
        String label;
        if (act.startsWith("cli:")) {
            SahraProviders.Cli c = SahraProviders.cli(act.substring(4));
            label = c == null ? "Seçilmedi" : c.name + " · CLI";
        } else {
            SahraProviders.Provider p = SahraProviders.provider(act.substring(4));
            label = p == null ? "Seçilmedi" : p.name + " · " + SahraProviders.model(mActivity, p);
        }
        int mcp = SahraProviders.mcpActiveCount(mActivity);
        mChatProvider.setText("● " + label + (mcp > 0 ? "  +" + mcp + " MCP" : ""));
    }

    private void showProviderPicker() {
        final List<String> ids = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        for (SahraProviders.Provider p : SahraProviders.API) {
            if (SahraProviders.isReady(mActivity, p)) {
                ids.add("api:" + p.id);
                names.add(p.name + " (API)");
            }
        }
        for (SahraProviders.Cli c : SahraProviders.CLI) {
            if (SahraProviders.isInstalled(c)) {
                ids.add("cli:" + c.id);
                names.add(c.name + " (CLI)");
            }
        }
        if (ids.isEmpty()) {
            toast("Önce bir bağlantı kur");
            mPages.showConnections();
            return;
        }
        SahraDialog.show(SahraDialog.builder(mActivity)
            .setTitle("Yapay zekâ seç")
            .setItems(names.toArray(new String[0]), (d, which) -> {
                SahraProviders.setActive(mActivity, ids.get(which));
                updateChip();
            })
            .setNeutralButton("Bağlantılar", (d, w) -> mPages.showConnections()));
    }

    private void sendChat() {
        String text = mChatInput.getText().toString().trim();
        if (mWaiting) {
            mStop = true;
            toast("Durduruluyor…");
            return;
        }
        if (text.isEmpty() && mPending.isEmpty()) return;
        String act = SahraProviders.active(mActivity);
        if (act.startsWith("cli:")) {
            SahraProviders.Cli cli = SahraProviders.cli(act.substring(4));
            if (cli == null || !SahraProviders.isInstalled(cli)) {
                toast("Bu CLI aracı kurulu değil");
                mPages.showConnections();
                return;
            }
            mChatInput.setText("");
            addBubble(text, true);
            addBubble("Komutu Termux sekmesindeki kutuya koydum. Gönder'e basarsan çalışır:\n```\n"
                + SahraProviders.chatCommand(cli, text) + "\n```", false);
            putCommand(SahraProviders.chatCommand(cli, text));
            return;
        }
        final SahraProviders.Provider p = SahraProviders.provider(act.substring(4));
        if (p == null || !SahraProviders.isReady(mActivity, p)) {
            toast("Önce bağlantıyı kur");
            mPages.showConnections();
            return;
        }
        mChatInput.setText("");
        if (text.isEmpty()) text = "Bu ekleri incele.";
        final List<SahraAttach.Item> att = new ArrayList<>(mPending);
        mPending.clear();
        renderAttachRow();
        if (att.isEmpty()) {
            addBubble(text, true);
            mHistory.add(new String[]{"user", text});
        } else {
            StringBuilder shown = new StringBuilder(text);
            StringBuilder full = new StringBuilder(text);
            StringBuilder imgs = new StringBuilder();
            full.append("\n\n[Ekler, Termux ev klasöründe ~/sahra-uploads/ altına kaydedildi]");
            boolean anyImage = false;
            for (SahraAttach.Item it : att) {
                shown.append("\n📎 ").append(it.name);
                full.append("\n- ").append(it.name).append(" (").append(it.image ? "resim" : "dosya").append(", ")
                    .append(SahraAttach.humanSize(it.size)).append(") → ~/sahra-uploads/").append(it.name);
                if (it.image) {
                    anyImage = true;
                    if (imgs.length() > 0) imgs.append('\n');
                    imgs.append(it.file.getPath());
                } else if (it.text && it.size <= 12000) {
                    try {
                        full.append("\n```\n").append(new String(java.nio.file.Files.readAllBytes(it.file.toPath()), "UTF-8")).append("\n```");
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (anyImage) {
                full.append("\nResim eklendi, sen de görebilirsin. Resimde değişiklik istersem Termux'ta python (PIL) veya ImageMagick ile yap "
                    + "(gerekirse pkg install ile kur), sonucu ~/sahra-uploads/ içine YENİ bir adla kaydet ve yanıtında tam yolunu yaz; "
                    + "Sahra resmi sohbette gösterir. Orijinali silme.");
            }
            addBubble(shown.toString(), true);
            mHistory.add(new String[]{"user", full.toString(), imgs.toString()});
        }
        mWaiting = true;
        mStop = false;
        setSendLabel("Dur");
        new Thread(() -> runAgent(p)).start();
    }

    private volatile boolean mStop;

    // ---------------------------------------------------------------- attachments

    private final List<SahraAttach.Item> mPending = new ArrayList<>();
    private final java.util.Set<String> mShownImages = new java.util.HashSet<>();

    private View attachTile(int icon, String label, final Runnable r, final android.app.Dialog[] dlg) {
        LinearLayout t = new LinearLayout(mActivity);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(16), dp(6), dp(14));
        t.setBackground(shape(pal().surface, pal().border, 16));
        android.widget.ImageView iv = new android.widget.ImageView(mActivity);
        android.graphics.drawable.Drawable d = mActivity.getDrawable(icon).mutate();
        d.setTint(SahraTheme.TEXT);
        iv.setImageDrawable(d);
        iv.setPadding(dp(14), dp(14), dp(14), dp(14));
        iv.setBackground(SahraTheme.shape(mActivity, SahraTheme.blend(pal().mid, pal().border, 0.35f), 0, 30));
        t.addView(iv, new LinearLayout.LayoutParams(dp(60), dp(60)));
        TextView l = new TextView(mActivity);
        l.setText(label);
        l.setTextSize(14f);
        l.setTextColor(SahraTheme.TEXT);
        l.setPadding(0, dp(10), 0, 0);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        t.setOnClickListener(v -> {
            dlg[0].dismiss();
            r.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        t.setLayoutParams(lp);
        return t;
    }

    private void openAttachMenu() {
        if (mWaiting) return;
        final android.app.Dialog[] dlg = new android.app.Dialog[1];
        Runnable camera = () -> {
            try {
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "sahra_" + System.currentTimeMillis() + ".jpg");
                v.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                SahraAttach.sCameraUri = mActivity.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                android.content.Intent i = new android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
                i.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, SahraAttach.sCameraUri);
                mActivity.startActivityForResult(i, SahraAttach.REQ_CAMERA);
            } catch (Exception e) {
                toast("Kamera açılamadı");
            }
        };
        Runnable photos = () -> {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, true);
            try {
                mActivity.startActivityForResult(android.content.Intent.createChooser(i, "Fotoğraf seç"), SahraAttach.REQ_PHOTO);
            } catch (Exception e) {
                toast("Galeri açılamadı");
            }
        };
        Runnable files = () -> {
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_GET_CONTENT);
            i.setType("*/*");
            i.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, true);
            try {
                mActivity.startActivityForResult(android.content.Intent.createChooser(i, "Dosya seç"), SahraAttach.REQ_FILE);
            } catch (Exception e) {
                toast("Dosya seçici açılamadı");
            }
        };
        LinearLayout col = new LinearLayout(mActivity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setTag("compact");
        LinearLayout row = new LinearLayout(mActivity);
        row.addView(attachTile(R.drawable.ic_camera, "Kamera", camera, dlg));
        row.addView(attachTile(R.drawable.ic_image, "Fotoğraflar", photos, dlg));
        row.addView(attachTile(R.drawable.ic_file_upload, "Dosyalar", files, dlg));
        col.addView(row);
        TextView hint = new TextView(mActivity);
        hint.setText("APK, PDF, kod, zip… her türlü dosya eklenebilir. Resimleri yapay zekâ görür ve düzenletebilirsin.");
        hint.setTextSize(12f);
        hint.setTextColor(SahraTheme.MUTED);
        hint.setPadding(dp(6), dp(12), dp(6), dp(8));
        col.addView(hint);
        dlg[0] = SahraDialog.sheet(mActivity, "Sohbete ekle", col);
    }

    boolean onAttachResult(int req, int result, android.content.Intent data) {
        if (req != SahraAttach.REQ_PHOTO && req != SahraAttach.REQ_FILE && req != SahraAttach.REQ_CAMERA) return false;
        final List<android.net.Uri> uris = new ArrayList<>();
        if (req == SahraAttach.REQ_CAMERA) {
            if (result == android.app.Activity.RESULT_OK && SahraAttach.sCameraUri != null) uris.add(SahraAttach.sCameraUri);
            else if (SahraAttach.sCameraUri != null) {
                try {
                    mActivity.getContentResolver().delete(SahraAttach.sCameraUri, null, null);
                } catch (Exception ignored) {
                }
            }
        } else if (result == android.app.Activity.RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
        }
        if (uris.isEmpty()) return true;
        toast("Ekleniyor…");
        new Thread(() -> {
            for (android.net.Uri u : uris) {
                try {
                    final SahraAttach.Item it = SahraAttach.importUri(mActivity, u);
                    mActivity.runOnUiThread(() -> {
                        mPending.add(it);
                        renderAttachRow();
                    });
                } catch (Exception e) {
                    final String m = e.getMessage();
                    mActivity.runOnUiThread(() -> toast("Eklenemedi: " + m));
                }
            }
        }).start();
        return true;
    }

    private void renderAttachRow() {
        LinearLayout row = (LinearLayout) mActivity.findViewById(R.id.chat_attach_row);
        View scroll = mActivity.findViewById(R.id.chat_attach_scroll);
        row.removeAllViews();
        scroll.setVisibility(mPending.isEmpty() ? View.GONE : View.VISIBLE);
        for (final SahraAttach.Item it : mPending) {
            String n = it.name.length() > 22 ? it.name.substring(0, 20) + "…" : it.name;
            TextView c = chipBtn((it.image ? "🖼 " : "📄 ") + n + "  ✕", () -> {
                mPending.remove(it);
                renderAttachRow();
            });
            row.addView(c);
        }
    }

    /** Shows images that the agent created or mentioned (not the user's own attachments) as cards in the chat. */
    private void showImagesIn(String text) {
        if (text == null) return;
        Matcher m = Pattern.compile("(~/|/)[^\\s`'\"()\\[\\]<>]+\\.(?i:png|jpe?g|webp)").matcher(text);
        while (m.find()) {
            final File f = SahraAgent.resolve(m.group());
            if (!f.isFile() || !mShownImages.add(f.getPath())) continue;
            boolean mine = false;
            for (String[] h : mHistory) if (h.length > 2 && h[2] != null && h[2].contains(f.getPath())) mine = true;
            if (mine) continue;
            runOnUiAndWait(() -> addImageCard(f));
        }
    }

    private void addImageCard(final File f) {
        LinearLayout card = new LinearLayout(mActivity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(shape(SahraTheme.withAlpha(pal().surface, 220), pal().border, 12));
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / sample > 1200) sample *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            if (bmp != null) {
                android.widget.ImageView iv = new android.widget.ImageView(mActivity);
                iv.setImageBitmap(bmp);
                iv.setAdjustViewBounds(true);
                iv.setMaxHeight(dp(320));
                iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                card.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        } catch (Throwable ignored) {
        }
        TextView cap = new TextView(mActivity);
        cap.setText(f.getName() + " · ~/sahra-uploads");
        cap.setTextColor(SahraTheme.MUTED);
        cap.setTextSize(11f);
        cap.setPadding(0, dp(6), 0, dp(6));
        card.addView(cap);
        LinearLayout row = new LinearLayout(mActivity);
        row.addView(chipBtn("Galeriye kaydet", () -> toast(SahraAttach.saveToGallery(mActivity, f) ? "Galeriye kaydedildi (Pictures/Sahra)" : "Kaydedilemedi")));
        card.addView(row);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(6), dp(24), dp(6));
        mChatMessages.addView(card, lp);
    }

    private void setSendLabel(String s) {
        View v = mActivity.findViewById(R.id.chat_send);
        if (v instanceof TextView) ((TextView) v).setText(s);
    }

    private static final int MAX_STEPS = 8;

    /** Asks the model, runs the blocks it returns, feeds the results back, repeats. Runs off the UI thread. */
    private void runAgent(final SahraProviders.Provider p) {
        boolean agent = SahraProviders.agentOn(mActivity);
        try {
            for (int step = 0; step < MAX_STEPS && !mStop; step++) {
                final TextView[] pending = new TextView[1];
                runOnUiAndWait(() -> {
                    addBubble("…", false);
                    pending[0] = mBubbles.get(mBubbles.size() - 1);
                });
                String answer;
                try {
                    answer = SahraProviders.chat(mActivity, p, new ArrayList<>(mHistory));
                } catch (Exception e) {
                    final String err = "⚠ " + e.getMessage();
                    mActivity.runOnUiThread(() -> pending[0].setText(err));
                    if (step == 0 && !mHistory.isEmpty()) mHistory.remove(mHistory.size() - 1);
                    return;
                }
                mHistory.add(new String[]{"model", answer});
                final SahraAgent.Parsed parsed = SahraAgent.parse(answer);
                runOnUiAndWait(() -> {
                    if (parsed.prose.isEmpty()) removeBubble(pending[0]);
                    else {
                        pending[0].setText(parsed.prose);
                        addListenChip(pending[0], parsed.prose);
                    }
                });
                showImagesIn(parsed.prose);
                StringBuilder results = new StringBuilder();
                boolean acted = false;
                for (final SahraAgent.Block b : parsed.blocks) {
                    if (b.kind.equals("memory")) {
                        final List<String> added = SahraMemory.add(b.body);
                        if (!added.isEmpty()) {
                            runOnUiAndWait(() -> addResultCard("🧠 Hatırladım: " + android.text.TextUtils.join("; ", added)));
                        }
                    } else if (b.kind.equals("code")) {
                        runOnUiAndWait(() -> addCodeCard(b.arg, b.body, true));
                    } else if (!agent) {
                        runOnUiAndWait(() -> addCodeCard("sh", b.body, true));
                    } else if (b.kind.equals("run")) {
                        if (mStop) break;
                        acted = true;
                        runOnUiAndWait(() -> addCodeCard("▶ komut", b.body, false));
                        String out = SahraAgent.run(mActivity, b.body);
                        results.append("$ ").append(b.body).append("\n").append(out).append("\n\n");
                        final String shown = out;
                        runOnUiAndWait(() -> addResultCard(shown));
                        showImagesIn(b.body + "\n" + out);
                    } else if (b.kind.equals("file")) {
                        if (mStop) break;
                        acted = true;
                        String st = SahraAgent.writeFile(b.arg, b.body);
                        results.append("sahra-file ").append(b.arg).append(": ").append(st).append("\n\n");
                        runOnUiAndWait(() -> {
                            addCodeCard("dosya " + b.arg, b.body, false);
                            addResultCard(st);
                        });
                    }
                }
                if (!acted) {
                    final String last = parsed.prose;
                    mActivity.runOnUiThread(() -> speak(last));
                    break;
                }
                mHistory.add(new String[]{"user", "[Sahra sonuçları]\n" + results.toString().trim()});
            }
        } finally {
            mActivity.runOnUiThread(() -> {
                mWaiting = false;
                setSendLabel("Sor");
                mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
            });
        }
    }

    private void runOnUiAndWait(Runnable r) {
        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        mActivity.runOnUiThread(() -> {
            try {
                r.run();
            } finally {
                l.countDown();
            }
        });
        try {
            l.await();
        } catch (InterruptedException ignored) {
        }
    }

    private void removeBubble(TextView t) {
        mChatMessages.removeView(t);
        mBubbles.remove(t);
    }

    private TextView mListening;

    /** A small "Dinle" button under an answer: tap to hear it, tap again to stop. */
    private void addListenChip(final TextView bubble, final String prose) {
        final String clean = speakable(prose);
        if (clean.isEmpty()) return;
        final TextView[] self = new TextView[1];
        self[0] = chipBtn("🔊 Dinle", () -> {
            SahraSpeech sp = SahraSpeech.get(mActivity);
            if (mListening == self[0]) {
                sp.stop();
                self[0].setText("🔊 Dinle");
                mListening = null;
                return;
            }
            if (mListening != null) mListening.setText("🔊 Dinle");
            mListening = self[0];
            self[0].setText("⏹ Durdur");
            sp.speak(clean, () -> mActivity.runOnUiThread(() -> {
                if (mListening == self[0]) {
                    mListening = null;
                    self[0].setText("🔊 Dinle");
                }
            }));
        });
        ((LinearLayout.LayoutParams) self[0].getLayoutParams()).setMargins(dp(4), dp(2), 0, dp(4));
        int idx = mChatMessages.indexOfChild(bubble);
        if (idx >= 0) mChatMessages.addView(self[0], idx + 1);
    }

    private TextView chipBtn(String label, Runnable r) {
        TextView t = new TextView(mActivity);
        t.setText(label);
        t.setTextSize(12f);
        t.setTextColor(SahraTheme.TEXT);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), 0, dp(12), 0);
        t.setBackground(shape(pal().surface, pal().border, 10));
        t.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        lp.setMargins(0, 0, dp(6), 0);
        t.setLayoutParams(lp);
        return t;
    }

    private void copy(String s) {
        ClipboardManager cm = (ClipboardManager) mActivity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Sahra", s));
        toast("Kopyalandı");
    }

    /** A code block in the chat with Copy / Download (and "put in command box" for shell code). */
    private void addCodeCard(String lang, final String code, boolean actions) {
        LinearLayout card = new LinearLayout(mActivity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(8), dp(12), dp(10));
        card.setBackground(shape(SahraTheme.withAlpha(pal().surface, 220), pal().border, 12));

        TextView head = new TextView(mActivity);
        head.setText(lang.isEmpty() ? "kod" : lang);
        head.setTextSize(11f);
        head.setTextColor(SahraTheme.MUTED);
        card.addView(head);

        TextView body = new TextView(mActivity);
        String shown = code.length() > 4000 ? code.substring(0, 4000) + "\n… (devamı için Kopyala/İndir)" : code;
        body.setText(shown);
        body.setTextSize(12f);
        body.setTextColor(SahraTheme.TEXT);
        body.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_TERM, Typeface.MONOSPACE));
        body.setTextIsSelectable(true);
        body.setPadding(0, dp(6), 0, dp(6));
        card.addView(body);

        if (actions) {
            LinearLayout row = new LinearLayout(mActivity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(chipBtn("Kopyala", () -> copy(code)));
            row.addView(chipBtn("İndir", () -> {
                String path = SahraAgent.download(lang, code);
                toast(path == null ? "Kaydedilemedi" : "Kaydedildi: " + path);
            }));
            String l = lang.toLowerCase(Locale.ROOT);
            if (l.equals("sh") || l.equals("bash") || l.equals("shell") || l.isEmpty()) {
                row.addView(chipBtn("Terminale koy", () -> putCommand(code.trim())));
            }
            card.addView(row);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), dp(24), dp(4));
        mChatMessages.addView(card, lp);
        mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void addResultCard(String out) {
        TextView t = new TextView(mActivity);
        t.setText("↳ " + (out.length() > 1500 ? out.substring(out.length() - 1500) : out));
        t.setTextSize(11.5f);
        t.setTextColor(SahraTheme.MUTED);
        t.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_TERM, Typeface.MONOSPACE));
        t.setTextIsSelectable(true);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(8), 0, dp(24), dp(4));
        mChatMessages.addView(t, lp);
        mChatScroll.post(() -> mChatScroll.fullScroll(View.FOCUS_DOWN));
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
                name.setTextColor(SahraTheme.TEXT);
                name.setSingleLine(true);
                meta = new TextView(getContext());
                meta.setTextColor(SahraTheme.MUTED);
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
            name.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_FILES, Typeface.DEFAULT));
            meta.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_FILES, Typeface.DEFAULT));
            name.setTextSize(mFilesSp);
            meta.setTextSize(Math.max(10f, mFilesSp - 5f));
            name.setText((f.isDirectory() ? "▸ " : "") + f.getName());
            String date = mFormat.format(new Date(f.lastModified()));
            meta.setText(f.isDirectory() ? date : date + "  " + Formatter.formatShortFileSize(getContext(), f.length()));
            inner.setBackground(SahraTheme.shape(mActivity, SahraTheme.withAlpha(pal().surface, 150), 0, 10));
            return outer;
        }
    }

    // ---------------------------------------------------------------- theme

    private void showThemeDialog() {
        SahraDialog.show(SahraDialog.builder(mActivity)
            .setTitle("Tema rengi")
            .setSingleChoiceItems(SahraTheme.NAMES, SahraTheme.index(mActivity), (dialog, which) -> {
                SahraTheme.set(mActivity, which);
                applyTheme();
                dialog.dismiss();
            }));
    }

    private SahraTheme.Palette pal() {
        return SahraTheme.get(mActivity);
    }

    /** Applies the chosen fonts and the terminal side padding. */
    void applyFonts() {
        int pad = dp(SahraFonts.terminalPadding(mActivity));
        mTerminalCard.setPadding(pad, dp(8), pad, dp(8));
        mTerminalCard.setBackground(shape(SahraTermColors.effectiveBg(mActivity), pal().border, 14));
        TermuxTerminalSessionActivityClient c = mActivity.getTermuxTerminalSessionClient();
        if (c != null) c.checkForFontAndColors();
        if (mActivity.getTerminalView() != null) mActivity.getTerminalView().onScreenUpdated();
        Typeface chat = SahraFonts.forArea(mActivity, SahraFonts.AREA_CHAT, Typeface.DEFAULT);
        for (TextView b : mBubbles) b.setTypeface(chat);
        mChatInput.setTypeface(chat);
        mIdeCommand.setTypeface(SahraFonts.forArea(mActivity, SahraFonts.AREA_TERM, Typeface.MONOSPACE));
        if (mFileAdapter != null) mFileAdapter.notifyDataSetChanged();
    }

    void applyTheme() {
        SahraTheme.Palette p = pal();
        applyTitleStyle();
        mRoot.setBackground(SahraTheme.background(mActivity));
        mDrawerView.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{p.top, p.mid, p.bottom}));
        Window w = mActivity.getWindow();
        w.setStatusBarColor(p.status);
        w.setNavigationBarColor(p.bottom);
        for (TextView t : mPills) t.setBackground(shape(p.surface, p.border, 12));
        mActivity.findViewById(R.id.ide_guide).setBackground(shape(p.surface, p.border, 12));
        for (TextView t : mAccentButtons) t.setBackground(accent(12));
        for (EditText e : mInputs) e.setBackground(shape(p.mid, p.border, 12));
        mNav.setBackground(shape(SahraTheme.withAlpha(p.surface, 140), p.border, 18));
        mTerminalCard.setBackground(shape(SahraTermColors.effectiveBg(mActivity), p.border, 14));
        for (TextView b : mBubbles) styleBubble(b);
        if (mFileAdapter != null) mFileAdapter.notifyDataSetChanged();
        updateNav();

        applyFonts();

        ExtraKeysView keys = mActivity.getExtraKeysView();
        if (keys != null && mActivity.getTermuxTerminalExtraKeys() != null) {
            SahraTheme.styleExtraKeys(mActivity, keys);
            keys.reload(mActivity.getTermuxTerminalExtraKeys().getExtraKeysInfo(), mActivity.getTerminalToolbarDefaultHeight());
        }
        ListView sessions = (ListView) mActivity.findViewById(R.id.terminal_sessions_list);
        if (sessions != null && sessions.getAdapter() instanceof android.widget.BaseAdapter) {
            ((android.widget.BaseAdapter) sessions.getAdapter()).notifyDataSetChanged();
        }
    }

    // ---------------------------------------------------------------- helpers

    private GradientDrawable shape(int fill, int stroke, float radiusDp) {
        return SahraTheme.shape(mActivity, fill, stroke, radiusDp);
    }

    private GradientDrawable accent(float radiusDp) {
        return SahraTheme.accent(mActivity, radiusDp);
    }

    private int dp(float v) {
        return Math.round(v * mDensity);
    }

    private void toast(String text) {
        Toast.makeText(mActivity, text, Toast.LENGTH_SHORT).show();
    }
}
