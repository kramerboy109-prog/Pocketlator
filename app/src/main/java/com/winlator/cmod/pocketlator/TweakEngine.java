package com.winlator.cmod.pocketlator;

import android.content.Context;
import android.util.Log;

import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.core.EnvVars;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Per-game tweaks from assets/pocketlator/tweaks.json (Phase 3). Selected values are stored as
 * shortcut extras "plTweak_<id>" and applied as the very last step of building the environment,
 * so they win over container defaults, driver settings and Box64/FEX presets.
 */
public final class TweakEngine {
    private static final String TAG = "TweakEngine";
    public static final String ASSET = "pocketlator/tweaks.json";

    public static final class Option {
        public String value = "";
        public final Map<String, String> label = new LinkedHashMap<>();
        public final Map<String, String> set = new LinkedHashMap<>();
        public final Map<String, String> list = new LinkedHashMap<>();
        public final Map<String, String> dxvkconf = new LinkedHashMap<>();
        public final Map<String, List<String>> exclusive = new LinkedHashMap<>();

        public String label(String lang) { return localized(label, lang, value); }
    }

    public static final class Tweak {
        public String id = "";
        public String group = "performance";
        public String type = "choice";
        public String arch = "";
        public final Map<String, String> title = new LinkedHashMap<>();
        public final Map<String, String> help = new LinkedHashMap<>();
        public final List<Option> options = new ArrayList<>();
        public Option on;

        public String title(String lang) { return localized(title, lang, id); }
        public String help(String lang) { return localized(help, lang, ""); }
        public boolean isToggle() { return "toggle".equals(type); }

        public Option find(String value) {
            if (isToggle()) return "1".equals(value) ? on : null;
            for (Option o : options) if (o.value.equals(value)) return o;
            return null;
        }
    }

    private static List<Tweak> cache;

    private TweakEngine() {}

    public static synchronized List<Tweak> catalog(Context context) {
        if (cache != null) return cache;
        try (InputStream in = context.getAssets().open(ASSET)) {
            byte[] bytes = new byte[in.available()];
            int read = 0;
            while (read < bytes.length) {
                int n = in.read(bytes, read, bytes.length - read);
                if (n < 0) break;
                read += n;
            }
            cache = parse(new String(bytes, 0, read, StandardCharsets.UTF_8));
        } catch (Exception e) {
            Log.e(TAG, "Cannot load tweak catalog", e);
            cache = Collections.emptyList();
        }
        return cache;
    }

