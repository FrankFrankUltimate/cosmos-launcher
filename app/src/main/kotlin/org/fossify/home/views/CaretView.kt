package org.fossify.home.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

class CaretView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var isPointingDown: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    var caretColor: Int = Color.WHITE
        set(value) {
            field = value
            paint.color = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = caretColor
    }

    private val path = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        path.reset()
        val w = width.toFloat()
        val h = height.toFloat()
        if (isPointingDown) {
            path.moveTo(0f, 0f)
            path.lineTo(w, 0f)
            path.lineTo(w / 2f, h)
            path.close()
        } else {
            path.moveTo(0f, h)
            path.lineTo(w, h)
            path.lineTo(w / 2f, 0f)
            path.close()
        }
        canvas.drawPath(path, paint)
    }
}
