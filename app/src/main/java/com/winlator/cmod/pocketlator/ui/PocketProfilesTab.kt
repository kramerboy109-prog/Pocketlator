package com.winlator.cmod.pocketlator.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.container.ShortcutPresetManager
import com.winlator.cmod.pocketlator.PocketShortcuts
import com.winlator.cmod.pocketlator.ProfileStore
import java.text.DateFormat
import java.util.Date

/** Profiles: save, apply, duplicate, rename, export/import, reset, compare. */
@Composable
fun ProfilesTab(activity: PocketGameActivity, initial: Shortcut) {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    val sc = remember(rev) { PocketShortcuts.reload(initial) }
    val profiles = remember(rev) { ProfileStore.list(context, sc) }
    var nameDialog by remember { mutableStateOf<Pair<String, (String) -> Unit>?>(null) }
    var actionsFor by remember { mutableStateOf<ProfileStore.Profile?>(null) }
    var compare by remember { mutableStateOf<Triple<String, Map<String, String>, Pair<String, Map<String, String>>>?>(null) }
    var compareFirst by remember { mutableStateOf<ProfileStore.Profile?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var exportProfile by remember { mutableStateOf<ProfileStore.Profile?>(null) }
    val currentLabel = stringResource(R.string.pl_profile_current)

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val p = exportProfile
        if (uri != null && p != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(ProfileStore.toPresetText(p).toByteArray()) }
            }.isSuccess
            Toast.makeText(context, if (ok) R.string.pl_profile_exported else R.string.pl_backup_failed, Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val values = runCatching { ShortcutPresetManager.read(context, uri) }.getOrNull()
            if (values == null) Toast.makeText(context, R.string.pl_backup_failed, Toast.LENGTH_SHORT).show()
            else {
                val filtered = values.filterKeys { PocketShortcuts.isProfileKey(it) }
                ProfileStore.save(context, sc, context.getString(R.string.pl_profile_imported_name), filtered)
                Toast.makeText(context, R.string.pl_profile_imported, Toast.LENGTH_SHORT).show()
                rev++
            }
        }
    }

    InfoCard(stringResource(R.string.pl_profiles_info))
    ActionRow(stringResource(R.string.pl_profile_save_current), stringResource(R.string.pl_profile_save_current_help)) {
        nameDialog = context.getString(R.string.pl_profile_default_name, profiles.size + 1) to { name: String ->
            ProfileStore.save(context, sc, name, PocketShortcuts.profileOf(sc)); rev += 1
        }
    }
    ActionRow(stringResource(R.string.pl_profile_import), stringResource(R.string.pl_profile_import_help)) {
        importLauncher.launch(arrayOf("*/*"))
    }
    ActionRow(stringResource(R.string.pl_profile_reset), stringResource(R.string.pl_profile_reset_help), destructive = true) {
        confirmReset = true
    }
    if (compareFirst != null) InfoCard(stringResource(R.string.pl_profile_compare_pick_second, compareFirst!!.name))

    PocketSection(stringResource(R.string.pl_profiles_saved))
    if (profiles.isEmpty()) Text(stringResource(R.string.pl_profiles_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
    for (p in profiles) {
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(p.created))
        ActionRow(p.name, stringResource(R.string.pl_profile_meta, date, p.values.size)) {
            val first = compareFirst
            if (first != null && first.name != p.name) {
                compare = Triple(first.name, first.values, p.name to p.values)
                compareFirst = null
            } else actionsFor = p
        }
    }

    actionsFor?.let { p ->
        AlertDialog(
            onDismissRequest = { actionsFor = null },
            title = { Text(p.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionRow(stringResource(R.string.pl_profile_apply), stringResource(R.string.pl_profile_apply_help)) {
                        PocketShortcuts.applyProfile(PocketShortcuts.reload(sc), p.values, true)
                        activity.reloadShortcut(); actionsFor = null; rev++
                        Toast.makeText(context, R.string.pl_profile_applied, Toast.LENGTH_SHORT).show()
                    }
                    ActionRow(stringResource(R.string.pl_profile_compare_current)) {
                        compare = Triple(p.name, p.values, currentLabel to PocketShortcuts.profileOf(PocketShortcuts.reload(sc)))
                        actionsFor = null
                    }
                    ActionRow(stringResource(R.string.pl_profile_compare_other)) { compareFirst = p; actionsFor = null }
                    ActionRow(stringResource(R.string.pl_profile_duplicate)) {
                        nameDialog = (p.name + " (2)") to { n: String -> ProfileStore.duplicate(context, sc, p, n); rev += 1 }; actionsFor = null
                    }
                    ActionRow(stringResource(R.string.pl_profile_rename)) {
                        nameDialog = p.name to { n: String -> ProfileStore.rename(context, sc, p, n); rev += 1 }; actionsFor = null
                    }
                    ActionRow(stringResource(R.string.pl_profile_export), stringResource(R.string.pl_profile_export_help)) {
                        exportProfile = p; actionsFor = null
                        exportLauncher.launch(p.name.replace(Regex("[^A-Za-z0-9 ._-]"), "_") + ".desktop")
                    }
                    ActionRow(stringResource(R.string.pl_delete), destructive = true) {
                        ProfileStore.delete(context, sc, p.name); actionsFor = null; rev++
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actionsFor = null }) { Text(stringResource(R.string.pl_close)) } }
        )
    }

    nameDialog?.let { (initialName, onOk) ->
        var name by remember(initialName) { mutableStateOf(initialName) }
        AlertDialog(
            onDismissRequest = { nameDialog = null },
            title = { Text(stringResource(R.string.pl_profile_name)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { if (name.isNotBlank()) { onOk(name.trim()); nameDialog = null } }) { Text(stringResource(R.string.pl_save)) } },
            dismissButton = { TextButton(onClick = { nameDialog = null }) { Text(stringResource(R.string.pl_cancel)) } }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.pl_profile_reset)) },
            text = { Text(stringResource(R.string.pl_profile_reset_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    // Keep a safety copy before resetting.
                    ProfileStore.save(context, sc, context.getString(R.string.pl_profile_before_reset), PocketShortcuts.profileOf(sc))
                    PocketShortcuts.resetToContainer(PocketShortcuts.reload(sc))
                    activity.reloadShortcut(); confirmReset = false; rev++
                }) { Text(stringResource(R.string.pl_profile_reset), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.pl_cancel)) } }
        )
    }

    compare?.let { (nameA, a, second) ->
        CompareDialog(nameA, a, second.first, second.second) { compare = null }
    }
}

@Composable
fun CompareDialog(nameA: String, a: Map<String, String>, nameB: String, b: Map<String, String>, onDismiss: () -> Unit) {
    var onlyDiff by remember { mutableStateOf(true) }
    val diff = remember(a, b) { PocketShortcuts.diffKeys(a, b).toSet() }
    val keys = remember(a, b, onlyDiff) {
        val all = LinkedHashSet<String>()
        for (k in PocketShortcuts.PROFILE_KEYS) if (a.containsKey(k) || b.containsKey(k)) all.add(k)
        all.addAll(a.keys); all.addAll(b.keys)
        if (onlyDiff) all.filter { it in diff } else all.toList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pl_profile_compare_title, diff.size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ToggleRow(stringResource(R.string.pl_profile_only_diff), onlyDiff) { onlyDiff = it }
                Row(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pl_setting), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(nameA, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(nameB, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                }
                for (k in keys) {
                    val highlight = k in diff
                    Row(Modifier.fillMaxWidth().background(
                        if (highlight) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface)
                        .padding(vertical = 3.dp)) {
                        Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        Text(a[k] ?: "–", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(b[k] ?: "–", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (keys.isEmpty()) Text(stringResource(R.string.pl_profile_identical))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.pl_close)) } }
    )
}
