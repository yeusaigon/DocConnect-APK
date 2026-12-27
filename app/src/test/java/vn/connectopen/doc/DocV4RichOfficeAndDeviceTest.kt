package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.DeviceLayoutMode
import vn.connectopen.doc.data.DevicePostureResolver
import vn.connectopen.doc.data.DocxParser
import vn.connectopen.doc.data.HingeGeometry
import vn.connectopen.doc.data.PptxParser
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.data.SpreadsheetParser
import vn.connectopen.doc.data.WordAlign
import vn.connectopen.doc.data.WordBlock
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocV4RichOfficeAndDeviceTest {

    private fun createZip(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            for ((path, data) in entries) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    @Test
    fun devicePosture_distinguishesPhoneLandscapeFoldableAndTabletAccurately() {
        // Wide phone rotated landscape (e.g. Samsung S24 Ultra 915x412dp, sw=412) must NEVER trigger Tablet!
        val phoneLand = DevicePostureResolver.resolve(widthDp = 915, heightDp = 412, smallestWidthDp = 412)
        assertEquals(DeviceLayoutMode.PHONE_LANDSCAPE, phoneLand)
        assertFalse(phoneLand.usesDualPaneLibrary)
        assertFalse(phoneLand.usesNavigationRail)
        assertTrue(phoneLand.usesTwoColumnGrid)

        val phonePort = DevicePostureResolver.resolve(widthDp = 412, heightDp = 915, smallestWidthDp = 412)
        assertEquals(DeviceLayoutMode.PHONE_PORTRAIT, phonePort)
        assertFalse(phonePort.usesTwoColumnGrid)

        val foldBook = DevicePostureResolver.resolve(
            widthDp = 700,
            heightDp = 820,
            smallestWidthDp = 700,
            hinge = HingeGeometry(isPresent = true, isVertical = true, isHalfOpened = false, isSeparating = true, hingeSizeDp = 16)
        )
        assertEquals(DeviceLayoutMode.FOLDABLE_BOOK, foldBook)
        assertTrue(foldBook.usesDualPaneLibrary)
        assertFalse(foldBook.usesNavigationRail)

        val foldTabletop = DevicePostureResolver.resolve(
            widthDp = 700,
            heightDp = 760,
            smallestWidthDp = 700,
            hinge = HingeGeometry(isPresent = true, isVertical = false, isHalfOpened = true, isSeparating = true, hingeSizeDp = 18)
        )
        assertEquals(DeviceLayoutMode.FOLDABLE_TABLETOP, foldTabletop)

        val tabPort = DevicePostureResolver.resolve(widthDp = 800, heightDp = 1280, smallestWidthDp = 800)
        assertEquals(DeviceLayoutMode.TABLET_PORTRAIT, tabPort)
        assertTrue(tabPort.usesNavigationRail)
        assertTrue(tabPort.usesTwoColumnGrid)

        val tabLand = DevicePostureResolver.resolve(widthDp = 1280, heightDp = 800, smallestWidthDp = 800)
        assertEquals(DeviceLayoutMode.TABLET_LANDSCAPE, tabLand)
        assertTrue(tabLand.usesNavigationRail)
        assertTrue(tabLand.usesDualPaneLibrary)
    }

    @Test
    fun richWordParserAndRenderer_preservesColorsHighlightsJustifyAndTableColspan() {
        val docXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:jc w:val="both"/><w:ind w:firstLine="400"/></w:pPr>
                  <w:r>
                    <w:rPr><w:b/><w:color w:val="E11D48"/><w:highlight w:val="yellow"/></w:rPr>
                    <w:t>Nội dung quan trọng</w:t>
                  </w:r>
                </w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc>
                      <w:tcPr><w:gridSpan w:val="2"/><w:shd w:fill="DBEAFE"/></w:tcPr>
                      <w:p><w:r><w:t>Tiêu đề gộp</w:t></w:r></w:p>
                    </w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()
        val zip = createZip(mapOf("word/document.xml" to docXml.toByteArray(Charsets.UTF_8)))
        val parsed = DocxParser.parse(ByteArrayInputStream(zip), "plan.docx", zip.size.toLong())

        val para = parsed.blocks[0] as WordBlock.Paragraph
        assertEquals(WordAlign.JUSTIFY, para.align)
        assertEquals("#E11D48", para.runs[0].colorHex)
        assertEquals("#FEF08A", para.runs[0].highlightHex)

        val tbl = parsed.blocks[1] as WordBlock.Table
        assertEquals(2, tbl.richRows[0][0].colSpan)
        assertEquals("#DBEAFE", tbl.richRows[0][0].fillHex)

        val html = RichOfficeHtmlRenderer.renderWordHtml(
            doc = parsed,
            a4PageMode = true,
            darkCanvas = false,
            sepiaCanvas = false,
            fontSizeSp = 15f,
            searchQuery = "quan trọng"
        )
        assertTrue(html.contains("text-align:justify"))
        assertTrue(html.contains("color:#E11D48"))
        assertTrue(html.contains("colspan=\"2\""))
        assertTrue(html.contains("background:#DBEAFE"))
        assertTrue(html.contains("<mark class=\"dc-hit\">quan trọng</mark>"))
    }

    @Test
    fun richExcelParserAndRenderer_preservesStylesColWidthsMergesAndNegativeNumbers() {
        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <fonts count="2">
                <font/>
                <font><b/><color rgb="FF065F46"/></font>
              </fonts>
              <fills count="3">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
                <fill><patternFill patternType="solid"><fgColor rgb="FFD1FAE5"/></patternFill></fill>
              </fills>
              <cellXfs count="2">
                <xf fontId="0" fillId="0"/>
                <xf fontId="1" fillId="2"><alignment horizontal="center"/></xf>
              </cellXfs>
            </styleSheet>
        """.trimIndent()
        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <cols><col min="1" max="1" width="24"/></cols>
              <sheetData>
                <row r="1">
                  <c r="A1" t="inlineStr" s="1"><is><t>BÁO CÁO</t></is></c>
                </row>
                <row r="2">
                  <c r="A2" t="inlineStr"><is><t>Miền Trung</t></is></c>
                  <c r="B2"><v>-3.5</v></c>
                </row>
              </sheetData>
              <mergeCells count="1"><mergeCell ref="A1:B1"/></mergeCells>
            </worksheet>
        """.trimIndent()
        val zip = createZip(
            mapOf(
                "xl/styles.xml" to stylesXml.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet1.xml" to sheetXml.toByteArray(Charsets.UTF_8)
            )
        )
        val parsed = SpreadsheetParser.parseXlsx(ByteArrayInputStream(zip), "report.xlsx", zip.size.toLong())
        val sheet = parsed.sheets[0]
        assertEquals(1, sheet.merges.size)
        assertEquals(24f, sheet.colWidthsChars[0], 0.1f)

        val html = RichOfficeHtmlRenderer.renderSpreadsheetHtml(sheet, darkCanvas = false, freezeHeader = true, searchQuery = "")
        assertTrue(html.contains("colspan=\"2\""))
        assertTrue(html.contains("background:#D1FAE5"))
        assertTrue(html.contains("class=\"num neg\""))
    }

    @Test
    fun richPptxParserAndRenderer_preservesSlideAspectRatioBgAndPositionedElements() {
        val presXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
              <p:sldSz cx="12192000" cy="6858000"/>
            </p:presentation>
        """.trimIndent()
        val slideXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:bg><p:bgPr><a:solidFill><a:srgbClr val="0F2354"/></a:solidFill></p:bgPr></p:bg>
                <p:spTree>
                  <p:sp>
                    <p:spPr>
                      <a:xfrm><a:off x="1219200" y="685800"/><a:ext cx="6096000" cy="1371600"/></a:xfrm>
                    </p:spPr>
                    <p:txBody><a:p><a:r><a:rPr sz="2800" b="1"><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill></a:rPr><a:t>Tiêu đề 16:9</a:t></a:r></a:p></p:txBody>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent()
        val zip = createZip(
            mapOf(
                "ppt/presentation.xml" to presXml.toByteArray(Charsets.UTF_8),
                "ppt/slides/slide1.xml" to slideXml.toByteArray(Charsets.UTF_8)
            )
        )
        val parsed = PptxParser.parse(ByteArrayInputStream(zip), "deck.pptx", zip.size.toLong())
        val slide = parsed.slides[0]
        assertEquals(16f / 9f, slide.aspectRatio, 0.02f)
        assertEquals("#0F2354", slide.backgroundHex)
        assertEquals(1, slide.elements.size)
        assertTrue(RichOfficeHtmlRenderer.isDarkHex("#0F2354"))

        val html = RichOfficeHtmlRenderer.renderSlideHtml(slide, parsed.media, darkStage = true)
        assertTrue(html.contains("background:#0F2354"))
        assertTrue(html.contains("left:96px"))
        assertTrue(html.contains("Tiêu đề 16:9"))
    }
}
