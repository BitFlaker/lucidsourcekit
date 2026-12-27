package com.bitflaker.lucidsourcekit.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.bitflaker.lucidsourcekit.R
import com.bitflaker.lucidsourcekit.utils.attrColor
import com.bitflaker.lucidsourcekit.utils.dpToPx
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {
    companion object {
        internal const val SAMPLE_INTERVAL_MS = 64L
    }

    private var next = 0
    private var envelope = 0f
    private var lastSampleAt = 0L
    private val levels = FloatArray(1024)
    private val lineWidth = 2.2f.dpToPx
    private val spacing = 5f.dpToPx
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.attrColor(R.attr.colorOutline)
        strokeCap = Paint.Cap.ROUND
        strokeWidth = lineWidth
    }

    override fun onDraw(canvas: Canvas) {
        val center = height / 2f

        val phase = ((SystemClock.elapsedRealtime() - lastSampleAt) / SAMPLE_INTERVAL_MS.toFloat()).coerceIn(0f, 1f)
        val availableWidth = width - paint.strokeWidth
        val columns = if (availableWidth < 0f) {
            0
        } else {
            (floor(availableWidth / spacing).toInt() + 1).coerceAtMost(levels.size - 1)
        }

        for (age in 0 until columns) {
            val current = levels[(next - 1 - age + levels.size) % levels.size]
            val previous = levels[(next - 2 - age + levels.size) % levels.size]
            val level = previous + (current - previous) * phase

            val totalSpan = (columns - 1) * spacing
            val startX = width - (width - totalSpan) / 2f
            val x = startX - age * spacing
            val half = max(0.5f, level * (center - paint.strokeWidth))
            canvas.drawLine(x, center - half, x, center + half, paint)
        }

        if (phase < 1f) postInvalidateOnAnimation()
    }

    fun sample(amplitude: Int) {
        val peak = sqrt((amplitude / Short.MAX_VALUE.toFloat()).coerceIn(0f, 1f))

        envelope += (peak - envelope) * if (peak >= envelope) .72f else .32f
        levels[next] = envelope
        next = (next + 1) % levels.size
        lastSampleAt = SystemClock.elapsedRealtime()

        postInvalidateOnAnimation()
    }

    fun clear() {
        next = 0
        envelope = 0f
        lastSampleAt = 0L
        levels.fill(0f)
        invalidate()
    }
}
