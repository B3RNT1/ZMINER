package info.zkas.zminer

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class ThermalActivity : AppCompatActivity() {
    private lateinit var report: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            report.text = ThermalZones.formatReport(ThermalZones.read(this@ThermalActivity))
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_thermal)
        report = findViewById(R.id.thermalReport)
        findViewById<TextView>(R.id.thermalRefresh).setOnClickListener {
            report.text = ThermalZones.formatReport(ThermalZones.read(this))
        }
    }

    override fun onStart() {
        super.onStart()
        handler.post(refresh)
    }

    override fun onStop() {
        handler.removeCallbacks(refresh)
        super.onStop()
    }
}
