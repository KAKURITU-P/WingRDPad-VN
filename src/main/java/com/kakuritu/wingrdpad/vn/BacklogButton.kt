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
import kotlin.math.abs

/**
 * バックログ用ボタン。
 *
 * - タップ: 設定されたバックログ操作を 1 回送信
 * - 上下スワイプ: ホイールを連続送信
 *
 * スワイプ中はタップ扱いにしない。
 */
class BacklogButton @JvmOverloads constructor(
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

    var accentColor: Int = Color.parseColor("#6B5B95")
        set(value) {
            field = value
            invalidate()
        }

    var labelTextSizeSp: Float = 24f

    var onTrigger: (() -> Unit)? = null

    /** 1 ノッチ分のホイール量（±120）を送る。 */
    var onScroll: ((Int) -> Unit)? = null

    /**
     * フリック用コールバック（true=上方向）。
     * 有効な場合はスワイプ移動に追従せず、離したときに1回だけ呼ばれる。
     */
    var onFlick: ((Boolean) -> Unit)? = null

    /** true のとき、スワイプは連続ホイールではなくフリック1回として扱う。 */
    var flickMode: Boolean = false

    private val density = resources.displayMetrics.density
    private val cornerRadius = 4f * density
    private val strokeWidth = 1.5f * density
    private val accentBarWidth = 5f * density
    private val wheelStepPx = 34f * density
    private val flickThresholdPx = 36f * density
    private val flickMaxTimeMs = 1000L
    private val tapSlop = 18f * density
    private val tapMaxTimeMs = 500L

    private val rect = RectF()
    private val accentBarRect = RectF()
    private val surfaceColor = ContextCompat.getColor(context, R.color.key)
    private val pressedColor = ContextCompat.getColor(context, R.color.key_pressed)
    private val borderColor = ContextCompat.getColor(context, R.color.key_border)
    private val labelColor = ContextCompat.getColor(context, R.color.key_text)
    private val mappingColor = ContextCompat.getColor(context, R.color.key_text_muted)
    private val hintColor = ContextCompat.getColor(context, R.color.text_hint)

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = this@BacklogButton.strokeWidth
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
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = hintColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT
    }

    private var pressed = false
    private var moved = false
    private var downY = 0f
    private var lastY = 0f
    private var downTime = 0L
    private var accumulated = 0f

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
        hintPaint.textSize = 9f * density

        val hasMapping = mappingText.isNotEmpty()
        val labelHeight = labelPaint.descent() - labelPaint.ascent()
        val mappingHeight = mappingPaint.descent() - mappingPaint.ascent()
        val hintHeight = hintPaint.descent() - hintPaint.ascent()
        val gap = 5f * density
        val totalHeight = labelHeight + gap + mappingHeight + gap + hintHeight
        val top = (height - totalHeight) / 2f
        val centerX = width / 2f

        canvas.drawText(label, centerX, top - labelPaint.ascent(), labelPaint)
        var baseline = top + labelHeight + gap
        if (hasMapping) {
            canvas.drawText(mappingText, centerX, baseline - mappingPaint.ascent(), mappingPaint)
            baseline += mappingHeight + gap
        }
        canvas.drawText(
            context.getString(R.string.backlog_swipe_hint),
            centerX,
            baseline - hintPaint.ascent(),
            hintPaint,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!isEnabled) return false
                pressed = true
                moved = false
                downY = event.y
                lastY = event.y
                downTime = event.eventTime
                accumulated = 0f
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!pressed) return true
                val dy = event.y - lastY
                lastY = event.y
                if (!moved && abs(event.y - downY) > tapSlop) {
                    moved = true
                }
                if (moved && !flickMode) {
                    accumulated += dy
                    while (abs(accumulated) >= wheelStepPx) {
                        val scrollUp = accumulated < 0f
                        onScroll?.invoke(if (scrollUp) 120 else -120)
                        accumulated += if (scrollUp) wheelStepPx else -wheelStepPx
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val wasPressed = pressed
                val elapsed = event.eventTime - downTime
                pressed = false
                invalidate()
                if (wasPressed && flickMode && moved && elapsed <= flickMaxTimeMs) {
                    val totalDy = event.y - downY
                    if (abs(totalDy) >= flickThresholdPx) {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        onFlick?.invoke(totalDy < 0f)
                    }
                } else if (wasPressed && !moved && elapsed <= tapMaxTimeMs) {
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
