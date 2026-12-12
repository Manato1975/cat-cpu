package com.example.catauto

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.PointF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

class AutoService : AccessibilityService() {

    private val h = Handler(Looper.getMainLooper())
    private val bg = Executors.newSingleThreadExecutor()
    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var playBtn: Button? = null
    private var statusTv: TextView? = null
    private var running = false
    private var lastCannon = 0L
    private var lastWorker = 0L

    // ---- Trạng thái nhận diện (học tự động trong lúc chơi) ----
    private val slotMax = FloatArray(10)
    private val slotReady = BooleanArray(10) { true }
    private var workerMax = 0f
    private var workerReady = true
    private var cMin = 255f
    private var cMax = 0f
    private var cannonLearned = false
    private var cannonReady = false
    private var vision = false

    override fun onServiceConnected() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showPanel()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { running = false }

    override fun onUnbind(intent: Intent?): Boolean {
        running = false
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        return super.onUnbind(intent)
    }

    // ---------- Bảng điều khiển nổi ----------
    private fun showPanel() {
        val play = Button(this).apply {
            text = "▶"; setPadding(0, 0, 0, 0)
            setOnClickListener { if (running) stop() else start() }
        }
        val cal = Button(this).apply {
            text = "🎯"; setPadding(0, 0, 0, 0)
            setOnClickListener { calibrate() }
        }
        val st = TextView(this).apply {
            text = "—"; textSize = 11f
            setTextColor(Color.WHITE)
            setShadowLayer(6f, 0f, 0f, Color.BLACK)
        }
        playBtn = play
        statusTv = st
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            alpha = 0.8f
            addView(play, 120, 120)
            addView(cal, 120, 120)
            addView(st)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL }
        wm.addView(box, lp)
        panel = box
    }

    private fun updateStatus() {
        val sb = StringBuilder()
        sb.append(if (vision) "👁" else "⏱").append('\n')
        for (i in 0 until 10) {
            sb.append(if (!vision || slotReady[i]) '●' else '○')
            if (i == 4) sb.append('\n')
        }
        sb.append('\n')
        sb.append("💥").append(if (!vision || !cannonLearned) '?' else if (cannonReady) '●' else '○')
        sb.append(" 👷").append(if (!vision || workerReady) '●' else '○')
        statusTv?.text = sb.toString()
    }

    // ---------- Vòng lặp "Cat CPU" ----------
    private fun start() {
        if (!Cfg.calibrated(this)) {
            toast("Bấm 🎯 để hiệu chuẩn vị trí nút trước"); return
        }
        running = true
        playBtn?.text = "⏸"
        val now = SystemClock.uptimeMillis()
        lastCannon = now
        lastWorker = now
        slotMax.fill(0f); workerMax = 0f
        cMin = 255f; cMax = 0f; cannonLearned = false
        loop()
    }

    private fun stop() {
        running = false
        playBtn?.text = "▶"
        statusTv?.text = "—"
    }

    private fun loop() {
        if (!running) return
        if (Cfg.smart(this) && Build.VERSION.SDK_INT >= 30) {
            grab { bmp ->
                vision = bmp != null
                if (bmp != null) {
                    runCatching { analyze(bmp) }
                    bmp.recycle()
                }
                h.post { act() }
            }
        } else {
            vision = false
            act()
        }
    }

    private fun act() {
        if (!running) return
        val now = SystemClock.uptimeMillis()
        val pts = mutableListOf<PointF>()

        val workerMs = Cfg.workerSec(this) * 1000L
        if (workerMs > 0 && now - lastWorker >= workerMs && (!vision || workerReady)) {
            Cfg.point(this, 5)?.let { pts += it }
            lastWorker = now
        }
        val cannonMs = Cfg.cannonSec(this) * 1000L
        if (cannonMs > 0 && now - lastCannon >= cannonMs &&
            (!vision || !cannonLearned || cannonReady)
        ) {
            Cfg.point(this, 4)?.let { pts += it }
            lastCannon = now
        }
        for (n in Cfg.order(this)) {
            if (!vision || slotReady[n - 1]) Cfg.slot(this, n)?.let { pts += it }
        }
        updateStatus()
        // Chụp màn hình bị giới hạn ~3 lần/giây nên chờ ít nhất 400ms giữa các vòng
        val wait = if (vision) 400L else 150L
        runTaps(pts, 0) { h.postDelayed({ loop() }, wait) }
    }

    private fun runTaps(list: List<PointF>, i: Int, end: () -> Unit) {
        if (!running || i >= list.size) { end(); return }
        tap(list[i]) {
            h.postDelayed({ runTaps(list, i + 1, end) }, Cfg.gapMs(this).toLong())
        }
    }

    private fun tap(p: PointF, done: () -> Unit) {
        val path = Path().apply { moveTo(p.x, p.y) }
        val g = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 40))
            .build()
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(d: GestureDescription?) = done()
            override fun onCancelled(d: GestureDescription?) = done()
        }, null)
        if (!ok) done()
    }

    // ---------- Thị giác: chụp màn hình & nhận diện ----------
    private fun grab(cb: (Bitmap?) -> Unit) {
        takeScreenshot(Display.DEFAULT_DISPLAY, bg,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(r: AccessibilityService.ScreenshotResult) {
                    var soft: Bitmap? = null
                    try {
                        val hb = r.hardwareBuffer
                        val hw = Bitmap.wrapHardwareBuffer(hb, r.colorSpace)
                        soft = hw?.copy(Bitmap.Config.ARGB_8888, false)
                        hw?.recycle()
                        hb.close()
                    } catch (_: Throwable) {}
                    cb(soft)
                }
                override fun onFailure(errorCode: Int) { cb(null) }
            })
    }

    /** Độ sáng trung bình quanh điểm p (lưới 5x5). Nút bị mờ (thiếu tiền/hồi chiêu) tối hơn nút sẵn sàng. */
    private fun lum(b: Bitmap, p: PointF, r: Float): Float {
        var sum = 0f
        var n = 0
        for (dy in -2..2) for (dx in -2..2) {
            val x = (p.x + dx * r / 2f).toInt().coerceIn(0, b.width - 1)
            val y = (p.y + dy * r / 2f).toInt().coerceIn(0, b.height - 1)
            val c = b.getPixel(x, y)
            sum += 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
            n++
        }
        return sum / n
    }

    private fun analyze(b: Bitmap) {
        val sens = Cfg.sens(this) / 100f
        val s1 = Cfg.slot(this, 1) ?: return
        val s2 = Cfg.slot(this, 2) ?: return
        val r = max(12f, hypot(s2.x - s1.x, s2.y - s1.y) * 0.3f)

        // Ô mèo: "sẵn sàng" khi độ sáng gần mức cao nhất từng thấy của chính ô đó.
        for (n in 1..10) {
            val p = Cfg.slot(this, n) ?: continue
            val v = lum(b, p, r)
            val i = n - 1
            slotMax[i] = max(v, slotMax[i] * 0.9995f)
            slotReady[i] = v >= slotMax[i] * sens
        }
        // Nâng cấp Mèo Thợ: cùng cách làm.
        Cfg.point(this, 5)?.let {
            val v = lum(b, it, r)
            workerMax = max(v, workerMax * 0.9995f)
            workerReady = v >= workerMax * sens
        }
        // Súng thần công: học khoảng sáng-tối, sẵn sàng khi ở nửa trên của khoảng đó.
        Cfg.point(this, 4)?.let {
            val v = lum(b, it, r)
            cMin = min(v, cMin + 0.05f)
            cMax = max(v, cMax - 0.05f)
            val range = cMax - cMin
            cannonLearned = range > 12f
            cannonReady = cannonLearned && v >= cMin + 0.75f * range
        }
    }

    // ---------- Hiệu chuẩn ----------
    private fun calibrate() {
        stop()
        var step = 0
        val tv = TextView(this).apply {
            setBackgroundColor(0x22000000)
            setTextColor(Color.WHITE)
            textSize = 20f
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setShadowLayer(8f, 0f, 0f, Color.BLACK)
            setPadding(0, 40, 0, 0)
        }
        fun refresh() {
            tv.text = "Chạm đúng vào:\n${Cfg.names[step]}\n(${step + 1}/${Cfg.names.size})"
        }
        refresh()
        tv.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                Cfg.savePoint(this, step, e.rawX, e.rawY)
                step++
                if (step >= Cfg.names.size) {
                    wm.removeView(tv)
                    toast("Đã lưu! Bấm ▶ để bắt đầu")
                } else refresh()
            }
            true
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        wm.addView(tv, lp)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
