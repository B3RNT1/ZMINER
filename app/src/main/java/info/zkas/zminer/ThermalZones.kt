package info.zkas.zminer

import android.content.Context
import android.os.HardwarePropertiesManager
import java.io.File
import java.util.Locale

data class ThermalZone(
    val id: String,
    val type: String,
    val raw: String?,
    val celsius: Float?,
    val readable: Boolean,
    val usedForCpu: Boolean,
    val path: String,
)

data class CpuTempChoice(
    val celsius: Float?,
    val source: String,
    val zones: List<ThermalZone>,
    val hardwareProperties: String,
)

object ThermalZones {
    private val cpuCore = Regex(
        """^(cpu[-_]?[0-9].*|cpu[0-9].*|apc[0-9]*-cpu[0-9].*|mtktscpu.*|big|little|mid)$""",
    )
    private val cpuFallback = Regex(
        """^(cpuss.*|cluster[0-9]*.*|soc[-_]?thermal|cpu[-_]?thermal|cpu)$""",
    )
    private val excluded = listOf(
        "gpu", "g3d", "modem", "mss", "mdm", "pmic", "pmi", "battery", "bms", "batt",
        "xo-therm", "pa_therm", "pa-", "wlan", "wifi", "camera", "isp", "npu", "dsp",
        "aoss", "ddr", "ufs", "skin", "quiet", "charger", "usb", "video", "cwlan",
        "q6", "cmpss", "pop-mem",
    )

    fun read(context: Context): CpuTempChoice {
        val choice = chooseFromZones(listZones())
        val hardware = readHardwareProperties(context)
        if (choice.celsius != null) {
            return choice.copy(hardwareProperties = hardware)
        }
        val hpmTemps = hardwareCpuTemps(context)
        if (hpmTemps.isNotEmpty()) {
            val avg = hpmTemps.average().toFloat()
            return CpuTempChoice(avg, "HardwarePropertiesManager CPU", choice.zones, hardware)
        }
        return choice.copy(hardwareProperties = hardware)
    }

    fun chooseFromZones(zones: List<ThermalZone>): CpuTempChoice {
        val marked = markCpuZones(zones)
        val used = marked.filter { it.usedForCpu && it.celsius != null }
        if (used.isNotEmpty()) {
            val avg = used.map { it.celsius!! }.average().toFloat()
            val names = used.joinToString(", ") { it.type }
            val cores = used.all { isCpuCore(it.type) }
            val label = when {
                used.size == 1 && cores -> used.first().type
                used.size == 1 -> used.first().type
                cores -> "avg of ${used.size} CPU cores ($names)"
                else -> "avg of $names"
            }
            return CpuTempChoice(avg, label, marked, "")
        }
        return CpuTempChoice(null, "no readable CPU core zones", marked, "")
    }

    fun listZones(
        roots: List<File> = listOf(
            File("/sys/class/thermal"),
            File("/sys/devices/virtual/thermal"),
        ),
    ): List<ThermalZone> {
        val seen = linkedSetOf<String>()
        val zones = mutableListOf<ThermalZone>()
        for (root in roots) {
            val entries = root.listFiles() ?: continue
            for (entry in entries.sortedBy { it.name }) {
                if (!entry.name.startsWith("thermal_zone")) continue
                val canonical = try {
                    entry.canonicalPath
                } catch (_: Exception) {
                    entry.absolutePath
                }
                if (!seen.add(canonical)) continue
                zones += readZone(entry)
            }
        }
        return zones.sortedBy { zoneIndex(it.id) }
    }

    fun toCelsius(raw: Float): Float? {
        val celsius = when {
            kotlin.math.abs(raw) >= 1000f -> raw / 1000f
            kotlin.math.abs(raw) > 200f -> raw / 10f
            else -> raw
        }
        return celsius.takeIf { it in -20f..150f }
    }

    fun isCpuCore(type: String): Boolean {
        val name = type.trim().lowercase(Locale.US)
        if (name.isEmpty() || isExcluded(name)) return false
        return cpuCore.matches(name)
    }

    fun isCpuFallback(type: String): Boolean {
        val name = type.trim().lowercase(Locale.US)
        if (name.isEmpty() || isExcluded(name) || isCpuCore(name)) return false
        return cpuFallback.matches(name) ||
            name.contains("cpu") ||
            name.contains("soc") ||
            name.contains("tsens") ||
            name.contains("exynos")
    }

    fun isBatteryLike(type: String): Boolean {
        val name = type.trim().lowercase(Locale.US)
        return listOf("battery", "bms", "batt", "charger", "usb").any { name.contains(it) }
    }

    fun formatZoneLine(zone: ThermalZone): String {
        val value = when {
            !zone.readable -> "unreadable"
            zone.celsius != null -> String.format(Locale.US, "%.1f °C (raw %s)", zone.celsius, zone.raw)
            zone.raw != null -> "raw ${zone.raw}"
            else -> "no temp"
        }
        val mark = if (zone.usedForCpu) "  [CPU]" else ""
        return "${zone.id}  ${zone.type}  $value$mark"
    }

