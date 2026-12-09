package com.termux.app;

import android.content.Context;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Text to speech for "Sesli yanıt": voice choice, speed and pitch, and natural sentence pauses. */
final class SahraSpeech {

    interface VoicesCallback {
        void on(List<Voice> voices);
    }

    private static SahraSpeech sInstance;

    private final Context mContext;
    private TextToSpeech mTts;
    private boolean mReady;
    private final List<Runnable> mWaiting = new ArrayList<>();

    private SahraSpeech(Context c) {
        mContext = c.getApplicationContext();
    }

    static synchronized SahraSpeech get(Context c) {
        if (sInstance == null) sInstance = new SahraSpeech(c);
        return sInstance;
    }

    private static android.content.SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE);
    }

    static String voiceName(Context c) {
        return prefs(c).getString("tts_voice", "");
    }

    static void setVoiceName(Context c, String n) {
        prefs(c).edit().putString("tts_voice", n).apply();
    }

    static float rate(Context c) {
        return prefs(c).getFloat("tts_rate", 1.0f);
    }

    static float pitch(Context c) {
        return prefs(c).getFloat("tts_pitch", 1.0f);
    }

    static void setRatePitch(Context c, float rate, float pitch) {
        prefs(c).edit().putFloat("tts_rate", rate).putFloat("tts_pitch", pitch).apply();
    }

    /** Runs the task once the speech engine is ready (starting it if needed). */
    private synchronized void withTts(Runnable r) {
        if (mReady) {
            r.run();
            return;
        }
        mWaiting.add(r);
        if (mTts == null) {
            mTts = new TextToSpeech(mContext, status -> {
                List<Runnable> run;
                synchronized (SahraSpeech.this) {
                    mReady = status == TextToSpeech.SUCCESS;
                    run = new ArrayList<>(mWaiting);
                    mWaiting.clear();
                }
                if (mReady) {
                    mTts.setLanguage(new Locale("tr", "TR"));
                    mTts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                        @Override
                        public void onStart(String id) {
                        }

                        @Override
                        public void onDone(String id) {
                            if ("sahra-end".equals(id)) {
                                Runnable d = mOnDone;
                                mOnDone = null;
                                if (d != null) d.run();
                            }
                        }

                        @Override
                        public void onError(String id) {
                        }
                    });
                    for (Runnable x : run) x.run();
                }
            });
        }
    }

    /** Turkish voices, best quality first. Not-installed voices are left out. */
    List<Voice> voices() {
        List<Voice> out = new ArrayList<>();
        if (mTts == null || !mReady) return out;
        try {
            Set<Voice> all = mTts.getVoices();
            if (all == null) return out;
            for (Voice v : all) {
                if (!"tr".equalsIgnoreCase(v.getLocale().getLanguage())) continue;
                if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                out.add(v);
            }
        } catch (Exception ignored) {
        }
        Collections.sort(out, (a, b) -> a.getQuality() != b.getQuality() ? b.getQuality() - a.getQuality() : a.getName().compareTo(b.getName()));
        return out;
    }

    /** Calls back on the UI thread once voices are available. */
    void loadVoices(final android.app.Activity a, final VoicesCallback cb) {
        withTts(() -> a.runOnUiThread(() -> cb.on(voices())));
    }

    private void applyVoice() {
        String chosen = voiceName(mContext);
        Voice pick = null;
        List<Voice> list = voices();
        for (Voice v : list) if (v.getName().equals(chosen)) pick = v;
        if (pick == null && !list.isEmpty()) pick = list.get(0);
        if (pick != null) mTts.setVoice(pick);
        mTts.setSpeechRate(rate(mContext));
        mTts.setPitch(pitch(mContext));
    }

    private volatile Runnable mOnDone;

    void stop() {
        mOnDone = null;
        SahraGemini.stop();
        if (mTts != null && mReady) mTts.stop();
    }

    /** Reads aloud and calls onDone (UI-agnostic thread) when finished; stop() cancels it. */
    void speak(final String text, final Runnable onDone) {
        stop();
        mOnDone = onDone;
        if (SahraGemini.cloudReady(mContext)) {
            SahraGemini.speak(mContext, text,
                SahraGemini.piperOn(mContext) ? SahraGemini.piperVoice(mContext) : SahraGemini.edgeOn(mContext) ? SahraGemini.edgeVoice(mContext) : SahraGemini.elevenOn(mContext) ? SahraGemini.elevenVoice(mContext) : SahraGemini.selected(mContext), rate(mContext), () -> {
                Runnable d = mOnDone;
                mOnDone = null;
                if (d != null) d.run();
            }, msg -> speakPhone(text, null));
        } else {
            speakPhone(text, null);
        }
    }

    /** Speaks sentence by sentence with small pauses, which sounds much more like a person. */
    void speak(final String text) {
        speak(text, null);
    }

    /** Speaks with a given voice (for previews) or the chosen one when voice is null. */
    void speakWith(final String text, final String voice) {
        stop();
        speakPhone(text, voice);
    }

    private void speakPhone(final String text, final String voice) {
        withTts(() -> {
            if (voice != null) {
                for (Voice v : voices()) if (v.getName().equals(voice)) mTts.setVoice(v);
                mTts.setSpeechRate(rate(mContext));
                mTts.setPitch(pitch(mContext));
            } else {
                applyVoice();
            }
            String[] parts = text.split("(?<=[.!?…:;])\\s+");
            boolean first = true;
            int n = 0;
            for (String p : parts) {
                String t = p.trim();
                if (t.isEmpty()) continue;
                mTts.speak(t, first ? TextToSpeech.QUEUE_FLUSH : TextToSpeech.QUEUE_ADD, null, "sahra" + (n++));
                boolean strong = t.endsWith(".") || t.endsWith("!") || t.endsWith("?") || t.endsWith("…");
                mTts.playSilentUtterance(strong ? 280 : 140, TextToSpeech.QUEUE_ADD, "sahra-p" + n);
                first = false;
            }
            mTts.playSilentUtterance(10, TextToSpeech.QUEUE_ADD, "sahra-end");
        });
    }
}
