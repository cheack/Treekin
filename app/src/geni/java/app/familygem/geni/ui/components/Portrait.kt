package app.familygem.geni.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import app.familygem.geni.R
import app.familygem.geni.ui.theme.TreekinShapes
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * A person's portrait: [photo] fills the circle when there is one; otherwise a tile in one of the palette colors, picked from [seed],
 * with the initials of [name], or a silhouette when the name gives none. The portrait only decorates its row, so by default it has
 * no description of its own; pass [description] where the portrait is a control of its own.
 */
@Composable
fun Portrait(
    name: String,
    seed: String,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Shape = TreekinShapes.portrait,
    photo: (@Composable () -> Unit)? = null,
    description: String? = null
) {
    val c = TreekinTheme.colors
    val initials = initialsOf(name)
    Box(
        modifier = modifier.size(size).clip(shape).background(c.portraits[seed.hashCode().mod(c.portraits.size)])
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics {}),
        contentAlignment = Alignment.Center
    ) {
        if (initials != null) Text(initials, color = c.portraitText, fontSize = (size.value * 0.34f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        else Icon(Icons.Default.Person, stringResource(R.string.geni_ui_no_photo), tint = c.portraitText, modifier = Modifier.size(size * 0.6f))
        photo?.invoke()
    }
}

/**
 * The initials every portrait shows: the first letter of the first and the last usable word of [name], upper case; null when the name
 * has no letter or digit to show (the portrait then shows a silhouette). A usable word starts with a letter or digit and is not a
 * bracketed placeholder. A name written in several scripts ("Yosef יוסף Al-Qasim القاسم") takes both letters from the script of its
 * first usable word ("YA"), so two scripts never meet in one monogram.
 */
fun initialsOf(name: String): String? {
    val words = name.trim().split(Regex("\\s+")).filter { word ->
        word.isNotEmpty() && Character.isLetterOrDigit(word.codePointAt(0)) && '[' !in word && ']' !in word
    }
    if (words.isEmpty()) return null
    val script = scriptOf(words.first().codePointAt(0))
    val same = words.filter { scriptOf(it.codePointAt(0)) == script }
    fun initial(word: String) = word.substring(0, Character.charCount(word.codePointAt(0)))
    val letters = if (same.size == 1) initial(same[0]) else initial(same.first()) + initial(same.last())
    return letters.uppercase()
}

/**
 * The writing system of [codePoint], told apart by Unicode block because `Character.UnicodeScript` needs API 24: every Latin block counts as
 * one script, the other blocks by the first word of their name (ARABIC and ARABIC_PRESENTATION_FORMS_A are both Arabic).
 */
private fun scriptOf(codePoint: Int): String {
    val block = Character.UnicodeBlock.of(codePoint)?.toString() ?: return ""
    return if ("LATIN" in block) "LATIN" else block.substringBefore('_')
}
