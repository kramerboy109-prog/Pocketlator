package com.winlator.cmod.pocketlator

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import java.io.File

/** Best-effort readings; every value may be unavailable (returns 0 / -1) on locked-down kernels. */
object DeviceSensors {
    private fun readLong(path: String): Long = try {
        File(path).readText().trim().split(" ").first().toLong()
    } catch (_: Exception) { -1L }

    @JvmStatic
    fun batteryIntent(context: Context): Intent? =
        context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    @JvmStatic
    fun batteryTempC(context: Context): Float {
        val t = batteryIntent(context)?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        return if (t > 0) t / 10f else 0f
    }

    @JvmStatic
    fun batteryPercent(context: Context): Int {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return -1
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    @JvmStatic
    fun isCharging(context: Context): Boolean {
        val status = batteryIntent(context)?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        return status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    }

    /** Battery discharge power in watts (0 if unknown or charging). */
    @JvmStatic
    fun powerW(context: Context): Float {
        if (isCharging(context)) return 0f
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return 0f
        val microAmps = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        if (microAmps == Int.MIN_VALUE || microAmps == 0) return 0f
        val mv = batteryIntent(context)?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        if (mv <= 0) return 0f
        var amps = Math.abs(microAmps) / 1_000_000f
        if (amps > 20f) amps /= 1000f // some kernels report mA
        return amps * mv / 1000f
    }

    /** Highest current CPU frequency in MHz, or -1. */
    @JvmStatic
    fun cpuMaxMHz(): Int {
        var max = -1L
        for (i in 0 until 8) {
            val f = readLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
            if (f > max) max = f
        }
        return if (max > 0) (max / 1000).toInt() else -1
    }

    /** CPU frequency of the big cluster (cpu3-7 on Snapdragon 8 Gen 2) and prime core. */
    @JvmStatic
    fun cpuClusters(): IntArray {
        fun mhz(i: Int) = readLong("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq").let { if (it > 0) (it / 1000).toInt() else -1 }
        return intArrayOf(mhz(0), mhz(3), mhz(7))
    }

    /** GPU clock in MHz from KGSL, or -1 if not readable. */
    @JvmStatic
    fun gpuMHz(): Int {
        val paths = listOf("/sys/class/kgsl/kgsl-3d0/gpuclk", "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq",
            "/sys/class/kgsl/kgsl-3d0/clock_mhz")
        for (p in paths) {
            val v = readLong(p)
            if (v > 0) return if (v > 10_000) (v / 1_000_000).toInt() else v.toInt()
        }
        return -1
    }

    /** Hottest readable thermal zone in °C, or 0. */
    @JvmStatic
    fun maxThermalC(): Float {
        var max = 0f
        val zones = File("/sys/class/thermal").listFiles() ?: return 0f
        for (z in zones) {
            if (!z.name.startsWith("thermal_zone")) continue
            val t = readLong(File(z, "temp").path)
            if (t <= 0) continue
            val c = if (t > 1000) t / 1000f else t.toFloat()
            if (c in 1f..130f && c > max) max = c
        }
        return max
    }
}