    public static List<Tweak> parse(String json) throws Exception {
        List<Tweak> result = new ArrayList<>();
        JSONArray array = new JSONObject(json).getJSONArray("tweaks");
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            Tweak t = new Tweak();
            t.id = o.getString("id");
            t.group = o.optString("group", "performance");
            t.type = o.optString("type", "choice");
            t.arch = o.optString("arch", "");
            readStrings(o.optJSONObject("title"), t.title);
            readStrings(o.optJSONObject("help"), t.help);
            JSONArray options = o.optJSONArray("options");
            if (options != null) {
                for (int j = 0; j < options.length(); j++) t.options.add(readOption(options.getJSONObject(j)));
            }
            JSONObject on = o.optJSONObject("on");
            if (on != null) {
                t.on = readOption(on);
                t.on.value = "1";
            }
            result.add(t);
        }
        return result;
    }

    private static Option readOption(JSONObject o) throws Exception {
        Option option = new Option();
        option.value = o.optString("value", "");
        readStrings(o.optJSONObject("label"), option.label);
        readStrings(o.optJSONObject("set"), option.set);
        readStrings(o.optJSONObject("list"), option.list);
        readStrings(o.optJSONObject("dxvkconf"), option.dxvkconf);
        JSONObject exclusive = o.optJSONObject("exclusive");
        if (exclusive != null) {
            Iterator<String> keys = exclusive.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                JSONArray tokens = exclusive.getJSONArray(key);
                List<String> list = new ArrayList<>();
                for (int k = 0; k < tokens.length(); k++) list.add(tokens.getString(k));
                option.exclusive.put(key, list);
            }
        }
        return option;
    }

    private static void readStrings(JSONObject o, Map<String, String> target) throws Exception {
        if (o == null) return;
        Iterator<String> keys = o.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            target.put(key, o.getString(key));
        }
    }

    static String localized(Map<String, String> map, String lang, String fallback) {
        String v = map.get(lang);
        if (v == null) v = map.get("en");
        if (v == null && !map.isEmpty()) v = map.values().iterator().next();
        return v != null ? v : fallback;
    }

    public static String language() {
        return Locale.getDefault().getLanguage().equals("de") ? "de" : "en";
    }

    /** id -> value for all tweaks this game sets. */
    public static Map<String, String> selected(Shortcut shortcut) {
        Map<String, String> result = new LinkedHashMap<>();
        if (shortcut == null) return result;
        for (String key : PocketShortcuts.extraKeys(shortcut)) {
            if (key.startsWith(PocketPrefs.G_TWEAK_PREFIX)) {
                String value = shortcut.getExtra(key, "");
                if (!value.isEmpty()) result.put(key.substring(PocketPrefs.G_TWEAK_PREFIX.length()), value);
            }
        }
        return result;
    }

    public static void applyToShortcut(Context context, Shortcut shortcut, EnvVars env) {
        if (shortcut == null) return;
        Map<String, String> selected = selected(shortcut);
        if (selected.isEmpty()) return;
        apply(catalog(context), selected, env);
    }

    /** Applies selected tweak values to the environment. Pure logic, unit tested. */
    public static void apply(List<Tweak> catalog, Map<String, String> selected, EnvVars env) {
        Map<String, String> dxvk = new LinkedHashMap<>();
        for (Tweak tweak : catalog) {
            String value = selected.get(tweak.id);
            if (value == null || value.isEmpty()) continue;
            Option option = tweak.find(value);
            if (option == null) continue;
            for (Map.Entry<String, String> e : option.set.entrySet()) env.put(e.getKey(), e.getValue());
            for (Map.Entry<String, List<String>> e : option.exclusive.entrySet()) {
                List<String> tokens = splitList(env.has(e.getKey()) ? env.get(e.getKey()) : "");
                tokens.removeAll(e.getValue());
                putList(env, e.getKey(), tokens);
            }
            for (Map.Entry<String, String> e : option.list.entrySet()) {
                List<String> tokens = splitList(env.has(e.getKey()) ? env.get(e.getKey()) : "");
                for (String token : splitList(e.getValue())) if (!tokens.contains(token)) tokens.add(token);
                putList(env, e.getKey(), tokens);
            }
            dxvk.putAll(option.dxvkconf);
        }
        if (!dxvk.isEmpty()) env.put("DXVK_CONFIG", mergeDxvkConfig(env.has("DXVK_CONFIG") ? env.get("DXVK_CONFIG") : "", dxvk));
    }

    static List<String> splitList(String value) {
        List<String> tokens = new ArrayList<>();
        if (value == null) return tokens;
        for (String t : value.split(",")) {
            t = t.trim();
            if (!t.isEmpty() && !tokens.contains(t)) tokens.add(t);
        }
        return tokens;
    }

    private static void putList(EnvVars env, String key, List<String> tokens) {
        if (tokens.isEmpty()) env.remove(key);
        else env.put(key, String.join(",", tokens));
    }

    static String mergeDxvkConfig(String existing, Map<String, String> overrides) {
        Map<String, String> entries = new LinkedHashMap<>();
        if (existing != null) {
            for (String part : existing.split(";")) {
                int eq = part.indexOf('=');
                if (eq <= 0) continue;
                entries.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        entries.putAll(overrides);
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : entries.entrySet()) {
            if (sb.length() > 0) sb.append("; ");
            sb.append(e.getKey()).append(" = ").append(e.getValue());
        }
        return sb.toString();
    }
}
