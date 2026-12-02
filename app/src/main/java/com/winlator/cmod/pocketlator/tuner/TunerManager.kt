package com.winlator.cmod.pocketlator.tuner

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.winlator.cmod.XServerDisplayActivity
import com.winlator.cmod.container.Shortcut
import com.winlator.cmod.contents.AdrenotoolsManager
import com.winlator.cmod.contents.ContentProfile
import com.winlator.cmod.contents.ContentsManager
import com.winlator.cmod.pocketlator.PocketPrefs
import com.winlator.cmod.pocketlator.PocketShortcuts
import com.winlator.cmod.pocketlator.ProfileStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Auto-tuner stage B: test-run assistant.
 *
 * Optimises step by step instead of trying every combination:
 *   start profile → graphics driver → DXVK/VKD3D version → Box64/FEX preset → Turnip render mode
 *   → resolution / FPS. The winner of each stage is kept for the next one.
 * During a session the game's shortcut file temporarily holds the candidate settings; the original
 * file is backed up in the session and restored on abort, discard or apply.
 */
object TunerManager {
    enum class Goal { MAX_FPS, STABLE_TARGET, QUALITY_MIN }
    enum class Rating { OK, MINOR, BROKEN, CRASH, SKIPPED }

    data class Candidate(val label: String, val changes: Map<String, String>)
    data class Stage(val id: String, val candidates: List<Candidate>)

    data class Run(
        val stage: String, val label: String, val changes: Map<String, String>,
        val avgFps: Float, val low1Fps: Float, val stdDevMs: Float, val maxTempC: Float,
        val powerW: Float, val dropPct: Float, val rating: Rating, val time: Long
    )

    class Session(
        val gameKey: String,
        val containerId: Int,
        val shortcutPath: String,
        val gameName: String,
        val goal: Goal,
        val target: Int,
        val seconds: Int,
        val backup: String,
        val stages: List<Stage>,
        val notes: List<String>,
        var base: MutableMap<String, String>,
        var stage: Int = 0,
        var candidate: Int = 0,
        var status: String = "running",
        var pendingLaunch: Boolean = false,
        var runActive: Boolean = false,
        val runs: MutableList<Run> = ArrayList(),
        val startedAt: Long = System.currentTimeMillis(),
        val appVersion: String = ""
    ) {
        val isRunning: Boolean get() = status == "running"
        val currentStage: Stage? get() = stages.getOrNull(stage)
        val currentCandidate: Candidate? get() = currentStage?.candidates?.getOrNull(candidate)
        val totalRuns: Int get() = stages.sumOf { it.candidates.size }
        val doneRuns: Int get() = runs.size
    }

    // --- Files ---
    fun rootDir(context: Context): File = File(context.filesDir, "pocketlator/tuner").apply { mkdirs() }
    fun gameDir(context: Context, gameKey: String): File = File(rootDir(context), gameKey).apply { mkdirs() }
    private fun sessionFile(context: Context, gameKey: String) = File(gameDir(context, gameKey), "session.json")
    private fun historyFile(context: Context, gameKey: String) = File(gameDir(context, gameKey), "history.json")

    fun load(context: Context, gameKey: String): Session? {
        val f = sessionFile(context, gameKey)
        if (!f.isFile) return null
        return try { fromJson(JSONObject(f.readText())) } catch (_: Exception) { null }
    }

    fun save(context: Context, s: Session) {
        sessionFile(context, s.gameKey).writeText(toJson(s).toString())
    }

    fun delete(context: Context, gameKey: String) { sessionFile(context, gameKey).delete() }

    fun all(context: Context): List<Session> =
        rootDir(context).listFiles()?.mapNotNull { dir -> load(context, dir.name) } ?: emptyList()

    fun activeFor(context: Context, shortcut: Shortcut?): Session? {
        if (shortcut == null) return null
        val s = load(context, PocketShortcuts.gameKey(shortcut)) ?: return null
        return if (s.isRunning && s.shortcutPath == shortcut.file.path) s else null
    }

    fun history(context: Context, gameKey: String): JSONArray = try {
        val f = historyFile(context, gameKey)
        if (f.isFile) JSONArray(f.readText()) else JSONArray()
    } catch (_: Exception) { JSONArray() }

