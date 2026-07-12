package com.ruslan.tessa

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/** Головний екран: ключ, імʼя, кнопки запуску/зупинки. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val key = findViewById<EditText>(R.id.key)
        val name = findViewById<EditText>(R.id.name)
        key.setText(Prefs.apiKey(this))
        name.setText(Prefs.name(this))

        findViewById<Button>(R.id.start).setOnClickListener {
            Prefs.setApiKey(this, key.text.toString().trim())
            val nm = name.text.toString().trim()
            Prefs.setName(this, if (nm.isBlank()) "Руслан" else nm)

            if (Prefs.apiKey(this).isBlank()) {
                Toast.makeText(this, "Спершу встав ключ Claude", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            requestPerms()
            ClaudeClient.reset()
            ContextCompat.startForegroundService(this, Intent(this, TessaService::class.java))
            Toast.makeText(this, "Тесса запущена. Скажи: Тесса", Toast.LENGTH_LONG).show()
        }

        findViewById<Button>(R.id.stop).setOnClickListener {
            stopService(Intent(this, TessaService::class.java))
            Toast.makeText(this, "Тесса зупинена", Toast.LENGTH_SHORT).show()
        }
    }

    private fun requestPerms() {
        val need = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = need.filter {
            ContextCompat.checkSelfPermission(this, it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 1)
        }
    }
}
