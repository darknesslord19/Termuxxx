package com.termux.app;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Gemini text-to-speech: realistic voices with a known gender, played straight from the API. */
final class SahraGemini {

    static final class Voice {
        final String name, gender, desc;

        Voice(String n, String g, String d) {
            name = n;
            gender = g;
            desc = d;
        }
    }

    /** gender: K = kadın, E = erkek. Shown to the person; the API list overrides when it answers. */
    static final String[][] FALLBACK = {
        {"Zephyr", "K", "Parlak"}, {"Kore", "K", "Kararlı"}, {"Leda", "K", "Genç"}, {"Aoede", "K", "Rahat"},
        {"Callirrhoe", "K", "Rahat, sakin"}, {"Autonoe", "K", "Parlak"}, {"Despina", "K", "Yumuşak akıcı"},
        {"Erinome", "K", "Net"}, {"Laomedeia", "K", "Neşeli"}, {"Achernar", "K", "Yumuşak"},
        {"Gacrux", "K", "Olgun"}, {"Pulcherrima", "K", "Dolgun"}, {"Vindemiatrix", "K", "Nazik"},
        {"Sulafat", "K", "Sıcak"},
        {"Puck", "E", "Neşeli"}, {"Charon", "E", "Bilgilendirici"}, {"Fenrir", "E", "Heyecanlı"},
        {"Orus", "E", "Kararlı"}, {"Enceladus", "E", "Nefesli"}, {"Iapetus", "E", "Net"},
        {"Umbriel", "E", "Rahat"}, {"Algieba", "E", "Pürüzsüz"}, {"Algenib", "E", "Çatlak, kalın"},
        {"Rasalgethi", "E", "Bilgilendirici"}, {"Alnilam", "E", "Kararlı"}, {"Schedar", "E", "Dengeli"},
        {"Achird", "E", "Samimi"}, {"Zubenelgenubi", "E", "Gündelik"}, {"Sadachbia", "E", "Canlı"},
        {"Sadaltager", "E", "Bilgili"},
    };

    private static final String[] MODELS = {"gemini-2.5-flash-preview-tts", "gemini-3.1-flash-tts-preview"};
    private static final String BASE = "https://generativelanguage.googleapis.com/v1beta/";

    interface Err {
        void on(String msg);
    }

    private static AudioTrack sTrack;
    private static volatile int sGen;

    static String key(Context c) {
        try {
            return SahraProviders.key(c, SahraProviders.provider("gemini"));
        } catch (Exception e) {
            return "";
        }
    }

    static boolean hasKey(Context c) {
        String k = key(c);
        return k != null && !k.trim().isEmpty();
    }

    static List<Voice> fallback() {
        List<Voice> out = new ArrayList<>();
        for (String[] f : FALLBACK) out.add(new Voice(f[0], f[1].equals("K") ? "Kadın" : "Erkek", f[2]));
        return out;
    }

    /** Only the documented prebuilt voices are usable; the API list just corrects genders when it answers. */
    static List<Voice> fetchVoices(Context c) {
        List<Voice> base = fallback();
        try {
            String r = SahraProviders.get(BASE + "voices?type=prebuilt&page_size=200",
                new String[][]{{"x-goog-api-key", key(c)}});
            JSONArray a = new JSONObject(r).optJSONArray("voices");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    String n = o.optString("display_name", o.optString("displayName", o.optString("name", "")));
                    n = n.substring(n.lastIndexOf('/') + 1);
                    String g = o.optString("gender", "").toUpperCase();
                    g = g.startsWith("F") ? "Kadın" : g.startsWith("M") ? "Erkek" : "";
                    if (g.isEmpty()) continue;
                    for (int k = 0; k < base.size(); k++) {
                        if (base.get(k).name.equalsIgnoreCase(n)) {
                            base.set(k, new Voice(base.get(k).name, g, base.get(k).desc));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return base;
    }

    static String friendly(String err) {
        if (err == null) return "Ses alınamadı";
        if (err.contains("429")) return "Gemini ücretsiz günlük kotası doldu (yaklaşık 10 okuma/gün). Yarın dene, faturalandırmayı aç ya da Telefon sesine dön.";
        if (err.contains("400") && err.contains("voice")) return "Bu ses Gemini'de desteklenmiyor, başka ses seç.";
        if (err.contains("403") || err.contains("401")) return "Gemini anahtarı geçersiz veya yetkisiz.";
        return err;
    }

    static String selected(Context c) {
        String v = c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).getString("tts_gemini_voice", "Kore");
        for (String[] f : FALLBACK) if (f[0].equals(v)) return v;
        return "Kore";
    }

    static void select(Context c, String v) {
        c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).edit().putString("tts_gemini_voice", v).apply();
    }

    static boolean engineOn(Context c) {
        return "gemini".equals(c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).getString("tts_engine", "phone"));
    }

