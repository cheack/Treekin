package app.familygem.geni.sync

/** Decides when the immediate family of a cached person is loaded from Geni. */
object LoadPolicy {

    const val DAY_MILLIS = 24 * 3600 * 1000L

    /** A card opened online re-checks its person after this time: other people edit Geni too. */
    const val OPEN_REFRESH_MILLIS = 3600 * 1000L

    /** True for a linked person whose family was never loaded or was loaded more than [refreshAfterMillis] ago. */
    fun shouldLoad(link: GeniLink?, nowMillis: Long, refreshAfterMillis: Long = DAY_MILLIS): Boolean {
        link ?: return false
        return !link.fullyLoaded || nowMillis - link.loadedAtMillis > refreshAfterMillis
    }

    /** The background refresh of a tree's radius runs once a day, and only on an unmetered network (Wi-Fi). */
    fun dailyRefreshDue(lastMillis: Long?, nowMillis: Long, metered: Boolean): Boolean =
        !metered && (lastMillis == null || nowMillis - lastMillis > DAY_MILLIS)

    /** What a daily pass covered: a pass saved for another root or depth does not count for the tree as it is now. */
    fun dailyRefreshScope(info: GeniTreeInfo): String = "${info.rootGeniId}:${info.prefetchDepth}"

    /** The time of the last complete pass that still counts, given the [scope] it was saved for and the tree as it is now. */
    fun dailyRefreshLast(lastMillis: Long?, scope: String?, info: GeniTreeInfo): Long? = lastMillis?.takeIf { scope == dailyRefreshScope(info) }
}
