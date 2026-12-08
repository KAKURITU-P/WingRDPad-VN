package com.kakuritu.wingrdpad.vn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.hypot

/**
 * VN 入力用のフルエリア・トラックパッド。
 *
 * - 1 本指ドラッグ: カーソル移動
 * - 1 本指タップ: 左クリック
 * - 1 本指長押し: 左ボタン押下（ドラッグ可）、離すと解放
 * - 2 本指タップ: 右クリック
 * - 2 本指ドラッグ: スクロール
 * - 右端のスクロール帯: 1 本指でスクロール
 * - 下部のボタン: 左 / 右クリック（押しっぱなしでドラッグ可）
 */
class MousePadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        fun onMove(dx: Int, dy: Int)
        fun onTap(btn: String)
        fun onButton(btn: String, down: Boolean)
        fun onScroll(dx: Int, dy: Int)
    }

    private enum class Gesture {
        IDLE,
        MOVE,
        SCROLL,
        TWO_FINGER_SCROLL,
        BUTTON_LEFT,
        BUTTON_RIGHT,
    }

    var listener: Listener? = null
    var sensitivity = 1.5f
    var scrollFactor = 1.5f
    var naturalScroll = false

    private val handler = Handler(Looper.getMainLooper())
    private var gesture = Gesture.IDLE
    private var activePointerId = NO_POINTER
    private var movePointerId = NO_POINTER
    private var scrollPointerA = NO_POINTER
    private var scrollPointerB = NO_POINTER
    private var longPressFired = false
    private var suppressTap = false
    private var leftButtonHeld = false

    private var lastX = 0f
    private var lastY = 0f
    private var lastA_X = 0f
    private var lastA_Y = 0f
    private var lastB_X = 0f
    private var lastB_Y = 0f
    private var downTime = 0L
    private var totalDist = 0f
    private var scrollRemainderX = 0f
    private var scrollRemainderY = 0f
    private var twoFingerScrollSent = false

    private val density = resources.displayMetrics.density
    private val buttonStripHeightPx = 54f * density
    private val bgPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.touch_bg)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
        color = ContextCompat.getColor(context, R.color.touch_lane)
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.key_pressed)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val scrollPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.touch_handle)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val scrollAreaPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.touch_scroll)
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = ContextCompat.getColor(context, R.color.touch_lane_alt)
    }
    private val buttonPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.key)
    }
    private val buttonPressedPaint = Paint().apply {
        color = ContextCompat.getColor(context, R.color.key_pressed)
    }

    private val longPressRunnable = Runnable {
        if (gesture == Gesture.MOVE &&
            activePointerId != NO_POINTER &&
            totalDist < TAP_MAX_DIST
        ) {
            longPressFired = true
            leftButtonHeld = true
            suppressTap = true
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            listener?.onButton("left", true)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val stripTop = moveAreaBottom()
        val sLeft = scrollLeft()

        // 右端のスクロール帯（WingRDP Input 標準）
        canvas.drawRect(sLeft, 0f, width.toFloat(), height.toFloat(), scrollAreaPaint)
        canvas.drawLine(sLeft, 0f, sLeft, height.toFloat(), dividerPaint)

        drawButtonStrip(canvas, stripTop, sLeft)

        // 移動エリアのガイド（円形リング）
        val moveCenterX = sLeft / 2f
        val moveCenterY = stripTop / 2f
        val radius = minOf(sLeft, stripTop) * 0.30f
        if (radius > 0f) {
            canvas.drawCircle(moveCenterX, moveCenterY, radius, ringPaint)
        }
        guidePaint.textSize = minOf(26f * density, radius * 0.42f)
            .coerceAtLeast(12f * density)
        canvas.drawText(
            "TRACKPAD",
            moveCenterX,
            centeredBaseline(moveCenterY, guidePaint),
            guidePaint,
        )

        scrollPaint.textSize = minOf(14f * density, (width - sLeft) * 0.30f)
            .coerceAtLeast(9f * density)
        canvas.drawText(
            "SCROLL",
            (sLeft + width) / 2f,
            centeredBaseline(height / 2f, scrollPaint),
            scrollPaint,
        )
    }

    private fun moveAreaBottom(): Float =
        (height - buttonStripHeightPx).coerceAtLeast(0f)

    private fun scrollLeft(): Float = width * (1f - SCROLL_STRIP_RATIO)

    private fun isScrollZone(x: Float): Boolean = x >= scrollLeft()

    private fun centeredBaseline(centerY: Float, paint: Paint): Float =
        centerY - (paint.descent() + paint.ascent()) / 2f

    /**
     * 下部の左右クリックボタンを描画する（ラベルなし）。
     * 左半分 = 左クリック、右半分 = 右クリック。
     */
    private fun drawButtonStrip(canvas: Canvas, top: Float, right: Float) {
        val bottom = height.toFloat()
        if (top >= bottom || right <= 0f) return
        val midX = right / 2f

        canvas.drawRect(0f, top, right, bottom, buttonPaint)
        canvas.drawLine(0f, top, right, top, dividerPaint)
        canvas.drawLine(midX, top, midX, bottom, dividerPaint)

        if (gesture == Gesture.BUTTON_LEFT) {
            canvas.drawRect(0f, top, midX, bottom, buttonPressedPaint)
        }
        if (gesture == Gesture.BUTTON_RIGHT) {
            canvas.drawRect(midX, top, right, bottom, buttonPressedPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> handleDown(event)
            MotionEvent.ACTION_POINTER_DOWN -> handlePointerDown(event)
            MotionEvent.ACTION_MOVE -> handleMove(event)
            MotionEvent.ACTION_POINTER_UP -> handlePointerUp(event)
            MotionEvent.ACTION_UP -> finishGesture(event, cancelled = false)
            MotionEvent.ACTION_CANCEL -> finishGesture(event, cancelled = true)
        }
        return true
    }

    private fun handleDown(event: MotionEvent) {
        handler.removeCallbacks(longPressRunnable)
        resetGestureState()

        val id = event.getPointerId(event.actionIndex)
        val x = event.getX(event.actionIndex)
        val y = event.getY(event.actionIndex)
        activePointerId = id
        downTime = event.eventTime
        lastX = x
        lastY = y
        totalDist = 0f

        if (y >= moveAreaBottom()) {
            // 下部: 右端はスクロール帯、それ以外は左右クリックボタン
            if (isScrollZone(x)) {
                gesture = Gesture.SCROLL
                return
            }
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            if (x < scrollLeft() / 2f) {
                gesture = Gesture.BUTTON_LEFT
                listener?.onButton("left", true)
            } else {
                gesture = Gesture.BUTTON_RIGHT
                listener?.onButton("right", true)
            }
            invalidate()
            return
        }

        if (isScrollZone(x)) {
            // 右端スクロール帯: 1本指スクロール
            gesture = Gesture.SCROLL
            return
        }

        gesture = Gesture.MOVE
        handler.postDelayed(longPressRunnable, LONG_PRESS_TIME)
    }

    private fun handlePointerDown(event: MotionEvent) {
        val newId = event.getPointerId(event.actionIndex)
        when (gesture) {
            Gesture.MOVE, Gesture.SCROLL -> {
                handler.removeCallbacks(longPressRunnable)
                if (leftButtonHeld) return
                val firstId = activePointerId
                val firstIndex = event.findPointerIndex(firstId)
                if (firstIndex < 0) return

                gesture = Gesture.TWO_FINGER_SCROLL
                scrollPointerA = firstId
                scrollPointerB = newId
                lastA_X = event.getX(firstIndex)
                lastA_Y = event.getY(firstIndex)
                lastB_X = event.getX(event.actionIndex)
                lastB_Y = event.getY(event.actionIndex)
                scrollRemainderX = 0f
                scrollRemainderY = 0f
                twoFingerScrollSent = false
                totalDist = 0f
                downTime = event.eventTime
                activePointerId = NO_POINTER
            }
            Gesture.BUTTON_LEFT, Gesture.BUTTON_RIGHT -> {
                // ボタンを押したまま、もう一方の指でカーソルを動かせる（ドラッグ）
                if (movePointerId == NO_POINTER &&
                    event.getY(event.actionIndex) < moveAreaBottom() &&
                    !isScrollZone(event.getX(event.actionIndex))
                ) {
                    movePointerId = newId
                    setLastPosition(event, newId)
                }
            }
            Gesture.TWO_FINGER_SCROLL, Gesture.IDLE -> Unit
        }
    }

    private fun handleMove(event: MotionEvent) {
        when (gesture) {
            Gesture.MOVE -> moveActivePointer(event)
            Gesture.SCROLL -> scrollActivePointer(event)
            Gesture.TWO_FINGER_SCROLL -> scrollWithTwoPointers(event)
            Gesture.BUTTON_LEFT, Gesture.BUTTON_RIGHT -> moveHeldButtonPointer(event)
            Gesture.IDLE -> Unit
        }
    }

    private fun moveHeldButtonPointer(event: MotionEvent) {
        if (movePointerId == NO_POINTER) return
        val index = event.findPointerIndex(movePointerId)
        if (index < 0) return
        val x = event.getX(index)
        val y = event.getY(index)
        emitMove(x - lastX, y - lastY)
        lastX = x
        lastY = y
    }

    private fun moveActivePointer(event: MotionEvent) {
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) return
        val x = event.getX(index)
        val y = event.getY(index)
        val dx = x - lastX
        val dy = y - lastY
        totalDist += hypot(dx, dy)
        if (totalDist >= TAP_MAX_DIST && !leftButtonHeld) {
            handler.removeCallbacks(longPressRunnable)
        }
        emitMove(dx, dy)
        lastX = x
        lastY = y
    }

    private fun scrollActivePointer(event: MotionEvent) {
        val index = event.findPointerIndex(activePointerId)
        if (index < 0) return
        val x = event.getX(index)
        val y = event.getY(index)
        val direction = if (naturalScroll) -1f else 1f
        val scaledY = (y - lastY) * scrollFactor * direction + scrollRemainderY
        val scrollY = scaledY.toInt()
        scrollRemainderY = scaledY - scrollY
        if (scrollY != 0) listener?.onScroll(0, scrollY)
        lastX = x
        lastY = y
    }

    private fun scrollWithTwoPointers(event: MotionEvent) {
        val indexA = event.findPointerIndex(scrollPointerA)
        val indexB = event.findPointerIndex(scrollPointerB)
        if (indexA < 0 || indexB < 0) return
        val ax = event.getX(indexA)
        val ay = event.getY(indexA)
        val bx = event.getX(indexB)
        val by = event.getY(indexB)
        val midDx = (ax + bx - lastA_X - lastB_X) / 2f
        val midDy = (ay + by - lastA_Y - lastB_Y) / 2f
        totalDist += hypot(midDx, midDy)

        val direction = if (naturalScroll) -1f else 1f
        val scaledX = midDx * scrollFactor * direction + scrollRemainderX
        val scaledY = midDy * scrollFactor * direction + scrollRemainderY
        val scrollX = scaledX.toInt()
        val scrollY = scaledY.toInt()
        scrollRemainderX = scaledX - scrollX
        scrollRemainderY = scaledY - scrollY
        if (scrollX != 0 || scrollY != 0) {
            twoFingerScrollSent = true
            listener?.onScroll(scrollX, scrollY)
        }

        lastA_X = ax
        lastA_Y = ay
        lastB_X = bx
        lastB_Y = by
    }

    private fun handlePointerUp(event: MotionEvent) {
        val liftedId = event.getPointerId(event.actionIndex)
        when (gesture) {
            Gesture.TWO_FINGER_SCROLL -> handleTwoFingerPointerUp(event, liftedId)
            Gesture.MOVE, Gesture.SCROLL -> {
                if (liftedId == activePointerId) {
                    val remainingId = remainingPointerId(event, liftedId)
                    if (remainingId == NO_POINTER) {
                        if (leftButtonHeld) {
                            listener?.onButton("left", false)
                            leftButtonHeld = false
                        }
                        gesture = Gesture.IDLE
                        activePointerId = NO_POINTER
                    } else {
                        activePointerId = remainingId
                        setLastPosition(event, remainingId)
                        suppressTap = true
                    }
                }
            }
            Gesture.BUTTON_LEFT, Gesture.BUTTON_RIGHT -> {
                if (liftedId == movePointerId) movePointerId = NO_POINTER
                // ボタンを押していた指が離れたら、他の指が残っていても即座に解放する
                if (liftedId == activePointerId) {
                    listener?.onButton(
                        if (gesture == Gesture.BUTTON_LEFT) "left" else "right",
                        false,
                    )
                    invalidate()
                    val remainingId = remainingPointerId(event, liftedId)
                    if (remainingId == NO_POINTER) {
                        gesture = Gesture.IDLE
                        activePointerId = NO_POINTER
                    } else {
                        activePointerId = remainingId
                        setLastPosition(event, remainingId)
                        gesture = Gesture.MOVE
                        suppressTap = true
                        downTime = event.eventTime
                        totalDist = 0f
                    }
                }
            }
            Gesture.IDLE -> Unit
        }
    }

    private fun handleTwoFingerPointerUp(event: MotionEvent, liftedId: Int) {
        if (event.pointerCount == 2) {
            if (!twoFingerScrollSent &&
                totalDist < TAP_MAX_DIST &&
                event.eventTime - downTime < TAP_MAX_TIME
            ) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                listener?.onTap("right")
            }
            val remainingId = remainingPointerId(event, liftedId)
            scrollPointerA = NO_POINTER
            scrollPointerB = NO_POINTER
            if (remainingId == NO_POINTER) {
                gesture = Gesture.IDLE
                return
            }
            activePointerId = remainingId
            setLastPosition(event, remainingId)
            val inButtonStrip = lastY >= moveAreaBottom()
            gesture = when {
                inButtonStrip && isScrollZone(lastX) -> Gesture.SCROLL
                inButtonStrip && lastX < scrollLeft() / 2f -> {
                    listener?.onButton("left", true)
                    Gesture.BUTTON_LEFT
                }
                inButtonStrip -> {
                    listener?.onButton("right", true)
                    Gesture.BUTTON_RIGHT
                }
                isScrollZone(lastX) -> Gesture.SCROLL
                else -> Gesture.MOVE
            }
            if (gesture == Gesture.BUTTON_LEFT || gesture == Gesture.BUTTON_RIGHT) {
                invalidate()
            }
            longPressFired = false
            suppressTap = true
            downTime = event.eventTime
            totalDist = 0f
            return
        }

        if (liftedId == scrollPointerA || liftedId == scrollPointerB) {
            val previousId = if (liftedId == scrollPointerA) scrollPointerB else scrollPointerA
            val replacement = untrackedPointerId(event, liftedId, previousId)
            if (replacement == NO_POINTER) {
                gesture = Gesture.IDLE
                scrollPointerA = NO_POINTER
                scrollPointerB = NO_POINTER
            } else if (liftedId == scrollPointerA) {
                scrollPointerA = replacement
                setLastScrollPositions(event)
            } else {
                scrollPointerB = replacement
                setLastScrollPositions(event)
            }
        }
    }

    private fun finishGesture(event: MotionEvent, cancelled: Boolean) {
        handler.removeCallbacks(longPressRunnable)
        when (gesture) {
            Gesture.MOVE -> {
                if (leftButtonHeld) {
                    listener?.onButton("left", false)
                    leftButtonHeld = false
                } else if (!cancelled &&
                    !suppressTap &&
                    !longPressFired &&
                    totalDist < TAP_MAX_DIST &&
                    event.eventTime - downTime < TAP_MAX_TIME
                ) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    listener?.onTap("left")
                }
            }
            Gesture.TWO_FINGER_SCROLL -> {
                if (!cancelled &&
                    !twoFingerScrollSent &&
                    totalDist < TAP_MAX_DIST &&
                    event.eventTime - downTime < TAP_MAX_TIME
                ) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    listener?.onTap("right")
                }
            }
            Gesture.BUTTON_LEFT -> {
                listener?.onButton("left", false)
                invalidate()
            }
            Gesture.BUTTON_RIGHT -> {
                listener?.onButton("right", false)
                invalidate()
            }
            Gesture.SCROLL, Gesture.IDLE -> Unit
        }
        resetGestureState()
    }

    private fun remainingPointerId(
        event: MotionEvent,
        excludedId: Int,
        preferredId: Int = NO_POINTER,
    ): Int {
        if (preferredId != NO_POINTER &&
            preferredId != excludedId &&
            event.findPointerIndex(preferredId) >= 0
        ) return preferredId
        for (index in 0 until event.pointerCount) {
            val id = event.getPointerId(index)
            if (id != excludedId) return id
        }
        return NO_POINTER
    }

    private fun untrackedPointerId(
        event: MotionEvent,
        excludedA: Int,
        excludedB: Int,
    ): Int {
        for (index in 0 until event.pointerCount) {
            val id = event.getPointerId(index)
            if (id != excludedA && id != excludedB) return id
        }
        return NO_POINTER
    }

    private fun setLastPosition(event: MotionEvent, pointerId: Int) {
        val index = event.findPointerIndex(pointerId)
        if (index < 0) return
        lastX = event.getX(index)
        lastY = event.getY(index)
    }

    private fun setLastScrollPositions(event: MotionEvent) {
        val indexA = event.findPointerIndex(scrollPointerA)
        val indexB = event.findPointerIndex(scrollPointerB)
        if (indexA < 0 || indexB < 0) return
        lastA_X = event.getX(indexA)
        lastA_Y = event.getY(indexA)
        lastB_X = event.getX(indexB)
        lastB_Y = event.getY(indexB)
    }

    private fun emitMove(dx: Float, dy: Float) {
        val scaledX = (dx * sensitivity).toInt()
        val scaledY = (dy * sensitivity).toInt()
        if (scaledX != 0 || scaledY != 0) {
            listener?.onMove(scaledX, scaledY)
        }
    }

    private fun resetGestureState() {
        gesture = Gesture.IDLE
        activePointerId = NO_POINTER
        movePointerId = NO_POINTER
        scrollPointerA = NO_POINTER
        scrollPointerB = NO_POINTER
        longPressFired = false
        suppressTap = false
        leftButtonHeld = false
        totalDist = 0f
        scrollRemainderX = 0f
        scrollRemainderY = 0f
        twoFingerScrollSent = false
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longPressRunnable)
        if (leftButtonHeld) {
            listener?.onButton("left", false)
        }
        if (gesture == Gesture.BUTTON_LEFT) {
            listener?.onButton("left", false)
        } else if (gesture == Gesture.BUTTON_RIGHT) {
            listener?.onButton("right", false)
        }
        resetGestureState()
        super.onDetachedFromWindow()
    }

    companion object {
        private const val NO_POINTER = -1
        private const val SCROLL_STRIP_RATIO = 0.16f
        private const val TAP_MAX_DIST = 24f
        private const val TAP_MAX_TIME = 280L
        private const val LONG_PRESS_TIME = 420L
    }
}
