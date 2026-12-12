package com.example.catauto

import android.content.Context
import android.graphics.PointF

/** Lưu vị trí nút (pixel màn hình) và các thiết lập của "Cat CPU". */
object Cfg {
    val names = listOf(
        "Ô mèo số 1 (hàng trên, trái nhất)",
        "Ô mèo số 5 (hàng trên, phải nhất)",
        "Ô mèo số 6 (hàng dưới, trái nhất)",
        "Ô mèo số 10 (hàng dưới, phải nhất)",
        "Nút súng thần công (Cannon)",
        "Nút nâng cấp Mèo Thợ"
    )

    private fun p(c: Context) = c.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    fun savePoint(c: Context, i: Int, x: Float, y: Float) {
        p(c).edit().putFloat("x$i", x).putFloat("y$i", y).apply()
    }

    fun point(c: Context, i: Int): PointF? {
        val sp = p(c)
        if (!sp.contains("x$i")) return null
        return PointF(sp.getFloat("x$i", 0f), sp.getFloat("y$i", 0f))
    }

    fun calibrated(c: Context) = names.indices.all { point(c, it) != null }

    /** Vị trí ô mèo thứ n (1..10) bằng cách nội suy từ 4 góc đã hiệu chuẩn. */
    fun slot(c: Context, n: Int): PointF? {
        val a = point(c, 0) ?: return null
        val b = point(c, 1) ?: return null
        val cc = point(c, 2) ?: return null
        val d = point(c, 3) ?: return null
        val row = (n - 1) / 5
        val col = (n - 1) % 5
        val t = col / 4f
        val topX = a.x + (b.x - a.x) * t
        val topY = a.y + (b.y - a.y) * t
        val botX = cc.x + (d.x - cc.x) * t
        val botY = cc.y + (d.y - cc.y) * t
        return PointF(topX + (botX - topX) * row, topY + (botY - topY) * row)
    }

    fun cannonSec(c: Context) = p(c).getInt("cannon", 15)
    fun workerSec(c: Context) = p(c).getInt("worker", 5)
    fun gapMs(c: Context) = p(c).getInt("gap", 60)
    fun orderStr(c: Context) = p(c).getString("order", "10,9,8,7,6,5,4,3,2,1")!!
    fun order(c: Context): List<Int> =
        orderStr(c).split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..10 }

    fun smart(c: Context) = p(c).getBoolean("smart", true)
    fun sens(c: Context) = p(c).getInt("sens", 85).coerceIn(50, 99)

    fun saveSettings(
        c: Context, cannon: Int, worker: Int, gap: Int, order: String,
        smart: Boolean, sens: Int
    ) {
        p(c).edit().putInt("cannon", cannon).putInt("worker", worker)
            .putInt("gap", gap.coerceAtLeast(20)).putString("order", order)
            .putBoolean("smart", smart).putInt("sens", sens.coerceIn(50, 99)).apply()
    }
}
