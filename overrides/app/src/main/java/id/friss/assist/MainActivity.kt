package id.friss.assist

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors
import android.util.Base64

class MainActivity : Activity() {
    private val blue = 0xFF176FE8.toInt()
    private val navy = 0xFF10233D.toInt()
    private val ink = 0xFF172943.toInt()
    private val muted = 0xFF7B8BA2.toInt()
    private val pale = 0xFFF1F6FD.toInt()
    private val apiBase = "https://frisbotapk.edgeone.dev/control-panel/api"
    private val prefs by lazy { getSharedPreferences("friss_ai", MODE_PRIVATE) }
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private val history = JSONArray()
    private var imageUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.WHITE
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        deviceId()
        val saved = prefs.getString("license_key", "").orEmpty()
        if (saved.isBlank()) showActivation() else verifySavedLicense(saved)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun bg(c: Int, r: Int) = GradientDrawable().apply { setColor(c); cornerRadius = dp(r).toFloat() }
    private fun deviceId(): String {
        val old = prefs.getString("device_id", null)
        if (!old.isNullOrBlank()) return old
        val id = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", id).apply()
        return id
    }
    private fun text(s: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    private fun button(label: String, primary: Boolean = true, action: () -> Unit) = TextView(this).apply {
        text = label; textSize = 14f; gravity = Gravity.CENTER; typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (primary) Color.WHITE else blue)
        background = bg(if (primary) blue else 0xFFEAF2FF.toInt(), 15)
        setPadding(dp(16), dp(13), dp(16), dp(13))
        setOnClickListener { action() }
    }
    private fun open(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { Toast.makeText(this, "Tidak bisa membuka tautan.", Toast.LENGTH_SHORT).show() } }
    private fun buyLicense() = open("https://wa.me/6289501942798?text=" + URLEncoder.encode("min buy lisensi dong", "UTF-8"))

    private fun verifySavedLicense(key: String) {
        showLoading("Memeriksa lisensi…")
        worker.execute {
            try {
                val result = postJson("$apiBase/license/verify", JSONObject().put("licenseKey", key).put("deviceId", deviceId()))
                if (result.optBoolean("valid")) runOnUiThread { loadAppConfig(); buildHomeUi() }
                else runOnUiThread { prefs.edit().remove("license_key").apply(); showActivation(result.optString("error", "Lisensi tidak aktif.")) }
            } catch (e: Exception) {
                val message = e.message?.takeIf { it.isNotBlank() } ?: "Periksa koneksi internet lalu coba lagi."
                runOnUiThread { showActivation("Gagal memeriksa lisensi: $message") }
            }
        }
    }

