package com.winlator.cmod.pocketlator

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup & restore of PocketLator data: per-game profiles, auto-tuner history and the PocketLator
 * settings. Containers and games are backed up with Ludashi's own backup (Settings → Storage).
 */
object PocketBackup {
    private const val PREFS_ENTRY = "settings.json"
    private const val DATA_PREFIX = "data/"

    private fun isPocketPref(key: String) = key.startsWith("pl_") || key == PocketPrefs.CURSOR_SPEED || key == "winlator_ui_theme"

    @JvmStatic
    fun export(context: Context, uri: Uri): Boolean = try {
        val root = File(context.filesDir, "pocketlator")
        context.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
            ZipOutputStream(out).use { zip ->
                val settings = JSONObject()
                for ((k, v) in PocketPrefs.prefs(context).all) {
                    if (!isPocketPref(k) || v == null) continue
                    settings.put(k, JSONObject().put("type", v.javaClass.simpleName).put("value", v.toString()))
                }
                zip.putNextEntry(ZipEntry(PREFS_ENTRY))
                zip.write(settings.toString(2).toByteArray())
                zip.closeEntry()
                if (root.isDirectory) root.walkTopDown().filter { it.isFile }.forEach { f ->
                    zip.putNextEntry(ZipEntry(DATA_PREFIX + f.relativeTo(root).path))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
        true
    } catch (e: Exception) {
        android.util.Log.e("PocketBackup", "export", e); false
    }

    @JvmStatic
    fun import(context: Context, uri: Uri): Boolean = try {
        val root = File(context.filesDir, "pocketlator").apply { mkdirs() }
        val canonicalRoot = root.canonicalPath + File.separator
        context.contentResolver.openInputStream(uri)!!.use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        if (entry.name == PREFS_ENTRY) {
                            val json = JSONObject(zip.readBytes().toString(Charsets.UTF_8))
                            val e = PocketPrefs.prefs(context).edit()
                            for (k in json.keys()) {
                                if (!isPocketPref(k)) continue
                                val o = json.getJSONObject(k)
                                val v = o.getString("value")
                                when (o.optString("type")) {
                                    "Boolean" -> e.putBoolean(k, v.toBoolean())
                                    "Integer" -> e.putInt(k, v.toInt())
                                    "Float" -> e.putFloat(k, v.toFloat())
                                    "Long" -> e.putLong(k, v.toLong())
                                    else -> e.putString(k, v)
                                }
                            }
                            e.apply()
                        } else if (entry.name.startsWith(DATA_PREFIX)) {
                            val target = File(root, entry.name.removePrefix(DATA_PREFIX))
                            if (target.canonicalPath.startsWith(canonicalRoot)) {
                                target.parentFile?.mkdirs()
                                target.outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        true
    } catch (e: Exception) {
        android.util.Log.e("PocketBackup", "import", e); false
    }
}
