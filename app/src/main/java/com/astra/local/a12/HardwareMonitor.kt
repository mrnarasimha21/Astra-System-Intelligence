package com.astra.local.a12

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import kotlin.math.roundToInt

data class HardwareState(
    val percent: Int?, val powerSource: String?, val charging: String, val current: CurrentReading,
    val temp: Float?, val mv: Int?, val available: Long, val total: Long, val lowMemory: Boolean,
    val thermal: Int?, val headroom: Float?, val saver: Boolean, val airplane: Boolean?,
    val screenTimeout: Int?, val boot: Int?, val at: Long, val elapsed: Long
) {
    val currentMa get() = current.ma
    val hot get() = (temp ?: 0f) > 40f || (Build.VERSION.SDK_INT >= 29 && (thermal ?: 0) >= PowerManager.THERMAL_STATUS_MODERATE)
    val thermalName get() = listOf("None", "Light", "Moderate", "Severe", "Critical", "Emergency", "Shutdown")
        .getOrNull(thermal ?: -1) ?: "Unavailable"
    val plugLabel get() = powerSource ?: "Unknown"
}

fun currentIsConflicting(source: String?, status: String, value: Int?): Boolean =
    value != null && value > 0 && (source == "Unplugged" || status == "Discharging")

class HardwareMonitor(private val context: Context) {
    private val power = requireNotNull(context.getSystemService(PowerManager::class.java))
    private val am = requireNotNull(context.getSystemService(ActivityManager::class.java))
    private val battery = requireNotNull(context.getSystemService(BatteryManager::class.java))
    private val meter = CurrentMonitor()
    private var lastHeadroom = -20000L
    private var headroom: Float? = null

    @Synchronized fun read(): HardwareState {
        val now = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= 30 && now - lastHeadroom >= 12000L) {
            headroom = runCatching { power.getThermalHeadroom(10).takeIf { it.isFinite() && it >= 0f } }.getOrNull()
            lastHeadroom = now
        }
        val intent = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        fun extra(key: String) = intent?.getIntExtra(key, Int.MIN_VALUE)?.takeUnless { it == Int.MIN_VALUE }
        fun prop(which: Int) = runCatching { battery.getIntProperty(which) }.getOrNull()?.takeUnless { it == Int.MIN_VALUE }
        val scale = extra(BatteryManager.EXTRA_SCALE) ?: 100
        val level = extra(BatteryManager.EXTRA_LEVEL)?.takeIf { scale > 0 && it in 0..scale }
            ?.let { (it * 100f / scale).roundToInt() } ?: prop(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
        val plugged = when (extra(BatteryManager.EXTRA_PLUGGED)) {
            0 -> "Unplugged"
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> null
        }
        val status = when (extra(BatteryManager.EXTRA_STATUS)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            else -> "Unknown"
        }
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val resolver = context.contentResolver
        return HardwareState(
            level, plugged, status, meter.sample(now, plugged, status,
                prop(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW),
                prop(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE),
                prop(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)),
            extra(BatteryManager.EXTRA_TEMPERATURE)?.div(10f),
            extra(BatteryManager.EXTRA_VOLTAGE)?.takeIf { it > 0 }, mem.availMem, mem.totalMem, mem.lowMemory,
            if(Build.VERSION.SDK_INT>=29) runCatching { power.currentThermalStatus }.getOrNull() else null, headroom, power.isPowerSaveMode,
            runCatching { Settings.Global.getInt(resolver, Settings.Global.AIRPLANE_MODE_ON) != 0 }.getOrNull(),
            runCatching { Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT) }.getOrNull(),
            runCatching { Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT) }.getOrNull(),
            System.currentTimeMillis(), now
        )
    }
}
