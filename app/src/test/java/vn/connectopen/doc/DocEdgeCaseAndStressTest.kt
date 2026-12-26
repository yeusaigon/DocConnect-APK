package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.DocxParser
import vn.connectopen.doc.data.PlainTextParser
import vn.connectopen.doc.data.PptxParser
import vn.connectopen.doc.data.SpreadsheetParser
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.data.WordBlock
import vn.connectopen.doc.data.XmlHelper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocEdgeCaseAndStressTest {

    @Test(expected = IllegalStateException::class)
    fun xmlHelper_rejectsOversizedZipEntriesAgainstZipBomb() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(ByteArray(2048))
            zip.closeEntry()
        }
        XmlHelper.unzipEntries(ByteArrayInputStream(out.toByteArray()), maxEntryBytes = 512L, maxTotalBytes = 1024L)
    }

    @Test
    fun xmlHelper_resolvesRelativeTargetsAndNeutralizesDotDotTraversal() {
        assertEquals("word/media/image1.png", XmlHelper.resolveZipTarget("word", "media/image1.png"))
        assertEquals("ppt/notesSlides/notesSlide1.xml", XmlHelper.resolveZipTarget("ppt/slides", "../notesSlides/notesSlide1.xml"))
        assertEquals("secret.xml", XmlHelper.resolveZipTarget("ppt/slides", "../../../../secret.xml"))
    }

    @Test
    fun docxParser_handlesHyperlinksEmptyParagraphsAndMissingStylesGracefully() {
        val docXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>   </w:t></w:r></w:p>
                <w:p>
                  <w:pPr><w:outlineLvl w:val="0"/></w:pPr>
                  <w:hyperlink><w:r><w:t>Liên kết chuẩn</w:t></w:r></w:hyperlink>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val zip = createZip(mapOf("word/document.xml" to docXml.toByteArray(Charsets.UTF_8)))
        val parsed = DocxParser.parse(ByteArrayInputStream(zip), "link.docx", zip.size.toLong())
        assertEquals(1, parsed.blocks.size)
        assertEquals(1, parsed.outline.size)
        assertEquals("Liên kết chuẩn", (parsed.blocks[0] as WordBlock.Paragraph).plainText)
    }

    @Test
    fun pptxParser_fallsBackToNumericSlideOrderWhenPresentationXmlMissing() {
        fun slideXml(title: String) = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree><p:sp>
                <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                <p:txBody><a:p><a:r><a:t>$title</a:t></a:r></a:p></p:txBody>
              </p:sp></p:spTree></p:cSld>
            </p:sld>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val zip = createZip(
            mapOf(
                "ppt/slides/slide10.xml" to slideXml("Slide Mười"),
                "ppt/slides/slide2.xml" to slideXml("Slide Hai"),
                "ppt/slides/slide1.xml" to slideXml("Slide Một")
            )
        )
        val parsed = PptxParser.parse(ByteArrayInputStream(zip), "deck.pptx", zip.size.toLong())
        assertEquals(listOf("Slide Một", "Slide Hai", "Slide Mười"), parsed.slides.map { it.title })
    }

    @Test
    fun spreadsheetParser_handlesRichSharedStringsSparseColumnsAndCsvSemicolons() {
        val sharedStrings = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><r><t>Phần </t></r><r><t>một</t></r></si>
            </sst>
        """.trimIndent()
        val sheet1 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="AA1" t="str"><v>Công thức</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()
        val zip = createZip(
            mapOf(
                "xl/sharedStrings.xml" to sharedStrings.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet1.xml" to sheet1.toByteArray(Charsets.UTF_8)
            )
        )
        val xlsx = SpreadsheetParser.parseXlsx(ByteArrayInputStream(zip), "rich.xlsx", zip.size.toLong())
        assertEquals(27, xlsx.sheets[0].maxColumns)
        assertEquals("Phần một", xlsx.sheets[0].rows[0][0])
        assertEquals("Công thức", xlsx.sheets[0].rows[0][26])

        val semiCsv = "STT;Tên;Ghi chú\n1;Nguyễn Văn B;\"Dòng 1\nDòng 2\"\n"
        val csv = SpreadsheetParser.parseCsv(ByteArrayInputStream(semiCsv.toByteArray(Charsets.UTF_8)), "semi.csv", semiCsv.length.toLong())
        assertEquals("Nguyễn Văn B", csv.sheets[0].rows[1][1])
        assertEquals("Dòng 1\nDòng 2", csv.sheets[0].rows[1][2])
    }

    @Test
    fun plainTextParser_detectsUtf16BomAndLineBreaks() {
        val text = "Xin chào\r\nDoc Connect"
        val utf16LeWithBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)
        val parsed = PlainTextParser.parse(ByteArrayInputStream(utf16LeWithBom), "utf16.txt", DocFormat.TEXT, utf16LeWithBom.size.toLong())
        assertFalse(parsed.isMarkdown)
        assertEquals(listOf("Xin chào", "Doc Connect"), parsed.lines)
    }

    @Test
    fun supportedMimeAndExtensionCheck_recognizesAllTargetFormats() {
        assertTrue(TextNormalizeUtils.isSupportedDocument("report.pdf", null))
        assertTrue(TextNormalizeUtils.isSupportedDocument("letter.docx", null))
        assertTrue(TextNormalizeUtils.isSupportedDocument("sheet.xlsx", null))
        assertTrue(TextNormalizeUtils.isSupportedDocument("data.csv", null))
        assertTrue(TextNormalizeUtils.isSupportedDocument("slides.pptx", null))
        assertTrue(TextNormalizeUtils.isSupportedDocument("readme.md", null))
        assertTrue(TextNormalizeUtils.isSupportedDocument("legacy.doc", null))
        assertFalse(TextNormalizeUtils.isSupportedDocument("photo.png", "image/png"))
    }

    private fun createZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, data) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
