package info.zkas.zminer

import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class AboutActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about)
        findViewById<TextView>(R.id.aboutBody).text = getString(
            R.string.about_body,
            FeeConfig.FEE_PERCENT_LABEL,
            FeeConfig.FEE_ADDRESS,
            FeeConfig.POOL_FEE_PERCENT_LABEL,
            PoolConfig.STRATUM_URL,
            PoolConfig.SITE_URL,
        )
        findViewById<TextView>(R.id.aboutDisclaimer).text =
            getString(R.string.disclaimer_body) + "\n\n" + getString(R.string.liability_release)
    }
}
