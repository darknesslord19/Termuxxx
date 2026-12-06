package com.termux.app;

import android.content.Context;

import com.termux.shared.termux.TermuxConstants;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the assistant's answer and carries out its sahra-run / sahra-file blocks inside Termux. */
final class SahraAgent {

    static final class Block {
        /** "run", "file" or "code" */
        final String kind;
        /** language label for code, or target path for file */
        final String arg;
        final String body;

        Block(String kind, String arg, String body) {
            this.kind = kind;
            this.arg = arg;
            this.body = body;
        }
    }

    static final class Parsed {
        final String prose;
        final List<Block> blocks;

        Parsed(String prose, List<Block> blocks) {
            this.prose = prose;
            this.blocks = blocks;
        }
    }

    private static final Pattern FENCE = Pattern.compile("```([^\\n`]*)\\n([\\s\\S]*?)```");
    private static final int MAX_OUT = 6000;

    private SahraAgent() {
    }

    static Parsed parse(String text) {
        List<Block> blocks = new ArrayList<>();
        StringBuilder prose = new StringBuilder();
        Matcher m = FENCE.matcher(text);
        int last = 0;
        while (m.find()) {
            prose.append(text, last, m.start());
            last = m.end();
            String info = m.group(1).trim();
            String body = m.group(2);
            if (info.equals("sahra-memory")) blocks.add(new Block("memory", "", body.trim()));
            else if (info.equals("sahra-run")) blocks.add(new Block("run", "", body.trim()));
            else if (info.startsWith("sahra-file")) blocks.add(new Block("file", info.substring(10).trim(), body));
            else blocks.add(new Block("code", info, body.replaceAll("\\n$", "")));
        }
        prose.append(text.substring(last));
        return new Parsed(prose.toString().trim(), blocks);
    }

    static File home() {
        return new File(TermuxConstants.TERMUX_HOME_DIR_PATH);
    }

    /** Runs a command with the Termux environment. Returns exit code and output as text. */
    static String run(Context c, String command) {
        File out = new File(c.getCacheDir(), "sahra-run.out");
        try {
            String prefix = TermuxConstants.TERMUX_PREFIX_DIR_PATH;
            ProcessBuilder pb = new ProcessBuilder(prefix + "/bin/bash", "-c", command);
            pb.directory(home());
            Map<String, String> env = pb.environment();
            env.put("HOME", TermuxConstants.TERMUX_HOME_DIR_PATH);
            env.put("PREFIX", prefix);
            env.put("PATH", prefix + "/bin");
            env.put("TMPDIR", prefix + "/tmp");
            env.put("LANG", "en_US.UTF-8");
            env.put("TERM", "xterm-256color");
            env.put("ANDROID_DATA", "/data");
            env.put("ANDROID_ROOT", "/system");
            File preload = new File(prefix + "/lib/libtermux-exec.so");
            if (preload.exists()) env.put("LD_PRELOAD", preload.getAbsolutePath());
            pb.redirectErrorStream(true);
            pb.redirectOutput(out);
            pb.redirectInput(new File("/dev/null"));
            Process p = pb.start();
            boolean done = p.waitFor(60, TimeUnit.SECONDS);
            String status;
            if (!done) {
                p.destroyForcibly();
                status = "[60 sn sınırı aşıldı, durduruldu]";
            } else {
                status = "[çıkış kodu " + p.exitValue() + "]";
            }
            return tail(read(out)) + "\n" + status;
        } catch (Exception e) {
            return "[çalıştırılamadı: " + e.getMessage() + "]";
        } finally {
            //noinspection ResultOfMethodCallIgnored
            out.delete();
        }
    }

    static String tail(String s) {
        if (s.length() <= MAX_OUT) return s;
        return "…(başı kesildi)\n" + s.substring(s.length() - MAX_OUT);
    }

    private static String read(File f) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
        }
        return bo.toString("UTF-8");
    }

    static File resolve(String path) {
        String p = path.trim();
        if (p.startsWith("~/")) return new File(home(), p.substring(2));
        if (p.equals("~")) return home();
        if (p.startsWith("/")) return new File(p);
        return new File(home(), p);
    }

    /** Writes a file, creating folders. Returns a status line. */
    static String writeFile(String path, String content) {
        try {
            File f = resolve(path);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return "[klasör oluşturulamadı: " + dir + "]";
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(content.getBytes("UTF-8"));
            }
            return "[yazıldı: " + f.getAbsolutePath() + " · " + content.length() + " karakter]";
        } catch (Exception e) {
            return "[yazılamadı: " + e.getMessage() + "]";
        }
    }

    static String extensionFor(String lang) {
        String l = lang.toLowerCase(java.util.Locale.ROOT);
        switch (l) {
            case "html": return "html";
            case "css": return "css";
            case "js": case "javascript": return "js";
            case "ts": case "typescript": return "ts";
            case "json": return "json";
            case "py": case "python": return "py";
            case "sh": case "bash": case "shell": case "zsh": return "sh";
            case "xml": return "xml";
            case "md": case "markdown": return "md";
            case "java": return "java";
            case "kotlin": case "kt": return "kt";
            case "c": return "c";
            case "cpp": case "c++": return "cpp";
            case "yaml": case "yml": return "yml";
            case "sql": return "sql";
            case "php": return "php";
            case "go": return "go";
            case "rust": case "rs": return "rs";
            default: return "txt";
        }
    }

    /** Saves code into the public Downloads/Sahra folder (falls back to the Termux home). */
    static String download(String lang, String code) {
        String name = "sahra-" + new java.text.SimpleDateFormat("yyMMdd-HHmmss", java.util.Locale.US).format(new java.util.Date())
            + "." + extensionFor(lang);
        File dir = new File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "Sahra");
        try {
            if (!dir.exists() && !dir.mkdirs()) throw new Exception("klasör yok");
            File f = new File(dir, name);
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(code.getBytes("UTF-8"));
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            File f = new File(home(), name);
            try (FileOutputStream o = new FileOutputStream(f)) {
                o.write(code.getBytes("UTF-8"));
                return f.getAbsolutePath();
            } catch (Exception e2) {
                return null;
            }
        }
    }
}
