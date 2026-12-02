package com.winlator.cmod.pocketlator.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.winlator.cmod.R
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.pocketlator.PocketOverlay
import com.winlator.cmod.pocketlator.PocketPrefs
import com.winlator.cmod.pocketlator.PocketShortcuts
import com.winlator.cmod.pocketlator.TweakEngine
import com.winlator.cmod.pocketlator.tuner.ExeAnalyzer
import com.winlator.cmod.pocketlator.tuner.TunerManager
import com.winlator.cmod.pocketlator.tuner.TunerRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TunerTab(activity: PocketGameActivity, initial: Shortcut, autostart: Boolean) {
    val context = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    val session = remember(rev) { TunerManager.load(context, PocketShortcuts.gameKey(initial)) }
    val analysis by produceState<ExeAnalyzer.Analysis?>(null) { value = withContext(Dispatchers.IO) { ExeAnalyzer.analyze(initial) } }
    val startProfile = remember(analysis) { analysis?.let { TunerRules.startProfile(context, initial, it, TweakEngine.language()) } }

    // Stage A
    PocketSection(stringResource(R.string.pl_tuner_stage_a))
    val a = analysis
    if (a == null) Text(stringResource(R.string.pl_tuner_analyzing))
    else {
        Text(stringResource(R.string.pl_tuner_analysis_line, a.exe?.name ?: "?", a.arch, a.dx.uppercase(Locale.ROOT),
            a.engine, if (a.dotNet) "ja/yes" else "–"), style = MaterialTheme.typography.bodyMedium)
        startProfile?.notes?.forEach { InfoCard(it) }
        if (session == null && startProfile != null && startProfile.changes.isNotEmpty()) {
            ActionRow(stringResource(R.string.pl_tuner_apply_start), stringResource(R.string.pl_tuner_apply_start_help,
                startProfile.changes.entries.joinToString(", ") { it.key.removePrefix(PocketPrefs.G_TWEAK_PREFIX) + "=" + it.value })) {
                val sc = PocketShortcuts.reload(initial)
                for ((k, v) in startProfile.changes) sc.putExtra(k, v.ifEmpty { null })
                sc.saveData(); activity.reloadShortcut()
                Toast.makeText(context, R.string.pl_profile_applied, Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Stage B
    PocketSection(stringResource(R.string.pl_tuner_stage_b))
    when {
        session == null -> NewSession(activity, initial, a, startProfile) { rev++ }
        session.isRunning -> RunningSession(activity, session, autostart) { rev++ }
        else -> FinishedSession(activity, session) { rev++ }
    }

    // History
    val history = remember(rev) { TunerManager.history(context, PocketShortcuts.gameKey(initial)) }
    if (history.length() > 0) {
        PocketSection(stringResource(R.string.pl_tuner_history))
        for (i in history.length() - 1 downTo 0) {
            val h = history.getJSONObject(i)
            val best = h.optJSONObject("best")
            val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(h.optLong("date")))
            Text("$date · ${goalLabel(h.optString("goal"), h.optInt("target"))} · ${h.optString("outcome")} · " +
                    (best?.let { String.format(Locale.US, "Ø %.1f FPS · %s", it.optDouble("avg"), it.optString("label")) } ?: "–"),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun goalLabel(goal: String, target: Int): String = when (goal) {
    "STABLE_TARGET" -> stringResource(R.string.pl_goal_stable, target)
    "QUALITY_MIN" -> stringResource(R.string.pl_goal_quality, target)
    else -> stringResource(R.string.pl_goal_max)
}

@Composable
private fun NewSession(activity: PocketGameActivity, sc: Shortcut, analysis: ExeAnalyzer.Analysis?,
                       start: TunerRules.StartProfile?, changed: () -> Unit) {
    val context = LocalContext.current
    var goal by remember { mutableStateOf(TunerManager.Goal.STABLE_TARGET) }
    var target by remember { mutableIntStateOf(40) }
    var seconds by remember { mutableIntStateOf(PocketPrefs.globalInt(context, PocketPrefs.TUNER_MEASURE_SECONDS, 60)) }
    InfoCard(stringResource(R.string.pl_tuner_intro))
    ChoiceRow(stringResource(R.string.pl_tuner_goal), listOf(
        TunerManager.Goal.MAX_FPS to stringResource(R.string.pl_goal_max_short),
        TunerManager.Goal.STABLE_TARGET to stringResource(R.string.pl_goal_stable_short),
        TunerManager.Goal.QUALITY_MIN to stringResource(R.string.pl_goal_quality_short)), goal,
        stringResource(R.string.pl_tuner_goal_help)) { goal = it }
    if (goal != TunerManager.Goal.MAX_FPS) {
        ChoiceRow(stringResource(R.string.pl_tuner_target), listOf(30 to "30 FPS", 40 to "40 FPS", 60 to "60 FPS", 120 to "120 FPS"),
            target, stringResource(R.string.pl_tuner_target_help)) { target = it }
    }
    StepperRow(stringResource(R.string.pl_tuner_seconds), seconds, 20..180, 10, { "$it s" }) { seconds = it }
    if (analysis == null) return
    val plan = remember(goal, target) { TunerManager.plan(context, sc, goal, target, analysis, start) }
    val runs = plan.sumOf { it.candidates.size }
    val minutes = (runs * (seconds + 75) + 59) / 60
    PocketSection(stringResource(R.string.pl_tuner_plan))
    for (st in plan) {
        Text("• " + PocketOverlay.stageTitle(st.id) + ": " + st.candidates.joinToString(", ") { it.label },
            style = MaterialTheme.typography.bodySmall)
    }
    InfoCard(stringResource(R.string.pl_tuner_plan_summary, runs, minutes))
    ActionRow(stringResource(R.string.pl_tuner_start), stringResource(R.string.pl_tuner_start_help)) {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }.getOrDefault("")
        val s = TunerManager.start(context, sc, goal, target, seconds, analysis, start, version)
        TunerManager.prepareRun(context, s)?.let { TunerManager.launch(activity, it) }
        changed()
    }
}

@Composable
private fun RunningSession(activity: PocketGameActivity, s: TunerManager.Session, autostart: Boolean, changed: () -> Unit) {
    val context = LocalContext.current
    Text(stringResource(R.string.pl_tuner_progress, s.doneRuns, s.totalRuns, goalLabel(s.goal.name, s.target)),
        style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.pl_tuner_candidate, PocketOverlay.stageTitle(s.currentStage?.id), s.currentCandidate?.label ?: "–"),
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    s.runs.lastOrNull()?.let { r ->
        Text(stringResource(R.string.pl_tuner_last_run, r.label, ratingLabel(r.rating),
            String.format(Locale.US, "%.1f", r.avgFps)), style = MaterialTheme.typography.bodySmall)
    }
    var countdown by remember { mutableIntStateOf(if (autostart && !s.runActive) 5 else -1) }
    LaunchedEffect(countdown) {
        if (countdown > 0) { delay(1000); countdown-- }
        else if (countdown == 0) {
            countdown = -1
            TunerManager.prepareRun(context, s)?.let { TunerManager.launch(activity, it) }
        }
    }
    if (s.runActive) {
        InfoCard(stringResource(R.string.pl_tuner_unrated))
        ActionRow(stringResource(R.string.pl_tuner_retry)) {
            TunerManager.prepareRun(context, s)?.let { TunerManager.launch(activity, it) }
        }
        ActionRow(stringResource(R.string.pl_tuner_mark_crash), destructive = true) {
            TunerManager.record(context, s, 0f, 0f, 0f, 0f, 0f, 0f, TunerManager.Rating.CRASH); changed()
        }
    } else {
        if (countdown > 0) InfoCard(stringResource(R.string.pl_tuner_countdown, countdown))
        ActionRow(stringResource(R.string.pl_tuner_next_run), stringResource(R.string.pl_tuner_next_run_help, PocketOverlay.comboLabel(context))) {
            countdown = -1
            TunerManager.prepareRun(context, s)?.let { TunerManager.launch(activity, it) }
        }
        if (countdown > 0) ActionRow(stringResource(R.string.pl_tuner_pause)) { countdown = -1 }
        ActionRow(stringResource(R.string.pl_tuner_skip)) {
            TunerManager.record(context, s, 0f, 0f, 0f, 0f, 0f, 0f, TunerManager.Rating.SKIPPED); changed()
        }
    }
    ActionRow(stringResource(R.string.pl_tuner_abort), stringResource(R.string.pl_tuner_abort_help), destructive = true) {
        TunerManager.discard(context, s); activity.reloadShortcut(); changed()
    }
    ResultsTable(s)
}

@Composable
private fun FinishedSession(activity: PocketGameActivity, s: TunerManager.Session, changed: () -> Unit) {
    val context = LocalContext.current
    val rec = TunerManager.recommendation(s)
    Text(stringResource(R.string.pl_tuner_done_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    if (rec != null) {
        InfoCard(stringResource(R.string.pl_tuner_recommendation, rec.label,
            String.format(Locale.US, "%.1f", rec.avgFps), String.format(Locale.US, "%.1f", rec.low1Fps)) +
                "\n" + rec.changes.entries.joinToString("\n") { "• " + it.key.removePrefix(PocketPrefs.G_TWEAK_PREFIX) + " = " + it.value.ifEmpty { "–" } })
    } else InfoCard(stringResource(R.string.pl_tuner_no_result))
    ActionRow(stringResource(R.string.pl_tuner_apply), stringResource(R.string.pl_tuner_apply_help)) {
        TunerManager.apply(context, s); activity.reloadShortcut()
        Toast.makeText(context, R.string.pl_profile_applied, Toast.LENGTH_LONG).show(); changed()
    }
    ActionRow(stringResource(R.string.pl_tuner_discard), stringResource(R.string.pl_tuner_discard_help), destructive = true) {
        TunerManager.discard(context, s); activity.reloadShortcut(); changed()
    }
    ResultsTable(s)
}

@Composable
private fun ratingLabel(r: TunerManager.Rating): String = when (r) {
    TunerManager.Rating.OK -> stringResource(R.string.pl_rate_ok_short)
    TunerManager.Rating.MINOR -> stringResource(R.string.pl_rate_minor_short)
    TunerManager.Rating.BROKEN -> stringResource(R.string.pl_rate_broken_short)
    TunerManager.Rating.CRASH -> stringResource(R.string.pl_rate_crash_short)
    TunerManager.Rating.SKIPPED -> stringResource(R.string.pl_rate_skipped_short)
}

@Composable
private fun ResultsTable(s: TunerManager.Session) {
    if (s.runs.isEmpty()) return
    val best = TunerManager.recommendation(s)
    PocketSection(stringResource(R.string.pl_tuner_results))
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        val head = listOf(stringResource(R.string.pl_col_stage), stringResource(R.string.pl_col_candidate), "Ø FPS", "1% Low",
            "± ms", "°C", "W", stringResource(R.string.pl_col_rating))
        val widths = listOf(110, 190, 70, 70, 60, 50, 50, 110)
        Row { head.forEachIndexed { i, h -> Text(h, Modifier.width(widths[i].dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium) } }
        for (r in s.runs) {
            val isBest = best != null && r === best
            Row(Modifier.background(if (isBest) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface)
                .padding(vertical = 3.dp)) {
                val cells = listOf(PocketOverlay.stageTitle(r.stage), r.label,
                    String.format(Locale.US, "%.1f", r.avgFps), String.format(Locale.US, "%.1f", r.low1Fps),
                    String.format(Locale.US, "%.1f", r.stdDevMs), if (r.maxTempC > 0) String.format(Locale.US, "%.0f", r.maxTempC) else "–",
                    if (r.powerW > 0) String.format(Locale.US, "%.1f", r.powerW) else "–", ratingLabel(r.rating) + if (isBest) " ★" else "")
                cells.forEachIndexed { i, c -> Text(c, Modifier.width(widths[i].dp), style = MaterialTheme.typography.bodySmall, maxLines = 2) }
            }
        }
    }
}
