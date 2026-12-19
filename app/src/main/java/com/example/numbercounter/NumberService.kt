package com.example.numbercounter

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File

class NumberService : AccessibilityService() {

    private data class Item(val top: Int, val left: Int, val v: Double, val c: Int)

    private val names = listOf("সায়ান", "পার্পল", "ম্যাজেন্টা")
    private val targets = intArrayOf(
        Color.rgb(0x10, 0xB8, 0xF0),
        Color.rgb(0x9B, 0x30, 0xD9),
        Color.rgb(0xC4, 0x2B, 0x7E)
    )
    private val numRegex = Regex("""^(\d{1,5}\.\d{2})[xX×]?$""")

    private lateinit var wm: WindowManager
    private lateinit var panel: TextView
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var file: File
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private var busy = false

    private val history = ArrayList<Int>()
    private var prev: List<Double> = emptyList()

    private val tick = object : Runnable {
        override fun run() {
            capture()
            handler.postDelayed(this, 1200)
        }
    }

    override fun onServiceConnected() {
        file = File(filesDir, "history.csv")
        if (file.exists()) {
            file.readLines().forEach { l ->
                l.trim().toIntOrNull()?.let { history.add(it) }
            }
            while (history.size > 5000) history.removeAt(0)
        }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        panel = TextView(this).apply {
            setBackgroundColor(Color.parseColor("#E6000000"))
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
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 20
            y = 200
        }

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
        handler.postDelayed(tick, 1500)
    }

    private fun capture() {
        if (busy) return
        busy = true
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val hb = result.hardwareBuffer
                        val hw = Bitmap.wrapHardwareBuffer(hb, result.colorSpace)
                        val bmp = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hb.close()
                        hw?.recycle()
                        if (bmp == null) {
                            busy = false
                            return
                        }
                        recognizer.process(InputImage.fromBitmap(bmp, 0))
                            .addOnSuccessListener { vt ->
                                analyze(bmp, vt)
                                busy = false
                            }
                            .addOnFailureListener { busy = false }
                    }

