package vn.connectopen.doc.data

import java.util.Locale

data class TextQualityMetrics(
    val totalNonSpaceChars: Int,
    val alphaNumCount: Int,
    val wordCount: Int,
    val garbledCharCount: Int,
    val singleCharAlphaTokenCount: Int,
    val cidTokenCount: Int,
    val alphaWordCount: Int,
    val vowelBearingWordCount: Int
)

/**
 * Pure Kotlin analyzer (100% JVM unit-testable) that:
 * 1) Verifies PDF / PowerPoint extracted text is genuinely readable instead of scanned images
 *    or broken-OCR / broken-CMap gibberish, preventing TextToSpeech from reading wrong words.
 * 2) Splits clean document content into per-page/per-slide sentences for real-time TTS Karaoke.
 */
object TextReadabilityAnalyzer {

    private val cidRegex = Regex("\\(cid:\\d+\\)", RegexOption.IGNORE_CASE)
    private val whitespaceRegex = Regex("\\s+")
    private val vowelSet = buildSet {
        addAll("aeiouyAEIOUY".toList())
        val vnVowels = "aàáảãạăằắẳẵặâầấẩẫậeèéẻẽẹêềếểễệiìíỉĩịoòóỏõọôồốổỗộơờớởỡợuùúủũụưừứửữựyỳýỷỹỵ"
        for (ch in vnVowels) {
            add(ch)
            add(ch.uppercaseChar())
        }
    }

    fun inspectTextQuality(raw: String): TextQualityMetrics {
        if (raw.isBlank()) {
            return TextQualityMetrics(0, 0, 0, 0, 0, 0, 0, 0)
        }
        val cidMatches = cidRegex.findAll(raw).count()
        val withoutCid = cidRegex.replace(raw, " ")
        var nonSpace = 0
        var alphaNum = 0
        var garbled = 0

        for (ch in withoutCid) {
            if (ch.isWhitespace()) continue
            nonSpace++
            val code = ch.code
            when {
                ch.isLetterOrDigit() -> {
                    if (code in 0xE000..0xF8FF) {
                        garbled++
                    } else {
                        alphaNum++
                    }
                }
                ch == '\uFFFD' || ch.isISOControl() -> garbled++
                ch in setOf('~', '`', '^', '|', '§', '¤', '¦', '¬', '°', '±', '×', '÷') -> garbled++
            }
        }

        val tokens = withoutCid.trim()
            .split(whitespaceRegex)
            .filter { it.isNotEmpty() }

        var singleCharAlpha = 0
        var alphaWords = 0
        var vowelWords = 0
        for (tok in tokens) {
            val lettersOnly = tok.filter { it.isLetter() }
            if (lettersOnly.isNotEmpty()) {
                alphaWords++
                if (lettersOnly.length == 1 && tok.length == 1) {
                    singleCharAlpha++
                }
                if (lettersOnly.any { it in vowelSet }) {
                    vowelWords++
                }
            }
        }

        return TextQualityMetrics(
            totalNonSpaceChars = nonSpace,
            alphaNumCount = alphaNum,
            wordCount = tokens.size,
            garbledCharCount = garbled,
            singleCharAlphaTokenCount = singleCharAlpha,
            cidTokenCount = cidMatches,
            alphaWordCount = alphaWords,
            vowelBearingWordCount = vowelWords
        )
    }

    fun isTextReadableForTts(raw: String, minAlphaNum: Int = 12): Boolean {
        val m = inspectTextQuality(raw)
        if (m.alphaNumCount < minAlphaNum || m.wordCount < 2) return false

        // Reject broken PDF ToUnicode CMap fonts (e.g., (cid:12) soup)
        if (m.cidTokenCount >= 3 && m.cidTokenCount * 2 >= m.wordCount) return false
        if (m.cidTokenCount >= 8 && m.alphaNumCount < m.cidTokenCount * 15) return false

        // Reject high proportion of Unicode replacement / PUA / corrupted OCR symbol soup
        val garbledRatio = m.garbledCharCount.toFloat() / m.totalNonSpaceChars.coerceAtLeast(1)
        if (garbledRatio > 0.16f) return false

        val symbolRatio = 1f - (m.alphaNumCount.toFloat() / m.totalNonSpaceChars.coerceAtLeast(1))
        if (symbolRatio > 0.62f && m.wordCount >= 8) return false

        // Reject blurry scan OCR artifacts that break text into isolated single characters ("t h o n g b a o")
        if (m.alphaWordCount >= 12) {
            val singleRatio = m.singleCharAlphaTokenCount.toFloat() / m.alphaWordCount
            if (singleRatio > 0.48f) return false

            val vowelRatio = m.vowelBearingWordCount.toFloat() / m.alphaWordCount
            if (vowelRatio < 0.35f) return false
        }

        return true
    }

