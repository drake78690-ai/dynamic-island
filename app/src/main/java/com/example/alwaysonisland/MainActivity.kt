package com.example.alwaysonisland

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("island_prefs", Context.MODE_PRIVATE)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0D0D10"))
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 96, 56, 96)
        }

        val title = TextView(this).apply {
            text = "AlwaysOn Island"
            textSize = 24f
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, 24)
        }
        layout.addView(title)

        val startBtn = Button(this).apply {
            text = "Enable Always-On Island"
            setOnClickListener { checkPermissionAndStart() }
        }

        val stopBtn = Button(this).apply {
            text = "Disable Always-On Island"
            setOnClickListener {
                prefs.edit().putBoolean("service_enabled", false).apply()
                stopService(Intent(this@MainActivity, IslandService::class.java))
            }
        }

        layout.addView(startBtn)
        layout.addView(stopBtn)

        // Toggle switch for Auto-start on Boot
        val autoStartSwitch = Switch(this).apply {
            text = "Auto-start on Boot"
            textSize = 16f
            setTextColor(Color.parseColor("#E5E7EB"))
            setPadding(0, 40, 0, 16)
            isChecked = prefs.getBoolean("auto_start_boot", true)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("auto_start_boot", isChecked).apply()
            }
        }
        layout.addView(autoStartSwitch)

        // Sliders for live size, placement, and corner roundness
        val widthSlider = addSlider(
            layout,
            label = "Width",
            key = "width_dp",
            defaultVal = 105,
            minVal = 40,
            maxVal = 240,
            unit = "dp"
        )
        val heightSlider = addSlider(
            layout,
            label = "Height",
            key = "height_dp",
            defaultVal = 32,
            minVal = 16,
            maxVal = 70,
            unit = "dp"
        )
        val yOffsetSlider = addSlider(
            layout,
            label = "Vertical Position (Y)",
            key = "y_offset_dp",
            defaultVal = 8,
            minVal = 0,
            maxVal = 80,
            unit = "dp"
        )
        val xOffsetSlider = addSlider(
            layout,
            label = "Horizontal Position (X)",
            key = "x_offset_dp",
            defaultVal = 0,
            minVal = -100,
            maxVal = 100,
            unit = "dp"
        )
        val radiusSlider = addSlider(
            layout,
            label = "Corner Roundness",
            key = "corner_radius_dp",
            defaultVal = 16,
            minVal = 0,
            maxVal = 35,
            unit = "dp"
        )

        val resetBtn = Button(this).apply {
            text = "Reset to Defaults"
            setOnClickListener {
                widthSlider.setValue(105)
                heightSlider.setValue(32)
                yOffsetSlider.setValue(8)
                xOffsetSlider.setValue(0)
                radiusSlider.setValue(16)
            }
        }
        layout.addView(resetBtn)

        scrollView.addView(layout)
        setContentView(scrollView)
    }

    private data class SliderHandle(val setValue: (Int) -> Unit)

    private fun addSlider(
        parent: LinearLayout,
        label: String,
        key: String,
        defaultVal: Int,
        minVal: Int,
        maxVal: Int,
        unit: String
    ): SliderHandle {
        val currentVal = prefs.getInt(key, defaultVal)

        val labelView = TextView(this).apply {
            text = "$label: $currentVal $unit"
            textSize = 15f
            setTextColor(Color.parseColor("#E5E7EB"))
            setPadding(0, 36, 0, 8)
        }

        val seekBar = SeekBar(this).apply {
            max = maxVal - minVal
            progress = (currentVal - minVal).coerceIn(0, maxVal - minVal)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val value = minVal + progress
                    labelView.text = "$label: $value $unit"
                    prefs.edit().putInt(key, value).apply()
                    sendLiveUpdate()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }

        parent.addView(labelView)
        parent.addView(seekBar)

        return SliderHandle { newVal ->
            val clamped = newVal.coerceIn(minVal, maxVal)
            seekBar.progress = clamped - minVal
            labelView.text = "$label: $clamped $unit"
            prefs.edit().putInt(key, clamped).apply()
            sendLiveUpdate()
        }
    }

    private fun sendLiveUpdate() {
        val intent = Intent(IslandService.ACTION_UPDATE_ISLAND).apply {
            setPackage(packageName)
        }
        sendBroadcast(intent)
    }

    private fun checkPermissionAndStart() {
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } else {
            val serviceIntent = Intent(this, IslandService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
            prefs.edit().putBoolean("service_enabled", true).apply()
        }
    }
}
