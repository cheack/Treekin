package app.familygem.geni.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.SyncStatus
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A person as a card: 56 dp portrait over a name that wraps and a [details] line. At least 120 dp wide, no fixed height.
 * [onClick] null makes the card read-only.
 */
@Composable
fun PersonCard(
    name: String,
    seed: String,
    modifier: Modifier = Modifier,
    details: String? = null,
    sync: SyncStatus? = null,
    photo: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val click = if (onClick != null && enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Column(
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.defaultMinSize(minWidth = 120.dp).clip(TreekinTheme.shapes.card).background(c.surface).then(click).padding(CARD_PADDING)
    ) {
        Portrait(name, seed, 56.dp, photo = photo)
        Text(name, color = if (enabled) c.onBackground else c.onSurfaceVariant, style = t.bodyStrong, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        if (!details.isNullOrEmpty()) Text(details, color = c.onSurfaceVariant, style = t.supporting, textAlign = TextAlign.Center)
        if (sync != null) SyncBadge(sync, Modifier.padding(top = 4.dp))
    }
}

/**
 * Person cards side by side, one per entry of [names], [spacing] apart, in [slots] equal columns (columns without a card stay empty).
 * When a word of a name or of its [details] line is wider than a card's text column (large text, long names) the cards stack instead,
 * each the full width, so words break between each other and not inside. [inset] is the card's horizontal padding, [nameStyle] and
 * [detailStyle] the styles the card draws its texts with. [card] draws card `index` with the modifier that sizes it.
 */
@Composable
fun PersonCardRow(
    names: List<String>,
    modifier: Modifier = Modifier,
    details: List<String?> = emptyList(),
    slots: Int = names.size,
    spacing: Dp = 10.dp,
    inset: Dp = CARD_PADDING,
    nameStyle: TextStyle = TreekinTheme.typography.bodyStrong,
    detailStyle: TextStyle = TreekinTheme.typography.supporting,
    card: @Composable (index: Int, modifier: Modifier) -> Unit
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The widest unbreakable piece of a text: lines break at spaces and after hyphens
    fun widest(text: String?, style: TextStyle): Dp = text.orEmpty().split(Regex("\\s+|(?<=-)")).filter { it.isNotEmpty() }
        .maxOfOrNull { with(density) { measurer.measure(it, style, maxLines = 1).size.width.toDp() } } ?: 0.dp
    val widest = maxOf(names.maxOfOrNull { widest(it, nameStyle) } ?: 0.dp, details.maxOfOrNull { widest(it, detailStyle) } ?: 0.dp)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val count = maxOf(slots, names.size, 1)
        val column = (maxWidth - spacing * (count - 1)) / count - inset * 2
        if (widest <= column) Row(horizontalArrangement = Arrangement.spacedBy(spacing)) {
            names.indices.forEach { card(it, Modifier.weight(1f)) }
            repeat(count - names.size) { Spacer(Modifier.weight(1f)) }
        } else Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            names.indices.forEach { card(it, Modifier.fillMaxWidth()) }
        }
    }
}

private val CARD_PADDING = 16.dp
