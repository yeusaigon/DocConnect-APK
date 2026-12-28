package vn.connectopen.doc.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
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
import java.net.URLDecoder
import java.util.Locale
import kotlin.math.roundToInt

internal class ExportPrintJsBridge(
    private val mainHandler: Handler,
    private val readyDeferred: CompletableDeferred<Unit>
) {
    @JavascriptInterface
    fun onPrintReady(metricsJson: String) {
        mainHandler.post {
            if (!readyDeferred.isCompleted) readyDeferred.complete(Unit)
        }
    }

    @JavascriptInterface
    fun onRenderReady() {
        mainHandler.post {
            if (!readyDeferred.isCompleted) readyDeferred.complete(Unit)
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
    fun onSheetNames(json: String) = Unit

    @JavascriptInterface
    fun onSearchMatches(c: Int, t: Int) = Unit
}

/**
 * 100% Public-SDK, Google Play compliant Vector PDF & Wireless Print exporter (v5.3).
 *
 * Uses Chromium's native Skia Vector `PrintDocumentAdapter` via Android's `PrintManager` so every
 * exported PDF (Word, Excel, PowerPoint, Text) preserves original Office fonts (bundled + custom),
 * exact layouts, selectable/searchable Vietnamese text, and compact vector file size.
 */
object WebViewPdfExporter {

    private const val RENDER_TIMEOUT_MS = 22_000L

    private var activePrintWebView: WebView? = null

    internal sealed interface VectorPrintPayload {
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
        ) : VectorPrintPayload

        data class InlineHtml(
            val html: String,
            override val baseCssWidth: Int,
            override val baseCssHeight: Int,
            override val isLandscape: Boolean,
            override val streamedDocPath: String? = null,
            override val mediaBytes: Map<String, ByteArray> = emptyMap()
        ) : VectorPrintPayload
    }

    fun releasePrintSession() {
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            destroyQuietly(activePrintWebView)
            activePrintWebView = null
        }
    }

    internal fun buildVectorPrintPayload(
        doc: ParsedDocument,
        fontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT
    ): VectorPrintPayload? = when (doc) {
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
                VectorPrintPayload.AssetEngine(
                    assetPath = "engines/docx_viewer.html",
                    bootScript = "window.bootFromStream('https://offline.docconnect.local/doc', $opts);",
                    baseCssWidth = 794,
                    baseCssHeight = 1123,
                    isLandscape = false,
                    streamedDocPath = doc.sourceFilePath
                )
            } else {
                VectorPrintPayload.InlineHtml(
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
                VectorPrintPayload.AssetEngine(
                    assetPath = "engines/sheet_viewer.html",
                    bootScript = "window.bootSheetJsFromStream('https://offline.docconnect.local/doc', $opts);",
                    baseCssWidth = 1122,
                    baseCssHeight = 794,
                    isLandscape = true,
                    streamedDocPath = doc.sourceFilePath
                )
            } else {
                VectorPrintPayload.InlineHtml(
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
            VectorPrintPayload.InlineHtml(
                html = RichOfficeHtmlRenderer.renderPresentationPrintHtml(doc),
                baseCssWidth = 960,
                baseCssHeight = baseH,
                isLandscape = true,
                mediaBytes = doc.media
            )
        }
        is ParsedDocument.PlainTextDocument -> {
            VectorPrintPayload.InlineHtml(
                html = renderPlainTextPrintHtml(doc.title, doc.lines, doc.isMarkdown),
                baseCssWidth = 794,
                baseCssHeight = 1123,
                isLandscape = false
            )
        }
        is ParsedDocument.StructuredTextDocument -> {
            VectorPrintPayload.InlineHtml(
                html = RichStructuredHtmlRenderer.renderStructuredHtml(
                    doc = doc,
                    darkCanvas = false,
                    sepiaCanvas = false,
                    printMode = true
                ),
                baseCssWidth = 794,
                baseCssHeight = 1123,
                isLandscape = false
            )
        }
        is ParsedDocument.WebHtmlDocument -> {
            VectorPrintPayload.InlineHtml(
                html = RichStructuredHtmlRenderer.renderWebHtml(
                    doc = doc,
                    darkCanvas = false,
                    sepiaCanvas = false,
                    printMode = true
                ),
                baseCssWidth = 794,
                baseCssHeight = 1123,
                isLandscape = false,
                mediaBytes = doc.media
            )
        }
        is ParsedDocument.EpubDocument -> {
            VectorPrintPayload.InlineHtml(
                html = RichStructuredHtmlRenderer.renderEpubPrintHtml(doc),
                baseCssWidth = 794,
                baseCssHeight = 1123,
                isLandscape = false,
                mediaBytes = doc.media
            )
        }
        is ParsedDocument.ZipArchiveDocument -> {
            val lines = listOf("Tổng số tệp: ${doc.entries.size}") + doc.entries.mapIndexed { idx, e ->
                "${idx + 1}. ${e.entryPath} (${TextNormalizeUtils.formatFileSize(e.sizeBytes)})"
            }
            VectorPrintPayload.InlineHtml(
                html = renderPlainTextPrintHtml(doc.title, lines, isMarkdown = false),
                baseCssWidth = 794,
                baseCssHeight = 1123,
                isLandscape = false
            )
        }
        is ParsedDocument.LegacyOfficeDocument -> {
            VectorPrintPayload.InlineHtml(
                html = renderPlainTextPrintHtml(doc.title, doc.extractedLines, isMarkdown = false),
                baseCssWidth = 794,
                baseCssHeight = 1123,
                isLandscape = false
            )
        }
        is ParsedDocument.PdfHandle -> null
    }

    internal fun renderPlainTextPrintHtml(
        title: String,
        lines: List<String>,
        isMarkdown: Boolean
    ): String {
        val sb = StringBuilder(4096)
        val escapedTitle = escapeHtml(title)
        sb.append(
            """
            <!DOCTYPE html><html lang="vi"><head><meta charset="UTF-8"/>
            <link rel="stylesheet" href="https://offline.docconnect.local/assets/engines/fonts.css"/>
            <link rel="stylesheet" href="https://offline.docconnect.local/user-fonts/custom.css"/>
            <style>
              @page { size: A4 portrait; margin: 16mm 18mm; }
              body {
                margin: 0; padding: 0; background: #FFFFFF; color: #111827;
                font-family: ${if (isMarkdown) "'Be Vietnam Pro', 'Arimo', sans-serif" else "'Cousine', 'Courier New', monospace"};
                font-size: 11pt; line-height: 1.52;
                -webkit-print-color-adjust: exact; print-color-adjust: exact;
              }
              h1.doc-title { font-size: 14pt; font-weight: 700; margin: 0 0 12pt 0; border-bottom: 1px solid #CBD5E1; padding-bottom: 6pt; }
              p { margin: 0 0 5pt 0; white-space: pre-wrap; overflow-wrap: break-word; }
            </style>
            <script>
              window.addEventListener('load', async function() {
                try { if (document.fonts && document.fonts.ready) await Promise.race([document.fonts.ready, new Promise(r => setTimeout(r, 1200))]); } catch (e) {}
                if (window.DocBridge && window.DocBridge.onPrintReady) window.DocBridge.onPrintReady('{}');
              });
            </script>
            </head><body><h1 class="doc-title">$escapedTitle</h1>
            """.trimIndent()
        )
        for (line in lines.take(8000)) {
            sb.append("<p>").append(if (line.isEmpty()) "&nbsp;" else escapeHtml(line)).append("</p>")
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    /**
     * Launches Android's native Save-as-PDF / Print pipeline backed by Chromium Skia Vector output
     * (selectable/searchable fonts, original formatting). Falls back safely to PdfDocument if needed.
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
        val payload = buildVectorPrintPayload(doc, fontPreset)
        if (payload == null) {
            val fallbackPdf = DocumentExporter.exportFallbackPdf(activityContext, doc)
            DocumentExporter.printPdfFile(activityContext, fallbackPdf, doc.title)
            return
        }

        val printed = runCatching {
            withContext(Dispatchers.Main) {
                destroyQuietly(activePrintWebView)
                activePrintWebView = null

                val webView = loadAndAwaitPayload(activityContext, payload)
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

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun loadAndAwaitPayload(
        context: Context,
        payload: VectorPrintPayload
    ): WebView {
        val readyDeferred = CompletableDeferred<Unit>()
        val mainHandler = Handler(Looper.getMainLooper())
        val density = context.resources.displayMetrics.density.coerceIn(1f, 2.5f)
        val initW = (payload.baseCssWidth * density).roundToInt()
        val initH = (payload.baseCssHeight * density).roundToInt()

        val webView = WebView(context).apply {
            setBackgroundColor(Color.WHITE)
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
                if (payload is VectorPrintPayload.AssetEngine && view != null) {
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
            is VectorPrintPayload.AssetEngine -> {
                webView.loadUrl("https://offline.docconnect.local/assets/${payload.assetPath}")
            }
            is VectorPrintPayload.InlineHtml -> {
                webView.loadDataWithBaseURL(
                    "https://offline.docconnect.local/",
                    payload.html,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }

        try {
            withTimeout(RENDER_TIMEOUT_MS) { readyDeferred.await() }
        } catch (err: Throwable) {
            destroyQuietly(webView)
            throw err
        }

        return webView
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

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun sanitizeJobName(name: String): String {
        val stem = name.substringBeforeLast('.').ifBlank { "document" }
        return stem.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48)
    }
}
