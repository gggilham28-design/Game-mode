package com.example.gameturbo

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private val SHIZUKU_REQUEST_CODE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val btnStart = Button(this).apply {
            text = "Aktifkan Game Turbo (Mode Pintar + Floating)"
            setOnClickListener {
                checkAndStartService()
            }
        }
        setContentView(btnStart)

        if (Shizuku.pingBinder() && !ShizukuHelper.isShizukuReady()) {
            ShizukuHelper.requestPermission(SHIZUKU_REQUEST_CODE)
        }
    }

    private fun checkAndStartService() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
            Toast.makeText(this, "Aktifkan izin 'Tampilkan di atas aplikasi lain'", Toast.LENGTH_LONG).show()
            return
        }

        val serviceIntent = Intent(this, FloatingTurboService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
        Toast.makeText(this, "Game Turbo aktif! Geser garis biru di tepi layar.", Toast.LENGTH_SHORT).show()
    }
}
