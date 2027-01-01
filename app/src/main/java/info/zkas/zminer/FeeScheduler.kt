package info.zkas.zminer

/**
 * Transparent 0.5% fee schedule.
 *
 * Mining time is counted only while XMRig is actually hashing. Pauses
 * (thermal, battery, Wi-Fi, user Stop) do not advance the cycle.
 *
 * Cycle length: 200 minutes.
 * Fee slice: the first 1 minute of every cycle.
 * User slice: the remaining 199 minutes.
 *
 * 1 minute / 200 minutes = 0.5% exactly.
 */
object FeeScheduler {
    const val CYCLE_MINUTES = 200
    const val FEE_SLICE_MINUTES = 1
    const val CYCLE_MS = CYCLE_MINUTES * 60_000L
    const val FEE_SLICE_MS = FEE_SLICE_MINUTES * 60_000L

    init {
        check(FEE_SLICE_MS * 200 == CYCLE_MS) { "Fee must be exactly 0.5% (1/200)" }
    }

    fun positionInCycleMs(miningElapsedMs: Long): Long {
        val elapsed = if (miningElapsedMs < 0) 0 else miningElapsedMs
        return elapsed % CYCLE_MS
    }

    fun isFeeSlice(miningElapsedMs: Long): Boolean {
        return positionInCycleMs(miningElapsedMs) < FEE_SLICE_MS
    }

    fun millisUntilSwitch(miningElapsedMs: Long): Long {
        val pos = positionInCycleMs(miningElapsedMs)
        return if (pos < FEE_SLICE_MS) {
            FEE_SLICE_MS - pos
        } else {
            CYCLE_MS - pos
        }
    }

    /** Share of mining time that belongs to the fee address. Always 0.005. */
    fun feeFraction(): Double = FEE_SLICE_MS.toDouble() / CYCLE_MS.toDouble()
}
