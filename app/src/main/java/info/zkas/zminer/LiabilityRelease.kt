package info.zkas.zminer

/**
 * Bump [VERSION] whenever the release-of-liability text changes so the app
 * asks the user to agree again.
 */
object LiabilityRelease {
    const val VERSION = 2

    fun isAccepted(storedVersion: Int): Boolean = storedVersion == VERSION
}
