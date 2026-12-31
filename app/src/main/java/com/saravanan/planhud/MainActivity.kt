package com.saravanan.planhud

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var permissionStatus: TextView
    private lateinit var serviceStatus: TextView
    private lateinit var syncStatusText: TextView
    private lateinit var urlInput: EditText
    private lateinit var secretInput: EditText
    private lateinit var showSecretBtn: Button
    private lateinit var btnTest: Button

    private var secretVisible = false
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#F8FAFC")
        setContentView(buildUi())
        loadSavedFields()
        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun cardBg(colorHex: String, radiusDp: Int, strokeHex: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeHex != null) {
                setStroke(dp(1), Color.parseColor(strokeHex))
            }
        }
    }

    private fun makeButton(label: String, bgHex: String, textHex: String, strokeHex: String? = null): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.parseColor(textHex))
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = cardBg(bgHex, 14, strokeHex)
            setPadding(dp(18), dp(13), dp(18), dp(13))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
        }
    }

    private fun makeLabel(textValue: String): TextView {
        return TextView(this).apply {
            text = textValue
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, dp(10), 0, dp(4))
        }
    }

    private fun buildUi(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(36))
        }

        val badge = TextView(this).apply {
            text = "GOOGLE TASKS CONNECTED • V2"
            textSize = 11f
            letterSpacing = 0.08f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#2563EB"))
            background = cardBg("#DBEAFE", 999)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val title = TextView(this).apply {
            text = "Plan & Progress HUD"
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(0, dp(14), 0, dp(6))
        }

        val subtitle = TextView(this).apply {
            text = "Paste your private Google Tasks bridge link once, then tap Launch to keep your floating PLAN button over other apps."
            textSize = 14f
            setTextColor(Color.parseColor("#475569"))
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, 0, dp(18))
        }

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#FFFFFF", 18, "#E2E8F0")
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }

        permissionStatus = TextView(this).apply {
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, 0, 0, dp(4))
        }

        serviceStatus = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#64748B"))
        }

        statusCard.addView(permissionStatus)
        statusCard.addView(serviceStatus)

        val syncCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#FFFFFF", 18, "#E2E8F0")
            setPadding(dp(16), dp(14), dp(16), dp(16))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(16)
            }
        }

        val syncHeader = TextView(this).apply {
            text = "Step 1: Connect Google Tasks"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
        }

        val syncSub = TextView(this).apply {
            text = "Saved only inside your phone. Sent directly to your own Google script."
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, dp(2), 0, dp(4))
        }

        urlInput = EditText(this).apply {
            hint = "https://script.google.com/macros/s/.../exec"
            textSize = 13f
            setTextColor(Color.parseColor("#0F172A"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            background = cardBg("#F8FAFC", 10, "#CBD5E1")
            setPadding(dp(12), dp(10), dp(12), dp(10))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            maxLines = 3
        }

        val secretRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        secretInput = EditText(this).apply {
            hint = "Enter your secret word"
            textSize = 13f
            setTextColor(Color.parseColor("#0F172A"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            background = cardBg("#F8FAFC", 10, "#CBD5E1")
            setPadding(dp(12), dp(10), dp(12), dp(10))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        showSecretBtn = Button(this).apply {
            text = "Show"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.parseColor("#334155"))
            background = cardBg("#E2E8F0", 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = dp(8)
            }
            setOnClickListener { toggleSecretVisibility() }
        }

        secretRow.addView(secretInput)
        secretRow.addView(showSecretBtn)

        btnTest = makeButton("Save & Test Connection", "#0F766E", "#FFFFFF").apply {
            setOnClickListener { saveAndTestConnection() }
        }

        syncStatusText = TextView(this).apply {
            text = "Not connected yet."
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, dp(10), 0, 0)
            setLineSpacing(dp(2).toFloat(), 1f)
        }

        val btnClear = Button(this).apply {
            text = "Disconnect / Clear Saved Link"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
            background = cardBg("#F1F5F9", 10)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
            }
            setOnClickListener {
                BridgeClient.clearConfig(this@MainActivity)
                urlInput.setText("")
                secretInput.setText("")
                syncStatusText.text = "Cleared saved bridge details."
                syncStatusText.setTextColor(Color.parseColor("#64748B"))
            }
        }

        syncCard.addView(syncHeader)
        syncCard.addView(syncSub)
        syncCard.addView(makeLabel("Bridge Link (ends in /exec)"))
        syncCard.addView(urlInput)
        syncCard.addView(makeLabel("Secret Word"))
        syncCard.addView(secretRow)
        syncCard.addView(btnTest)
        syncCard.addView(syncStatusText)
        syncCard.addView(btnClear)

        val launchHeader = TextView(this).apply {
            text = "Step 2: Turn On Floating Button"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(0, dp(22), 0, dp(2))
        }

        val btnPermission = makeButton("Allow Display Over Other Apps", "#EFF6FF", "#1D4ED8", "#BFDBFE").apply {
            setOnClickListener { openOverlayPermissionSettings() }
        }

        val btnStart = makeButton("Launch Floating Plan Button", "#2563EB", "#FFFFFF").apply {
            setOnClickListener { startOverlay() }
        }

        val btnStop = makeButton("Hide / Stop Floating Button", "#FFFFFF", "#B91C1C", "#FECACA").apply {
            setOnClickListener { stopOverlay() }
        }

        val tipsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg("#FFFFFF", 18, "#E2E8F0")
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(20)
            }
        }

        val tipsTitle = TextView(this).apply {
            text = "Quick tips"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(0, 0, 0, dp(6))
        }

        val tipsBody = TextView(this).apply {
            text = "• Tap the blue PLAN orb anytime to open your live Google Tasks.\n" +
                "• Drag the orb to snap it to the left or right edge.\n" +
                "• Tap 'Add a quick task...' (or KB OFF) when you want to type inside the floating card.\n" +
                "• When you ask Gemini to add a Google Task in chat, tap the orb (or Sync) to see it."
            textSize = 13f
            setTextColor(Color.parseColor("#475569"))
            setLineSpacing(dp(4).toFloat(), 1f)
        }

        tipsCard.addView(tipsTitle)
        tipsCard.addView(tipsBody)

        root.addView(badge)
        root.addView(title)
        root.addView(subtitle)
        root.addView(statusCard)
        root.addView(syncCard)
        root.addView(launchHeader)
        root.addView(btnPermission)
        root.addView(btnStart)
        root.addView(btnStop)
        root.addView(tipsCard)

        scroll.addView(root)
        return scroll
    }

    private fun loadSavedFields() {
        val cfg = BridgeClient.loadConfig(this)
        if (cfg.url.isNotEmpty()) urlInput.setText(cfg.url)
        if (cfg.secret.isNotEmpty()) secretInput.setText(cfg.secret)
        if (cfg.isReady) {
            syncStatusText.text = "Bridge details saved. Tap 'Save & Test Connection' to verify."
            syncStatusText.setTextColor(Color.parseColor("#0F766E"))
        }
    }

    private fun toggleSecretVisibility() {
        secretVisible = !secretVisible
        val pos = secretInput.selectionEnd.coerceAtLeast(0)
        secretInput.inputType = if (secretVisible) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        secretInput.setSelection(pos.coerceAtMost(secretInput.text.length))
        showSecretBtn.text = if (secretVisible) "Hide" else "Show"
    }

    private fun saveAndTestConnection() {
        val url = urlInput.text.toString().trim()
        val secret = secretInput.text.toString().trim()

        val urlErr = BridgeClient.validateUrl(url)
        if (urlErr != null) {
            syncStatusText.text = urlErr
            syncStatusText.setTextColor(Color.parseColor("#B91C1C"))
            return
        }
        if (secret.isEmpty()) {
            syncStatusText.text = "Please enter your secret word."
            syncStatusText.setTextColor(Color.parseColor("#B91C1C"))
            return
        }

        BridgeClient.saveConfig(this, url, secret)
        btnTest.isEnabled = false
        syncStatusText.text = "Testing connection to Google Tasks..."
        syncStatusText.setTextColor(Color.parseColor("#2563EB"))

        val cfg = BridgeClient.Config(url, secret)
        executor.execute {
            val res = BridgeClient.fetchTasks(cfg)
            mainHandler.post {
                btnTest.isEnabled = true
                if (res.ok) {
                    val count = try {
                        JSONObject(res.payload).optJSONArray("tasks")?.length() ?: 0
                    } catch (_: Exception) { 0 }
                    syncStatusText.text = "Connected! Found $count task(s) in Google Tasks."
                    syncStatusText.setTextColor(Color.parseColor("#15803D"))
                    Toast.makeText(this, "Google Tasks connected!", Toast.LENGTH_SHORT).show()
                } else {
                    syncStatusText.text = "Could not connect: ${res.payload}"
                    syncStatusText.setTextColor(Color.parseColor("#B91C1C"))
                }
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun openOverlayPermissionSettings() {
        if (Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Overlay permission already allowed.", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            startActivity(fallback)
        }
    }

    private fun startOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Please allow 'Display over other apps' first.",
                Toast.LENGTH_LONG
            ).show()
            openOverlayPermissionSettings()
            return
        }
        val intent = Intent(this, FloatingHudService::class.java)
        ContextCompat.startForegroundService(this, intent)
        refreshStatus()
        Toast.makeText(this, "Floating Plan button started!", Toast.LENGTH_SHORT).show()
        moveTaskToBack(true)
    }

    private fun stopOverlay() {
        stopService(Intent(this, FloatingHudService::class.java))
        refreshStatus()
        Toast.makeText(this, "Floating Plan button stopped.", Toast.LENGTH_SHORT).show()
    }

    private fun refreshStatus() {
        val hasOverlay = Settings.canDrawOverlays(this)
        if (hasOverlay) {
            permissionStatus.text = "Overlay Permission: Allowed"
            permissionStatus.setTextColor(Color.parseColor("#15803D"))
        } else {
            permissionStatus.text = "Overlay Permission: Required"
            permissionStatus.setTextColor(Color.parseColor("#B45309"))
        }

        serviceStatus.text = if (FloatingHudService.isRunning) {
            "Floating Orb: Active on screen"
        } else {
            "Floating Orb: Stopped"
        }
    }
}
