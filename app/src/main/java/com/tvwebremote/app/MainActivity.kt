package com.tvwebremote.app

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var cursorOverlay: CursorOverlayView
    private lateinit var toolbarContainer: LinearLayout
    private lateinit var urlInput: EditText
    private lateinit var btnGo: Button
    private lateinit var btnModeToggle: Button
    private lateinit var btnQuickLogin: Button
    private lateinit var btnBookmarks: Button
    private lateinit var btnUserAgent: Button
    private lateinit var btnReload: Button
    private lateinit var modeBadge: TextView
    private lateinit var progressBar: ProgressBar

    private lateinit var storage: StorageManager
    private var spatialNavScript: String = ""

    private var isSpatialMode: Boolean = true
    private var isToolbarVisible: Boolean = true
    private var holdStepBoost: Float = 0f
    private var lastDpadTime: Long = 0L

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val BASE_CURSOR_STEP = 26f
        private const val MAX_CURSOR_STEP = 78f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        storage = StorageManager(this)
        isSpatialMode = storage.isSpatialMode
        spatialNavScript = assets.open("spatial_nav.js").bufferedReader().use { it.readText() }

        bindViews()
        setupWebView()
        setupToolbarActions()
        applyControlMode(showToast = false)

        val startUrl = storage.lastUrl
        urlInput.setText(startUrl)
        webView.loadUrl(startUrl)
    }

    private fun bindViews() {
        webView = findViewById(R.id.webView)
        cursorOverlay = findViewById(R.id.cursorOverlay)
        toolbarContainer = findViewById(R.id.toolbarContainer)
        urlInput = findViewById(R.id.urlInput)
        btnGo = findViewById(R.id.btnGo)
        btnModeToggle = findViewById(R.id.btnModeToggle)
        btnQuickLogin = findViewById(R.id.btnQuickLogin)
        btnBookmarks = findViewById(R.id.btnBookmarks)
        btnUserAgent = findViewById(R.id.btnUserAgent)
        btnReload = findViewById(R.id.btnReload)
        modeBadge = findViewById(R.id.modeBadge)
        progressBar = findViewById(R.id.progressBar)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = if (storage.useDesktopUserAgent) DESKTOP_UA else MOBILE_UA
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progressBar.visibility = if (newProgress in 1..99) View.VISIBLE else View.GONE
                progressBar.progress = newProgress
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank()) {
                    urlInput.setText(url)
                    storage.lastUrl = url
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                CookieManager.getInstance().flush()
                injectSpatialNavigation()
            }
        }
    }

    private fun setupToolbarActions() {
        btnGo.setOnClickListener {
            navigateToInputUrl()
        }

        urlInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                navigateToInputUrl()
                true
            } else {
                false
            }
        }

        btnModeToggle.setOnClickListener {
            toggleControlMode()
        }

        btnQuickLogin.setOnClickListener {
            showQuickLoginDialog()
        }

        btnBookmarks.setOnClickListener {
            showBookmarksDialog()
        }

        updateUserAgentButtonLabel()
        btnUserAgent.setOnClickListener {
            storage.useDesktopUserAgent = !storage.useDesktopUserAgent
            webView.settings.userAgentString =
                if (storage.useDesktopUserAgent) DESKTOP_UA else MOBILE_UA
            updateUserAgentButtonLabel()
            Toast.makeText(
                this,
                if (storage.useDesktopUserAgent) "Switched to Desktop Browser Mode" else "Switched to Mobile Browser Mode",
                Toast.LENGTH_SHORT
            ).show()
            webView.reload()
        }

        btnReload.setOnClickListener {
            webView.reload()
            hideToolbar()
        }
    }

    private fun updateUserAgentButtonLabel() {
        btnUserAgent.text = if (storage.useDesktopUserAgent) "UA: Desktop" else "UA: Mobile"
    }

    private fun navigateToInputUrl() {
        var target = urlInput.text.toString().trim()
        if (target.isEmpty()) return

        if (!target.startsWith("http://") && !target.startsWith("https://")) {
            target = if (target.contains(".") && !target.contains(" ")) {
                "https://$target"
            } else {
                "https://www.google.com/search?q=${android.net.Uri.encode(target)}"
            }
        }
        storage.lastUrl = target
        webView.loadUrl(target)
        hideToolbar()
    }

    private fun injectSpatialNavigation() {
        if (spatialNavScript.isNotBlank()) {
            webView.evaluateJavascript(spatialNavScript, null)
        }
    }

    private fun toggleControlMode() {
        isSpatialMode = !isSpatialMode
        storage.isSpatialMode = isSpatialMode
        applyControlMode(showToast = true)
    }

    private fun applyControlMode(showToast: Boolean) {
        if (isSpatialMode) {
            cursorOverlay.visibility = View.GONE
            btnModeToggle.text = "Mode: Spatial"
            modeBadge.text = "SPATIAL TOGGLE MODE  |  MENU: Toolbar  |  PLAY: Toggle"
            injectSpatialNavigation()
        } else {
            cursorOverlay.visibility = View.VISIBLE
            btnModeToggle.text = "Mode: Cursor"
            modeBadge.text = "VIRTUAL CURSOR MODE  |  MENU: Toolbar  |  OK: Click"
            webView.evaluateJavascript("window.__tvSpatialNav && window.__tvSpatialNav.clearHighlight();", null)
        }
        if (showToast) {
            Toast.makeText(
                this,
                if (isSpatialMode) "Direct Toggle / Spatial Mode enabled" else "Virtual Mouse Cursor Mode enabled",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun toggleToolbar() {
        if (isToolbarVisible) {
            hideToolbar()
        } else {
            isToolbarVisible = true
            toolbarContainer.visibility = View.VISIBLE
            btnModeToggle.requestFocus()
        }
    }

    private fun hideToolbar() {
        isToolbarVisible = false
        toolbarContainer.visibility = View.GONE
        webView.requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode

        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
            toggleToolbar()
            return true
        }

        if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            if (isToolbarVisible) {
                toggleControlMode()
            } else if (isSpatialMode) {
                webView.evaluateJavascript(
                    "window.__tvSpatialNav && window.__tvSpatialNav.toggleMedia();",
                    null
                )
            } else {
                simulateCursorClick()
            }
            return true
        }

        if (event.action == KeyEvent.ACTION_DOWN && !isToolbarVisible) {
            if (keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                webView.scrollBy(0, 420)
                return true
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) {
                webView.scrollBy(0, -420)
                return true
            }
        }

        if (isToolbarVisible) {
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_BACK) {
                hideToolbar()
                return true
            }
            if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_DOWN &&
                currentFocus != null && toolbarContainer.findFocus() != null
            ) {
                hideToolbar()
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        if (event.action == KeyEvent.ACTION_DOWN) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    toggleToolbar()
                }
                return true
            }

            if (isSpatialMode) {
                return handleSpatialKey(keyCode)
            } else {
                return handleCursorKey(keyCode)
            }
        }

        return super.dispatchKeyEvent(event)
    }

    private fun handleSpatialKey(keyCode: Int): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                webView.evaluateJavascript("window.__tvSpatialNav && window.__tvSpatialNav.move('up');", null)
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                webView.evaluateJavascript("window.__tvSpatialNav && window.__tvSpatialNav.move('down');", null)
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                webView.evaluateJavascript("window.__tvSpatialNav && window.__tvSpatialNav.move('left');", null)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                webView.evaluateJavascript("window.__tvSpatialNav && window.__tvSpatialNav.move('right');", null)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                webView.evaluateJavascript("window.__tvSpatialNav && window.__tvSpatialNav.activate();", null)
                true
            }
            else -> false
        }
    }

    private fun handleCursorKey(keyCode: Int): Boolean {
        val now = SystemClock.uptimeMillis()
        holdStepBoost = if (now - lastDpadTime < 140L) {
            (holdStepBoost + 6f).coerceAtMost(MAX_CURSOR_STEP - BASE_CURSOR_STEP)
        } else {
            0f
        }
        lastDpadTime = now
        val step = BASE_CURSOR_STEP + holdStepBoost

        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                cursorOverlay.moveBy(0f, -step)
                if (cursorOverlay.cursorY < 70f) webView.scrollBy(0, -140)
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                cursorOverlay.moveBy(0f, step)
                if (cursorOverlay.cursorY > cursorOverlay.height - 70f) webView.scrollBy(0, 140)
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                cursorOverlay.moveBy(-step, 0f)
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                cursorOverlay.moveBy(step, 0f)
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                simulateCursorClick()
                true
            }
            else -> false
        }
    }

    private fun simulateCursorClick() {
        val x = cursorOverlay.cursorX
        val y = cursorOverlay.cursorY
        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(now, now + 45, MotionEvent.ACTION_UP, x, y, 0)
        webView.dispatchTouchEvent(down)
        webView.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    private fun showQuickLoginDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_quick_login, null)
        val inputSiteName = dialogView.findViewById<EditText>(R.id.inputSiteName)
        val inputUsername = dialogView.findViewById<EditText>(R.id.inputUsername)
        val inputPassword = dialogView.findViewById<EditText>(R.id.inputPassword)
        val checkSaveProfile = dialogView.findViewById<CheckBox>(R.id.checkSaveProfile)
        val checkAutoSubmit = dialogView.findViewById<CheckBox>(R.id.checkAutoSubmit)

        val currentUrl = webView.url ?: storage.lastUrl
        val hostTitle = android.net.Uri.parse(currentUrl).host ?: "Current Site"
        inputSiteName.setText(hostTitle)

        val savedProfiles = storage.getLoginProfiles()
        val matched = savedProfiles.firstOrNull {
            currentUrl.contains(it.siteName, ignoreCase = true) ||
                it.url.equals(currentUrl, ignoreCase = true)
        }
        if (matched != null) {
            inputUsername.setText(matched.username)
            inputPassword.setText(matched.password)
        }

        val builder = AlertDialog.Builder(this)
            .setTitle("Quick Login & Auto-Fill")
            .setView(dialogView)
            .setPositiveButton("Auto-Fill Page") { _, _ ->
                val siteName = inputSiteName.text.toString().trim().ifEmpty { hostTitle }
                val user = inputUsername.text.toString().trim()
                val pass = inputPassword.text.toString()
                val autoSubmit = checkAutoSubmit.isChecked

                if (checkSaveProfile.isChecked && user.isNotEmpty()) {
                    storage.saveLoginProfile(LoginProfile(siteName, currentUrl, user, pass))
                }
                injectAutoFill(user, pass, autoSubmit)
                hideToolbar()
            }
            .setNegativeButton("Cancel", null)

        if (savedProfiles.isNotEmpty()) {
            builder.setNeutralButton("Saved Logins (${savedProfiles.size})") { _, _ ->
                showSavedLoginsPicker(savedProfiles)
            }
        }

        builder.show()
    }

    private fun showSavedLoginsPicker(profiles: List<LoginProfile>) {
        val labels = profiles.map { "${it.siteName} (${it.username})" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Select Saved Login")
            .setItems(labels) { _, which ->
                val selected = profiles[which]
                if (webView.url != selected.url && selected.url.startsWith("http")) {
                    webView.loadUrl(selected.url)
                    Toast.makeText(
                        this,
                        "Opening ${selected.siteName}. Open Quick Login again to auto-fill.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    injectAutoFill(selected.username, selected.password, autoSubmit = true)
                }
                hideToolbar()
            }
            .setNegativeButton("Clear All Saved") { _, _ ->
                storage.clearAllLogins()
                Toast.makeText(this, "Saved login profiles cleared", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("Close", null)
            .show()
    }

    private fun injectAutoFill(username: String, password: String, autoSubmit: Boolean) {
        injectSpatialNavigation()
        val uJson = JSONObject.quote(username)
        val pJson = JSONObject.quote(password)
        val js = "window.__tvSpatialNav && window.__tvSpatialNav.autoFillCredentials($uJson, $pJson, $autoSubmit);"
        webView.evaluateJavascript(js) { result ->
            val msg = if (result != null && result.contains("filled")) {
                "Credentials filled on page"
            } else {
                "No visible login fields detected on this page"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showBookmarksDialog() {
        val bookmarks = storage.getBookmarks()
        val items = mutableListOf("+ Save Current Page to Bookmarks")
        items.addAll(bookmarks.map { "${it.title}  (${it.url})" })

        AlertDialog.Builder(this)
            .setTitle("Bookmarks")
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) {
                    val url = webView.url ?: storage.lastUrl
                    val title = webView.title?.takeIf { it.isNotBlank() }
                        ?: (android.net.Uri.parse(url).host ?: "Saved Site")
                    storage.addBookmark(SavedSite(title, url))
                    Toast.makeText(this, "Saved: $title", Toast.LENGTH_SHORT).show()
                } else {
                    val chosen = bookmarks[which - 1]
                    urlInput.setText(chosen.url)
                    webView.loadUrl(chosen.url)
                    hideToolbar()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }
}
