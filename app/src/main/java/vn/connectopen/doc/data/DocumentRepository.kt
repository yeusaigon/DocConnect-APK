package vn.connectopen.doc.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID

class DocumentRepository(private val context: Context) {

    val prefsStore = AppPreferencesStore(context)
    private val cacheDir = File(context.filesDir, "doc_cache").apply { mkdirs() }
    private val unlockedDir = File(context.cacheDir, "unlocked_pdfs").apply { mkdirs() }

    private val pdfMutex = Mutex()
    private var openPdfPath: String? = null
    private var openPfd: ParcelFileDescriptor? = null
    private var openRenderer: PdfRenderer? = null

    private val bitmapCache = object : LruCache<String, Bitmap>(36 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun importAndOpenUri(
        uri: Uri,
        password: String? = null
    ): Pair<RecentDocEntry, ParsedDocument> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        val (displayName, reportedSize) = queryDisplayNameAndSize(uri)
        val mimeType = context.contentResolver.getType(uri)
        var detectedFormat = TextNormalizeUtils.detectFormat(displayName, mimeType)

        val id = UUID.nameUUIDFromBytes(uri.toString().toByteArray()).toString()
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._\\-\\p{L} ]"), "_").take(64)
        val cacheFileName = "${id}_$safeName"
        val cachedFile = File(cacheDir, cacheFileName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(cachedFile).use { out -> input.copyTo(out) }
        } ?: throw IllegalStateException("Cannot read selected file")

        val actualSize = cachedFile.length().takeIf { it > 0L } ?: reportedSize
        detectedFormat = refineFormatByMagicBytes(cachedFile, detectedFormat)

        val (parsed, wasEncrypted) = parseLocalFile(cachedFile, displayName, detectedFormat, actualSize, password)
        val totalUnits = when (parsed) {
            is ParsedDocument.PdfHandle -> parsed.pageCount
            is ParsedDocument.PresentationDocument -> parsed.slides.size
            is ParsedDocument.SpreadsheetDocument -> parsed.sheets.size
            is ParsedDocument.EpubDocument -> parsed.chapters.size
            is ParsedDocument.ZipArchiveDocument -> parsed.entries.size
            else -> 0
        }

