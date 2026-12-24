package com.example.gameturbo

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

object ShizukuHelper {

    fun isShizukuReady(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
    }

    fun requestPermission(requestCode: Int) {
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(requestCode)
        }
    }

    fun openAppInFreeform(packageName: String) {
        if (!isShizukuReady()) return
        try {
            val command = arrayOf("sh", "-c", "am start --windowingMode 5 $packageName")
            val process = Shizuku.newProcess(command, null, null)
            process.waitFor()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Mode Pintar (visual & sistem aman via Shizuku, tanpa root):
     * Menyelaraskan skala animasi agar terasa responsif tanpa beban berlebih.
     */
    fun applySmartThermalProfile(enabled: Boolean) {
        if (!isShizukuReady()) return
        try {
            val scale = if (enabled) "0.75" else "1.0"
            val cmds = listOf(
                "settings put global window_animation_scale $scale",
                "settings put global transition_animation_scale $scale",
                "settings put global animator_duration_scale $scale"
            )
            for (cmd in cmds) {
                Shizuku.newProcess(arrayOf("sh", "-c", cmd), null, null).waitFor()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
