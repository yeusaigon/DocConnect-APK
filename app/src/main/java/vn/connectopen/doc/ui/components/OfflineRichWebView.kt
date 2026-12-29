package vn.connectopen.doc.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.GestureDetector
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import vn.connectopen.doc.data.CustomFontManager
import vn.connectopen.doc.data.ScrollChromeGuard
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.URLDecoder
import java.util.Locale

/**
 * Imperative bridge handle for executing lightweight JS commands (search next/prev, outline jump,
 * mode/theme updates) without reloading the WebView.
 */
@Stable
class OfflineWebViewController {
    internal var webView: WebView? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun evaluateJs(script: String) {
        val target = webView ?: return
        mainHandler.post {
            runCatching { target.evaluateJavascript(script, null) }
        }
    }
}

internal class OfflineCellJsBridge(
    private val onCell: ((String, String) -> Unit)?,
    private val onCellDetail: ((String, String, String) -> Unit)?,
    private val onSearchMatches: ((Int, Int) -> Unit)?,
    private val onSheetNames: ((String) -> Unit)?,
    private val onRenderReady: (() -> Unit)?,
    private val onRenderError: ((String) -> Unit)?,
    private val onTextSelected: ((String) -> Unit)?,
    private val onCaretSpeakText: ((String) -> Unit)?,
    private val onAutoScrollEnded: (() -> Unit)?
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun onCellSelected(ref: String, value: String) {
        mainHandler.post {
            onCell?.invoke(ref, value)
            onCellDetail?.invoke(ref, value, "")
        }
    }

    @JavascriptInterface
    fun onCellSelectedDetail(ref: String, value: String, url: String) {
        mainHandler.post {
            onCell?.invoke(ref, value)
            onCellDetail?.invoke(ref, value, url)
        }
    }

    @JavascriptInterface
    fun onSearchMatches(current: Int, total: Int) {
        mainHandler.post { onSearchMatches?.invoke(current, total) }
    }

    @JavascriptInterface
    fun onSheetNames(jsonNames: String) {
        mainHandler.post { onSheetNames?.invoke(jsonNames) }
    }

    @JavascriptInterface
    fun onRenderReady() {
        mainHandler.post { onRenderReady?.invoke() }
    }

    @JavascriptInterface
    fun onRenderError(errorMessage: String) {
        mainHandler.post { onRenderError?.invoke(errorMessage) }
    }

    @JavascriptInterface
    fun onTextSelected(text: String) {
        mainHandler.post { onTextSelected?.invoke(text) }
    }

    @JavascriptInterface
    fun onCaretSpeakText(text: String) {
        mainHandler.post { onCaretSpeakText?.invoke(text) }
    }

    @JavascriptInterface
    fun onAutoScrollEnded() {
        mainHandler.post { onAutoScrollEnded?.invoke() }
    }
}

