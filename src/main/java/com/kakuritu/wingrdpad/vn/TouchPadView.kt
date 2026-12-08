package com.kakuritu.wingrdpad.vn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat

class TouchPadView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    interface Listener {
        fun onMove(dx: Int, dy: Int)
        fun onTap(btn: String)
        fun onButton(btn: String, down: Boolean)
        fun onScroll(dx: Int, dy: Int)
    }

    var listener: Listener? = null
    var sensitivity = 1.5f
    var scrollFactor = 2.0f

    private enum class Gesture { IDLE, MOVE, SCROLL, TWO_FINGER_SCROLL, BUTTON_LEFT }

    private var gesture = Gesture.IDLE
    private var activePointerId = -1
    private var movePointerId = -1
    private var scrollPointerA = -1
    private var scrollPointerB = -1
    private var longPressFired = false
    private var suppressTap = false
    private var leftButtonHeld = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastAX = 0f
    private var lastAY = 0f
    private var lastBX = 0f
    private var lastBY = 0f
    private var downTime = 0L
    private var totalDist = 0f

    private val bgPaint = Paint().apply { color = ContextCompat.getColor(context, R.color.touch_bg) }

    override fun onDraw(canvas: Canvas) {
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val action = event.actionMasked
        val pointers = event.pointerCount

        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointers == 1) {
                    activePointerId = event.getPointerId(0)
                    movePointerId = activePointerId
                    lastX = event.getX(0); lastY = event.getY(0)
                    downTime = event.downTime
                    gesture = Gesture.MOVE; longPressFired = false
                    suppressTap = false; totalDist = 0f
                } else if (pointers == 2) {
                    scrollPointerA = event.getPointerId(0)
                    scrollPointerB = event.getPointerId(1)
                    lastAX = event.getX(0); lastAY = event.getY(0)
                    lastBX = event.getX(1); lastBY = event.getY(1)
                    gesture = Gesture.TWO_FINGER_SCROLL
                }
            }

            MotionEvent.ACTION_MOVE -> {
                when (gesture) {
                    Gesture.MOVE -> {
                        val idx = event.findPointerIndex(movePointerId)
                        if (idx >= 0) {
                            val x = event.getX(idx); val y = event.getY(idx)
                            var dx = (x - lastX) * sensitivity
                            var dy = (y - lastY) * sensitivity
                            totalDist += kotlin.math.hypot(x - lastX, y - lastY)
                            if (!longPressFired && totalDist >= 15f) {
                                longPressFired = true; leftButtonHeld = true
                                suppressTap = true
                                listener?.onButton("left", true)
                            }
                            lastX = x; lastY = y
                            listener?.onMove(dx.toInt(), dy.toInt())
                        }
                    }

                    Gesture.TWO_FINGER_SCROLL -> {
                        val aIdx = event.findPointerIndex(scrollPointerA)
                        val bIdx = event.findPointerIndex(scrollPointerB)
                        if (aIdx >= 0 && bIdx >= 0) {
                            val ax = event.getX(aIdx); val ay = event.getY(aIdx)
                            val bx = event.getX(bIdx); val by = event.getY(bIdx)
                            val prevCY = (lastAY + lastBY) / 2f
                            val currCY = (ay + by) / 2f
                            var dy = ((prevCY - currCY) * scrollFactor).toInt()
                            if (dy != 0) listener?.onScroll(0, dy)
                            lastAX = ax; lastAY = ay; lastBX = bx; lastBY = by
                        }
                    }
                    else -> {}
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                when (gesture) {
                    Gesture.MOVE -> {
                        if (!longPressFired && totalDist < 15f) {
                            listener?.onTap("left")
                        } else if (leftButtonHeld) {
                            leftButtonHeld = false; listener?.onButton("left", false)
                        }
                    }
                    Gesture.TWO_FINGER_SCROLL -> {
                        val d0 = kotlin.math.hypot(lastAX - event.getX(0), lastAY - event.getY(0))
                        val d1 = kotlin.math.hypot(lastBX - event.getX(1), lastBY - event.getY(1))
                        if ((d0 + d1) < 20f && System.currentTimeMillis() - downTime < 300) {
                            listener?.onTap("right")
                        }
                    }
                    else -> {}
                }

                if (action == MotionEvent.ACTION_UP || event.pointerCount == 0) {
                    activePointerId = -1; movePointerId = -1
                    scrollPointerA = -1; scrollPointerB = -1
                    gesture = Gesture.IDLE; longPressFired = false
                    suppressTap = false; leftButtonHeld = false
                } else if (action == MotionEvent.ACTION_POINTER_UP) {
                    val remainingIdx = if (event.getPointerId(0) in listOf(scrollPointerA, scrollPointerB, movePointerId)) 1 else 0
                    val pid = event.getPointerId(remainingIdx)
                    when (pid) {
                        scrollPointerA -> scrollPointerA = -1
                        scrollPointerB -> scrollPointerB = -1
                        in listOf(movePointerId, activePointerId) -> {
                            movePointerId = -1; activePointerId = -1; gesture = Gesture.IDLE
                        }
                    }
                    if (event.pointerCount == 1 && scrollPointerB >= 0) {
                        val idx = event.findPointerIndex(scrollPointerA.takeIf { it >= 0 } ?: scrollPointerB)
                        if (idx >= 0) {
                            movePointerId = event.getPointerId(idx)
                            lastX = event.getX(idx); lastY = event.getY(idx)
                            gesture = Gesture.MOVE; scrollPointerB = -1
                        }
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                if (leftButtonHeld) { leftButtonHeld = false; listener?.onButton("left", false) }
                activePointerId = -1; movePointerId = -1
                scrollPointerA = -1; scrollPointerB = -1; gesture = Gesture.IDLE
            }
        }
        return true
    }
}
