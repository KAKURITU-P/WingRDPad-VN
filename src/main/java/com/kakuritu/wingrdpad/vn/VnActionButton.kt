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
import androidx.core.content.ContextCompat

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
    private val cornerRadius = 4f * density
    private val strokeWidth = 1.5f * density
    private val accentBarWidth = 5f * density
    private val rect = RectF()
    private val accentBarRect = RectF()

    private val surfaceColor = ContextCompat.getColor(context, R.color.key)
    private val pressedColor = ContextCompat.getColor(context, R.color.key_pressed)
    private val borderColor = ContextCompat.getColor(context, R.color.key_border)
    private val labelColor = ContextCompat.getColor(context, R.color.key_text)
    private val mappingColor = ContextCompat.getColor(context, R.color.key_text_muted)

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@VnActionButton.strokeWidth
        color = borderColor
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = labelColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }
    private val mappingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = mappingColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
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
        backgroundPaint.color = if (pressed) pressedColor else surfaceColor
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, backgroundPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)

        // 左端のアクセントバー（WingRDP のキーに合わせた控えめな色分け）
        val barInset = 6f * density
        accentBarRect.set(
            strokeWidth + 1.5f * density,
            strokeWidth + barInset,
            strokeWidth + 1.5f * density + accentBarWidth,
            height - strokeWidth - barInset,
        )
        accentPaint.color = accentColor
        canvas.drawRoundRect(
            accentBarRect,
            accentBarWidth / 2f,
            accentBarWidth / 2f,
            accentPaint,
        )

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
}
