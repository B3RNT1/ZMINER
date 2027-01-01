package info.zkas.zminer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class ThermalZonesTest {
    @Test
    fun millidegreesAndDecidegreesConvertToCelsius() {
        assertEquals(95.0f, ThermalZones.toCelsius(95000f)!!, 0.01f)
        assertEquals(45.0f, ThermalZones.toCelsius(450f)!!, 0.01f)
        assertEquals(37.5f, ThermalZones.toCelsius(37.5f)!!, 0.01f)
        assertNull(ThermalZones.toCelsius(950000f))
    }

    @Test
    fun namedCpuCoresAreRecognizedAndHotNonCpuZonesAreNot() {
        assertTrue(ThermalZones.isCpuCore("cpu-0-0-usr"))
        assertTrue(ThermalZones.isCpuCore("cpu0-silver-usr"))
        assertTrue(ThermalZones.isCpuCore("apc1-cpu3-usr"))
        assertTrue(ThermalZones.isCpuCore("mtktscpu"))
        assertTrue(ThermalZones.isCpuCore("BIG"))
        assertFalse(ThermalZones.isCpuCore("gpuss-0-usr"))
        assertFalse(ThermalZones.isCpuCore("pmic-therm"))
        assertFalse(ThermalZones.isCpuCore("modem"))
        assertFalse(ThermalZones.isCpuCore("tsens_tz_sensor14"))
        assertFalse(ThermalZones.isCpuCore("xo-therm"))
        assertFalse(ThermalZones.isCpuCore("soc"))
        assertTrue(ThermalZones.isCpuFallback("cpuss-0-usr"))
        assertTrue(ThermalZones.isCpuFallback("tsens_tz_sensor0"))
        assertTrue(ThermalZones.isCpuFallback("soc"))
        assertFalse(ThermalZones.isCpuFallback("gpuss-0-usr"))
    }

    @Test
    fun samsungStyleZonesFallBackToLabeledSocOrTsens() {
        val root = createTempDirectory("thermal").toFile()
        try {
            writeZone(root, 0, "tsens_tz_sensor0", "61000")
            writeZone(root, 1, "tsens_tz_sensor1", "63000")
            writeZone(root, 2, "gpuss-0-usr", "95000")
            writeZone(root, 3, "battery", "38000")
            val choice = ThermalZones.chooseFromZones(ThermalZones.listZones(listOf(root)))
            assertEquals(62.0f, choice.celsius!!, 0.01f)
            assertTrue(choice.source.contains("tsens_tz_sensor0"))
            assertTrue(choice.source.contains("tsens_tz_sensor1"))
            assertFalse(choice.source.contains("gpuss"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun hottestReadableZoneIsUsedWhenNoCpuSocOrTsensNameExists() {
        val root = createTempDirectory("thermal").toFile()
        try {
            writeZone(root, 0, "quiet-therm", "41000")
            writeZone(root, 1, "pa-therm", "47000")
            writeZone(root, 2, "battery", "39000")
            val choice = ThermalZones.chooseFromZones(ThermalZones.listZones(listOf(root)))
            assertEquals(47.0f, choice.celsius!!, 0.01f)
            assertEquals("pa-therm", choice.source)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun cpuTempAveragesCoreZonesInsteadOfHottestZone() {
        val root = createTempDirectory("thermal").toFile()
        try {
            writeZone(root, 0, "cpu-0-0-usr", "70000")
            writeZone(root, 1, "cpu-0-1-usr", "80000")
            writeZone(root, 2, "gpuss-0-usr", "95000")
            writeZone(root, 3, "pmic-therm", "92000")
            writeZone(root, 4, "tsens_tz_sensor14", "99000")
            val zones = ThermalZones.markCpuZones(ThermalZones.listZones(listOf(root)))
            val cores = zones.filter { it.usedForCpu }
            assertEquals(2, cores.size)
            assertEquals(75.0f, cores.map { it.celsius!! }.average().toFloat(), 0.01f)
            assertEquals(95.0f, zones.first { it.type == "gpuss-0-usr" }.celsius!!, 0.01f)
            assertTrue(zones.any { it.type == "tsens_tz_sensor14" && !it.usedForCpu })
        } finally {
            root.deleteRecursively()
        }
    }

    private fun writeZone(root: File, index: Int, type: String, temp: String) {
        val dir = File(root, "thermal_zone$index").apply { mkdirs() }
        File(dir, "type").writeText(type)
        File(dir, "temp").writeText(temp)
    }
}
