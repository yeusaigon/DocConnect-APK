package vn.connectopen.doc.data

enum class DocFormat(val badge: String) {
    PDF("PDF"),
    DOCX("DOCX"),
    ODT("ODT"),
    RTF("RTF"),
    XLSX("XLSX"),
    XLS("XLS"),
    ODS("ODS"),
    CSV("CSV"),
    PPTX("PPTX"),
    TEXT("TXT"),
    MARKDOWN("MD"),
    XML("XML"),
    JSON("JSON"),
    HTML("HTML"),
    EPUB("EPUB"),
    EMAIL("EML"),
    SVG("SVG"),
    XPS("XPS"),
    SQLITE("DB"),
    ARCHIVE("ZIP"),
    CODE("CODE"),
    LEGACY_OFFICE("97-03"),
    UNKNOWN("FILE")
}

enum class LibraryFilter {
    ALL,
    PDF,
    WORD,
    EXCEL,
    SLIDES,
    OTHER
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class ReaderCanvasTheme {
    FOLLOW_APP,
    PAPER_LIGHT,
    SEPIA,
    OLED_NIGHT
}

enum class ReaderFontPreset(val jsKey: String) {
    DOCUMENT_DEFAULT("default"),
    SYSTEM_ANDROID("system"),
    BE_VIETNAM_PRO("bevietnam"),
    CLASSIC_SERIF("serif")
}

enum class ReadingPointerStyle {
    OFF,
    CARET,
    RULER
}

enum class KeepScreenOnMode {
    DURING_TTS_OR_SCROLL,
    ALWAYS_WHEN_READING,
    OFF
}

data class DocBookmark(
    val id: String,
    val docId: String,
    val label: String,
    val targetIndex: Int,
    val scrollFraction: Float = 0f,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class SystemVoiceOption(
    val name: String,
    val localeTag: String,
    val languageLabel: String,
    val displayName: String,
    val isNetworkRequired: Boolean,
    val qualityScore: Int,
    val isVietnamese: Boolean,
    val isEnglish: Boolean
)

data class TtsSegment(
    val index: Int,
    val text: String,
    val pageOrSlideIndex: Int = -1
)

enum class TtsReadabilityStatus {
    SUPPORTED,
    UNSUPPORTED_SCAN_OR_BLURRY
}

data class TtsReadabilityResult(
    val status: TtsReadabilityStatus,
    val segments: List<TtsSegment>,
    val readablePages: Int = 0,
    val totalPages: Int = 0
)

data class DocumentXRayReport(
    val wordCount: Int,
    val charCount: Int,
    val sectionCount: Int,
    val estimatedReadMinutes: Int,
    val estimatedListenMinutes: Int,
    val phoneNumbers: List<String>,
    val emails: List<String>,
    val links: List<String>
)

data class CustomFontEntry(
    val fileName: String,
    val familyName: String,
    val weight: Int = 400,
    val isItalic: Boolean = false,
    val sizeBytes: Long = 0L
)

enum class ScreenWidthTier {
    COMPACT,
    MEDIUM,
    EXPANDED;

    companion object {
        fun fromWidthDp(widthDp: Int): ScreenWidthTier = when {
            widthDp >= 840 -> EXPANDED
            widthDp >= 600 -> MEDIUM
            else -> COMPACT
        }
    }
}

data class AuthorizedFolder(
    val treeUriString: String,
    val displayName: String,
    val addedAtMillis: Long
)

data class RecentDocEntry(
    val id: String,
    val uriString: String,
    val cachedFileName: String,
    val displayName: String,
    val sourceLabel: String = "",
    val format: DocFormat,
    val sizeBytes: Long,
    val lastOpenedMillis: Long,
    val lastPageOrSlide: Int = 0,
    val totalPagesOrSlides: Int = 0,
    val isPinned: Boolean = false,
    val isPasswordProtected: Boolean = false
)

data class PdfSearchHit(
    val pageIndex: Int,
    val snippet: String
)

sealed interface ParsedDocument {
    val title: String
    val format: DocFormat
    val sizeBytes: Long

    data class PdfHandle(
        override val title: String,
        override val sizeBytes: Long,
        val cacheFilePath: String,
        val renderFilePath: String,
        val pageCount: Int,
        val wasEncrypted: Boolean = false,
        val pageAspectRatios: List<Float> = emptyList()
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.PDF
    }

    data class WordDocument(
        override val title: String,
        override val sizeBytes: Long,
        val blocks: List<WordBlock>,
        val outline: List<DocHeading>,
        val media: Map<String, ByteArray>,
        val sourceFilePath: String? = null,
        val docFormat: DocFormat = DocFormat.DOCX,
        val usedSafeFallback: Boolean = false
    ) : ParsedDocument {
        override val format: DocFormat = docFormat
    }

    data class SpreadsheetDocument(
        override val title: String,
        override val format: DocFormat,
        override val sizeBytes: Long,
        val sheets: List<SpreadsheetSheet>,
        val sourceFilePath: String? = null,
        val useSheetJsEngine: Boolean = false
    ) : ParsedDocument

    data class PresentationDocument(
        override val title: String,
        override val sizeBytes: Long,
        val slides: List<PresentationSlide>,
        val media: Map<String, ByteArray>,
        val sourceFilePath: String? = null
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.PPTX
    }

    data class PlainTextDocument(
        override val title: String,
        override val format: DocFormat,
        override val sizeBytes: Long,
        val lines: List<String>,
        val isMarkdown: Boolean
    ) : ParsedDocument

    data class LegacyOfficeDocument(
        override val title: String,
        override val sizeBytes: Long,
        val originalExtension: String,
        val extractedLines: List<String>
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.LEGACY_OFFICE
    }

    data class StructuredTextDocument(
        override val title: String,
        override val format: DocFormat,
        override val sizeBytes: Long,
        val extensionLabel: String,
        val summaryTitle: String? = null,
        val summaryBadges: List<Pair<String, String>> = emptyList(),
        val rows: List<StructuredFieldRow> = emptyList(),
        val prettySource: String = "",
        val plainTextLines: List<String> = emptyList(),
        val supportsDualView: Boolean = true
    ) : ParsedDocument

    data class WebHtmlDocument(
        override val title: String,
        override val format: DocFormat,
        override val sizeBytes: Long,
        val htmlBody: String,
        val media: Map<String, ByteArray> = emptyMap(),
        val plainTextLines: List<String> = emptyList(),
        val headers: List<Pair<String, String>> = emptyList()
    ) : ParsedDocument

    data class EpubDocument(
        override val title: String,
        override val sizeBytes: Long,
        val author: String = "",
        val chapters: List<EpubChapter>,
        val media: Map<String, ByteArray> = emptyMap()
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.EPUB
    }

    data class ZipArchiveDocument(
        override val title: String,
        override val sizeBytes: Long,
        val sourceFilePath: String,
        val entries: List<ZipArchiveEntryItem>
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.ARCHIVE
    }
}

data class ZipArchiveEntryItem(
    val entryPath: String,
    val displayName: String,
    val sizeBytes: Long,
    val format: DocFormat,
    val isSupported: Boolean
)

data class StructuredFieldRow(
    val key: String,
    val value: String,
    val depth: Int = 0,
    val isSection: Boolean = false
)

data class EpubChapter(
    val title: String,
    val htmlBody: String,
    val plainText: String
)

data class WordRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val colorHex: String? = null,
    val highlightHex: String? = null,
    val fontSizePt: Float? = null
)

enum class WordAlign {
    START,
    CENTER,
    END,
    JUSTIFY
}

data class WordTableCell(
    val text: String,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val fillHex: String? = null,
    val textColorHex: String? = null,
    val bold: Boolean = false,
    val align: WordAlign = WordAlign.START
)

sealed interface WordBlock {
    data class Paragraph(
        val runs: List<WordRun>,
        val headingLevel: Int = 0,
        val isListItem: Boolean = false,
        val listBullet: String = "",
        val align: WordAlign = WordAlign.START,
        val indentStartPt: Float = 0f,
        val firstLineIndentPt: Float = 0f,
        val shadingHex: String? = null
    ) : WordBlock {
        val plainText: String get() = runs.joinToString("") { it.text }
    }