    // --- Planning ---
    fun plan(context: Context, shortcut: Shortcut, goal: Goal, target: Int, analysis: ExeAnalyzer.Analysis,
             start: TunerRules.StartProfile?): List<Stage> {
        PocketShortcuts.ensureSnapshot(shortcut)
        val sc = PocketShortcuts.reload(shortcut)
        val stages = ArrayList<Stage>()
        stages.add(Stage("start", listOf(Candidate("Start", start?.changes ?: emptyMap()))))

        // 1) Graphics driver (Vulkan wrapper only)
        val driverConfig = sc.getExtra("graphicsDriverConfig", sc.container.getGraphicsDriverConfig())
        if (sc.getExtra("graphicsDriver", sc.container.getGraphicsDriver()) == "wrapper") {
            val current = ConfigString.get(driverConfig, "version").ifEmpty { "System" }
            val ids = LinkedHashSet<String>()
            ids.add("System")
            try { ids.addAll(AdrenotoolsManager(context).enumerateRendererDrivers()) } catch (_: Exception) {}
            ids.remove(current)
            val list = ids.take(3).map { id ->
                Candidate("Driver: $id", mapOf("graphicsDriverConfig" to ConfigString.put(driverConfig, "version", id, ';')))
            }
            if (list.isNotEmpty()) stages.add(Stage("driver", list))
        }

        // 2) DXVK or VKD3D version
        val dxConfig = sc.getExtra("dxwrapperConfig", sc.container.getDXWrapperConfig())
        if (sc.getExtra("dxwrapper", sc.container.getDXWrapper()).contains("dxvk") && analysis.dx != "opengl" && analysis.dx != "vulkan") {
            val d3d12 = analysis.dx == "d3d12"
            val key = if (d3d12) "vkd3dVersion" else "version"
            val current = ConfigString.get(dxConfig, key)
            val versions = LinkedHashSet<String>()
            if (d3d12) versions.addAll(listOf("2.14.1", "2.8")) else versions.addAll(listOf("2.3.1", "1.10.3"))
            try {
                val cm = ContentsManager(context)
                cm.syncContents()
                val type = if (d3d12) ContentProfile.ContentType.CONTENT_TYPE_VKD3D else ContentProfile.ContentType.CONTENT_TYPE_DXVK
                for (p in cm.getInstalledProfiles(type)) versions.add(p.verName + "-" + p.verCode)
            } catch (_: Exception) {}
            versions.remove(current)
            val list = versions.take(3).map { v ->
                Candidate((if (d3d12) "VKD3D " else "DXVK ") + v, mapOf("dxwrapperConfig" to ConfigString.put(dxConfig, key, v, ',')))
            }
            if (list.isNotEmpty()) stages.add(Stage("dx", list))
        }

        // 3) Emulator preset
        if (TunerRules.containerArch(sc) == "arm64ec") {
            val current = sc.getExtra("fexcorePreset", sc.container.getFEXCorePreset())
            val list = listOf("COMPATIBILITY", "INTERMEDIATE", "PERFORMANCE", "EXTREME").filter { it != current }
                .map { Candidate("FEX: $it", mapOf("fexcorePreset" to it)) }
            stages.add(Stage("emu", list))
        } else {
            val current = sc.getExtra("box64Preset", sc.container.getBox64Preset())
            val list = listOf("COMPATIBILITY", "INTERMEDIATE", "PERFORMANCE").filter { it != current }
                .map { Candidate("Box64: $it", mapOf("box64Preset" to it)) }
            stages.add(Stage("emu", list))
        }

        // 4) Turnip render mode (Adreno 740: GMEM is often faster than the forced sysmem)
        if (sc.getExtra("graphicsDriver", sc.container.getGraphicsDriver()) == "wrapper") {
            stages.add(Stage("render", listOf(Candidate("Turnip: gmem", mapOf(PocketPrefs.G_TWEAK_PREFIX + "tu_render" to "gmem")))))
        }

        // 5) Resolution
        val resolutions = when (goal) {
            Goal.MAX_FPS -> listOf("1280x720", "960x540")
            Goal.STABLE_TARGET -> listOf("1920x1080", "1600x900", "1280x720", "960x540")
            Goal.QUALITY_MIN -> listOf("1920x1080", "1600x900", "1280x720")
        }
        val startRes = start?.changes?.get("screenSize") ?: sc.getExtra("screenSize", sc.container.getScreenSize())
        val resList = resolutions.filter { it != startRes }.map { Candidate(it, mapOf("screenSize" to it)) }
        if (resList.isNotEmpty()) stages.add(Stage("display", resList))
        return stages.filter { it.candidates.isNotEmpty() }
    }

