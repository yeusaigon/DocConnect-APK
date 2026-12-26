package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.DocxParser
import vn.connectopen.doc.data.LegacyOfficeExtractor
import vn.connectopen.doc.data.PlainTextParser
import vn.connectopen.doc.data.PptxParser
import vn.connectopen.doc.data.SpreadsheetParser
import vn.connectopen.doc.data.WordBlock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocParsersTest {

    @Test
    fun docxParser_extractsHeadingsRunsListsTablesAndOutline() {
        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:style w:type="paragraph" w:styleId="Heading1">
                <w:name w:val="heading 1"/>
              </w:style>
            </w:styles>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Báo cáo tổng kết</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>Quan trọng: </w:t></w:r>
                  <w:r><w:rPr><w:i/></w:rPr><w:t>Không quảng cáo</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
                  <w:r><w:t>Mục đầu tiên</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Cột A</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Cột B</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>100</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Đạt</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()

        val zipBytes = createZip(
            mapOf(
                "word/styles.xml" to stylesXml.toByteArray(Charsets.UTF_8),
                "word/document.xml" to documentXml.toByteArray(Charsets.UTF_8)
            )
        )

        val parsed = DocxParser.parse(ByteArrayInputStream(zipBytes), "baocao.docx", zipBytes.size.toLong())
        assertEquals(4, parsed.blocks.size)
        assertEquals(1, parsed.outline.size)
        assertEquals("Báo cáo tổng kết", parsed.outline[0].title)
        assertEquals(1, parsed.outline[0].level)

        val secondPara = parsed.blocks[1] as WordBlock.Paragraph
        assertTrue(secondPara.runs[0].bold)
        assertTrue(secondPara.runs[1].italic)
        assertEquals("Quan trọng: Không quảng cáo", secondPara.plainText)

        val listPara = parsed.blocks[2] as WordBlock.Paragraph
        assertTrue(listPara.isListItem)
        assertEquals("• ", listPara.listBullet)

        val table = parsed.blocks[3] as WordBlock.Table
        assertEquals(2, table.rows.size)
        assertEquals("Đạt", table.rows[1][1])
    }

    @Test
    fun xlsxParser_extractsMultiSheetsSharedStringsNumbersAndDates() {
        val workbookXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name="DoanhThu" sheetId="1" r:id="rId1"/>
                <sheet name="GhiChu" sheetId="2" r:id="rId2"/>
              </sheets>
            </workbook>
        """.trimIndent()

        val workbookRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Target="worksheets/sheet2.xml"/>
            </Relationships>
        """.trimIndent()

        val sharedStrings = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>Tháng</w></si>
              <si><t>Tổng thu</t></si>
            </sst>
        """.trimIndent().replace("</w>", "</t>")

        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <cellXfs count="2">
                <xf numFmtId="0"/>
                <xf numFmtId="14"/>
              </cellXfs>
            </styleSheet>
        """.trimIndent()

        val sheet1Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="C1" t="s"><v>1</v></c>
                </row>
                <row r="2">
                  <c r="A2" s="1"><v>46022</v></c>
                  <c r="B2" t="inlineStr"><is><t>Hợp lệ</t></is></c>
                  <c r="C2"><v>1250000.5</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val sheet2Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1"><c r="A1" t="b"><v>1</v></c></row>
              </sheetData>
            </worksheet>
        """.trimIndent()

        val zipBytes = createZip(
            mapOf(
                "xl/workbook.xml" to workbookXml.toByteArray(Charsets.UTF_8),
                "xl/_rels/workbook.xml.rels" to workbookRels.toByteArray(Charsets.UTF_8),
                "xl/sharedStrings.xml" to sharedStrings.toByteArray(Charsets.UTF_8),
                "xl/styles.xml" to stylesXml.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet1.xml" to sheet1Xml.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet2.xml" to sheet2Xml.toByteArray(Charsets.UTF_8)
            )
        )

        val doc = SpreadsheetParser.parseXlsx(ByteArrayInputStream(zipBytes), "ketoan.xlsx", zipBytes.size.toLong())
        assertEquals(2, doc.sheets.size)
        assertEquals("DoanhThu", doc.sheets[0].name)
        assertEquals("Tháng", doc.sheets[0].rows[0][0])
        assertEquals("", doc.sheets[0].rows[0][1])
        assertEquals("Tổng thu", doc.sheets[0].rows[0][2])
        assertEquals("31/12/2025", doc.sheets[0].rows[1][0])
        assertEquals("Hợp lệ", doc.sheets[0].rows[1][1])
        assertEquals("1250000.5", doc.sheets[0].rows[1][2])
        assertEquals("TRUE", doc.sheets[1].rows[0][0])
    }

    @Test
    fun csvParser_handlesUtf8BomAndQuotedCommas() {
        val csv = "\uFEFF\"Họ tên\",\"Ghi chú\"\r\n\"Nguyễn Văn A\",\"Chữ, có dấu phẩy\"\r\n"
        val doc = SpreadsheetParser.parseCsv(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            "danhsach.csv",
            csv.length.toLong()
        )
        assertEquals(1, doc.sheets.size)
        assertEquals("Họ tên", doc.sheets[0].rows[0][0])
        assertEquals("Chữ, có dấu phẩy", doc.sheets[0].rows[1][1])
    }

    @Test
    fun pptxParser_preservesSlideOrderAndExtractsNotes() {
        val presXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                            xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <p:sldIdLst>
                <p:sldId id="256" r:id="rId2"/>
                <p:sldId id="257" r:id="rId1"/>
              </p:sldIdLst>
            </p:presentation>
        """.trimIndent()

        val presRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="slides/slide2.xml"/>
              <Relationship Id="rId2" Target="slides/slide1.xml"/>
            </Relationships>
        """.trimIndent()

        val slide1Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree>
                <p:sp>
                  <p:nvSpPr><p:nvPr><p:ph type="ctrTitle"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Slide Mở Đầu</a:t></a:r></a:p></p:txBody>
                </p:sp>
                <p:sp>
                  <p:nvSpPr><p:nvPr><p:ph type="body"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Ý chính thứ nhất</a:t></a:r></a:p></p:txBody>
                </p:sp>
              </p:spTree></p:cSld>
            </p:sld>
        """.trimIndent()

        val slide1Rels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId9" Target="../notesSlides/notesSlide1.xml"/>
            </Relationships>
        """.trimIndent()

        val notes1Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:notes xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                     xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree><p:sp>
                <p:nvSpPr><p:nvPr><p:ph type="body"/></p:nvPr></p:nvSpPr>
                <p:txBody><a:p><a:r><a:t>Nhớ chào khán giả</a:t></a:r></a:p></p:txBody>
              </p:sp></p:spTree></p:cSld>
            </p:notes>
        """.trimIndent()

        val slide2Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld><p:spTree>
                <p:sp>
                  <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                  <p:txBody><a:p><a:r><a:t>Kết luận</a:t></a:r></a:p></p:txBody>
                </p:sp>
              </p:spTree></p:cSld>
            </p:sld>
        """.trimIndent()

        val zipBytes = createZip(
            mapOf(
                "ppt/presentation.xml" to presXml.toByteArray(Charsets.UTF_8),
                "ppt/_rels/presentation.xml.rels" to presRels.toByteArray(Charsets.UTF_8),
                "ppt/slides/slide1.xml" to slide1Xml.toByteArray(Charsets.UTF_8),
                "ppt/slides/_rels/slide1.xml.rels" to slide1Rels.toByteArray(Charsets.UTF_8),
                "ppt/notesSlides/notesSlide1.xml" to notes1Xml.toByteArray(Charsets.UTF_8),
                "ppt/slides/slide2.xml" to slide2Xml.toByteArray(Charsets.UTF_8)
            )
        )

        val parsed = PptxParser.parse(ByteArrayInputStream(zipBytes), "baigiang.pptx", zipBytes.size.toLong())
        assertEquals(2, parsed.slides.size)
        assertEquals("Slide Mở Đầu", parsed.slides[0].title)
        assertEquals("Ý chính thứ nhất", parsed.slides[0].body[0].text)
        assertEquals("Nhớ chào khán giả", parsed.slides[0].speakerNotes)
        assertEquals("Kết luận", parsed.slides[1].title)
    }

    @Test
    fun plainTextAndLegacyExtractors_handleUtf8AndBinaryRuns() {
        val md = "# Tiêu đề\n- Dòng 1\nDòng 2".toByteArray(Charsets.UTF_8)
        val parsedMd = PlainTextParser.parse(ByteArrayInputStream(md), "notes.md", DocFormat.MARKDOWN, md.size.toLong())
        assertTrue(parsedMd.isMarkdown)
        assertEquals(3, parsedMd.lines.size)

        val legacyBytes = "Xin chao Doc Connect 12345".toByteArray(Charsets.UTF_16LE)
        val parsedLegacy = LegacyOfficeExtractor.parse(ByteArrayInputStream(legacyBytes), "old.doc", legacyBytes.size.toLong())
        assertEquals("doc", parsedLegacy.originalExtension)
        assertTrue(parsedLegacy.extractedLines.any { it.contains("Doc Connect") })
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
