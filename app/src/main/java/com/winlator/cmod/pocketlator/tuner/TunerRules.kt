package com.winlator.cmod.pocketlator.tuner

import android.content.Context
import android.os.Environment
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.pocketlator.PocketPrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Stage A: turns the exe analysis into a start profile using tuner_rules.json. */
object TunerRules {
    const val ASSET = "pocketlator/tuner_rules.json"

    data class StartProfile(val changes: Map<String, String>, val notes: List<String>, val matched: List<String>)

    fun userRulesFile(): File = File(Environment.getExternalStorageDirectory(), "PocketLator/tuner_rules.json")

    private fun loadRules(context: Context): List<JSONObject> {
        val result = ArrayList<JSONObject>()
        fun addAll(text: String?) {
            if (text.isNullOrBlank()) return
            try {
                val arr: JSONArray = JSONObject(text).getJSONArray("rules")
                for (i in 0 until arr.length()) result.add(arr.getJSONObject(i))
            } catch (_: Exception) {}
        }
        try { context.assets.open(ASSET).use { addAll(it.readBytes().toString(Charsets.UTF_8)) } } catch (_: Exception) {}
        try { val f = userRulesFile(); if (f.isFile) addAll(f.readText()) } catch (_: Exception) {}
        return result
    }

    fun containerArch(shortcut: Shortcut): String =
        if ((shortcut.container.getWineVersion() ?: "").lowercase().contains("arm64ec")) "arm64ec" else "x86_64"

    fun startProfile(context: Context, shortcut: Shortcut, analysis: ExeAnalyzer.Analysis, lang: String): StartProfile {
        val facts = HashMap(analysis.facts())
        facts["container"] = containerArch(shortcut)
        val changes = LinkedHashMap<String, String>()
        val notes = ArrayList<String>()
        val matched = ArrayList<String>()
        val dxvkConfig = shortcut.getExtra("dxwrapperConfig", shortcut.container.getDXWrapperConfig())
        val driverConfig = shortcut.getExtra("graphicsDriverConfig", shortcut.container.getGraphicsDriverConfig())
        var dxvk = dxvkConfig
        var driver = driverConfig
        for (rule in loadRules(context)) {
            if (!matches(rule.optJSONObject("when"), facts)) continue
            matched.add(rule.optString("name"))
            rule.optJSONObject("set")?.let { set -> set.keys().forEach { k -> changes[k] = set.getString(k) } }
            rule.optJSONObject("tweaks")?.let { t -> t.keys().forEach { k -> changes[PocketPrefs.G_TWEAK_PREFIX + k] = t.getString(k) } }
            rule.optJSONObject("dxvk")?.let { d -> d.keys().forEach { k -> dxvk = ConfigString.put(dxvk, k, d.getString(k), ',') } }
            rule.optJSONObject("driver")?.let { d -> d.keys().forEach { k -> driver = ConfigString.put(driver, k, d.getString(k), ';') } }
            rule.optJSONObject("note")?.let { n -> (n.optString(lang).ifEmpty { n.optString("en") }).takeIf { it.isNotEmpty() }?.let { notes.add(it) } }
        }
        if (dxvk != dxvkConfig) changes["dxwrapperConfig"] = dxvk
        if (driver != driverConfig) changes["graphicsDriverConfig"] = driver
        return StartProfile(changes, notes, matched)
    }

    private fun matches(whenObj: JSONObject?, facts: Map<String, String>): Boolean {
        if (whenObj == null) return true
        for (key in whenObj.keys()) {
            val fact = facts[key] ?: return false
            val expected = whenObj.get(key)
            val ok = when (expected) {
                is JSONArray -> (0 until expected.length()).any { expected.get(it).toString().equals(fact, true) }
                else -> expected.toString().equals(fact, true)
            }
            if (!ok) return false
        }
        return true
    }
}

/** Edits "key=value" lists such as dxwrapperConfig (',') and graphicsDriverConfig (';'). */
object ConfigString {
    fun separatorOf(config: String, fallback: Char): Char =
        if (config.contains(';') && !config.contains(',')) ';' else if (config.contains(',')) ',' else fallback

    fun get(config: String, key: String): String {
        for (part in config.split(',', ';')) {
            val i = part.indexOf('=')
            if (i > 0 && part.substring(0, i).trim() == key) return part.substring(i + 1)
        }
        return ""
    }

    fun put(config: String, key: String, value: String, fallbackSep: Char): String {
        val sep = separatorOf(config, fallbackSep)
        val parts = if (config.isEmpty()) mutableListOf() else config.split(sep).toMutableList()
        var found = false
        for (i in parts.indices) {
            val p = parts[i]
            val eq = p.indexOf('=')
            if (eq > 0 && p.substring(0, eq).trim() == key) { parts[i] = "$key=$value"; found = true }
        }
        if (!found) parts.add("$key=$value")
        return parts.joinToString(sep.toString())
    }
}
