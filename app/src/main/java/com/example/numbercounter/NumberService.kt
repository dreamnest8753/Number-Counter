package com.example.numbercounter

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.TextView

class NumberService : AccessibilityService() {

    private lateinit var wm: WindowManager
    private lateinit var panel: TextView
    private lateinit var lp: WindowManager.LayoutParams
    private var lastRun = 0L
    private val numRegex = Regex("""\d{1,7}\.\d{2}""")

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        panel = TextView(this).apply {
            setBackgroundColor(Color.parseColor("#E6101820"))
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(24, 16, 24, 16)
            text = "অপেক্ষা করছি..."
        }
        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = 20; y = 200 }

        var dx = 0f
        var dy = 0f
        var sx = 0
        var sy = 0
        panel.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    dx = e.rawX
                    dy = e.rawY
                    sx = lp.x
                    sy = lp.y
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = sx + (e.rawX - dx).toInt()
                    lp.y = sy + (e.rawY - dy).toInt()
                    wm.updateViewLayout(panel, lp)
                }
            }
            true
        }
        wm.addView(panel, lp)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val now = System.currentTimeMillis()
        if (now - lastRun < 500) return
        lastRun = now
        val root = rootInActiveWindow ?: return
        val found = ArrayList<String>()
        collect(root, found)
        render(found)
    }

    private fun collect(n: AccessibilityNodeInfo?, out: MutableList<String>) {
        if (n == null) return
        val t = (n.text ?: n.contentDescription)?.toString()
        if (!t.isNullOrBlank()) {
            val ascii = toAsciiDigits(t).replace(',', '.')
            numRegex.findAll(ascii).forEach {
                out.add("%.2f".format(it.value.toDouble()))
            }
        }
        for (i in 0 until n.childCount) {
            collect(n.getChild(i), out)
        }
    }

    private fun toAsciiDigits(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            if (c in '\u09E6'..'\u09EF') {
                sb.append('0' + (c - '\u09E6'))
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun render(list: List<String>) {
        if (list.isEmpty()) {
            panel.text = "স্ক্রিনে কোনো সংখ্যা পাওয়া যায়নি"
            return
        }
        val small = list.filter { it.toDouble() < 2.0 }
        val big = list.filter { it.toDouble() >= 2.0 }
        val freq = list.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
        val max = freq.first().value

        val sb = StringBuilder()
        sb.append("মোট: ${list.size}\n")
        sb.append("ছোট (<২.০০): ${small.size}   বড় (≥২.০০): ${big.size}\n")
        sb.append("──────────\n")
        freq.take(8).forEach { (k, v) ->
            val bar = "█".repeat((v * 10 / max).coerceAtLeast(1))
            sb.append("$k  $bar $v\n")
        }
        sb.append("──────────\n")
        sb.append("সবচেয়ে বেশি: ${freq.first().key} (${freq.first().value} বার)\n")
        val need = if (small.size > big.size) "বড়" else "ছোট"
        sb.append("এখন কম আছে: $need সংখ্যা\n")
        sb.append("(এটি শুধু গণনা, ভবিষ্যদ্বাণী নয়)")
        panel.text = sb.toString()
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        if (::panel.isInitialized) wm.removeView(panel)
    }
}
