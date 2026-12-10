package app.familygem.geni.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The indication of every Treekin clickable: [ripple] for touch, and while the element has keyboard focus a [color] ring inside its
 * bounds, where Material's focus layer alone is too faint to follow. A thin [inner] line inside the ring keeps it visible on a
 * fill of [color] itself. The ring's corners are round up to [MAX_CORNER] so that it sits inside the rounded rows, cards and
 * round buttons that clip it.
 */
internal class FocusRing(private val color: Color, private val inner: Color, private val ripple: IndicationNodeFactory) : IndicationNodeFactory {

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        Node(interactionSource, color, inner, ripple.create(interactionSource))

    override fun equals(other: Any?) = other is FocusRing && other.color == color && other.inner == inner && other.ripple == ripple

    override fun hashCode() = (31 * color.hashCode() + inner.hashCode()) * 31 + ripple.hashCode()

    private class Node(private val source: InteractionSource, private val color: Color, private val inner: Color, ripple: DelegatableNode) :
        DelegatingNode(), DrawModifierNode {

        private var focused = false

        init {
            delegate(ripple)
        }

        override fun onAttach() {
            coroutineScope.launch {
                val focuses = ArrayList<FocusInteraction.Focus>()
                source.interactions.collect {
                    when (it) {
                        is FocusInteraction.Focus -> focuses.add(it)
                        is FocusInteraction.Unfocus -> focuses.remove(it.focus)
                        else -> return@collect
                    }
                    if (focused != focuses.isNotEmpty()) {
                        focused = focuses.isNotEmpty()
                        invalidateDraw()
                    }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (!focused) return
            val radius = minOf(size.minDimension / 2, MAX_CORNER.toPx())
            ring(color, 0f, WIDTH.toPx(), radius)
            ring(inner, WIDTH.toPx(), INNER_WIDTH.toPx(), radius)
        }

        /** A stroke [width] wide whose outer edge lies [inset] inside the bounds, with corners that follow an outer [radius]. */
        private fun ContentDrawScope.ring(color: Color, inset: Float, width: Float, radius: Float) {
            val middle = inset + width / 2
            drawRoundRect(color, Offset(middle, middle), Size(size.width - 2 * middle, size.height - 2 * middle),
                CornerRadius(maxOf(0f, radius - middle)), style = Stroke(width))
        }
    }

    companion object {
        val WIDTH = 3.dp
        val INNER_WIDTH = 1.dp
        val MAX_CORNER = 20.dp
    }
}
