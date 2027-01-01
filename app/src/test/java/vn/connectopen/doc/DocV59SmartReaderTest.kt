package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.DocBookmark
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.DocumentXRayAnalyzer
import vn.connectopen.doc.data.KeepScreenOnMode
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.PresentationParagraph
import vn.connectopen.doc.data.PresentationSlide
import vn.connectopen.doc.data.ReadingPointerStyle
import vn.connectopen.doc.data.RichStructuredHtmlRenderer
import vn.connectopen.doc.data.TextReadabilityAnalyzer
import vn.connectopen.doc.data.TtsReadabilityStatus
import vn.connectopen.doc.data.WordBlock
import vn.connectopen.doc.data.WordRun
import java.io.File

class DocV59SmartReaderTest {

    @Test
    fun pdfReadabilityGuard_acceptsCleanVietnameseAndEnglishPages_withPageMapping() {
        val pages = listOf(
            "Cộng hòa Xã hội Chủ nghĩa Việt Nam. Thông báo triển khai kế hoạch số hóa tài liệu nội bộ năm 2026.",
            "Section 2 outlines offline processing guarantees with fast turnaround and local search support."
        )
        val result = TextReadabilityAnalyzer.evaluatePdfPages(pages, enforceStrictCheck = true)
        assertEquals(TtsReadabilityStatus.SUPPORTED, result.status)
        assertEquals(2, result.readablePages)
        assertTrue(result.segments.any { it.pageOrSlideIndex == 0 && it.text.contains("Thông báo") })
        assertTrue(result.segments.any { it.pageOrSlideIndex == 1 && it.text.contains("Section 2") })
    }

    @Test
    fun pdfReadabilityGuard_rejectsEmptyScannedAndBlurryOcrAndBrokenCidFonts() {
        val emptyScannedPdf = listOf("", "   \n  \t ")
        assertEquals(
            TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY,
            TextReadabilityAnalyzer.evaluatePdfPages(emptyScannedPdf, enforceStrictCheck = true).status
        )

        val blurrySingleCharOcr = listOf(
            "t h o n g b a o c u a k h o a c o n g n g h e d i e n n a m h o c 2 0 2 6"
        )
        assertEquals(
            TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY,
            TextReadabilityAnalyzer.evaluatePdfPages(blurrySingleCharOcr, enforceStrictCheck = true).status
        )

        val brokenCidSoup = listOf(
            "(cid:12)(cid:45)(cid:89)(cid:103)(cid:14)(cid:19) (cid:22)(cid:31) ~ ` ^ | § ¤"
        )
        assertEquals(
            TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY,
            TextReadabilityAnalyzer.evaluatePdfPages(brokenCidSoup, enforceStrictCheck = true).status
        )
    }

    @Test
    fun presentationReadabilityGuard_rejectsImageOnlySlides_andReadsCleanSlides() {
        val imageOnlySlides = ParsedDocument.PresentationDocument(
            title = "scan_slides.pptx",
            sizeBytes = 1024,
            slides = listOf(
                PresentationSlide(number = 1, title = "1", body = emptyList(), tables = emptyList(), imageKeys = listOf("ppt/media/image1.png"), speakerNotes = ""),
                PresentationSlide(number = 2, title = "", body = emptyList(), tables = emptyList(), imageKeys = listOf("ppt/media/image2.png"), speakerNotes = "   ")
            ),
            media = emptyMap()
        )
        assertEquals(
            TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY,
            TextReadabilityAnalyzer.evaluatePresentationSlides(imageOnlySlides, enforceStrictCheck = true).status
        )

        val normalSlides = ParsedDocument.PresentationDocument(
            title = "baocao.pptx",
            sizeBytes = 2048,
            slides = listOf(
                PresentationSlide(
                    number = 1,
                    title = "Báo cáo tổng kết",
                    body = listOf(PresentationParagraph("Tỷ lệ văn bản điện tử đạt 91% trong quý IV.")),
                    tables = emptyList(),
                    imageKeys = emptyList(),
                    speakerNotes = ""
                ),
                PresentationSlide(
                    number = 2,
                    title = "Kế hoạch tiếp theo",
                    body = emptyList(),
                    tables = emptyList(),
                    imageKeys = emptyList(),
                    speakerNotes = "Triển khai đồng bộ trên điện thoại và máy tính bảng."
                )
            ),
            media = emptyMap()
        )
        val res = TextReadabilityAnalyzer.evaluatePresentationSlides(normalSlides, enforceStrictCheck = true)
        assertEquals(TtsReadabilityStatus.SUPPORTED, res.status)
        assertEquals(2, res.readablePages)
        assertTrue(res.segments.any { it.pageOrSlideIndex == 0 && it.text.contains("Báo cáo tổng kết") })
        assertTrue(res.segments.any { it.pageOrSlideIndex == 1 && it.text.contains("máy tính bảng") })
    }

