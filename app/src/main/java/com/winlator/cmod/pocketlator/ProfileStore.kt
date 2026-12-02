package com.winlator.cmod.pocketlator

import android.content.Context
import com.winlator.cmod.container.Shortcut
import org.json.JSONObject
import java.io.File

/** Named per-game profiles (Phase 3), stored in files/pocketlator/profiles/<game>/<name>.json. */
object ProfileStore {
    data class Profile(val name: String, val created: Long, val values: Map<String, String>)

    private fun dir(context: Context, shortcut: Shortcut): File =
        File(context.filesDir, "pocketlator/profiles/" + PocketShortcuts.gameKey(shortcut)).apply { mkdirs() }

    private fun fileName(name: String) = name.replace(Regex("[^A-Za-z0-9 ._-]"), "_").trim().ifEmpty { "Profil" } + ".json"

    @JvmStatic
    fun list(context: Context, shortcut: Shortcut): List<Profile> =
        dir(context, shortcut).listFiles()?.filter { it.name.endsWith(".json") }?.mapNotNull { read(it) }
            ?.sortedByDescending { it.created } ?: emptyList()

    private fun read(file: File): Profile? = try {
        val o = JSONObject(file.readText())
        val v = LinkedHashMap<String, String>()
        o.optJSONObject("values")?.let { j -> j.keys().forEach { k -> v[k] = j.getString(k) } }
        Profile(o.optString("name", file.nameWithoutExtension), o.optLong("created"), v)
    } catch (_: Exception) { null }

    @JvmStatic
    fun save(context: Context, shortcut: Shortcut, name: String, values: Map<String, String>): Profile {
        val p = Profile(name, System.currentTimeMillis(), values)
        val o = JSONObject().put("name", name).put("created", p.created)
            .put("values", JSONObject().apply { values.forEach { (k, v) -> put(k, v) } })
        File(dir(context, shortcut), fileName(name)).writeText(o.toString(2))
        return p
    }

    fun delete(context: Context, shortcut: Shortcut, name: String) {
        File(dir(context, shortcut), fileName(name)).delete()
    }

    fun rename(context: Context, shortcut: Shortcut, old: Profile, newName: String) {
        delete(context, shortcut, old.name)
        save(context, shortcut, newName, old.values)
    }

    fun duplicate(context: Context, shortcut: Shortcut, p: Profile, newName: String) =
        save(context, shortcut, newName, p.values)

    /** .desktop preset text, compatible with Ludashi's game-settings import. */
    fun toPresetText(p: Profile): String {
        val sb = StringBuilder("[Desktop Entry]\nType=Application\nName=").append(p.name)
            .append("\nX-Winlator-Preset-Version=1\nX-PocketLator-Profile=1\n\n[Extra Data]\n")
        for ((k, v) in p.values) {
            if (v.contains('\n') || v.contains('\r')) continue
            sb.append(k).append('=').append(v).append('\n')
        }
        return sb.toString()
    }
}