        val entry = RecentDocEntry(
            id = id,
            uriString = uri.toString(),
            cachedFileName = cacheFileName,
            displayName = displayName,
            format = parsed.format,
            sizeBytes = actualSize,
            lastOpenedMillis = System.currentTimeMillis(),
            lastPageOrSlide = 0,
            totalPagesOrSlides = totalUnits,
            isPinned = false,
            isPasswordProtected = wasEncrypted
        )
        entry to parsed
    }

    suspend fun openEntry(
        entry: RecentDocEntry,
        password: String? = null
    ): Pair<RecentDocEntry, ParsedDocument> = withContext(Dispatchers.IO) {
        val safeName = entry.displayName.replace(Regex("[^A-Za-z0-9._\\-\\p{L} ]"), "_").take(64)
        val fileName = entry.cachedFileName.ifBlank { "${entry.id}_$safeName" }
        val file = File(cacheDir, fileName)

        if (!file.exists() && entry.uriString.isNotBlank()) {
            val uri = Uri.parse(entry.uriString)
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val localSource = File(uri.path!!)
                if (localSource.exists() && localSource.canRead()) {
                    FileInputStream(localSource).use { input ->
                        FileOutputStream(file).use { out -> input.copyTo(out) }
                    }
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(file).use { out -> input.copyTo(out) }
                }
            }
        }
        if (!file.exists()) {
            throw IllegalStateException("Document file is unavailable")
        }

        val actualSize = file.length()
        val format = refineFormatByMagicBytes(file, entry.format)
        val (parsed, wasEncrypted) = parseLocalFile(file, entry.displayName, format, actualSize, password)
        val totalUnits = when (parsed) {
            is ParsedDocument.PdfHandle -> parsed.pageCount
            is ParsedDocument.PresentationDocument -> parsed.slides.size
            is ParsedDocument.SpreadsheetDocument -> parsed.sheets.size
            is ParsedDocument.EpubDocument -> parsed.chapters.size
            is ParsedDocument.ZipArchiveDocument -> parsed.entries.size
            else -> entry.totalPagesOrSlides
        }
        val updated = entry.copy(
            cachedFileName = fileName,
            format = parsed.format,
            sizeBytes = actualSize,
            lastOpenedMillis = System.currentTimeMillis(),
            totalPagesOrSlides = totalUnits,
            isPasswordProtected = wasEncrypted || entry.isPasswordProtected
        )
        updated to parsed
    }

    suspend fun openZipNestedEntry(
        zipFilePath: String,
        entryPath: String,
        displayName: String,
        password: String? = null
    ): Pair<RecentDocEntry, ParsedDocument> = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "zip_preview")
        val extracted = ExtraFormatParsers.extractZipEntryToTempFile(File(zipFilePath), entryPath, outDir)
            ?: throw IllegalStateException("Cannot extract nested ZIP entry")
        val actualSize = extracted.length()
        val initialFmt = TextNormalizeUtils.detectFormat(displayName, null)
        val refinedFmt = refineFormatByMagicBytes(extracted, initialFmt)
        val (parsed, wasEncrypted) = parseLocalFile(extracted, displayName, refinedFmt, actualSize, password)
        val totalUnits = when (parsed) {
            is ParsedDocument.PdfHandle -> parsed.pageCount
            is ParsedDocument.PresentationDocument -> parsed.slides.size
            is ParsedDocument.SpreadsheetDocument -> parsed.sheets.size
            is ParsedDocument.EpubDocument -> parsed.chapters.size
            is ParsedDocument.ZipArchiveDocument -> parsed.entries.size
            else -> 0
        }
        val nestedEntry = RecentDocEntry(
            id = UUID.nameUUIDFromBytes("$zipFilePath#$entryPath".toByteArray()).toString(),
            uriString = Uri.fromFile(extracted).toString(),
            cachedFileName = "zip_preview/${extracted.name}",
            displayName = displayName,
            sourceLabel = "ZIP",
            format = parsed.format,
            sizeBytes = actualSize,
            lastOpenedMillis = System.currentTimeMillis(),
            totalPagesOrSlides = totalUnits,
            isPasswordProtected = wasEncrypted
        )
        nestedEntry to parsed
    }

    suspend fun copyUrisToTempFiles(uris: List<Uri>, prefix: String): List<File> =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "tool_inputs").apply { mkdirs() }
            uris.mapIndexedNotNull { idx, uri ->
                val target = File(dir, "${prefix}_${idx}_${System.currentTimeMillis()}.pdf")
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(target).use { out -> input.copyTo(out) }
                    }
                    target.takeIf { it.exists() && it.length() > 0L }
                }.getOrNull()
            }
        }

    fun getCachedFileForEntry(entry: RecentDocEntry): File? {
        if (entry.cachedFileName.isBlank()) return null
        return File(cacheDir, entry.cachedFileName).takeIf { it.exists() }
    }

    fun deleteCachedFile(entry: RecentDocEntry) {
        if (entry.cachedFileName.isNotBlank()) {
            val f = File(cacheDir, entry.cachedFileName)
            if (f.absolutePath == openPdfPath) {
                closePdfRendererBlocking()
            }
            f.delete()
        }
    }

    fun cacheStats(): Pair<Int, Long> {
        val files = cacheDir.listFiles()?.filter { it.isFile }.orEmpty()
        return files.size to files.sumOf { it.length() }
    }

    fun clearUnpinnedCache(pinnedFileNames: Set<String>) {
        cacheDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in pinnedFileNames && file.absolutePath != openPdfPath) {
                file.delete()
            }
        }
        File(context.cacheDir, "exports").deleteRecursively()
        unlockedDir.deleteRecursively()
        File(context.cacheDir, "tool_inputs").deleteRecursively()
    }

    suspend fun renderPdfPage(pdfPath: String, pageIndex: Int, targetWidthPx: Int): Bitmap? =
        withContext(Dispatchers.IO) {
            val safeWidth = targetWidthPx.coerceIn(480, 3000)
            val cacheKey = "$pdfPath#$pageIndex#$safeWidth"
            bitmapCache.get(cacheKey)?.let { return@withContext it }

            pdfMutex.withLock {
                bitmapCache.get(cacheKey)?.let { return@withLock it }
                val renderer = ensurePdfRendererLocked(pdfPath) ?: return@withLock null
                if (pageIndex !in 0 until renderer.pageCount) return@withLock null

                renderer.openPage(pageIndex).use { page ->
                    val ratio = safeWidth.toFloat() / page.width.coerceAtLeast(1)
                    val targetHeight = (page.height * ratio).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmapCache.put(cacheKey, bitmap)
                    bitmap
                }
            }
        }

    suspend fun closePdfRenderer() {
        pdfMutex.withLock {
            closePdfRendererBlocking()
        }
        unlockedDir.listFiles()?.forEach { it.delete() }
    }

    private fun ensurePdfRendererLocked(pdfPath: String): PdfRenderer? {
        if (openPdfPath == pdfPath && openRenderer != null) return openRenderer
        closePdfRendererBlocking()
        val file = File(pdfPath)
        if (!file.exists()) return null
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        openPdfPath = pdfPath
        openPfd = pfd
        openRenderer = renderer
        return renderer
    }

    private fun closePdfRendererBlocking() {
        runCatching { openRenderer?.close() }
        runCatching { openPfd?.close() }
        openRenderer = null
        openPfd = null
        openPdfPath = null
    }

    private suspend fun parseLocalFile(
        file: File,
        displayName: String,
        format: DocFormat,
        sizeBytes: Long,
        password: String?
    ): Pair<ParsedDocument, Boolean> = when (format) {
        DocFormat.PDF -> {
            val (renderFile, wasEncrypted) = PdfToolkit.prepareRenderablePdf(
                context = context,
                pdfFile = file,
                displayName = displayName,
                password = password,
                outDir = unlockedDir
            )
            val pfd = ParcelFileDescriptor.open(renderFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val (count, ratios) = pfd.use { fd ->
                PdfRenderer(fd).use { r ->
                    val n = r.pageCount
                    val aspectList = ArrayList<Float>(minOf(n, 250))
                    val inspectLimit = minOf(n, 250)
                    for (i in 0 until inspectLimit) {
                        val ratio = runCatching {
                            r.openPage(i).use { p ->
                                (p.width.toFloat() / p.height.coerceAtLeast(1).toFloat()).coerceIn(0.35f, 2.8f)
                            }
                        }.getOrDefault(0.707f)
                        aspectList.add(ratio)
                    }
                    n to aspectList
                }
            }
            ParsedDocument.PdfHandle(
                title = displayName,
                sizeBytes = sizeBytes,
                cacheFilePath = file.absolutePath,
                renderFilePath = renderFile.absolutePath,
                pageCount = count,
                wasEncrypted = wasEncrypted,
                pageAspectRatios = ratios
            ) to wasEncrypted
        }
        DocFormat.DOCX -> {
            val parsed = runCatching {
                FileInputStream(file).use { DocxParser.parse(it, displayName, sizeBytes, file.absolutePath) }
            }.getOrElse {
                safeFallbackWordDocument(file, displayName, sizeBytes, DocFormat.DOCX)
            }
            parsed to false
        }
        DocFormat.ODT -> {
            val parsed = runCatching {
                FileInputStream(file).use { OdtRtfParser.parseOdt(it, displayName, sizeBytes, file.absolutePath) }
            }.getOrElse {
                safeFallbackWordDocument(file, displayName, sizeBytes, DocFormat.ODT)
            }
            parsed to false
        }
        DocFormat.RTF -> {
            val parsed = runCatching {
                FileInputStream(file).use { OdtRtfParser.parseRtf(it, displayName, sizeBytes, file.absolutePath) }
            }.getOrElse {
                safeFallbackWordDocument(file, displayName, sizeBytes, DocFormat.RTF)
            }
            parsed to false
        }
        DocFormat.XLSX -> {
            val parsed = runCatching {
                FileInputStream(file).use { SpreadsheetParser.parseXlsx(it, displayName, sizeBytes, file.absolutePath) }
            }.getOrElse {
                // Safe Fallback: let SheetJS engine open non-standard/corrupted XLSX directly from disk stream
                ParsedDocument.SpreadsheetDocument(
                    title = displayName,
                    format = DocFormat.XLSX,
                    sizeBytes = sizeBytes,
                    sheets = listOf(SpreadsheetSheet(name = "Sheet 1", rows = emptyList(), maxColumns = 0)),
                    sourceFilePath = file.absolutePath,
                    useSheetJsEngine = true
                )
            }
            parsed to false
        }
        DocFormat.XLS, DocFormat.ODS -> {
            // Stream directly into bundled SheetJS CE (Apache 2.0) offline engine for true .xls (97-2003) & .ods grids
            ParsedDocument.SpreadsheetDocument(
                title = displayName,
                format = format,
                sizeBytes = sizeBytes,
                sheets = listOf(SpreadsheetSheet(name = "Sheet 1", rows = emptyList(), maxColumns = 0)),
                sourceFilePath = file.absolutePath,
                useSheetJsEngine = true
            ) to false
        }
        DocFormat.CSV -> FileInputStream(file).use { SpreadsheetParser.parseCsv(it, displayName, sizeBytes) } to false
        DocFormat.PPTX -> {
            val isOdp = displayName.endsWith(".odp", ignoreCase = true)
            val parsed = runCatching {
                FileInputStream(file).use {
                    if (isOdp) ExtraFormatParsers.parseOdp(it, displayName, sizeBytes)
                    else PptxParser.parse(it, displayName, sizeBytes, file.absolutePath)
                }
            }.getOrElse {
                val legacy = runCatching {
                    FileInputStream(file).use { LegacyOfficeExtractor.parse(it, displayName, sizeBytes) }
                }.getOrNull()
                ParsedDocument.PresentationDocument(
                    title = displayName,
                    sizeBytes = sizeBytes,
                    slides = listOf(
                        PresentationSlide(
                            number = 1,
                            title = displayName,
                            body = legacy?.extractedLines.orEmpty().take(12).map { PresentationParagraph(it) },
                            tables = emptyList(),
                            imageKeys = emptyList(),
                            speakerNotes = ""
                        )
                    ),
                    media = emptyMap(),
                    sourceFilePath = file.absolutePath
                )
            }
            parsed to false
        }
        DocFormat.MARKDOWN, DocFormat.TEXT -> FileInputStream(file).use {
            PlainTextParser.parse(it, displayName, format, sizeBytes)
        } to false
        DocFormat.XML -> FileInputStream(file).use {
            ExtraFormatParsers.parseXml(it, displayName, sizeBytes)
        } to false
        DocFormat.JSON -> FileInputStream(file).use {
            val lower = displayName.lowercase()
            if (lower.endsWith(".ndjson") || lower.endsWith(".jsonl")) {
                ExtraFormatParsers.parseNdjson(it, displayName, sizeBytes)
            } else {
                ExtraFormatParsers.parseJson(it, displayName, sizeBytes)
            }
        } to false
        DocFormat.HTML -> FileInputStream(file).use {
            val ext = displayName.substringAfterLast('.', "html")
            ExtraFormatParsers.parseHtmlOrMhtml(it, displayName, ext, sizeBytes)
        } to false
        DocFormat.EPUB -> FileInputStream(file).use {
            val lower = displayName.lowercase()
            when {
                lower.endsWith(".fb2") -> ExtraFormatParsers.parseFb2(it, displayName, sizeBytes)
                lower.endsWith(".cbz") -> ExtraFormatParsers.parseCbz(it, displayName, sizeBytes)
                else -> ExtraFormatParsers.parseEpub(it, displayName, sizeBytes)
            }
        } to false
        DocFormat.EMAIL -> FileInputStream(file).use {
            if (displayName.endsWith(".msg", ignoreCase = true)) {
                ExtraFormatParsers.parseMsg(it, displayName, sizeBytes)
            } else {
                ExtraFormatParsers.parseEml(it, displayName, sizeBytes)
            }
        } to false
        DocFormat.SVG -> FileInputStream(file).use {
            val ext = displayName.substringAfterLast('.', "svg")
            ExtraFormatParsers.parseSvg(it, displayName, ext, sizeBytes)
        } to false
        DocFormat.XPS -> FileInputStream(file).use {
            ExtraFormatParsers.parseXps(it, displayName, sizeBytes)
        } to false
        DocFormat.SQLITE -> runCatching {
            SqliteDatabaseReader.parse(file, displayName, sizeBytes)
        }.getOrElse {
            FileInputStream(file).use { LegacyOfficeExtractor.parse(it, displayName, sizeBytes) }
        } to false
        DocFormat.ARCHIVE -> FileInputStream(file).use {
            ExtraFormatParsers.parseZipArchive(it, file.absolutePath, displayName, sizeBytes)
        } to false
        DocFormat.CODE -> FileInputStream(file).use {
            val ext = displayName.substringAfterLast('.', "code")
            ExtraFormatParsers.parseCodeOrUtility(it, displayName, format, ext, sizeBytes)
        } to false
        DocFormat.LEGACY_OFFICE -> FileInputStream(file).use {
            LegacyOfficeExtractor.parse(it, displayName, sizeBytes)
        } to false
        DocFormat.UNKNOWN -> {
            val ext = displayName.substringAfterLast('.', "")
            val sample = ByteArray(4096)
            val readLen = runCatching { FileInputStream(file).use { it.read(sample) } }.getOrDefault(0)
            val headBytes = if (readLen > 0) sample.copyOf(readLen) else ByteArray(0)
            val magic = ExtraFormatParsers.detectTextFormatFromMagic(headBytes)
            when {
                magic == DocFormat.XML -> FileInputStream(file).use { ExtraFormatParsers.parseXml(it, displayName, sizeBytes) }
                magic == DocFormat.JSON -> FileInputStream(file).use { ExtraFormatParsers.parseJson(it, displayName, sizeBytes) }
                magic == DocFormat.HTML -> FileInputStream(file).use { ExtraFormatParsers.parseHtmlOrMhtml(it, displayName, ext, sizeBytes) }
                magic == DocFormat.EMAIL -> FileInputStream(file).use { ExtraFormatParsers.parseEml(it, displayName, sizeBytes) }
                ExtraFormatParsers.isProbablyReadableText(headBytes) -> FileInputStream(file).use {
                    ExtraFormatParsers.parseCodeOrUtility(it, displayName, DocFormat.CODE, ext, sizeBytes)
                }
                else -> FileInputStream(file).use {
                    LegacyOfficeExtractor.parse(it, displayName, sizeBytes)
                }
            } to false
        }
    }

    private fun safeFallbackWordDocument(
        file: File,
        displayName: String,
        sizeBytes: Long,
        fmt: DocFormat
    ): ParsedDocument.WordDocument {
        val lines = runCatching {
            FileInputStream(file).use { LegacyOfficeExtractor.parse(it, displayName, sizeBytes).extractedLines }
        }.getOrDefault(emptyList())
        return ParsedDocument.WordDocument(
            title = displayName,
            sizeBytes = sizeBytes,
            blocks = lines.map { WordBlock.Paragraph(runs = listOf(WordRun(it))) },
            outline = emptyList(),
            media = emptyMap(),
            sourceFilePath = file.absolutePath,
            docFormat = fmt,
            usedSafeFallback = true
        )
    }

    private fun refineFormatByMagicBytes(file: File, initial: DocFormat): DocFormat {
        val header = ByteArray(8)
        val read = runCatching { FileInputStream(file).use { it.read(header) } }.getOrDefault(0)
        if (read >= 5) {
            if (header[0] == '%'.code.toByte() &&
                header[1] == 'P'.code.toByte() &&
                header[2] == 'D'.code.toByte() &&
                header[3] == 'F'.code.toByte()
            ) {
                return DocFormat.PDF
            }
            if (header[0] == '{'.code.toByte() &&
                header[1] == '\\'.code.toByte() &&
                header[2] == 'r'.code.toByte() &&
                header[3] == 't'.code.toByte() &&
                header[4] == 'f'.code.toByte()
            ) {
                return DocFormat.RTF
            }
            if (read >= 16) {
                val magicStr = String(header.copyOf(8), Charsets.US_ASCII)
                if (magicStr.startsWith("SQLite f")) {
                    return DocFormat.SQLITE
                }
            }
            if (header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte() && header[2] == 3.toByte()) {
                if (initial == DocFormat.LEGACY_OFFICE || initial == DocFormat.XLS) {
                    val lower = file.name.lowercase()
                    return when {
                        lower.endsWith(".doc") -> DocFormat.DOCX
                        lower.endsWith(".xls") -> DocFormat.XLSX
                        lower.endsWith(".ppt") || lower.endsWith(".pps") -> DocFormat.PPTX
                        else -> DocFormat.DOCX
                    }
                }
                if (initial == DocFormat.UNKNOWN) {
                    val probe = ByteArray(160)
                    val len = runCatching { FileInputStream(file).use { it.read(probe) } }.getOrDefault(0)
                    val ascii = if (len > 0) String(probe, 0, len, Charsets.US_ASCII) else ""
                    if (ascii.contains("application/epub+zip")) return DocFormat.EPUB
                    if (ascii.contains("opendocument.presentation")) return DocFormat.PPTX
                    return DocFormat.ARCHIVE
                }
            }
            if (initial == DocFormat.UNKNOWN) {
                val probe = ByteArray(2048)
                val len = runCatching { FileInputStream(file).use { it.read(probe) } }.getOrDefault(0)
                if (len > 0) {
                    ExtraFormatParsers.detectTextFormatFromMagic(probe.copyOf(len))?.let { return it }
                }
            }
        }
        return initial
    }

    fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) name = cursor.getString(nameIdx)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
                }
            }
        }
        val fallback = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
        return (name?.takeIf { it.isNotBlank() } ?: fallback) to size
    }
}
