package info.zkas.zminer

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom

data class XmrigSnapshot(
    val hashrate: Double,
    val acceptedShares: Long,
    val running: Boolean,
    val lastOutput: String,
)

class XmrigController(private val context: Context) {
    private var process: Process? = null
    private var apiPort: Int = 0
    private var apiToken: String = ""
    private val workDir: File = File(context.filesDir, "xmrig").apply { mkdirs() }
    private val logFile: File = File(workDir, "xmrig.log")
    private val shares = ShareCounter()
    private var lastHashrate = 0.0
    private var lastOutput = ""

    val isRunning: Boolean
        get() = process?.isAlive == true

    fun start(user: String, threads: Int) {
        stopProcess()
        val binary = File(context.applicationInfo.nativeLibraryDir, "libxmrig.so")
        if (!binary.exists()) {
            throw IllegalStateException("XMRig binary is missing from this APK")
        }
        apiPort = 18080 + SecureRandom().nextInt(1000)
        apiToken = randomToken()
        val config = File(workDir, "config.json")
        config.writeText(buildConfig(user, threads))
        logFile.writeText("")
        lastHashrate = 0.0
        lastOutput = "Starting XMRig…"
        val threadCount = threads.coerceAtLeast(1)
        process = ProcessBuilder(
            binary.absolutePath,
            "-c", config.absolutePath,
            "--donate-level=0",
            "--threads=$threadCount",
            "--no-color",
            "--print-time=5",
            "--http-enabled",
            "--http-host=127.0.0.1",
            "--http-port=$apiPort",
            "--http-access-token=$apiToken",
        )
            .directory(workDir)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile))
            .start()
    }

    fun pause() {
        stopProcess()
        lastHashrate = 0.0
        lastOutput = readLastOutput().ifBlank { lastOutput }
    }

    fun stop() {
        pause()
        shares.reset()
    }

    fun snapshot(): XmrigSnapshot {
        val logText = readLogTail()
        val logStats = XmrigStatsParser.parseLog(logText)
        lastOutput = XmrigStatsParser.lastLines(logText).ifBlank { lastOutput }

        if (!isRunning) {
            val exit = process?.let { proc ->
                if (!proc.isAlive) "XMRig exited (${proc.exitValue()})" else null
            }
            val output = listOfNotNull(exit, lastOutput.takeIf { it.isNotBlank() })
                .joinToString("\n")
                .ifBlank { "XMRig is not running" }
            return XmrigSnapshot(0.0, shares.total(), false, output)
        }

        val apiBody = getSummary()
        val apiStats = apiBody?.let { XmrigStatsParser.parseSummary(it) }
        val processShares = apiStats?.acceptedShares ?: logStats.acceptedShares
        if (processShares != null) {
            shares.observe(processShares)
        }

        val liveHashrate = apiStats?.hashrate ?: logStats.hashrate
        if (liveHashrate != null) {
            lastHashrate = liveHashrate
        }

        if (apiBody == null && lastOutput.isBlank()) {
            lastOutput = "Waiting for XMRig HTTP API on 127.0.0.1:$apiPort"
        }

        return XmrigSnapshot(
            hashrate = lastHashrate,
            acceptedShares = shares.total(),
            running = true,
            lastOutput = lastOutput,
        )
    }

    private fun stopProcess() {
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
        lastOutput = readLastOutput().ifBlank { lastOutput }
    }

    private fun buildConfig(user: String, threads: Int): String {
        val threadCount = threads.coerceAtLeast(1)
        val rxThreads = List(threadCount) { -1 }.joinToString(", ")
        val safeUser = jsonEscape(user)
        val safeToken = jsonEscape(apiToken)
        return """
            {
              "autosave": false,
              "background": false,
              "colors": false,
              "title": false,
              "watch": false,
              "print-time": 5,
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
                "access-token": "$safeToken",
                "restricted": true
              },
              "pools": [
                {
                  "algo": "${PoolConfig.ALGO}",
                  "url": "${PoolConfig.STRATUM_URL}",
                  "user": "$safeUser",
                  "pass": "${PoolConfig.PASSWORD}",
                  "keepalive": true,
                  "tls": false
                }
              ]
            }
        """.trimIndent()
    }

    private fun getSummary(): String? {
        if (apiPort <= 0) return null
        val conn = (URL("http://127.0.0.1:$apiPort/2/summary").openConnection() as HttpURLConnection).apply {
            connectTimeout = 1500
            readTimeout = 1500
            setRequestProperty("Authorization", "Bearer $apiToken")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code != 200 || body.isBlank()) {
                if (lastOutput.isBlank()) {
                    lastOutput = "XMRig HTTP API returned $code"
                }
                null
            } else {
                body
            }
        } catch (e: Exception) {
            if (lastOutput.isBlank()) {
                lastOutput = "XMRig HTTP API: ${e.message ?: e.javaClass.simpleName}"
            }
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun readLastOutput(): String = XmrigStatsParser.lastLines(readLogTail())

    private fun readLogTail(): String {
        if (!logFile.exists()) return ""
        return try {
            RandomAccessFile(logFile, "r").use { raf ->
                val size = raf.length()
                val take = minOf(size, 32_768L)
                raf.seek(size - take)
                val buf = ByteArray(take.toInt())
                raf.readFully(buf)
                String(buf, Charsets.UTF_8)
            }
        } catch (_: Exception) {
            try {
                logFile.readText()
            } catch (_: Exception) {
                ""
            }
        }
    }

    private fun jsonEscape(value: String): String {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
    }

    private fun randomToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
