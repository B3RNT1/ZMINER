package info.zkas.zminer

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var prefs: MiningPrefs
    private lateinit var address: EditText
    private lateinit var addressHint: TextView
    private lateinit var rig: EditText
    private lateinit var startStop: Button
    private lateinit var status: TextView
    private lateinit var hashrate: TextView
    private lateinit var shares: TextView
    private lateinit var cpuTemp: TextView
    private lateinit var batteryTemp: TextView
    private lateinit var poolBalance: TextView
    private lateinit var poolExtra: TextView
    private lateinit var feeLive: TextView
    private var uiRunning = false

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            render(MiningService.latest)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = MiningPrefs(this)
        bindViews()
        restoreForm()
        bindSettings()
        startStop.setOnClickListener { toggleMining() }
        findViewById<TextView>(R.id.aboutLink).setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }
        if (!prefs.feeAcknowledged) showFeeDialog()
        requestNotificationPermission()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter(MiningService.ACTION_STATE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(stateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(stateReceiver, filter)
        }
        render(MiningService.latest)
    }

    override fun onStop() {
        unregisterReceiver(stateReceiver)
        persistForm()
        super.onStop()
    }

    private fun bindViews() {
        address = findViewById(R.id.address)
        addressHint = findViewById(R.id.addressHint)
        rig = findViewById(R.id.rig)
        startStop = findViewById(R.id.startStop)
        status = findViewById(R.id.status)
        hashrate = findViewById(R.id.hashrate)
        shares = findViewById(R.id.shares)
        cpuTemp = findViewById(R.id.cpuTemp)
        batteryTemp = findViewById(R.id.batteryTemp)
        poolBalance = findViewById(R.id.poolBalance)
        poolExtra = findViewById(R.id.poolExtra)
        feeLive = findViewById(R.id.feeLive)
        address.setOnFocusChangeListener { _, _ -> updateAddressHint() }
        address.addTextChangedListener(SimpleWatcher { updateAddressHint() })
    }

    private fun restoreForm() {
        address.setText(prefs.payoutAddress)
        rig.setText(prefs.rigName)
        updateAddressHint()
        findViewById<TextView>(R.id.feeBanner).text =
            getString(R.string.fee_banner, FeeConfig.FEE_PERCENT_LABEL, FeeConfig.POOL_FEE_PERCENT_LABEL)
    }

    private fun persistForm() {
        prefs.payoutAddress = address.text.toString()
        prefs.rigName = rig.text.toString()
    }

    private fun bindSettings() {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val threadBar = findViewById<SeekBar>(R.id.threadBar)
        val threadLabel = findViewById<TextView>(R.id.threadLabel)
        threadBar.max = cores
        threadBar.min = 1
        threadBar.progress = PhoneThreads.clamp(prefs.threadCount, cores)
        threadLabel.text = getString(R.string.threads_label, threadBar.progress, cores)
        threadBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = PhoneThreads.clamp(progress, cores)
                if (fromUser) prefs.threadCount = value
                threadLabel.text = getString(R.string.threads_label, value, cores)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val batteryTempBar = findViewById<SeekBar>(R.id.batteryTempBar)
        val batteryTempLimitLabel = findViewById<TextView>(R.id.batteryTempLimitLabel)
        val batterySpan = ThermalPolicy.MAX_BATTERY_PAUSE_C - ThermalPolicy.MIN_BATTERY_PAUSE_C
        batteryTempBar.max = batterySpan
        batteryTempBar.progress = (prefs.batteryTempLimitC.toInt() - ThermalPolicy.MIN_BATTERY_PAUSE_C)
            .coerceIn(0, batterySpan)
        batteryTempLimitLabel.text = getString(
            R.string.battery_temp_limit_label,
            ThermalPolicy.MIN_BATTERY_PAUSE_C + batteryTempBar.progress,
        )
        batteryTempBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val limit = ThermalPolicy.MIN_BATTERY_PAUSE_C + progress
                if (fromUser) prefs.batteryTempLimitC = limit.toFloat()
                batteryTempLimitLabel.text = getString(R.string.battery_temp_limit_label, limit)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val cpuTempBar = findViewById<SeekBar>(R.id.cpuTempBar)
        val cpuTempLimitLabel = findViewById<TextView>(R.id.cpuTempLimitLabel)
        val cpuSpan = ThermalPolicy.MAX_CPU_PAUSE_C - ThermalPolicy.MIN_CPU_PAUSE_C
        cpuTempBar.max = cpuSpan
        cpuTempBar.progress = (prefs.cpuTempLimitC.toInt() - ThermalPolicy.MIN_CPU_PAUSE_C)
            .coerceIn(0, cpuSpan)
        cpuTempLimitLabel.text = getString(
            R.string.cpu_temp_limit_label,
            ThermalPolicy.MIN_CPU_PAUSE_C + cpuTempBar.progress,
        )
        cpuTempBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val limit = ThermalPolicy.MIN_CPU_PAUSE_C + progress
                if (fromUser) prefs.cpuTempLimitC = limit.toFloat()
                cpuTempLimitLabel.text = getString(R.string.cpu_temp_limit_label, limit)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val battBar = findViewById<SeekBar>(R.id.batteryBar)
        val battLabel = findViewById<TextView>(R.id.batteryLabel)
        battBar.max = 50
        battBar.progress = prefs.minBatteryPercent.coerceIn(0, 50)
        battLabel.text = getString(R.string.battery_label, battBar.progress)
        battBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                prefs.minBatteryPercent = progress
                battLabel.text = getString(R.string.battery_label, progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val charging = findViewById<CheckBox>(R.id.chargingOnly)
        val wifi = findViewById<CheckBox>(R.id.wifiOnly)
        charging.isChecked = prefs.mineOnlyWhileCharging
        wifi.isChecked = prefs.mineOnlyOnWifi
        charging.setOnCheckedChangeListener { _, checked -> prefs.mineOnlyWhileCharging = checked }
        wifi.setOnCheckedChangeListener { _, checked -> prefs.mineOnlyOnWifi = checked }
    }

    private fun toggleMining() {
        persistForm()
        if (uiRunning) {
            startService(Intent(this, MiningService::class.java).setAction(MiningService.ACTION_STOP))
            uiRunning = false
            startStop.text = getString(R.string.start)
            return
        }
        if (!prefs.feeAcknowledged) {
            showFeeDialog()
            return
        }
        val result = AddressValidator.validate(prefs.payoutAddress)
        if (result == null) {
            addressHint.text = getString(R.string.address_invalid)
            return
        }
        if (!AddressValidator.isValidRigName(prefs.rigName)) {
            addressHint.text = getString(R.string.rig_invalid)
            return
        }
        ContextCompat.startForegroundService(this, Intent(this, MiningService::class.java))
        uiRunning = true
        startStop.text = getString(R.string.stop)
    }

    private fun render(state: MiningState) {
        uiRunning = state.running
        startStop.text = getString(if (state.running) R.string.stop else R.string.start)
        status.text = state.status
        hashrate.text = MiningService.formatHash(state.hashrate)
        shares.text = state.acceptedShares.toString()
        cpuTemp.text = state.cpuTempC?.let { String.format("%.1f °C", it) } ?: "–"
        batteryTemp.text = state.batteryTempC?.let { String.format("%.1f °C", it) } ?: "–"
        poolBalance.text = state.poolBalance
        poolExtra.text = listOf(state.poolHashrate, state.poolShares).filter { it != "–" }.joinToString(" · ").ifBlank { "–" }
        feeLive.text = if (state.feeSlice && state.running && !state.paused) {
            getString(R.string.fee_live_on)
        } else {
            getString(R.string.fee_live_off)
        }
        feeLive.setTextColor(
            ContextCompat.getColor(this, if (state.feeSlice && state.running) R.color.accent else R.color.muted),
        )
    }

    private fun updateAddressHint() {
        val raw = address.text.toString().trim()
        addressHint.text = when {
            raw.isEmpty() -> getString(R.string.address_help)
            AddressValidator.validate(raw)?.kind == AddressValidator.Kind.ZKAS -> getString(R.string.paid_zkas)
            AddressValidator.validate(raw)?.kind == AddressValidator.Kind.MONERO -> getString(R.string.paid_xmr)
            else -> getString(R.string.address_invalid)
        }
    }

    private fun showFeeDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.fee_dialog_title)
            .setMessage(
                getString(
                    R.string.fee_dialog_body,
                    FeeConfig.FEE_PERCENT_LABEL,
                    FeeConfig.POOL_FEE_PERCENT_LABEL,
                    FeeConfig.FEE_ADDRESS,
                ),
            )
            .setCancelable(false)
            .setPositiveButton(R.string.fee_dialog_ack) { _, _ ->
                prefs.feeAcknowledged = true
            }
            .show()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }
}

private class SimpleWatcher(private val onChange: () -> Unit) : android.text.TextWatcher {
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { onChange() }
    override fun afterTextChanged(s: android.text.Editable?) {}
}
