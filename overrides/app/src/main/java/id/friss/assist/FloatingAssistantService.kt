package id.friss.assist

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class FloatingAssistantService : Service() {
    private lateinit var windowManager: WindowManager
    private var bubble: ImageView? = null
    private var panel: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var chatMessages: LinearLayout? = null
    private var chatScroll: ScrollView? = null
    private var composer: EditText? = null
    private var panelWidth = 300
    private var panelHeight = 440
    private var opacity = 88
    private var bubbleSize = 58
    private val prefs by lazy { getSharedPreferences("friss_settings", MODE_PRIVATE) }
    private val appPrefs by lazy { getSharedPreferences("friss_ai", MODE_PRIVATE) }
    private val worker = Executors.newSingleThreadExecutor()
    private val blue = 0xFF176FE8.toInt()
    private val navy = 0xFF10233D.toInt()
    private val ink = 0xFF172943.toInt()
    private val muted = 0xFF7B8BA2.toInt()
    private val pale = 0xFFF1F6FD.toInt()
    private val apiBase = "https://frisbotapk.edgeone.dev/control-panel/api"

    override fun onCreate() {
        super.onCreate()
        createNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        opacity = prefs.getInt("bubble_opacity", 88).coerceIn(35, 100)
        bubbleSize = prefs.getInt("bubble_size", 58).coerceIn(42, 92)
        panelWidth = prefs.getInt("panel_width", 300).coerceIn(260, 360)
        panelHeight = prefs.getInt("panel_height", 440).coerceIn(340, 560)
        if (Settings.canDrawOverlays(this)) showBubble() else stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    private fun createNotification() {
        val id = "friss_assist_running"
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(id, "FRISS ASSIST", NotificationManager.IMPORTANCE_LOW))
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, id) else Notification.Builder(this)
        startForeground(41, builder.setContentTitle("FRISS Assist aktif")
            .setContentText("Jendela AI mengambang siap digunakan")
            .setSmallIcon(android.R.drawable.ic_menu_view).build())
    }

    private fun overlayType() = if (Build.VERSION.SDK_INT >= 26)
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun showBubble() {
        if (bubble != null) return
        val view = ImageView(this).apply {
            setImageResource(R.drawable.ic_friss_robot)
            setPadding(dp(9), dp(9), dp(9), dp(9))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(navy); setStroke(dp(2), 0xFF6DBBFF.toInt()) }
            alpha = opacity / 100f; elevation = dp(10).toFloat()
            contentDescription = "Buka FRISS Assist"
            setOnClickListener { togglePanel() }
            setOnTouchListener(BubbleDragListener())
        }
        val lp = WindowManager.LayoutParams(dp(bubbleSize), dp(bubbleSize), overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt("bubble_x", dp(18)); y = prefs.getInt("bubble_y", dp(180))
        }
        bubble = view; bubbleParams = lp
        windowManager.addView(view, lp)
    }

    private fun togglePanel() {
        if (panel != null) { removePanel(); return }
        showChatPanel()
    }

    private fun showChatPanel() {
        if (panel != null) return
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), dp(10), dp(11), dp(10))
            background = GradientDrawable().apply {
                setColor(0xFFFBFDFF.toInt()); cornerRadius = dp(22).toFloat()
                setStroke(dp(1), 0xFFD9E7F8.toInt())
            }
            elevation = dp(16).toFloat()
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(2), dp(1), dp(1), dp(8)) }
        header.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_friss_robot)
            background = bg(0xFFEAF3FF.toInt(), 10); setPadding(dp(4), dp(4), dp(4), dp(4))
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, 0, 0) }
        titleBox.addView(label("FRISS AI", 14f, navy, true))
        titleBox.addView(label("Assistant aktif", 10f, muted))
        header.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(headerButton("−") { resizePanel(false) })
        header.addView(headerButton("＋") { resizePanel(true) })
        header.addView(headerButton("⌄") { removePanel() })
        header.addView(headerButton("⋯") { showControls() })
        titleBox.setOnTouchListener(PanelDragListener())
        header.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(1), dp(1)) })
        root.addView(header)

        val divider = View(this).apply { setBackgroundColor(0xFFE9EFF7.toInt()) }
        root.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))

        val sc = ScrollView(this).apply { isFillViewport = true; overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS }
        val stack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(5), dp(9), dp(5), dp(9)) }
        sc.addView(stack)
        chatScroll = sc; chatMessages = stack
        root.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0) }
        val tools = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        tools.addView(label("Lens", 11f, blue, true).apply {
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnClickListener {
                removePanel()
                Handler(Looper.getMainLooper()).postDelayed({
                    AccessibilityCaptureService.requestCapture(this@FloatingAssistantService)
                }, 350)
            }
        })
        tools.addView(label("Geser header untuk pindahkan", 10f, muted).apply { gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL }, LinearLayout.LayoutParams(0, -2, 1f))
        bottom.addView(tools)
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(9), dp(4), dp(4), dp(4)); background = bg(pale, 18) }
        val edit = EditText(this).apply {
            hint = "Tulis pesan…"; textSize = 13f; setTextColor(ink); setHintTextColor(0xFF91A0B4.toInt())
            background = null; minHeight = dp(42); maxLines = 4; setPadding(dp(5), dp(7), dp(5), dp(7))
        }
        composer = edit
        bar.addView(edit, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(label("↑", 21f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = bg(blue, 14); setOnClickListener { sendFloatingMessage() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        bottom.addView(bar); root.addView(bottom)

        val lp = WindowManager.LayoutParams(dp(panelWidth), dp(panelHeight), overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            val defaultX = (bubbleParams?.x ?: dp(18)).coerceIn(0, maxOf(0, resources.displayMetrics.widthPixels - dp(panelWidth)))
            val defaultY = ((bubbleParams?.y ?: dp(180)) + dp(68)).coerceIn(0, maxOf(0, resources.displayMetrics.heightPixels - dp(panelHeight) - dp(40)))
            x = prefs.getInt("panel_x", defaultX).coerceIn(0, maxOf(0, resources.displayMetrics.widthPixels - dp(panelWidth)))
            y = prefs.getInt("panel_y", defaultY).coerceIn(0, maxOf(0, resources.displayMetrics.heightPixels - dp(panelHeight) - dp(40)))
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        panel = root; panelParams = lp
        try {
            windowManager.addView(root, lp)
            restoreFloatingMessages()
        } catch (_: Exception) { panel = null; panelParams = null }
    }

    private fun headerButton(value: String, action: () -> Unit) = TextView(this).apply {
        text = value; textSize = 17f; gravity = Gravity.CENTER; setTextColor(ink)
        background = bg(0xFFEAF2FF.toInt(), 10)
        layoutParams = LinearLayout.LayoutParams(dp(31), dp(31)).apply { leftMargin = dp(4) }
        setOnClickListener { action() }
    }

    private fun resizePanel(enlarge: Boolean) {
        val lp = panelParams ?: return
        panelWidth = (panelWidth + if (enlarge) 24 else -24).coerceIn(260, 360)
        panelHeight = (panelHeight + if (enlarge) 36 else -36).coerceIn(340, 560)
        prefs.edit().putInt("panel_width", panelWidth).putInt("panel_height", panelHeight).apply()
        lp.width = dp(panelWidth); lp.height = dp(panelHeight)
        try { panel?.let { windowManager.updateViewLayout(it, lp) } } catch (_: Exception) { }
    }

    private fun restoreFloatingMessages() {
        val stack = chatMessages ?: return
        stack.removeAllViews()
        try {
            val a = JSONArray(appPrefs.getString("history", "[]"))
            val start = (a.length() - 30).coerceAtLeast(0)
            for (i in start until a.length()) {
                val o = a.getJSONObject(i)
                val role = o.optString("role")
                if (role == "user" || role == "assistant") addChatBubble(role, o.optString("content"), false)
            }
        } catch (_: Exception) { }
        if (stack.childCount == 0) addChatBubble("assistant", "Hai! Gua FRISS AI. Ada yang bisa gua bantu?", false)
    }

    private fun addChatBubble(role: String, message: String, save: Boolean) {
        val stack = chatMessages ?: return
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (role == "user") Gravity.RIGHT else Gravity.LEFT
            setPadding(0, dp(4), 0, dp(4))
        }
        val bubbleText = label(message, 12f, if (role == "user") Color.WHITE else ink)
        bubbleText.setPadding(dp(11), dp(9), dp(11), dp(9))
        bubbleText.background = bg(if (role == "user") blue else pale, 14)
        bubbleText.maxWidth = dp(panelWidth - 62)
        row.addView(bubbleText); stack.addView(row)
        chatScroll?.post { chatScroll?.fullScroll(View.FOCUS_DOWN) }
        if (save) {
            try {
                val a = JSONArray(appPrefs.getString("history", "[]"))
                a.put(JSONObject().put("role", role).put("content", message))
                while (a.length() > 80) a.remove(0)
                appPrefs.edit().putString("history", a.toString()).apply()
            } catch (_: Exception) { }
        }
    }

    private fun sendFloatingMessage() {
        val prompt = composer?.text?.toString()?.trim().orEmpty()
        if (prompt.isBlank()) return
        composer?.setText("")
        addChatBubble("user", prompt, true)
        val waiting = label("FRISS sedang mengetik…", 10f, muted)
        chatMessages?.addView(waiting)
        chatScroll?.post { chatScroll?.fullScroll(View.FOCUS_DOWN) }
        worker.execute {
            try {
                val history = JSONArray(appPrefs.getString("history", "[]"))
                val payload = JSONObject()
                    .put("licenseKey", appPrefs.getString("license_key", ""))
                    .put("deviceId", appPrefs.getString("device_id", ""))
                    .put("messages", history)
                val result = postJson("$apiBase/ai/chat", payload)
                val answer = result.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
                    .optString("content").replace(Regex("(?is)</?ifmlthink>.*?(</ifmlthink>|$)"), "").trim()
                Handler(Looper.getMainLooper()).post {
                    chatMessages?.removeView(waiting)
                    addChatBubble("assistant", answer.ifBlank { "API tidak mengembalikan jawaban." }, true)
                }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    chatMessages?.removeView(waiting)
                    addChatBubble("assistant", "Gagal menghubungi AI: " + (e.message ?: "Coba lagi."), false)
                }
            }
        }
    }

    private fun postJson(url: String, body: JSONObject): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 20000; c.readTimeout = 60000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
        val code = c.responseCode
        val stream = if (code in 200..299) c.inputStream else c.errorStream
        val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val message = try {
                val json = JSONObject(raw)
                json.optString("error").takeIf { it.isNotBlank() }
                    ?: json.optString("message").takeIf { it.isNotBlank() }
                    ?: "HTTP $code"
            } catch (_: Exception) {
                "HTTP $code"
            }
            throw Exception(message)
        }
        return JSONObject(raw)
    }

    private fun showControls() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
        val sizeLabel = label("Ukuran tombol mengambang: ${bubbleSize}dp", 13f, ink)
        box.addView(sizeLabel)
        box.addView(SeekBar(this).apply {
            max = 50; progress = bubbleSize - 42
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    if (!user) return
                    bubbleSize = 42 + p; prefs.edit().putInt("bubble_size", bubbleSize).apply()
                    bubbleParams?.let { it.width = dp(bubbleSize); it.height = dp(bubbleSize); try { bubble?.let { v -> windowManager.updateViewLayout(v, it) } } catch (_: Exception) { } }
                    sizeLabel.text = "Ukuran tombol mengambang: ${bubbleSize}dp"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        val panelSizeLabel = label("Ukuran jendela: ${panelWidth} × ${panelHeight}dp", 13f, ink)
        box.addView(panelSizeLabel)
        box.addView(SeekBar(this).apply {
            max = 100; progress = panelWidth - 260
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    if (!user) return
                    panelWidth = 260 + p
                    panelHeight = (340 + p * 2.2f).toInt().coerceIn(340, 560)
                    prefs.edit().putInt("panel_width", panelWidth).putInt("panel_height", panelHeight).apply()
                    panelParams?.let { it.width = dp(panelWidth); it.height = dp(panelHeight); try { panel?.let { v -> windowManager.updateViewLayout(v, it) } } catch (_: Exception) { } }
                    panelSizeLabel.text = "Ukuran jendela: ${panelWidth} × ${panelHeight}dp"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        val opacityLabel = label("Transparansi tombol: $opacity%", 13f, ink)
        box.addView(opacityLabel)
        box.addView(SeekBar(this).apply {
            max = 100; progress = opacity
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    if (!user) return
                    opacity = p.coerceIn(35, 100); prefs.edit().putInt("bubble_opacity", opacity).apply()
                    bubble?.alpha = opacity / 100f; opacityLabel.text = "Transparansi tombol: $opacity%"
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        val brightness = try { Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) } catch (_: Exception) { 128 }
        val brightnessSeek = SeekBar(this).apply {
            max = 255; progress = brightness
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, user: Boolean) {
                    if (!user) return
                    if (Settings.System.canWrite(this@FloatingAssistantService))
                        Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, p.coerceAtLeast(1))
                    else Toast.makeText(this@FloatingAssistantService, "Aktifkan izin kecerahan dari aplikasi.", Toast.LENGTH_SHORT).show()
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(label("Kecerahan layar", 13f, ink)); box.addView(brightnessSeek)
        val dialog = android.app.AlertDialog.Builder(this).setTitle("Kontrol FRISS Assist").setView(box)
            .setPositiveButton("Selesai", null)
            .setNeutralButton("Matikan overlay") { _, _ -> stopSelf() }.create()
        try { dialog.window?.setType(overlayType()) } catch (_: Exception) { }
        dialog.show()
    }

    private inner class BubbleDragListener : View.OnTouchListener {
        private var sx = 0; private var sy = 0; private var tx = 0f; private var ty = 0f; private var moved = false
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val lp = bubbleParams ?: return false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false; return true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(5)) moved = true
                    lp.x = (sx + dx).coerceIn(0, resources.displayMetrics.widthPixels - dp(bubbleSize))
                    lp.y = (sy + dy).coerceIn(0, resources.displayMetrics.heightPixels - dp(bubbleSize))
                    try { windowManager.updateViewLayout(v, lp) } catch (_: Exception) { }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        val maxX = maxOf(0, resources.displayMetrics.widthPixels - dp(bubbleSize))
                        lp.x = if (lp.x + dp(bubbleSize) / 2 < resources.displayMetrics.widthPixels / 2) 0 else maxX
                        try { windowManager.updateViewLayout(v, lp) } catch (_: Exception) { }
                    }
                    prefs.edit().putInt("bubble_x", lp.x).putInt("bubble_y", lp.y).apply()
                    if (!moved) v.performClick()
                    return true
                }
            }
            return false
        }
    }

    private inner class PanelDragListener : View.OnTouchListener {
        private var sx = 0; private var sy = 0; private var tx = 0f; private var ty = 0f
        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val lp = panelParams ?: return false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; return true }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = (sx + (e.rawX - tx).toInt()).coerceIn(0, resources.displayMetrics.widthPixels - dp(panelWidth))
                    lp.y = (sy + (e.rawY - ty).toInt()).coerceIn(0, resources.displayMetrics.heightPixels - dp(100))
                    try { panel?.let { windowManager.updateViewLayout(it, lp) } } catch (_: Exception) { }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    prefs.edit().putInt("panel_x", lp.x).putInt("panel_y", lp.y).apply()
                    return true
                }
            }
            return false
        }
    }

    private fun removePanel() {
        panel?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        panel = null; panelParams = null; chatMessages = null; chatScroll = null; composer = null
    }

    override fun onDestroy() {
        removePanel()
        bubble?.let { try { windowManager.removeView(it) } catch (_: Exception) { } }
        bubble = null
        worker.shutdownNow()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?) = null
}
