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

    /** Best effort: asks the API for its voice list (with gender). Blocking; call off the UI thread. */
    static List<Voice> fetchVoices(Context c) {
        List<Voice> out = new ArrayList<>();
        try {
            String r = SahraProviders.get(BASE + "voices?type=prebuilt&page_size=100",
                new String[][]{{"x-goog-api-key", key(c)}});
            JSONArray a = new JSONObject(r).optJSONArray("voices");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    String n = o.optString("display_name", o.optString("displayName", ""));
                    if (n.isEmpty()) n = o.optString("name", "");
                    n = n.substring(n.lastIndexOf('/') + 1);
                    String g = o.optString("gender", "").toUpperCase();
                    g = g.startsWith("F") ? "Kadın" : g.startsWith("M") ? "Erkek" : "";
                    if (!n.isEmpty() && !g.isEmpty()) out.add(new Voice(n, g, o.optString("description", "")));
                }
            }
        } catch (Exception ignored) {
        }
        return out.size() >= 6 ? out : fallback();
    }

    static String selected(Context c) {
        return c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).getString("tts_gemini_voice", "Kore");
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
            for (String model : MODELS) {
                try {
                    pcm = synth(c, model, text, voice);
                    err = null;
                    break;
                } catch (Exception e) {
                    err = e.getMessage();
                }
            }
            if (pcm == null) {
                if (onError != null) onError.on(err == null ? "Ses alınamadı" : err);
                return;
            }
            if (gen != sGen) return;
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
