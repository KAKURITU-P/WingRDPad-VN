package com.kakuritu.wingrdpad.vn

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

/**
 * 接続状態を示す小さなインジケータ。
 *
 * 接続中は緑、切断・再接続中は赤、それ以外はグレーの点を表示する。
 * 文字の代わりに色で状態を伝え、読み上げ用に contentDescription を持つ。
 */
class ConnectionDot @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var dotColor: Int = Color.GRAY

    init {
        isClickable = false
        isFocusable = false
    }

    /** 色と読み上げ用の説明をまとめて更新する。 */
    fun setState(color: Int, description: String) {
        dotColor = color
        contentDescription = description
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(width, height) * 0.18f
            .coerceAtMost(6f * density)
        if (radius <= 0f) return

        haloPaint.color = Color.argb(
            38,
            Color.red(dotColor),
            Color.green(dotColor),
            Color.blue(dotColor),
        )
        canvas.drawCircle(cx, cy, radius * 2.1f, haloPaint)

        dotPaint.color = dotColor
        canvas.drawCircle(cx, cy, radius, dotPaint)
    }
}
