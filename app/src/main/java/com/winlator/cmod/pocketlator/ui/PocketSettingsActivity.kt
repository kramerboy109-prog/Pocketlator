package com.winlator.cmod.pocketlator.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.container.ContainerManager
import com.winlator.cmod.pocketlator.*
import com.winlator.cmod.pocketlator.tuner.TunerRules
import com.winlator.cmod.ui.theme.WinlatorTheme
import com.winlator.cmod.ui.theme.WinlatorThemeManager
import com.winlator.cmod.ui.theme.WinlatorThemeType
import kotlinx.coroutines.delay

/** Global PocketLator settings. */
class PocketSettingsActivity : PocketBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WinlatorTheme { Screen() } }
    }

    @Composable
    private fun Screen() {
        val context = LocalContext.current
        val prefs = PocketPrefs.prefs(context)
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) { delay(80); try { first.requestFocus() } catch (_: Exception) {} }
        var rev by remember { mutableIntStateOf(0) }

        val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) {
                val ok = PocketBackup.export(context, uri)
                Toast.makeText(context, if (ok) R.string.pl_backup_done else R.string.pl_backup_failed, Toast.LENGTH_LONG).show()
            }
        }
        val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val ok = PocketBackup.import(context, uri)
                Toast.makeText(context, if (ok) R.string.pl_restore_done else R.string.pl_backup_failed, Toast.LENGTH_LONG).show()
                rev++
            }
        }

        key(rev) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pl_settings_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.pl_settings_subtitle), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Device
            PocketSection(stringResource(R.string.pl_section_device))
            val detected = DevicePreset.isRetroidPocket6() || DevicePreset.isSnapdragon8Gen2()
            InfoCard(stringResource(if (detected) R.string.pl_preset_detected else R.string.pl_preset_not_detected) +
                    "\n\n" + stringResource(R.string.pl_preset_explain))
            ActionRow(stringResource(R.string.pl_preset_apply_all), stringResource(R.string.pl_preset_apply_all_help),
                modifier = Modifier.focusRequester(first)) {
                DevicePreset.applyRp6(context)
                Toast.makeText(context, R.string.pl_preset_applied, Toast.LENGTH_LONG).show()
                rev++
            }

            // Quick menu
            PocketSection(stringResource(R.string.pl_section_quickmenu))
            var combo by remember { mutableStateOf(prefs.getString(PocketPrefs.MENU_COMBO, "select_start") ?: "select_start") }
            ChoiceRow(stringResource(R.string.pl_menu_combo), listOf(
                "select_start" to "Select + Start", "l3_r3" to "L3 + R3", "select_l1" to "Select + L1",
                "select_r1" to "Select + R1", "l1_r1_start" to "L1 + R1 + Start", "off" to stringResource(R.string.pl_off)),
                combo, stringResource(R.string.pl_menu_combo_help)) {
                combo = it; prefs.edit().putString(PocketPrefs.MENU_COMBO, it).apply()
            }

            // Cursor
            PocketSection(stringResource(R.string.pl_section_cursor_global))
            CursorSettings(null)

            // Look
            PocketSection(stringResource(R.string.pl_section_look))
            var theme by remember { mutableStateOf(WinlatorThemeManager.currentTheme(context)) }
            ChoiceRow(stringResource(R.string.pl_theme), WinlatorThemeType.values().map { it to it.displayName }, theme,
                stringResource(R.string.pl_theme_help)) { theme = it; WinlatorThemeManager.setTheme(context, it) }
            var accent by remember { mutableIntStateOf(PocketTheme.accent(context)) }
            ChoiceRow(stringResource(R.string.pl_accent), PocketTheme.ACCENTS, accent, stringResource(R.string.pl_accent_help)) {
                accent = it; prefs.edit().putInt(PocketPrefs.ACCENT_COLOR, it).apply(); rev++
            }

            // Crash reports
            PocketSection(stringResource(R.string.pl_section_crash))
            var hints by remember { mutableStateOf(prefs.getBoolean(PocketPrefs.CRASH_HINTS, true)) }
            ToggleRow(stringResource(R.string.pl_crash_hints), hints, stringResource(R.string.pl_crash_hints_help)) {
                hints = it; prefs.edit().putBoolean(PocketPrefs.CRASH_HINTS, it).apply()
            }

            // Auto tuner
            PocketSection(stringResource(R.string.pl_section_tuner))
            var seconds by remember { mutableIntStateOf(prefs.getInt(PocketPrefs.TUNER_MEASURE_SECONDS, 60)) }
            StepperRow(stringResource(R.string.pl_tuner_seconds), seconds, 20..180, 10, { "$it s" }, stringResource(R.string.pl_tuner_seconds_help)) {
                seconds = it; prefs.edit().putInt(PocketPrefs.TUNER_MEASURE_SECONDS, it).apply()
            }
            InfoCard(stringResource(R.string.pl_tuner_rules_info, TunerRules.userRulesFile().absolutePath))

            // Backup
            PocketSection(stringResource(R.string.pl_section_backup))
            ActionRow(stringResource(R.string.pl_backup_export), stringResource(R.string.pl_backup_export_help)) {
                exportLauncher.launch("PocketLator-Backup.zip")
            }
            ActionRow(stringResource(R.string.pl_backup_import), stringResource(R.string.pl_backup_import_help)) {
                importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            }

            // About
            PocketSection(stringResource(R.string.pl_section_about))
            InfoCard(stringResource(R.string.pl_about_text))
            Spacer(Modifier.height(24.dp))
        }
        }
    }
}

