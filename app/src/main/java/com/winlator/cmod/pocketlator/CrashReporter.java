package com.winlator.cmod.pocketlator;

import android.content.Context;

import com.winlator.cmod.core.Callback;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Understandable crash reports (Phase 4): keeps the last log lines of the running game and,
 * when it ends unexpectedly, matches them against assets/pocketlator/crash_hints.json.
 */
public final class CrashReporter implements Callback<String> {
    private static final int MAX_LINES = 400;
    private final ArrayDeque<String> lines = new ArrayDeque<>();

    @Override
    public void call(String line) {
        if (line == null) return;
        synchronized (lines) {
            if (lines.size() >= MAX_LINES) lines.removeFirst();
            lines.addLast(line.length() > 400 ? line.substring(0, 400) : line);
        }
    }

    public List<String> snapshot() {
        synchronized (lines) { return new ArrayList<>(lines); }
    }

    public static File reportFile(Context context) {
        File dir = new File(context.getFilesDir(), "pocketlator");
        dir.mkdirs();
        return new File(dir, "last_crash.json");
    }

    public static final class Hint {
        public final String text;
        public final List<String> evidence;
        Hint(String text, List<String> evidence) { this.text = text; this.evidence = evidence; }
    }

    /** Relevant lines: errors, warnings, fatal messages (max 40, newest last). */
    public static List<String> relevant(List<String> log) {
        List<String> out = new ArrayList<>();
        Pattern p = Pattern.compile("(?i)(err|error|fail|fatal|exception|warn|sigsegv|sigill|abort|not found|crash)");
        for (String l : log) if (p.matcher(l).find()) out.add(l);
        if (out.isEmpty()) out.addAll(log.subList(Math.max(0, log.size() - 20), log.size()));
        return out.subList(Math.max(0, out.size() - 40), out.size());
    }

    public static List<Hint> hints(Context context, List<String> log, String lang) {
        List<Hint> result = new ArrayList<>();
        try (InputStream in = context.getAssets().open("pocketlator/crash_hints.json")) {
            byte[] data = new byte[in.available()];
            int read = 0;
            while (read < data.length) { int n = in.read(data, read, data.length - read); if (n < 0) break; read += n; }
            JSONObject root = new JSONObject(new String(data, 0, read, StandardCharsets.UTF_8));
            JSONArray hints = root.getJSONArray("hints");
            for (int i = 0; i < hints.length(); i++) {
                JSONObject h = hints.getJSONObject(i);
                Pattern p = Pattern.compile(h.getString("pattern"), Pattern.CASE_INSENSITIVE);
                List<String> evidence = new ArrayList<>();
                for (String l : log) if (p.matcher(l).find()) { evidence.add(l); if (evidence.size() >= 3) break; }
                if (!evidence.isEmpty()) result.add(new Hint(h.optString(lang, h.optString("en")), evidence));
            }
            if (result.isEmpty()) {
                JSONObject f = root.optJSONObject("fallback");
                if (f != null) result.add(new Hint(f.optString(lang, f.optString("en")), new ArrayList<>()));
            }
        } catch (Exception ignored) {}
        return result;
    }

    public void writeReport(Context context, String gameName, String shortcutPath, int containerId, long runtimeMs, int status) {
        try {
            JSONObject o = new JSONObject();
            o.put("game", gameName);
            o.put("shortcutPath", shortcutPath);
            o.put("containerId", containerId);
            o.put("runtimeMs", runtimeMs);
            o.put("status", status);
            o.put("time", System.currentTimeMillis());
            JSONArray arr = new JSONArray();
            for (String l : snapshot()) arr.put(l);
            o.put("log", arr);
            com.winlator.cmod.core.FileUtils.writeString(reportFile(context), o.toString());
        } catch (Exception ignored) {}
    }
}
