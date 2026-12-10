package app.familygem.geni.home

/**
 * How wide Home's feed is: one readable column, or on a wide window two columns side by side (upcoming at the start,
 * recent changes at the end, under the attention banner) once each column can be at least [COLUMN_MIN_DP] wide.
 */
object HomeColumns {
    const val GUTTER_DP = 16f
    const val GAP_DP = 24f
    const val COLUMN_MIN_DP = 360f
    /** The widest the two columns get together; wider windows leave equal space at the sides. */
    const val TWO_MAX_DP = 1200f

    /** The layout for a feed [widthDp] wide; [fontScale] widens the minimum column, as big text needs more room. */
    fun layout(widthDp: Float, fontScale: Float, oneMaxDp: Float): Layout {
        val columnMin = COLUMN_MIN_DP * maxOf(1f, fontScale)
        val two = widthDp - 2 * GUTTER_DP >= 2 * columnMin + GAP_DP
        return Layout(two, side(widthDp, if (two) TWO_MAX_DP else oneMaxDp))
    }

    /** The padding at each side that keeps content at most [maxDp] wide and centered, never under the gutter. */
    fun side(widthDp: Float, maxDp: Float) = maxOf(GUTTER_DP, (widthDp - maxDp) / 2)

    /** [side] is the padding at the start and at the end of the feed, in dp. */
    data class Layout(val twoColumns: Boolean, val side: Float)
}
