package vn.connectopen.doc.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.GestureDetector
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

/**
 * Security-hardened 100% offline WebView for Rich Office rendering (Word A4, Styled Excel, 16:9 Slides).
 * - Blocks ALL network traffic & external file access (safe for Play 0-Internet flavor!)
 * - Supports silky native Chromium pinch-to-zoom (up to 5x)
 * - Reports scroll direction for auto-hiding top headers and single taps for immersive toggle.
 */
internal class OfflineCellJsBridge(
    private val onCell: ((String, String) -> Unit)?
) {
    @JavascriptInterface
    fun onCellSelected(ref: String, value: String) {
        onCell?.invoke(ref, value)
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun OfflineRichWebView(
    htmlContent: String,
    enableJsBridge: Boolean = false,
    onCellSelected: ((String, String) -> Unit)? = null,
    onSingleTap: (() -> Unit)? = null,
    onScrollDirection: ((scrollingDown: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val latestOnCell by rememberUpdatedState(onCellSelected)
    val latestOnTap by rememberUpdatedState(onSingleTap)
    val latestOnScroll by rememberUpdatedState(onScrollDirection)

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isVerticalScrollBarEnabled = true
                isHorizontalScrollBarEnabled = true
                settings.apply {
                    javaScriptEnabled = enableJsBridge
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    blockNetworkImage = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    setSupportZoom(true)
                    builtInZoomControls = true
                    displayZoomControls = false
                    useWideViewPort = true
                    loadWithOverviewMode = true
                    domStorageEnabled = false
                }
                if (enableJsBridge) {
                    val jsBridge = OfflineCellJsBridge { ref, value -> latestOnCell?.invoke(ref, value) }
                    addJavascriptInterface(jsBridge, "DocBridge")
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                    override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                        val url = request?.url?.toString().orEmpty()
                        return if (url.startsWith("data:") || url.startsWith("https://offline.docconnect.local/")) {
                            null
                        } else {
                            WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                        }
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
                    false
                }

                var lastScrollY = 0
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    val delta = scrollY - lastScrollY
                    if (delta > 18 && scrollY > 40) {
                        latestOnScroll?.invoke(true)
                        lastScrollY = scrollY
                    } else if (delta < -22 || scrollY <= 12) {
                        latestOnScroll?.invoke(false)
                        lastScrollY = scrollY
                    }
                }
            }
        },
        update = { webView ->
            if (webView.tag != htmlContent.hashCode()) {
                webView.tag = htmlContent.hashCode()
                webView.loadDataWithBaseURL(
                    "https://offline.docconnect.local/",
                    htmlContent,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}
