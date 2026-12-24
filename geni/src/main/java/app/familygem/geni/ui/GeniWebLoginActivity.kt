package app.familygem.geni.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.familygem.geni.Geni
import app.familygem.geni.R
import app.familygem.geni.auth.AuthorizePage
import app.familygem.geni.report.ScreenRecording
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.IOException
import timber.log.Timber

/**
 * The Geni sign-in inside the app: the authorize page in a WebView, with the fix of [AuthorizePage] that makes its Authorize button work.
 * The redirect to the app's callback ends here and goes to [GeniLoginActivity], which checks and completes it as one from a browser.
 * Closing the screen leaves the login started, as leaving the browser did.
 */
class GeniWebLoginActivity : AppCompatActivity(), WallpaperPainted {

    companion object {
        /** The authorize URL to open (see [app.familygem.geni.auth.OAuth.authorizeUrl]). */
        const val EXTRA_URL = "geniAuthorizeUrl"

        private const val TAG = "GeniWebLogin"

        /** Fetches the authorize page for [AuthorizePage]: no redirects followed, the WebView takes those itself. */
        private val client by lazy { OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build() }
    }

    private lateinit var web: WebView
    private lateinit var bar: ProgressBar
    private lateinit var redirectScheme: String

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ScreenRecording.secretOpened() // The password is typed here
        val url = intent.getStringExtra(EXTRA_URL)
        if (url == null || !Geni.isConfigured) {
            finish()
            return
        }
        redirectScheme = Uri.parse(Geni.config.redirectUri).scheme.orEmpty().lowercase()
        SystemBars.apply(this)
        val c = TreekinPalette.current(this, SystemBars.isDark(this))
        // Pages can be inspected from a computer in debug builds only
        WebView.setWebContentsDebuggingEnabled(applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(c.background)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(10), px(6), px(12), px(6))
        }
        top.addView(ImageButton(this).apply {
            setImageResource(R.drawable.geni_backlog_back)
            contentDescription = getString(R.string.geni_close)
            scaleType = android.widget.ImageView.ScaleType.CENTER
            imageTintList = ColorStateList.valueOf(c.onBackground)
            background = RippleDrawable(ColorStateList.valueOf((c.onBackground and 0xFFFFFF) or 0x1F000000), null,
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.BLACK) })
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(px(48), px(48)))
        top.addView(TextView(this).apply {
            setText(R.string.geni_login)
            textSize = 20f
            setTextColor(c.onBackground)
            typeface = app.familygem.geni.TreekinTypeface.typeface(context, 700)
            if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = px(6) })
        top.addView(TextView(this).apply {
            setText(R.string.geni_web_login_browser)
            setTextColor(c.primary)
            typeface = app.familygem.geni.TreekinTypeface.typeface(context, 500)
            gravity = Gravity.CENTER
            minHeight = px(48)
            setPadding(px(12), 0, px(12), 0)
            background = RippleDrawable(ColorStateList.valueOf((c.onBackground and 0xFFFFFF) or 0x1F000000), null,
                GradientDrawable().apply { cornerRadius = px(24).toFloat(); setColor(Color.BLACK) })
            setOnClickListener { openInBrowser(url) }
        })
        root.addView(top)
        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(c.primary)
            progressBackgroundTintList = ColorStateList.valueOf(c.container)
        }
        root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(3)))
        web = WebView(this)
        root.addView(FrameLayout(this).apply { addView(web) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            WindowInsetsCompat.CONSUMED
        }

        CookieManager.getInstance().setAcceptCookie(true)
        web.settings.apply {
            javaScriptEnabled = true // The Geni login and authorize pages need it
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                bar.progress = newProgress
                bar.visibility = if (newProgress < 100) View.VISIBLE else View.INVISIBLE
            }
        }
        web.webViewClient = Client()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })
        if (savedInstanceState == null || web.restoreState(savedInstanceState) == null) web.loadUrl(url)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::web.isInitialized) web.saveState(outState)
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush() // The Geni session stays for the next login
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            (web.parent as? ViewGroup)?.removeView(web)
            web.destroy()
        }
        ScreenRecording.secretClosed()
        super.onDestroy()
    }

    private inner class Client : WebViewClient() {

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            val scheme = uri.scheme?.lowercase()
            return when (scheme) {
                redirectScheme -> {
                    deliver(uri)
                    true
                }
                // A redirect is followed without shouldInterceptRequest: the authorize page reached so (from /platform/oauth/authorize,
                // or after signing in) is loaded again as a new navigation, which the fix of AuthorizePage then serves
                "https" if request.isRedirect && AuthorizePage.matches(uri.toString(), request.method, Geni.config.host) -> {
                    view.loadUrl(uri.toString())
                    true
                }
                "https", "http" -> false
                else -> true // No other app is opened from the login pages
            }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            val url = request.url.toString()
            if (!request.isForMainFrame || !AuthorizePage.matches(url, request.method, Geni.config.host)) return null
            return try {
                authorizePage(url, request.requestHeaders)
            } catch (e: IOException) {
                Timber.tag(TAG).w(e, "Authorize page not fetched, the WebView loads it")
                null
            }
        }
    }

    /** The authorize page without its blocking policy, or null for anything but the page itself (a redirect, an error): the WebView loads that. */
    private fun authorizePage(url: String, requestHeaders: Map<String, String>): WebResourceResponse? {
        val cookies = CookieManager.getInstance()
        val request = Request.Builder().url(url).apply {
            requestHeaders.forEach { (name, value) -> if (name.lowercase() !in AuthorizePage.NOT_FORWARDED) header(name, value) }
            cookies.getCookie(url)?.let { header("Cookie", it) }
        }.build()
        client.newCall(request).execute().use { response ->
            response.headers("Set-Cookie").forEach { cookies.setCookie(url, it) }
            val type = response.body.contentType()
            if (response.code != 200 || type == null || type.subtype != "html") return null
            val charset = type.charset() ?: Charsets.UTF_8
            val html = AuthorizePage.withoutPolicy(response.body.string())
            return WebResourceResponse(
                "text/html", charset.name(), 200, response.message.ifBlank { "OK" },
                AuthorizePage.headers(response.headers), ByteArrayInputStream(html.toByteArray(charset))
            )
        }
    }

    /** Hands the redirect to the login screen, which checks it against the pending login. */
    private fun deliver(uri: Uri) {
        startActivity(Intent(this, GeniLoginActivity::class.java).setAction(Intent.ACTION_VIEW).setData(uri))
        finish()
    }

    private fun openInBrowser(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            finish()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.geni_privacy_policy_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density).toInt()
}
