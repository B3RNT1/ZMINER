package info.zkas.zminer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XmrigStatsParserTest {
    @Test
    fun summaryUsesFirstAvailableHashrateWindow() {
        val json = """
            {
              "hashrate": { "total": [null, 42.5, 40.0], "highest": 50.0 },
              "results": { "shares_good": 3, "shares_total": 3 },
              "connection": { "accepted": 3 }
            }
        """.trimIndent()
        val parsed = XmrigStatsParser.parseSummary(json)
        assertEquals(42.5, parsed.hashrate!!, 0.0)
        assertEquals(3L, parsed.acceptedShares)
    }

    @Test
    fun summaryFallsBackToHighestAndConnectionAccepted() {
        val json = """
            {
              "hashrate": { "total": [null, null, null], "highest": 18.25 },
              "connection": { "pool": "xmr.zkas.info:3333", "accepted": 7 }
            }
        """.trimIndent()
        val parsed = XmrigStatsParser.parseSummary(json)
        assertEquals(18.25, parsed.hashrate!!, 0.0)
        assertEquals(7L, parsed.acceptedShares)
    }

    @Test
    fun logParserReadsSpeedAndAcceptedShares() {
        val log = """
            * ABOUT        XMRig/6.27.0
            |  miner    speed 10s/60s/15m n/a n/a n/a H/s max n/a H/s
            |  miner    speed 10s/60s/15m 31.4 30.0 n/a H/s max 33.1 H/s
            |  cpu      accepted (2/0) diff 1000 (40 ms)
            |  cpu      accepted (3/0) diff 1000 (38 ms)
        """.trimIndent()
        val parsed = XmrigStatsParser.parseLog(log)
        assertEquals(31.4, parsed.hashrate!!, 0.0)
        assertEquals(3L, parsed.acceptedShares)
    }

    @Test
    fun logParserConvertsKilohashes() {
        val parsed = XmrigStatsParser.parseLog(
            "miner speed 10s/60s/15m 1.5 1.4 1.3 kH/s max 1.6 kH/s",
        )
        assertEquals(1500.0, parsed.hashrate!!, 0.0)
    }

    @Test
    fun lastLinesKeepsRecentMinerOutput() {
        val text = "one\n\ntwo\nthree\nfour\nfive\n"
        assertEquals("two\nthree\nfour\nfive", XmrigStatsParser.lastLines(text, 4))
        assertTrue(XmrigStatsParser.lastLines("\u001B[1;32mREADY\u001B[0m").contains("READY"))
    }

    @Test
    fun shareCounterKeepsTotalAcrossMinerRestarts() {
        val counter = ShareCounter()
        counter.observe(4)
        counter.observe(5)
        counter.observe(0)
        counter.observe(2)
        assertEquals(7L, counter.total())
        counter.reset()
        assertEquals(0L, counter.total())
    }

    @Test
    fun emptySummaryDoesNotInventStats() {
        val parsed = XmrigStatsParser.parseSummary("{}")
        assertNull(parsed.hashrate)
        assertNull(parsed.acceptedShares)
    }
}
