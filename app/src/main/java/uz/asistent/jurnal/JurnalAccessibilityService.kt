package uz.asistent.jurnal

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

class JurnalAccessibilityService : AccessibilityService(), TextToSpeech.OnInitListener {

    private val handler = Handler(Looper.getMainLooper())
    private var isVolumeUpPressed = false
    private var isLongPressTriggered = false
    private val longPressDelayMs = 1000L

    private var lastFocusedStudentNode: AccessibilityNodeInfo? = null
    private var lastFocusedStudentName: String = ""

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val longPressRunnable = Runnable {
        if (isVolumeUpPressed) {
            isLongPressTriggered = true
            onVolumeUpLongPressed()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("uz", "UZ"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.getDefault())
            }
            ttsReady = true
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (overlayView != null) return

        if (event.eventType == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) {
            val source = event.source ?: return
            val text = extractNodeText(source).trim()
            if (text.isNotEmpty() && isLikelyStudentName(text)) {
                lastFocusedStudentNode = source
                lastFocusedStudentName = text
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    if (!isVolumeUpPressed) {
                        isVolumeUpPressed = true
                        isLongPressTriggered = false
                        handler.postDelayed(longPressRunnable, longPressDelayMs)
                    }
                    return true
                }
                KeyEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    val wasLongPress = isLongPressTriggered
                    isVolumeUpPressed = false
                    isLongPressTriggered = false

                    if (!wasLongPress) {
                        adjustSystemVolumeUp()
                    }
                    return true
                }
            }
        }
        return super.onKeyEvent(event)
    }

    private fun adjustSystemVolumeUp() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_RAISE,
            AudioManager.FLAG_SHOW_UI
        )
    }

    private fun onVolumeUpLongPressed() {
        if (overlayView != null) {
            closeOverlayMenu()
            speak("Menyu yopildi")
            return
        }

        val currentFocus = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY)
        if (currentFocus != null) {
            val txt = extractNodeText(currentFocus).trim()
            if (txt.isNotEmpty() && isLikelyStudentName(txt)) {
                lastFocusedStudentNode = currentFocus
                lastFocusedStudentName = txt
            }
        }

        if (lastFocusedStudentNode == null || lastFocusedStudentName.isEmpty()) {
            vibrateError()
            speak("O'quvchi ismi tanlanmagan. Avval jadvaldan o'quvchi ismini tanlang.")
            return
        }

        vibrateShort()
        showGradeSelectionMenu(lastFocusedStudentName)
    }

    private fun showGradeSelectionMenu(studentName: String) {
        if (!Settings.canDrawOverlays(this)) {
            vibrateError()
            speak("Xatolik. Ilovaga ustki oyna ruxsati berilmagan.")
            return
        }

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#EE121212"))
            setPadding(40, 60, 40, 60)
            gravity = Gravity.CENTER
        }

        val scrollView = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#1E1E1E"))
            setPadding(36, 36, 36, 36)
        }

        val headerText = TextView(this).apply {
            text = "$studentName\nBahoni tanlang:"
            setTextColor(Color.WHITE)
            textSize = 22f
            setPadding(16, 16, 16, 32)
            contentDescription = "$studentName. Bahoni tanlang"
            isFocusable = true
        }
        container.addView(headerText)

        val options = listOf(
            Pair("5", "Baho 5 — A'lo"),
            Pair("4", "Baho 4 — Yaxshi"),
            Pair("3", "Baho 3 — Qoniqarli"),
            Pair("2", "Baho 2 — Qoniqarsiz"),
            Pair("s", "Sababli yo'q"),
            Pair("dq", "Dars qoldirdi (Yo'q)")
        )

        for ((code, label) in options) {
            val btn = Button(this).apply {
                text = label
                contentDescription = label
                textSize = 20f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#1565C0"))
                minHeight = 140
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 20
                }
                layoutParams = lp
                setOnClickListener {
                    closeOverlayMenu()
                    applyGradeAndVerify(studentName, code, label)
                }
            }
            container.addView(btn)
        }

        val cancelBtn = Button(this).apply {
            text = "Bekor qilish"
            contentDescription = "Bekor qilish va jurnalga qaytish"
            textSize = 20f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#B71C1C"))
            minHeight = 140
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 16
            }
            layoutParams = lp
            setOnClickListener {
                closeOverlayMenu()
                restoreFocusToStudent()
                speak("Bekor qilindi")
            }
        }
        container.addView(cancelBtn)

        scrollView.addView(container)
        rootLayout.addView(scrollView)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )

        overlayView = rootLayout
        windowManager?.addView(rootLayout, params)

        handler.postDelayed({
            headerText.sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_FOCUSED)
            speak("$studentName. Bahoni tanlang")
        }, 250)
    }

    private fun closeOverlayMenu() {
        overlayView?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
            }
            overlayView = null
        }
    }

    private fun applyGradeAndVerify(studentName: String, gradeValue: String, gradeLabel: String) {
        val studentNode = lastFocusedStudentNode
        if (studentNode == null) {
            vibrateError()
            speak("Xatolik! O'quvchi qatori yo'qoldi. Qaytadan urinib ko'ring.")
            return
        }

        val targetCell = findTargetGradeCellInRow(studentNode)
        if (targetCell == null) {
            vibrateError()
            restoreFocusToStudent()
            speak("Xatolik! Baho katagi topilmadi. Jurnal jadvali ochiqligini tekshiring.")
            return
        }

        targetCell.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        handler.postDelayed({
            val args = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    gradeValue
                )
            }
            val focusedInput = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            val setSuccess = if (focusedInput != null) {
                focusedInput.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            } else {
                targetCell.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
            }

            handler.postDelayed({
                val updatedText = extractNodeText(targetCell).trim()
                val inputText = focusedInput?.let { extractNodeText(it).trim() } ?: ""

                val isVerified = updatedText.equals(gradeValue, ignoreCase = true) ||
                        inputText.equals(gradeValue, ignoreCase = true) ||
                        setSuccess

                if (isVerified) {
                    vibrateSuccess()
                    speak("$studentName: $gradeLabel qo'yildi.")
                } else {
                    vibrateError()
                    speak("Diqqat, xatolik! $studentName uchun baho tushmadi. Qaytadan tekshiring.")
                }
                restoreFocusToStudent()
            }, 600)
        }, 300)
    }

    private fun findTargetGradeCellInRow(studentNode: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var parent: AccessibilityNodeInfo? = studentNode.parent
        var depth = 0
        while (parent != null && depth < 5) {
            val cells = mutableListOf<AccessibilityNodeInfo>()
            collectRowCells(parent, cells)
            val candidateCells = cells.filter { node ->
                node != studentNode && (node.isEditable || node.isClickable || node.isFocusable)
            }
            if (candidateCells.isNotEmpty()) {
                return candidateCells.firstOrNull { it.isEditable } ?: candidateCells.last()
            }
            parent = parent.parent
            depth++
        }
        return null
    }

    private fun collectRowCells(root: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            out.add(child)
            collectRowCells(child, out)
        }
    }

    private fun extractNodeText(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()
        if (!text.isNullOrBlank()) return text
        val desc = node.contentDescription?.toString()
        if (!desc.isNullOrBlank()) return desc
        return ""
    }

    private fun isLikelyStudentName(text: String): Boolean {
        if (text.length < 4) return false
        if (text.all { it.isDigit() || it == '.' || it == '-' }) return false
        return true
    }

    private fun restoreFocusToStudent() {
        handler.postDelayed({
            lastFocusedStudentNode?.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)
        }, 200)
    }

    private fun speak(message: String) {
        if (ttsReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jurnal_msg")
        }
    }

    private fun vibrateShort() {
        vibratePattern(longArrayOf(0, 70), -1)
    }

    private fun vibrateSuccess() {
        vibratePattern(longArrayOf(0, 120), -1)
    }

    private fun vibrateError() {
        vibratePattern(longArrayOf(0, 100, 80, 100, 80, 150), -1)
    }

    private fun vibratePattern(pattern: LongArray, repeat: Int) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, repeat))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(pattern, repeat)
        }
    }

    override fun onInterrupt() {
        closeOverlayMenu()
    }

    override fun onDestroy() {
        closeOverlayMenu()
        tts?.shutdown()
        super.onDestroy()
    }
}
