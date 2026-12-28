package vn.connectopen.doc.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object DocumentExporter {

    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val MARGIN = 44f
    private const val CONTENT_WIDTH = (A4_WIDTH - MARGIN * 2).toInt()

    /**
     * Pure-Android Canvas fallback PDF writer used only when Chromium Print/WebView is unavailable.
     */
    suspend fun exportFallbackPdf(context: Context, doc: ParsedDocument): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val baseName = sanitizeBaseName(doc.title)
        val outFile = File(outDir, "${baseName}_converted.pdf")

        if (doc is ParsedDocument.PdfHandle) {
            File(doc.renderFilePath).copyTo(outFile, overwrite = true)
            return@withContext outFile
        }

        val pdf = PdfDocument()
        try {
            when (doc) {
                is ParsedDocument.WordDocument -> writeWordToPdf(pdf, doc)
                is ParsedDocument.SpreadsheetDocument -> writeSpreadsheetToPdf(pdf, doc)
                is ParsedDocument.PresentationDocument -> writePresentationToPdf(pdf, doc)
                is ParsedDocument.PlainTextDocument -> writeLinesToPdf(pdf, doc.title, doc.lines)
                is ParsedDocument.StructuredTextDocument -> writeLinesToPdf(pdf, doc.title, doc.plainTextLines)
                is ParsedDocument.WebHtmlDocument -> writeLinesToPdf(pdf, doc.title, doc.plainTextLines)
                is ParsedDocument.EpubDocument -> writeLinesToPdf(
                    pdf,
                    doc.title,
                    doc.chapters.flatMap { listOf("=== ${it.title} ===") + it.plainText.lines() }
                )
                is ParsedDocument.ZipArchiveDocument -> writeLinesToPdf(
                    pdf,
                    doc.title,
                    doc.entries.map { "${it.entryPath} (${TextNormalizeUtils.formatFileSize(it.sizeBytes)})" }
                )
                is ParsedDocument.LegacyOfficeDocument -> writeLinesToPdf(pdf, doc.title, doc.extractedLines)
                is ParsedDocument.PdfHandle -> Unit
            }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        outFile
    }

    suspend fun exportImagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        outputTitle: String = "DocConnect_Images"
    ): File = withContext(Dispatchers.IO) {
        require(imageUris.isNotEmpty()) { "No images selected" }
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, "${sanitizeBaseName(outputTitle)}.pdf")

        val pdf = PdfDocument()
        try {
            var pageNum = 1
            for (uri in imageUris) {
                val bmp = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it)
                } ?: continue
                try {
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
                    val maxW = A4_WIDTH - MARGIN * 2f
                    val maxH = A4_HEIGHT - MARGIN * 2f
                    val scale = minOf(maxW / bmp.width.coerceAtLeast(1), maxH / bmp.height.coerceAtLeast(1))
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val left = (A4_WIDTH - drawW) / 2f
                    val top = (A4_HEIGHT - drawH) / 2f
                    page.canvas.drawBitmap(bmp, null, RectF(left, top, left + drawW, top + drawH), null)
                    pdf.finishPage(page)
                    pageNum += 1
                } finally {
                    bmp.recycle()
                }
            }
            require(pageNum > 1) { "Unable to decode selected images" }
            FileOutputStream(outFile).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        outFile
    }

    suspend fun exportToTxt(context: Context, doc: ParsedDocument): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val baseName = sanitizeBaseName(doc.title)
        val outFile = File(outDir, "${baseName}.txt")
        val text = if (doc is ParsedDocument.PdfHandle) {
            PdfToolkit.extractAllText(context, File(doc.renderFilePath))
        } else {
            extractPlainText(doc)
        }
        outFile.writeText(text, Charsets.UTF_8)
        outFile
    }

    suspend fun exportToCsv(context: Context, doc: ParsedDocument.SpreadsheetDocument, sheetIndex: Int): File =
        withContext(Dispatchers.IO) {
            val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val sheet = doc.sheets.getOrNull(sheetIndex) ?: doc.sheets.firstOrNull()
            val sheetSuffix = sheet?.name?.let { "_${sanitizeBaseName(it)}" }.orEmpty()
            val outFile = File(outDir, "${sanitizeBaseName(doc.title)}$sheetSuffix.csv")

            val sb = StringBuilder()
            sb.append('\uFEFF') // UTF-8 BOM for Vietnamese Excel compatibility
            sheet?.rows?.forEach { row ->
                sb.append(
                    row.joinToString(",") { cell ->
                        if (cell.contains(',') || cell.contains('"') || cell.contains('\n')) {
                            "\"${cell.replace("\"", "\"\"")}\""
                        } else {
                            cell
                        }
                    }
                ).append("\r\n")
            }
            outFile.writeText(sb.toString(), Charsets.UTF_8)
            outFile
        }

    suspend fun exportPdfPageAsPng(
        context: Context,
        pdfPath: String,
        title: String,
        pageIndex: Int
    ): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, "${sanitizeBaseName(title)}_page_${pageIndex + 1}.png")
        val pfd = ParcelFileDescriptor.open(File(pdfPath), ParcelFileDescriptor.MODE_READ_ONLY)
        pfd.use { fd ->
            PdfRenderer(fd).use { renderer ->
                val safeIndex = pageIndex.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                renderer.openPage(safeIndex).use { page ->
                    val targetW = (page.width * 2).coerceIn(1080, 2200)
                    val targetH = ((targetW.toFloat() / page.width.coerceAtLeast(1)) * page.height).toInt()
                    val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    FileOutputStream(outFile).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                    }
                    bitmap.recycle()
                }
            }
        }
        outFile
    }

    fun printPdfFile(context: Context, pdfFile: File, jobTitle: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                }.onSuccess {
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback.onWriteFailed(err.message)
                }
            }
        }
        printManager.print(jobTitle, adapter, PrintAttributes.Builder().build())
    }

    fun extractPlainText(doc: ParsedDocument): String = when (doc) {
        is ParsedDocument.WordDocument -> buildString {
            doc.blocks.forEach { block ->
                when (block) {
                    is WordBlock.Paragraph -> appendLine("${block.listBullet}${block.plainText}")
                    is WordBlock.Table -> {
                        block.rows.forEach { row -> appendLine(row.joinToString(" | ")) }
                        appendLine()
                    }
                    is WordBlock.Image -> Unit
                }
            }
        }
        is ParsedDocument.SpreadsheetDocument -> buildString {
            doc.sheets.forEach { sheet ->
                appendLine("=== ${sheet.name} ===")
                sheet.rows.forEach { row -> appendLine(row.joinToString("\t")) }
                appendLine()
            }
        }
        is ParsedDocument.PresentationDocument -> buildString {
            doc.slides.forEach { slide ->
                appendLine("--- Slide ${slide.number}: ${slide.title} ---")
                slide.body.forEach { p -> appendLine("• ${p.text}") }
                if (slide.speakerNotes.isNotBlank()) {
                    appendLine("[Notes] ${slide.speakerNotes}")
                }
                appendLine()
            }
        }
        is ParsedDocument.PlainTextDocument -> doc.lines.joinToString("\n")
        is ParsedDocument.StructuredTextDocument -> doc.plainTextLines.joinToString("\n")
        is ParsedDocument.WebHtmlDocument -> doc.plainTextLines.joinToString("\n")
        is ParsedDocument.EpubDocument -> doc.chapters.joinToString("\n\n") { "=== ${it.title} ===\n${it.plainText}" }
        is ParsedDocument.ZipArchiveDocument -> doc.entries.joinToString("\n") {
            "${it.entryPath} (${TextNormalizeUtils.formatFileSize(it.sizeBytes)})"
        }
        is ParsedDocument.LegacyOfficeDocument -> doc.extractedLines.joinToString("\n")
        is ParsedDocument.PdfHandle -> doc.title
    }

    fun buildShareIntent(context: Context, file: File, mimeType: String, chooserTitle: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun writeWordToPdf(pdf: PdfDocument, doc: ParsedDocument.WordDocument) {
        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
        var y = MARGIN
        val maxY = A4_HEIGHT - MARGIN

        fun newPage() {
            pdf.finishPage(page)
            pageNumber += 1
            page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create())
            y = MARGIN
        }

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 11f
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A111F")
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
            style = Paint.Style.STROKE
        }

        for (block in doc.blocks) {
            when (block) {
                is WordBlock.Paragraph -> {
                    val paint = if (block.headingLevel > 0) {
                        headingPaint.apply {
                            textSize = when (block.headingLevel) {
                                1 -> 17f
                                2 -> 14.5f
                                else -> 12.5f
                            }
                        }
                    } else {
                        bodyPaint
                    }
                    val text = "${block.listBullet}${block.plainText}"
                    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, CONTENT_WIDTH)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.15f)
                        .build()
                    if (y + layout.height > maxY && y > MARGIN) newPage()
                    page.canvas.save()
                    page.canvas.translate(MARGIN, y)
                    layout.draw(page.canvas)
                    page.canvas.restore()
                    y += layout.height + if (block.headingLevel > 0) 10f else 6f
                }
                is WordBlock.Table -> {
                    val colCount = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                    val colWidth = CONTENT_WIDTH / colCount
                    for (row in block.rows) {
                        val rowLayouts = row.map { cell ->
                            StaticLayout.Builder.obtain(
                                cell,
                                0,
                                cell.length,
                                bodyPaint,
                                (colWidth - 8).coerceAtLeast(24)
                            ).build()
                        }
                        val rowH = (rowLayouts.maxOfOrNull { it.height } ?: 16) + 10f
                        if (y + rowH > maxY && y > MARGIN) newPage()
                        rowLayouts.forEachIndexed { cIdx, cellLayout ->
                            val left = MARGIN + cIdx * colWidth
                            page.canvas.drawRect(left, y, left + colWidth, y + rowH, borderPaint)
                            page.canvas.save()
                            page.canvas.translate(left + 4f, y + 5f)
                            cellLayout.draw(page.canvas)
                            page.canvas.restore()
                        }
                        y += rowH
                    }
                    y += 8f
                }
                is WordBlock.Image -> {
                    val bytes = doc.media[block.mediaKey] ?: continue
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                    val scale = (CONTENT_WIDTH.toFloat() / bmp.width.coerceAtLeast(1)).coerceAtMost(1f)
                    val drawW = (bmp.width * scale).toInt()
                    val drawH = (bmp.height * scale).toInt().coerceAtMost(360)
                    if (y + drawH > maxY && y > MARGIN) newPage()
                    val scaled = Bitmap.createScaledBitmap(bmp, drawW, drawH, true)
                    page.canvas.drawBitmap(scaled, MARGIN, y, null)
                    if (scaled != bmp) scaled.recycle()
                    bmp.recycle()
                    y += drawH + 10f
                }
            }
        }
        pdf.finishPage(page)
    }

    private fun writeSpreadsheetToPdf(pdf: PdfDocument, doc: ParsedDocument.SpreadsheetDocument) {
        val landW = A4_HEIGHT
        val landH = A4_WIDTH
        val usableW = (landW - MARGIN * 2).toInt()
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 9f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A111F")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }

        var pageNum = 1
        doc.sheets.forEach { sheet ->
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(landW, landH, pageNum).create())
            page.canvas.drawText("${doc.title} — ${sheet.name}", MARGIN, MARGIN + 12f, titlePaint)
            var y = MARGIN + 28f
            val colCount = sheet.maxColumns.coerceIn(1, 10)
            val colW = usableW / colCount

            for (row in sheet.rows.take(800)) {
                val visibleCells = row.take(colCount)
                val rowLayouts = visibleCells.map { cell ->
                    StaticLayout.Builder.obtain(cell, 0, cell.length, cellPaint, (colW - 6).coerceAtLeast(20)).build()
                }
                val rowH = ((rowLayouts.maxOfOrNull { it.height } ?: 12) + 8f).coerceAtMost(90f)
                if (y + rowH > landH - MARGIN) {
                    pdf.finishPage(page)
                    pageNum += 1
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(landW, landH, pageNum).create())
                    y = MARGIN
                }
                visibleCells.indices.forEach { cIdx ->
                    val left = MARGIN + cIdx * colW
                    page.canvas.drawRect(left, y, left + colW, y + rowH, borderPaint)
                    page.canvas.save()
                    page.canvas.translate(left + 3f, y + 4f)
                    rowLayouts[cIdx].draw(page.canvas)
                    page.canvas.restore()
                }
                y += rowH
            }
            pdf.finishPage(page)
            pageNum += 1
        }
    }

    private fun writePresentationToPdf(pdf: PdfDocument, doc: ParsedDocument.PresentationDocument) {
        val landW = A4_HEIGHT
        val landH = A4_WIDTH
        val usableW = (landW - MARGIN * 2).toInt()
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A111F")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            textSize = 12f
        }
        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            textSize = 10f
        }

        doc.slides.forEachIndexed { idx, slide ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(landW, landH, idx + 1).create())
            var y = MARGIN
            val title = slide.title.ifBlank { "Slide ${slide.number}" }
            val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, usableW).build()
            page.canvas.save()
            page.canvas.translate(MARGIN, y)
            titleLayout.draw(page.canvas)
            page.canvas.restore()
            y += titleLayout.height + 16f

            for (p in slide.body) {
                val bulletText = "${"  ".repeat(p.level)}• ${p.text}"
                val pLayout = StaticLayout.Builder.obtain(bulletText, 0, bulletText.length, bodyPaint, usableW).build()
                if (y + pLayout.height > landH - MARGIN - 20f) break
                page.canvas.save()
                page.canvas.translate(MARGIN, y)
                pLayout.draw(page.canvas)
                page.canvas.restore()
                y += pLayout.height + 8f
            }

            page.canvas.drawText("${slide.number} / ${doc.slides.size}", landW - MARGIN - 48f, landH - 24f, numPaint)
            pdf.finishPage(page)
        }
    }

    private fun writeLinesToPdf(pdf: PdfDocument, title: String, lines: List<String>) {
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
        var y = MARGIN
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            textSize = 10.5f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A111F")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        page.canvas.drawText(title.take(64), MARGIN, y + 12f, titlePaint)
        y += 28f

        for (line in lines) {
            val safe = line.ifEmpty { " " }
            val layout = StaticLayout.Builder.obtain(safe, 0, safe.length, paint, CONTENT_WIDTH).build()
            if (y + layout.height > A4_HEIGHT - MARGIN) {
                pdf.finishPage(page)
                pageNum += 1
                page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
                y = MARGIN
            }
            page.canvas.save()
            page.canvas.translate(MARGIN, y)
            layout.draw(page.canvas)
            page.canvas.restore()
            y += layout.height + 3f
        }
        pdf.finishPage(page)
    }

    private fun sanitizeBaseName(name: String): String {
        val stem = name.substringBeforeLast('.').ifBlank { "document" }
        return stem.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48)
    }
}