    data class Table(
        val rows: List<List<String>>,
        val richRows: List<List<WordTableCell>> = emptyList(),
        val hasBorders: Boolean = true,
        val indentPt: Float = 0f
    ) : WordBlock

    data class Image(
        val mediaKey: String,
        val contentDescription: String = ""
    ) : WordBlock
}

data class DocHeading(
    val title: String,
    val level: Int,
    val blockIndex: Int
)

data class SpreadsheetCellStyle(
    val fillHex: String? = null,
    val textColorHex: String? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val align: String = "left",
    val vAlign: String = "middle",
    val wrapText: Boolean = false,
    val fontSizePt: Float? = null,
    val fontFamily: String? = null,
    val borderTop: String? = null,
    val borderRight: String? = null,
    val borderBottom: String? = null,
    val borderLeft: String? = null,
    val isNumber: Boolean = false
)

data class SpreadsheetMerge(
    val startRow: Int,
    val endRow: Int,
    val startCol: Int,
    val endCol: Int
)

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<String>>,
    val maxColumns: Int,
    val truncated: Boolean = false,
    val colWidthsChars: List<Float> = emptyList(),
    val customWidthCols: Set<Int> = emptySet(),
    val merges: List<SpreadsheetMerge> = emptyList(),
    val cellStyles: Map<Long, SpreadsheetCellStyle> = emptyMap(),
    val formulas: Map<Long, String> = emptyMap(),
    val hyperlinks: Map<Long, String> = emptyMap(),
    val rowHeightsPt: Map<Int, Float> = emptyMap(),
    val hiddenRows: Set<Int> = emptySet(),
    val hiddenCols: Set<Int> = emptySet(),
    val frozenRows: Int = 0,
    val frozenCols: Int = 0,
    val hasExplicitStyles: Boolean = false,
    val defaultFontFamily: String? = null
) {
    companion object {
        fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 20) or (col.toLong() and 0xFFFFFL)
    }
}

