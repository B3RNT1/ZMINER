package info.zkas.zminer

/**
 * Pure parsers for XMRig HTTP summary JSON and console output.
 * The Android UI uses these so a failed HTTP poll can still show hashrate
 * and accepted shares from the miner log.
 */
object XmrigStatsParser {
    data class Parsed(
        val hashrate: Double? = null,
        val acceptedShares: Long? = null,
    )

    private val totalArray = Regex(""""total"\s*:\s*\[([^\]]*)]""")
    private val highestValue = Regex(""""highest"\s*:\s*([0-9]+(?:\.[0-9]+)?)""")
    private val sharesGood = Regex(""""shares_good"\s*:\s*(\d+)""")
    private val connectionAccepted = Regex(""""connection"\s*:\s*\{[^}]*"accepted"\s*:\s*(\d+)""")
    private val speedLine = Regex(
        """speed\s+10s/60s/15m\s+(\S+)\s+(\S+)\s+(\S+)\s+([kKmM]?H/s)""",
    )
    private val acceptedLine = Regex("""accepted\s+\((\d+)/(\d+)\)""")
    private val ansi = Regex("""\u001B\[[0-9;]*[A-Za-z]""")

    fun parseSummary(json: String): Parsed {
        return Parsed(
            hashrate = parseHashrate(json),
            acceptedShares = parseAcceptedShares(json),
        )
    }

    fun parseLog(text: String): Parsed {
        val clean = stripAnsi(text)
        var hashrate: Double? = null
        var shares: Long? = null
        for (line in clean.lineSequence()) {
            parseSpeedLine(line)?.let { hashrate = it }
            acceptedLine.find(line)?.groupValues?.get(1)?.toLongOrNull()?.let { shares = it }
        }
        return Parsed(hashrate = hashrate, acceptedShares = shares)
    }

    fun lastLines(text: String, count: Int = 4): String {
        val lines = stripAnsi(text)
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return ""
        return lines.takeLast(count.coerceAtLeast(1)).joinToString("\n")
    }

    fun stripAnsi(text: String): String = ansi.replace(text, "")

    private fun parseHashrate(json: String): Double? {
        val array = totalArray.find(json)?.groupValues?.get(1)
        if (array != null) {
            val values = array.split(',').map { it.trim() }
            for (raw in values) {
                if (raw.isEmpty() || raw == "null") continue
                raw.toDoubleOrNull()?.let { return it }
            }
        }
        return highestValue.find(json)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    private fun parseAcceptedShares(json: String): Long? {
        sharesGood.find(json)?.groupValues?.get(1)?.toLongOrNull()?.let { return it }
        return connectionAccepted.find(json)?.groupValues?.get(1)?.toLongOrNull()
    }

    private fun parseSpeedLine(line: String): Double? {
        val match = speedLine.find(line) ?: return null
        val unit = match.groupValues[4]
        val scale = when (unit.lowercase()) {
            "kh/s" -> 1_000.0
            "mh/s" -> 1_000_000.0
            else -> 1.0
        }
        for (i in 1..3) {
            val raw = match.groupValues[i]
            if (raw.equals("n/a", ignoreCase = true)) continue
            raw.toDoubleOrNull()?.let { return it * scale }
        }
        return null
    }
}

class ShareCounter {
    private var carried = 0L
    private var current = 0L

    fun observe(processShares: Long) {
        val next = processShares.coerceAtLeast(0L)
        if (next < current) {
            carried += current
        }
        current = next
    }

    fun total(): Long = carried + current

    fun reset() {
        carried = 0L
        current = 0L
    }
}
