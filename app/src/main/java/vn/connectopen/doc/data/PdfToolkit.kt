package vn.connectopen.doc.data

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

class PdfPasswordRequiredException(val fileName: String) : Exception("Password required for $fileName")
class PdfInvalidPasswordException(val fileName: String) : Exception("Invalid password for $fileName")

/**
 * Pure JVM/Android open-source PDF toolkit powered by PDFBox-Android (Apache 2.0, zero native .so).
 * Handles encrypted PDF decryption, full-text extraction/search, merging, and page splitting.
 */
object PdfToolkit {

    private val initialized = AtomicBoolean(false)

    fun ensureInit(context: Context) {
        if (initialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context.applicationContext)
        }
    }

    /**
     * Checks whether [pdfFile] is encrypted, and if [password] is given, writes an unencrypted
     * temporary copy into [outDir] so Android PdfRenderer can render it smoothly offline.
     */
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
                if (!doc.isEncrypted) {
                    return@withContext pdfFile to false
                }
                outDir.mkdirs()
                val decryptedFile = File(outDir, "unlocked_${pdfFile.name}")
                doc.isAllSecurityToBeRemoved = true
                doc.save(decryptedFile)
                decryptedFile to true
            }
        } catch (_: InvalidPasswordException) {
            if (password == null) {
                throw PdfPasswordRequiredException(displayName)
            } else {
                throw PdfInvalidPasswordException(displayName)
            }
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
            val total = doc.numberOfPages
            for (page1 in 1..total) {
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
}
