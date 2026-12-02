package app.familygem.geni.ui

/**
 * The Treekin color tokens as plain ARGB ints, the single source for the View screens in this module and for the Compose theme in `:app`
 * (`TreekinColors.light/dark` are built from these). Values are measured from the design artboards; where the Stage 0 draft differs see
 * docs/superpowers/plans/ui-foundation/tokens.md.
 */
class TreekinPalette(
    val background: Int, val onBackground: Int, val surface: Int, val onSurfaceVariant: Int, val container: Int,
    val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
    val warningContainer: Int, val onWarningContainer: Int,
    val error: Int, val onError: Int, val errorContainer: Int, val onErrorContainer: Int,
    val outline: Int, val outlineStrong: Int, val navigation: Int,
    val portraits: List<Int>, val portraitText: Int
) {
    companion object {
        val LIGHT = TreekinPalette(
            background = 0xFFF6F8F3.toInt(), onBackground = 0xFF191D19.toInt(), surface = 0xFFFFFFFF.toInt(), onSurfaceVariant = 0xFF414941.toInt(),
            container = 0xFFE8EEE4.toInt(), primary = 0xFF2E6A3F.toInt(), onPrimary = 0xFFFFFFFF.toInt(),
            primaryContainer = 0xFFB7F0C0.toInt(), onPrimaryContainer = 0xFF002110.toInt(),
            warningContainer = 0xFFFFDDB0.toInt(), onWarningContainer = 0xFF2A1800.toInt(),
            error = 0xFFBA1A1A.toInt(), onError = 0xFFFFFFFF.toInt(), errorContainer = 0xFFFFDAD6.toInt(), onErrorContainer = 0xFF410002.toInt(),
            outline = 0xFFC9D2C6.toInt(), outlineStrong = 0xFF727970.toInt(), navigation = 0xFFE8EEE4.toInt(),
            portraits = listOf(0xFFDCE5F5.toInt(), 0xFFC9D8BE.toInt(), 0xFFFFDDB0.toInt(), 0xFFB7F0C0.toInt()), portraitText = 0xFF191D19.toInt()
        )
        val DARK = TreekinPalette(
            background = 0xFF101410.toInt(), onBackground = 0xFFE1E4DD.toInt(), surface = 0xFF1A211C.toInt(), onSurfaceVariant = 0xFFC1C9BE.toInt(),
            container = 0xFF232B25.toInt(), primary = 0xFF9CDDAA.toInt(), onPrimary = 0xFF00391B.toInt(),
            primaryContainer = 0xFF14522C.toInt(), onPrimaryContainer = 0xFFB7F0C0.toInt(),
            warningContainer = 0xFF5A3A00.toInt(), onWarningContainer = 0xFFFFDDB0.toInt(),
            error = 0xFFFFB4AB.toInt(), onError = 0xFF690005.toInt(), errorContainer = 0xFF5C2B2E.toInt(), onErrorContainer = 0xFFFFDAD6.toInt(),
            outline = 0xFF3B443C.toInt(), outlineStrong = 0xFF8B998C.toInt(), navigation = 0xFF1D211D.toInt(),
            portraits = listOf(0xFF26364D.toInt(), 0xFF2F3B31.toInt(), 0xFF5A3A00.toInt(), 0xFF14522C.toInt()), portraitText = 0xFFE1E4DD.toInt()
        )
    }
}