/** Cursor settings, either global (shortcut == null) or per game (overrides). */
@Composable
fun CursorSettings(shortcut: com.winlator.cmod.container.Shortcut?) {
    val context = LocalContext.current
    val prefs = PocketPrefs.prefs(context)
    val game = shortcut != null
    var custom by remember { mutableStateOf(!game || PocketPrefs.gameHas(shortcut, PocketPrefs.G_CURSOR_SENS)) }
    val globalSpeed = Math.round(PocketPrefs.globalCursorSpeed(context) * 100)
    fun gi(key: String, globalKey: String, def: Int) = PocketPrefs.gameInt(shortcut, key, PocketPrefs.globalInt(context, globalKey, def))
    fun gb(key: String, globalKey: String, def: Boolean) = PocketPrefs.gameBool(shortcut, key, PocketPrefs.globalBool(context, globalKey, def))
    var speed by remember { mutableIntStateOf(PocketPrefs.gameInt(shortcut, PocketPrefs.G_CURSOR_SENS, globalSpeed)) }
    var y by remember { mutableIntStateOf(gi(PocketPrefs.G_CURSOR_Y_RATIO, PocketPrefs.CURSOR_Y_RATIO, 100)) }
    var dz by remember { mutableIntStateOf(gi(PocketPrefs.G_STICK_DEADZONE, PocketPrefs.STICK_DEADZONE, 0)) }
    var stickAccel by remember { mutableStateOf(gb(PocketPrefs.G_STICK_ACCEL, PocketPrefs.STICK_ACCEL, false)) }
    var touchAccel by remember { mutableStateOf(gb(PocketPrefs.G_TOUCH_ACCEL, PocketPrefs.TOUCH_ACCEL, true)) }
    var pkey by remember { mutableIntStateOf(gi(PocketPrefs.G_PRECISION_BUTTON, PocketPrefs.PRECISION_BUTTON, 0)) }
    var pfac by remember { mutableIntStateOf(gi(PocketPrefs.G_PRECISION_FACTOR, PocketPrefs.PRECISION_FACTOR, 35)) }

    fun saveAll() {
        if (game) {
            val s = shortcut!!
            s.putExtra(PocketPrefs.G_CURSOR_SENS, speed.toString())
            s.putExtra(PocketPrefs.G_CURSOR_Y_RATIO, y.toString())
            s.putExtra(PocketPrefs.G_STICK_DEADZONE, dz.toString())
            s.putExtra(PocketPrefs.G_STICK_ACCEL, if (stickAccel) "1" else "0")
            s.putExtra(PocketPrefs.G_TOUCH_ACCEL, if (touchAccel) "1" else "0")
            s.putExtra(PocketPrefs.G_PRECISION_BUTTON, pkey.toString())
            s.putExtra(PocketPrefs.G_PRECISION_FACTOR, pfac.toString())
            s.saveData()
        } else {
            prefs.edit().putFloat(PocketPrefs.CURSOR_SPEED, speed / 100f).putInt(PocketPrefs.CURSOR_Y_RATIO, y)
                .putInt(PocketPrefs.STICK_DEADZONE, dz).putBoolean(PocketPrefs.STICK_ACCEL, stickAccel)
                .putBoolean(PocketPrefs.TOUCH_ACCEL, touchAccel).putInt(PocketPrefs.PRECISION_BUTTON, pkey)
                .putInt(PocketPrefs.PRECISION_FACTOR, pfac).apply()
        }
    }

    if (game) {
        ToggleRow(stringResource(R.string.pl_cursor_custom), custom, stringResource(R.string.pl_cursor_custom_help)) {
            custom = it
            if (it) saveAll() else {
                val s = shortcut!!
                for (k in listOf(PocketPrefs.G_CURSOR_SENS, PocketPrefs.G_CURSOR_Y_RATIO, PocketPrefs.G_STICK_DEADZONE,
                    PocketPrefs.G_STICK_ACCEL, PocketPrefs.G_TOUCH_ACCEL, PocketPrefs.G_PRECISION_BUTTON, PocketPrefs.G_PRECISION_FACTOR))
                    s.putExtra(k, null)
                s.saveData()
            }
        }
    }
    if (!custom) return
    StepperRow(stringResource(R.string.pl_cursor_speed), speed, 10..300, 10, { "$it %" }, stringResource(R.string.pl_cursor_speed_help)) { speed = it; saveAll() }
    StepperRow(stringResource(R.string.pl_cursor_y), y, 25..400, 5, { "$it %" }, stringResource(R.string.pl_cursor_y_help)) { y = it; saveAll() }
    StepperRow(stringResource(R.string.pl_stick_deadzone), dz, 0..50, 2, { "$it %" }, stringResource(R.string.pl_stick_deadzone_help)) { dz = it; saveAll() }
    ToggleRow(stringResource(R.string.pl_stick_accel), stickAccel, stringResource(R.string.pl_stick_accel_help)) { stickAccel = it; saveAll() }
    ToggleRow(stringResource(R.string.pl_touch_accel), touchAccel, stringResource(R.string.pl_touch_accel_help)) { touchAccel = it; saveAll() }
    ChoiceRow(stringResource(R.string.pl_precision_button), PocketOverlay.precisionButtonOptions(), pkey, stringResource(R.string.pl_precision_button_help)) { pkey = it; saveAll() }
    StepperRow(stringResource(R.string.pl_precision_factor), pfac, 5..100, 5, { "$it %" }, stringResource(R.string.pl_precision_factor_help)) { pfac = it; saveAll() }
}
