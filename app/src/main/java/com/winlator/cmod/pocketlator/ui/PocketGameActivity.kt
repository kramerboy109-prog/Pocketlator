package com.winlator.cmod.pocketlator.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.core.EnvVars
import com.winlator.cmod.pocketlator.*
import com.winlator.cmod.pocketlator.tuner.TunerRules
import com.winlator.cmod.ui.theme.WinlatorTheme
import kotlinx.coroutines.delay

/**
 * Per-game PocketLator screen ("Optimieren"): cursor, tweaks, expert env vars, profiles, auto-tuner.
 * Extras: container_id, shortcut_path, tab ("tuner" …), autostart.
 */
class PocketGameActivity : PocketBaseActivity() {
    var shortcut: Shortcut? = null
    override val tabCount: Int get() = 5

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcut = PocketShortcuts.load(this, intent.getIntExtra("container_id", 0), intent.getStringExtra("shortcut_path"))
        if (shortcut == null) {
            Toast.makeText(this, R.string.pl_game_not_found, Toast.LENGTH_LONG).show()
            finish(); return
        }
        PocketShortcuts.ensureSnapshot(shortcut!!)
        shortcut = PocketShortcuts.reload(shortcut!!)
        tabIndex.intValue = when (intent.getStringExtra("tab")) {
            "cursor" -> 0; "tweaks" -> 1; "expert" -> 2; "profiles" -> 3; "tuner" -> 4; else -> 1
        }
        val autostart = intent.getBooleanExtra("autostart", false)
        setContent { WinlatorTheme { Screen(autostart) } }
    }

    /** Re-reads the shortcut from disk (after the tuner or a profile changed it). */
    fun reloadShortcut() {
        shortcut = shortcut?.let { PocketShortcuts.reload(it) }
    }

    @Composable
    private fun Screen(autostart: Boolean) {
        val sc = shortcut ?: return
        val tab by tabIndex
        val tabs = listOf(stringResource(R.string.pl_tab_cursor), stringResource(R.string.pl_tab_tweaks),
            stringResource(R.string.pl_tab_expert), stringResource(R.string.pl_tab_profiles), stringResource(R.string.pl_tab_tuner))
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row {
                Column(Modifier.weight(1f)) {
                    Text(sc.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.pl_game_subtitle), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = {
                    startActivity(android.content.Intent(this@PocketGameActivity, PocketGuideActivity::class.java)
                        .putExtra("topic", if (tabIndex.intValue == 4) "tuner" else "profiles"))
                }) { Text(stringResource(R.string.pl_guide_short)) }
            }
            PocketTabs(tabs, tab) { tabIndex.intValue = it }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (tab) {
                    0 -> CursorTab(sc)
                    1 -> TweaksTab(sc)
                    2 -> ExpertTab(sc)
                    3 -> ProfilesTab(this@PocketGameActivity, sc)
                    else -> TunerTab(this@PocketGameActivity, sc, autostart)
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    @Composable
    private fun CursorTab(sc: Shortcut) {
        InfoCard(stringResource(R.string.pl_cursor_game_info))
        CursorSettings(sc)
    }

    @Composable
    private fun TweaksTab(sc: Shortcut) {
        val context = LocalContext.current
        val lang = TweakEngine.language()
        val catalog = remember { TweakEngine.catalog(context) }
        val arch = remember { TunerRules.containerArch(sc) }
        var selected by remember { mutableStateOf(TweakEngine.selected(sc)) }
        InfoCard(stringResource(R.string.pl_tweaks_info))
        val groups = listOf("performance" to R.string.pl_group_performance, "compatibility" to R.string.pl_group_compatibility,
            "graphics" to R.string.pl_group_graphics, "debug" to R.string.pl_group_debug)
        for ((group, title) in groups) {
            val items = catalog.filter { it.group == group && (it.arch.isEmpty() || it.arch == arch) }
            if (items.isEmpty()) continue
            PocketSection(stringResource(title))
            for (t in items) {
                val value = selected[t.id] ?: ""
                fun store(v: String) {
                    sc.putExtra(PocketPrefs.G_TWEAK_PREFIX + t.id, v.ifEmpty { null })
                    sc.saveData()
                    selected = TweakEngine.selected(sc)
                }
                if (t.isToggle) ToggleRow(t.title(lang), value == "1", t.help(lang)) { store(if (it) "1" else "") }
                else ChoiceRow(t.title(lang), t.options.map { it.value to it.label(lang) }, value, t.help(lang)) { store(it) }
            }
        }
        ActionRow(stringResource(R.string.pl_tweaks_reset), destructive = true) {
            for (id in selected.keys) sc.putExtra(PocketPrefs.G_TWEAK_PREFIX + id, null)
            sc.saveData()
            selected = TweakEngine.selected(sc)
        }
    }

    @Composable
    private fun ExpertTab(sc: Shortcut) {
        val context = LocalContext.current
        var env by remember { mutableStateOf(EnvVars(sc.getExtra("envVars", sc.getEffectiveEnvVars()))) }
        var editing by remember { mutableStateOf<Pair<String, String>?>(null) }
        var adding by remember { mutableStateOf(false) }
        fun save(e: EnvVars) {
            sc.putExtra("envVars", e.toString())
            sc.saveData()
            env = EnvVars(e.toString())
        }
        InfoCard(stringResource(R.string.pl_expert_info))
        ActionRow(stringResource(R.string.pl_expert_add), stringResource(R.string.pl_expert_add_help)) { adding = true }
        PocketSection(stringResource(R.string.pl_expert_current))
        for (entry in env.toStringArray()) {
            val i = entry.indexOf('=')
            val k = if (i > 0) entry.substring(0, i) else entry
            val v = if (i > 0) entry.substring(i + 1) else ""
            ActionRow("$k = $v", EnvSuggestions.describe(context, k)) { editing = k to v }
        }
        if (adding || editing != null) {
            EnvEditDialog(initial = editing, onDismiss = { adding = false; editing = null }, onDelete = editing?.let { e ->
                { val n = EnvVars(env.toString()); n.remove(e.first); save(n); editing = null }
            }) { k, v ->
                val n = EnvVars(env.toString())
                editing?.let { if (it.first != k) n.remove(it.first) }
                n.put(k, v)
                save(n)
                adding = false; editing = null
            }
        }
    }

    @Composable
    private fun EnvEditDialog(initial: Pair<String, String>?, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (String, String) -> Unit) {
        val context = LocalContext.current
        var key by remember { mutableStateOf(initial?.first ?: "") }
        var value by remember { mutableStateOf(initial?.second ?: "") }
        val suggestions = remember(key) { EnvSuggestions.matching(context, key) }
        val valid = key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*")) && !value.contains(' ')
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(if (initial == null) R.string.pl_expert_add else R.string.pl_expert_edit)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(key, { key = it.trim() }, label = { Text(stringResource(R.string.pl_expert_name)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
                    OutlinedTextField(value, { value = it.trim() }, label = { Text(stringResource(R.string.pl_expert_value)) }, singleLine = true)
                    if (value.contains(' ')) Text(stringResource(R.string.pl_expert_no_spaces), color = MaterialTheme.colorScheme.error)
                    EnvSuggestions.describe(context, key)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (initial == null && suggestions.isNotEmpty()) {
                        Text(stringResource(R.string.pl_expert_suggestions), style = MaterialTheme.typography.labelMedium)
                        for (s in suggestions.take(12)) {
                            ActionRow(s.name + (if (s.example.isNotEmpty()) " = " + s.example else ""), s.description) {
                                key = s.name; if (value.isEmpty()) value = s.example
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onSave(key, value) }, enabled = valid) { Text(stringResource(R.string.pl_save)) } },
            dismissButton = {
                Row {
                    if (onDelete != null) TextButton(onClick = onDelete) { Text(stringResource(R.string.pl_delete), color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.pl_cancel)) }
                }
            }
        )
    }
}
