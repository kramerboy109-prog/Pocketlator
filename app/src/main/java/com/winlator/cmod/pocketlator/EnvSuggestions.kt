package com.winlator.cmod.pocketlator

import android.content.Context
import org.json.JSONObject

/** Known environment variables for the expert editor (assets/pocketlator/env_suggestions.json). */
object EnvSuggestions {
    data class Item(val name: String, val example: String, val description: String)

    private var cache: List<Item>? = null

    fun all(context: Context): List<Item> {
        cache?.let { return it }
        val lang = TweakEngine.language()
        val list = ArrayList<Item>()
        try {
            val json = context.assets.open("pocketlator/env_suggestions.json").use { it.readBytes().toString(Charsets.UTF_8) }
            val arr = JSONObject(json).getJSONArray("vars")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(Item(o.getString("name"), o.optString("example"), o.optString(lang, o.optString("en"))))
            }
        } catch (_: Exception) {}
        cache = list
        return list
    }

    fun describe(context: Context, name: String): String? = all(context).firstOrNull { it.name == name }?.description

    fun matching(context: Context, prefix: String): List<Item> =
        if (prefix.isEmpty()) all(context) else all(context).filter { it.name.contains(prefix, ignoreCase = true) }
}
