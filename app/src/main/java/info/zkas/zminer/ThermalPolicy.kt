package info.zkas.zminer

/**
 * Phone CPU/SoC sensors commonly sit at 60–80°C while hashing. Battery
 * temperature is the pack safety signal and stays much cooler. Each sensor
 * has its own pause limit, and mining resumes only after cooling by
 * [HYSTERESIS_C] so the miner does not flap around the threshold.
 */
object ThermalPolicy {
    const val HYSTERESIS_C = 3f

    const val DEFAULT_BATTERY_PAUSE_C = 45f
    const val MIN_BATTERY_PAUSE_C = 40
    const val MAX_BATTERY_PAUSE_C = 50

    const val DEFAULT_CPU_PAUSE_C = 80f
    const val MIN_CPU_PAUSE_C = 70
    const val MAX_CPU_PAUSE_C = 90

    fun resumeAt(limitC: Float): Float = limitC - HYSTERESIS_C

    fun clampBatteryLimit(limitC: Float): Float =
        limitC.coerceIn(MIN_BATTERY_PAUSE_C.toFloat(), MAX_BATTERY_PAUSE_C.toFloat())

    fun clampCpuLimit(limitC: Float): Float =
        limitC.coerceIn(MIN_CPU_PAUSE_C.toFloat(), MAX_CPU_PAUSE_C.toFloat())
}

class ThermalLatch {
    var batteryPaused: Boolean = false
        private set
    var cpuPaused: Boolean = false
        private set

    fun reset() {
        batteryPaused = false
        cpuPaused = false
    }

    fun evaluate(
        batteryTempC: Float?,
        cpuTempC: Float?,
        batteryLimitC: Float,
        cpuLimitC: Float,
    ): ThermalDecision {
        val batteryLimit = ThermalPolicy.clampBatteryLimit(batteryLimitC)
        val cpuLimit = ThermalPolicy.clampCpuLimit(cpuLimitC)
        batteryPaused = nextPaused(batteryPaused, batteryTempC, batteryLimit)
        cpuPaused = nextPaused(cpuPaused, cpuTempC, cpuLimit)
        if (!batteryPaused && !cpuPaused) {
            return ThermalDecision(allowed = true, reason = null)
        }
        val parts = mutableListOf<String>()
        if (batteryPaused && batteryTempC != null) {
            parts += pauseText("battery", batteryTempC, batteryLimit)
        }
        if (cpuPaused && cpuTempC != null) {
            parts += pauseText("CPU", cpuTempC, cpuLimit)
        }
        return ThermalDecision(allowed = false, reason = "Paused: ${parts.joinToString("; ")}")
    }

    private fun nextPaused(currentlyPaused: Boolean, tempC: Float?, limitC: Float): Boolean {
        if (tempC == null) return false
        return if (currentlyPaused) {
            tempC > ThermalPolicy.resumeAt(limitC)
        } else {
            tempC >= limitC
        }
    }

    private fun pauseText(sensor: String, tempC: Float, limitC: Float): String {
        val resume = ThermalPolicy.resumeAt(limitC)
        return "$sensor ${"%.1f".format(tempC)}°C (limit ${limitC.toInt()}°C, resumes at ${resume.toInt()}°C)"
    }
}

data class ThermalDecision(
    val allowed: Boolean,
    val reason: String?,
)
