package com.kakuritu.wingrdpad.vn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View

/**
 * VN 操作用の大きなアクションボタン。
 * タップで [onTrigger] を呼び、割り当てキーを小さく表示する。
 */
class VnActionButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var label: String = ""
        set(value) {
            field = value
            contentDescription = value
            invalidate()
        }

    var mappingText: String = ""
        set(value) {
            field = value
            invalidate()
        }

    var accentColor: Int = Color.parseColor("#3D7EA6")
        set(value) {
            field = value
            invalidate()
        }

    var labelTextSizeSp: Float = 24f

    var onTrigger: (() -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val cornerRadius = 14f * density
    private val strokeWidth = 2f * density
    private val rect = RectF()

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@VnActionButton.strokeWidth
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val mappingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
    }

    private var pressed = false
    private var downX = 0f
    private var downY = 0f
    private var moved = false

    init {
        isClickable = true
        isFocusable = true
        isHapticFeedbackEnabled = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        rect.set(strokeWidth, strokeWidth, width - strokeWidth, height - strokeWidth)
        backgroundPaint.color = if (pressed) darken(accentColor, 0.16f) else accentColor
        borderPaint.color = lighten(accentColor, 0.25f)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, backgroundPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

        labelPaint.textSize = labelTextSizeSp * density
        mappingPaint.textSize = 11f * density

        val hasMapping = mappingText.isNotEmpty()
        val labelHeight = labelPaint.descent() - labelPaint.ascent()
        val mappingHeight = mappingPaint.descent() - mappingPaint.ascent()
        val gap = 6f * density
        val totalHeight = labelHeight + if (hasMapping) gap + mappingHeight else 0f
        val top = (height - totalHeight) / 2f
        val centerX = width / 2f

        canvas.drawText(label, centerX, top - labelPaint.ascent(), labelPaint)
        if (hasMapping) {
            canvas.drawText(
                mappingText,
                centerX,
                top + labelHeight + gap - mappingPaint.ascent(),
                mappingPaint,
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!isEnabled) return false
                pressed = true
                moved = false
                downX = event.x
                downY = event.y
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pressed) {
                    val slop = 18f * density
                    if (kotlin.math.abs(event.x - downX) > slop ||
                        kotlin.math.abs(event.y - downY) > slop
                    ) {
                        moved = true
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasPressed = pressed
                pressed = false
                invalidate()
                if (wasPressed && !moved) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onTrigger?.invoke()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = false
                moved = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun darken(color: Int, amount: Float): Int = blend(color, Color.BLACK, amount)

    private fun lighten(color: Int, amount: Float): Int = blend(color, Color.WHITE, amount)

    private fun blend(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        return Color.argb(
            (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * f).toInt(),
            (Color.red(a) + (Color.red(b) - Color.red(a)) * f).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * f).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f).toInt(),
        )
    }
}
