package com.termux.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.termux.shared.termux.TermuxConstants;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * AI providers for Sahra: HTTP APIs, command line tools that run inside Termux, and MCP servers.
 * Settings are kept in the app's private preferences.
 */
public final class SahraProviders {

    public static final int FMT_GEMINI = 0;
    public static final int FMT_ANTHROPIC = 1;
    public static final int FMT_OPENAI = 2;

    public static final String SYSTEM_PROMPT =
        "Sen Sahra'sın, Android üzerinde çalışan bir terminal (Termux) asistanısın. "
            + "Kullanıcıya Türkçe, kısa ve net yanıt ver. Komut önerirken her komutu ayrı bir ``` kod bloğunda ver. "
            + "Hiçbir komut otomatik çalıştırılmaz, kullanıcı kendisi çalıştırır.";

    public static final String AGENT_PROMPT =
        "Sen Sahra'sın, kullanıcının Android telefonundaki Termux'u doğrudan yöneten bir asistansın. "
            + "Türkçe, kısa ve net yanıt ver. Kullanıcı sana tam yetki verdi. "
            + "Termux'ta komut çalıştırmak için yanıtına şu biçimde bir blok yaz:\n"
            + "```sahra-run\nkomut\n```\n"
            + "Sahra komutu bash ile ev klasöründe çalıştırır (en fazla 60 sn) ve çıktıyı sana bir sonraki mesajda gönderir; "
            + "sonucu görünce devam et. Dosya yazmak için:\n"
            + "```sahra-file ~/klasor/dosya.txt\nicerik\n```\n"
            + "Kurallar: Bir yanıtta gerekirse birden çok blok olabilir ama önce küçük adımlarla ilerle. "
            + "Sürekli çalışması gereken programları 'nohup komut > ~/log.txt 2>&1 &' ile arka planda başlat. "
            + "etkileşimli program (nano, vim, top) çalıştırma. Silme, format, sistem dosyası değiştirme gibi geri dönüşsüz işlerden önce kullanıcıya sor. "
            + "Kullanıcıya göstermek veya indirtmek istediğin kodları (html, python vb.) normal ``` kod bloğunda ver, "
            + "Sahra bunlara Kopyala ve İndir düğmesi ekler. Bitirdiğinde blok yazma, sadece sonucu özetle.";

    private static volatile String sPrompt = SYSTEM_PROMPT;

    static boolean agentOn(Context c) {
        return c.getSharedPreferences("sahra_prefs", Context.MODE_PRIVATE).getBoolean("agent_mode", true);
    }

    static String systemPrompt(Context c) {
        return (agentOn(c) ? AGENT_PROMPT : SYSTEM_PROMPT) + SahraMemory.promptSuffix(c);
    }

    private static final String PREFS = "sahra_prefs";

    private SahraProviders() {
    }

    // ---------------------------------------------------------------- API providers

    public static final class Provider {
        public final String id, name, by, defModel, defUrl;
        public final int fmt;
        public final boolean needsKey, editUrl;

        Provider(String id, String name, String by, String defModel, String defUrl, int fmt, boolean needsKey, boolean editUrl) {
            this.id = id;
            this.name = name;
            this.by = by;
            this.defModel = defModel;
            this.defUrl = defUrl;
            this.fmt = fmt;
            this.needsKey = needsKey;
            this.editUrl = editUrl;
        }
    }

