package com.beyondmarks.cameraprompter

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.switchmaterial.SwitchMaterial

class MainActivity : AppCompatActivity() {

    private lateinit var etScript: EditText
    private lateinit var sbFontSize: SeekBar
    private lateinit var sbSpeed: SeekBar
    private lateinit var sbTopOffset: SeekBar
    private lateinit var sbOpacity: SeekBar
    private lateinit var swStaticMode: SwitchMaterial

    private lateinit var tvFontSize: TextView
    private lateinit var tvSpeed: TextView
    private lateinit var tvTopOffset: TextView
    private lateinit var tvOpacity: TextView

    private val prefs by lazy { getSharedPreferences("prompter_prefs", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etScript = findViewById(R.id.etScript)
        sbFontSize = findViewById(R.id.sbFontSize)
        sbSpeed = findViewById(R.id.sbSpeed)
        sbTopOffset = findViewById(R.id.sbTopOffset)
        sbOpacity = findViewById(R.id.sbOpacity)
        swStaticMode = findViewById(R.id.swStaticMode)

        tvFontSize = findViewById(R.id.tvFontSize)
        tvSpeed = findViewById(R.id.tvSpeed)
        tvTopOffset = findViewById(R.id.tvTopOffset)
        tvOpacity = findViewById(R.id.tvOpacity)

        loadSettings()
        bindSeekBars()

        findViewById<Button>(R.id.btnStartOverlay).setOnClickListener {
            saveSettings()
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant 'Display over other apps' permission", Toast.LENGTH_LONG).show()
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
                return@setOnClickListener
            }
            startPrompterService()
        }

        findViewById<Button>(R.id.btnStopOverlay).setOnClickListener {
            stopService(Intent(this, PrompterOverlayService::class.java))
        }
    }

    private fun startPrompterService() {
        val intent = Intent(this, PrompterOverlayService::class.java).apply {
            putExtra("script", etScript.text.toString())
            putExtra("fontSize", 12 + sbFontSize.progress)
            putExtra("speed", sbSpeed.progress)
            putExtra("topOffsetDp", sbTopOffset.progress)
            putExtra("opacityPct", 25 + sbOpacity.progress)
            putExtra("staticMode", swStaticMode.isChecked)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun loadSettings() {
        val defaultScript = """
            Hi, I'm [Your Name]. I'm a software and AI engineer with experience building full-stack applications, cloud-native APIs, and applied AI systems.
            
            Recently, I've been working on production AI assistants, real-time computer vision, and scalable backend services using Python, TypeScript, C#, and Azure AI.
            
            I enjoy taking ownership from architecture to deployment and solving practical engineering problems cleanly.
        """.trimIndent()

        etScript.setText(prefs.getString("script", defaultScript))
        sbFontSize.progress = prefs.getInt("fontSizeProgress", 4)
        sbSpeed.progress = prefs.getInt("speed", 3)
        sbTopOffset.progress = prefs.getInt("topOffsetDp", 8)
        sbOpacity.progress = prefs.getInt("opacityProgress", 60)
        swStaticMode.isChecked = prefs.getBoolean("staticMode", true)
        updateLabels()
    }

    private fun saveSettings() {
        prefs.edit()
            .putString("script", etScript.text.toString())
            .putInt("fontSizeProgress", sbFontSize.progress)
            .putInt("speed", sbSpeed.progress)
            .putInt("topOffsetDp", sbTopOffset.progress)
            .putInt("opacityProgress", sbOpacity.progress)
            .putBoolean("staticMode", swStaticMode.isChecked)
            .apply()
    }

    private fun bindSeekBars() {
        val listener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                updateLabels()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                saveSettings()
            }
        }
        sbFontSize.setOnSeekBarChangeListener(listener)
        sbSpeed.setOnSeekBarChangeListener(listener)
        sbTopOffset.setOnSeekBarChangeListener(listener)
        sbOpacity.setOnSeekBarChangeListener(listener)
    }

    private fun updateLabels() {
        tvFontSize.text = "Font Size: ${12 + sbFontSize.progress} sp"
        tvSpeed.text = "Scroll Speed: ${sbSpeed.progress}"
        tvTopOffset.text = "Top Offset (below camera): ${sbTopOffset.progress} dp"
        tvOpacity.text = "Background Opacity: ${25 + sbOpacity.progress}%"
    }
}
