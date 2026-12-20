package com.screenlens

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.TypedValue
import android.view.View

/** Menggambar hasil terjemahan tepat di atas teks asli. */
class ResultsOverlayView(context: Context) : View(context) {

    data class Block(val rect: Rect, val text: String, val bg: Int)

    private class Laid(val rect: RectF, val bg: Int, val layout: StaticLayout, val dy: Float)

    private var items: List<Laid> = emptyList()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val d = resources.displayMetrics.density

    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    fun setBlocks(blocks: List<Block>) {
        items = blocks.map { layout(it) }
        invalidate()
    }

    fun clear() {
        items = emptyList()
        invalidate()
    }

    private fun luminance(c: Int) =
        (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

    private fun build(text: String, tp: TextPaint, w: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, tp, w)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()

    private fun layout(b: Block): Laid {
        val pad = 3f * d
        val rect = RectF(b.rect).apply { inset(-pad, -pad / 2f) }
        val fg = if (luminance(b.bg) > 0.55f) 0xFF111111.toInt() else Color.WHITE
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = fg }
        val w = rect.width().toInt().coerceAtLeast(1)

        val minPx = sp(9f)
        val maxPx = maxOf(minPx, minOf(rect.height(), sp(40f)))
        var lo = minPx
        var hi = maxPx
        var best = minPx
        repeat(9) {
            val mid = (lo + hi) / 2f
            tp.textSize = mid
            if (build(b.text, tp, w).height <= rect.height()) {
                best = mid; lo = mid
            } else hi = mid
        }
        tp.textSize = best
        val sl = build(b.text, tp, w)
        if (sl.height > rect.height()) rect.bottom = rect.top + sl.height
        val dy = maxOf(0f, (rect.height() - sl.height) / 2f)
        return Laid(rect, b.bg, sl, dy)
    }

    override fun onDraw(canvas: Canvas) {
        for (it in items) {
            bgPaint.color = Color.argb(238, Color.red(it.bg), Color.green(it.bg), Color.blue(it.bg))
            canvas.drawRoundRect(it.rect, 6f * d, 6f * d, bgPaint)
            canvas.save()
            canvas.translate(it.rect.left, it.rect.top + it.dy)
            it.layout.draw(canvas)
            canvas.restore()
        }
    }
}
