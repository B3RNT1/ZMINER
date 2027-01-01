package info.zkas.zminer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiabilityReleaseTest {
    @Test
    fun onlyTheCurrentLiabilityVersionCountsAsAccepted() {
        assertFalse(LiabilityRelease.isAccepted(0))
        assertTrue(LiabilityRelease.isAccepted(LiabilityRelease.VERSION))
        assertFalse(LiabilityRelease.isAccepted(LiabilityRelease.VERSION - 1))
        assertFalse(LiabilityRelease.isAccepted(LiabilityRelease.VERSION + 1))
    }
}
