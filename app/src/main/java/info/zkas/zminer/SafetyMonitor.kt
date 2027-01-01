package info.zkas.zminer

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import java.io.File

data class DeviceReadings(
    val batteryPercent: Int,
    val charging: Boolean,
    val batteryTempC: Float?,
    val cpuTempC: Float?,
    val onWifi: Boolean,
)

data class SafetyDecision(
    val allowed: Boolean,
    val reason: String?,
)

object SafetyMonitor {
    fun read(context: Context): DeviceReadings {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) (level * 100) / scale else 0
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val batteryTemp = if (tenths != null && tenths != Int.MIN_VALUE) tenths / 10f else null
        return DeviceReadings(
            batteryPercent = percent,
            charging = charging,
            batteryTempC = batteryTemp,
            cpuTempC = readCpuTempC(),
            onWifi = isOnWifi(context),
        )
    }

    fun decide(prefs: MiningPrefs, readings: DeviceReadings, thermal: ThermalLatch): SafetyDecision {
        return evaluate(
            readings = readings,
            batteryLimitC = prefs.batteryTempLimitC,
            cpuLimitC = prefs.cpuTempLimitC,
            minBatteryPercent = prefs.minBatteryPercent,
            mineOnlyWhileCharging = prefs.mineOnlyWhileCharging,
            mineOnlyOnWifi = prefs.mineOnlyOnWifi,
            thermal = thermal,
        )
    }

    fun evaluate(
        readings: DeviceReadings,
        batteryLimitC: Float,
        cpuLimitC: Float,
        minBatteryPercent: Int,
        mineOnlyWhileCharging: Boolean,
        mineOnlyOnWifi: Boolean,
        thermal: ThermalLatch,
    ): SafetyDecision {
        val thermalDecision = thermal.evaluate(
            batteryTempC = readings.batteryTempC,
            cpuTempC = readings.cpuTempC,
            batteryLimitC = batteryLimitC,
            cpuLimitC = cpuLimitC,
        )
        if (!thermalDecision.allowed) {
            return SafetyDecision(false, thermalDecision.reason)
        }
        if (mineOnlyWhileCharging && !readings.charging) {
            return SafetyDecision(false, "Paused: mine only while charging")
        }
        if (!readings.charging && readings.batteryPercent < minBatteryPercent) {
            return SafetyDecision(false, "Paused: battery ${readings.batteryPercent}% (minimum ${minBatteryPercent}%)")
        }
        if (mineOnlyOnWifi && !readings.onWifi) {
            return SafetyDecision(false, "Paused: waiting for Wi-Fi")
        }
        return SafetyDecision(true, null)
    }

    fun formatTemps(readings: DeviceReadings): String {
        val cpu = readings.cpuTempC?.let { "CPU ${"%.1f".format(java.util.Locale.US, it)} °C" }
        val battery = readings.batteryTempC?.let { "Battery ${"%.1f".format(java.util.Locale.US, it)} °C" }
        return listOfNotNull(cpu, battery).joinToString(" · ").ifBlank { "–" }
    }

    private fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun readCpuTempC(): Float? {
        val roots = listOf(
            File("/sys/class/thermal"),
            File("/sys/devices/virtual/thermal"),
        )
        var best: Float? = null
        for (root in roots) {
            val zones = root.listFiles() ?: continue
            for (zone in zones) {
                val type = File(zone, "type").takeIf { it.canRead() }?.readText()?.trim()?.lowercase()
                    ?: continue
                if (type.contains("battery") || type.contains("bms")) continue
                val looksLikeCpu = type.contains("cpu") || type.contains("soc") ||
                    type.contains("tsens") || type.contains("cluster") || type == "xo-therm"
                if (!looksLikeCpu) continue
                val raw = File(zone, "temp").takeIf { it.canRead() }?.readText()?.trim()?.toFloatOrNull()
                    ?: continue
                val celsius = if (raw > 200f) raw / 1000f else raw
                if (celsius in 1f..120f) {
                    best = maxOf(best ?: celsius, celsius)
                }
            }
        }
        return best
    }
}
