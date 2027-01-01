package info.zkas.zminer

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

data class XmrigSnapshot(
    val hashrate: Double,
    val acceptedShares: Long,
    val running: Boolean,
)

class XmrigController(private val context: Context) {
    private var process: Process? = null
    private var apiPort: Int = 0
    private var apiToken: String = ""
    private val workDir: File = File(context.filesDir, "xmrig").apply { mkdirs() }

    val isRunning: Boolean
        get() = process?.isAlive == true

    fun start(user: String, threads: Int) {
        stop()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libxmrig.so")
        if (!binary.exists()) {
            throw IllegalStateException("XMRig binary is missing from this APK")
        }
        apiPort = 18080 + SecureRandom().nextInt(1000)
        apiToken = randomToken()
        val config = File(workDir, "config.json")
        config.writeText(buildConfig(user, threads))
        val log = File(workDir, "xmrig.log")
        val threadCount = threads.coerceAtLeast(1)
        process = ProcessBuilder(
            binary.absolutePath,
            "-c", config.absolutePath,
            "--donate-level=0",
            "--threads=$threadCount",
            "--no-color",
        )
            .directory(workDir)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            .start()
    }

    fun stop() {
        val proc = process ?: return
        proc.destroy()
        try {
            if (!proc.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                proc.destroyForcibly()
            }
        } catch (_: InterruptedException) {
            proc.destroyForcibly()
        }
        process = null
    }

    fun snapshot(): XmrigSnapshot {
        if (!isRunning) return XmrigSnapshot(0.0, 0, false)
        val json = getSummary() ?: return XmrigSnapshot(0.0, 0, true)
        val total = json.optJSONObject("hashrate")?.optJSONArray("total")
        val hashrate = when {
            total == null -> 0.0
            !total.isNull(0) -> total.optDouble(0, 0.0)
            !total.isNull(1) -> total.optDouble(1, 0.0)
            else -> 0.0
        }
        val shares = json.optJSONObject("results")?.optLong("shares_good", 0L) ?: 0L
        return XmrigSnapshot(hashrate, shares, true)
    }

    private fun buildConfig(user: String, threads: Int): String {
        val threadCount = threads.coerceAtLeast(1)
        val rxThreads = List(threadCount) { -1 }.joinToString(", ")
        return """
            {
              "autosave": false,
              "background": false,
              "colors": false,
              "title": false,
              "watch": false,
              "donate-level": 0,
              "donate-over-proxy": 0,
              "cpu": {
                "enabled": true,
                "huge-pages": false,
                "max-threads-hint": 100,
                "rx": [$rxThreads]
              },
              "randomx": { "mode": "auto", "1gb-pages": false },
              "opencl": { "enabled": false },
              "cuda": { "enabled": false },
              "http": {
                "enabled": true,
                "host": "127.0.0.1",
                "port": $apiPort,
                "access-token": "$apiToken",
                "restricted": true
              },
              "pools": [
                {
                  "algo": "${PoolConfig.ALGO}",
                  "url": "${PoolConfig.STRATUM_URL}",
                  "user": "$user",
                  "pass": "${PoolConfig.PASSWORD}",
                  "keepalive": true,
                  "tls": false
                }
              ]
            }
        """.trimIndent()
    }

    private fun getSummary(): JSONObject? {
        val conn = (URL("http://127.0.0.1:$apiPort/2/summary").openConnection() as HttpURLConnection).apply {
            connectTimeout = 1500
            readTimeout = 1500
            setRequestProperty("Authorization", "Bearer $apiToken")
        }
        return try {
            if (conn.responseCode != 200) return null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun randomToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
