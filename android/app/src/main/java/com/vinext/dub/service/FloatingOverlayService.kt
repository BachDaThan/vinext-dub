package com.vinext.dub.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import com.vinext.dub.R
import com.vinext.dub.core.DubPreferences
import com.vinext.dub.core.DubState
import kotlin.math.abs

/**
 * Floating translucent bubble with drag-and-drop edge snapping, single-tap scan toggle,
 * long-press/double-tap quick menu (speed, duck volume, OLED Black Screen).
 */
class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var prefs: DubPreferences

    private var bubbleView: View? = null
    private var menuView: View? = null
    private var oledView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var lastTapMs = 0L
    private var lastOledTapMs = 0L

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        prefs = DubPreferences(this)
        showBubble()
    }

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    private fun showBubble() {
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.overlay_bubble, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 320
        }

        val icon = view.findViewById<ImageView>(R.id.ivBubbleIcon)
        // Start paused by default so home screen text is not read immediately
        icon.setImageResource(
            if (DubState.state.value.isScanningActive) R.drawable.ic_dub else R.drawable.ic_stop
        )
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) {
                        moved = true
                    }
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(view, params)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMs < 280L) {
                            toggleMenu()
                        } else {
                            toggleScan(icon)
                        }
                        lastTapMs = now
                    }
                    true
                }

                else -> false
            }
        }

        view.setOnLongClickListener {
            toggleMenu()
            true
        }

        windowManager.addView(view, params)
        bubbleView = view
        bubbleParams = params
    }

    private fun toggleScan(icon: ImageView) {
        startService(
            Intent(this, DubbingForegroundService::class.java).apply {
                action = DubbingForegroundService.ACTION_TOGGLE_SCAN
            }
        )
        val activeNow = !DubState.state.value.isScanningActive
        icon.setImageResource(if (activeNow) R.drawable.ic_dub else R.drawable.ic_stop)
    }

    @SuppressLint("InflateParams")
    private fun toggleMenu() {
        if (menuView != null) {
            removeViewSafe(menuView)
            menuView = null
            return
        }

        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.overlay_menu, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        val tvSpeed = view.findViewById<TextView>(R.id.tvSpeedValue)
        val seekSpeed = view.findViewById<SeekBar>(R.id.seekSpeed)
        val tvDuck = view.findViewById<TextView>(R.id.tvDuckValue)
        val seekDuck = view.findViewById<SeekBar>(R.id.seekDuck)
        val btnOled = view.findViewById<Button>(R.id.btnOledBlack)
        val btnClose = view.findViewById<Button>(R.id.btnCloseMenu)
        val btnStopService = view.findViewById<Button>(R.id.btnStopService)

        val currentSpeedPct = ((prefs.speechRate - 0.6f) / 1.4f * 100f).toInt().coerceIn(0, 100)
        seekSpeed.progress = currentSpeedPct
        tvSpeed.text = String.format("%.2fx", prefs.speechRate)
        seekSpeed.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val rate = 0.6f + (progress / 100f) * 1.4f
                prefs.speechRate = rate
                tvSpeed.text = String.format("%.2fx", rate)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val currentDuckPct = (prefs.duckVolumeRatio * 100f).toInt().coerceIn(5, 100)
        seekDuck.progress = currentDuckPct
        tvDuck.text = "$currentDuckPct%"
        seekDuck.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val ratio = (progress.coerceAtLeast(5)) / 100f
                prefs.duckVolumeRatio = ratio
                tvDuck.text = "${progress.coerceAtLeast(5)}%"
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        btnOled.setOnClickListener {
            toggleMenu()
            showOledBlackScreen()
        }

        btnClose.setOnClickListener {
            toggleMenu()
        }

        btnStopService.setOnClickListener {
            startService(
                Intent(this, DubbingForegroundService::class.java).apply {
                    action = DubbingForegroundService.ACTION_STOP
                }
            )
            stopSelf()
        }

        windowManager.addView(view, params)
        menuView = view
    }

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    private fun showOledBlackScreen() {
        if (oledView != null) return
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.overlay_oled_black, null)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
            PixelFormat.OPAQUE
        )

        // Double-tap anywhere on the black screen to unlock
        view.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                val now = System.currentTimeMillis()
                if (now - lastOledTapMs < 350L) {
                    hideOledBlackScreen()
                }
                lastOledTapMs = now
            }
            true
        }

        windowManager.addView(view, params)
        oledView = view
        DubState.update { it.copy(isOledBlackScreen = true) }
    }

    private fun hideOledBlackScreen() {
        removeViewSafe(oledView)
        oledView = null
        DubState.update { it.copy(isOledBlackScreen = false) }
    }

    private fun removeViewSafe(view: View?) {
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (_: Throwable) {
            }
        }
    }

    override fun onDestroy() {
        removeViewSafe(oledView)
        oledView = null
        removeViewSafe(menuView)
        menuView = null
        removeViewSafe(bubbleView)
        bubbleView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
