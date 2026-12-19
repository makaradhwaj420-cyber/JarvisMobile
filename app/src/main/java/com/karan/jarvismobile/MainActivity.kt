package com.karan.jarvismobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.karan.jarvismobile.service.FloatingOverlayService
import com.karan.jarvismobile.service.JarvisAccessibilityService

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var rgProvider: RadioGroup
    private lateinit var rbGroq: RadioButton
    private lateinit var rbGemini: RadioButton
    private lateinit var rbLocal: RadioButton
    private lateinit var etApiKey: EditText
    private lateinit var etCustomUrl: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        rgProvider = findViewById(R.id.rgProvider)
        rbGroq = findViewById(R.id.rbGroq)
        rbGemini = findViewById(R.id.rbGemini)
        rbLocal = findViewById(R.id.rbLocal)
        etApiKey = findViewById(R.id.etApiKey)
        etCustomUrl = findViewById(R.id.etCustomUrl)

        loadSavedSettings()

        findViewById<Button>(R.id.btnEnableAccessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Toast.makeText(
                this,
                "Installed Apps -> Jarvis AI Full Control ON karein",
                Toast.LENGTH_LONG
            ).show()
        }

        findViewById<Button>(R.id.btnEnableOverlay).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.btnGrantCorePermissions).setOnClickListener {
            requestRuntimePermissions()
        }

        findViewById<Button>(R.id.btnSaveConfig).setOnClickListener {
            val provider = when (rgProvider.checkedRadioButtonId) {
                R.id.rbGemini -> PrefsManager.PROVIDER_GEMINI
                R.id.rbLocal -> PrefsManager.PROVIDER_LOCAL
                else -> PrefsManager.PROVIDER_GROQ
            }
            PrefsManager.saveConfig(
                this,
                provider,
                etApiKey.text.toString(),
                etCustomUrl.text.toString()
            )
            Toast.makeText(this, "AI Settings saved!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStartOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Pehle Floating Overlay permission on karein!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val intent = Intent(this, FloatingOverlayService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            Toast.makeText(this, "Jarvis Floating Agent started!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btnStopOverlay).setOnClickListener {
            stopService(Intent(this, FloatingOverlayService::class.java))
            Toast.makeText(this, "Jarvis Floating Agent stopped.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    private fun loadSavedSettings() {
        when (PrefsManager.getProvider(this)) {
            PrefsManager.PROVIDER_GEMINI -> rbGemini.isChecked = true
            PrefsManager.PROVIDER_LOCAL -> rbLocal.isChecked = true
            else -> rbGroq.isChecked = true
        }
        etApiKey.setText(PrefsManager.getApiKey(this))
        etCustomUrl.setText(PrefsManager.getLocalUrl(this))
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        ActivityCompat.requestPermissions(this, perms.toTypedArray(), 202)
    }

    private fun refreshPermissionStatus() {
        val accOk = JarvisAccessibilityService.instance != null
        val overlayOk = Settings.canDrawOverlays(this)
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val callOk = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val contactsOk = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

        tvStatus.text = buildString {
            appendLine("Accessibility (Full Screen Control): ${if (accOk) "ON ✅" else "OFF ❌"}")
            appendLine("Floating Overlay: ${if (overlayOk) "ON ✅" else "OFF ❌"}")
            appendLine("Mic: ${if (micOk) "ON ✅" else "OFF ❌"} | Call: ${if (callOk) "ON ✅" else "OFF ❌"} | Contacts: ${if (contactsOk) "ON ✅" else "OFF ❌"}")
        }
    }
}
