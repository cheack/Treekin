package app.familygem.geni.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.familygem.geni.ui.theme.TreekinTheme

/**
 * The building blocks of the Edit profile design (artboards "Edit profile (all fields)", "Edit event", "Name in another language"):
 * a 64 dp header with a 44 dp action pill, white 28 dp cards with 16 dp padding, 15 sp section labels, and 48 dp fields with
 * 14 dp corners under 12 sp labels. Colors are the theme's roles, so dark and wallpaper colors follow.
 */
internal object EditDimens {
    val gutter = 16.dp
    val cardGap = 14.dp
    val fieldGap = 10.dp
    val columnGap = 10.dp
    val fieldHeight = 48.dp
}

/** Mirrors a directional icon (back, chevron) in a right-to-left layout. */
@Composable
internal fun Modifier.mirrored(): Modifier =
    if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) this.then(Modifier.graphicsLayer(scaleX = -1f)) else this

internal object EditIcons {
    private fun stroke(name: String, vararg paths: String, width: Float = 2f) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        for (d in paths) addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()

    val close by lazy { stroke("close", "M6 6l12 12M18 6 6 18") }
    val back by lazy { stroke("back", "M15 18l-6-6 6-6") }
    val chevron by lazy { stroke("chevron", "M9 6l6 6-6 6") }
    val down by lazy { stroke("down", "M6 9l6 6 6-6") }
    val plus by lazy { stroke("plus", "M12 5v14M5 12h14") }
    val check by lazy { stroke("check", "M20 6 9 17l-5-5", width = 2.4f) }
    val trash by lazy { stroke("trash", "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3") }
}

/** Text styles of the form, from the shared scale: the artboard's 15 sp section label and 12 sp field label are copies of it. */
internal object EditText {
    val sectionLabel @Composable get() = TreekinTheme.typography.section.copy(fontSize = 15.sp, lineHeight = 18.sp)
    val fieldLabel @Composable get() = TreekinTheme.typography.label.copy(fontWeight = FontWeight.Normal)
    val action @Composable get() = TreekinTheme.typography.supportingStrong.copy(fontSize = 15.sp, fontWeight = FontWeight(650))
}

/** The 64 dp bar: close or back at the start, the title with an optional [subtitle] under it, and the action pill (Save, Done) at the end. */
@Composable
internal fun EditHeader(
    title: String, icon: ImageVector, iconLabel: String, onIcon: () -> Unit, action: String?, onAction: () -> Unit,
    modifier: Modifier = Modifier, height: Dp = 64.dp, actionEnabled: Boolean = true, subtitle: String? = null
) {
    val c = TreekinTheme.colors
    Row(modifier.fillMaxWidth().heightIn(min = height).padding(start = 12.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onIcon)
                .semantics { contentDescription = iconLabel }.testTag("edit:back"),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = c.onBackground, modifier = Modifier.size(22.dp).mirrored()) }
        Column(Modifier.weight(1f).padding(start = 8.dp, end = 8.dp)) {
            // Hyphenated: at large text a long word ("Редактирование") is wider than the space and would be cut anywhere
            Text(title, style = TreekinTheme.typography.title.copy(hyphens = Hyphens.Auto), color = c.onBackground, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = TreekinTheme.typography.supporting, color = c.onSurfaceVariant, maxLines = 2, modifier = Modifier.testTag("edit:subtitle"))
        }
        if (action != null) Box(
            Modifier.defaultMinSize(minWidth = 64.dp, minHeight = 48.dp).padding(vertical = 2.dp).clip(RoundedCornerShape(22.dp))
                .background(if (actionEnabled) c.primary else c.container)
                .clickable(enabled = actionEnabled, role = Role.Button, onClick = onAction).heightIn(min = 44.dp)
                .padding(horizontal = 22.dp).testTag("edit:action"),
            contentAlignment = Alignment.Center
        ) { Text(action, style = EditText.action, color = if (actionEnabled) c.onPrimary else c.onSurfaceVariant) }
    }
}

/** A white 28 dp card with its section label. */
@Composable
internal fun EditCard(
    title: String?, modifier: Modifier = Modifier, vertical: Dp = 16.dp, container: Color? = null, titleColor: Color? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit
) {
    val c = TreekinTheme.colors
    Column(
        modifier.fillMaxWidth().clip(TreekinTheme.shapes.card).background(container ?: c.surface)
            .padding(horizontal = 16.dp, vertical = vertical)
    ) {
        if (title != null) Row(Modifier.fillMaxWidth().heightIn(min = if (trailing != null) 48.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = EditText.sectionLabel, color = titleColor ?: c.primary, modifier = Modifier.weight(1f).semantics { heading() })
            trailing?.invoke(this)
        }
        if (title != null && trailing == null) Spacer(Modifier.padding(top = 12.dp))
        content()
    }
}

