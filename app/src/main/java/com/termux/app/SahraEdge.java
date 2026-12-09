package com.termux.app;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Microsoft Edge "read aloud" voices (free, no key). This is not an official API: it imitates the Edge browser
 * and can stop working whenever Microsoft changes it.
 */
final class SahraEdge {

    private static final String TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4";
    private static final String CHROME = "130.0.2849.68";
    private static final String URL = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1";

    /** id = voice|rate%|pitchHz */
    static final String[][] PROFILES = {
        {"Emel · doğal", "tr-TR-EmelNeural", "+0", "+0", "Türkçe ana ses, düz ve doğal"},
        {"Emel · sakin", "tr-TR-EmelNeural", "-10", "-4", "Daha yavaş ve yumuşak"},
        {"Emel · enerjik", "tr-TR-EmelNeural", "+10", "+6", "Canlı ve hızlı"},
        {"Emel · anlatıcı", "tr-TR-EmelNeural", "-5", "-2", "Hikâye anlatır gibi"},
        {"Emel · genç", "tr-TR-EmelNeural", "+5", "+12", "Daha ince, genç ton"},
        {"Ava (çok dilli)", "en-US-AvaMultilingualNeural", "+0", "+0", "Çok dilli ses, Türkçeyi okur"},
        {"Emma (çok dilli)", "en-US-EmmaMultilingualNeural", "+0", "+0", "Çok dilli ses, Türkçeyi okur"},
        {"Vivienne (çok dilli)", "fr-FR-VivienneMultilingualNeural", "+0", "+0", "Çok dilli ses, Fransız aksanı olabilir"},
        {"Seraphina (çok dilli)", "de-DE-SeraphinaMultilingualNeural", "+0", "+0", "Çok dilli ses, Alman aksanı olabilir"},
        {"Thalita (çok dilli)", "pt-BR-ThalitaMultilingualNeural", "+0", "+0", "Çok dilli ses, Portekiz aksanı olabilir"},
        {"Ahmet", "tr-TR-AhmetNeural", "+0", "+0", "Türkçe erkek ses"},
    };

    static List<SahraGemini.Voice> voices() {
        List<SahraGemini.Voice> out = new ArrayList<>();
        for (String[] p : PROFILES) {
            out.add(new SahraGemini.Voice(p[0], p[1].contains("Ahmet") ? "Erkek" : "Kadın", p[4], p[1] + "|" + p[2] + "|" + p[3]));
        }
        return out;
    }

    private static String gec() throws Exception {
        long t = System.currentTimeMillis() / 1000L + 11644473600L;
        t -= t % 300;
        String s = (t * 10000000L) + TOKEN;
        byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes("US-ASCII"));
        StringBuilder sb = new StringBuilder();
        for (byte b : d) sb.append(String.format("%02X", b));
        return sb.toString();
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&apos;").replace("\"", "&quot;");
    }

    private static String signed(int v, String unit) {
        return (v >= 0 ? "+" : "") + v + unit;
    }

    /** Returns MP3 bytes. Blocking. id is voice|rate|pitch; extraRate/extraPitch come from the sliders. */
    static byte[] synth(String id, String text, float rate, float pitch) throws Exception {
        String[] p = id.split("\\|");
        int r = Integer.parseInt(p[1].replace("+", "")) + Math.round((rate - 1f) * 100f);
        int hz = Integer.parseInt(p[2].replace("+", "")) + Math.round((pitch - 1f) * 50f);
        String ts = new java.text.SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US).format(new java.util.Date());
        final String reqId = UUID.randomUUID().toString().replace("-", "");
        String ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='tr-TR'><voice name='" + p[0]
            + "'><prosody pitch='" + signed(hz, "Hz") + "' rate='" + signed(r, "%") + "' volume='+0%'>" + esc(text) + "</prosody></voice></speak>";
        String url = URL + "?TrustedClientToken=" + TOKEN + "&Sec-MS-GEC=" + gec() + "&Sec-MS-GEC-Version=1-" + CHROME
            + "&ConnectionId=" + reqId;
        Request req = new Request.Builder().url(url)
            .header("Pragma", "no-cache").header("Cache-Control", "no-cache")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + CHROME
                + " Safari/537.36 Edg/" + CHROME)
            .header("Accept-Language", "en-US,en;q=0.9").build();
        final ByteArrayOutputStream audio = new ByteArrayOutputStream();
        final CountDownLatch done = new CountDownLatch(1);
        final String[] error = new String[1];
        OkHttpClient client = new OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build();
        final String cfg = "X-Timestamp:" + ts + "\r\nContent-Type:application/json; charset=utf-8\r\nPath:speech.config\r\n\r\n"
            + "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},"
            + "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}\r\n";
        final String msg = "X-RequestId:" + reqId + "\r\nContent-Type:application/ssml+xml\r\nX-Timestamp:" + ts + "Z\r\nPath:ssml\r\n\r\n" + ssml;
        WebSocket ws = client.newWebSocket(req, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket w, Response resp) {
                w.send(cfg);
                w.send(msg);
            }

            @Override
            public void onMessage(WebSocket w, String t) {
                if (t.contains("Path:turn.end")) {
                    done.countDown();
                    w.close(1000, null);
                }
            }

            @Override
            public void onMessage(WebSocket w, ByteString b) {
                byte[] d = b.toByteArray();
                if (d.length < 2) return;
                int hl = ((d[0] & 0xFF) << 8) | (d[1] & 0xFF);
                if (d.length > 2 + hl) {
                    String head = new String(d, 2, hl, java.nio.charset.StandardCharsets.US_ASCII);
                    if (head.contains("Path:audio")) audio.write(d, 2 + hl, d.length - 2 - hl);
                }
            }

            @Override
            public void onFailure(WebSocket w, Throwable t, Response resp) {
                error[0] = resp != null ? "Edge sesi reddetti (HTTP " + resp.code() + ")" : "Edge sesi bağlantı hatası: " + t.getMessage();
                done.countDown();
            }
        });
        boolean ok = done.await(40, TimeUnit.SECONDS);
        ws.cancel();
        if (error[0] != null) throw new Exception(error[0]);
        if (!ok || audio.size() == 0) throw new Exception("Edge sesi yanıt vermedi");
        return audio.toByteArray();
    }
}
