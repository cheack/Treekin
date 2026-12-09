package app.familygem.geni.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi

/**
 * Paints [source] blurred behind itself, then [tint] over it: the frosted background of a bar laid over the page.
 *
 * From Android 12 the page is recorded into a [RenderNode] with a blur effect. The recording draws the page's children by reference
 * (their own display lists), so a scroll or any change inside the page shows through without this view being redrawn: it records again
 * only after a layout (a size or position change). Before Android 12 there is no blur, and [opaqueTint] is painted instead.
 */
class BackdropBlurView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    /** The view whose content shows blurred behind this one; it must not contain this view. */
    var source: View? = null
        set(value) {
            if (field === value) return
            field?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(relayout)
            field = value
            if (isAttachedToWindow) value?.viewTreeObserver?.addOnGlobalLayoutListener(relayout)
            invalidate()
        }

    /** Painted over the blur. */
    var tint: Int = 0
        set(value) {
            field = value
            invalidate()
        }

    /** Painted when there is no blur (before Android 12, or a software canvas). */
    var opaqueTint: Int = 0
        set(value) {
            field = value
            invalidate()
        }

    /** The blur radius in pixels. */
    var radius: Float = 24f * resources.displayMetrics.density

    private val relayout = ViewTreeObserver.OnGlobalLayoutListener { invalidate() }
    private val node: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) RenderNode("backdrop") else null
    private val here = IntArray(2)
    private val there = IntArray(2)

    /** Takes no height of its own: inside a wrap-content parent it is stretched to what the bar it backs measured. */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY) MeasureSpec.getSize(heightMeasureSpec) else 0
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), height)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        source?.viewTreeObserver?.addOnGlobalLayoutListener(relayout)
    }

    override fun onDetachedFromWindow() {
        source?.viewTreeObserver?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(relayout)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val page = source
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canvas.isHardwareAccelerated && page != null && width > 0 && height > 0) {
            blur(canvas, page)
            canvas.drawColor(tint)
        } else canvas.drawColor(opaqueTint)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun blur(canvas: Canvas, page: View) {
        val node = node as RenderNode
        getLocationInWindow(here)
        page.getLocationInWindow(there)
        node.setPosition(0, 0, width, height)
        node.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        val recording = node.beginRecording(width, height)
        recording.translate((there[0] - here[0]).toFloat(), (there[1] - here[1]).toFloat())
        page.draw(recording)
        node.endRecording()
        canvas.drawRenderNode(node)
    }
}
