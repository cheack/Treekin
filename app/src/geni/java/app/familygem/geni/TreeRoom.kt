package app.familygem.geni

/**
 * Where the Tree may pan so that a card can come out from under the buttons at one side of the view: [left] and [right] are the
 * pixels those buttons cover. With no room on either side it gives what `MoveLayout.panTo` did upstream.
 */
object TreeRoom {

    /**
     * The horizontal scroll for [x] (the scaled content's left edge at the view's left is 0), [contentWidth] wide content in a
     * [width] wide view: no empty space beyond the buttons, and content narrower than the free part centered in it.
     */
    @JvmStatic
    fun panX(x: Int, contentWidth: Float, width: Int, left: Int, right: Int): Int {
        val free = width - left - right
        var result = x
        if (contentWidth - result < free + left) result = (contentWidth - free - left).toInt() // Space on the right
        if (result < -left) result = minOf(-left, ((contentWidth - free) / 2).toInt() - left) // Space on the left
        return result
    }
}
