package com.mangareader.app


import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.animation.Animation
import android.view.animation.AnimationUtils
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
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.ByteArrayInputStream

class MainActivity : AppCompatActivity() {
    private lateinit var store: Store
    private lateinit var web: WebView
    private lateinit var input: EditText
    private lateinit var progress: LinearProgressIndicator
    private lateinit var panel: View
    private var reading = false
    private var clearOnLoad = false

    override fun onCreate(savedInstanceState: Bundle?) {
        store = Store(this)
        store.applyTheme()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)
        web = findViewById(R.id.webView)
        input = findViewById(R.id.urlInput)
        progress = findViewById(R.id.progress)
        panel = findViewById(R.id.panel)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val b = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        setupWeb()
        setupButtons()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    panel.visibility == View.VISIBLE -> closePanel()
                    reading && !barsVisible() -> setBars(true)
                    reading && web.canGoBack() -> web.goBack()
                    reading -> goHome()
                    else -> finish()
                }
            }
        })

        if (savedInstanceState?.getBoolean("reading") == true) {
            showWeb()
            web.restoreState(savedInstanceState)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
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
                if (AdBlocker.isAd(uri.host)) return true
                val autoRedirect = request.isForMainFrame && !request.hasGesture() && !request.isRedirect &&
                    site(uri.host) != site(android.net.Uri.parse(view.url ?: "").host)
                return autoRedirect
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (AdBlocker.isAd(request.url.host))
                    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                else null

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                input.setText(if (url == "about:blank") "" else url)
                progress.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView, url: String) {
                progress.visibility = View.INVISIBLE
                view.evaluateJavascript(AdBlocker.SCRIPT, null)
                if (clearOnLoad && url != "about:blank") {
                    view.clearHistory()
                    clearOnLoad = false
                }
                if (url.startsWith("http")) store.add("history", url)
            }

            override fun onPageCommitVisible(view: WebView, url: String) {
                view.startAnimation(AnimationUtils.loadAnimation(this@MainActivity, R.anim.fade_in))
            }

            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                view.destroy()
                reading = false
                recreate()
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                progress.setProgressCompat(newProgress, true)
            }
        }
        web.setOnScrollChangeListener { _, _, y, _, oldY ->
            if (store.immersive && y - oldY > 20) setBars(false)
            else if (oldY - y > 20) setBars(true)
        }
    }

    private fun site(host: String?) = host?.split('.')?.takeLast(2)?.joinToString(".")

    private fun setupButtons() {
        fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }
        click(R.id.goButton) { load(input.text.toString()) }
        click(R.id.backButton) { if (reading && web.canGoBack()) web.goBack() }
        click(R.id.forwardButton) { if (reading && web.canGoForward()) web.goForward() }
        click(R.id.refreshButton) { if (reading) web.reload() }
        click(R.id.homeButton) { goHome() }
        click(R.id.bookmarkButton) {
            val url = web.url
            if (reading && url != null) {
                store.add("bookmarks", url)
                Toast.makeText(this, "Bookmark disimpan", Toast.LENGTH_SHORT).show()
            }
        }
        click(R.id.historyButton) { showHistory() }
        click(R.id.darkButton) {
            val dark = resources.configuration.uiMode and 0x30 == 0x20
            setTheme(if (dark) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES, true)
        }
        click(R.id.settingsButton) { showSettings() }
        input.setOnEditorActionListener { _, id, _ ->
            if (id == EditorInfo.IME_ACTION_GO) load(input.text.toString())
            id == EditorInfo.IME_ACTION_GO
        }
    }

    private fun setTheme(mode: Int, apply: Boolean) {
        store.theme = mode
        if (apply) store.applyTheme()
    }

    private fun load(text: String) {
        val raw = text.trim()
        if (raw.isEmpty()) return
        val url = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else "https://$raw"
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(input.windowToken, 0)
        input.clearFocus()
        closePanel()
        if (!reading) clearOnLoad = true
        showWeb()
        web.loadUrl(url)
    }

    private fun showWeb() {
        reading = true
        web.visibility = View.VISIBLE
        findViewById<View>(R.id.homeText).visibility = View.GONE
    }

    private fun goHome() {
        reading = false
        web.stopLoading()
        web.loadUrl("about:blank")
        web.visibility = View.GONE
        findViewById<View>(R.id.homeText).visibility = View.VISIBLE
        input.setText("")
        progress.visibility = View.INVISIBLE
        setBars(true)
    }

    private fun barsVisible() = findViewById<View>(R.id.bottomBar).visibility == View.VISIBLE

    private fun setBars(show: Boolean) {
        if (show == barsVisible()) return
        val v = if (show) View.VISIBLE else View.GONE
        findViewById<View>(R.id.topBar).visibility = v
        findViewById<View>(R.id.bottomBar).visibility = v
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (show) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun openPanel(title: String): LinearLayout {
        val list = findViewById<LinearLayout>(R.id.panelList)
        list.removeAllViews()
        list.addView(TextView(this).apply { text = title; textSize = 20f })
        if (panel.visibility != View.VISIBLE) {
            panel.visibility = View.VISIBLE
            panel.startAnimation(AnimationUtils.loadAnimation(this, R.anim.slide_in))
        }
        item(list, "Tutup") { closePanel() }
        return list
    }

    private fun closePanel() {
        if (panel.visibility != View.VISIBLE) return
        val anim = AnimationUtils.loadAnimation(this, R.anim.slide_out)
        anim.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {}
            override fun onAnimationRepeat(animation: Animation?) {}
            override fun onAnimationEnd(animation: Animation?) {
                panel.visibility = View.GONE
            }
        })
        panel.startAnimation(anim)
    }

    private fun item(list: LinearLayout, label: String, action: () -> Unit): MaterialButton {
        val b = MaterialButton(this)
        b.text = label
        b.isAllCaps = false
        b.maxLines = 2
        b.setOnClickListener { action() }
        list.addView(b)
        return b
    }

    private fun showHistory() {
        val list = openPanel("Riwayat & Bookmark")
        for ((key, title) in listOf("bookmarks" to "Bookmark", "history" to "Riwayat")) {
            list.addView(TextView(this).apply { text = "$title (tahan untuk hapus)" })
            store.list(key).forEach { url ->
                item(list, url) { load(url) }.setOnLongClickListener {
                    store.remove(key, url)
                    showHistory()
                    true
                }
            }
        }
        item(list, "Hapus semua riwayat") { store.clear("history"); showHistory() }
    }

    private fun showSettings() {
        val list = openPanel("Pengaturan")
        item(list, "Tema: ikuti sistem") { setTheme(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, true) }
        item(list, "Tema: terang") { setTheme(AppCompatDelegate.MODE_NIGHT_NO, true) }
        item(list, "Tema: gelap") { setTheme(AppCompatDelegate.MODE_NIGHT_YES, true) }
        item(list, "Fullscreen otomatis: " + if (store.immersive) "aktif" else "mati") {
            store.immersive = !store.immersive
            showSettings()
        }
        item(list, "Masuk fullscreen sekarang") { closePanel(); setBars(false) }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("reading", reading)
        if (reading) web.saveState(outState)
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
