package com.kakuritu.wingrdpad.vn

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat

/**
 * 550ms 長押しで 0→100% のプログレスを表示し、100% 到達時に 1 回だけ発火するボタン。
 *
 * 指を離す・キャンセルするとプログレスは破棄され、発火しない。
 * 発火後は指を離すまで再発火しない。
 */
class HoldProgressButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var label: String = ""
        set(value) {
            field = value
            contentDescription = value
            invalidate()
        }

    var hint: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var labelTextSizeSp: Float = 18f

    var fillStartColor: Int = ContextCompat.getColor(context, R.color.btn_save_progress)
        set(value) {
            field = value
            invalidate()
        }

    var fillEndColor: Int = fillStartColor
        set(value) {
            field = value
            invalidate()
        }

    var holdDurationMs: Long = 550L

    var onComplete: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val cornerRadius = 4f * density
    private val strokeWidth = 1.5f * density
    private val outerRect = RectF()
    private val fillRect = RectF()

    private val backgroundColor = ContextCompat.getColor(context, R.color.key)
    private val borderColor = ContextCompat.getColor(context, R.color.key_border)
    private val normalTextColor = ContextCompat.getColor(context, R.color.key_text)
    private val normalHintColor = ContextCompat.getColor(context, R.color.key_text_muted)

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = backgroundColor
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@HoldProgressButton.strokeWidth
        color = borderColor
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }

    private var pressed = false
    private var fired = false
    private var progress = 0f
    private var animator: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
        isHapticFeedbackEnabled = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = (112 * density).toInt()
        val desiredHeight = (58 * density).toInt()
        setMeasuredDimension(
            resolveSize(desiredWidth, widthMeasureSpec),
            resolveSize(desiredHeight, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        outerRect.set(strokeWidth, strokeWidth, width - strokeWidth, height - strokeWidth)
        canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, backgroundPaint)

        if (progress > 0f) {
            canvas.save()
            canvas.clipRect(0f, 0f, width * progress, height.toFloat())
            fillPaint.color = blend(fillStartColor, fillEndColor, progress)
            canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, fillPaint)
            canvas.restore()
        }

        canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, borderPaint)

        val filled = progress > 0.42f
        labelPaint.color = if (filled) Color.WHITE else normalTextColor
        hintPaint.color = if (filled) 0xE6FFFFFF.toInt() else normalHintColor
        labelPaint.textSize = labelTextSizeSp * density
        hintPaint.textSize = 10f * density

        val hasHint = hint.isNotEmpty()
        val labelHeight = labelPaint.descent() - labelPaint.ascent()
        val hintHeight = hintPaint.descent() - hintPaint.ascent()
        val gap = 2f * density
        val totalHeight = labelHeight + if (hasHint) gap + hintHeight else 0f
        val top = (height - totalHeight) / 2f
        val centerX = width / 2f

        canvas.drawText(label, centerX, top - labelPaint.ascent(), labelPaint)
        if (hasHint) {
            canvas.drawText(
                hint,
                centerX,
                top + labelHeight + gap - hintPaint.ascent(),
                hintPaint,
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!isEnabled) return false
                startHold()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelHold()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun startHold() {
        animator?.cancel()
        animator = null
        fired = false
        pressed = true
        progress = 0f
        invalidate()

        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = holdDurationMs
            interpolator = LinearInterpolator()
            addUpdateListener { animation ->
                progress = animation.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (!pressed || fired) return
                    fired = true
                    progress = 1f
                    invalidate()
                    performHapticFeedback(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            HapticFeedbackConstants.CONFIRM
                        } else {
                            HapticFeedbackConstants.LONG_PRESS
                        }
                    )
                    onComplete?.invoke()
                }
            })
            start()
        }
    }

    private fun cancelHold() {
        if (!pressed) return
        pressed = false
        animator?.cancel()
        animator = null
        progress = 0f
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelHold()
        super.onDetachedFromWindow()
    }

    private fun blend(start: Int, end: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val a = (Color.alpha(start) + (Color.alpha(end) - Color.alpha(start)) * t).toInt()
        val r = (Color.red(start) + (Color.red(end) - Color.red(start)) * t).toInt()
        val g = (Color.green(start) + (Color.green(end) - Color.green(start)) * t).toInt()
        val b = (Color.blue(start) + (Color.blue(end) - Color.blue(start)) * t).toInt()
        return Color.argb(a, r, g, b)
    }
}