data class SlideTextRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val colorHex: String? = null,
    val fontSizePt: Float? = null,
    val fontFamily: String? = null
)

data class PresentationParagraph(
    val text: String,
    val level: Int = 0,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val colorHex: String? = null,
    val fontSizePt: Float? = null,
    val fontFamily: String? = null,
    val align: String = "left",
    val bulletChar: String = "",
    val lineSpacingMult: Float? = null,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 4f,
    val runs: List<SlideTextRun> = emptyList()
)

data class SlideTableCell(
    val text: String,
    val fillHex: String? = null,
    val textColorHex: String? = null,
    val bold: Boolean = false,
    val align: String = "left",
    val colSpan: Int = 1,
    val rowSpan: Int = 1
)

data class SlideElement(
    val leftFrac: Float,
    val topFrac: Float,
    val widthFrac: Float,
    val heightFrac: Float,
    val fillHex: String? = null,
    val gradientCss: String? = null,
    val borderHex: String? = null,
    val borderWidthPx: Float = 1f,
    val shapePreset: String = "rect",
    val rotationDeg: Float = 0f,
    val vAlign: String = "flex-start",
    val padLeftPx: Int = 7,
    val padRightPx: Int = 7,
    val padTopPx: Int = 4,
    val padBottomPx: Int = 4,
    val paragraphs: List<PresentationParagraph> = emptyList(),
    val imageKey: String? = null,
    val tableRows: List<List<SlideTableCell>> = emptyList()
)

data class PresentationSlide(
    val number: Int,
    val title: String,
    val body: List<PresentationParagraph>,
    val tables: List<List<List<String>>>,
    val imageKeys: List<String>,
    val speakerNotes: String,
    val aspectRatio: Float = 16f / 9f,
    val backgroundHex: String? = null,
    val backgroundGradientCss: String? = null,
    val backgroundImageKey: String? = null,
    val elements: List<SlideElement> = emptyList()
)
