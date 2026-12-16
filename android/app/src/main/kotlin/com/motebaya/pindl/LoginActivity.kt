package com.motebaya.pindl

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * In-app Pinterest login.
 *
 * Shows the real Pinterest login page in a WebView. When the user taps
 * "Done" the session cookies are read from the WebView's CookieManager (this
 * includes HttpOnly cookies, which JavaScript could not see) and returned to
 * MainActivity, which hands them to Dart. The app then sends them with its
 * Pinterest requests so Pinterest no longer bounces pins to a login wall.
 */
class LoginActivity : Activity() {
    companion object {
        const val EXTRA_USER_AGENT = "userAgent"
        const val EXTRA_COOKIES = "cookies"
        private const val LOGIN_URL = "https://www.pinterest.com/login/"
        private const val COOKIE_URL = "https://www.pinterest.com"
    }

    private lateinit var webView: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
            fitsSystemWindows = true
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 8, 16, 8)
        }
        val cancel = Button(this).apply {
            text = "Cancel"
            setOnClickListener {
                setResult(RESULT_CANCELED)
                finish()
            }
        }
        val title = TextView(this).apply {
            text = "Log in to Pinterest, then tap Done"
            textSize = 14f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val done = Button(this).apply {
            text = "Done"
            setOnClickListener { finishWithCookies() }
        }
        bar.addView(cancel)
        bar.addView(title)
        bar.addView(done)

        webView = WebView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            // Same desktop UA the downloader uses, so the session matches.
            intent.getStringExtra(EXTRA_USER_AGENT)?.let { settings.userAgentString = it }
            // The desktop page is wide: fit it to the screen, allow pinch-zoom.
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = WebViewClient() // keep all navigation inside the app
        }

        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(webView, true)

        root.addView(bar)
        root.addView(webView)
        setContentView(root)

        if (savedInstanceState == null) webView.loadUrl(LOGIN_URL) else webView.restoreState(savedInstanceState)
    }

    private fun finishWithCookies() {
        val manager = CookieManager.getInstance()
        manager.flush()
        val cookie = manager.getCookie(COOKIE_URL)
        // `_pinterest_sess` is Pinterest's session cookie; without it the user
        // is not actually logged in yet.
        if (cookie.isNullOrBlank() || !cookie.contains("_pinterest_sess")) {
            Toast.makeText(this, "You are not logged in yet.", Toast.LENGTH_LONG).show()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(EXTRA_COOKIES, cookie))
        finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) webView.goBack() else {
            setResult(RESULT_CANCELED)
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}
