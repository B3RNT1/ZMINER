package info.zkas.zminer

import android.os.Bundle
import android.widget.Button
import android.widget.CheckBox
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class LiabilityActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_liability)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Stay on this screen until the user agrees. Mining remains blocked.
                }
            },
        )
        val prefs = MiningPrefs(this)
        val check = findViewById<CheckBox>(R.id.liabilityCheck)
        val agree = findViewById<Button>(R.id.liabilityAgree)
        check.isChecked = false
        agree.isEnabled = false
        check.setOnCheckedChangeListener { _, checked ->
            agree.isEnabled = checked
        }
        agree.setOnClickListener {
            if (!check.isChecked) return@setOnClickListener
            prefs.liabilityAcceptedVersion = LiabilityRelease.VERSION
            finish()
        }
    }
}
