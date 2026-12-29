package vn.connectopen.doc.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class PdfPasswordRequiredException(val fileName: String) : Exception("Password required for $fileName")
class PdfInvalidPasswordException(val fileName: String) : Exception("Invalid password for $fileName")

/**
 * Pure JVM/Android open-source PDF & Office toolkit powered by Apache PDFBox-Android (Apache 2.0)
 * + Android PdfRenderer & Canvas. 100% offline, zero native .so overhead.
 */
object PdfToolkit {

    private val initialized = AtomicBoolean(false)

    fun ensureInit(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    suspend fun prepareRenderablePdf(
        context: Context,
        pdfFile: File,
        displayName: String,
        password: String?,
        outDir: File
    ): Pair<File, Boolean> = withContext(Dispatchers.IO) {
        ensureInit(context)
        try {
            PDDocument.load(pdfFile, password.orEmpty()).use { doc ->
                if (!doc.isEncrypted) return@withContext pdfFile to false
                outDir.mkdirs()
                val decryptedFile = File(outDir, "unlocked_${pdfFile.name}")
                doc.isAllSecurityToBeRemoved = true
                doc.save(decryptedFile)
                decryptedFile to true
            }
        } catch (_: InvalidPasswordException) {
            if (password == null) throw PdfPasswordRequiredException(displayName)
            else throw PdfInvalidPasswordException(displayName)
        }
    }

    suspend fun getPageCount(context: Context, pdfFile: File): Int = withContext(Dispatchers.IO) {
        ensureInit(context)
        PDDocument.load(pdfFile).use { it.numberOfPages }
    }

    suspend fun extractAllText(context: Context, pdfFile: File): String = withContext(Dispatchers.IO) {
        ensureInit(context)
        PDDocument.load(pdfFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            stripper.getText(doc)
        }
    }

    suspend fun extractPagesText(context: Context, pdfFile: File): List<String> = withContext(Dispatchers.IO) {
        ensureInit(context)
        val pages = ArrayList<String>()
        PDDocument.load(pdfFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (page1 in 1..doc.numberOfPages) {
                stripper.startPage = page1
                stripper.endPage = page1
                pages.add(stripper.getText(doc))
            }
        }
        pages
    }

    suspend fun searchTextInPdf(
        context: Context,
        pdfFile: File,
        query: String
    ): List<PdfSearchHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isEmpty()) return@withContext emptyList()
        ensureInit(context)

