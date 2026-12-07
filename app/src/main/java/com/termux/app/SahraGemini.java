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
        final String name, gender, desc, id;

        Voice(String n, String g, String d) {
            this(n, g, d, n);
        }

        Voice(String n, String g, String d, String i) {
            name = n;
            gender = g;
            desc = d;
            id = i;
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
    private static android.media.MediaPlayer sMp;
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
        if (err.contains("quota_exceeded") || err.contains("credits")) return "ElevenLabs kredin bitti. Planını kontrol et veya başka ses motoru seç.";
        if (err.contains("paid_plan_required") || err.contains("402")) return "Bu ses ücretli plan gerektiriyor, listeden başka ses seç.";
        if (err.contains("429")) return "Gemini ücretsiz günlük kotası doldu (yaklaşık 10 okuma/gün). Yarın dene, faturalandırmayı aç ya da Telefon sesine dön.";
        if (err.contains("400") && err.contains("voice")) return "Bu ses Gemini'de desteklenmiyor, başka ses seç.";
        if (err.contains("403") || err.contains("401")) return "API anahtarı geçersiz veya yetkisiz.";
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

    private static android.content.SharedPreferences sp(Context c) {
        return c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE);
    }

    /** "phone", "gemini" or "eleven". */
    static String engine(Context c) {
        return sp(c).getString("tts_engine", "phone");
    }

    static void setEngine(Context c, String e) {
        sp(c).edit().putString("tts_engine", e).apply();
    }

    static boolean engineOn(Context c) {
        return "gemini".equals(engine(c));
    }

    static boolean piperOn(Context c) {
        return "piper".equals(engine(c));
    }

    static String piperVoice(Context c) {
        String v = sp(c).getString("piper_voice", "antalia");
        return v.equals("ilkiz") ? v : "antalia";
    }

    static void selectPiper(Context c, String id) {
        sp(c).edit().putString("piper_voice", id).apply();
    }

    static boolean edgeOn(Context c) {
        return "edge".equals(engine(c));
    }

    static String edgeVoice(Context c) {
        String v = sp(c).getString("edge_voice", "tr-TR-EmelNeural|+0|+0");
        for (SahraGemini.Voice x : SahraEdge.voices()) if (x.id.equals(v)) return v;
        return "tr-TR-EmelNeural|+0|+0";
    }

    static void selectEdge(Context c, String id) {
        sp(c).edit().putString("edge_voice", id).apply();
    }

    static boolean elevenOn(Context c) {
        return "eleven".equals(engine(c));
    }

    /** True when the chosen cloud engine has its key. */
    static boolean cloudReady(Context c) {
        if (edgeOn(c) || piperOn(c)) return true;
        if (elevenOn(c)) return !elevenKey(c).isEmpty();
        return engineOn(c) && hasKey(c);
    }

    static String elevenKey(Context c) {
        return sp(c).getString("eleven_key", "").trim();
    }

    static void setElevenKey(Context c, String k) {
        sp(c).edit().putString("eleven_key", k.trim()).apply();
    }

    static String elevenVoice(Context c) {
        return sp(c).getString("eleven_voice", "21m00Tcm4TlvDq8ikWAM");
    }

    static void selectEleven(Context c, String id) {
        sp(c).edit().putString("eleven_voice", id).apply();
    }

    static List<Voice> fetchElevenVoices(Context c) throws Exception {
        String r = SahraProviders.get("https://api.elevenlabs.io/v1/voices", new String[][]{{"xi-api-key", elevenKey(c)}});
        JSONArray a = new JSONObject(r).getJSONArray("voices");
        List<Voice> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            JSONObject l = o.optJSONObject("labels");
            String g = l == null ? "" : l.optString("gender", "").toLowerCase();
            g = g.startsWith("f") ? "Kadın" : g.startsWith("m") ? "Erkek" : "Diğer";
            StringBuilder d = new StringBuilder();
            if (l != null) {
                for (String k : new String[]{"accent", "age", "descriptive", "use_case"}) {
                    String v = l.optString(k, "");
                    if (!v.isEmpty()) d.append(d.length() > 0 ? " · " : "").append(v.replace('_', ' '));
                }
            }
            if (d.length() == 0) d.append(o.optString("description", ""));
            out.add(new Voice(o.optString("name", "?"), g, d.toString(), o.getString("voice_id")));
        }
        if (out.isEmpty()) throw new Exception("Hesapta ses yok");
        return out;
    }

    private static void playEdge(Context c, String text, String voice, float rate, int gen, Runnable onDone, Err onError) {
        try {
            java.io.File f = new java.io.File(c.getCacheDir(), "gtts_" + engine(c) + "_" + Integer.toHexString((voice + "|" + rate + "|" + text).hashCode()) + (piperOn(c) ? ".wav" : ".mp3"));
            if (!f.isFile()) {
                byte[] mp3 = piperOn(c) ? SahraPiper.synth(c, voice, text, rate) : SahraEdge.synth(voice, text, rate, SahraSpeech.pitch(c));
                try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f)) {
                    fo.write(mp3);
                }
            }
            if (gen != sGen) return;
            android.media.MediaPlayer mp = new android.media.MediaPlayer();
            mp.setDataSource(f.getPath());
            mp.prepare();
            synchronized (SahraGemini.class) {
                if (gen != sGen) {
                    mp.release();
                    return;
                }
                sMp = mp;
            }
            mp.start();
            while (gen == sGen) {
                Thread.sleep(150);
                try {
                    if (!mp.isPlaying()) break;
                } catch (Exception e) {
                    return;
                }
            }
            if (gen == sGen && onDone != null) onDone.run();
        } catch (Exception e) {
            if (onError != null) onError.on(friendly(e.getMessage()));
        }
    }

    private static byte[] synthEleven(Context c, String voiceId, String text) throws Exception {
        java.net.HttpURLConnection con = (java.net.HttpURLConnection) new java.net.URL(
            "https://api.elevenlabs.io/v1/text-to-speech/" + voiceId + "?output_format=pcm_24000").openConnection();
        try {
            con.setRequestMethod("POST");
            con.setConnectTimeout(15000);
            con.setReadTimeout(90000);
            con.setRequestProperty("xi-api-key", elevenKey(c));
            con.setRequestProperty("Content-Type", "application/json");
            con.setDoOutput(true);
            String body = new JSONObject().put("text", text).put("model_id", "eleven_multilingual_v2").toString();
            try (java.io.OutputStream os = con.getOutputStream()) {
                os.write(body.getBytes("UTF-8"));
            }
            int code = con.getResponseCode();
            java.io.InputStream is = code >= 400 ? con.getErrorStream() : con.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while (is != null && (n = is.read(buf)) > 0) bo.write(buf, 0, n);
            if (code >= 400) throw new Exception("HTTP " + code + ": " + bo.toString("UTF-8"));
            return bo.toByteArray();
        } finally {
            con.disconnect();
        }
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
        try {
            if (sMp != null) sMp.release();
        } catch (Exception ignored) {
        }
        sMp = null;
    }

    /** Synthesizes and plays in a background thread. onError gets a short message; onDone runs when finished. */
    static void speak(final Context c, final String text, final String voice, final float rate,
                      final Runnable onDone, final Err onError) {
        stop();
        final int gen = sGen;
        new Thread(() -> {
            if (edgeOn(c) || piperOn(c)) {
                playEdge(c, text, voice, rate, gen, onDone, onError);
                return;
            }
            String err = null;
            byte[] pcm = null;
            java.io.File cache = new java.io.File(c.getCacheDir(), "gtts_" + Integer.toHexString((engine(c) + voice + "|" + text).hashCode()) + ".pcm");
            if (text.length() <= 240 && cache.isFile()) {
                try {
                    pcm = java.nio.file.Files.readAllBytes(cache.toPath());
                } catch (Throwable ignored) {
                }
            }
            if (pcm == null && elevenOn(c)) {
                try {
                    pcm = synthEleven(c, voice, text);
                } catch (Exception e) {
                    err = e.getMessage();
                }
            }
            for (String model : elevenOn(c) ? new String[0] : MODELS) {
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
