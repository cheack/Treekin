package app.familygem.geni

import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView

/** A portrait clipped to a circle by the canvas itself, so that it is round also when the Tree is drawn to a bitmap or a PDF for export. */
class RoundImageView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : AppCompatImageView(context, attrs) {

    private val clip = Path()

    override fun onDraw(canvas: Canvas) {
        clip.rewind()
        clip.addOval(RectF(0f, 0f, width.toFloat(), height.toFloat()), Path.Direction.CW)
        val saved = canvas.save()
        canvas.clipPath(clip)
        super.onDraw(canvas)
        canvas.restoreToCount(saved)
    }
}