    public static final List<Provider> API = Collections.unmodifiableList(Arrays.asList(
        new Provider("gemini", "Gemini", "Google", "gemini-2.5-flash",
            "https://generativelanguage.googleapis.com/v1beta/models/", FMT_GEMINI, true, false),
        new Provider("anthropic", "Claude", "Anthropic", "claude-sonnet-5-5",
            "https://api.anthropic.com/v1/messages", FMT_ANTHROPIC, true, false),
        new Provider("openai", "OpenAI", "ChatGPT", "gpt-4.1",
            "https://api.openai.com/v1/chat/completions", FMT_OPENAI, true, false),
        new Provider("xai", "Grok", "xAI", "grok-4",
            "https://api.x.ai/v1/chat/completions", FMT_OPENAI, true, false),
        new Provider("mistral", "Mistral", "Mistral AI", "mistral-large-latest",
            "https://api.mistral.ai/v1/chat/completions", FMT_OPENAI, true, false),
        new Provider("deepseek", "DeepSeek", "DeepSeek", "deepseek-chat",
            "https://api.deepseek.com/chat/completions", FMT_OPENAI, true, false),
        new Provider("groq", "Groq", "Groq", "llama-3.3-70b-versatile",
            "https://api.groq.com/openai/v1/chat/completions", FMT_OPENAI, true, false),
        new Provider("openrouter", "OpenRouter", "tek anahtar, çok model", "openrouter/auto",
            "https://openrouter.ai/api/v1/chat/completions", FMT_OPENAI, true, false),
        new Provider("perplexity", "Perplexity", "Perplexity", "sonar",
            "https://api.perplexity.ai/chat/completions", FMT_OPENAI, true, false),
        new Provider("cohere", "Cohere", "Cohere", "command-r-plus",
            "https://api.cohere.ai/compatibility/v1/chat/completions", FMT_OPENAI, true, false),
        new Provider("ollama", "Ollama", "yerel, telefonda", "llama3.2",
            "http://localhost:11434/v1/chat/completions", FMT_OPENAI, false, true),
        new Provider("custom", "Özel", "OpenAI uyumlu uç nokta", "",
            "https://", FMT_OPENAI, true, true)));

