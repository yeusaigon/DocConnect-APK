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
    val strike: Boolean = false
)

enum class WordAlign {
    START,
    CENTER,
    END
}

sealed interface WordBlock {
    data class Paragraph(
        val runs: List<WordRun>,
        val headingLevel: Int = 0,
        val isListItem: Boolean = false,
        val listBullet: String = "",
        val align: WordAlign = WordAlign.START
    ) : WordBlock {
        val plainText: String get() = runs.joinToString("") { it.text }
    }

    data class Table(
        val rows: List<List<String>>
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

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<String>>,
    val maxColumns: Int,
    val truncated: Boolean = false
)

data class PresentationParagraph(
    val text: String,
    val level: Int = 0,
    val isBold: Boolean = false
)

data class PresentationSlide(
    val number: Int,
    val title: String,
    val body: List<PresentationParagraph>,
    val tables: List<List<List<String>>>,
    val imageKeys: List<String>,
    val speakerNotes: String
)
