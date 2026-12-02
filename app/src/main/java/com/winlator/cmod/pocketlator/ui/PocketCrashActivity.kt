package com.winlator.cmod.pocketlator.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlator.cmod.R
import com.winlator.cmod.pocketlator.CrashReporter
import com.winlator.cmod.pocketlator.PocketPrefs
import com.winlator.cmod.pocketlator.TweakEngine
import com.winlator.cmod.ui.theme.WinlatorTheme
import org.json.JSONObject

/** Understandable crash report shown after a game ended unexpectedly. */
class PocketCrashActivity : PocketBaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val file = CrashReporter.reportFile(this)
        val report = try { JSONObject(file.readText()) } catch (_: Exception) { null }
        file.delete() // show each report once
        if (report == null) { finish(); return }
        val log = ArrayList<String>()
        report.optJSONArray("log")?.let { a -> for (i in 0 until a.length()) log.add(a.getString(i)) }
        val hints = CrashReporter.hints(this, log, TweakEngine.language())
        val relevant = CrashReporter.relevant(log)
        setContent { WinlatorTheme { Screen(report, hints, relevant) } }
    }

    @Composable
    private fun Screen(report: JSONObject, hints: List<CrashReporter.Hint>, relevant: List<String>) {
        var showLog by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.pl_crash_title, report.optString("game")), style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.pl_crash_subtitle, report.optLong("runtimeMs") / 1000, report.optInt("status")),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            PocketSection(stringResource(R.string.pl_crash_hints_title))
            for (h in hints) {
                InfoCard(h.text + if (h.evidence.isNotEmpty()) "\n\n» " + h.evidence.joinToString("\n» ") { it.take(160) } else "")
            }
            ActionRow(stringResource(R.string.pl_crash_optimize), stringResource(R.string.pl_crash_optimize_help)) {
                startActivity(Intent(this@PocketCrashActivity, PocketGameActivity::class.java)
                    .putExtra("container_id", report.optInt("containerId"))
                    .putExtra("shortcut_path", report.optString("shortcutPath"))
                    .putExtra("tab", "tweaks"))
                finish()
            }
            ActionRow(stringResource(R.string.pl_crash_guide)) {
                startActivity(Intent(this@PocketCrashActivity, PocketGuideActivity::class.java).putExtra("topic", "notrunning"))
            }
            ActionRow(if (showLog) stringResource(R.string.pl_crash_hide_log) else stringResource(R.string.pl_crash_show_log, relevant.size)) {
                showLog = !showLog
            }
            if (showLog) {
                Text(relevant.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp))
            }
            ActionRow(stringResource(R.string.pl_close)) { finish() }
            ActionRow(stringResource(R.string.pl_crash_disable), destructive = true) {
                PocketPrefs.prefs(this@PocketCrashActivity).edit().putBoolean(PocketPrefs.CRASH_HINTS, false).apply()
                finish()
            }
        }
    }
}
