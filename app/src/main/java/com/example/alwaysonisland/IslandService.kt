package com.example.alwaysonisland

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class IslandService : Service() {

    companion object {
        const val ACTION_UPDATE_ISLAND = "com.example.alwaysonisland.UPDATE_ISLAND"
    }

    private lateinit var windowManager: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private lateinit var container: FrameLayout
    private lateinit var pillBackground: GradientDrawable
    private lateinit var contentLayout: LinearLayout
    private lateinit var iconView: ImageView
    private lateinit var labelView: TextView

    private val handler = Handler(Looper.getMainLooper())
    private var currentAnimator: ValueAnimator? = null
    private var lastRingerMode: Int = -1
    private var isExpanded = false

    private var idleWidthPx = 0
    private var idleHeightPx = 0
    private var idleRadiusPx = 0f
    private var expandedWidthPx = 0
    private var expandedHeightPx = 0
    private var yOffsetPx = 0
    private var xOffsetPx = 0
    private var rimStrokePx = 0

    private val collapseRunnable = Runnable {
        animatePill(expanded = false)
    }

    private val systemEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = intent.getIntExtra(
                        AudioManager.EXTRA_RINGER_MODE,
                        AudioManager.RINGER_MODE_NORMAL
                    )
                    if (lastRingerMode == -1) {
                        lastRingerMode = mode
                        return
                    }
                    if (mode != lastRingerMode) {
                        lastRingerMode = mode
                        showRingerPopup(mode)
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
                    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    showStatusPopup(
                        iconRes = android.R.drawable.ic_lock_idle_charging,
                        text = "Charging $pct%",
                        colorHex = "#30D158"
                    )
                }
            }
        }
    }

    private val configUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_UPDATE_ISLAND) {
                loadDimensionsFromPrefs()
                if (!isExpanded) applyIdleLayout()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        rimStrokePx = (1 * density).toInt().coerceAtLeast(1)

        loadDimensionsFromPrefs()

        // Subtle glass rim border so the pill feels like recessed hardware instead of a flat sticker
        pillBackground = GradientDrawable().apply {
            setColor(Color.BLACK)
            setStroke(rimStrokePx, Color.parseColor("#2BFFFFFF"))
            cornerRadius = idleRadiusPx
        }

        container = FrameLayout(this).apply {
            background = pillBackground
            isHapticFeedbackEnabled = true
            // iOS-style tactile squish + haptic on tap
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        v.animate().scaleX(1.06f).scaleY(1.08f).setDuration(110)
                            .setInterpolator(DecelerateInterpolator()).start()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                            .setInterpolator(OvershootInterpolator(2.0f)).start()
                        true
                    }
                    else -> false
                }
            }
        }

        iconView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                (20 * density).toInt(),
                (20 * density).toInt()
            )
        }

        labelView = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = (10 * density).toInt()
            }
        }

        contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = 0f
            visibility = View.GONE
            addView(iconView)
            addView(labelView)
        }

        container.addView(
            contentLayout,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        params = WindowManager.LayoutParams(
            idleWidthPx,
            idleHeightPx,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = xOffsetPx
            y = yOffsetPx
        }

        windowManager.addView(container, params)

        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        lastRingerMode = audioManager.ringerMode

        val sysFilter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        val updateFilter = IntentFilter(ACTION_UPDATE_ISLAND)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemEventReceiver, sysFilter, RECEIVER_NOT_EXPORTED)
            registerReceiver(configUpdateReceiver, updateFilter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(systemEventReceiver, sysFilter)
            registerReceiver(configUpdateReceiver, updateFilter)
        }
    }

    private fun loadDimensionsFromPrefs() {
        val prefs = getSharedPreferences("island_prefs", Context.MODE_PRIVATE)
        val density = resources.displayMetrics.density

        idleWidthPx = (prefs.getInt("width_dp", 105) * density).toInt()
        idleHeightPx = (prefs.getInt("height_dp", 32) * density).toInt()
        yOffsetPx = (prefs.getInt("y_offset_dp", 8) * density).toInt()
        xOffsetPx = (prefs.getInt("x_offset_dp", 0) * density).toInt()
        idleRadiusPx = prefs.getInt("corner_radius_dp", 16) * density

        expandedWidthPx = maxOf((230 * density).toInt(), idleWidthPx)
        expandedHeightPx = maxOf((46 * density).toInt(), idleHeightPx)
    }

    private fun applyIdleLayout() {
        params.width = idleWidthPx
        params.height = idleHeightPx
        params.x = xOffsetPx
        params.y = yOffsetPx
        pillBackground.cornerRadius = idleRadiusPx
        try {
            windowManager.updateViewLayout(container, params)
        } catch (_: IllegalArgumentException) {}
    }

    private fun showRingerPopup(mode: Int) {
        when (mode) {
            AudioManager.RINGER_MODE_SILENT ->
                showStatusPopup(R.drawable.ic_bell_off, "Silent", "#FF453A")
            AudioManager.RINGER_MODE_VIBRATE ->
                showStatusPopup(R.drawable.ic_vibrate, "Vibrate", "#FF9F0A")
            AudioManager.RINGER_MODE_NORMAL ->
                showStatusPopup(R.drawable.ic_bell, "Ring", "#FFFFFF")
        }
    }

    private fun showStatusPopup(iconRes: Int, text: String, colorHex: String) {
        iconView.setImageResource(iconRes)
        labelView.text = text
        labelView.setTextColor(Color.parseColor(colorHex))
        container.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        handler.removeCallbacks(collapseRunnable)
        animatePill(expanded = true)
        handler.postDelayed(collapseRunnable, 2600L)
    }

    private fun animatePill(expanded: Boolean) {
        isExpanded = expanded
        currentAnimator?.cancel()

        val startW = params.width
        val startH = params.height
        val startR = pillBackground.cornerRadius
        val endW = if (expanded) expandedWidthPx else idleWidthPx
        val endH = if (expanded) expandedHeightPx else idleHeightPx
        val endR = if (expanded) expandedHeightPx / 2f else idleRadiusPx

        if (expanded) contentLayout.visibility = View.VISIBLE

        currentAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (expanded) 420L else 300L
            interpolator = if (expanded) OvershootInterpolator(1.35f) else DecelerateInterpolator(1.6f)
            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                params.width = (startW + (endW - startW) * f).toInt()
                params.height = (startH + (endH - startH) * f).toInt()
                params.x = xOffsetPx
                params.y = yOffsetPx
                pillBackground.cornerRadius = startR + (endR - startR) * f
                contentLayout.alpha = if (expanded) ((f - 0.15f) / 0.85f).coerceIn(0f, 1f) else (1f - f * 1.4f).coerceIn(0f, 1f)

                try {
                    windowManager.updateViewLayout(container, params)
                } catch (_: IllegalArgumentException) {}

                if (!expanded && f >= 1f) contentLayout.visibility = View.GONE
            }
            start()
        }
    }

    private fun startForegroundNotification() {
        val channelId = "island_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Always-On Island",
                NotificationManager.IMPORTANCE_MIN
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
            .setContentTitle("Always-On Island Active")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()

        startForeground(1, notification)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(collapseRunnable)
        currentAnimator?.cancel()
        try { unregisterReceiver(systemEventReceiver) } catch (_: IllegalArgumentException) {}
        try { unregisterReceiver(configUpdateReceiver) } catch (_: IllegalArgumentException) {}
        try { windowManager.removeView(container) } catch (_: IllegalArgumentException) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
