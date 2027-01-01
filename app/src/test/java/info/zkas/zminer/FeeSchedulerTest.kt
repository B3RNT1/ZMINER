package info.zkas.zminer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeeSchedulerTest {
    @Test
    fun feeIsExactlyHalfAPercent() {
        assertEquals(200, FeeScheduler.CYCLE_MINUTES)
        assertEquals(1, FeeScheduler.FEE_SLICE_MINUTES)
        assertEquals(0.005, FeeScheduler.feeFraction(), 0.0)
        assertEquals(FeeScheduler.FEE_SLICE_MS * 200, FeeScheduler.CYCLE_MS)
    }

    @Test
    fun firstMinuteOfEachCycleIsTheFeeSlice() {
        assertTrue(FeeScheduler.isFeeSlice(0))
        assertTrue(FeeScheduler.isFeeSlice(FeeScheduler.FEE_SLICE_MS - 1))
        assertFalse(FeeScheduler.isFeeSlice(FeeScheduler.FEE_SLICE_MS))
        assertFalse(FeeScheduler.isFeeSlice(FeeScheduler.CYCLE_MS - 1))
        assertTrue(FeeScheduler.isFeeSlice(FeeScheduler.CYCLE_MS))
        assertTrue(FeeScheduler.isFeeSlice(FeeScheduler.CYCLE_MS + FeeScheduler.FEE_SLICE_MS - 1))
        assertFalse(FeeScheduler.isFeeSlice(FeeScheduler.CYCLE_MS + FeeScheduler.FEE_SLICE_MS))
    }

    @Test
    fun feeTimeOverOneCycleIsExactlyOneMinute() {
        var feeMs = 0L
        var t = 0L
        while (t < FeeScheduler.CYCLE_MS) {
            if (FeeScheduler.isFeeSlice(t)) feeMs++
            t++
        }
        assertEquals(FeeScheduler.FEE_SLICE_MS, feeMs)
        assertEquals(0.005, feeMs.toDouble() / FeeScheduler.CYCLE_MS.toDouble(), 0.0)
    }

    @Test
    fun switchCountdownHitsZeroAtSliceBoundaries() {
        assertEquals(FeeScheduler.FEE_SLICE_MS, FeeScheduler.millisUntilSwitch(0))
        assertEquals(1L, FeeScheduler.millisUntilSwitch(FeeScheduler.FEE_SLICE_MS - 1))
        assertEquals(FeeScheduler.CYCLE_MS - FeeScheduler.FEE_SLICE_MS, FeeScheduler.millisUntilSwitch(FeeScheduler.FEE_SLICE_MS))
        assertEquals(1L, FeeScheduler.millisUntilSwitch(FeeScheduler.CYCLE_MS - 1))
    }
}