                    override fun onFailure(errorCode: Int) {
                        busy = false
                    }
                }
            )
        } catch (e: Exception) {
            busy = false
        }
    }

    private fun analyze(bmp: Bitmap, vt: Text) {
        val items = ArrayList<Item>()
        for (block in vt.textBlocks) {
            for (line in block.lines) {
                for (el in line.elements) {
                    val txt = el.text.trim().replace(',', '.')
                    val m = numRegex.matchEntire(txt) ?: continue
                    val box = el.boundingBox ?: continue
                    val idx = classify(bmp, box)
                    if (idx < 0) continue
                    items.add(Item(box.top, box.left, m.groupValues[1].toDouble(), idx))
                }
            }
        }
        items.sortWith(compareBy({ it.top / 25 }, { it.left }))

        val counts = IntArray(3)
        var small = 0
        var big = 0
        for (it in items) {
            counts[it.c]++
            if (it.v < 2.0) small++ else big++
        }

        val cur = items.map { it.v }
        if (prev.isNotEmpty() && cur != prev) {
            for (v in newEntries(prev, cur)) {
                val b = if (v >= 2.0) 1 else 0
                history.add(b)
                if (history.size > 5000) history.removeAt(0)
                try {
                    file.appendText("$b\n")
                } catch (e: Exception) {
                }
            }
        }
        if (cur.isNotEmpty()) prev = cur

        render(counts, small, big)
    }

    private fun newEntries(p: List<Double>, c: List<Double>): List<Double> {
        var pre: List<Double>? = null
        for (k in 1..c.size) {
            val rest = c.size - k
            if (rest < 2) break
            if (c.drop(k).take(rest) == p.take(rest)) {
                pre = c.take(k).reversed()
                break
            }
        }
        var app: List<Double>? = null
        for (k in 1..c.size) {
            val rest = c.size - k
            if (rest < 2) break
            if (c.take(rest) == p.takeLast(rest)) {
                app = c.takeLast(k)
                break
            }
        }
        if (pre != null && app != null) return if (pre.size <= app.size) pre else app
        return pre ?: app ?: emptyList()
    }

    private fun classify(bmp: Bitmap, r: Rect): Int {
        val l = r.left.coerceIn(0, bmp.width - 1)
        val t = r.top.coerceIn(0, bmp.height - 1)
        val rt = r.right.coerceIn(l + 1, bmp.width)
        val bt = r.bottom.coerceIn(t + 1, bmp.height)
        val w = rt - l
        val h = bt - t
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, l, t, w, h)
        val cnt = IntArray(3)
        for (p in px) {
            val pr = Color.red(p)
            val pg = Color.green(p)
            val pb = Color.blue(p)
            for (i in 0..2) {
                val dr = pr - Color.red(targets[i])
                val dg = pg - Color.green(targets[i])
                val db = pb - Color.blue(targets[i])
                if (dr * dr + dg * dg + db * db < 50 * 50) cnt[i]++
            }
        }
        var best = -1
        var bc = 5
        for (i in 0..2) {
            if (cnt[i] > bc) {
                bc = cnt[i]
                best = i
            }
        }
        return best
    }

    private fun predictionText(): String {
        val n = history.size
        if (n < 200) return "আন্দাজ: ডাটা কম ($n/২০০ রাউন্ড)"
        val order = 3
        val map = HashMap<Int, IntArray>()
        val tot = IntArray(2)
        var hit = 0
        var base = 0
        var tests = 0
        for (i in history.indices) {
            if (i >= order) {
                var key = 0
                for (j in i - order until i) key = key * 2 + history[j]
                val c = map[key]
                val bPred = if (tot[1] > tot[0]) 1 else 0
                val pred = if (c != null && c[0] != c[1]) {
                    if (c[1] > c[0]) 1 else 0
                } else bPred
                tests++
                if (pred == history[i]) hit++
                if (bPred == history[i]) base++
                map.getOrPut(key) { IntArray(2) }[history[i]]++
            }
            tot[history[i]]++
        }
        var key = 0
        for (j in n - order until n) key = key * 2 + history[j]
        val c = map[key]
        val bigPct: Double
        val next: Int
        if (c != null && c[0] + c[1] >= 5) {
            bigPct = c[1] * 100.0 / (c[0] + c[1])
            next = if (c[1] > c[0]) 1 else 0
        } else {
            bigPct = tot[1] * 100.0 / n
            next = if (tot[1] > tot[0]) 1 else 0
        }
        val modelAcc = hit * 100.0 / tests
        val baseAcc = base * 100.0 / tests
        val label = if (next == 1) "বড়" else "ছোট"
        val pct = if (next == 1) bigPct else 100 - bigPct
        val s = StringBuilder()
        s.append("পরের সম্ভাব্য: $label (%.0f%%)\n".format(pct))
        s.append("অতীতে মিলেছে: %.0f%%\n".format(modelAcc))
        s.append("সাধারণ আন্দাজে মিলত: %.0f%%\n".format(baseAcc))
        if (modelAcc < baseAcc + 2.0) {
            s.append("⚠ এই আন্দাজ সাধারণের চেয়ে ভালো নয়")
        } else {
            s.append("এটি শুধু অতীত ডাটার হিসাব, নিশ্চিত নয়")
        }
        return s.toString()
    }

    private fun render(counts: IntArray, small: Int, big: Int) {
        val sb = SpannableStringBuilder()
        sb.append("স্ক্রিনে রঙিন সংখ্যা\n")
        for (i in 0..2) {
            val start = sb.length
            sb.append("●")
            sb.setSpan(
                ForegroundColorSpan(targets[i]),
                start, sb.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            sb.append(" ${names[i]}: ${counts[i]}\n")
        }
        sb.append("2x এর নিচে: $small   2x ও উপরে: $big\n")
        sb.append("──────────\n")
        val hs = history.count { it == 0 }
        val hb = history.count { it == 1 }
        sb.append("রেকর্ড: ${history.size} রাউন্ড (ছোট $hs, বড় $hb)\n")
        sb.append("──────────\n")
        sb.append(predictionText())
        panel.text = sb
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        recognizer.close()
        if (::panel.isInitialized) wm.removeView(panel)
    }
}
