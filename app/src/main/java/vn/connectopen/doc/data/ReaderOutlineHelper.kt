package vn.connectopen.doc.data

enum class ReaderOutlineKind {
    HEADING,
    PAGE,
    SLIDE,
    SHEET,
    CHAPTER
}

data class ReaderOutlineEntry(
    val kind: ReaderOutlineKind,
    val label: String,
    val level: Int,
    val targetIndex: Int,
    val scrollHeadingQuery: String? = null,
    val isActive: Boolean = false
)

object ReaderOutlineHelper {
    fun hasNavigableOutline(doc: ParsedDocument?): Boolean = when (doc) {
        is ParsedDocument.WordDocument -> doc.outline.isNotEmpty()
        is ParsedDocument.PdfHandle -> doc.pageCount > 1
        is ParsedDocument.PresentationDocument -> doc.slides.size > 1
        is ParsedDocument.SpreadsheetDocument -> doc.sheets.size > 1
        is ParsedDocument.EpubDocument -> doc.chapters.size > 1
        else -> false
    }

    fun buildOutlineEntries(
        doc: ParsedDocument?,
        currentPdfPage: Int = 0,
        currentSlideIndex: Int = 0,
        activeSheetIndex: Int = 0,
        activeWordHeadingIndex: Int = -1,
        currentEpubChapterIndex: Int = 0,
        pageLabelFormatter: (Int) -> String = { pageNum -> "Trang $pageNum" },
        slideFallbackFormatter: (Int) -> String = { slideNum -> "Slide $slideNum" },
        chapterFallbackFormatter: (Int) -> String = { chNum -> "Chương $chNum" }
    ): List<ReaderOutlineEntry> = when (doc) {
        is ParsedDocument.WordDocument -> {
            doc.outline.mapIndexed { idx, heading ->
                ReaderOutlineEntry(
                    kind = ReaderOutlineKind.HEADING,
                    label = heading.title,
                    level = heading.level.coerceIn(1, 3),
                    targetIndex = heading.blockIndex,
                    scrollHeadingQuery = heading.title,
                    isActive = idx == activeWordHeadingIndex
                )
            }
        }
        is ParsedDocument.PdfHandle -> {
            if (doc.pageCount <= 1) {
                emptyList()
            } else {
                (0 until doc.pageCount).map { pageIdx ->
                    ReaderOutlineEntry(
                        kind = ReaderOutlineKind.PAGE,
                        label = pageLabelFormatter(pageIdx + 1),
                        level = 1,
                        targetIndex = pageIdx,
                        isActive = pageIdx == currentPdfPage
                    )
                }
            }
        }
        is ParsedDocument.PresentationDocument -> {
            if (doc.slides.size <= 1) {
                emptyList()
            } else {
                doc.slides.mapIndexed { idx, slide ->
                    val rawTitle = slide.title.trim()
                    val display = if (rawTitle.isNotEmpty()) {
                        "S${idx + 1} · $rawTitle"
                    } else {
                        slideFallbackFormatter(idx + 1)
                    }
                    ReaderOutlineEntry(
                        kind = ReaderOutlineKind.SLIDE,
                        label = display,
                        level = 1,
                        targetIndex = idx,
                        isActive = idx == currentSlideIndex
                    )
                }
            }
        }
        is ParsedDocument.SpreadsheetDocument -> {
            if (doc.sheets.size <= 1) {
                emptyList()
            } else {
                doc.sheets.mapIndexed { idx, sheet ->
                    ReaderOutlineEntry(
                        kind = ReaderOutlineKind.SHEET,
                        label = sheet.name,
                        level = 1,
                        targetIndex = idx,
                        isActive = idx == activeSheetIndex
                    )
                }
            }
        }
        is ParsedDocument.EpubDocument -> {
            if (doc.chapters.size <= 1) {
                emptyList()
            } else {
                doc.chapters.mapIndexed { idx, chapter ->
                    val rawTitle = chapter.title.trim()
                    val display = if (rawTitle.isNotEmpty()) {
                        "${idx + 1}. $rawTitle"
                    } else {
                        chapterFallbackFormatter(idx + 1)
                    }
                    ReaderOutlineEntry(
                        kind = ReaderOutlineKind.CHAPTER,
                        label = display,
                        level = 1,
                        targetIndex = idx,
                        isActive = idx == currentEpubChapterIndex
                    )
                }
            }
        }
        else -> emptyList()
    }
}
