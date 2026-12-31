package com.saravanan.planhud

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.util.concurrent.Executors
import kotlin.math.abs

class FloatingHudService : Service() {

    companion object {
        const val CHANNEL_ID = "plan_hud_overlay_channel"
        const val NOTIFICATION_ID = 4201
        const val ACTION_STOP = "com.saravanan.planhud.ACTION_STOP"
        @Volatile
        var isRunning: Boolean = false
    }

    private lateinit var windowManager: WindowManager
    private lateinit var orbParams: WindowManager.LayoutParams
    private lateinit var panelParams: WindowManager.LayoutParams

    private var orbView: View? = null
    private var panelView: View? = null
    private var hudWebView: WebView? = null
    private var kbToggleBtn: TextView? = null

    private var isPanelOpen = false
    private var isPanelFocusable = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        startAsForeground()
        createOrb()
        createPanel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        ioExecutor.shutdownNow()
        try {
            orbView?.let { if (it.isAttachedToWindow) windowManager.removeView(it) }
        } catch (_: IllegalArgumentException) { }
        try {
            panelView?.let { if (it.isAttachedToWindow) windowManager.removeView(it) }
        } catch (_: IllegalArgumentException) { }
        try {
            hudWebView?.destroy()
        } catch (_: Exception) { }
        orbView = null
        panelView = null
        hudWebView = null
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun jsString(value: String): String {
        return JSONObject.quote(value)
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
    }

    private fun evalJs(script: String) {
        mainHandler.post {
            hudWebView?.evaluateJavascript(script, null)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Floating Plan Button",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the floating Plan & Progress button available over other apps."
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FloatingHudService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_plan)
            .setContentTitle("Plan HUD is floating")
            .setContentText("Tap the Plan orb to view live Google Tasks")
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createOrb() {
        val metrics = resources.displayMetrics
        val orbSize = dp(58)

        orbParams = WindowManager.LayoutParams(
            orbSize,
            orbSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = metrics.widthPixels - orbSize - dp(12)
            y = (metrics.heightPixels * 0.38f).toInt()
        }

        val orbContainer = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#2563EB"), Color.parseColor("#0EA5E9"))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.parseColor("#FFFFFF"))
            }
            elevation = dp(10).toFloat()
        }