    fun evaluatePdfPages(
        pageTexts: List<String>,
        enforceStrictCheck: Boolean = true
    ): TtsReadabilityResult {
        if (pageTexts.isEmpty()) {
            return TtsReadabilityResult(TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY, emptyList(), 0, 0)
        }

        val segments = ArrayList<TtsSegment>()
        var readablePages = 0
        var seqIdx = 0

        pageTexts.forEachIndexed { pageIdx, pageRaw ->
            val cleaned = pageRaw.replace(cidRegex, " ").trim()
            if (cleaned.isEmpty()) return@forEachIndexed

            val pageReadable = if (enforceStrictCheck) {
                isTextReadableForTts(cleaned, minAlphaNum = 10)
            } else {
                cleaned.any { it.isLetterOrDigit() }
            }
            if (pageReadable) {
                readablePages++
                for (sent in splitSentences(cleaned)) {
                    segments.add(
                        TtsSegment(
                            index = seqIdx++,
                            text = sent,
                            pageOrSlideIndex = pageIdx
                        )
                    )
                }
            }
        }

        val ok = if (enforceStrictCheck) {
            readablePages > 0 && segments.isNotEmpty()
        } else {
            segments.isNotEmpty()
        }

        return if (ok) {
            TtsReadabilityResult(
                status = TtsReadabilityStatus.SUPPORTED,
                segments = segments,
                readablePages = readablePages,
                totalPages = pageTexts.size
            )
        } else {
            TtsReadabilityResult(
                status = TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY,
                segments = emptyList(),
                readablePages = 0,
                totalPages = pageTexts.size
            )
        }
    }

    fun evaluatePresentationSlides(
        doc: ParsedDocument.PresentationDocument,
        enforceStrictCheck: Boolean = true
    ): TtsReadabilityResult {
        if (doc.slides.isEmpty()) {
            return TtsReadabilityResult(TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY, emptyList(), 0, 0)
        }

        val segments = ArrayList<TtsSegment>()
        var readableSlides = 0
        var seqIdx = 0

        doc.slides.forEachIndexed { slideIdx, slide ->
            val slideLines = LinkedHashSet<String>()
            val cleanTitle = slide.title.trim()
            if (cleanTitle.isNotEmpty() && !isPureSlideNumber(cleanTitle)) {
                slideLines.add(cleanTitle)
            }
            slide.body.forEach { p ->
                val t = p.text.trim()
                if (t.isNotEmpty() && !isPureSlideNumber(t)) slideLines.add(t)
            }
            slide.tables.forEach { tbl ->
                tbl.forEach { row ->
                    val rowStr = row.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                    if (rowStr.isNotEmpty() && !isPureSlideNumber(rowStr)) slideLines.add(rowStr)
                }
            }
            slide.elements.forEach { el ->
                el.tableRows.forEach { row ->
                    val rowStr = row.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                    if (rowStr.isNotEmpty() && !isPureSlideNumber(rowStr)) slideLines.add(rowStr)
                }
            }
            val notes = slide.speakerNotes.trim()
            if (notes.isNotEmpty()) {
                slideLines.add(notes)
            }

            val combined = slideLines.joinToString(". ")
            if (combined.isBlank()) return@forEachIndexed

            val slideReadable = if (enforceStrictCheck) {
                isTextReadableForTts(combined, minAlphaNum = 6)
            } else {
                combined.any { it.isLetterOrDigit() }
            }
            if (slideReadable) {
                readableSlides++
                for (sent in splitSentences(combined)) {
                    segments.add(
                        TtsSegment(
                            index = seqIdx++,
                            text = sent,
                            pageOrSlideIndex = slideIdx
                        )
                    )
                }
            }
        }

        return if (readableSlides > 0 && segments.isNotEmpty()) {
            TtsReadabilityResult(
                status = TtsReadabilityStatus.SUPPORTED,
                segments = segments,
                readablePages = readableSlides,
                totalPages = doc.slides.size
            )
        } else {
            TtsReadabilityResult(
                status = TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY,
                segments = emptyList(),
                readablePages = 0,
                totalPages = doc.slides.size
            )
        }
    }

