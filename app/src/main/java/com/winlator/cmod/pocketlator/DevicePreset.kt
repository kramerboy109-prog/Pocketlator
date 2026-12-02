package com.winlator.cmod.pocketlator

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.appcompat.app.AlertDialog
import com.winlator.cmod.R
import com.winlator.cmod.box64.Box64Preset
import com.winlator.cmod.container.Container
import com.winlator.cmod.container.ContainerManager
import com.winlator.cmod.pocketlator.tuner.ConfigString
import com.winlator.cmod.ui.theme.WinlatorThemeManager
import com.winlator.cmod.ui.theme.WinlatorThemeType
import java.util.Locale

/**
 * Device preset "Retroid Pocket 6" (Snapdragon 8 Gen 2 / Adreno 740, 1080p 120 Hz, active cooling).
 * Suggested once on first start; can be applied again in PocketLator settings.
 */
object DevicePreset {
    const val RP6 = "rp6"
    /** Snapdragon 8 Gen 2: cpu0-2 = Cortex-A510 (efficiency), cpu3-6 = A715/A710, cpu7 = X3 (prime). */
    const val RP6_BIG_CORES = "3,4,5,6,7"
    const val RP6_TURNIP = "turnip27.0.0"

    @JvmStatic
    fun isRetroidPocket6(): Boolean {
        val text = (Build.MANUFACTURER + " " + Build.BRAND + " " + Build.MODEL + " " + Build.DEVICE).lowercase(Locale.ROOT)
        val retroid = text.contains("retroid")
        val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL.uppercase(Locale.ROOT) else ""
        return retroid && (text.contains("6") || soc.contains("SM8550"))
    }

    @JvmStatic
    fun isSnapdragon8Gen2(): Boolean =
        Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.uppercase(Locale.ROOT).contains("SM8550")

    @JvmStatic
    fun maybeAsk(activity: Activity) {
        val prefs = PocketPrefs.prefs(activity)
        if (prefs.getBoolean(PocketPrefs.DEVICE_PRESET_ASKED, false)) return
        prefs.edit().putBoolean(PocketPrefs.DEVICE_PRESET_ASKED, true).apply()
        val detected = isRetroidPocket6() || isSnapdragon8Gen2()
        val message = activity.getString(if (detected) R.string.pl_preset_detected else R.string.pl_preset_not_detected) +
                "\n\n" + activity.getString(R.string.pl_preset_explain)
        AlertDialog.Builder(activity)
            .setTitle(R.string.pl_preset_title)
            .setMessage(message)
            .setPositiveButton(R.string.pl_preset_apply) { _, _ -> applyRp6(activity) }
            .setNegativeButton(R.string.pl_preset_skip, null)
            .show()
    }

    @JvmStatic
    fun applyRp6(context: Context) {
        val e = PocketPrefs.prefs(context).edit()
        e.putString(PocketPrefs.DEVICE_PRESET, RP6)
        e.putString(PocketPrefs.MENU_COMBO, "select_start")
        e.putInt(PocketPrefs.STICK_DEADZONE, 8)
        e.putBoolean(PocketPrefs.STICK_ACCEL, true)
        e.putInt(PocketPrefs.PRECISION_FACTOR, 35)
        if (PocketPrefs.globalInt(context, PocketPrefs.ACCENT_COLOR, 0) == 0) e.putInt(PocketPrefs.ACCENT_COLOR, 0xFF00E5A8.toInt())
        e.apply()
        try { WinlatorThemeManager.setTheme(context, WinlatorThemeType.AMOLED) } catch (_: Throwable) {}
        try {
            for (c in ContainerManager(context).containers) applyToContainer(c)
        } catch (_: Throwable) {}
    }

    @JvmStatic
    fun onContainerCreated(context: Context, container: Container?) {
        if (container == null) return
        if (PocketPrefs.prefs(context).getString(PocketPrefs.DEVICE_PRESET, "") != RP6) return
        try { applyToContainer(container) } catch (_: Throwable) {}
    }

    /** Container defaults for the RP6. Existing games keep their own (snapshotted) settings. */
    @JvmStatic
    fun applyToContainer(c: Container) {
        // Run Wine on the fast cores only; the A510 cores slow down emulated threads.
        c.setCPUList(RP6_BIG_CORES)
        c.setCPUListWoW64(RP6_BIG_CORES)
        // Turnip is the best Vulkan driver for Adreno 740 with DXVK/VKD3D.
        if (c.getGraphicsDriver() == "wrapper") {
            val cfg = c.getGraphicsDriverConfig()
            val version = ConfigString.get(cfg, "version")
            if (version.isEmpty() || version.equals("System", true)) {
                c.setGraphicsDriverConfig(ConfigString.put(cfg, "version", RP6_TURNIP, ';'))
            }
        }
        // Active cooling: the balanced Box64 preset is a better start than "compatibility".
        if (c.getBox64Preset() == Box64Preset.COMPATIBILITY) c.setBox64Preset(Box64Preset.INTERMEDIATE)
        c.saveData()
    }
}
