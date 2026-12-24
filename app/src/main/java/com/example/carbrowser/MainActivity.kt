
package com.example.carbrowser

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.net.URLEncoder
import java.text.DateFormat
import java.util.Date

/**
 * Browser UI. Runs in two places:
 *  - MainActivity -> the car screen
 *  - PhoneBrowserActivity -> the phone's own screen
 */
open class MainActivity : AppCompatActivity() {

    companion object {
        const val HOME_BASE = "https://home.local/"

        val QUICK_LINKS = listOf(
            "YouTube" to "https://m.youtube.com",
            "Google" to "https://www.google.com",
            "DuckDuckGo" to "https://duckduckgo.com"
        )

        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }

    private lateinit var root: FrameLayout
    private lateinit var toolbar: LinearLayout
    private lateinit var peekButton: Button
    private lateinit var urlField: EditText
    private lateinit var progress: ProgressBar
    private lateinit var webView: WebView
    private lateinit var fullscreenHost: FrameLayout
    private lateinit var history: HistoryDb
    private lateinit var media: MediaBridge

    private var isCar = false
    private var sendToCar = false
    private lateinit var targetButton: Button

    private val voiceLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val text = r.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()

            if (!text.isNullOrBlank()) load(text)
        }

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        isCar = onCarDisplay()

        if (!isCar) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        history = HistoryDb(this)

        root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        toolbar = buildToolbar()

        progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            visibility = View.GONE
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        column.addView(toolbar, LinearLayout.LayoutParams(MATCH, WRAP))
        column.addView(progress, LinearLayout.LayoutParams(MATCH, dp(3)))
        column.addView(webView, LinearLayout.LayoutParams(MATCH, 0, 1f))

        root.addView(column, FrameLayout.LayoutParams(MATCH, MATCH))

        peekButton = Button(this).apply {
            text = "☰"
            alpha = 0.6f
            visibility = View.GONE
            setOnClickListener {
                setToolbarVisible(true)
            }
        }

        root.addView(
            peekButton,
            FrameLayout.LayoutParams(dp(56), dp(56), Gravity.TOP or Gravity.END)
        )

        fullscreenHost = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            visibility = View.GONE
        }

        root.addView(fullscreenHost, FrameLayout.LayoutParams(MATCH, MATCH))

        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout()
            )

            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        media = MediaBridge(this, webView)
        webView.addJavascriptInterface(media, "CarBridge")

        if (isCar) {
            NavBus.carListener = { url ->
                webView.loadUrl(url)
            }
        }

        webView.webViewClient = object : WebViewClient() {

            override fun onPageStarted(
                view: WebView?,
                url: String?,
                favicon: Bitmap?
            ) {
                url?.let { syncUrl(it) }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                url?.let { syncUrl(it) }
                media.inject()
            }

            override fun doUpdateVisitedHistory(
                view: WebView?,
                url: String?,
                isReload: Boolean
            ) {
                if (url != null && !url.startsWith(HOME_BASE)) {
                    history.add(url, view?.title)
                }

                url?.let { syncUrl(it) }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {

            override fun onProgressChanged(
                view: WebView?,
                newProgress: Int
            ) {
                progress.progress = newProgress
                progress.visibility =
                    if (newProgress in 1..99) View.VISIBLE else View.GONE
            }

            override fun onReceivedTitle(
                view: WebView?,
                title: String?
            ) {
                val u = view?.url ?: return

                if (!u.startsWith(HOME_BASE)) {
                    history.add(u, title)
                }
            }

            override fun onShowCustomView(
                view: View?,
                callback: WebChromeClient.CustomViewCallback?
            ) {
                if (view == null || customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }

                customView = view
                customViewCallback = callback

                fullscreenHost.addView(
                    view,
                    FrameLayout.LayoutParams(MATCH, MATCH)
                )

                fullscreenHost.visibility = View.VISIBLE
                applyImmersiveMode(true)
            }

            override fun onHideCustomView() {
                exitCustomView()
            }
        }

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {

                override fun handleOnBackPressed() {
                    when {
                        customView != null -> exitCustomView()

                        webView.canGoBack() -> webView.goBack()

                        else -> {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }
                }
            }
        )

        goHome()
    }

    // ---- lifecycle -------------------------------------------------------------

    override fun onResume() {
        super.onResume()

        android.util.Log.i(
            "CarBrowserExperiment",
            "RESUMED | isCar=$isCar | displayId=${display?.displayId}"
        )

        media.activate()
    }

    override fun onPause() {
        android.util.Log.i(
            "CarBrowserExperiment",
            "PAUSED | isCar=$isCar | displayId=${display?.displayId}"
        )

        // No voluntary video pause or MediaBridge deactivation here.
        super.onPause()
    }

    override fun onStop() {
        android.util.Log.i(
            "CarBrowserExperiment",
            "STOPPED | isCar=$isCar | displayId=${display?.displayId}"
        )

        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)

        android.util.Log.i(
            "CarBrowserExperiment",
            "WINDOW_FOCUS=$hasFocus | isCar=$isCar"
        )
    }

    override fun onDestroy() {
        exitCustomView()

        if (isCar) {
            NavBus.carListener = null
        }

        media.release()
        webView.destroy()
        history.close()

        super.onDestroy()
    }

    // ---- UI --------------------------------------------------------------------

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            v.toFloat(),
            resources.displayMetrics
        ).toInt()

    private fun buildToolbar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#202124"))
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }

        fun btn(label: String, onClick: () -> Unit) =
            Button(this).apply {
                text = label
                textSize = 20f
                minWidth = dp(56)
                minimumWidth = dp(56)
                minHeight = dp(56)
                minimumHeight = dp(56)
                setOnClickListener { onClick() }
            }

        bar.addView(btn("‹") {
            if (webView.canGoBack()) webView.goBack()
        })

        bar.addView(btn("›") {
            if (webView.canGoForward()) webView.goForward()
        })

        bar.addView(btn("⟳") {
            webView.reload()
        })

        bar.addView(btn("⌂") {
            goHome()
        })

        urlField = EditText(this).apply {
            setSingleLine()
            hint = "Search or enter address"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO

            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO) {
                    load(text.toString())
                    true
                } else {
                    false
                }
            }
        }

        bar.addView(urlField, LinearLayout.LayoutParams(0, WRAP, 1f))

        if (!isCar) {
            bar.addView(btn("🎤") {
                startVoice()
            })

            targetButton = btn("→Phone") {
                sendToCar = !sendToCar
                targetButton.text = if (sendToCar) "→Car" else "→Phone"
            }

            bar.addView(targetButton)
        }

        bar.addView(btn("History") {
            showHistory()
        })

        bar.addView(btn("⛶") {
            setToolbarVisible(false)
        })

        return bar
    }

    private fun setToolbarVisible(visible: Boolean) {
        toolbar.visibility = if (visible) View.VISIBLE else View.GONE
        peekButton.visibility = if (visible) View.GONE else View.VISIBLE
    }

    private fun applyImmersiveMode(on: Boolean) {
        val c = WindowInsetsControllerCompat(window, window.decorView)

        if (on) {
            c.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

            c.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            c.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun exitCustomView() {
        val v = customView ?: return

        fullscreenHost.removeView(v)
        fullscreenHost.visibility = View.GONE

        customViewCallback?.onCustomViewHidden()

        customView = null
        customViewCallback = null

        applyImmersiveMode(false)
    }

    // ---- navigation / history --------------------------------------------------

    private fun syncUrl(url: String) {
        if (!urlField.hasFocus()) {
            urlField.setText(
                if (url.startsWith(HOME_BASE)) "" else url
            )
        }
    }

    private fun load(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return

        val url = when {
            text.startsWith("http://") ||
                text.startsWith("https://") -> text

            !text.contains(' ') && text.contains('.') ->
                "https://$text"

            else ->
                "https://duckduckgo.com/?q=" +
                    URLEncoder.encode(text, "UTF-8")
        }

        urlField.clearFocus()

        if (sendToCar && !isCar) {
            if (NavBus.sendToCar(url)) {
                Toast.makeText(
                    this,
                    "Sent to car screen",
                    Toast.LENGTH_SHORT
                ).show()

                return
            }

            Toast.makeText(
                this,
                "Car Browser isn't open on the car screen; opening here",
                Toast.LENGTH_SHORT
            ).show()
        }

        webView.loadUrl(url)
    }

    private fun startVoice() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Search")

        try {
            voiceLauncher.launch(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "No voice search app found",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun onCarDisplay(): Boolean {
        val id: Int? =
            if (Build.VERSION.SDK_INT >= 30) {
                display?.displayId
            } else {
                windowManager.defaultDisplay.displayId
            }

        return id != null && id != Display.DEFAULT_DISPLAY
    }

    private fun goHome() {
        val sb = StringBuilder()

        sb.append(
            "<html><head><meta name='viewport' " +
                "content='width=device-width,initial-scale=1'>"
        )

        sb.append(
            "<style>body{background:#121212;color:#fff;" +
                "font-family:sans-serif;margin:24px}"
        )

        sb.append(
            "a{display:block;padding:18px;margin:8px 0;" +
                "background:#1e1e1e;border-radius:12px;"
        )

        sb.append(
            "color:#8ab4f8;text-decoration:none;font-size:20px}" +
                "h2{color:#aaa}</style></head><body>"
        )

        sb.append("<h2>Quick links</h2>")

        for ((name, url) in QUICK_LINKS) {
            sb.append("<a href='")
                .append(TextUtils.htmlEncode(url))
                .append("'>")
                .append(TextUtils.htmlEncode(name))
                .append("</a>")
        }

        val recent = history.recent(10)

        if (recent.isNotEmpty()) {
            sb.append("<h2>Recent</h2>")

            for (e in recent) {
                val label =
                    if (e.title.isBlank()) e.url else e.title

                sb.append("<a href='")
                    .append(TextUtils.htmlEncode(e.url))
                    .append("'>")
                    .append(TextUtils.htmlEncode(label))
                    .append("</a>")
            }
        }

        sb.append("</body></html>")

        webView.loadDataWithBaseURL(
            HOME_BASE,
            sb.toString(),
            "text/html",
            "utf-8",
            null
        )
    }

    private fun showHistory() {
        val items = history.recent()

        if (items.isEmpty()) {
            Toast.makeText(
                this,
                "No history yet",
                Toast.LENGTH_SHORT
            ).show()

            return
        }

        val fmt = DateFormat.getDateTimeInstance(
            DateFormat.SHORT,
            DateFormat.SHORT
        )

        val labels = items.map {
            (if (it.title.isBlank()) it.url else it.title) +
                "\n" + fmt.format(Date(it.visitedAt))
        }

        val list = ListView(this)

        list.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            labels
        )

        val dialog = AlertDialog.Builder(this)
            .setTitle("History")
            .setView(list)
            .setNegativeButton("Close", null)
            .setNeutralButton("Clear all") { _, _ ->
                history.clear()
            }
            .create()

        list.setOnItemClickListener { _, _, pos, _ ->
            load(items[pos].url)
            dialog.dismiss()
        }

        dialog.show()
    }
}
