package id.friss.assist

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.accessibility.AccessibilityManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.EditText
import android.widget.Toast
import android.text.InputType

class MainActivity : Activity() {
    private val blue = 0xFF126BEE.toInt()
    private val cyan = 0xFF18C9F5.toInt()
    private val ink = 0xFF10233D.toInt()
    private val muted = 0xFF71839A.toInt()
    private val pageBg = 0xFFF3F7FD.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onResume() {
        super.onResume()
        if (window.decorView.isAttachedToWindow) render()
    }

    private fun render() {
        window.statusBarColor = Color.WHITE
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(28))
            setBackgroundColor(pageBg)
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(page) }

        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_friss_robot)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(dp(58), dp(58)))
        val title = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        title.addView(txt("FRISS ASSIST", 20f, ink, true))
        title.addView(txt("Smart tools. One floating assistant.", 11f, muted, false))
        top.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(pill("ONLINE", 0xFFE5F8F1.toInt(), 0xFF16865B.toInt()))
        page.addView(top)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF0754D5.toInt(), 0xFF168CFF.toInt(), 0xFF16BDEB.toInt())).apply {
                cornerRadius = dp(26).toFloat()
            }
            elevation = dp(5).toFloat()
        }
        hero.addView(txt("SEMUA TOOLS DALAM SATU PANEL", 10f, 0xFFCDEBFF.toInt(), true))
        hero.addView(txt("Asisten yang selalu siap.", 23f, Color.WHITE, true).apply {
            setPadding(0, dp(7), 0, dp(5))
        })
        hero.addView(txt("Akses cepat, kontrol layar, dan bantuan AI langsung dari aplikasi mana pun.",
            13f, 0xFFEAF5FF.toInt(), false))
        page.addView(hero, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) })

        page.addView(sectionTitle("STATUS PERANGKAT"))
        val status = card()
        status.addView(statusLine("Izin overlay", Settings.canDrawOverlays(this)))
        status.addView(separator())
        status.addView(statusLine("Izin ubah kecerahan", Settings.System.canWrite(this)))
        status.addView(separator())
        status.addView(statusLine("Accessibility screenshot", isAccessibilityEnabled()))
        status.addView(separator())
        val keySaved = getSharedPreferences("friss_ai", MODE_PRIVATE)
            .getString("enrai_api_key", "").orEmpty().isNotBlank()
        status.addView(statusLine("Koneksi Enrai API", keySaved))
        page.addView(status)

        page.addView(sectionTitle("PENGATURAN AKSES"))
        action(page, "Hubungkan Enrai AI", "Simpan API key di perangkat untuk fitur AI Assistant", true) {
            showEnraiKeyDialog()
        }
        action(page, "Izinkan tombol mengambang", "Tampilkan tombol robot FRISS di atas aplikasi lain") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        action(page, "Izinkan kontrol kecerahan", "Agar panel dapat mengatur tingkat kecerahan layar") {
            startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")))
        }
        action(page, if (isAccessibilityEnabled()) "Accessibility aktif" else "Aktifkan aksesibilitas",
            if (isAccessibilityEnabled()) "Izin screenshot sudah siap digunakan." else "Diperlukan untuk membaca layar dan Google Lens.", false) {
            if (isAccessibilityEnabled()) {
                Toast.makeText(this, "Accessibility FRISS sudah aktif.", Toast.LENGTH_SHORT).show()
            } else startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        page.addView(sectionTitle("KONTROL ASISTEN"))
        action(page, "Aktifkan FRISS Assist", "Munculkan tombol robot dan quick control", true) {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Aktifkan izin overlay terlebih dahulu.", Toast.LENGTH_SHORT).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                val service = Intent(this, FloatingAssistantService::class.java)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
                Toast.makeText(this, "FRISS Assist aktif.", Toast.LENGTH_SHORT).show()
            }
        }
        action(page, "Matikan FRISS Assist", "Sembunyikan tombol dan hentikan panel mengambang") {
            stopService(Intent(this, FloatingAssistantService::class.java))
        }
        page.addView(txt("FRISS ASSIST  •  ANDROID 11+", 10f, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(26), 0, 0)
        })
        setContentView(scroll)
    }

    private fun showEnraiKeyDialog() {
        val prefs = getSharedPreferences("friss_ai", MODE_PRIVATE)
        val field = EditText(this).apply {
            hint = "Tempel API key Enrai"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
            setText(prefs.getString("enrai_api_key", "").orEmpty())
            setSelection(text.length)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(dp(22), dp(8), dp(22), 0)
            addView(field, LinearLayout.LayoutParams(-1, -2))
        }
        AlertDialog.Builder(this)
            .setTitle("Hubungkan Enrai")
            .setMessage("API key disimpan di penyimpanan privat aplikasi pada perangkat ini. Jangan bagikan key ke orang lain.")
            .setView(wrap)
            .setPositiveButton("Simpan") { _, _ ->
                val key = field.text?.toString()?.trim().orEmpty()
                if (key.startsWith("sk-enrai-") && key.length > 20) {
                    prefs.edit().putString("enrai_api_key", key).apply()
                    Toast.makeText(this, "API Enrai tersimpan.", Toast.LENGTH_SHORT).show()
                    render()
                } else Toast.makeText(this, "API key Enrai belum valid. Periksa kembali.", Toast.LENGTH_LONG).show()
            }
            .setNeutralButton("Hapus key") { _, _ ->
                prefs.edit().remove("enrai_api_key").apply()
                Toast.makeText(this, "API key dihapus dari perangkat.", Toast.LENGTH_SHORT).show()
                render()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val manager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val target = ComponentName(this, AccessibilityCaptureService::class.java)
        return manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                val info = service.resolveInfo.serviceInfo
                info.packageName == target.packageName && info.name == target.className
            }
    }

    private fun sectionTitle(value: String) = txt(value, 11f, muted, true).apply {
        setPadding(dp(3), dp(23), 0, dp(10))
        letterSpacing = 0.08f
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = rounded(Color.WHITE, 22, 0xFFE1EAF5.toInt())
        elevation = dp(2).toFloat()
    }

    private fun statusLine(label: String, enabled: Boolean): LinearLayout {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, dp(10)) }
        row.addView(txt(label, 13f, ink, true), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(pill(if (enabled) "AKTIF" else "PERLU IZIN",
            if (enabled) 0xFFE7F8F0.toInt() else 0xFFFFF4E5.toInt(),
            if (enabled) 0xFF16865B.toInt() else 0xFFB7791F.toInt()))
        return row
    }

    private fun pill(value: String, bg: Int, fg: Int) = TextView(this).apply {
        text = value; textSize = 9f; gravity = Gravity.CENTER
        setTextColor(fg); typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setPadding(dp(9), dp(6), dp(9), dp(6))
        background = rounded(bg, 30, bg)
    }

    private fun action(parent: LinearLayout, title: String, description: String, primary: Boolean = false, run: () -> Unit) {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(15), dp(17), dp(15))
            background = rounded(if (primary) 0xFFEAF3FF.toInt() else Color.WHITE, 19,
                if (primary) 0xFFB9D5FF.toInt() else 0xFFE1EAF5.toInt())
            elevation = dp(2).toFloat()
            isClickable = true; isFocusable = true
            setOnClickListener { run() }
        }
        item.addView(txt(title, 15f, if (primary) blue else ink, true))
        item.addView(txt(description, 11.5f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
        parent.addView(item, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun separator() = android.view.View(this).apply {
        setBackgroundColor(0xFFEAF0F7.toInt())
        layoutParams = LinearLayout.LayoutParams(-1, dp(1))
    }

    private fun txt(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun rounded(color: Int, radius: Int, stroke: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
