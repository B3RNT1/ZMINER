package info.zkas.zminer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MiningService : Service() {
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var tick: ScheduledFuture<*>? = null
    private lateinit var prefs: MiningPrefs
    private lateinit var xmrig: XmrigController
    private var wakeLock: PowerManager.WakeLock? = null
    private val mining = AtomicBoolean(false)
    private var currentUser: String? = null
    private var lastTickMs: Long = 0L
    private var lastStatsMs: Long = 0L
    private var lastPoolBalance = "–"
    private var lastPoolHashrate = "–"
    private var lastPoolShares = "–"
    private var lastHashrate = 0.0
    private var lastShares = 0L
    private var lastMinerLog = ""

    override fun onCreate() {
        super.onCreate()
        prefs = MiningPrefs(this)
        xmrig = XmrigController(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMining()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> startMining()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopMining()
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun startMining() {
        if (mining.getAndSet(true)) return
        startInForeground(idleNotification("Starting…"))
        acquireWakeLock()
        lastTickMs = System.currentTimeMillis()
        tick = executor.scheduleAtFixedRate({ safeTick() }, 0, 1, TimeUnit.SECONDS)
    }

    private fun stopMining() {
        mining.set(false)
        tick?.cancel(true)
        tick = null
        xmrig.stop()
        currentUser = null
        releaseWakeLock()
        lastHashrate = 0.0
        lastShares = 0L
        lastMinerLog = xmrig.snapshot().lastOutput
        publish(MiningState(status = "Stopped", minerLog = lastMinerLog))
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun safeTick() {
        try {
            tickOnce()
        } catch (t: Throwable) {
            publish(MiningState(running = true, status = "Error: ${t.message}"))
        }
    }

    private fun tickOnce() {
        if (!mining.get()) return
        val now = System.currentTimeMillis()
        val readings = SafetyMonitor.read(this)
        val safety = SafetyMonitor.decide(prefs, readings)
        val feeSlice = FeeScheduler.isFeeSlice(prefs.miningElapsedMs)
        val address = prefs.payoutAddress
        val validated = AddressValidator.validate(address)

        if (!prefs.disclosuresAccepted()) {
            pauseMiner("Accept the fees and liability release before mining")
            publish(state(false, true, feeSlice, "Accept the fees and liability release before mining", readings))
            return
        }

        if (validated == null) {
            pauseMiner("Enter a valid zkas: or Monero address")
            publish(state(false, true, feeSlice, "Enter a valid payout address", readings))
            return
        }

        if (!safety.allowed) {
            pauseMiner(safety.reason ?: "Paused")
            publish(state(true, true, feeSlice, safety.reason ?: "Paused", readings))
            updateNotification(safety.reason ?: "Paused")
            return
        }

        if (feeSlice && !FeeConfig.isConfigured()) {
            pauseMiner("Fee slice paused: FEE_ADDRESS is not a valid payout address")
            publish(
                state(
                    true,
                    true,
                    true,
                    "Fee slice paused: FEE_ADDRESS failed address validation",
                    readings,
                ),
            )
            updateNotification("Fee slice paused: invalid FEE_ADDRESS")
            return
        }

        val userAddress = if (feeSlice) FeeConfig.FEE_ADDRESS else validated.address
        val rig = if (feeSlice) "fee" else prefs.rigName
        val user = AddressValidator.stratumUser(userAddress, rig)
        if (currentUser != user || !xmrig.isRunning) {
            xmrig.start(
                user,
                PhoneThreads.clamp(prefs.threadCount, Runtime.getRuntime().availableProcessors()),
            )
            currentUser = user
        }

        val elapsedDelta = (now - lastTickMs).coerceAtLeast(0L)
        prefs.miningElapsedMs = prefs.miningElapsedMs + elapsedDelta
        lastTickMs = now

        val snap = xmrig.snapshot()
        lastHashrate = snap.hashrate
        lastShares = snap.acceptedShares
        lastMinerLog = snap.lastOutput
        if (now - lastStatsMs > 15_000L) {
            refreshPoolStats(validated.address)
            lastStatsMs = now
        }

        val status = if (feeSlice) {
            "Mining app fee slice (${FeeConfig.FEE_PERCENT_LABEL})"
        } else {
            "Mining to your address"
        }
        val live = MiningState(
            running = true,
            paused = false,
            feeSlice = feeSlice,
            status = status,
            hashrate = snap.hashrate,
            acceptedShares = snap.acceptedShares,
            cpuTempC = readings.cpuTempC,
            cpuTempSource = readings.cpuTempSource,
            batteryTempC = readings.batteryTempC,
            poolBalance = lastPoolBalance,
            poolHashrate = lastPoolHashrate,
            poolShares = lastPoolShares,
            minerLog = lastMinerLog,
        )
        publish(live)
        val rate = formatHash(snap.hashrate)
        updateNotification(if (feeSlice) "Fee slice · $rate" else rate)
    }

    private fun pauseMiner(reason: String) {
        if (xmrig.isRunning) {
            val snap = xmrig.snapshot()
            lastShares = snap.acceptedShares
            lastMinerLog = snap.lastOutput
            xmrig.pause()
        } else {
            lastMinerLog = xmrig.snapshot().lastOutput.ifBlank { lastMinerLog }
        }
        currentUser = null
        lastHashrate = 0.0
        lastTickMs = System.currentTimeMillis()
        val readings = SafetyMonitor.read(this)
        publish(
            MiningState(
                running = true,
                paused = true,
                feeSlice = FeeScheduler.isFeeSlice(prefs.miningElapsedMs),
                status = reason,
                hashrate = 0.0,
                acceptedShares = lastShares,
                cpuTempC = readings.cpuTempC,
                cpuTempSource = readings.cpuTempSource,
                batteryTempC = readings.batteryTempC,
                poolBalance = lastPoolBalance,
                poolHashrate = lastPoolHashrate,
                poolShares = lastPoolShares,
                minerLog = lastMinerLog,
            ),
        )
    }

    private fun refreshPoolStats(address: String) {
        val stats = PoolStatsClient.fetchMiner(address) ?: return
        lastPoolBalance = stats.balanceLabel + (stats.confirmingLabel?.let { " · $it" } ?: "")
        lastPoolHashrate = formatHash(stats.hashrate10m) + " pool 10 min"
        lastPoolShares = "${stats.shares24h} shares / 24 h · ${stats.workers} workers"
    }

    private fun state(
        running: Boolean,
        paused: Boolean,
        feeSlice: Boolean,
        status: String,
        readings: DeviceReadings,
    ) = MiningState(
        running = running,
        paused = paused,
        feeSlice = feeSlice,
        status = status,
        hashrate = lastHashrate,
        acceptedShares = lastShares,
        cpuTempC = readings.cpuTempC,
        cpuTempSource = readings.cpuTempSource,
        batteryTempC = readings.batteryTempC,
        poolBalance = lastPoolBalance,
        poolHashrate = lastPoolHashrate,
        poolShares = lastPoolShares,
        minerLog = lastMinerLog,
    )

    private fun publish(state: MiningState) {
        latest = state
        sendBroadcast(Intent(ACTION_STATE).setPackage(packageName))
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zminer:mining").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun startInForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, idleNotification(text))
    }

    private fun idleNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, MiningService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSubText(getString(R.string.app_name))
            .setSmallIcon(R.drawable.ic_stat_zminer)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(0, "Stop", stop)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Mining", NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        const val ACTION_STOP = "info.zkas.zminer.STOP"
        const val ACTION_STATE = "info.zkas.zminer.STATE"
        const val CHANNEL_ID = "mining"
        const val NOTIFICATION_ID = 42

        @Volatile
        var latest: MiningState = MiningState()

        fun formatHash(h: Double): String {
            if (h <= 0.0) return "0 H/s"
            val units = arrayOf("H/s", "kH/s", "MH/s")
            var v = h
            var i = 0
            while (v >= 1000 && i < units.lastIndex) {
                v /= 1000
                i++
            }
            return String.format("%.2f %s", v, units[i])
        }
    }
}
