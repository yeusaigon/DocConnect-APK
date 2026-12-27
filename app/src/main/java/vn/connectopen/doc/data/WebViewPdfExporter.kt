package vn.connectopen.doc.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% Public-SDK, Google Play compliant WYSIWYG & Vector PDF exporter (v5.2).
 *
 * Dual-mode architecture:
 * 1. [exportToPdfFile]: 1-tap direct `.pdf` file export via offscreen WebView + `PdfDocument`.
 *    Renders the exact original-fidelity Office engine (`docx-preview`, styled Excel, 16:9 PowerPoint)
 *    with bundled/custom Vietnamese fonts and clean `@media print` CSS, slicing along exact page bounds
 *    so lines and slides are never cut in half.
 * 2. [printDocumentWithVectorPdf]: True Chromium Skia Vector PDF / Wireless Print via
 *    `PrintManager` + `webView.createPrintDocumentAdapter()` (100% public Android SDK API,
 *    selectable & searchable embedded Vietnamese fonts).
 */
internal class ExportPrintJsBridge(
    private val mainHandler: Handler,
    private val readyDeferred: CompletableDeferred<String>
) {
    @JavascriptInterface
    fun onPrintReady(metricsJson: String) {
        mainHandler.post {
            if (!readyDeferred.isCompleted) readyDeferred.complete(metricsJson)
        }
    }

    @JavascriptInterface
    fun onRenderError(errorMessage: String) {
        mainHandler.post {
            if (!readyDeferred.isCompleted) {
                readyDeferred.completeExceptionally(IllegalStateException(errorMessage))
            }
        }
    }

    @JavascriptInterface
    fun onRenderReady() = Unit

    @JavascriptInterface
    fun onSheetNames(json: String) = Unit

    @JavascriptInterface
    fun onSearchMatches(c: Int, t: Int) = Unit
}

object WebViewPdfExporter {

    private const val RENDER_TIMEOUT_MS = 22_000L
    private const val MAX_EXPORT_PAGES = 45
    private const val MAX_LAYOUT_HEIGHT_PX = 44_000

    private var activePrintWebView: WebView? = null

    internal data class PrintPageRect(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int
    )

    internal data class PrintPageMetrics(
        val totalWidth: Int,
        val totalHeight: Int,
        val pages: List<PrintPageRect>
    )

    private sealed interface ExportPayload {
        val baseCssWidth: Int
        val baseCssHeight: Int
        val isLandscape: Boolean
        val streamedDocPath: String?
        val mediaBytes: Map<String, ByteArray>

        data class AssetEngine(
            val assetPath: String,
            val bootScript: String,
            override val baseCssWidth: Int,
            override val baseCssHeight: Int,
            override val isLandscape: Boolean,
            override val streamedDocPath: String? = null,
            override val mediaBytes: Map<String, ByteArray> = emptyMap()
        ) : ExportPayload

        data class InlineHtml(
            val html: String,
            override val baseCssWidth: Int,
            override val baseCssHeight: Int,
            override val isLandscape: Boolean,
            override val streamedDocPath: String? = null,
            override val mediaBytes: Map<String, ByteArray> = emptyMap()
        ) : ExportPayload
    }

    /**
     * Must be invoked in MainActivity.onCreate() before any WebView is constructed so Android
     * Chromium renders offscreen full-document pages without clipping.
     */
    fun enableWholeDocumentDrawing() {
        runCatching { WebView.enableSlowWholeDocumentDraw() }
    }

