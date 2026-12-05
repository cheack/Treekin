package app.familygem.geni.map

/**
 * The locales the sandbox accepts for a name in another language, as written by `profile/update` with `names[<locale>][first_name]`
 * and read back (probed 2026-12-05 over Geni's whole catalog at /platform/developer/help/locales: 34 of 138 codes are accepted,
 * the rest are refused with "Unsupported locale"). Production writes are not verified; this list is the sandbox's.
 * Geni answers a name for any other code, or for a code in other letter case, with "Unsupported locale" and refuses the whole request.
 */
object GeniLocales {

    /** The locale of the primary name (the top-level name fields): not an alternate language. */
    const val DEFAULT = "en-US"

    /** Locale code to its language name as the catalog lists it. */
    val CATALOG: Map<String, String> = linkedMapOf(
        "af" to "Afrikaans",
        "ar" to "Arabic - العربية",
        "bg" to "Bulgarian - Български",
        "ca" to "Catalan - Català",
        "cs" to "Czech - Český",
        "da" to "Danish - dansk",
        "de" to "German - Deutsch",
        "el" to "Greek - Ελληνικά",
        "en-UK" to "English (UK)",
        "en-US" to "English (default)",
        "es" to "Spanish - Español",
        "fa" to "Persian - فارسی",
        "fi" to "Finnish - suomi",
        "fr" to "French - Français",
        "ga" to "Gaelic (Irish) - Gaeilge",
        "he" to "Hebrew - עברית",
        "hi" to "Hindi - हिन्दी",
        "hu" to "Hungarian - Magyar",
        "hy" to "Armenian - Հայերեն",
        "it" to "Italian - Italiano",
        "ja" to "Japanese - 日本語",
        "ko" to "Korean - 한국어",
        "la" to "Latin - Latina",
        "nl" to "Dutch - Nederlands",
        "no" to "Norwegian - Norsk (bokmål)",
        "pa" to "Panjabi - ਪੰਜਾਬੀ",
        "pl" to "Polish - Polski",
        "pt" to "Portuguese - Português",
        "ru" to "Russian - Русский",
        "sv" to "Swedish - Svenska",
        "tr" to "Turkish - Türkçe",
        "uk" to "Ukrainian - Українська",
        "vi" to "Vietnamese - Tiếng Việt",
        "zh-CN" to "Chinese (Simplified) - 中文(简体)",
        "zh-TW" to "Chinese (Traditional) - 中文(正體)"
    )

    /** True for a code Geni accepts, in exactly this spelling. */
    fun isSupported(code: String): Boolean = code in CATALOG

    /** The catalog's code spelled as Geni wants it for any letter case of [text] (`"DE"`, `"zh-cn"`), null if it is not in the catalog. */
    fun canonical(text: String): String? = text.trim().let { wanted -> CATALOG.keys.firstOrNull { it.equals(wanted, ignoreCase = true) } }

    /** Codes the user may add as another language, in catalog order: all but the default one. */
    val CHOICES: List<String> get() = CATALOG.keys.filter { it != DEFAULT }

    /** "German - Deutsch (de)": the catalog's language name and the code; the bare code for one Geni does not list. */
    fun label(code: String): String = CATALOG[code]?.let { "$it ($code)" } ?: code
}
