package com.termux.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.provider.DocumentsContract;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Backs up and restores the Termux home folder as a .tar.gz at a place the user picks. */
final class SahraBackup {
    private SahraBackup() {}

    static final int REQ_SAVE = 7731, REQ_OPEN = 7732, REQ_TREE = 7733;
    private static final int JOB_ID = 7734;
    /** key, label, backups kept. */
    static final Object[][] KINDS = {
        {"daily", "Günlük", 7},
        {"weekly", "Haftalık", 4},
        {"monthly", "Aylık", 12},
    };
    static final String[] DAYS = {"Pazar", "Pazartesi", "Salı", "Çarşamba", "Perşembe", "Cuma", "Cumartesi"};
    private static volatile boolean sBusy;

    static void pickSave(Activity a) {
        String name = "sahra-yedek-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".tar.gz";
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/gzip");
        i.putExtra(Intent.EXTRA_TITLE, name);
        a.startActivityForResult(i, REQ_SAVE);
    }

    static void pickFolder(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        a.startActivityForResult(i, REQ_TREE);
    }

    static void pickOpen(Activity a) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        a.startActivityForResult(i, REQ_OPEN);
    }

    /** Returns true when the result belonged to the backup feature. */
    static boolean onResult(final Activity a, int req, int result, Intent data) {
        if (req != REQ_SAVE && req != REQ_OPEN && req != REQ_TREE) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        final Uri uri = data.getData();
        if (req == REQ_TREE) {
            try {
                a.getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (Exception e) {
                toast(a, "Klasör izni alınamadı: " + e.getMessage());
                return true;
            }
            prefs(a).edit().putString("auto_tree", uri.toString()).apply();
            reschedule(a);
            toast(a, "Yedek klasörü seçildi");
            return true;
        }
        if (req == REQ_SAVE) {
            toast(a, "Yedekleniyor… büyük klasörlerde birkaç dakika sürebilir");
            new Thread(() -> backup(a, uri)).start();
        } else {
            new AlertDialog.Builder(a)
                .setTitle("Geri yüklensin mi?")
                .setMessage("Yedekteki dosyalar ana dizinine açılır. Aynı adlı dosyaların üstüne yazılır; yedekte olmayan dosyalara dokunulmaz.")
                .setNegativeButton("Vazgeç", null)
                .setPositiveButton("Geri yükle", (d, w) -> {
                    toast(a, "Geri yükleniyor…");
                    new Thread(() -> restore(a, uri)).start();
                }).show();
        }
        return true;
    }

    private static void backup(Activity a, Uri uri) {
        if (!claim(a)) return;
        File tmp = new File(a.getCacheDir(), "sahra-yedek.tar.gz");
        try {
            String files = TermuxConstants.TERMUX_FILES_DIR_PATH;
            String out = sh("tar -czf '" + tmp.getAbsolutePath() + "' --exclude=home/storage --exclude=home/.cache --exclude=home/.npm -C '" + files + "' home");
            if (!tmp.exists() || tmp.length() == 0) {
                toast(a, "Yedek alınamadı: " + out.trim());
                return;
            }
            try (InputStream in = new FileInputStream(tmp); OutputStream os = a.getContentResolver().openOutputStream(uri, "w")) {
                if (os == null) throw new IllegalStateException("Hedef açılamadı");
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) os.write(b, 0, n);
            }
            toast(a, "Yedek hazır (" + (tmp.length() / 1024 / 1024 + 1) + " MB)");
        } catch (Exception e) {
            toast(a, "Yedek alınamadı: " + e.getMessage());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            sBusy = false;
        }
    }

    private static void restore(Activity a, Uri uri) {
        if (!claim(a)) return;
        File tmp = new File(a.getCacheDir(), "sahra-geri.tar.gz");
        try {
            try (InputStream in = a.getContentResolver().openInputStream(uri); OutputStream os = new FileOutputStream(tmp)) {
                if (in == null) throw new IllegalStateException("Dosya açılamadı");
                byte[] b = new byte[65536];
                int n;
                while ((n = in.read(b)) > 0) os.write(b, 0, n);
            }
            String list = sh("tar -tzf '" + tmp.getAbsolutePath() + "' | head -3");
            if (!list.contains("home/")) {
                toast(a, "Bu dosya bir Sahra/Termux ana dizin yedeği gibi görünmüyor (home/ yok)");
                return;
            }
            String out = sh("tar -xzf '" + tmp.getAbsolutePath() + "' -C '" + TermuxConstants.TERMUX_FILES_DIR_PATH + "'; echo KOD=$?");
            if (out.contains("KOD=0")) toast(a, "Geri yüklendi. Projeler sayfasını yeniden aç.");
            else toast(a, "Geri yüklenirken hata: " + out.trim());
        } catch (Exception e) {
            toast(a, "Geri yüklenemedi: " + e.getMessage());
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            sBusy = false;
        }
    }


    // ---- Automatic backups ----

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("sahra_backup", Context.MODE_PRIVATE);
    }

    static boolean autoOn(Context c, String kind) {
        return prefs(c).getBoolean("auto_" + kind, false);
    }

    static String treeName(Context c) {
        String t = prefs(c).getString("auto_tree", "");
        if (t.isEmpty()) return "";
        try {
            return Uri.decode(DocumentsContract.getTreeDocumentId(Uri.parse(t)));
        } catch (Exception e) {
            return t;
        }
    }

    static String lastStatus(Context c) {
        return prefs(c).getString("auto_status", "Henüz otomatik yedek alınmadı");
    }

    static void setAuto(Context c, String kind, boolean on) {
        SharedPreferences.Editor e = prefs(c).edit().putBoolean("auto_" + kind, on);
        // A newly enabled backup waits for its next planned time instead of running at once.
        if (on) e.putLong("last_" + kind, System.currentTimeMillis());
        e.apply();
        reschedule(c);
    }

    static int hour(Context c) { return prefs(c).getInt("auto_hour", 3); }
    static int minute(Context c) { return prefs(c).getInt("auto_min", 0); }
    /** Calendar.SUNDAY..SATURDAY (1..7). */
    static int weekday(Context c) { return prefs(c).getInt("auto_wday", Calendar.SUNDAY); }
    static int monthDay(Context c) { return prefs(c).getInt("auto_mday", 1); }

    static void setTime(Context c, int h, int m) {
        prefs(c).edit().putInt("auto_hour", h).putInt("auto_min", m).apply();
        reschedule(c);
    }

    static void setWeekday(Context c, int d) {
        prefs(c).edit().putInt("auto_wday", d).apply();
        reschedule(c);
    }

    static void setMonthDay(Context c, int d) {
        prefs(c).edit().putInt("auto_mday", d).apply();
        reschedule(c);
    }

    static String timeText(Context c) {
        return String.format(Locale.US, "%02d:%02d", hour(c), minute(c));
    }

    static String when(Context c, String kind) {
        switch (kind) {
            case "daily": return "Her gün " + timeText(c);
            case "weekly": return "Her " + DAYS[weekday(c) - 1] + " " + timeText(c);
            default: return "Her ayın " + monthDay(c) + ". günü " + timeText(c);
        }
    }

    /** The latest planned time at or before ref (next=false) or the first planned time after ref (next=true). */
    static long slot(Context c, String kind, long ref, boolean next) {
        Calendar cal = Calendar.getInstance();
        for (int off = next ? 0 : 0; off <= 70; off++) {
            cal.setTimeInMillis(ref);
            cal.add(Calendar.DAY_OF_YEAR, next ? off : -off);
            cal.set(Calendar.HOUR_OF_DAY, hour(c));
            cal.set(Calendar.MINUTE, minute(c));
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            boolean day = kind.equals("daily")
                || (kind.equals("weekly") && cal.get(Calendar.DAY_OF_WEEK) == weekday(c))
                || (kind.equals("monthly") && cal.get(Calendar.DAY_OF_MONTH) == monthDay(c));
            if (!day) continue;
            long t = cal.getTimeInMillis();
            if (next ? t > ref : t <= ref) return t;
        }
        return next ? ref + 24L * 3600_000L : 0;
    }

    /** Plans (or cancels) the job that fires at the next chosen backup time. */
    static void reschedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            long now = System.currentTimeMillis();
            long first = Long.MAX_VALUE;
            for (Object[] k : KINDS) {
                if (autoOn(c, (String) k[0])) first = Math.min(first, slot(c, (String) k[0], now, true));
            }
            if (first == Long.MAX_VALUE || prefs(c).getString("auto_tree", "").isEmpty()) {
                js.cancel(JOB_ID);
                return;
            }
            long delay = Math.max(first - now, 1000L);
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, SahraBackupJob.class))
                .setMinimumLatency(delay)
                .setOverrideDeadline(delay + 20L * 60_000L)
                .setPersisted(true)
                .build();
            js.schedule(job);
        } catch (Exception ignored) {
        }
    }

    /** Creates every backup whose planned time has passed since its last run. */
    static void runDue(Context c) {
        if (!claimQuiet()) return;
        try {
            String tree = prefs(c).getString("auto_tree", "");
            if (tree.isEmpty()) return;
            long now = System.currentTimeMillis();
            File tmp = null;
            StringBuilder done = new StringBuilder();
            for (Object[] k : KINDS) {
                String key = (String) k[0];
                if (!autoOn(c, key)) continue;
                long last = prefs(c).getLong("last_" + key, 0);
                long due = slot(c, key, now, false);
                if (due <= last) continue;
                if (tmp == null) {
                    tmp = new File(c.getCacheDir(), "sahra-otomatik.tar.gz");
                    sh("tar -czf '" + tmp.getAbsolutePath() + "' --exclude=home/storage --exclude=home/.cache --exclude=home/.npm -C '" + TermuxConstants.TERMUX_FILES_DIR_PATH + "' home");
                    if (!tmp.exists() || tmp.length() == 0) {
                        prefs(c).edit().putString("auto_status", "Son deneme başarısız: yedek oluşturulamadı").apply();
                        return;
                    }
                }
                String prefix = "sahra-" + key + "-";
                String name = prefix + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".tar.gz";
                saveToTree(c, Uri.parse(tree), name, tmp);
                prune(c, Uri.parse(tree), prefix, (Integer) k[2]);
                prefs(c).edit().putLong("last_" + key, due).apply();
                done.append(k[1]).append(' ');
            }
            if (tmp != null) {
                long mb = tmp.length() / 1024 / 1024 + 1;
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                prefs(c).edit().putString("auto_status", "Son otomatik yedek: " + new SimpleDateFormat("d MMM HH:mm", new Locale("tr")).format(new Date())
                    + " · " + done.toString().trim() + " · " + mb + " MB").apply();
            }
        } catch (Exception e) {
            prefs(c).edit().putString("auto_status", "Son deneme başarısız: " + e.getMessage()).apply();
        } finally {
            sBusy = false;
        }
    }

    /** Makes one backup in the chosen folder right now (to test the setting). */
    static void runNow(final Activity a) {
        final String tree = prefs(a).getString("auto_tree", "");
        if (tree.isEmpty()) {
            toast(a, "Önce yedek klasörünü seç");
            return;
        }
        toast(a, "Yedekleniyor…");
        new Thread(() -> {
            if (!claim(a)) return;
            File tmp = new File(a.getCacheDir(), "sahra-simdi.tar.gz");
            try {
                sh("tar -czf '" + tmp.getAbsolutePath() + "' --exclude=home/storage --exclude=home/.cache --exclude=home/.npm -C '" + TermuxConstants.TERMUX_FILES_DIR_PATH + "' home");
                if (!tmp.exists() || tmp.length() == 0) throw new IllegalStateException("yedek oluşturulamadı");
                saveToTree(a, Uri.parse(tree), "sahra-elle-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".tar.gz", tmp);
                String msg = "Yedek klasöre kaydedildi (" + (tmp.length() / 1024 / 1024 + 1) + " MB)";
                prefs(a).edit().putString("auto_status", msg + " · " + new SimpleDateFormat("d MMM HH:mm", new Locale("tr")).format(new Date())).apply();
                toast(a, msg);
            } catch (Exception e) {
                toast(a, "Yedek alınamadı: " + e.getMessage());
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                sBusy = false;
            }
        }).start();
    }

    /** Catches up on a planned backup that was missed (phone off or job delayed), then plans the next one. */
    static void checkOnLaunch(final Context c) {
        boolean any = false;
        for (Object[] k : KINDS) if (autoOn(c, (String) k[0])) any = true;
        if (!any) return;
        new Thread(() -> {
            runDue(c.getApplicationContext());
            reschedule(c.getApplicationContext());
        }).start();
    }

    private static synchronized boolean claimQuiet() {
        if (sBusy) return false;
        sBusy = true;
        return true;
    }

    private static void saveToTree(Context c, Uri tree, String name, File src) throws Exception {
        Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
        Uri doc = DocumentsContract.createDocument(c.getContentResolver(), parent, "application/gzip", name);
        if (doc == null) throw new IllegalStateException("Dosya oluşturulamadı");
        try (InputStream in = new FileInputStream(src); OutputStream os = c.getContentResolver().openOutputStream(doc, "w")) {
            if (os == null) throw new IllegalStateException("Hedef açılamadı");
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) os.write(b, 0, n);
        }
    }

    private static void prune(Context c, Uri tree, String prefix, int keep) {
        try {
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
            java.util.List<String[]> found = new java.util.ArrayList<>();
            try (Cursor cur = c.getContentResolver().query(children, new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                while (cur != null && cur.moveToNext()) {
                    String n = cur.getString(1);
                    if (n != null && n.startsWith(prefix)) found.add(new String[]{cur.getString(0), n});
                }
            }
            java.util.Collections.sort(found, (x, y) -> y[1].compareTo(x[1]));
            for (int i = keep; i < found.size(); i++) {
                try {
                    DocumentsContract.deleteDocument(c.getContentResolver(), DocumentsContract.buildDocumentUriUsingTree(tree, found.get(i)[0]));
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }

    private static synchronized boolean claim(Activity a) {
        if (sBusy) {
            toast(a, "Başka bir yedekleme işlemi sürüyor");
            return false;
        }
        sBusy = true;
        return true;
    }

    /** Runs a shell command with the Termux environment, up to 15 minutes. */
    private static String sh(String command) throws Exception {
        String prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH;
        ProcessBuilder pb = new ProcessBuilder(prefix + "/bin/bash", "-c", command);
        pb.directory(new File(TermuxConstants.TERMUX_HOME_DIR_PATH));
        Map<String, String> env = pb.environment();
        env.put("HOME", TermuxConstants.TERMUX_HOME_DIR_PATH);
        env.put("PREFIX", prefix);
        env.put("PATH", prefix + "/bin");
        env.put("TMPDIR", prefix + "/tmp");
        env.put("LANG", "en_US.UTF-8");
        env.put("ANDROID_DATA", "/data");
        env.put("ANDROID_ROOT", "/system");
        File preload = new File(prefix + "/lib/libtermux-exec.so");
        if (preload.exists()) env.put("LD_PRELOAD", preload.getAbsolutePath());
        pb.redirectErrorStream(true);
        pb.redirectInput(new File("/dev/null"));
        Process p = pb.start();
        StringBuilder sb = new StringBuilder();
        try (InputStream in = p.getInputStream()) {
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) > 0) {
                if (sb.length() < 4000) sb.append(new String(b, 0, n, "UTF-8"));
            }
        }
        if (!p.waitFor(15, TimeUnit.MINUTES)) p.destroyForcibly();
        return sb.toString();
    }

    private static void toast(final Context c, final String m) {
        if (c instanceof Activity) ((Activity) c).runOnUiThread(() -> Toast.makeText(c, m, Toast.LENGTH_LONG).show());
    }
}