    /**
     * Releases any retained WebView used by an active Android system Print dialog.
     */
    fun releasePrintSession() {
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            destroyQuietly(activePrintWebView)
            activePrintWebView = null
        }
    }

    internal fun parsePageMetricsJson(rawJson: String, fallbackW: Int, fallbackH: Int): PrintPageMetrics {
        return runCatching {
            val obj = JSONObject(rawJson)
            val totalW = obj.optInt("totalWidth", fallbackW).coerceAtLeast(300)
            val totalH = obj.optInt("totalHeight", fallbackH).coerceAtLeast(300)
            val arr = obj.optJSONArray("pages")
            val rects = ArrayList<PrintPageRect>()
            if (arr != null) {
                for (i in 0 until minOf(arr.length(), MAX_EXPORT_PAGES)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val w = item.optInt("width", fallbackW).coerceAtLeast(100)
                    val h = item.optInt("height", fallbackH).coerceAtLeast(100)
                    rects.add(
                        PrintPageRect(
                            x = item.optInt("x", 0).coerceAtLeast(0),
                            y = item.optInt("y", 0).coerceAtLeast(0),
                            width = w,
                            height = h
                        )
                    )
                }
            }
            if (rects.isEmpty()) {
                rects.add(PrintPageRect(0, 0, totalW, minOf(totalH, fallbackH)))
            }
            PrintPageMetrics(totalW, totalH, rects)
        }.getOrElse {
            PrintPageMetrics(fallbackW, fallbackH, listOf(PrintPageRect(0, 0, fallbackW, fallbackH)))
        }
    }

    internal fun computePdfPageSizePt(rect: PrintPageRect, forceLandscape: Boolean): Pair<Int, Int> {
        val isLand = forceLandscape || rect.width > rect.height
        return if (isLand) {
            val ptW = 842
            val ptH = (ptW.toFloat() * rect.height / rect.width.coerceAtLeast(1))
                .roundToInt()
                .coerceIn(440, 640)
            ptW to ptH
        } else {
            val ptW = 595
            val ptH = (ptW.toFloat() * rect.height / rect.width.coerceAtLeast(1))
                .roundToInt()
                .coerceIn(720, 920)
            ptW to ptH
        }
    }

    private fun buildPayload(
        doc: ParsedDocument,
        fontPreset: ReaderFontPreset
    ): ExportPayload? = when (doc) {
        is ParsedDocument.WordDocument -> {
            val canUseDocxEngine = doc.docFormat == DocFormat.DOCX &&
                !doc.usedSafeFallback &&
                !doc.sourceFilePath.isNullOrBlank() &&
                File(doc.sourceFilePath).exists()
            if (canUseDocxEngine) {
                val opts = JSONObject().apply {
                    put("printMode", true)
                    put("mode", "a4")
                    put("theme", "light")
                    put("fontPreset", fontPreset.jsKey)
                }
                ExportPayload.AssetEngine(
                    assetPath = "engines/docx_viewer.html",
                    bootScript = "window.bootFromStream('https://offline.docconnect.local/doc', $opts);",
                    baseCssWidth = 794,
                    baseCssHeight = 1123,
                    isLandscape = false,
                    streamedDocPath = doc.sourceFilePath
                )
            } else {
                ExportPayload.InlineHtml(
                    html = RichOfficeHtmlRenderer.renderWordHtml(
                        doc = doc,
                        a4PageMode = true,
                        darkCanvas = false,
                        sepiaCanvas = false,
                        fontSizeSp = 15f,
                        searchQuery = "",
                        fontPreset = fontPreset,
                        printMode = true
                    ),
                    baseCssWidth = 794,
                    baseCssHeight = 1123,
                    isLandscape = false,
                    mediaBytes = doc.media
                )
            }
        }
        is ParsedDocument.SpreadsheetDocument -> {
            val useSheetJs = doc.useSheetJsEngine &&
                !doc.sourceFilePath.isNullOrBlank() &&
                File(doc.sourceFilePath).exists()
            if (useSheetJs) {
                val opts = JSONObject().apply {
                    put("printMode", true)
                    put("dark", false)
                    put("freeze", false)
                    put("fontPreset", fontPreset.jsKey)
                    put("sheetIndex", 0)
                }
                ExportPayload.AssetEngine(
                    assetPath = "engines/sheet_viewer.html",
                    bootScript = "window.bootSheetJsFromStream('https://offline.docconnect.local/doc', $opts);",
                    baseCssWidth = 1122,
                    baseCssHeight = 794,
                    isLandscape = true,
                    streamedDocPath = doc.sourceFilePath
                )
            } else {
                ExportPayload.InlineHtml(
                    html = RichOfficeHtmlRenderer.renderSpreadsheetPrintHtml(doc, fontPreset),
                    baseCssWidth = 1122,
                    baseCssHeight = 794,
                    isLandscape = true
                )
            }
        }
        is ParsedDocument.PresentationDocument -> {
            val firstAspect = doc.slides.firstOrNull()?.aspectRatio?.coerceIn(1.2f, 2.2f) ?: (16f / 9f)
            val baseH = (960f / firstAspect).roundToInt()
            ExportPayload.InlineHtml(
                html = RichOfficeHtmlRenderer.renderPresentationPrintHtml(doc),
                baseCssWidth = 960,
                baseCssHeight = baseH,
                isLandscape = true,
                mediaBytes = doc.media
            )
        }
        else -> null
    }

    /**
     * 1-tap WYSIWYG export to a direct `.pdf` File preserving original Office fonts, tables,
     * images, borders, and page layout. Falls back safely to [DocumentExporter.exportFallbackPdf]
     * for plain text / legacy formats or if offscreen WebView rendering is unavailable.
     */
    suspend fun exportToPdfFile(
        context: Context,
        doc: ParsedDocument,
        fontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT
    ): File {
        if (doc is ParsedDocument.PdfHandle) {
            return DocumentExporter.exportFallbackPdf(context, doc)
        }
        val payload = buildPayload(doc, fontPreset)
            ?: return DocumentExporter.exportFallbackPdf(context, doc)

        return runCatching {
            renderPayloadToPdfFile(context, doc.title, payload)
        }.getOrElse {
            DocumentExporter.exportFallbackPdf(context, doc)
        }
    }

    /**
     * True Chromium Vector PDF & Wireless Print via public `PrintManager` + `WebView.createPrintDocumentAdapter`.
     * Produces selectable, searchable, font-embedded PDF when user taps "Lưu dưới dạng PDF" or prints.
     */
    suspend fun printDocumentWithVectorPdf(
        activityContext: Context,
        doc: ParsedDocument,
        fontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT
    ) {
        if (doc is ParsedDocument.PdfHandle) {
            DocumentExporter.printPdfFile(activityContext, File(doc.renderFilePath), doc.title)
            return
        }
        val payload = buildPayload(doc, fontPreset)
        if (payload == null) {
            val fallbackPdf = DocumentExporter.exportFallbackPdf(activityContext, doc)
            DocumentExporter.printPdfFile(activityContext, fallbackPdf, doc.title)
            return
        }

        val printed = runCatching {
            withContext(Dispatchers.Main) {
                destroyQuietly(activePrintWebView)
                activePrintWebView = null

                val (webView, _) = loadAndAwaitPayload(activityContext, payload)
                activePrintWebView = webView

                val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                    ?: throw IllegalStateException("PrintManager unavailable")
                val jobName = sanitizeJobName(doc.title)
                val adapter = webView.createPrintDocumentAdapter(jobName)
                val mediaSize = if (payload.isLandscape) {
                    PrintAttributes.MediaSize.ISO_A4.asLandscape()
                } else {
                    PrintAttributes.MediaSize.ISO_A4
                }
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(mediaSize)
                    .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                    .setResolution(PrintAttributes.Resolution("docconnect_pdf", "PDF", 300, 300))
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                printManager.print(jobName, adapter, attrs)
            }
        }.isSuccess

        if (!printed) {
            val fallbackPdf = DocumentExporter.exportFallbackPdf(activityContext, doc)
            DocumentExporter.printPdfFile(activityContext, fallbackPdf, doc.title)
        }
    }

    private suspend fun renderPayloadToPdfFile(
        context: Context,
        title: String,
        payload: ExportPayload
    ): File {
        val pdfDocument = PdfDocument()
        var webView: WebView? = null
        try {
            withContext(Dispatchers.Main) {
                val (wv, metrics) = loadAndAwaitPayload(context, payload)
                webView = wv

                val jsInnerW = queryJsInnerWidth(wv, payload.baseCssWidth.toFloat())
                val cssToView = (wv.width.toFloat() / jsInnerW.coerceAtLeast(300f)).coerceIn(0.5f, 4.0f)

                val fullViewW = (metrics.totalWidth * cssToView).roundToInt().coerceIn(595, 4200)
                val fullViewH = (metrics.totalHeight * cssToView).roundToInt().coerceIn(595, MAX_LAYOUT_HEIGHT_PX)

                wv.measure(
                    View.MeasureSpec.makeMeasureSpec(fullViewW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(fullViewH, View.MeasureSpec.EXACTLY)
                )
                wv.layout(0, 0, fullViewW, fullViewH)
                awaitVisualFrame(wv)

                val pagesToDraw = metrics.pages.take(MAX_EXPORT_PAGES)
                pagesToDraw.forEachIndexed { idx, rect ->
                    val (pagePtW, pagePtH) = computePdfPageSizePt(rect, payload.isLandscape && payload !is ExportPayload.AssetEngine)
                    val vx = rect.x * cssToView
                    val vy = rect.y * cssToView
                    val vw = (rect.width * cssToView).coerceAtLeast(1f)
                    val vh = (rect.height * cssToView).coerceAtLeast(1f)

                    if (vy >= fullViewH) return@forEachIndexed

                    val page = pdfDocument.startPage(
                        PdfDocument.PageInfo.Builder(pagePtW, pagePtH, idx + 1).create()
                    )
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    canvas.save()
                    val scaleX = pagePtW.toFloat() / vw
                    val scaleY = pagePtH.toFloat() / vh
                    val uniformScale = minOf(scaleX, scaleY)
                    val offsetX = (pagePtW - vw * uniformScale) / 2f
                    val offsetY = (pagePtH - vh * uniformScale) / 2f
                    canvas.translate(offsetX, offsetY)
                    canvas.scale(uniformScale, uniformScale)
                    canvas.translate(-vx, -vy)
                    canvas.clipRect(vx, vy, vx + vw, vy + vh)
                    wv.draw(canvas)
                    canvas.restore()
                    pdfDocument.finishPage(page)
                }
            }

            return withContext(Dispatchers.IO) {
                val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(outDir, "${sanitizeJobName(title)}_converted.pdf")
                FileOutputStream(outFile).use { fos ->
                    pdfDocument.writeTo(fos)
                }
                outFile
            }
        } finally {
            pdfDocument.close()
            withContext(Dispatchers.Main) {
                destroyQuietly(webView)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun loadAndAwaitPayload(
        context: Context,
        payload: ExportPayload
    ): Pair<WebView, PrintPageMetrics> {
        val readyDeferred = CompletableDeferred<String>()
        val mainHandler = Handler(Looper.getMainLooper())
        val density = context.resources.displayMetrics.density.coerceIn(1f, 2.5f)
        val initW = (payload.baseCssWidth * density).roundToInt()
        val initH = (payload.baseCssHeight * density).roundToInt()

        val webView = WebView(context).apply {
            setBackgroundColor(Color.WHITE)
            setLayerType(View.LAYER_TYPE_NONE, null)
            settings.apply {
                javaScriptEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                blockNetworkLoads = false
                blockNetworkImage = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                useWideViewPort = false
                loadWithOverviewMode = false
                domStorageEnabled = false
                textZoom = 100
            }
            measure(
                View.MeasureSpec.makeMeasureSpec(initW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(initH, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, initW, initH)
        }

        webView.addJavascriptInterface(ExportPrintJsBridge(mainHandler, readyDeferred), "DocBridge")

        val appContext = context.applicationContext
        val appAssets = appContext.assets
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (payload is ExportPayload.AssetEngine && view != null) {
                    view.evaluateJavascript(payload.bootScript, null)
                }
            }

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                return interceptOfflineRequest(
                    appContext = appContext,
                    appAssets = appAssets,
                    request = request,
                    streamedDocPath = payload.streamedDocPath,
                    mediaBytes = payload.mediaBytes
                )
            }
        }

        when (payload) {
            is ExportPayload.AssetEngine -> {
                webView.loadUrl("https://offline.docconnect.local/assets/${payload.assetPath}")
            }
            is ExportPayload.InlineHtml -> {
                webView.loadDataWithBaseURL(
                    "https://offline.docconnect.local/",
                    payload.html,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }

        val rawMetrics = try {
            withTimeout(RENDER_TIMEOUT_MS) { readyDeferred.await() }
        } catch (err: Throwable) {
            destroyQuietly(webView)
            throw err
        }

        val metrics = parsePageMetricsJson(rawMetrics, payload.baseCssWidth, payload.baseCssHeight)
        return webView to metrics
    }

    private suspend fun queryJsInnerWidth(webView: WebView, fallback: Float): Float {
        val deferred = CompletableDeferred<Float>()
        webView.evaluateJavascript("window.innerWidth") { raw ->
            val parsed = raw?.trim()?.removeSurrounding("\"")?.toFloatOrNull()
            deferred.complete(parsed?.takeIf { it > 100f } ?: fallback)
        }
        return runCatching { withTimeout(2000L) { deferred.await() } }.getOrDefault(fallback)
    }

    private suspend fun awaitVisualFrame(webView: WebView) {
        val done = CompletableDeferred<Unit>()
        val handler = Handler(Looper.getMainLooper())
        runCatching {
            webView.postVisualStateCallback(System.nanoTime(), object : WebView.VisualStateCallback() {
                override fun onComplete(requestId: Long) {
                    handler.postDelayed({ if (!done.isCompleted) done.complete(Unit) }, 140L)
                }
            })
        }.onFailure {
            handler.postDelayed({ if (!done.isCompleted) done.complete(Unit) }, 220L)
        }
        runCatching { withTimeout(1500L) { done.await() } }
    }

    private fun destroyQuietly(webView: WebView?) {
        if (webView == null) return
        runCatching {
            webView.stopLoading()
            webView.removeJavascriptInterface("DocBridge")
            webView.loadUrl("about:blank")
            webView.destroy()
        }
    }

    private fun interceptOfflineRequest(
        appContext: Context,
        appAssets: android.content.res.AssetManager,
        request: WebResourceRequest?,
        streamedDocPath: String?,
        mediaBytes: Map<String, ByteArray>
    ): WebResourceResponse? {
        val uri = request?.url ?: return emptyResponse()
        val full = uri.toString()
        if (full.startsWith("data:") || full.startsWith("blob:")) return null
        if (!full.startsWith("https://offline.docconnect.local/")) return emptyResponse()

        val path = uri.path.orEmpty()
        val headers = mapOf(
            "Access-Control-Allow-Origin" to "https://offline.docconnect.local",
            "Cache-Control" to "no-store"
        )

        if (path.startsWith("/assets/")) {
            val rel = path.removePrefix("/assets/")
            if (rel.contains("..")) return emptyResponse()
            return runCatching {
                WebResourceResponse(
                    guessMime(rel),
                    if (isText(rel)) "UTF-8" else null,
                    200,
                    "OK",
                    headers,
                    appAssets.open(rel)
                )
            }.getOrElse { emptyResponse() }
        }

        if (path == "/user-fonts/custom.css") {
            val css = CustomFontManager.buildCustomFontsCss(CustomFontManager.listInstalledFonts(appContext))
            return WebResourceResponse(
                "text/css", "UTF-8", 200, "OK", headers,
                ByteArrayInputStream(css.toByteArray(Charsets.UTF_8))
            )
        }
        if (path.startsWith("/user-fonts/")) {
            val enc = path.removePrefix("/user-fonts/")
            val name = runCatching { URLDecoder.decode(enc, "UTF-8") }.getOrDefault(enc)
            val file = CustomFontManager.resolveFontFile(appContext, name) ?: return emptyResponse()
            return runCatching {
                WebResourceResponse(guessMime(name), null, 200, "OK", headers, FileInputStream(file))
            }.getOrElse { emptyResponse() }
        }

        if (path == "/doc") {
            if (!streamedDocPath.isNullOrBlank()) {
                val file = File(streamedDocPath)
                if (file.exists() && file.canRead()) {
                    return runCatching {
                        WebResourceResponse("application/octet-stream", null, 200, "OK", headers, FileInputStream(file))
                    }.getOrElse { emptyResponse() }
                }
            }
            return emptyResponse()
        }

        if (path.startsWith("/media/")) {
            val enc = path.removePrefix("/media/")
            val key = runCatching { URLDecoder.decode(enc, "UTF-8") }.getOrDefault(enc)
            val bytes = mediaBytes[key] ?: return emptyResponse()
            return WebResourceResponse(guessMime(key), null, 200, "OK", headers, ByteArrayInputStream(bytes))
        }

        return null
    }

    private fun emptyResponse(): WebResourceResponse =
        WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))

    private fun isText(path: String): Boolean {
        val l = path.lowercase(Locale.ROOT)
        return l.endsWith(".html") || l.endsWith(".js") || l.endsWith(".css") || l.endsWith(".svg")
    }

    private fun guessMime(path: String): String {
        val l = path.lowercase(Locale.ROOT)
        return when {
            l.endsWith(".html") -> "text/html"
            l.endsWith(".js") -> "application/javascript"
            l.endsWith(".css") -> "text/css"
            l.endsWith(".woff2") -> "font/woff2"
            l.endsWith(".ttf") -> "font/ttf"
            l.endsWith(".otf") -> "font/otf"
            l.endsWith(".svg") -> "image/svg+xml"
            l.endsWith(".png") -> "image/png"
            l.endsWith(".webp") -> "image/webp"
            l.endsWith(".gif") -> "image/gif"
            l.endsWith(".jpg") || l.endsWith(".jpeg") -> "image/jpeg"
            else -> "application/octet-stream"
        }
    }

    private fun sanitizeJobName(name: String): String {
        val stem = name.substringBeforeLast('.').ifBlank { "document" }
        return stem.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48)
    }
}
