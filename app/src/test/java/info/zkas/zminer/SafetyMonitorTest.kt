package info.zkas.zminer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyMonitorTest {
    @Test
    fun miningDoesNotPauseForHighCpuOrBatteryTemperature() {
        val readings = DeviceReadings(
            batteryPercent = 80,
            charging = true,
            batteryTempC = 55.0f,
            cpuTempC = 95.0f,
            cpuTempSource = "cpu-0-0-usr",
            onWifi = true,
        )
        val decision = SafetyMonitor.evaluate(
            readings = readings,
            minBatteryPercent = 20,
            mineOnlyWhileCharging = false,
            mineOnlyOnWifi = false,
        )
        assertTrue(decision.allowed)
        assertEquals("CPU 95.0 °C · Battery 55.0 °C", SafetyMonitor.formatTemps(readings))
    }

    @Test
    fun lowBatteryStillPausesWhenNotCharging() {
        val readings = DeviceReadings(
            batteryPercent = 10,
            charging = false,
            batteryTempC = 30.0f,
            cpuTempC = 70.0f,
            cpuTempSource = "cpu-0-0-usr",
            onWifi = true,
        )
        val decision = SafetyMonitor.evaluate(
            readings = readings,
            minBatteryPercent = 20,
            mineOnlyWhileCharging = false,
            mineOnlyOnWifi = false,
        )
        assertFalse(decision.allowed)
        assertTrue(decision.reason!!.contains("battery 10%"))
    }

    @Test
    fun defaultPhoneThreadsAreHalfTheCores() {
        assertEquals(1, PhoneThreads.defaultCount(1))
        assertEquals(1, PhoneThreads.defaultCount(2))
        assertEquals(4, PhoneThreads.defaultCount(8))
        assertEquals(8, PhoneThreads.clamp(99, 8))
        assertEquals(1, PhoneThreads.clamp(0, 8))
    }
}