/**
 * Security-hardened 100% offline WebView (v5.0):
 * - Streams assets (JS/CSS/WOFF2), cached Office files (/doc), and media (/media/...) locally via
 *   shouldInterceptRequest (ZERO Base64 RAM inflation, ZERO internet permission required!)
 * - Blocks ALL external network URLs and filesystem access
 * - Cleanly destroys WebView on Dispose to prevent GPU/memory leaks across large documents
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun OfflineRichWebView(
    htmlContent: String? = null,
    assetHtmlPath: String? = null,
    streamedDocPath: String? = null,
    mediaBytes: Map<String, ByteArray> = emptyMap(),
    bootScript: String? = null,
    enableJsBridge: Boolean = false,
    loadWithOverviewMode: Boolean = true,
    controller: OfflineWebViewController? = null,
    onCellSelected: ((String, String) -> Unit)? = null,
    onCellSelectedDetail: ((String, String, String) -> Unit)? = null,
    onSearchMatches: ((current: Int, total: Int) -> Unit)? = null,
    onSheetNames: ((String) -> Unit)? = null,
    onRenderReady: (() -> Unit)? = null,
    onRenderError: ((String) -> Unit)? = null,
    onTextSelected: ((String) -> Unit)? = null,
    onCaretSpeakText: ((String) -> Unit)? = null,
    onAutoScrollEnded: (() -> Unit)? = null,
    onPointerTouch: ((xPx: Float, yPx: Float, actionMasked: Int, pointerCount: Int) -> Unit)? = null,
    onSingleTap: (() -> Unit)? = null,
    onScrollDirection: ((scrollingDown: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val latestOnCell by rememberUpdatedState(onCellSelected)
    val latestOnCellDetail by rememberUpdatedState(onCellSelectedDetail)
    val latestOnSearch by rememberUpdatedState(onSearchMatches)
    val latestOnSheets by rememberUpdatedState(onSheetNames)
    val latestOnReady by rememberUpdatedState(onRenderReady)
    val latestOnError by rememberUpdatedState(onRenderError)
    val latestOnTextSelected by rememberUpdatedState(onTextSelected)
    val latestOnCaretSpeakText by rememberUpdatedState(onCaretSpeakText)
    val latestOnAutoScrollEnded by rememberUpdatedState(onAutoScrollEnded)
    val latestOnPointerTouch by rememberUpdatedState(onPointerTouch)
    val latestOnTap by rememberUpdatedState(onSingleTap)
    val latestOnScroll by rememberUpdatedState(onScrollDirection)
    val latestDocPath by rememberUpdatedState(streamedDocPath)
    val latestMedia by rememberUpdatedState(mediaBytes)
    val latestBootScript by rememberUpdatedState(bootScript)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            val wv = webViewRef
            if (controller?.webView === wv) {
                controller?.webView = null
            }
            if (wv != null) {
                runCatching {
                    wv.stopLoading()
                    wv.removeJavascriptInterface("DocBridge")
                    wv.loadUrl("about:blank")
                    wv.clearHistory()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                webViewRef = this
                controller?.webView = this
                setBackgroundColor(Color.TRANSPARENT)
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = true
                settings.apply {
                    javaScriptEnabled = enableJsBridge
                    allowFileAccess = false
                    allowContentAccess = false
                    // Keep false so Chromium invokes shouldInterceptRequest for local virtual host
                    // https://offline.docconnect.local/...; shouldInterceptRequest strictly blocks ALL external hosts!
                    blockNetworkLoads = false
                    blockNetworkImage = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    this.loadWithOverviewMode = loadWithOverviewMode
                    domStorageEnabled = false
                }
                if (enableJsBridge) {
                    val jsBridge = OfflineCellJsBridge(
                        onCell = { ref, value -> latestOnCell?.invoke(ref, value) },
                        onCellDetail = { ref, value, url -> latestOnCellDetail?.invoke(ref, value, url) },
                        onSearchMatches = { cur, tot -> latestOnSearch?.invoke(cur, tot) },
                        onSheetNames = { json -> latestOnSheets?.invoke(json) },
                        onRenderReady = { latestOnReady?.invoke() },
                        onRenderError = { err -> latestOnError?.invoke(err) },
                        onTextSelected = { txt -> latestOnTextSelected?.invoke(txt) },
                        onCaretSpeakText = { txt -> latestOnCaretSpeakText?.invoke(txt) },
                        onAutoScrollEnded = { latestOnAutoScrollEnded?.invoke() }
                    )
                    addJavascriptInterface(jsBridge, "DocBridge")
                }

                val appContext = context.applicationContext
                val appAssets = appContext.assets
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        val script = latestBootScript
                        if (!script.isNullOrBlank() && view != null) {
                            view.evaluateJavascript(script, null)
                        }
                    }

                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val uri = request?.url ?: return emptyTextResponse()
                        val full = uri.toString()
                        if (full.startsWith("data:") || full.startsWith("blob:")) return null
                        if (!full.startsWith("https://offline.docconnect.local/")) {
                            return emptyTextResponse()
                        }

                        val path = uri.path.orEmpty()
                        // 1) Bundled local assets (JS engines, CSS, WOFF2 fonts)
                        if (path.startsWith("/assets/")) {
                            val assetRel = path.removePrefix("/assets/")
                            if (assetRel.contains("..")) return emptyTextResponse()
                            return runCatching {
                                val stream = appAssets.open(assetRel)
                                WebResourceResponse(
                                    guessAssetMime(assetRel),
                                    if (isTextMime(assetRel)) "UTF-8" else null,
                                    200,
                                    "OK",
                                    corsHeaders(),
                                    stream
                                )
                            }.getOrElse { emptyTextResponse() }
                        }

                        // 2) User-installed custom local fonts (Tier 1 priority: /user-fonts/custom.css & .ttf/.otf)
                        if (path == "/user-fonts/custom.css") {
                            val css = CustomFontManager.buildCustomFontsCss(
                                CustomFontManager.listInstalledFonts(appContext)
                            )
                            return WebResourceResponse(
                                "text/css",
                                "UTF-8",
                                200,
                                "OK",
                                corsHeaders(),
                                ByteArrayInputStream(css.toByteArray(Charsets.UTF_8))
                            )
                        }
                        if (path.startsWith("/user-fonts/")) {
                            val encodedName = path.removePrefix("/user-fonts/")
                            val fileName = runCatching { URLDecoder.decode(encodedName, "UTF-8") }.getOrDefault(encodedName)
                            val fontFile = CustomFontManager.resolveFontFile(appContext, fileName)
                            if (fontFile != null) {
                                return runCatching {
                                    WebResourceResponse(
                                        guessAssetMime(fileName),
                                        null,
                                        200,
                                        "OK",
                                        corsHeaders(),
                                        FileInputStream(fontFile)
                                    )
                                }.getOrElse { emptyTextResponse() }
                            }
                            return emptyTextResponse()
                        }

                        // 3) Streamed local cached document binary (0 Base64!)
                        if (path == "/doc") {
                            val docPath = latestDocPath
                            if (!docPath.isNullOrBlank()) {
                                val file = File(docPath)
                                if (file.exists() && file.canRead()) {
                                    return runCatching {
                                        WebResourceResponse(
                                            "application/octet-stream",
                                            null,
                                            200,
                                            "OK",
                                            corsHeaders(),
                                            FileInputStream(file)
                                        )
                                    }.getOrElse { emptyTextResponse() }
                                }
                            }
                            return emptyTextResponse()
                        }

                        // 3) Streamed embedded media image (/media/<encodedKey>)
                        if (path.startsWith("/media/")) {
                            val encodedKey = path.removePrefix("/media/")
                            val key = runCatching { URLDecoder.decode(encodedKey, "UTF-8") }.getOrDefault(encodedKey)
                            val bytes = latestMedia[key]
                            if (bytes != null) {
                                return WebResourceResponse(
                                    guessImageMime(key),
                                    null,
                                    200,
                                    "OK",
                                    corsHeaders(),
                                    ByteArrayInputStream(bytes)
                                )
                            }
                            return emptyTextResponse()
                        }

                        return null
                    }
                }

                val tapDetector = GestureDetector(
                    context,
                    object : GestureDetector.SimpleOnGestureListener() {
                        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                            latestOnTap?.invoke()
                            return false
                        }
                    }
                )
                setOnTouchListener { _, event ->
                    tapDetector.onTouchEvent(event)
                    latestOnPointerTouch?.invoke(event.x, event.y, event.actionMasked, event.pointerCount)
                    false
                }

                val scrollGuard = ScrollChromeGuard(
                    hideThresholdPx = 110,
                    showThresholdPx = 84,
                    topShowZonePx = 24,
                    cooldownMs = 400L
                )
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    val contentPx = (contentHeight * resources.displayMetrics.density).toInt()
                    val maxScroll = (contentPx - height).coerceAtLeast(0)
                    when (scrollGuard.onScroll(scrollY, maxScroll, SystemClock.uptimeMillis())) {
                        ScrollChromeGuard.Decision.HIDE_CHROME -> latestOnScroll?.invoke(true)
                        ScrollChromeGuard.Decision.SHOW_CHROME -> latestOnScroll?.invoke(false)
                        ScrollChromeGuard.Decision.NONE -> Unit
                    }
                }
            }
        },
        update = { webView ->
            controller?.webView = webView
            if (assetHtmlPath != null) {
                val loadKey = "asset:$assetHtmlPath|doc:${streamedDocPath.orEmpty()}"
                if (webView.tag != loadKey) {
                    webView.tag = loadKey
                    webView.loadUrl("https://offline.docconnect.local/assets/$assetHtmlPath")
                }
            } else if (htmlContent != null) {
                val hashKey = "html:${htmlContent.hashCode()}|len:${htmlContent.length}"
                if (webView.tag != hashKey) {
                    webView.tag = hashKey
                    webView.loadDataWithBaseURL(
                        "https://offline.docconnect.local/",
                        htmlContent,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            }
        }
    )
}

private fun corsHeaders(): Map<String, String> = mapOf(
    "Access-Control-Allow-Origin" to "https://offline.docconnect.local",
    "Cache-Control" to "no-store"
)

private fun emptyTextResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))

private fun isTextMime(path: String): Boolean {
    val lower = path.lowercase(Locale.ROOT)
    return lower.endsWith(".html") || lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".svg")
}

private fun guessAssetMime(path: String): String {
    val lower = path.lowercase(Locale.ROOT)
    return when {
        lower.endsWith(".html") -> "text/html"
        lower.endsWith(".js") -> "application/javascript"
        lower.endsWith(".css") -> "text/css"
        lower.endsWith(".woff2") -> "font/woff2"
        lower.endsWith(".ttf") -> "font/ttf"
        lower.endsWith(".otf") -> "font/otf"
        lower.endsWith(".svg") -> "image/svg+xml"
        else -> "application/octet-stream"
    }
}

private fun guessImageMime(key: String): String {
    val lower = key.lowercase(Locale.ROOT)
    return when {
        lower.endsWith(".png") -> "image/png"
        lower.endsWith(".webp") -> "image/webp"
        lower.endsWith(".gif") -> "image/gif"
        lower.endsWith(".svg") -> "image/svg+xml"
        else -> "image/jpeg"
    }
}
