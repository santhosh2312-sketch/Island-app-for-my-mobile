package com.santhosh.island

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import kotlin.math.min
import kotlin.math.sin

/** Animated music bars shown on the right of the island. */
class EqualizerView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var color: Int = Color.WHITE
        set(v) { field = v; invalidate() }
    var active: Boolean = true
        set(v) { field = v; invalidate() }

    override fun onDraw(c: Canvas) {
        paint.color = color
        val n = 4
        val gap = width * 0.14f
        val bw = (width - gap * (n - 1)) / n
        val t = SystemClock.uptimeMillis() / 1000f
        for (i in 0 until n) {
            val f = if (active) 0.3f + 0.7f * (0.5f + 0.5f * sin(t * (5f + i * 1.7f) + i * 1.3f)) else 0.22f
            val h = height * f
            val l = i * (bw + gap)
            c.drawRoundRect(l, (height - h) / 2f, l + bw, (height + h) / 2f, bw / 2f, bw / 2f, paint)
        }
        if (active) postInvalidateOnAnimation()
    }
}

/** Prev / play / pause / next icons drawn by hand (no drawables needed). */
class ControlButton(ctx: Context, var kind: Int) : View(ctx) {
    companion object {
        const val PREV = 0
        const val PLAY = 1
        const val PAUSE = 2
        const val NEXT = 3
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    init { isClickable = true }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        paint.color = Color.WHITE
        paint.alpha = if (isPressed) 110 else 255
        val cx = width / 2f
        val cy = height / 2f
        val s = min(width, height) * 0.30f
        path.reset()
        when (kind) {
            PLAY -> {
                path.moveTo(cx - s * 0.7f, cy - s)
                path.lineTo(cx - s * 0.7f, cy + s)
                path.lineTo(cx + s, cy)
                path.close()
                c.drawPath(path, paint)
            }
            PAUSE -> {
                val w = s * 0.55f
                c.drawRoundRect(cx - s * 0.85f, cy - s, cx - s * 0.85f + w, cy + s, w / 4f, w / 4f, paint)
                c.drawRoundRect(cx + s * 0.85f - w, cy - s, cx + s * 0.85f, cy + s, w / 4f, w / 4f, paint)
            }
            NEXT -> {
                path.moveTo(cx - s, cy - s * 0.8f)
                path.lineTo(cx - s, cy + s * 0.8f)
                path.lineTo(cx + s * 0.5f, cy)
                path.close()
                c.drawPath(path, paint)
                c.drawRect(cx + s * 0.6f, cy - s * 0.8f, cx + s * 0.95f, cy + s * 0.8f, paint)
            }
            PREV -> {
                path.moveTo(cx + s, cy - s * 0.8f)
                path.lineTo(cx + s, cy + s * 0.8f)
                path.lineTo(cx - s * 0.5f, cy)
                path.close()
                c.drawPath(path, paint)
                c.drawRect(cx - s * 0.95f, cy - s * 0.8f, cx - s * 0.6f, cy + s * 0.8f, paint)
            }
        }
    }
}

class ProgressBarView(ctx: Context) : View(ctx) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var progress: Float = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var color: Int = Color.WHITE
        set(v) { field = v; invalidate() }

    override fun onDraw(c: Canvas) {
        val r = height / 2f
        paint.color = 0x33FFFFFF
        c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, paint)
        if (progress > 0f) {
            paint.color = color
            c.drawRoundRect(0f, 0f, width * progress, height.toFloat(), r, r, paint)
        }
    }
}
