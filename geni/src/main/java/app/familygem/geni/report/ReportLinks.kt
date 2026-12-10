package app.familygem.geni.report

import app.familygem.geni.log.Redactor
import okhttp3.HttpUrl

/** The GitHub issue link and the email subject of a report. The link carries only short facts, never the log. */
object ReportLinks {

    /** Browsers and GitHub handle longer links, but not every one: the link stays below this length. */
    const val MAX_URL = 8_192

    private const val MAX_TITLE = 120

    fun githubIssue(info: ReportInfo, error: String?): String {
        val clean = error?.let(Redactor::redact)?.trim()?.ifEmpty { null }
        val title = clean?.lineSequence()?.first()?.let { "Problem: $it" }?.take(MAX_TITLE) ?: "Problem report"
        fun build(errorText: String?): String = HttpUrl.Builder().scheme("https").host("github.com")
            .addPathSegments("cheack/Treekin/issues/new")
            .addQueryParameter("template", "bug_report.yml")
            .addQueryParameter("title", title)
            .addQueryParameter("version", "${info.appVersion} (${info.versionCode})")
            .addQueryParameter("android", "${info.android}, API ${info.api}")
            .addQueryParameter("device", info.device)
            .apply { if (errorText != null) addQueryParameter("error", errorText) }
            .build().toString()
        var text = clean
        var url = build(text)
        while (text != null && url.length >= MAX_URL) {
            // An encoded character takes up to 9 characters (%E2%82%AC): cut at least that much per extra one
            val cut = (url.length - MAX_URL) / 9 + 1
            text = text.dropLast(cut).ifEmpty { null }
            url = build(text)
        }
        return url
    }

    fun emailSubject(info: ReportInfo) = "Treekin ${info.appVersion} (${info.versionCode}) report"
}
