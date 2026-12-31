package com.beyondmarks.cameraprompter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat

class PrompterOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var tvStaticSpot: TextView? = null
    private var svPrompter: ScrollView? = null
    private var tvPrompterText: TextView? = null
    private var btnPlayPause: Button? = null

    private var isPlaying = true
    private var isStaticMode = true
    private var scrollSpeed = 3
    private var scrollAccumulator = 0f

    private var chunks: List<String> = emptyList()
    private var chunkIndex = 0

    private val handler = Handler(Looper.getMainLooper())

    private val scrollRunnable = object : Runnable {
        override fun run() {
            if (!isStaticMode && isPlaying && scrollSpeed > 0) {
                scrollAccumulator += scrollSpeed * 0.45f
                if (scrollAccumulator >= 1f) {
                    val px = scrollAccumulator.toInt()
                    scrollAccumulator -= px
                    svPrompter?.smoothScrollBy(0, px)
                }
            }
            handler.postDelayed(this, 32L)
        }
    }

    private val staticStepRunnable = object : Runnable {
        override fun run() {
            if (isStaticMode && isPlaying && chunks.isNotEmpty()) {
                if (chunkIndex < chunks.size - 1) {
                    chunkIndex++
                    tvStaticSpot?.text = chunks[chunkIndex]
                } else {
                    isPlaying = false
                    btnPlayPause?.text = "Play"
                }
            }
            val intervalMs = (1500L - (scrollSpeed.coerceIn(1, 10) * 110L)).coerceAtLeast(350L)
            handler.postDelayed(this, intervalMs)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startForegroundNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val script = intent?.getStringExtra("script").orEmpty()
        val fontSize = intent?.getIntExtra("fontSize", 16) ?: 16
        scrollSpeed = (intent?.getIntExtra("speed", 3) ?: 3).coerceAtLeast(1)
        val topOffsetDp = intent?.getIntExtra("topOffsetDp", 8) ?: 8
        val opacityPct = intent?.getIntExtra("opacityPct", 85) ?: 85
        isStaticMode = intent?.getBooleanExtra("staticMode", true) ?: true

        if (overlayView == null) {
            createOverlay(topOffsetDp)
        } else {
            layoutParams?.y = dpToPx(topOffsetDp)
            windowManager.updateViewLayout(overlayView, layoutParams)
        }

        chunks = buildChunks(script, wordsPerChunk = 3)
        chunkIndex = 0

        if (isStaticMode) {
            tvStaticSpot?.visibility = View.VISIBLE
            svPrompter?.visibility = View.GONE
            tvStaticSpot?.textSize = fontSize.toFloat()
            tvStaticSpot?.text = chunks.firstOrNull().orEmpty()
        } else {
            tvStaticSpot?.visibility = View.GONE
            svPrompter?.visibility = View.VISIBLE
            tvPrompterText?.text = script
            tvPrompterText?.textSize = fontSize.toFloat()
            svPrompter?.scrollTo(0, 0)
        }

        val alpha = ((opacityPct.coerceIn(25, 100) / 100f) * 255).toInt()
        overlayView?.findViewById<LinearLayout>(R.id.overlayRoot)
            ?.setBackgroundColor(Color.argb(alpha, 11, 15, 23))

        isPlaying = true
        btnPlayPause?.text = "Pause"
        handler.removeCallbacks(scrollRunnable)
        handler.removeCallbacks(staticStepRunnable)
        if (isStaticMode) {
            val initialDelay = (1500L - (scrollSpeed.coerceIn(1, 10) * 110L)).coerceAtLeast(350L)
            handler.postDelayed(staticStepRunnable, initialDelay)
        } else {
            handler.post(scrollRunnable)
        }

        return START_STICKY
    }

    private fun buildChunks(script: String, wordsPerChunk: Int): List<String> {
        val words = script.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        return words.chunked(wordsPerChunk).map { it.joinToString(" ") }
    }

    private fun createOverlay(topOffsetDp: Int) {
        overlayView = LayoutInflater.from(this).inflate(R.layout.overlay_prompter, null)
        tvStaticSpot = overlayView?.findViewById(R.id.tvStaticSpot)
        svPrompter = overlayView?.findViewById(R.id.svPrompter)
        tvPrompterText = overlayView?.findViewById(R.id.tvPrompterText)
        btnPlayPause = overlayView?.findViewById(R.id.btnPlayPause)

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        layoutParams = WindowManager.LayoutParams(
            dpToPx(190),
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dpToPx(topOffsetDp)
        }

        btnPlayPause?.setOnClickListener {
            if (isStaticMode && chunkIndex >= chunks.size - 1 && !isPlaying) {
                chunkIndex = 0
                tvStaticSpot?.text = chunks.firstOrNull().orEmpty()
            }
            isPlaying = !isPlaying
            btnPlayPause?.text = if (isPlaying) "Pause" else "Play"
        }

        overlayView?.findViewById<Button>(R.id.btnPrev)?.setOnClickListener {
            if (isStaticMode && chunks.isNotEmpty()) {
                chunkIndex = (chunkIndex - 1).coerceAtLeast(0)
                tvStaticSpot?.text = chunks[chunkIndex]
            } else {
                svPrompter?.smoothScrollBy(0, -dpToPx(24))
            }
        }

        overlayView?.findViewById<Button>(R.id.btnNext)?.setOnClickListener {
            if (isStaticMode && chunks.isNotEmpty()) {
                chunkIndex = (chunkIndex + 1).coerceAtMost(chunks.size - 1)
                tvStaticSpot?.text = chunks[chunkIndex]
            } else {
                svPrompter?.smoothScrollBy(0, dpToPx(24))
            }
        }

        overlayView?.findViewById<Button>(R.id.btnSlower)?.setOnClickListener {
            scrollSpeed = (scrollSpeed - 1).coerceAtLeast(1)
        }

        overlayView?.findViewById<Button>(R.id.btnFaster)?.setOnClickListener {
            scrollSpeed = (scrollSpeed + 1).coerceAtMost(10)
        }

        overlayView?.findViewById<Button>(R.id.btnClose)?.setOnClickListener {
            stopSelf()
        }

        // Allow dragging to align directly under your front camera lens
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        overlayView?.findViewById<LinearLayout>(R.id.overlayRoot)?.setOnTouchListener { _, event ->
            val lp = layoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = initialX + (event.rawX - touchX).toInt()
                    lp.y = initialY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(overlayView, lp)
                    true
                }
                else -> false
            }
        }

        windowManager.addView(overlayView, layoutParams)
    }

    private fun startForegroundNotification() {
        val channelId = "camera_prompter_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "CameraPrompter Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("CameraPrompter Active")
            .setContentText("Static eye mode under front camera")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()

        startForeground(101, notification)
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    override fun onDestroy() {
        handler.removeCallbacks(scrollRunnable)
        handler.removeCallbacks(staticStepRunnable)
        overlayView?.let { windowManager.removeView(it) }
        overlayView = null
        super.onDestroy()
    }
}
