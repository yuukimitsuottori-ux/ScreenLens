package com.screenlens

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import kotlin.math.hypot
import kotlin.math.min

/** Tombol melayang: ketuk = terjemahkan, tahan = mode otomatis, seret = pindahkan. */
class FloatingButton(
    context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
    private val onDrag: (Int, Int) -> Unit,
) : View(context) {

    enum class State { IDLE, BUSY, AUTO }

    private val d = resources.displayMetrics.density
    private var angle = 0f
    private val spinner = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 900
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { angle = it.animatedValue as Float; invalidate() }
    }

    var state: State = State.IDLE
        set(v) {
            field = v
            if (v == State.BUSY) { if (!spinner.isRunning) spinner.start() } else spinner.cancel()
            invalidate()
        }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 3f * d
        strokeCap = Paint.Cap.ROUND; color = Color.WHITE
    }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD; textSize = 18f * d
    }

    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private var longFired = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val longRunnable = Runnable {
        longFired = true
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onLongPress()
    }

    init { setLayerType(LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = min(cx, cy) - 5f * d
        val (c1, c2) = when (state) {
            State.IDLE -> 0xFF7B6CFF.toInt() to 0xFF3D2FD1.toInt()
            State.AUTO -> 0xFF19D3B4.toInt() to 0xFF008F7A.toInt()
            State.BUSY -> 0xFFFFA94D.toInt() to 0xFFE8590C.toInt()
        }
        fill.shader = LinearGradient(0f, 0f, width.toFloat(), height.toFloat(), c1, c2, Shader.TileMode.CLAMP)
        fill.setShadowLayer(5f * d, 0f, 2f * d, 0x66000000)
        canvas.drawCircle(cx, cy, r, fill)

        if (state == State.BUSY) {
            val inset = 9f * d
            canvas.drawArc(RectF(inset, inset, width - inset, height - inset), angle, 110f, false, ring)
        } else {
            canvas.drawText("文A", cx, cy - (txt.ascent() + txt.descent()) / 2f, txt)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; lastX = downX; lastY = downY
                moved = false; longFired = false
                postDelayed(longRunnable, 550)
                animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).start()
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && hypot(e.rawX - downX, e.rawY - downY) > slop) {
                    moved = true
                    removeCallbacks(longRunnable)
                }
                if (moved) {
                    onDrag((e.rawX - lastX).toInt(), (e.rawY - lastY).toInt())
                    lastX = e.rawX; lastY = e.rawY
                }
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longRunnable)
                animate().scaleX(1f).scaleY(1f).setDuration(80).start()
                if (!moved && !longFired) onTap()
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longRunnable)
                animate().scaleX(1f).scaleY(1f).setDuration(80).start()
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        spinner.cancel()
        removeCallbacks(longRunnable)
        super.onDetachedFromWindow()
    }
}
