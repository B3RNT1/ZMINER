package info.zkas.zminer

import android.content.Context
import android.content.SharedPreferences

class MiningPrefs(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("zminer", Context.MODE_PRIVATE)

    var payoutAddress: String
        get() = prefs.getString(KEY_ADDRESS, "") ?: ""
        set(value) { prefs.edit().putString(KEY_ADDRESS, value.trim()).apply() }

    var rigName: String
        get() = prefs.getString(KEY_RIG, "") ?: ""
        set(value) { prefs.edit().putString(KEY_RIG, value.trim()).apply() }

    var threadCount: Int
        get() = prefs.getInt(KEY_THREADS, defaultThreads())
        set(value) { prefs.edit().putInt(KEY_THREADS, value.coerceAtLeast(1)).apply() }

    var tempLimitC: Float
        get() = prefs.getFloat(KEY_TEMP, 42f)
        set(value) { prefs.edit().putFloat(KEY_TEMP, value).apply() }

    var minBatteryPercent: Int
        get() = prefs.getInt(KEY_MIN_BATTERY, 20)
        set(value) { prefs.edit().putInt(KEY_MIN_BATTERY, value.coerceIn(0, 100)).apply() }

    var mineOnlyWhileCharging: Boolean
        get() = prefs.getBoolean(KEY_CHARGING_ONLY, false)
        set(value) { prefs.edit().putBoolean(KEY_CHARGING_ONLY, value).apply() }

    var mineOnlyOnWifi: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY, false)
        set(value) { prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply() }

    var feeAcknowledged: Boolean
        get() = prefs.getBoolean(KEY_FEE_ACK, false)
        set(value) { prefs.edit().putBoolean(KEY_FEE_ACK, value).apply() }

    var miningElapsedMs: Long
        get() = prefs.getLong(KEY_ELAPSED, 0L)
        set(value) { prefs.edit().putLong(KEY_ELAPSED, value.coerceAtLeast(0L)).apply() }

    fun defaultThreads(): Int {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return (cores / 2).coerceAtLeast(1)
    }

    companion object {
        private const val KEY_ADDRESS = "address"
        private const val KEY_RIG = "rig"
        private const val KEY_THREADS = "threads"
        private const val KEY_TEMP = "temp_limit"
        private const val KEY_MIN_BATTERY = "min_battery"
        private const val KEY_CHARGING_ONLY = "charging_only"
        private const val KEY_WIFI_ONLY = "wifi_only"
        private const val KEY_FEE_ACK = "fee_ack"
        private const val KEY_ELAPSED = "mining_elapsed_ms"
    }
}