    fun start(context: Context, shortcut: Shortcut, goal: Goal, target: Int, seconds: Int,
              analysis: ExeAnalyzer.Analysis, startProfile: TunerRules.StartProfile?, appVersion: String): Session {
        PocketShortcuts.ensureSnapshot(shortcut)
        val backup = PocketShortcuts.readFile(shortcut.file)
        val stages = plan(context, shortcut, goal, target, analysis, startProfile)
        val s = Session(
            gameKey = PocketShortcuts.gameKey(shortcut), containerId = shortcut.container.id,
            shortcutPath = shortcut.file.path, gameName = shortcut.name, goal = goal, target = target,
            seconds = seconds, backup = backup, stages = stages, notes = startProfile?.notes ?: emptyList(),
            base = LinkedHashMap(), appVersion = appVersion
        )
        save(context, s)
        return s
    }

    /** Writes the current candidate into the game and returns the shortcut to launch. */
    fun prepareRun(context: Context, s: Session): Shortcut? {
        val shortcut = PocketShortcuts.load(context, s.containerId, s.shortcutPath) ?: return null
        PocketShortcuts.writeFile(shortcut.file, s.backup)
        val fresh = PocketShortcuts.reload(shortcut)
        val values = LinkedHashMap<String, String>()
        values.putAll(s.base)
        s.currentCandidate?.changes?.let { values.putAll(it) }
        values["hudMode"] = "2" // the HUD feeds the frame meter
        if (s.goal == Goal.STABLE_TARGET) values["nativeFpsLimit"] = s.target.toString()
        for ((k, v) in values) fresh.putExtra(k, v.ifEmpty { null })
        if (s.goal == Goal.STABLE_TARGET) fresh.putExtra("nativeFpsLimiterEnabled", null)
        fresh.saveData()
        s.runActive = true
        s.pendingLaunch = false
        save(context, s)
        return fresh
    }

    fun launch(activity: Activity, shortcut: Shortcut) {
        val intent = Intent(activity, XServerDisplayActivity::class.java)
        intent.putExtra("container_id", shortcut.container.id)
        intent.putExtra("shortcut_path", shortcut.file.path)
        intent.putExtra("shortcut_name", shortcut.name)
        intent.putExtra("disableXinput", shortcut.getExtra("disableXinput", "0"))
        intent.putExtra("native_rendering", shortcut.getRendererNative())
        activity.startActivity(intent)
    }

    fun record(context: Context, s: Session, avg: Float, low1: Float, std: Float, temp: Float, power: Float,
               drop: Float, rating: Rating) {
        val stage = s.currentStage ?: return
        val cand = s.currentCandidate ?: return
        val changes = LinkedHashMap(s.base).apply { putAll(cand.changes) }
        s.runs.add(Run(stage.id, cand.label, changes, avg, low1, std, temp, power, drop, rating, System.currentTimeMillis()))
        s.runActive = false
        advance(s)
        save(context, s)
    }

    /** Replays the current candidate (e.g. measurement was started too early). */
    fun repeatCurrent(context: Context, s: Session) {
        s.runActive = false
        save(context, s)
    }

    private fun advance(s: Session) {
        s.candidate++
        val stage = s.currentStage ?: return
        if (s.candidate < stage.candidates.size) return
        finishStage(s, stage)
        s.stage++
        s.candidate = 0
        // Skip the render stage when the winning driver is the system (Qualcomm) driver.
        while (true) {
            val next = s.currentStage ?: break
            val skip = next.id == "render" && ConfigString.get(s.base["graphicsDriverConfig"] ?: "", "version") == "System"
            if (!skip) break
            s.stage++
        }
        if (s.stage >= s.stages.size) s.status = "done"
    }

    private fun finishStage(s: Session, stage: Stage) {
        val stageRuns = s.runs.filter { it.stage == stage.id }
        // The previous winner (current base) competes as baseline.
        val baseline = s.runs.lastOrNull { it.changes == s.base && it.stage != stage.id }
            ?: s.runs.firstOrNull { it.stage == "start" }
        val pool = ArrayList<Run>()
        baseline?.let { pool.add(it) }
        pool.addAll(stageRuns)
        val winner = pickWinner(s, stage.id, pool) ?: return
        s.base = LinkedHashMap(winner.changes)
    }

