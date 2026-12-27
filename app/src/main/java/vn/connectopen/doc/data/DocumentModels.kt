package vn.connectopen.doc.data

enum class DocFormat(val badge: String) {
    PDF("PDF"),
    DOCX("DOCX"),
    XLSX("XLSX"),
    CSV("CSV"),
    PPTX("PPTX"),
    TEXT("TXT"),
    MARKDOWN("MD"),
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
        val wasEncrypted: Boolean = false
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.PDF
    }

    data class WordDocument(
        override val title: String,
        override val sizeBytes: Long,
        val blocks: List<WordBlock>,
        val outline: List<DocHeading>,
        val media: Map<String, ByteArray>
    ) : ParsedDocument {
        override val format: DocFormat = DocFormat.DOCX
    }

    data class SpreadsheetDocument(
        override val title: String,
        override val format: DocFormat,
        override val sizeBytes: Long,
        val sheets: List<SpreadsheetSheet>
    ) : ParsedDocument

    data class PresentationDocument(
        override val title: String,
        override val sizeBytes: Long,
        val slides: List<PresentationSlide>,
        val media: Map<String, ByteArray>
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
}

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
        val richRows: List<List<WordTableCell>> = emptyList()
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
    val align: String = "left",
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
    val merges: List<SpreadsheetMerge> = emptyList(),
    val cellStyles: Map<Long, SpreadsheetCellStyle> = emptyMap()
) {
    companion object {
        fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 20) or (col.toLong() and 0xFFFFFL)
    }
}

data class PresentationParagraph(
    val text: String,
    val level: Int = 0,
    val isBold: Boolean = false,
    val colorHex: String? = null,
    val fontSizePt: Float? = null,
    val align: String = "left"
)

data class SlideElement(
    val leftFrac: Float,
    val topFrac: Float,
    val widthFrac: Float,
    val heightFrac: Float,
    val fillHex: String? = null,
    val borderHex: String? = null,
    val paragraphs: List<PresentationParagraph> = emptyList(),
    val imageKey: String? = null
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
    val elements: List<SlideElement> = emptyList()
)