        val hits = ArrayList<PdfSearchHit>()
        PDDocument.load(pdfFile).use { doc ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            for (page1 in 1..doc.numberOfPages) {
                stripper.startPage = page1
                stripper.endPage = page1
                val text = stripper.getText(doc)
                val idx = text.indexOf(needle, ignoreCase = true)
                if (idx >= 0) {
                    val start = (idx - 28).coerceAtLeast(0)
                    val end = (idx + needle.length + 52).coerceAtMost(text.length)
                    val snippet = text.substring(start, end)
                        .replace('\n', ' ')
                        .replace(Regex("\\s+"), " ")
                        .trim()
                    hits.add(PdfSearchHit(pageIndex = page1 - 1, snippet = snippet))
                }
            }
        }
        hits
    }

    suspend fun mergePdfs(
        context: Context,
        sourceFiles: List<File>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(sourceFiles.size >= 2) { "At least 2 PDF files are required" }
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        val merger = PDFMergerUtility().apply {
            destinationFileName = outputFile.absolutePath
            sourceFiles.forEach { addSource(it) }
        }
        merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
        outputFile
    }

    suspend fun splitPdfPages(
        context: Context,
        sourceFile: File,
        oneBasedPages: List<Int>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(oneBasedPages.isNotEmpty()) { "Page list cannot be empty" }
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        PDDocument.load(sourceFile).use { srcDoc ->
            PDDocument().use { dstDoc ->
                for (pageNum in oneBasedPages) {
                    val idx = pageNum - 1
                    if (idx in 0 until srcDoc.numberOfPages) {
                        dstDoc.importPage(srcDoc.getPage(idx))
                    }
                }
                dstDoc.save(outputFile)
            }
        }
        outputFile
    }

    suspend fun rotatePdfPages(
        context: Context,
        sourceFile: File,
        degrees: Int,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        ensureInit(context)
        outputFile.parentFile?.mkdirs()
        PDDocument.load(sourceFile).use { doc ->
            for (i in 0 until doc.numberOfPages) {
                val page = doc.getPage(i)
                page.rotation = ((page.rotation + degrees) % 360 + 360) % 360
            }
            doc.save(outputFile)
        }
        outputFile
    }

    /**
     * Stamps diagonal Vietnamese-safe watermark using Android Canvas transparent PNG overlay
     * so all Vietnamese diacritics render cleanly without bundling megabytes of TTF fonts.
     */
    suspend fun addWatermarkToPdf(
        context: Context,
        sourceFile: File,
        watermarkText: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        val label = watermarkText.trim().ifEmpty { "DOC CONNECT" }
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        val stampBmp = renderWatermarkBitmap(label)
        try {
            PDDocument.load(sourceFile).use { doc ->
                val pdImg = LosslessFactory.createFromImage(doc, stampBmp)
                for (i in 0 until doc.numberOfPages) {
                    val page = doc.getPage(i)
                    val box = page.mediaBox ?: PDRectangle.A4
                    val drawW = box.width * 0.78f
                    val drawH = drawW * (stampBmp.height.toFloat() / stampBmp.width.toFloat())
                    val x = (box.width - drawW) / 2f
                    val y = (box.height - drawH) / 2f
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.drawImage(pdImg, x, y, drawW, drawH)
                    }
                }
                doc.save(outputFile)
            }
        } finally {
            stampBmp.recycle()
        }
        outputFile
    }

    suspend fun addPageNumbersToPdf(
        context: Context,
        sourceFile: File,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        PDDocument.load(sourceFile).use { doc ->
            val total = doc.numberOfPages
            for (i in 0 until total) {
                val page = doc.getPage(i)
                val box = page.mediaBox ?: PDRectangle.A4
                val bmp = renderFooterNumberBitmap("${i + 1} / $total")
                try {
                    val pdImg = LosslessFactory.createFromImage(doc, bmp)
                    val drawW = 76f
                    val drawH = 22f
                    val x = (box.width - drawW) / 2f
                    val y = 14f
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.drawImage(pdImg, x, y, drawW, drawH)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun protectPdfWithPassword(
        context: Context,
        sourceFile: File,
        password: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        require(password.isNotEmpty()) { "Password cannot be empty" }
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        PDDocument.load(sourceFile).use { doc ->
            val policy = StandardProtectionPolicy(password, password, AccessPermission()).apply {
                encryptionKeyLength = 128
            }
            doc.protect(policy)
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun unlockPdfPermanent(
        context: Context,
        sourceFile: File,
        password: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        PDDocument.load(sourceFile, password).use { doc ->
            doc.isAllSecurityToBeRemoved = true
            doc.save(outputFile)
        }
        outputFile
    }

    /**
     * Re-encodes heavy scanned PDFs into compact JPEG-backed PDF pages (max 1240px wide, q=72)
     * for easy sharing over Zalo / Gmail completely offline.
     */
    suspend fun compressPdf(
        context: Context,
        sourceFile: File,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        ensureInit(context)
        outputFile.parentFile?.mkdirs()

        ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { renderer ->
                PDDocument().use { outDoc ->
                    for (i in 0 until renderer.pageCount) {
                        renderer.openPage(i).use { page ->
                            val targetW = minOf(1240, maxOf(760, page.width * 2))
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW).toInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            try {
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val jpgBytes = ByteArrayOutputStream().use { bos ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 72, bos)
                                    bos.toByteArray()
                                }
                                val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                                outDoc.addPage(pdPage)
                                val pdImg = JPEGFactory.createFromByteArray(outDoc, jpgBytes)
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImg, 0f, 0f, pdPage.mediaBox.width, pdPage.mediaBox.height)
                                }
                            } finally {
                                bmp.recycle()
                            }
                        }
                    }
                    outDoc.save(outputFile)
                }
            }
        }
        outputFile
    }

    /**
     * Extracts all embedded images from word/media, ppt/media, or xl/media inside an Office file
     * into a shareable ZIP archive (returns image count + output file).
     */
    suspend fun extractOfficeMediaZip(
        inputStream: InputStream,
        outputZipFile: File
    ): Pair<Int, File> = withContext(Dispatchers.IO) {
        val entries = XmlHelper.unzipEntries(inputStream)
        val media = entries.filter { (k, _) ->
            (k.startsWith("word/media/") || k.startsWith("ppt/media/") || k.startsWith("xl/media/")) &&
                !k.endsWith("/")
        }
        outputZipFile.parentFile?.mkdirs()
        var count = 0
        ZipOutputStream(FileOutputStream(outputZipFile)).use { zos ->
            media.forEach { (path, bytes) ->
                val name = path.substringAfterLast('/')
                if (name.isNotBlank() && bytes.isNotEmpty()) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(bytes)
                    zos.closeEntry()
                    count++
                }
            }
        }
        count to outputZipFile
    }

    private fun renderWatermarkBitmap(text: String): Bitmap {
        val bmp = Bitmap.createBitmap(900, 620, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(58, 225, 29, 72)
            textSize = when {
                text.length > 22 -> 42f
                text.length > 14 -> 58f
                else -> 76f
            }
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        canvas.rotate(-34f, 450f, 310f)
        canvas.drawText(text, 450f, 330f, paint)
        canvas.restore()
        return bmp
    }

    private fun renderFooterNumberBitmap(text: String): Bitmap {
        val bmp = Bitmap.createBitmap(240, 70, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 30, 41, 59)
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(text, 120f, 46f, paint)
        return bmp
    }
}
