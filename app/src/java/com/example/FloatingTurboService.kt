package com.example.gameturbo

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat

class FloatingTurboService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var sidebarView: View
    private var filterOverlayView: View? = null
    private var crosshairView: View? = null

    private var isCrosshairVisible = false
    private var isAfkActive = false
    private var isSmartModeActive = false

    private var lastTempC: Float = 0f
    private var lastBatteryPct: Int = 0
    private var savedBrightness: Int = -1

    private val handler = Handler(Looper.getMainLooper())
    private val thermalRunnable = object : Runnable {
        override fun run() {
            updateThermalDisplay()
            if (isSmartModeActive) {
                applySmartCoolingGuard()
            }
            handler.postDelayed(this, 5000)
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            lastTempC = temp / 10f
            lastBatteryPct = if (scale > 0) (level * 100) / scale else level
            updateThermalDisplay()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        setupSidebar()
        setupFilterOverlay()
        setupCrosshair()
        handler.post(thermalRunnable)
    }

    private fun startForegroundNotification() {
        val channelId = "game_turbo_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "Game Turbo Service", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Game Turbo Aktif")
            .setContentText("Geser tepi layar untuk membuka panel")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(1, notification)
    }

    private fun setupSidebar() {
        sidebarView = LayoutInflater.from(this).inflate(R.layout.layout_floating_sidebar, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }

        val edgeHandle = sidebarView.findViewById<View>(R.id.edgeHandle)
        val panelContent = sidebarView.findViewById<LinearLayout>(R.id.panelContent)
        val tvShizukuStatus = sidebarView.findViewById<TextView>(R.id.tvShizukuStatus)
        val btnSmartMode = sidebarView.findViewById<Button>(R.id.btnSmartMode)

        tvShizukuStatus.text = if (ShizukuHelper.isShizukuReady())
            "Shizuku: Connected" else "Shizuku: Disconnected"

        edgeHandle.setOnClickListener {
            panelContent.visibility = if (panelContent.visibility == View.GONE)
                View.VISIBLE else View.GONE
        }

        btnSmartMode.setOnClickListener {
            isSmartModeActive = !isSmartModeActive
            btnSmartMode.text = if (isSmartModeActive) "Mode Pintar: ON (Adem)" else "Mode Pintar: OFF"
            ShizukuHelper.applySmartThermalProfile(isSmartModeActive)
            if (isSmartModeActive) {
                saveAndCapBrightness()
                applySmartCoolingGuard()
            } else {
                restoreBrightness()
                if (!isAfkActive) applyScreenFilter(Color.TRANSPARENT)
            }
        }

        sidebarView.findViewById<Button>(R.id.btnFilterNormal).setOnClickListener {
            isAfkActive = false
            applyScreenFilter(Color.TRANSPARENT)
        }
        sidebarView.findViewById<Button>(R.id.btnFilterVivid).setOnClickListener {
            isAfkActive = false
            applyScreenFilter(Color.argb(30, 0, 229, 255))
        }
        sidebarView.findViewById<Button>(R.id.btnFilterWarm).setOnClickListener {
            isAfkActive = false
            applyScreenFilter(Color.argb(45, 255, 160, 0))
        }

        sidebarView.findViewById<Button>(R.id.btnCrosshair).setOnClickListener {
            isCrosshairVisible = !isCrosshairVisible
            crosshairView?.visibility = if (isCrosshairVisible) View.VISIBLE else View.GONE
        }

        sidebarView.findViewById<Button>(R.id.btnAfkMode).setOnClickListener {
            isAfkActive = !isAfkActive
            if (isAfkActive) {
                applyScreenFilter(Color.argb(235, 0, 0, 0))
            } else {
                applyScreenFilter(Color.TRANSPARENT)
            }
        }

        sidebarView.findViewById<Button>(R.id.btnFreeformApp).setOnClickListener {
            ShizukuHelper.openAppInFreeform("com.android.chrome")
        }

        windowManager.addView(sidebarView, params)
    }

    private fun saveAndCapBrightness() {
        try {
            savedBrightness = android.provider.Settings.System.getInt(
                contentResolver,
                android.provider.Settings.System.SCREEN_BRIGHTNESS
            )
            if (savedBrightness > 180) {
                android.provider.Settings.System.putInt(
                    contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                    180
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun restoreBrightness() {
        if (savedBrightness < 0) return
        try {
            android.provider.Settings.System.putInt(
                contentResolver,
                android.provider.Settings.System.SCREEN_BRIGHTNESS,
                savedBrightness
            )
        } catch (_: Exception) {
        }
    }

    private fun applySmartCoolingGuard() {
        if (isAfkActive) return
        when {
            lastTempC >= 43f -> applyScreenFilter(Color.argb(65, 255, 140, 0))
            lastTempC >= 40f -> applyScreenFilter(Color.argb(35, 255, 190, 60))
            else -> applyScreenFilter(Color.TRANSPARENT)
        }
    }

    private fun updateThermalDisplay() {
        if (!::sidebarView.isInitialized) return
        val tv = sidebarView.findViewById<TextView>(R.id.tvThermalInfo)
        val tempStr = if (lastTempC > 0f) String.format("%.1f°C", lastTempC) else "--°C"
        val batStr = if (lastBatteryPct >= 0) "$lastBatteryPct%" else "--%"
        tv?.text = "Suhu: $tempStr | Baterai: $batStr"
    }

    private fun setupFilterOverlay() {
        filterOverlayView = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(filterOverlayView, params)
    }

    private fun setupCrosshair() {
        crosshairView = TextView(this).apply {
            text = "+"
            textSize = 24f
            setTextColor(Color.GREEN)
            visibility = View.GONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        windowManager.addView(crosshairView, params)
    }

    private fun applyScreenFilter(color: Int) {
        filterOverlayView?.setBackgroundColor(color)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(thermalRunnable)
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
        restoreBrightness()
        if (::sidebarView.isInitialized) windowManager.removeView(sidebarView)
        filterOverlayView?.let { windowManager.removeView(it) }
        crosshairView?.let { windowManager.removeView(it) }
    }
}
