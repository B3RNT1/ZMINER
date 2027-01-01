package info.zkas.zminer

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MinerStats(
    val payoutCoin: String,
    val balanceLabel: String,
    val hashrate10m: Double,
    val shares24h: Long,
    val workers: Int,
    val confirmingLabel: String?,
)

object PoolStatsClient {
    fun fetchMiner(address: String): MinerStats? {
        val encoded = URLEncoder.encode(address, Charsets.UTF_8.name())
        val miner = getJson("${PoolConfig.STATS_BASE}/miner?address=$encoded") ?: return null
        if (miner.has("error")) return null
        val coin = miner.optString("payoutCoin", "")
        val hashrate = miner.optJSONObject("hashrate")?.optDouble("10m", 0.0) ?: 0.0
        val shares = miner.optLong("shares24h", 0L)
        val workers = miner.optJSONArray("workers")?.length() ?: 0
        val confirming = miner.optLong("confirmingXmr", 0L)

        val balanceLabel = if (coin == "zkas") {
            val mode3 = getJson("${PoolConfig.MODE3_BASE}/miner?address=$encoded")
            formatZkasBalance(miner, mode3)
        } else {
            val xmr = miner.optLong("balanceXmr", 0L) / 1e12
            "${trimCoin(xmr)} XMR"
        }
        val confirmingLabel = if (confirming > 0) {
            "+${trimCoin(confirming / 1e12)} XMR confirming"
        } else {
            null
        }
        return MinerStats(
            payoutCoin = if (coin == "zkas") "ZKAS" else "XMR",
            balanceLabel = balanceLabel,
            hashrate10m = hashrate,
            shares24h = shares,
            workers = workers,
            confirmingLabel = confirmingLabel,
        )
    }

    private fun formatZkasBalance(miner: JSONObject, mode3: JSONObject?): String {
        if (mode3 != null && !mode3.has("error")) {
            val owed = mode3.optLong("zkasOwed", 0L) / 1e8
            val soFar = mode3.optLong("zkasSoFar", 0L) / 1e8
            val total = owed + soFar
            if (total > 0.0) return "${trimCoin(total)} ZKAS"
        }
        val xmr = miner.optLong("balanceXmr", 0L) / 1e12
        return if (xmr > 0.0) "${trimCoin(xmr)} XMR becoming ZKAS" else "0 ZKAS"
    }

    private fun trimCoin(value: Double): String {
        return if (value >= 1.0) String.format("%.4f", value) else String.format("%.6f", value)
    }

    private fun getJson(url: String): JSONObject? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", PoolConfig.USER_AGENT)
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299 || body.isBlank()) null else JSONObject(body)
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}
