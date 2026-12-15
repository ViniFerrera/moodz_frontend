package com.moodz.ui.widgets

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.moodz.R

/**
 * Anel de progresso circular no estilo Samsung Health.
 * Define o progresso com [setProgress] (0f..1f) com animação.
 */
class RingProgressView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private var strokeWidthPx = dp(14f)
    private var progress = 0f
    private var ringColor = ContextCompat.getColor(context, R.color.green_primary)
    private var trackColor = ContextCompat.getColor(context, R.color.track_background)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = trackColor
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = ringColor
    }
    private val oval = RectF()

    init {
        context.obtainStyledAttributes(attrs, R.styleable.RingProgressView).apply {
            strokeWidthPx = getDimension(R.styleable.RingProgressView_ringStrokeWidth, strokeWidthPx)
            ringColor = getColor(R.styleable.RingProgressView_ringColor, ringColor)
            recycle()
        }
        trackPaint.strokeWidth = strokeWidthPx
        arcPaint.strokeWidth = strokeWidthPx
        arcPaint.color = ringColor
    }

    fun setRingColor(color: Int) {
        ringColor = color
        arcPaint.color = color
        invalidate()
    }

    fun setProgress(value: Float, animate: Boolean = true) {
        val target = value.coerceIn(0f, 1f)
        if (!animate) {
            progress = target
            invalidate()
            return
        }
        ValueAnimator.ofFloat(progress, target).apply {
            duration = 800
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = strokeWidthPx / 2f + dp(2f)
        oval.set(pad, pad, width - pad, height - pad)
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        canvas.drawArc(oval, -90f, 360f * progress, false, arcPaint)
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
}
