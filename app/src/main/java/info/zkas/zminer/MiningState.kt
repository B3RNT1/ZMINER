package info.zkas.zminer

data class MiningState(
    val running: Boolean = false,
    val paused: Boolean = false,
    val feeSlice: Boolean = false,
    val status: String = "Idle",
    val hashrate: Double = 0.0,
    val acceptedShares: Long = 0,
    val cpuTempC: Float? = null,
    val cpuTempSource: String = "",
    val batteryTempC: Float? = null,
    val poolBalance: String = "–",
    val poolHashrate: String = "–",
    val poolShares: String = "–",
    val minerLog: String = "",
)
