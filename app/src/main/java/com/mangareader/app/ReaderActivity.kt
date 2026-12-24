package com.mangareader.app


import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.ByteArrayInputStream

class ReaderActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var web: WebView
    private lateinit var input: EditText
    private lateinit var progress: LinearProgressIndicator
    private var adblock = true
    private var scrolling = false
    private var barsShown = true
    private var lastToggle = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val scroller = object : Runnable {
        override fun run() {
            if (!web.canScrollVertically(1)) return stopScroll()
            web.scrollBy(0, resources.displayMetrics.density.toInt().coerceAtLeast(1))
            handler.postDelayed(this, 24)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        store = Store(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_reader)
        applyInsets(findViewById(R.id.root))
        web = findViewById(R.id.webView)
        input = findViewById(R.id.urlInput)
        progress = findViewById(R.id.progress)
        adblock = store.adblock
        setupWeb()
        setupButtons()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    !barsShown -> showBars(true)
                    web.canGoBack() -> web.goBack()
                    else -> finish()
                }
            }
        })

        if (savedInstanceState != null) web.restoreState(savedInstanceState)
        else intent.getStringExtra("url")?.let { load(it) } ?: input.requestFocus()
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun setupWeb() {
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = true
            displayZoomControls = false
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(true)
            if (Build.VERSION.SDK_INT >= 33) isAlgorithmicDarkeningAllowed = true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)

        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme != "http" && uri.scheme != "https") return true
                if (adblock && AdBlocker.isAd(uri.host)) return true
                return request.isForMainFrame && !request.hasGesture() && !request.isRedirect &&
                    site(uri.host) != site(Uri.parse(view.url ?: "").host)
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (adblock && AdBlocker.isAd(request.url.host))
                    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                else null

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                stopScroll()
                showBars(true)
                input.setText(url)
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = View.INVISIBLE
                if (adblock) view.evaluateJavascript(AdBlocker.SCRIPT, null)
                if (url.startsWith("http")) store.add("history", url)
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                finish()
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.setProgressCompat(newProgress, true)
            }
        }
        web.setOnScrollChangeListener { _, _, y, _, oldY ->
            val now = SystemClock.uptimeMillis()
            if (!scrolling && now - lastToggle > 400) {
                if (y - oldY > 20) showBars(false) else if (oldY - y > 20) showBars(true)
            }
        }
        web.setOnTouchListener { _, _ ->
            stopScroll()
            false
        }
    }

    private fun site(host: String?) = host?.split('.')?.takeLast(2)?.joinToString(".")

    private fun setupButtons() {
        fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }
        click(R.id.goButton) { load(input.text.toString()) }
        click(R.id.backButton) { if (web.canGoBack()) web.goBack() else finish() }
        click(R.id.forwardButton) { if (web.canGoForward()) web.goForward() }
        click(R.id.refreshButton) { web.reload() }
        click(R.id.bookmarkButton) {
            web.url?.let {
                store.add("bookmarks", it)
                Toast.makeText(this, "Bookmark disimpan", Toast.LENGTH_SHORT).show()
            }
        }
        click(R.id.scrollButton) { if (scrolling) stopScroll() else startScroll() }
        click(R.id.fullButton) { showBars(false, true) }
        input.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO) load(input.text.toString())
            id == EditorInfo.IME_ACTION_GO
        }
    }

    private fun load(text: String) {
        val raw = text.trim()
        if (raw.isEmpty()) return
        val url = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else "https://$raw"
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
        web.loadUrl(url)
    }

    private fun startScroll() {
        scrolling = true
        findViewById<ImageButton>(R.id.scrollButton).setImageResource(R.drawable.ic_stop)
        handler.post(scroller)
    }

    private fun stopScroll() {
        if (!scrolling) return
        scrolling = false
        handler.removeCallbacks(scroller)
        findViewById<ImageButton>(R.id.scrollButton).setImageResource(R.drawable.ic_play)
    }

    private fun showBars(show: Boolean, forceFull: Boolean = false) {
        if (show == barsShown) return
        barsShown = show
        lastToggle = SystemClock.uptimeMillis()
        val v = if (show) View.VISIBLE else View.GONE
        findViewById<View>(R.id.topBar).visibility = v
        findViewById<View>(R.id.bottomBar).visibility = v
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) c.show(WindowInsetsCompat.Type.systemBars())
        else if (forceFull || store.immersive) c.hide(WindowInsetsCompat.Type.systemBars())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    override fun onPause() {
        stopScroll()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
