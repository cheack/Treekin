package app.familygem.geni.ui

import android.view.View

/**
 * Keeps a page's column readable on a wide window: at most [MAX_DP] wide, centered, by growing the column's side padding.
 * On a phone the padding stays the page's own gutter.
 */
object ReadableWidth {

    /** Account, the sync backlog and the profile screens. */
    const val MAX_DP = 720
    /** Sign-in. */
    const val NARROW_DP = 480

    /** The padding on each side of a [widthPx] wide column so that its content is at most [maxPx] wide, never less than [gutterPx]. */
    fun sidePadding(widthPx: Int, gutterPx: Int, maxPx: Int): Int = maxOf(gutterPx, (widthPx - maxPx) / 2)

    /** Pads [column] to [maxDp] of content whenever [column]'s width changes; its own start padding is the gutter. */
    fun apply(column: View, maxDp: Int = MAX_DP) {
        val density = column.resources.displayMetrics.density
        val gutter = column.paddingStart
        val max = (maxDp * density).toInt()
        column.addOnLayoutChangeListener { view, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left == oldRight - oldLeft) return@addOnLayoutChangeListener
            val side = sidePadding(right - left, gutter, max)
            // Not inside this layout pass: a padding change asks for another one
            if (view.paddingStart != side || view.paddingEnd != side) view.post { view.setPaddingRelative(side, view.paddingTop, side, view.paddingBottom) }
        }
    }
}