    public static Provider provider(String id) {
        for (Provider p : API) if (p.id.equals(id)) return p;
        return null;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String key(Context c, Provider p) {
        SharedPreferences sp = prefs(c);
        String fallback = p.id.equals("gemini") ? sp.getString("gemini_key", "") : "";
        return sp.getString("key_" + p.id, fallback);
    }

    public static void setKey(Context c, Provider p, String v) {
        prefs(c).edit().putString("key_" + p.id, v.trim()).apply();
    }

    public static String model(Context c, Provider p) {
        SharedPreferences sp = prefs(c);
        String fallback = p.id.equals("gemini") ? sp.getString("gemini_model", p.defModel) : p.defModel;
        return sp.getString("model_" + p.id, fallback);
    }

    public static void setModel(Context c, Provider p, String v) {
        prefs(c).edit().putString("model_" + p.id, v.trim()).apply();
    }

    public static String url(Context c, Provider p) {
        return p.editUrl ? prefs(c).getString("url_" + p.id, p.defUrl) : p.defUrl;
    }

    public static void setUrl(Context c, Provider p, String v) {
        prefs(c).edit().putString("url_" + p.id, v.trim()).apply();
    }

    public static boolean isReady(Context c, Provider p) {
        if (p.needsKey && key(c, p).isEmpty()) return false;
        if (p.id.equals("custom")) return url(c, p).length() > 8;
        return !model(c, p).isEmpty();
    }

    // ---------------------------------------------------------------- active selection

    /** Active selection is stored as "api:gemini" or "cli:claude". */
    public static String active(Context c) {
        return prefs(c).getString("active", "api:gemini");
    }

    public static void setActive(Context c, String v) {
        prefs(c).edit().putString("active", v).apply();
    }

    // ---------------------------------------------------------------- CLI tools

    public static final class Cli {
        public final String id, name, by, install, bin, req;

        Cli(String id, String name, String by, String install, String bin, String req) {
            this.id = id;
            this.name = name;
            this.by = by;
            this.install = install;
            this.bin = bin;
            this.req = req;
        }
    }

    public static final List<Cli> CLI = Collections.unmodifiableList(Arrays.asList(
        new Cli("claude", "Claude Code", "Anthropic", "npm install -g @anthropic-ai/claude-code", "claude", "nodejs"),
        new Cli("gemini", "Gemini CLI", "Google", "npm install -g @google/gemini-cli", "gemini", "nodejs"),
        new Cli("codex", "Codex CLI", "OpenAI", "npm install -g @openai/codex", "codex", "nodejs"),
        new Cli("copilot", "Copilot CLI", "GitHub", "npm install -g @github/copilot", "copilot", "nodejs"),
        new Cli("qwen", "Qwen Code", "Alibaba", "npm install -g @qwen-code/qwen-code", "qwen", "nodejs"),
        new Cli("opencode", "OpenCode", "SST", "npm install -g opencode-ai", "opencode", "nodejs"),
        new Cli("aider", "Aider", "Aider", "pip install aider-chat", "aider", "python"),
        new Cli("ollama", "Ollama", "yerel modeller", "pkg install ollama", "ollama", null)));

    public static Cli cli(String id) {
        for (Cli c : CLI) if (c.id.equals(id)) return c;
        return null;
    }

    private static boolean binExists(String bin) {
        return new File(TermuxConstants.TERMUX_BIN_PREFIX_DIR_PATH, bin).exists();
    }

    public static boolean isInstalled(Cli c) {
        return binExists(c.bin);
    }

    /** The package a tool needs first (nodejs or python), or null if it is already there or not needed. */
    public static String missingRequirement(Cli c) {
        if (c.req == null) return null;
        String bin = c.req.equals("nodejs") ? "node" : c.req;
        return binExists(bin) ? null : c.req;
    }

    public static boolean cliUse(Context c, Cli cli) {
        return prefs(c).getBoolean("cli_use_" + cli.id, false);
    }

    public static void setCliUse(Context c, Cli cli, boolean v) {
        prefs(c).edit().putBoolean("cli_use_" + cli.id, v).apply();
    }

    /** The one-shot command that sends the question to the tool. Placed in the Termux command box, never run. */
    public static String chatCommand(Cli c, String question) {
        String q = "'" + question.replace("'", "'\\''") + "'";
        switch (c.id) {
            case "claude":
            case "copilot":
            case "qwen":
                return c.bin + " -p " + q;
            case "gemini":
                return "gemini -p " + q;
            case "codex":
                return "codex exec " + q;
            case "opencode":
                return "opencode run " + q;
            case "aider":
                return "aider --message " + q;
            case "ollama":
                return "ollama run llama3.2 " + q;
            default:
                return c.bin + " " + q;
        }
    }

    // ---------------------------------------------------------------- MCP servers

    public static final class Mcp {
        public String name, kind, addr;
        public boolean on;

        public Mcp(String name, String kind, String addr, boolean on) {
            this.name = name;
            this.kind = kind;
            this.addr = addr;
            this.on = on;
        }
    }

    public static final String[][] MCP_PRESETS = {
        {"GitHub", "http", "https://api.githubcopilot.com/mcp/"},
        {"Dosya sistemi", "stdio", "npx -y @modelcontextprotocol/server-filesystem ~"},
        {"Hafiza", "stdio", "npx -y @modelcontextprotocol/server-memory"},
        {"Fetch", "stdio", "uvx mcp-server-fetch"},
        {"Brave Arama", "stdio", "npx -y @modelcontextprotocol/server-brave-search"},
        {"Playwright", "stdio", "npx @playwright/mcp@latest"}};

    public static List<Mcp> mcpList(Context c) {
        List<Mcp> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("mcp", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Mcp(o.optString("name"), o.optString("kind", "http"), o.optString("addr"), o.optBoolean("on", true)));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void saveMcp(Context c, List<Mcp> list) {
        JSONArray a = new JSONArray();
        try {
            for (Mcp m : list) {
                a.put(new JSONObject().put("name", m.name).put("kind", m.kind).put("addr", m.addr).put("on", m.on));
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("mcp", a.toString()).apply();
    }

    public static int mcpActiveCount(Context c) {
        int n = 0;
        for (Mcp m : mcpList(c)) if (m.on) n++;
        return n;
    }

    /** Sends an MCP "initialize" request to an HTTP server and reports what came back. */
    public static String mcpTest(Mcp m) throws Exception {
        String body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{"
            + "\"protocolVersion\":\"2025-03-26\",\"capabilities\":{},"
            + "\"clientInfo\":{\"name\":\"Sahra\",\"version\":\"0.1\"}}}";
        HttpURLConnection con = (HttpURLConnection) new URL(m.addr).openConnection();
        try {
            con.setRequestMethod("POST");
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            con.setRequestProperty("Content-Type", "application/json");
            con.setRequestProperty("Accept", "application/json, text/event-stream");
            con.setDoOutput(true);
            OutputStream os = con.getOutputStream();
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.close();
            int code = con.getResponseCode();
            if (code >= 200 && code < 300) return "Bağlandı (HTTP " + code + ")";
            if (code == 401 || code == 403) return "Yetki gerekiyor (HTTP " + code + ")";
            return "Sunucu yanıt verdi ama hazır değil (HTTP " + code + ")";
        } finally {
            con.disconnect();
        }
    }

    // ---------------------------------------------------------------- chat requests

    /** history entries are {"user"|"model", text}. */
    public static String chat(Context c, Provider p, List<String[]> history) throws Exception {
        sPrompt = systemPrompt(c);
        String key = key(c, p);
        String model = model(c, p);
        switch (p.fmt) {
            case FMT_GEMINI:
                return chatGemini(p.defUrl + model + ":generateContent", key, history);
            case FMT_ANTHROPIC:
                return chatAnthropic(url(c, p), key, model, history);
            default:
                return chatOpenAi(url(c, p), key, model, history);
        }
    }

    private static String chatGemini(String url, String key, List<String[]> history) throws Exception {
        JSONObject body = new JSONObject();
        JSONArray contents = new JSONArray();
        for (String[] m : history) {
            JSONArray parts = new JSONArray().put(new JSONObject().put("text", m[1]));
            for (String b64 : images(m)) {
                parts.put(new JSONObject().put("inlineData", new JSONObject().put("mimeType", "image/jpeg").put("data", b64)));
            }
            contents.put(new JSONObject().put("role", m[0]).put("parts", parts));
        }
        body.put("contents", contents);
        body.put("systemInstruction", new JSONObject().put("parts",
            new JSONArray().put(new JSONObject().put("text", sPrompt))));
        String resp = post(url, new String[][]{{"x-goog-api-key", key}}, body.toString());
        JSONArray parts = new JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) sb.append(parts.getJSONObject(i).optString("text", ""));
        return orEmpty(sb.toString());
    }

    private static String chatAnthropic(String url, String key, String model, List<String[]> history) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 2048);
        body.put("system", sPrompt);
        JSONArray msgs = new JSONArray();
        for (String[] m : history) {
            Object content = m[1];
            List<String> imgs = images(m);
            if (!imgs.isEmpty()) {
                JSONArray arr = new JSONArray();
                for (String b64 : imgs) {
                    arr.put(new JSONObject().put("type", "image").put("source", new JSONObject()
                        .put("type", "base64").put("media_type", "image/jpeg").put("data", b64)));
                }
                arr.put(new JSONObject().put("type", "text").put("text", m[1]));
                content = arr;
            }
            msgs.put(new JSONObject().put("role", m[0].equals("model") ? "assistant" : "user").put("content", content));
        }
        body.put("messages", msgs);
        String resp = post(url, new String[][]{{"x-api-key", key}, {"anthropic-version", "2023-06-01"}}, body.toString());
        JSONArray content = new JSONObject(resp).getJSONArray("content");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < content.length(); i++) sb.append(content.getJSONObject(i).optString("text", ""));
        return orEmpty(sb.toString());
    }

    private static String chatOpenAi(String url, String key, String model, List<String[]> history) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        JSONArray msgs = new JSONArray();
        msgs.put(new JSONObject().put("role", "system").put("content", sPrompt));
        for (String[] m : history) {
            Object content = m[1];
            List<String> imgs = images(m);
            if (!imgs.isEmpty()) {
                JSONArray arr = new JSONArray();
                arr.put(new JSONObject().put("type", "text").put("text", m[1]));
                for (String b64 : imgs) {
                    arr.put(new JSONObject().put("type", "image_url").put("image_url",
                        new JSONObject().put("url", "data:image/jpeg;base64," + b64)));
                }
                content = arr;
            }
            msgs.put(new JSONObject().put("role", m[0].equals("model") ? "assistant" : "user").put("content", content));
        }
        body.put("messages", msgs);
        String[][] headers = key.isEmpty() ? new String[0][] : new String[][]{{"Authorization", "Bearer " + key}};
        String resp = post(url, headers, body.toString());
        JSONObject message = new JSONObject(resp).getJSONArray("choices").getJSONObject(0).getJSONObject("message");
        return orEmpty(message.optString("content", ""));
    }

