package com.termux.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;

import com.termux.shared.termux.TermuxConstants;
import com.termux.shared.termux.TermuxConstants.TERMUX_APP.TERMUX_SERVICE;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/** Local Turkish voices (Piper) served from a small server inside Termux's Ubuntu (proot). */
final class SahraPiper {

    private static final String BASE = "http://127.0.0.1:8765";

    static File dir() {
        File d = new File(SahraAgent.home(), "sahra-piper");
        d.mkdirs();
        return d;
    }

    static boolean installed() {
        return new File(dir(), ".kurulu").exists();
    }

    static List<SahraGemini.Voice> voices() {
        List<SahraGemini.Voice> out = new ArrayList<>();
        out.add(new SahraGemini.Voice("Antalia", "Kadın", "Topluluk modeli (CC BY 4.0). Dinleyip doğrula", "antalia"));
        out.add(new SahraGemini.Voice("İlkiz", "Kadın", "Topluluk modeli (MIT). Dinleyip doğrula", "ilkiz"));
        return out;
    }

    static void installAssets(Context c) throws Exception {
        for (String n : new String[]{"motor.py", "kur.sh", "baslat.sh"}) {
            try (InputStream in = c.getAssets().open("piper/" + n); OutputStream os = new FileOutputStream(new File(dir(), n))) {
                byte[] b = new byte[8192];
                int r;
                while ((r = in.read(b)) > 0) os.write(b, 0, r);
            }
            new File(dir(), n).setExecutable(true);
        }
    }

    static boolean ping() {
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(BASE + "/").openConnection();
            con.setConnectTimeout(700);
            con.setReadTimeout(700);
            boolean ok = con.getResponseCode() == 200;
            con.disconnect();
            return ok;
        } catch (Exception e) {
            return false;
        }
    }

    /** Opens a Termux session that installs everything (visible, takes a few minutes). */
    static void startSetup(Activity a) throws Exception {
        installAssets(a);
        Intent i = new Intent(TERMUX_SERVICE.ACTION_SERVICE_EXECUTE);
        i.setData(android.net.Uri.fromFile(new File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH + "/bash")));
        i.putExtra(TERMUX_SERVICE.EXTRA_ARGUMENTS, new String[]{new File(dir(), "kur.sh").getPath()});
        i.putExtra(TERMUX_SERVICE.EXTRA_WORKDIR, SahraAgent.home().getPath());
        i.setClass(a, TermuxService.class);
        a.startService(i);
        Intent open = new Intent(a, TermuxActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        a.startActivity(open);
    }

    /** Starts the server in the background if needed. Blocking (up to ~90 s for the first start). */
    static void ensureRunning(Context c) throws Exception {
        if (!installed()) throw new Exception("Yerel ses kurulu değil. Ses ayarı > Yerel > Kurulumu başlat");
        if (ping()) return;
        installAssets(c);
        SahraAgent.run(c, "bash ~/sahra-piper/baslat.sh");
        for (int i = 0; i < 90; i++) {
            Thread.sleep(1000);
            if (ping()) return;
        }
        throw new Exception("Yerel ses sunucusu açılmadı (~/sahra-piper/motor.log dosyasına bak)");
    }

    /** WAV bytes. Blocking. */
    static byte[] synth(Context c, String voice, String text, float rate) throws Exception {
        ensureRunning(c);
        HttpURLConnection con = (HttpURLConnection) new URL(BASE + "/tts").openConnection();
        try {
            con.setRequestMethod("POST");
            con.setConnectTimeout(5000);
            con.setReadTimeout(120000);
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            String body = "metin=" + URLEncoder.encode(text, "UTF-8") + "&hiz=" + (Math.max(0.5f, Math.min(1.5f, rate)))
                + "&ses=" + URLEncoder.encode(voice, "UTF-8");
            try (OutputStream os = con.getOutputStream()) {
                os.write(body.getBytes("UTF-8"));
            }
            int code = con.getResponseCode();
            if (code != 200) throw new Exception("Yerel ses hatası (HTTP " + code + "). İlk kullanımda model indirilir, ~/sahra-piper/motor.log'a bak");
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            try (InputStream is = con.getInputStream()) {
                while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            }
            return bo.toByteArray();
        } finally {
            con.disconnect();
        }
    }
}
