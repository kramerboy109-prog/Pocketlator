package com.winlator.cmod.pocketlator

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.winlator.cmod.R
import com.winlator.cmod.XServerDisplayActivity
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.pocketlator.tuner.TunerManager
import com.winlator.cmod.pocketlator.ui.*
import kotlinx.coroutines.*
import java.lang.ref.WeakReference
import java.util.Locale

/**
 * In-game PocketLator quick menu (opened with the configured button combo, default Select + Start)
 * plus a non-interactive banner for the info bar and auto-tuner status.
 */
object PocketOverlay {
    enum class Mode { MENU, RATING, AFTER_RATING }

    private var activityRef = WeakReference<XServerDisplayActivity>(null)
    private var shortcut: Shortcut? = null
    private var menuView: ComposeView? = null
    private var bannerView: ComposeView? = null
    private var previousFocus: WeakReference<View?> = WeakReference(null)
    private var scope: CoroutineScope = MainScope()

    private val openState = mutableStateOf(false)
    private val modeState = mutableStateOf(Mode.MENU)
    private val tabState = mutableIntStateOf(0)
    private val revision = mutableIntStateOf(0)
    // Measurement
    private val measuring = mutableStateOf(false)
    private val measureElapsed = mutableIntStateOf(0)
    private val liveFps = mutableFloatStateOf(0f)
    private var lastResult: PocketFrameMeter.Result? = null
    private var lastPower = 0f
    // Info bar
    private val infoText = mutableStateOf("")

