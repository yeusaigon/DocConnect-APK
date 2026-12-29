package vn.connectopen.doc.data

import kotlin.math.ceil

/**
 * Pure Kotlin instant X-Ray analyzer (< 5ms on typical documents):
 * Computes word counts, read/listen duration estimates, and extracts actionable
 * phone numbers, email addresses, and web links completely offline.
 */
object DocumentXRayAnalyzer {

    private val wordRegex = Regex("[\\p{L}\\p{N}]+(?:['’-][\\p{L}\\p{N}]+)*")
    private val emailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
    private val urlRegex = Regex("(?:https?://|www\\.)[^\\s<>\"'\\)\\]}]+", RegexOption.IGNORE_CASE)
    private val phoneRegex = Regex("(?:\\+84|0)[\\s.\\-()]*\\d(?:[\\s.\\-()]*\\d){7,10}")

    fun analyze(
        doc: ParsedDocument,
        extractedTextOverride: String? = null,
        speechRate: Float = 1.0f
    ): DocumentXRayReport {
        val rawText = when {
            !extractedTextOverride.isNullOrBlank() -> extractedTextOverride
            doc is ParsedDocument.PdfHandle -> ""
            else -> DocumentExporter.extractPlainText(doc)
        }

        val words = wordRegex.findAll(rawText).count()
        val chars = rawText.count { !it.isWhitespace() }
        val readMin = if (words > 0) ceil(words / 220.0).toInt().coerceAtLeast(1) else 0
        val effectiveListenWpm = (150.0 * speechRate.coerceIn(0.5f, 2.5f)).coerceAtLeast(60.0)
        val listenMin = if (words > 0) ceil(words / effectiveListenWpm).toInt().coerceAtLeast(1) else 0

        val sectionCount = when (doc) {
            is ParsedDocument.PdfHandle -> doc.pageCount
            is ParsedDocument.PresentationDocument -> doc.slides.size
            is ParsedDocument.SpreadsheetDocument -> doc.sheets.size
            is ParsedDocument.EpubDocument -> doc.chapters.size
            is ParsedDocument.ZipArchiveDocument -> doc.entries.size
            is ParsedDocument.WordDocument -> maxOf(1, doc.outline.size)
            else -> 1
        }

        val emails = emailRegex.findAll(rawText)
            .map { it.value.trim() }
            .distinctBy { it.lowercase() }
            .take(25)
            .toList()

        val links = urlRegex.findAll(rawText)
            .map { rawUrl ->
                val cleaned = rawUrl.value.trimEnd('.', ',', ';', ')', ']', '!')
                if (cleaned.startsWith("www.", ignoreCase = true)) "https://$cleaned" else cleaned
            }
            .distinctBy { it.lowercase() }
            .take(25)
            .toList()

        val phones = phoneRegex.findAll(rawText)
            .map { it.value.trim() }
            .map { candidate -> candidate to candidate.filter { ch -> ch.isDigit() || ch == '+' } }
            .filter { (_, digits) ->
                val pureDigits = digits.removePrefix("+")
                pureDigits.length in 9..12
            }
            .distinctBy { (_, digits) -> digits.replaceFirst("^\\+84".toRegex(), "0") }
            .map { (pretty, _) -> pretty.replace(Regex("\\s+"), " ").trim() }
            .take(25)
            .toList()

        return DocumentXRayReport(
            wordCount = words,
            charCount = chars,
            sectionCount = sectionCount,
            estimatedReadMinutes = readMin,
            estimatedListenMinutes = listenMin,
            phoneNumbers = phones,
            emails = emails,
            links = links
        )
    }
}
