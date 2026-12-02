package com.winlator.cmod.pocketlator.ui

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.pocketlator.TweakEngine
import com.winlator.cmod.ui.theme.WinlatorTheme
import org.json.JSONObject

/** In-app how-to guide (assets/pocketlator/guide.json). Extra "topic" opens a topic directly. */
class PocketGuideActivity : PocketBaseActivity() {
    data class Topic(val id: String, val title: String, val steps: List<String>)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startTopic = intent.getStringExtra("topic")
        setContent { WinlatorTheme { Screen(startTopic) } }
    }

    private fun load(): List<Topic> {
        val lang = TweakEngine.language()
        return try {
            val json = assets.open("pocketlator/guide.json").use { it.readBytes().toString(Charsets.UTF_8) }
            val arr = JSONObject(json).getJSONArray("topics")
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val title = o.getJSONObject("title")
                val stepsObj = o.getJSONObject("steps")
                val steps = stepsObj.optJSONArray(lang) ?: stepsObj.getJSONArray("en")
                Topic(o.getString("id"), title.optString(lang, title.optString("en")),
                    (0 until steps.length()).map { steps.getString(it) })
            }
        } catch (_: Exception) { emptyList() }
    }

    @Composable
    private fun Screen(startTopic: String?) {
        val topics = remember { load() }
        var open by remember { mutableStateOf(topics.firstOrNull { it.id == startTopic }) }
        val current = open
        if (current != null) {
            androidx.activity.compose.BackHandler { open = null }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(current.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                current.steps.forEachIndexed { i, step ->
                    Row {
                        Text("${i + 1}.", Modifier.width(28.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(step, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
                ActionRow(stringResource(R.string.pl_guide_back)) { open = null }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.pl_guide_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.pl_guide_subtitle), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                for (t in topics) ActionRow(t.title, t.steps.firstOrNull()?.let { if (it.length > 110) it.take(110) + "…" else it }) { open = t }
            }
        }
    }
}