    static void setEngine(Context c, boolean gemini) {
        c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).edit().putString("tts_engine", gemini ? "gemini" : "phone").apply();
    }

    static synchronized void stop() {
        sGen++;
        try {
            if (sTrack != null) {
                sTrack.stop();
                sTrack.release();
            }
        } catch (Exception ignored) {
        }
        sTrack = null;
    }

    /** Synthesizes and plays in a background thread. onError gets a short message; onDone runs when finished. */
    static void speak(final Context c, final String text, final String voice, final float rate,
                      final Runnable onDone, final Err onError) {
        stop();
        final int gen = sGen;
        new Thread(() -> {
            String err = null;
            byte[] pcm = null;
            java.io.File cache = new java.io.File(c.getCacheDir(), "gtts_" + Integer.toHexString((voice + "|" + text).hashCode()) + ".pcm");
            if (text.length() <= 240 && cache.isFile()) {
                try {
                    pcm = java.nio.file.Files.readAllBytes(cache.toPath());
                } catch (Throwable ignored) {
                }
            }
            for (String model : MODELS) {
                if (pcm != null) break;
                try {
                    pcm = synth(c, model, text, voice);
                    err = null;
                    break;
                } catch (Exception e) {
                    err = e.getMessage();
                }
            }
            if (pcm == null) {
                if (onError != null) onError.on(friendly(err));
                return;
            }
            if (gen != sGen) return;
            if (text.length() <= 240 && !cache.isFile()) {
                try (java.io.FileOutputStream fo = new java.io.FileOutputStream(cache)) {
                    fo.write(pcm);
                } catch (Throwable ignored) {
                }
            }
            try {
                AudioTrack t = new AudioTrack(AudioManager.STREAM_MUSIC, 24000, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, pcm.length, AudioTrack.MODE_STATIC);
                t.write(pcm, 0, pcm.length);
                synchronized (SahraGemini.class) {
                    if (gen != sGen) {
                        t.release();
                        return;
                    }
                    sTrack = t;
                }
                try {
                    t.setPlaybackRate((int) (24000 * Math.max(0.5f, Math.min(1.5f, rate))));
                } catch (Exception ignored) {
                }
                t.play();
                long ms = pcm.length / 2L * 1000L / 24000L;
                long end = System.currentTimeMillis() + ms + 400;
                while (gen == sGen && System.currentTimeMillis() < end) Thread.sleep(120);
                if (gen == sGen && onDone != null) onDone.run();
            } catch (Exception e) {
                if (onError != null) onError.on("Oynatma hatası: " + e.getMessage());
            }
        }).start();
    }

    private static byte[] synth(Context c, String model, String text, String voice) throws Exception {
        JSONObject body = new JSONObject()
            .put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", text)))))
            .put("generationConfig", new JSONObject()
                .put("responseModalities", new JSONArray().put("AUDIO"))
                .put("speechConfig", new JSONObject().put("voiceConfig", new JSONObject()
                    .put("prebuiltVoiceConfig", new JSONObject().put("voiceName", voice)))));
        String r = SahraProviders.post(BASE + "models/" + model + ":generateContent",
            new String[][]{{"x-goog-api-key", key(c)}, {"Content-Type", "application/json"}}, body.toString());
        JSONArray parts = new JSONObject(r).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts");
        for (int i = 0; i < parts.length(); i++) {
            JSONObject inl = parts.getJSONObject(i).optJSONObject("inlineData");
            if (inl == null) inl = parts.getJSONObject(i).optJSONObject("inline_data");
            if (inl != null) return Base64.decode(inl.getString("data"), Base64.DEFAULT);
        }
        throw new Exception("Yanıtta ses yok");
    }
}