        val orbLabel = TextView(this).apply {
            text = "PLAN"
            textSize = 11f
            letterSpacing = 0.06f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        orbContainer.addView(
            orbLabel,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false
        val touchSlop = dp(8)

        orbContainer.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = orbParams.x
                    startY = orbParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isDragging = false
                    view.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        isDragging = true
                    }
                    if (isDragging) {
                        val maxX = metrics.widthPixels - orbSize
                        val maxY = metrics.heightPixels - orbSize - dp(36)
                        orbParams.x = (startX + dx).coerceIn(0, maxX)
                        orbParams.y = (startY + dy).coerceIn(dp(24), maxY)
                        windowManager.updateViewLayout(view, orbParams)
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                    if (!isDragging) {
                        togglePanel()
                    } else {
                        val snapRight = orbParams.x + orbSize / 2 >= metrics.widthPixels / 2
                        orbParams.x = if (snapRight) {
                            metrics.widthPixels - orbSize - dp(10)
                        } else {
                            dp(10)
                        }
                        windowManager.updateViewLayout(view, orbParams)
                    }
                    true
                }

                else -> false
            }
        }

        orbView = orbContainer
        windowManager.addView(orbContainer, orbParams)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createPanel() {
        val metrics = resources.displayMetrics
        val panelWidth = (metrics.widthPixels * 0.92f).toInt()
        val panelHeight = (metrics.heightPixels * 0.70f).toInt()

        panelParams = WindowManager.LayoutParams(
            panelWidth,
            panelHeight,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F7FFFFFF"))
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), Color.parseColor("#CBD5E1"))
            }
            elevation = dp(18).toFloat()
            clipToOutline = true
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F1F5F9"))
                cornerRadii = floatArrayOf(
                    dp(22).toFloat(), dp(22).toFloat(),
                    dp(22).toFloat(), dp(22).toFloat(),
                    0f, 0f, 0f, 0f
                )
            }
        }

        val titleView = TextView(this).apply {
            text = "Plan & Progress"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val syncBtn = TextView(this).apply {
            text = "Sync"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#1D4ED8"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#DBEAFE"))
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = dp(6)
            }
            setOnClickListener { evalJs("if (window.refreshFromBridge) window.refreshFromBridge();") }
        }

        val kbBtn = TextView(this).apply {
            text = "KB OFF"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#475569"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E2E8F0"))
                cornerRadius = dp(10).toFloat()
            }
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener { setPanelFocusable(!isPanelFocusable) }
        }
        kbToggleBtn = kbBtn

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#334155"))
            setPadding(dp(12), dp(4), dp(8), dp(4))
            setOnClickListener { hidePanel() }
        }

        header.addView(titleView)
        header.addView(syncBtn)
        header.addView(kbBtn)
        header.addView(closeBtn)

        val webView = WebView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
            addJavascriptInterface(HudBridge(), "AndroidBridge")
            loadUrl("file:///android_asset/index.html")
        }
        hudWebView = webView

        card.addView(header)
        card.addView(
            webView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        panelView = card
    }

    private fun togglePanel() {
        if (isPanelOpen) hidePanel() else showPanel()
    }

    private fun showPanel() {
        val view = panelView ?: return
        if (isPanelOpen) return
        view.alpha = 0f
        view.scaleX = 0.90f
        view.scaleY = 0.90f
        windowManager.addView(view, panelParams)
        isPanelOpen = true
        view.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .start()
        evalJs("if (window.refreshFromBridge) window.refreshFromBridge();")
    }

    private fun hidePanel() {
        val view = panelView ?: return
        if (!isPanelOpen) return
        setPanelFocusable(false)
        view.animate()
            .alpha(0f)
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(140)
            .withEndAction {
                try {
                    if (view.isAttachedToWindow) {
                        windowManager.removeView(view)
                    }
                } catch (_: IllegalArgumentException) { }
                isPanelOpen = false
            }
            .start()
    }

    private fun setPanelFocusable(focusable: Boolean) {
        val view = panelView ?: return
        isPanelFocusable = focusable
        panelParams.flags = if (focusable) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        }
        if (isPanelOpen && view.isAttachedToWindow) {
            windowManager.updateViewLayout(view, panelParams)
        }
        kbToggleBtn?.apply {
            text = if (focusable) "KB ON" else "KB OFF"
            setTextColor(Color.parseColor(if (focusable) "#1D4ED8" else "#475569"))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(if (focusable) "#DBEAFE" else "#E2E8F0"))
                cornerRadius = dp(10).toFloat()
            }
        }
        if (!focusable) {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            view.windowToken?.let { imm.hideSoftInputFromWindow(it, 0) }
        }
    }

    inner class HudBridge {
        @JavascriptInterface
        fun isConfigured(): Boolean {
            return BridgeClient.loadConfig(this@FloatingHudService).isReady
        }

        @JavascriptInterface
        fun syncTasks() {
            val cfg = BridgeClient.loadConfig(this@FloatingHudService)
            if (!cfg.isReady) {
                evalJs("if (window.onBridgeSync) window.onBridgeSync(false, ${jsString("NOT_CONFIGURED")});")
                return
            }
            ioExecutor.execute {
                val res = BridgeClient.fetchTasks(cfg)
                evalJs("if (window.onBridgeSync) window.onBridgeSync(${res.ok}, ${jsString(res.payload)});")
            }
        }

        @JavascriptInterface
        fun addTask(title: String, notes: String, reqId: String) {
            val cfg = BridgeClient.loadConfig(this@FloatingHudService)
            if (!cfg.isReady) {
                evalJs("if (window.onBridgeAction) window.onBridgeAction(${jsString(reqId)}, false, ${jsString("NOT_CONFIGURED")});")
                return
            }
            ioExecutor.execute {
                val body = JSONObject()
                    .put("action", "add")
                    .put("title", title)
                    .put("notes", notes)
                val res = BridgeClient.postAction(cfg, body)
                evalJs("if (window.onBridgeAction) window.onBridgeAction(${jsString(reqId)}, ${res.ok}, ${jsString(res.payload)});")
            }
        }

        @JavascriptInterface
        fun toggleTask(listId: String, taskId: String, done: Boolean, reqId: String) {
            val cfg = BridgeClient.loadConfig(this@FloatingHudService)
            if (!cfg.isReady) {
                evalJs("if (window.onBridgeAction) window.onBridgeAction(${jsString(reqId)}, false, ${jsString("NOT_CONFIGURED")});")
                return
            }
            ioExecutor.execute {
                val body = JSONObject()
                    .put("action", "toggle")
                    .put("listId", listId)
                    .put("taskId", taskId)
                    .put("done", done)
                val res = BridgeClient.postAction(cfg, body)
                evalJs("if (window.onBridgeAction) window.onBridgeAction(${jsString(reqId)}, ${res.ok}, ${jsString(res.payload)});")
            }
        }

        @JavascriptInterface
        fun deleteTask(listId: String, taskId: String, reqId: String) {
            val cfg = BridgeClient.loadConfig(this@FloatingHudService)
            if (!cfg.isReady) {
                evalJs("if (window.onBridgeAction) window.onBridgeAction(${jsString(reqId)}, false, ${jsString("NOT_CONFIGURED")});")
                return
            }
            ioExecutor.execute {
                val body = JSONObject()
                    .put("action", "delete")
                    .put("listId", listId)
                    .put("taskId", taskId)
                val res = BridgeClient.postAction(cfg, body)
                evalJs("if (window.onBridgeAction) window.onBridgeAction(${jsString(reqId)}, ${res.ok}, ${jsString(res.payload)});")
            }
        }

        @JavascriptInterface
        fun openSettings() {
            mainHandler.post {
                hidePanel()
                val intent = Intent(this@FloatingHudService, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
            }
        }

        @JavascriptInterface
        fun closeHud() {
            mainHandler.post { hidePanel() }
        }

        @JavascriptInterface
        fun setFocusable(enable: Boolean) {
            mainHandler.post { setPanelFocusable(enable) }
        }
    }
}
