package info.zkas.zminer

/**
 * App developer fee. Always on. There is no setting that turns it off.
 *
 * How it works, the same idea as XMRig's donate:
 * every 200 minutes of mining time, ZMINER mines 1 minute to [FEE_ADDRESS]
 * on the same ZKas pool, then switches back to the user's payout address.
 * 1 / 200 = 0.5%.
 *
 * The pool also takes its own 1% fee. That pool fee is separate from this
 * app fee.
 */
object FeeConfig {
    /**
     * Kept so a future edit can still name the unset value. The live fee
     * address is [FEE_ADDRESS].
     */
    const val FEE_ADDRESS_PLACEHOLDER = "FEE_ADDRESS_PLACEHOLDER"

    /**
     * Payout address that receives the 0.5% app fee.
     * Owner's `zkas:` address. The fee slice mines here only when
     * [isConfigured] is true.
     */
    const val FEE_ADDRESS =
        "zkas:p92lqwlnwc3ney0g29h04822frvcs2nx66c0kpmlqznfxyn8g22pn2x8pgxnxcnkpcnvdwqkj609497"

    const val FEE_PERCENT_LABEL = "0.5%"
    const val POOL_FEE_PERCENT_LABEL = "1%"

    fun isPlaceholder(): Boolean = FEE_ADDRESS == FEE_ADDRESS_PLACEHOLDER

    /**
     * Fail closed: the fee slice must never mine to an address that fails
     * the same checksum rules as a user payout address.
     */
    fun isConfigured(): Boolean =
        !isPlaceholder() && AddressValidator.isValidPayoutAddress(FEE_ADDRESS)
}
