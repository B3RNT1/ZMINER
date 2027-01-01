package info.zkas.zminer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalPolicyTest {
    @Test
    fun cpuAtSixtyCDoesNotTripBatteryStyleLimit() {
        val latch = ThermalLatch()
        val decision = latch.evaluate(
            batteryTempC = 32.0f,
            cpuTempC = 60.6f,
            batteryLimitC = ThermalPolicy.DEFAULT_BATTERY_PAUSE_C,
            cpuLimitC = ThermalPolicy.DEFAULT_CPU_PAUSE_C,
        )
        assertTrue(decision.allowed)
    }

    @Test
    fun batteryPausesAtDefaultLimitAndResumesAfterHysteresis() {
        val latch = ThermalLatch()
        val hot = latch.evaluate(45.0f, 70.0f, 45f, 80f)
        assertFalse(hot.allowed)
        assertTrue(hot.reason!!.contains("battery"))

        val stillHot = latch.evaluate(43.0f, 70.0f, 45f, 80f)
        assertFalse(stillHot.allowed)

        val cooled = latch.evaluate(42.0f, 70.0f, 45f, 80f)
        assertTrue(cooled.allowed)
    }

    @Test
    fun cpuPausesAtDefaultLimitAndResumesAfterHysteresis() {
        val latch = ThermalLatch()
        val hot = latch.evaluate(33.0f, 80.0f, 45f, 80f)
        assertFalse(hot.allowed)
        assertTrue(hot.reason!!.contains("CPU"))

        val stillHot = latch.evaluate(33.0f, 78.0f, 45f, 80f)
        assertFalse(stillHot.allowed)

        val cooled = latch.evaluate(33.0f, 77.0f, 45f, 80f)
        assertTrue(cooled.allowed)
    }

    @Test
    fun missingCpuSensorDoesNotBlockMining() {
        val latch = ThermalLatch()
        val decision = latch.evaluate(34.0f, null, 45f, 80f)
        assertTrue(decision.allowed)
    }

    @Test
    fun defaultPhoneThreadsAreHalfTheCores() {
        assertEquals(1, PhoneThreads.defaultCount(1))
        assertEquals(1, PhoneThreads.defaultCount(2))
        assertEquals(4, PhoneThreads.defaultCount(8))
        assertEquals(8, PhoneThreads.clamp(99, 8))
        assertEquals(1, PhoneThreads.clamp(0, 8))
    }

    @Test
    fun safetyAllowsMiningWhenCpuIsWarmAndBatteryIsCool() {
        val latch = ThermalLatch()
        val readings = DeviceReadings(
            batteryPercent = 80,
            charging = true,
            batteryTempC = 31.5f,
            cpuTempC = 60.6f,
            onWifi = true,
        )
        val decision = SafetyMonitor.evaluate(
            readings = readings,
            batteryLimitC = 45f,
            cpuLimitC = 80f,
            minBatteryPercent = 20,
            mineOnlyWhileCharging = false,
            mineOnlyOnWifi = false,
            thermal = latch,
        )
        assertTrue(decision.allowed)
        assertEquals("CPU 60.6 °C · Battery 31.5 °C", SafetyMonitor.formatTemps(readings))
    }
}