    @Test
    fun wordSegments_startFromCaretAnchor_cleanly() {
        val wordDoc = ParsedDocument.WordDocument(
            title = "quydinh.docx",
            sizeBytes = 512,
            blocks = listOf(
                WordBlock.Paragraph(listOf(WordRun("Mở đầu về quy định làm việc offline."))),
                WordBlock.Paragraph(listOf(WordRun("Điều 2. Cán bộ sử dụng con nháy để đọc từ đoạn này trở đi.")))
            ),
            outline = emptyList(),
            media = emptyMap()
        )
        val segsFromCaret = TextReadabilityAnalyzer.buildSegmentsFromDocument(
            doc = wordDoc,
            startFromText = "Điều 2. Cán bộ sử dụng con nháy để đọc từ đoạn này"
        )
        assertTrue(segsFromCaret.isNotEmpty())
        assertTrue(segsFromCaret.first().text.contains("Điều 2"))
        assertFalse(segsFromCaret.any { it.text.contains("Mở đầu") })
    }

    @Test
    fun documentXRayAnalyzer_computesStatsAndExtractsNormalizedContactsAndLinks() {
        val sampleText = """
            Thông báo liên hệ công tác năm học 2026–2027.
            Hotline hỗ trợ: 0909 123 456 hoặc +84 909 123 456 và (028) 3894 0390.
            Gửi hồ sơ về phongdaotao@example.edu.vn hoặc info@docconnect.vn.
            Xem biểu mẫu tại https://docconnect.vn/bieu-mau.pdf hoặc www.example.org/huong-dan.
        """.trimIndent()
        val doc = ParsedDocument.PlainTextDocument(
            title = "lienhe.txt",
            format = DocFormat.TEXT,
            sizeBytes = sampleText.length.toLong(),
            lines = sampleText.lines(),
            isMarkdown = false
        )

        val report = DocumentXRayAnalyzer.analyze(doc, speechRate = 1.0f)
        assertTrue(report.wordCount >= 30)
        assertTrue(report.estimatedReadMinutes >= 1)
        assertTrue(report.estimatedListenMinutes >= 1)
        // +84 909 123 456 deduplicates with 0909 123 456
        assertEquals(2, report.phoneNumbers.size)
        assertEquals(2, report.emails.size)
        assertEquals(2, report.links.size)
        assertTrue(report.links.any { it.startsWith("https://www.example.org") })
    }

    @Test
    fun smartReaderSettingsAndBookmarkModels_coverExpectedModes() {
        assertEquals(3, ReadingPointerStyle.entries.size)
        assertEquals(3, KeepScreenOnMode.entries.size)
        val bm = DocBookmark(id = "1", docId = "doc1", label = "Trang 4", targetIndex = 3)
        assertEquals(3, bm.targetIndex)
    }

    @Test
    fun mobileModeMediaScaling_guardsDrawingWrappersTablesAndImages() {
        val viewerFile = File("src/main/assets/engines/docx_viewer.html")
        assertTrue(viewerFile.exists())
        val html = viewerFile.readText(Charsets.UTF_8)
        assertTrue(html.contains(".dc-drawing-wrap"))
        assertTrue(html.contains(".dc-table-scroll"))
        assertTrue(html.contains("syncMobileMediaBounds"))
        assertTrue(html.contains("restoreOrigStyles"))

        val webHtml = RichStructuredHtmlRenderer.renderWebHtml(
            doc = ParsedDocument.WebHtmlDocument(
                title = "news.html",
                format = DocFormat.HTML,
                sizeBytes = 64L,
                htmlBody = "<img src=\"x.jpg\" style=\"width:900px;height:600px\"/>"
            ),
            darkCanvas = false,
            sepiaCanvas = false
        )
        assertTrue(webHtml.contains("max-width: 100% !important; height: auto !important;"))
    }
}