    @JvmStatic
    fun attach(activity: XServerDisplayActivity, shortcut: Shortcut?) {
        detach()
        activityRef = WeakReference(activity)
        this.shortcut = shortcut
        scope = MainScope()
        openState.value = false
        measuring.value = false
        modeState.value = Mode.MENU
        tabState.intValue = 0

        val banner = ComposeView(activity).apply {
            isFocusable = false
            isFocusableInTouchMode = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setContent { MaterialTheme(colorScheme = PocketTheme.overlayScheme(activity)) { Banner() } }
        }
        val menu = ComposeView(activity).apply {
            visibility = View.GONE
            isFocusable = true
            isFocusableInTouchMode = true
            setContent { MaterialTheme(colorScheme = PocketTheme.overlayScheme(activity)) { Menu() } }
        }
        val lp = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        activity.addContentView(banner, lp)
        activity.addContentView(menu, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        bannerView = banner
        menuView = menu
        startInfoLoop()
    }

    @JvmStatic
    fun detach() {
        scope.cancel()
        if (PocketFrameMeter.isRunning()) PocketFrameMeter.stop()
        menuView = null
        bannerView = null
    }

    @JvmStatic
    fun isOpen(): Boolean = openState.value

    @JvmStatic
    fun open() {
        val activity = activityRef.get() ?: return
        val menu = menuView ?: return
        previousFocus = WeakReference(activity.currentFocus)
        if (modeState.value == Mode.MENU) tabState.intValue = if (TunerManager.activeFor(activity, shortcut) != null) 0 else tabState.intValue
        revision.intValue++
        openState.value = true
        menu.visibility = View.VISIBLE
        menu.requestFocus()
    }

    @JvmStatic
    fun close() {
        if (modeState.value == Mode.RATING) return // a rating is required after a measurement
        openState.value = false
        menuView?.visibility = View.GONE
        previousFocus.get()?.requestFocus()
    }

    /** Translates controller keys for Compose and forwards them to the menu. Always consumes. */
    @JvmStatic
    fun dispatchKey(event: KeyEvent): Boolean {
        val menu = menuView ?: return false
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (down && event.repeatCount == 0) close(); return true
            }
            KeyEvent.KEYCODE_BUTTON_L1 -> { if (down) switchTab(-1); return true }
            KeyEvent.KEYCODE_BUTTON_R1 -> { if (down) switchTab(1); return true }
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_START -> {
                menu.dispatchKeyEvent(KeyEvent(event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER, event.repeatCount))
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (!menu.hasFocus()) menu.requestFocus()
                menu.dispatchKeyEvent(event); return true
            }
        }
        return true
    }

    private fun switchTab(delta: Int) {
        if (modeState.value != Mode.MENU) return
        val count = tabCount()
        tabState.intValue = (tabState.intValue + delta + count) % count
    }

    private fun tabCount(): Int {
        val activity = activityRef.get() ?: return 2
        return if (TunerManager.activeFor(activity, shortcut) != null) 3 else 2
    }

    // ---------------- Info bar / tuner banner ----------------

    private fun startInfoLoop() {
        scope.launch {
            while (isActive) {
                val activity = activityRef.get() ?: break
                if (PocketPrefs.globalBool(activity, "pl_infobar", false)) {
                    val text = withContext(Dispatchers.IO) { infoLine(activity) }
                    infoText.value = text
                } else infoText.value = ""
                delay(1000)
            }
        }
    }

    private fun infoLine(activity: XServerDisplayActivity): String {
        val parts = ArrayList<String>()
        val clusters = DeviceSensors.cpuClusters()
        if (clusters[2] > 0) parts.add(String.format(Locale.US, "CPU %.1f/%.1f GHz", clusters[1] / 1000f, clusters[2] / 1000f))
        else DeviceSensors.cpuMaxMHz().takeIf { it > 0 }?.let { parts.add(String.format(Locale.US, "CPU %.1f GHz", it / 1000f)) }
        DeviceSensors.gpuMHz().takeIf { it > 0 }?.let { parts.add("GPU $it MHz") }
        val thermal = DeviceSensors.maxThermalC()
        val battTemp = DeviceSensors.batteryTempC(activity)
        if (thermal > 0) parts.add(String.format(Locale.US, "%.0f °C", thermal))
        else if (battTemp > 0) parts.add(String.format(Locale.US, "Akku %.0f °C", battTemp))
        DeviceSensors.powerW(activity).takeIf { it > 0 }?.let { parts.add(String.format(Locale.US, "%.1f W", it)) }
        DeviceSensors.batteryPercent(activity).takeIf { it in 0..100 }?.let { parts.add("$it %") }
        return parts.joinToString("  ·  ")
    }

    @Composable
    private fun Banner() {
        val context = LocalContext.current
        val info by infoText
        val isMeasuring by measuring
        val elapsed by measureElapsed
        val fps by liveFps
        val rev by revision
        val session = remember(rev) { TunerManager.activeFor(context, shortcut) }
        val pos = PocketPrefs.globalInt(context, "pl_infobar_pos", 1)
        val size = PocketPrefs.globalInt(context, "pl_infobar_size", 1)
        val alpha = PocketPrefs.globalInt(context, "pl_infobar_alpha", 70) / 100f
        val align = when (pos) { 0 -> Alignment.TopStart; 2 -> Alignment.BottomStart; 3 -> Alignment.BottomEnd; else -> Alignment.TopEnd }
        val fontSize = when (size) { 0 -> 11.sp; 2 -> 16.sp; else -> 13.sp }
        Box(Modifier.fillMaxSize().padding(8.dp)) {
            Column(Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                if (isMeasuring && session != null) {
                    Pill(stringResource(R.string.pl_tuner_measuring, elapsed, session.seconds, fps.toInt()), Color(0xCCB00020), 14.sp)
                } else if (session != null && session.runActive && !openState.value) {
                    Pill(stringResource(R.string.pl_tuner_banner_ready, session.doneRuns + 1, session.totalRuns, comboLabel(context)),
                        Color(0xB3000000), 13.sp)
                }
            }
            if (info.isNotEmpty()) Box(Modifier.align(align)) { Pill(info, Color.Black.copy(alpha = alpha), fontSize) }
        }
    }

    @Composable
    private fun Pill(text: String, bg: Color, size: androidx.compose.ui.unit.TextUnit) {
        Text(text, color = Color.White, fontSize = size, fontWeight = FontWeight.Medium,
            modifier = Modifier.background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp))
    }

    fun comboLabel(context: android.content.Context): String =
        when (PocketPrefs.prefs(context).getString(PocketPrefs.MENU_COMBO, "select_start")) {
            "l3_r3" -> "L3 + R3"
            "select_l1" -> "Select + L1"
            "select_r1" -> "Select + R1"
            "l1_r1_start" -> "L1 + R1 + Start"
            "off" -> "–"
            else -> "Select + Start"
        }

    // ---------------- Menu ----------------

    @Composable
    private fun Menu() {
        val isOpen by openState
        if (!isOpen) return
        val mode by modeState
        val tab by tabState
        val rev by revision
        val context = LocalContext.current
        val session = remember(rev, mode) { TunerManager.activeFor(context, shortcut) }
        val firstFocus = remember { FocusRequester() }
        LaunchedEffect(isOpen, mode, tab) {
            delay(60)
            try { firstFocus.requestFocus() } catch (_: Exception) {}
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.widthIn(max = 620.dp).fillMaxWidth(0.92f).fillMaxHeight(0.92f)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("PocketLator", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.pl_overlay_hint), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    when (mode) {
                        Mode.RATING -> RatingPanel(session, firstFocus)
                        Mode.AFTER_RATING -> AfterRatingPanel(session, firstFocus)
                        Mode.MENU -> {
                            val tabs = buildList {
                                if (session != null) add(stringResource(R.string.pl_tab_tuner))
                                add(stringResource(R.string.pl_tab_quick))
                                add(stringResource(R.string.pl_tab_infobar))
                            }
                            val safeTab = tab.coerceIn(0, tabs.size - 1)
                            PocketTabs(tabs, safeTab) { tabState.intValue = it }
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val offset = if (session != null) 0 else 1
                                when (safeTab + offset) {
                                    0 -> TunerPanel(session!!, firstFocus)
                                    1 -> QuickPanel(firstFocus)
                                    else -> InfoBarPanel(firstFocus)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun QuickPanel(firstFocus: FocusRequester) {
        val activity = activityRef.get() ?: return
        val sc = activity.shortcut
        var scopeGame by remember { mutableStateOf(sc != null) }
        var fps by remember { mutableIntStateOf(currentFpsLimit(activity)) }
        var speed by remember { mutableIntStateOf(CursorTuning.getSpeedPercent()) }
        var yRatio by remember { mutableIntStateOf(CursorTuning.getYRatioPercent()) }
        var deadzone by remember { mutableIntStateOf(CursorTuning.getStickDeadzonePercent()) }
        var stickAccel by remember { mutableStateOf(CursorTuning.isStickAccel()) }
        var touchAccel by remember { mutableStateOf(CursorTuning.isTouchAccel()) }
        var precision by remember { mutableIntStateOf(CursorTuning.getPrecisionFactorPercent()) }
        var precisionKey by remember { mutableIntStateOf(CursorTuning.getPrecisionButton()) }

        fun persist(gameKey: String, globalKey: String, value: Int, isFloatSpeed: Boolean = false) {
            if (scopeGame && sc != null) { sc.putExtra(gameKey, value.toString()); sc.saveData() }
            else {
                val e = PocketPrefs.prefs(activity).edit()
                if (isFloatSpeed) e.putFloat(globalKey, value / 100f) else e.putInt(globalKey, value)
                e.apply()
            }
        }
        fun persistBool(gameKey: String, globalKey: String, value: Boolean) {
            if (scopeGame && sc != null) { sc.putExtra(gameKey, if (value) "1" else "0"); sc.saveData() }
            else PocketPrefs.prefs(activity).edit().putBoolean(globalKey, value).apply()
        }

        PocketSection(stringResource(R.string.pl_section_performance))
        ChoiceRow(stringResource(R.string.pl_fps_limit), FPS_OPTIONS.map { it to (if (it == 0) stringResource(R.string.pl_unlimited) else "$it FPS") },
            fps, help = stringResource(R.string.pl_fps_limit_help), modifier = Modifier.focusRequester(firstFocus)) {
            fps = it; applyFpsLimit(activity, it)
        }
        PocketSection(stringResource(R.string.pl_section_cursor))
        if (sc != null) ChoiceRow(stringResource(R.string.pl_applies_to),
            listOf(true to stringResource(R.string.pl_scope_game), false to stringResource(R.string.pl_scope_global)), scopeGame) { scopeGame = it }
        StepperRow(stringResource(R.string.pl_cursor_speed), speed, 10..300, 10, { "$it %" }, stringResource(R.string.pl_cursor_speed_help)) {
            speed = it; CursorTuning.setSpeedPercent(it); persist(PocketPrefs.G_CURSOR_SENS, PocketPrefs.CURSOR_SPEED, it, true)
        }
        StepperRow(stringResource(R.string.pl_cursor_y), yRatio, 25..400, 5, { "$it %" }, stringResource(R.string.pl_cursor_y_help)) {
            yRatio = it; CursorTuning.setYRatioPercent(it); persist(PocketPrefs.G_CURSOR_Y_RATIO, PocketPrefs.CURSOR_Y_RATIO, it)
        }
        StepperRow(stringResource(R.string.pl_stick_deadzone), deadzone, 0..50, 2, { "$it %" }, stringResource(R.string.pl_stick_deadzone_help)) {
            deadzone = it; CursorTuning.setStickDeadzonePercent(it); persist(PocketPrefs.G_STICK_DEADZONE, PocketPrefs.STICK_DEADZONE, it)
        }
        ToggleRow(stringResource(R.string.pl_stick_accel), stickAccel, stringResource(R.string.pl_stick_accel_help)) {
            stickAccel = it; CursorTuning.setStickAccel(it); persistBool(PocketPrefs.G_STICK_ACCEL, PocketPrefs.STICK_ACCEL, it)
        }
        ToggleRow(stringResource(R.string.pl_touch_accel), touchAccel, stringResource(R.string.pl_touch_accel_help)) {
            touchAccel = it; CursorTuning.setTouchAccel(it); persistBool(PocketPrefs.G_TOUCH_ACCEL, PocketPrefs.TOUCH_ACCEL, it)
        }
        ChoiceRow(stringResource(R.string.pl_precision_button), precisionButtonOptions(), precisionKey, stringResource(R.string.pl_precision_button_help)) {
            precisionKey = it; CursorTuning.setPrecisionButton(it); persist(PocketPrefs.G_PRECISION_BUTTON, PocketPrefs.PRECISION_BUTTON, it)
        }
        StepperRow(stringResource(R.string.pl_precision_factor), precision, 5..100, 5, { "$it %" }, stringResource(R.string.pl_precision_factor_help)) {
            precision = it; CursorTuning.setPrecisionFactorPercent(it); persist(PocketPrefs.G_PRECISION_FACTOR, PocketPrefs.PRECISION_FACTOR, it)
        }
        PocketSection(stringResource(R.string.pl_section_more))
        ActionRow(stringResource(R.string.pl_open_ludashi_menu), stringResource(R.string.pl_open_ludashi_menu_help)) {
            close(); activity.onBackPressed()
        }
        ActionRow(stringResource(R.string.pl_exit_game), destructive = true) {
            close(); PocketSession.onExitRequested(); activity.pocketExit()
        }
    }

    @Composable
    private fun InfoBarPanel(firstFocus: FocusRequester) {
        val context = LocalContext.current
        val prefs = PocketPrefs.prefs(context)
        var enabled by remember { mutableStateOf(prefs.getBoolean("pl_infobar", false)) }
        var pos by remember { mutableIntStateOf(prefs.getInt("pl_infobar_pos", 1)) }
        var size by remember { mutableIntStateOf(prefs.getInt("pl_infobar_size", 1)) }
        var alpha by remember { mutableIntStateOf(prefs.getInt("pl_infobar_alpha", 70)) }
        ToggleRow(stringResource(R.string.pl_infobar), enabled, stringResource(R.string.pl_infobar_help), Modifier.focusRequester(firstFocus)) {
            enabled = it; prefs.edit().putBoolean("pl_infobar", it).apply()
        }
        ChoiceRow(stringResource(R.string.pl_infobar_position), listOf(
            0 to stringResource(R.string.pl_pos_top_left), 1 to stringResource(R.string.pl_pos_top_right),
            2 to stringResource(R.string.pl_pos_bottom_left), 3 to stringResource(R.string.pl_pos_bottom_right)), pos) {
            pos = it; prefs.edit().putInt("pl_infobar_pos", it).apply(); revision.intValue++
        }
        ChoiceRow(stringResource(R.string.pl_infobar_size), listOf(0 to stringResource(R.string.pl_size_small),
            1 to stringResource(R.string.pl_size_medium), 2 to stringResource(R.string.pl_size_large)), size) {
            size = it; prefs.edit().putInt("pl_infobar_size", it).apply(); revision.intValue++
        }
        StepperRow(stringResource(R.string.pl_infobar_opacity), alpha, 0..100, 10, { "$it %" }) {
            alpha = it; prefs.edit().putInt("pl_infobar_alpha", it).apply(); revision.intValue++
        }
        InfoCard(stringResource(R.string.pl_infobar_hud_note))
    }

    // ---------------- Auto-tuner in game ----------------

    @Composable
    private fun TunerPanel(session: TunerManager.Session, firstFocus: FocusRequester) {
        val activity = activityRef.get() ?: return
        val isMeasuring by measuring
        val cand = session.currentCandidate
        Text(stringResource(R.string.pl_tuner_run_of, session.doneRuns + 1, session.totalRuns), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.pl_tuner_candidate, stageTitle(session.currentStage?.id), cand?.label ?: "–"),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        InfoCard(stringResource(R.string.pl_tuner_ingame_help, session.seconds))
        if (!isMeasuring) {
            ActionRow(stringResource(R.string.pl_tuner_start_measure, session.seconds), modifier = Modifier.focusRequester(firstFocus)) {
                startMeasurement(activity, session.seconds)
                close()
            }
        } else {
            ActionRow(stringResource(R.string.pl_tuner_stop_measure), modifier = Modifier.focusRequester(firstFocus)) {
                finishMeasurement()
            }
        }
        ActionRow(stringResource(R.string.pl_tuner_rate_broken_now), stringResource(R.string.pl_tuner_rate_broken_now_help)) {
            if (PocketFrameMeter.isRunning()) PocketFrameMeter.stop()
            measuring.value = false
            TunerManager.record(activity, session, 0f, 0f, 0f, 0f, 0f, 0f, TunerManager.Rating.BROKEN)
            modeState.value = Mode.AFTER_RATING
        }
    }

    private fun startMeasurement(activity: XServerDisplayActivity, seconds: Int) {
        PocketFrameMeter.start()
        measuring.value = true
        measureElapsed.intValue = 0
        val powerSamples = ArrayList<Float>()
        scope.launch {
            var lastFrames = 0L
            while (isActive && measuring.value) {
                delay(1000)
                val elapsed = PocketFrameMeter.elapsedSeconds()
                measureElapsed.intValue = elapsed.toInt()
                val frames = PocketFrameMeter.frames()
                liveFps.floatValue = (frames - lastFrames).toFloat()
                lastFrames = frames
                withContext(Dispatchers.IO) {
                    val t = maxOf(DeviceSensors.maxThermalC(), DeviceSensors.batteryTempC(activity))
                    PocketFrameMeter.addTemperature(t)
                    DeviceSensors.powerW(activity).takeIf { it > 0 }?.let { synchronized(powerSamples) { powerSamples.add(it) } }
                }
                if (elapsed >= seconds) break
            }
            lastPower = synchronized(powerSamples) { if (powerSamples.isEmpty()) 0f else powerSamples.average().toFloat() }
            if (measuring.value) finishMeasurement()
        }
    }

    private fun finishMeasurement() {
        if (!PocketFrameMeter.isRunning()) return
        lastResult = PocketFrameMeter.stop()
        measuring.value = false
        modeState.value = Mode.RATING
        open()
    }

    @Composable
    private fun RatingPanel(session: TunerManager.Session?, firstFocus: FocusRequester) {
        val activity = activityRef.get() ?: return
        val r = lastResult
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r != null) {
                Text(String.format(Locale.US, "Ø %.1f FPS  ·  1%% Low %.1f  ·  ± %.1f ms", r.avgFps, r.low1Fps, r.frameTimeStdDevMs),
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val extra = ArrayList<String>()
                if (r.maxTempC > 0) extra.add(String.format(Locale.US, "max %.0f °C", r.maxTempC))
                if (lastPower > 0) extra.add(String.format(Locale.US, "%.1f W", lastPower))
                if (r.dropPct >= 8f) extra.add(String.format(Locale.US, "−%.0f %% (Throttling?)", r.dropPct))
                if (extra.isNotEmpty()) Text(extra.joinToString("  ·  "), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (r.frames < 30) InfoCard(stringResource(R.string.pl_tuner_no_frames))
            }
            Text(stringResource(R.string.pl_tuner_question), style = MaterialTheme.typography.titleLarge)
            fun rate(rating: TunerManager.Rating) {
                if (session != null && r != null) {
                    TunerManager.record(activity, session, r.avgFps, r.low1Fps, r.frameTimeStdDevMs, r.maxTempC, lastPower, r.dropPct, rating)
                }
                modeState.value = Mode.AFTER_RATING
                revision.intValue++
            }
            ActionRow(stringResource(R.string.pl_rate_ok), modifier = Modifier.focusRequester(firstFocus)) { rate(TunerManager.Rating.OK) }
            ActionRow(stringResource(R.string.pl_rate_minor), stringResource(R.string.pl_rate_minor_help)) { rate(TunerManager.Rating.MINOR) }
            ActionRow(stringResource(R.string.pl_rate_broken), stringResource(R.string.pl_rate_broken_help), destructive = true) { rate(TunerManager.Rating.BROKEN) }
            ActionRow(stringResource(R.string.pl_rate_repeat)) {
                modeState.value = Mode.MENU
                close()
            }
        }
    }

    @Composable
    private fun AfterRatingPanel(session: TunerManager.Session?, firstFocus: FocusRequester) {
        val activity = activityRef.get() ?: return
        val context = LocalContext.current
        val fresh = remember { session?.let { TunerManager.load(context, it.gameKey) } }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fresh == null || !fresh.isRunning) {
                Text(stringResource(R.string.pl_tuner_all_done), style = MaterialTheme.typography.titleMedium)
            } else {
                Text(stringResource(R.string.pl_tuner_next_is, fresh.currentCandidate?.label ?: "–"), style = MaterialTheme.typography.titleMedium)
            }
            ActionRow(stringResource(R.string.pl_tuner_exit_continue), stringResource(R.string.pl_tuner_exit_continue_help),
                modifier = Modifier.focusRequester(firstFocus)) {
                fresh?.let { it.pendingLaunch = true; it.runActive = false; TunerManager.save(context, it) }
                modeState.value = Mode.MENU
                close()
                PocketSession.onExitRequested()
                activity.pocketExit()
            }
            ActionRow(stringResource(R.string.pl_tuner_keep_playing)) {
                modeState.value = Mode.MENU
                close()
            }
        }
    }

    @Composable
    fun stageTitle(id: String?): String = when (id) {
        "start" -> stringResource(R.string.pl_stage_start)
        "driver" -> stringResource(R.string.pl_stage_driver)
        "dx" -> stringResource(R.string.pl_stage_dx)
        "emu" -> stringResource(R.string.pl_stage_emu)
        "render" -> stringResource(R.string.pl_stage_render)
        "display" -> stringResource(R.string.pl_stage_display)
        else -> id ?: "–"
    }

    // ---------------- FPS ----------------

    val FPS_OPTIONS = listOf(0, 30, 40, 60, 90, 120)

    private fun currentFpsLimit(activity: XServerDisplayActivity): Int {
        val sc = activity.shortcut
        val c = activity.container
        val v = sc?.getExtra("nativeFpsLimit", "")?.takeIf { it.isNotEmpty() } ?: c?.getExtra("nativeFpsLimit", "") ?: ""
        return v.toIntOrNull() ?: 0
    }

    private fun applyFpsLimit(activity: XServerDisplayActivity, fps: Int) {
        activity.xServerView?.setFpsLimit(fps)
        val sc = activity.shortcut
        if (sc != null) {
            sc.putExtra("nativeFpsLimiterEnabled", null); sc.putExtra("nativeFpsLimit", fps.toString()); sc.saveData()
        } else activity.container?.let {
            it.putExtra("nativeFpsLimiterEnabled", null); it.putExtra("nativeFpsLimit", fps.toString()); it.saveData()
        }
    }

    @Composable
    fun precisionButtonOptions(): List<Pair<Int, String>> = listOf(
        0 to stringResource(R.string.pl_off),
        KeyEvent.KEYCODE_BUTTON_L1 to "L1", KeyEvent.KEYCODE_BUTTON_R1 to "R1",
        KeyEvent.KEYCODE_BUTTON_L2 to "L2", KeyEvent.KEYCODE_BUTTON_R2 to "R2",
        KeyEvent.KEYCODE_BUTTON_THUMBL to "L3", KeyEvent.KEYCODE_BUTTON_THUMBR to "R3",
        KeyEvent.KEYCODE_BUTTON_Y to "Y", KeyEvent.KEYCODE_BUTTON_X to "X"
    )
}
