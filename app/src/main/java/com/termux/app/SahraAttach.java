package com.termux.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/** Files and photos attached to a chat message: copied into the Termux home so the agent can work on them. */
final class SahraAttach {

    static final int REQ_PHOTO = 7721, REQ_FILE = 7722, REQ_CAMERA = 7723;

    static final class Item {
        String name;
        File file;
        boolean image;
        boolean text;
        long size;
    }

    static Uri sCameraUri;

    static File dir() {
        File d = new File(SahraAgent.home(), "sahra-uploads");
        d.mkdirs();
        return d;
    }

    static boolean isImageName(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        return l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".png") || l.endsWith(".webp") || l.endsWith(".gif") || l.endsWith(".bmp");
    }

    private static boolean isTextName(String n) {
        String l = n.toLowerCase(Locale.ROOT);
        for (String e : new String[]{".txt", ".md", ".py", ".sh", ".js", ".json", ".csv", ".html", ".css", ".xml", ".yml", ".yaml", ".java", ".kt", ".c", ".cpp", ".h", ".log", ".ini", ".conf", ".toml", ".sql", ".php", ".ts"}) {
            if (l.endsWith(e)) return true;
        }
        return false;
    }

    /** Copies the content behind a Uri into ~/sahra-uploads. Blocking. */
    static Item importUri(Context c, Uri uri) throws Exception {
        String name = null;
        try (Cursor q = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst()) name = q.getString(0);
        } catch (Exception ignored) {
        }
        String mime = c.getContentResolver().getType(uri);
        if (name == null || name.isEmpty()) name = "dosya_" + System.currentTimeMillis();
        name = name.replaceAll("[^\\p{L}\\p{N}._-]", "_");
        if (name.indexOf('.') < 0 && mime != null && mime.startsWith("image/")) name += ".jpg";
        File out = new File(dir(), name);
        int n = 1;
        while (out.exists()) {
            int dot = name.lastIndexOf('.');
            String base = dot > 0 ? name.substring(0, dot) : name;
            String ext = dot > 0 ? name.substring(dot) : "";
            out = new File(dir(), base + "_" + (n++) + ext);
        }
        try (InputStream in = c.getContentResolver().openInputStream(uri); OutputStream os = new FileOutputStream(out)) {
            if (in == null) throw new Exception("Dosya açılamadı");
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        }
        Item it = new Item();
        it.name = out.getName();
        it.file = out;
        it.size = out.length();
        it.image = isImageName(it.name) || (mime != null && mime.startsWith("image/"));
        it.text = !it.image && (isTextName(it.name) || (mime != null && mime.startsWith("text/")));
        return it;
    }

    /** Downscaled JPEG as base64 for sending to a vision model; null when it cannot be decoded. */
    static String encodeImage(File f) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / s > 1600) s *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = s;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b == null) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 85, bo);
            b.recycle();
            return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    static String humanSize(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " KB";
        return String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }

    /** Saves an image to the phone gallery (Pictures/Sahra). */
    static boolean saveToGallery(Context c, File f) {
        try {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, f.getName());
            String l = f.getName().toLowerCase(Locale.ROOT);
            v.put(android.provider.MediaStore.Images.Media.MIME_TYPE, l.endsWith(".png") ? "image/png" : l.endsWith(".webp") ? "image/webp" : "image/jpeg");
            if (android.os.Build.VERSION.SDK_INT >= 29) v.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Sahra");
            Uri u = c.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return false;
            try (InputStream in = new java.io.FileInputStream(f); OutputStream os = c.getContentResolver().openOutputStream(u)) {
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