    fun score(s: Session, r: Run): Float? {
        if (r.rating == Rating.BROKEN || r.rating == Rating.CRASH || r.rating == Rating.SKIPPED) return null
        val t = s.target.coerceAtLeast(1).toFloat()
        var v = when (s.goal) {
            Goal.MAX_FPS, Goal.QUALITY_MIN -> 0.6f * r.avgFps + 0.4f * r.low1Fps - 0.5f * r.stdDevMs
            Goal.STABLE_TARGET -> 100f * minOf(1f, r.avgFps / t) + 100f * minOf(1f, r.low1Fps / (0.9f * t)) -
                    3f * r.powerW - r.stdDevMs
        }
        if (r.rating == Rating.MINOR) v *= 0.85f
        return v
    }

    private fun pixels(r: Run): Int {
        val size = r.changes["screenSize"] ?: return 0
        val p = size.split("x")
        return (p.getOrNull(0)?.toIntOrNull() ?: 0) * (p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    fun pickWinner(s: Session, stageId: String, pool: List<Run>): Run? {
        val valid = pool.filter { score(s, it) != null }
        if (valid.isEmpty()) return null
        if (stageId != "display") return valid.maxByOrNull { score(s, it)!! }
        val t = s.target.toFloat()
        return when (s.goal) {
            Goal.MAX_FPS -> {
                // Prefer the higher resolution unless a lower one is at least 8 % faster.
                val sorted = valid.sortedByDescending { pixels(it) }
                var best = sorted.first()
                for (r in sorted.drop(1)) if (score(s, r)!! > score(s, best)!! * 1.08f) best = r
                best
            }
            Goal.STABLE_TARGET -> {
                val ok = valid.filter { it.avgFps >= 0.97f * t && it.low1Fps >= 0.85f * t }
                if (ok.isEmpty()) valid.maxByOrNull { it.avgFps }
                else if (ok.any { it.powerW > 0f }) ok.minWithOrNull(compareBy<Run> { if (it.powerW > 0f) it.powerW else Float.MAX_VALUE }.thenByDescending { pixels(it) })
                else ok.maxByOrNull { pixels(it) }
            }
            Goal.QUALITY_MIN -> {
                val ok = valid.filter { it.avgFps >= t && it.low1Fps >= 0.8f * t }
                if (ok.isEmpty()) valid.maxByOrNull { it.avgFps } else ok.maxByOrNull { pixels(it) }
            }
        }
    }

    /** Best run overall = the final base. */
    fun recommendation(s: Session): Run? = s.runs.lastOrNull { it.changes == s.base && score(s, it) != null }
        ?: pickWinner(s, "all", s.runs)

    fun restoreOriginal(context: Context, s: Session) {
        val shortcut = PocketShortcuts.load(context, s.containerId, s.shortcutPath) ?: return
        PocketShortcuts.writeFile(shortcut.file, s.backup)
    }

    /** Restores the original file, then applies the recommended settings and stores them as a profile. */
    fun apply(context: Context, s: Session): Boolean {
        restoreOriginal(context, s)
        val shortcut = PocketShortcuts.load(context, s.containerId, s.shortcutPath) ?: return false
        val values = recommendation(s)?.changes ?: s.base
        for ((k, v) in values) shortcut.putExtra(k, v.ifEmpty { null })
        if (s.goal == Goal.STABLE_TARGET) {
            shortcut.putExtra("nativeFpsLimit", s.target.toString())
            shortcut.putExtra("nativeFpsLimiterEnabled", null)
        }
        shortcut.saveData()
        val name = "Auto-Tuner " + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        ProfileStore.save(context, PocketShortcuts.reload(shortcut), name, PocketShortcuts.profileOf(PocketShortcuts.reload(shortcut)))
        finish(context, s, "applied")
        return true
    }

    fun discard(context: Context, s: Session) {
        restoreOriginal(context, s)
        finish(context, s, if (s.status == "done") "discarded" else "aborted")
    }

    private fun finish(context: Context, s: Session, outcome: String) {
        val history = history(context, s.gameKey)
        val rec = recommendation(s)
        history.put(JSONObject().apply {
            put("date", System.currentTimeMillis())
            put("goal", s.goal.name)
            put("target", s.target)
            put("outcome", outcome)
            put("appVersion", s.appVersion)
            put("runs", runsToJson(s.runs))
            rec?.let { put("best", runToJson(it)) }
        })
        historyFile(context, s.gameKey).writeText(history.toString())
        delete(context, s.gameKey)
    }

    // --- JSON ---
    private fun mapToJson(m: Map<String, String>) = JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }
    private fun jsonToMap(o: JSONObject?): MutableMap<String, String> {
        val m = LinkedHashMap<String, String>()
        o?.keys()?.forEach { k -> m[k] = o.getString(k) }
        return m
    }

    fun runToJson(r: Run) = JSONObject().apply {
        put("stage", r.stage); put("label", r.label); put("changes", mapToJson(r.changes))
        put("avg", r.avgFps.toDouble()); put("low1", r.low1Fps.toDouble()); put("std", r.stdDevMs.toDouble())
        put("temp", r.maxTempC.toDouble()); put("power", r.powerW.toDouble()); put("drop", r.dropPct.toDouble())
        put("rating", r.rating.name); put("time", r.time)
    }

    fun runFromJson(o: JSONObject) = Run(
        o.optString("stage"), o.optString("label"), jsonToMap(o.optJSONObject("changes")),
        o.optDouble("avg").toFloat(), o.optDouble("low1").toFloat(), o.optDouble("std").toFloat(),
        o.optDouble("temp").toFloat(), o.optDouble("power").toFloat(), o.optDouble("drop").toFloat(),
        runCatching { Rating.valueOf(o.optString("rating")) }.getOrDefault(Rating.SKIPPED), o.optLong("time")
    )

    private fun runsToJson(runs: List<Run>) = JSONArray().apply { runs.forEach { put(runToJson(it)) } }

    private fun toJson(s: Session) = JSONObject().apply {
        put("gameKey", s.gameKey); put("containerId", s.containerId); put("shortcutPath", s.shortcutPath)
        put("gameName", s.gameName); put("goal", s.goal.name); put("target", s.target); put("seconds", s.seconds)
        put("backup", s.backup); put("base", mapToJson(s.base)); put("stage", s.stage); put("candidate", s.candidate)
        put("status", s.status); put("pendingLaunch", s.pendingLaunch); put("runActive", s.runActive)
        put("startedAt", s.startedAt); put("appVersion", s.appVersion)
        put("notes", JSONArray().apply { s.notes.forEach { put(it) } })
        put("stages", JSONArray().apply {
            s.stages.forEach { st ->
                put(JSONObject().apply {
                    put("id", st.id)
                    put("candidates", JSONArray().apply {
                        st.candidates.forEach { c -> put(JSONObject().apply { put("label", c.label); put("changes", mapToJson(c.changes)) }) }
                    })
                })
            }
        })
        put("runs", runsToJson(s.runs))
    }

    private fun fromJson(o: JSONObject): Session {
        val stages = ArrayList<Stage>()
        val arr = o.optJSONArray("stages") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val st = arr.getJSONObject(i)
            val cands = ArrayList<Candidate>()
            val ca = st.optJSONArray("candidates") ?: JSONArray()
            for (j in 0 until ca.length()) {
                val c = ca.getJSONObject(j)
                cands.add(Candidate(c.optString("label"), jsonToMap(c.optJSONObject("changes"))))
            }
            stages.add(Stage(st.optString("id"), cands))
        }
        val notes = ArrayList<String>()
        o.optJSONArray("notes")?.let { n -> for (i in 0 until n.length()) notes.add(n.getString(i)) }
        val runs = ArrayList<Run>()
        o.optJSONArray("runs")?.let { r -> for (i in 0 until r.length()) runs.add(runFromJson(r.getJSONObject(i))) }
        return Session(
            o.getString("gameKey"), o.getInt("containerId"), o.getString("shortcutPath"), o.optString("gameName"),
            runCatching { Goal.valueOf(o.optString("goal")) }.getOrDefault(Goal.MAX_FPS),
            o.optInt("target", 60), o.optInt("seconds", 60), o.optString("backup"), stages, notes,
            jsonToMap(o.optJSONObject("base")), o.optInt("stage"), o.optInt("candidate"),
            o.optString("status", "running"), o.optBoolean("pendingLaunch"), o.optBoolean("runActive"), runs,
            o.optLong("startedAt"), o.optString("appVersion")
        )
    }
}
