package app.familygem.geni.ui

/**
 * The initials every portrait shows (Compose portraits in `:app` and the Account screen): the first letter of the first and the last usable word of [name], upper case; null when the name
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