    private fun showLoading(label: String) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setBackgroundColor(Color.WHITE); setPadding(dp(28), dp(28), dp(28), dp(28)) }
        root.addView(ImageView(this).apply { setImageResource(R.drawable.ic_friss_robot) }, LinearLayout.LayoutParams(dp(88), dp(88)))
        root.addView(text("FRISS ASSIST", 22f, navy, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, dp(5)) })
        root.addView(text(label, 13f, muted).apply { gravity = Gravity.CENTER })
        setContentView(root)
    }

    private fun showActivation(error: String = "") {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        val sc = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(34), dp(24), dp(28)) }
        body.addView(ImageView(this).apply { setImageResource(R.drawable.ic_friss_robot) }, LinearLayout.LayoutParams(dp(82), dp(82)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        body.addView(text("FRISS ASSIST", 25f, navy, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(15), 0, dp(4)) })
        body.addView(text("Your floating AI companion", 13f, muted).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(28)) })
        body.addView(text("Aktivasi lisensi", 18f, ink, true))
        body.addView(text("Masukkan license key untuk mulai menggunakan FRISS Assist.", 13f, muted).apply { setPadding(0, dp(6), 0, dp(14)) })
        val key = EditText(this).apply {
            hint = "FR-XXXXXX-XXXXXX"; textSize = 14f; isSingleLine = true
            setTextColor(ink); setHintTextColor(0xFF9AA8B9.toInt()); setPadding(dp(14), dp(13), dp(14), dp(13))
            background = bg(pale, 13); inputType = 0x00000001 or 0x00001000
        }
        body.addView(key, LinearLayout.LayoutParams(-1, dp(52)))
        if (error.isNotBlank()) body.addView(text(error, 12f, 0xFFD04444.toInt()).apply { setPadding(0, dp(9), 0, dp(4)) })
        body.addView(button("Cek lisensi", true) {
            val value = key.text.toString().trim().uppercase()
            if (value.isBlank()) { key.error = "Masukkan license key"; return@button }
            showLoading("Memvalidasi lisensi…")
            worker.execute {
                try {
                    val result = postJson("$apiBase/license/verify", JSONObject().put("licenseKey", value).put("deviceId", deviceId()))
                    if (result.optBoolean("valid")) {
                        prefs.edit().putString("license_key", value).apply()
                        runOnUiThread { loadAppConfig(); buildHomeUi() }
                    } else runOnUiThread { showActivation(result.optString("error", "Lisensi tidak valid.")) }
                } catch (e: Exception) {
                    val message = e.message?.takeIf { it.isNotBlank() } ?: "Coba lagi saat internet stabil."
                    runOnUiThread { showActivation("Gagal menghubungi server: $message") }
                }
            }
        })
        body.addView(text("Mau punya akses?", 13f, muted, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(22), 0, dp(8)) })
        body.addView(button("Mau punya akses? Beli lisensi", false) { buyLicense() })
        body.addView(text("CONTACT ADMIN", 11f, muted, true).apply { setPadding(0, dp(30), 0, dp(10)) })
        addContact(body, "Telegram", "@farisisheree", "https://t.me/farisisheree")
        addContact(body, "TikTok", "@frissanjaymabar", "https://www.tiktok.com/@frissanjaymabar?_r=1&_t=ZS-9BqFbI3hbDY")
        addContact(body, "Saluran WhatsApp", "Ikuti update FRISS", "https://whatsapp.com/channel/0029VbEBdTTKQuJPwJYGyK3i")
        sc.addView(body); root.addView(sc); setContentView(root)
    }

    private fun addContact(parent: LinearLayout, title: String, subtitle: String, url: String) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(11), dp(14), dp(11)); background = bg(pale, 13); setOnClickListener { open(url) } }
        row.addView(text(title, 13f, ink, true)); row.addView(text(subtitle, 11f, muted).apply { setPadding(0, dp(3), 0, 0) })
        parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
    }

    private fun buildHomeUi() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(12), dp(14), dp(12)) }
        head.addView(ImageView(this).apply { setImageResource(R.drawable.ic_friss_robot) }, LinearLayout.LayoutParams(dp(44), dp(44)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        brand.addView(text("FRISS ASSIST", 17f, navy, true)); brand.addView(text("Floating AI companion", 11f, muted))
        head.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(text("⋯", 27f, ink).apply { gravity = Gravity.CENTER; setOnClickListener { showAppMenu(it) } }, LinearLayout.LayoutParams(dp(42), dp(42)))
        root.addView(head); root.addView(View(this).apply { setBackgroundColor(0xFFE9EFF7.toInt()) }, LinearLayout.LayoutParams(-1, dp(1)))
        scroll = ScrollView(this).apply { isFillViewport = true }
        messages = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(18), dp(16), dp(18)) }
        scroll.addView(messages); root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val composer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(12)) }
        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        actions.addView(text("＋ Gambar", 12f, blue, true).apply { setPadding(dp(8), dp(8), dp(8), dp(8)); setOnClickListener { pickImage() } })
        actions.addView(text("Jendela mengambang", 12f, muted).apply { gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL; setOnClickListener { toggleOverlay() } }, LinearLayout.LayoutParams(0, -2, 1f))
        composer.addView(actions)
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(5), dp(5), dp(5)); background = bg(pale, 22) }
        input = EditText(this).apply {
            hint = "Tanya apa aja…"; textSize = 14f; setTextColor(ink); setHintTextColor(0xFF91A0B4.toInt())
            background = null; minHeight = dp(44); maxLines = 5; setPadding(dp(7), dp(8), dp(7), dp(8))
            imeOptions = EditorInfo.IME_ACTION_SEND; setOnEditorActionListener { _, _, _ -> sendMessage(); true }
        }
        bar.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(text("↑", 23f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = bg(blue, 18); setOnClickListener { sendMessage() } }, LinearLayout.LayoutParams(dp(42), dp(42)))
        composer.addView(bar); root.addView(composer); setContentView(root)
        restore()
    }

    private fun showAppMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menu.add("Contact admin")
        menu.menu.add("Logout")
        menu.setOnMenuItemClickListener {
            if (it.title == "Logout") logout() else showContactsDialog()
            true
        }
        menu.show()
    }

    private fun showContactsDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), 0) }
        addContact(box, "Telegram", "@farisisheree", "https://t.me/farisisheree")
        addContact(box, "TikTok", "@frissanjaymabar", "https://www.tiktok.com/@frissanjaymabar?_r=1&_t=ZS-9BqFbI3hbDY")
        addContact(box, "Saluran WhatsApp", "Ikuti update FRISS", "https://whatsapp.com/channel/0029VbEBdTTKQuJPwJYGyK3i")
        android.app.AlertDialog.Builder(this).setTitle("Contact Admin").setView(box).setPositiveButton("Tutup", null).show()
    }

    private fun logout() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Logout dari FRISS Assist?")
            .setMessage("License key dan riwayat chat yang tersimpan di aplikasi akan dihapus dari perangkat ini.")
            .setNegativeButton("Batal", null)
            .setPositiveButton("Logout") { _, _ -> performLogout() }
            .show()
    }

    private fun performLogout() {
        stopService(Intent(this, FloatingAssistantService::class.java))
        prefs.edit().remove("license_key").remove("history").apply()
        while (history.length() > 0) history.remove(0)
        messages.removeAllViews()
        showActivation("Kamu sudah logout dari FRISS Assist.")
    }

    private fun loadAppConfig() {
        worker.execute {
            try {
                val c = URL("$apiBase/app-config").openConnection() as HttpURLConnection
                c.connectTimeout = 12000; c.readTimeout = 12000
                val raw = c.inputStream.bufferedReader().use { it.readText() }
                val config = JSONObject(raw)
                runOnUiThread {
                    if (config.optBoolean("maintenance")) {
                        android.app.AlertDialog.Builder(this).setTitle("Maintenance")
                            .setMessage(config.optString("maintenanceMessage", "FRISS Assist sedang dalam pemeliharaan."))
                            .setPositiveButton("OK", null).show()
                    } else if (config.optString("announcement").isNotBlank()) {
                        android.app.AlertDialog.Builder(this).setTitle("Pengumuman")
                            .setMessage(config.optString("announcement")).setPositiveButton("Mengerti", null).show()
                    }
                }
            } catch (_: Exception) { }
        }
    }

    private fun addBubble(role: String, value: String, save: Boolean = true) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = if (role == "user") Gravity.RIGHT else Gravity.LEFT; setPadding(0, dp(5), 0, dp(5)) }
        val bubble = text(value, 14f, if (role == "user") Color.WHITE else ink).apply {
            setPadding(dp(14), dp(11), dp(14), dp(11)); background = bg(if (role == "user") blue else pale, 17)
            maxWidth = (resources.displayMetrics.widthPixels * 0.84f).toInt()
        }
        row.addView(bubble); messages.addView(row); scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        if (save) { history.put(JSONObject().put("role", role).put("content", value)); prefs.edit().putString("history", history.toString()).apply() }
    }

    private fun restore() {
        try {
            val a = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i); val role = o.optString("role")
                if (role == "user" || role == "assistant") { history.put(o); addBubble(role, o.optString("content"), false) }
            }
        } catch (_: Exception) { }
        if (history.length() == 0) addBubble("assistant", "Hai! Gua FRISS AI. Mau bahas apa hari ini?")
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

    private fun sendMessage() {
        val prompt = input.text.toString().trim()
        if (prompt.isEmpty() && imageUri == null) return
        input.setText("")
        addBubble("user", if (prompt.isBlank() && imageUri != null) "Tolong analisis gambar ini." else prompt)
        val picked = imageUri; imageUri = null
        val wait = text("FRISS sedang mengetik…", 12f, muted); messages.addView(wait); scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        worker.execute {
            try {
                val list = JSONArray()
                for (i in 0 until history.length()) {
                    val o = history.getJSONObject(i)
                    list.put(JSONObject().put("role", o.getString("role")).put("content", o.getString("content")))
                }
                if (picked != null) {
                    val bytes = contentResolver.openInputStream(picked)!!.use { it.readBytes() }
                    val mime = contentResolver.getType(picked) ?: "image/jpeg"
                    val data = "data:" + mime + ";base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
                    val parts = JSONArray()
                        .put(JSONObject().put("type", "text").put("text", if (prompt.isBlank()) "Analisis gambar ini." else prompt))
                        .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", data)))
                    list.getJSONObject(list.length() - 1).put("content", parts)
                }
                val result = postJson("$apiBase/ai/chat", JSONObject()
                    .put("licenseKey", prefs.getString("license_key", ""))
                    .put("deviceId", deviceId())
                    .put("messages", list))
                val answer = result.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                    .replace(Regex("(?is)</?ifmlthink>.*?(</ifmlthink>|$)"), "").trim()
                runOnUiThread { messages.removeView(wait); addBubble("assistant", answer.ifBlank { "API tidak mengembalikan jawaban." }) }
            } catch (e: Exception) {
                runOnUiThread { messages.removeView(wait); addBubble("assistant", "Gagal menghubungi AI: " + (e.message ?: "Coba lagi.")) }
            }
        }
    }

    private fun pickImage() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "image/*"; addCategory(Intent.CATEGORY_OPENABLE) }, 101)
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 101 && resultCode == RESULT_OK) {
            imageUri = data?.data
            Toast.makeText(this, if (imageUri != null) "Gambar dipilih. Tulis pesan lalu kirim." else "Gambar tidak dipilih.", Toast.LENGTH_SHORT).show()
        }
    }
    private fun toggleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName))); return
        }
        val i = Intent(this, FloatingAssistantService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        Toast.makeText(this, "Jendela FRISS AI aktif. Ketuk logo mengambang untuk membuka chat.", Toast.LENGTH_SHORT).show()
    }
}
