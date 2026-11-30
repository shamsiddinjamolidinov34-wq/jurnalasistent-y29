package uz.asistent.jurnal

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var overlayBtn: Button
    private lateinit var accessibilityBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Jurnal Asistent (Ko'zi ojiz o'qituvchilar uchun)"
            textSize = 22f
            setPadding(0, 0, 0, 24)
        }

        statusText = TextView(this).apply {
            textSize = 18f
            setPadding(0, 0, 0, 32)
        }

        overlayBtn = Button(this).apply {
            text = "1. Boshqa ilovalar ustidan ko'rsatish ruxsati"
            textSize = 18f
            minHeight = 140
            setOnClickListener {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            }
        }

        accessibilityBtn = Button(this).apply {
            text = "2. Maxsus imkoniyatlar (Accessibility) xizmatini yoqish"
            textSize = 18f
            minHeight = 140
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 24
            }
            layoutParams = params
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val guideText = TextView(this).apply {
            text = "\nQo'llanma:\n" +
                    "1. Yuqoridagi ikkala ruxsatni yoqing.\n" +
                    "2. Brauzerda (Chrome) eMaktab jurnalini oching.\n" +
                    "3. TalkBack orqali kerakli o'quvchi ismi ustiga keling.\n" +
                    "4. Ovoz ko'tarish tugmasini 1 soniya bosib turing.\n" +
                    "5. Ochilgan menyuda barmog'ingizni surib bahoni tanlang."
            textSize = 17f
            setPadding(0, 32, 0, 0)
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(overlayBtn)
        layout.addView(accessibilityBtn)
        layout.addView(guideText)
        scroll.addView(layout)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun updateStatus() {
        val overlayOk = Settings.canDrawOverlays(this)
        val accessOk = isAccessibilityEnabled(this, JurnalAccessibilityService::class.java)

        statusText.text = "Holat:\n" +
                "• Ustki oyna ruxsati: ${if (overlayOk) "YOQILGAN ✓" else "O'CHIQ ✗"}\n" +
                "• Asistent xizmati: ${if (accessOk) "YOQILGAN ✓" else "O'CHIQ ✗"}"
    }

    private fun isAccessibilityEnabled(context: Context, serviceClass: Class<*>): Boolean {
        val expectedComponent = "${context.packageName}/${serviceClass.name}"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expectedComponent, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}
