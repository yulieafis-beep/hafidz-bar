package id.fisbot69.iosstatusbar

import android.content.Context
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val posValues = listOf("left", "right_before_icons", "hidden")
    private val posLabels = listOf("Kiri (dekat jam)", "Kanan (sebelum ikon)", "Sembunyi")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val prefs = openSharedPrefsSafe()

        val cbNetSpeed = findViewById<CheckBox>(R.id.cbNetSpeed)
        val spNetSpeedPos = findViewById<Spinner>(R.id.spNetSpeedPos)
        val tvNetSpeedSize = findViewById<TextView>(R.id.tvNetSpeedSize)
        val sbNetSpeedSize = findViewById<SeekBar>(R.id.sbNetSpeedSize)

        val etLabel4G = findViewById<EditText>(R.id.etLabel4G)
        val tvLabel4GSize = findViewById<TextView>(R.id.tvLabel4GSize)
        val sbLabel4GSize = findViewById<SeekBar>(R.id.sbLabel4GSize)

        val tvPillWidth = findViewById<TextView>(R.id.tvPillWidth)
        val sbPillWidth = findViewById<SeekBar>(R.id.sbPillWidth)
        val tvPillHeight = findViewById<TextView>(R.id.tvPillHeight)
        val sbPillHeight = findViewById<SeekBar>(R.id.sbPillHeight)
        val cbChargeAnim = findViewById<CheckBox>(R.id.cbChargeAnim)

        val cbCornerEnabled = findViewById<CheckBox>(R.id.cbCornerEnabled)
        val cbCornerTopOnly = findViewById<CheckBox>(R.id.cbCornerTopOnly)
        val tvCornerRadius = findViewById<TextView>(R.id.tvCornerRadius)
        val sbCornerRadius = findViewById<SeekBar>(R.id.sbCornerRadius)

        val btnSave = findViewById<Button>(R.id.btnSave)
        val btnRestartSystemUi = findViewById<Button>(R.id.btnRestartSystemUi)

        spNetSpeedPos.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            posLabels
        )

        // Muat nilai tersimpan
        cbNetSpeed.isChecked = prefs.getBoolean(PrefsKeys.NETSPEED_ENABLED, true)
        val savedPos = prefs.getString(PrefsKeys.NETSPEED_POS, "right_before_icons")
        spNetSpeedPos.setSelection(posValues.indexOf(savedPos).coerceAtLeast(0))

        val netSize = prefs.getInt(PrefsKeys.NETSPEED_SIZE_SP, 11).coerceIn(8, 20)
        sbNetSpeedSize.progress = netSize - 8
        tvNetSpeedSize.text = "Ukuran Teks: $netSize sp"

        etLabel4G.setText(prefs.getString(PrefsKeys.LABEL_4G_TEXT, "4G") ?: "4G")
        val labelSize = prefs.getInt(PrefsKeys.LABEL_4G_SIZE_SP, 11).coerceIn(8, 20)
        sbLabel4GSize.progress = labelSize - 8
        tvLabel4GSize.text = "Ukuran Teks 4G: $labelSize sp"

        val pillW = prefs.getInt(PrefsKeys.PILL_WIDTH_DP, 28).coerceIn(18, 48)
        sbPillWidth.progress = pillW - 18
        tvPillWidth.text = "Lebar Pill: $pillW dp"

        val pillH = prefs.getInt(PrefsKeys.PILL_HEIGHT_DP, 15).coerceIn(10, 26)
        sbPillHeight.progress = pillH - 10
        tvPillHeight.text = "Tinggi Pill: $pillH dp"

        cbChargeAnim.isChecked = prefs.getBoolean(PrefsKeys.PILL_CHARGE_ANIM, true)

        cbCornerEnabled.isChecked = prefs.getBoolean(PrefsKeys.CORNER_ENABLED, true)
        cbCornerTopOnly.isChecked = prefs.getBoolean(PrefsKeys.CORNER_TOP_ONLY, true)
        val radius = prefs.getInt(PrefsKeys.CORNER_RADIUS_DP, 18).coerceIn(0, 48)
        sbCornerRadius.progress = radius
        tvCornerRadius.text = "Radius: $radius dp"

        // Listener SeekBar
        sbNetSpeedSize.setOnSeekBarChangeListener(simpleSeek { p ->
            tvNetSpeedSize.text = "Ukuran Teks: ${p + 8} sp"
        })
        sbLabel4GSize.setOnSeekBarChangeListener(simpleSeek { p ->
            tvLabel4GSize.text = "Ukuran Teks 4G: ${p + 8} sp"
        })
        sbPillWidth.setOnSeekBarChangeListener(simpleSeek { p ->
            tvPillWidth.text = "Lebar Pill: ${p + 18} dp"
        })
        sbPillHeight.setOnSeekBarChangeListener(simpleSeek { p ->
            tvPillHeight.text = "Tinggi Pill: ${p + 10} dp"
        })
        sbCornerRadius.setOnSeekBarChangeListener(simpleSeek { p ->
            tvCornerRadius.text = "Radius: $p dp"
        })

        btnSave.setOnClickListener {
            val targetPrefs = openSharedPrefsSafe()
            targetPrefs.edit()
                .putBoolean(PrefsKeys.NETSPEED_ENABLED, cbNetSpeed.isChecked)
                .putString(PrefsKeys.NETSPEED_POS, posValues[spNetSpeedPos.selectedItemPosition])
                .putInt(PrefsKeys.NETSPEED_SIZE_SP, sbNetSpeedSize.progress + 8)
                .putString(PrefsKeys.LABEL_4G_TEXT, etLabel4G.text.toString().ifBlank { "4G" })
                .putInt(PrefsKeys.LABEL_4G_SIZE_SP, sbLabel4GSize.progress + 8)
                .putInt(PrefsKeys.PILL_WIDTH_DP, sbPillWidth.progress + 18)
                .putInt(PrefsKeys.PILL_HEIGHT_DP, sbPillHeight.progress + 10)
                .putBoolean(PrefsKeys.PILL_CHARGE_ANIM, cbChargeAnim.isChecked)
                .putBoolean(PrefsKeys.CORNER_ENABLED, cbCornerEnabled.isChecked)
                .putBoolean(PrefsKeys.CORNER_TOP_ONLY, cbCornerTopOnly.isChecked)
                .putInt(PrefsKeys.CORNER_RADIUS_DP, sbCornerRadius.progress)
                .apply()

            Toast.makeText(this, "Pengaturan disimpan", Toast.LENGTH_SHORT).show()
        }

        btnRestartSystemUi.setOnClickListener {
            Thread {
                val ok = try {
                    val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
                    proc.waitFor() == 0
                } catch (_: Exception) {
                    false
                }
                runOnUiThread {
                    Toast.makeText(
                        this,
                        if (ok) "SystemUI di-restart" else "Gagal akses root (su)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }.start()
        }
    }

    @Suppress("DEPRECATION")
    private fun openSharedPrefsSafe() = try {
        getSharedPreferences(PrefsKeys.PREFS_NAME, Context.MODE_WORLD_READABLE)
    } catch (_: SecurityException) {
        getSharedPreferences(PrefsKeys.PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun simpleSeek(onChanged: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
            onChanged(progress)
        }
        override fun onStartTrackingTouch(seekBar: SeekBar?) {}
        override fun onStopTrackingTouch(seekBar: SeekBar?) {}
    }
}