    fun formatReport(choice: CpuTempChoice): String {
        val cpu = choice.celsius?.let { String.format(Locale.US, "%.1f °C", it) } ?: "–"
        val lines = mutableListOf(
            "CPU temp used on the main screen: $cpu",
            "Source: ${choice.source}",
            "Linux thermal_zone temp is usually millidegrees Celsius (95000 = 95.0 °C). Values already in degrees stay as-is. Values between 200 and 1000 are treated as decidegrees.",
            "The main-screen CPU temp is the average of readable CPU core zones when any exist. If none exist, it uses readable cpu, soc, or tsens zones, then the hottest remaining readable zone. The sensor name is always shown.",
            "HardwarePropertiesManager: ${choice.hardwareProperties}",
            "",
            "Readable and unreadable thermal zones:",
        )
        if (choice.zones.isEmpty()) {
            lines += "No thermal_zone entries were visible to this app."
        } else {
            lines += choice.zones.map { formatZoneLine(it) }
        }
        return lines.joinToString("\n")
    }

    private fun readZone(dir: File): ThermalZone {
        val typeFile = File(dir, "type")
        val tempFile = File(dir, "temp")
        val type = readTrimmed(typeFile) ?: "unknown"
        val raw = readTrimmed(tempFile)
        val readable = raw != null
        val celsius = raw?.toFloatOrNull()?.let { toCelsius(it) }
        return ThermalZone(
            id = dir.name,
            type = type,
            raw = raw,
            celsius = celsius,
            readable = readable,
            usedForCpu = false,
            path = dir.absolutePath,
        )
    }

    fun markCpuZones(zones: List<ThermalZone>): List<ThermalZone> {
        val readable = zones.filter { it.readable && it.celsius != null }
        val cores = readable.filter { isCpuCore(it.type) }
        val usr = cores.filter { it.type.contains("usr", ignoreCase = true) }
        val chosen = when {
            usr.isNotEmpty() -> usr
            cores.isNotEmpty() -> cores
            else -> {
                val fallback = readable.filter { isCpuFallback(it.type) }
                if (fallback.isNotEmpty()) {
                    fallback
                } else {
                    val hottest = readable
                        .filter { !isBatteryLike(it.type) }
                        .maxByOrNull { it.celsius!! }
                    listOfNotNull(hottest)
                }
            }
        }.map { it.path }.toSet()
        return zones.map { zone -> zone.copy(usedForCpu = zone.path in chosen) }
    }

    private fun readTrimmed(file: File): String? {
        return try {
            if (!file.exists()) return null
            file.readText().trim().ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun isExcluded(type: String): Boolean = excluded.any { type.contains(it) }

    private fun zoneIndex(id: String): Int {
        return id.removePrefix("thermal_zone").toIntOrNull() ?: Int.MAX_VALUE
    }

    private fun readHardwareProperties(context: Context): String {
        return try {
            val manager = context.getSystemService(Context.HARDWARE_PROPERTIES_SERVICE) as? HardwarePropertiesManager
                ?: return "not available on this device"
            val cpu = manager.getDeviceTemperatures(
                HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,
                HardwarePropertiesManager.TEMPERATURE_CURRENT,
            )
            val gpu = manager.getDeviceTemperatures(
                HardwarePropertiesManager.DEVICE_TEMPERATURE_GPU,
                HardwarePropertiesManager.TEMPERATURE_CURRENT,
            )
            val battery = manager.getDeviceTemperatures(
                HardwarePropertiesManager.DEVICE_TEMPERATURE_BATTERY,
                HardwarePropertiesManager.TEMPERATURE_CURRENT,
            )
            val skin = manager.getDeviceTemperatures(
                HardwarePropertiesManager.DEVICE_TEMPERATURE_SKIN,
                HardwarePropertiesManager.TEMPERATURE_CURRENT,
            )
            "CPU ${formatFloats(cpu)}; GPU ${formatFloats(gpu)}; battery ${formatFloats(battery)}; skin ${formatFloats(skin)}"
        } catch (e: SecurityException) {
            "blocked (needs the privileged DEVICE_POWER permission): ${e.message ?: "SecurityException"}"
        } catch (e: Exception) {
            "unavailable: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun hardwareCpuTemps(context: Context): List<Float> {
        return try {
            val manager = context.getSystemService(Context.HARDWARE_PROPERTIES_SERVICE) as? HardwarePropertiesManager
                ?: return emptyList()
            manager.getDeviceTemperatures(
                HardwarePropertiesManager.DEVICE_TEMPERATURE_CPU,
                HardwarePropertiesManager.TEMPERATURE_CURRENT,
            ).filter { it.isFinite() && it in -20f..150f }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun formatFloats(values: FloatArray): String {
        if (values.isEmpty()) return "none"
        return values.joinToString(", ") { String.format(Locale.US, "%.1f °C", it) }
    }
}