    /** Images attached to a history entry (third field: file paths, one per line), encoded for the API. */
    private static List<String> images(String[] m) {
        List<String> out = new java.util.ArrayList<>();
        if (m.length < 3 || m[2] == null || m[2].isEmpty()) return out;
        for (String path : m[2].split("\n")) {
            String b = SahraAttach.encodeImage(new java.io.File(path));
            if (b != null) out.add(b);
        }
        return out;
    }

    private static String orEmpty(String s) {
        String t = s.trim();
        return t.isEmpty() ? "(boş yanıt)" : t;
    }

    static String get(String url, String[][] headers) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setRequestMethod("GET");
            con.setConnectTimeout(15000);
            con.setReadTimeout(30000);
            for (String[] h : headers) con.setRequestProperty(h[0], h[1]);
            int code = con.getResponseCode();
            InputStream is = code >= 400 ? con.getErrorStream() : con.getInputStream();
            String resp = readAll(is);
            if (code >= 400) throw new Exception("HTTP " + code + ": " + errorMessage(resp));
            return resp;
        } finally {
            con.disconnect();
        }
    }

    /** Asks the service which models this key can use. Used when a saved model name gives a 404. */
    public static List<String> listModels(Context c, Provider p) throws Exception {
        String key = key(c, p);
        List<String> out = new ArrayList<>();
        if (p.fmt == FMT_GEMINI) {
            String resp = get("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200",
                new String[][]{{"x-goog-api-key", key}});
            JSONArray a = new JSONObject(resp).optJSONArray("models");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject m = a.getJSONObject(i);
                JSONArray methods = m.optJSONArray("supportedGenerationMethods");
                boolean ok = false;
                for (int j = 0; methods != null && j < methods.length(); j++) {
                    if ("generateContent".equals(methods.optString(j))) ok = true;
                }
                if (ok) out.add(m.optString("name").replace("models/", ""));
            }
        } else if (p.fmt == FMT_ANTHROPIC) {
            String resp = get("https://api.anthropic.com/v1/models?limit=100",
                new String[][]{{"x-api-key", key}, {"anthropic-version", "2023-06-01"}});
            JSONArray a = new JSONObject(resp).optJSONArray("data");
            for (int i = 0; a != null && i < a.length(); i++) out.add(a.getJSONObject(i).optString("id"));
        } else {
            String u = url(c, p);
            int k = u.indexOf("/chat/completions");
            if (k < 0) throw new Exception("Bu adresten model listesi alınamıyor");
            String resp = get(u.substring(0, k) + "/models", new String[][]{{"Authorization", "Bearer " + key}});
            JSONArray a = new JSONObject(resp).optJSONArray("data");
            for (int i = 0; a != null && i < a.length(); i++) out.add(a.getJSONObject(i).optString("id"));
        }
        Collections.sort(out);
        return out;
    }

    static String post(String url, String[][] headers, String body) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setRequestMethod("POST");
            con.setConnectTimeout(15000);
            con.setReadTimeout(90000);
            con.setRequestProperty("Content-Type", "application/json");
            for (String[] h : headers) con.setRequestProperty(h[0], h[1]);
            con.setDoOutput(true);
            OutputStream os = con.getOutputStream();
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.close();
            int code = con.getResponseCode();
            InputStream is = code >= 400 ? con.getErrorStream() : con.getInputStream();
            String resp = readAll(is);
            if (code >= 400) throw new Exception("HTTP " + code + ": " + errorMessage(resp)
                + (code == 404 ? "\n(Model adı geçersiz olabilir: \"Modelleri getir\" ile listeden seç)" : ""));
            return resp;
        } finally {
            con.disconnect();
        }
    }

    private static String errorMessage(String resp) {
        try {
            JSONObject o = new JSONObject(resp);
            Object err = o.opt("error");
            if (err instanceof JSONObject) return ((JSONObject) err).optString("message", resp);
            if (err instanceof String) return (String) err;
            return o.optString("message", resp);
        } catch (Exception e) {
            return resp.length() > 300 ? resp.substring(0, 300) : resp;
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
        is.close();
        return new String(bos.toByteArray(), StandardCharsets.UTF_8);
    }
}