/**
 * A labeled input: 12 sp label, then a 48 dp field (taller for [lines] > 1) with 14 dp corners in the container color.
 * An [error] is shown under it and announced.
 */
@Composable
internal fun EditField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, tag: String? = null,
    placeholder: String? = null, error: String? = null, lines: Int = 1, keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words, noSlash: Boolean = false,
    focus: FocusRequester? = null, enabled: Boolean = true
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Column(modifier) {
        Text(label, style = EditText.fieldLabel, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        // The direction of the text typed, not of the screen: a Latin name stays "Dr." in a right-to-left layout
        val style: TextStyle = t.body.copy(color = if (enabled) c.onBackground else c.onSurfaceVariant, lineHeight = if (lines > 1) 22.4.sp else t.body.lineHeight,
            textDirection = androidx.compose.ui.text.style.TextDirection.Content)
        BasicTextField(
            value = value,
            onValueChange = { onChange(if (noSlash) it.replace("/", "") else it) },
            enabled = enabled,
            singleLine = lines == 1,
            minLines = lines,
            textStyle = style,
            cursorBrush = SolidColor(c.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = if (keyboard == KeyboardType.Text) capitalization else KeyboardCapitalization.None,
                keyboardType = keyboard, imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default
            ),
            modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
                .semantics {
                    contentDescription = label
                    if (error != null) this.error(error)
                }
                .then(if (tag != null) Modifier.testTag(tag) else Modifier),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = EditDimens.fieldHeight * (if (lines > 1) 1f else scale))
                        .clip(TreekinTheme.shapes.field).background(c.container)
                        .then(if (error != null) Modifier.border(2.dp, c.error, TreekinTheme.shapes.field) else Modifier)
                        .padding(horizontal = 14.dp, vertical = if (lines > 1) 12.dp else 8.dp),
                    contentAlignment = if (lines > 1) Alignment.TopStart else Alignment.CenterStart
                ) {
                    if (value.isEmpty() && placeholder != null) Text(placeholder, style = style.copy(color = c.onSurfaceVariant), maxLines = lines)
                    inner()
                }
            }
        )
        if (error != null) Text(error, style = t.caption, color = c.error, modifier = Modifier.padding(top = 4.dp, start = 4.dp))
    }
}

/** Two fields side by side (two 158 dp columns with a 10 dp gap on a phone); stacked when the text is very large. */
@Composable
internal fun FieldPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    if (LocalDensity.current.fontScale >= 1.5f) Column(verticalArrangement = Arrangement.spacedBy(EditDimens.fieldGap)) {
        first(Modifier.fillMaxWidth())
        second(Modifier.fillMaxWidth())
    } else Row(horizontalArrangement = Arrangement.spacedBy(EditDimens.columnGap)) {
        first(Modifier.weight(1f))
        second(Modifier.weight(1f))
    }
}

/** A text button of the card (Add a language, Street address and map point), 44 dp high in a 48 dp target. */
@Composable
internal fun EditTextAction(label: String, icon: ImageVector?, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null) {
    val tint = color ?: TreekinTheme.colors.primary
    Row(
        modifier.defaultMinSize(minHeight = 48.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, style = EditText.action, color = tint)
    }
}

/** A row that opens a child editor: title, summary and a chevron. */
@Composable
internal fun EditRow(
    title: String, summary: String?, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false,
    selectedLabel: String? = null, leading: (@Composable () -> Unit)? = null, tag: String? = null, error: String? = null
) {
    val c = TreekinTheme.colors
    val t = TreekinTheme.typography
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (selected) c.primaryContainer else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = if (selected) 12.dp else 0.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) { if (error != null) this.error(error) }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = t.bodyStrong, color = if (selected) c.onPrimaryContainer else c.onBackground)
            if (!summary.isNullOrEmpty()) Text(summary, style = t.supporting, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant)
            if (error != null) Text(error, style = t.caption, color = c.error)
        }
        if (selected && selectedLabel != null) Text(selectedLabel, style = t.supportingStrong, color = c.onPrimaryContainer)
        else Icon(EditIcons.chevron, null, tint = c.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp).size(20.dp).mirrored())
    }
}

/** The 28 x 40 language badge ("RU"). */
@Composable
internal fun CodeBadge(code: String) {
    val c = TreekinTheme.colors
    Box(Modifier.defaultMinSize(minWidth = 40.dp, minHeight = 28.dp).clip(RoundedCornerShape(8.dp)).background(c.container).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center) {
        Text(code.uppercase(), style = TreekinTheme.typography.label.copy(fontWeight = FontWeight.Bold), color = c.onBackground)
    }
}