    fun buildSegmentsFromDocument(
        doc: ParsedDocument,
        startFromText: String? = null,
        startPageOrSlide: Int = 0
    ): List<TtsSegment> {
        val rawSegments: List<TtsSegment> = when (doc) {
            is ParsedDocument.EpubDocument -> {
                val list = ArrayList<TtsSegment>()
                var idx = 0
                doc.chapters.forEachIndexed { chIdx, chapter ->
                    val chHeader = chapter.title.trim()
                    if (chHeader.isNotEmpty()) {
                        list.add(TtsSegment(idx++, chHeader, chIdx))
                    }
                    splitSentences(chapter.plainText).forEach { sent ->
                        list.add(TtsSegment(idx++, sent, chIdx))
                    }
                }
                list
            }
            else -> {
                val plain = DocumentExporter.extractPlainText(doc)
                splitSentences(plain).mapIndexed { idx, sent ->
                    TtsSegment(index = idx, text = sent, pageOrSlideIndex = -1)
                }
            }
        }

        if (rawSegments.isEmpty()) return emptyList()

        // Optional start from Caret text anchor
        if (!startFromText.isNullOrBlank()) {
            val anchorNorm = startFromText.replace(whitespaceRegex, " ").trim().take(72).lowercase(Locale.ROOT)
            if (anchorNorm.length >= 3) {
                val matchIdx = rawSegments.indexOfFirst { seg ->
                    val sNorm = seg.text.replace(whitespaceRegex, " ").trim().lowercase(Locale.ROOT)
                    sNorm.contains(anchorNorm.take(28)) || anchorNorm.startsWith(sNorm.take(24))
                }
                if (matchIdx >= 0) {
                    return rawSegments.drop(matchIdx).mapIndexed { idx, seg -> seg.copy(index = idx) }
                }
            }
            // Fallback: speak extracted text directly
            return splitSentences(startFromText).mapIndexed { idx, sent ->
                TtsSegment(index = idx, text = sent, pageOrSlideIndex = startPageOrSlide)
            }
        }

        // For EPUB without caret anchor, start from current chapter if > 0
        if (doc is ParsedDocument.EpubDocument && startPageOrSlide > 0) {
            val firstIdx = rawSegments.indexOfFirst { it.pageOrSlideIndex >= startPageOrSlide }
            if (firstIdx > 0) {
                return rawSegments.drop(firstIdx).mapIndexed { idx, seg -> seg.copy(index = idx) }
            }
        }

        return rawSegments
    }

    /**
     * Splits text into natural, karaoke-friendly sentences (~25–240 chars each) preserving Vietnamese punctuation.
     */
    fun splitSentences(text: String): List<String> {
        val cleaned = text.replace("\r\n", "\n").replace('\r', '\n').trim()
        if (cleaned.isEmpty()) return emptyList()

        val result = ArrayList<String>()
        val paragraphs = cleaned.split('\n')
        for (para in paragraphs) {
            val p = para.replace(whitespaceRegex, " ").trim()
            if (p.isEmpty()) continue
            if (p.length <= 220) {
                splitPunctuationSentences(p, result)
            } else {
                splitPunctuationSentences(p, result)
            }
        }
        return result.filter { it.isNotBlank() }
    }

    private fun splitPunctuationSentences(paragraph: String, out: MutableList<String>) {
        val cur = StringBuilder()
        val maxHardLen = 260
        var i = 0
        while (i < paragraph.length) {
            val ch = paragraph[i]
            cur.append(ch)
            val atEnd = i == paragraph.lastIndex
            val nextSpace = i + 1 < paragraph.length && paragraph[i + 1].isWhitespace()
            val prevChar = if (i > 0) paragraph[i - 1] else ' '
            val nextChar = if (i + 1 < paragraph.length) paragraph[i + 1] else ' '
            val isDecimalDot = ch == '.' && prevChar.isDigit() && nextChar.isDigit()
            val isClauseBreak = (ch == '.' && !isDecimalDot && (atEnd || nextSpace)) ||
                ch == '!' || ch == '?' ||
                (ch == ';' && cur.length >= 60 && (atEnd || nextSpace))

            val shouldFlushByLength = cur.length >= maxHardLen && (ch == ',' || ch == ' ')
            if (isClauseBreak || shouldFlushByLength || atEnd) {
                val piece = cur.toString().trim()
                if (piece.isNotEmpty() && piece.any { it.isLetterOrDigit() }) {
                    out.add(piece)
                } else if (piece.isNotEmpty() && out.isEmpty()) {
                    out.add(piece)
                }
                cur.clear()
            }
            i++
        }
    }

    private fun isPureSlideNumber(s: String): Boolean =
        s.matches(Regex("^\\s*(?:slide\\s*)?\\d{1,3}\\s*(?:/\\s*\\d{1,3})?\\s*$", RegexOption.IGNORE_CASE))
}
