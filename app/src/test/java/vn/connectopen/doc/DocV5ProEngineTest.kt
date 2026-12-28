package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.CustomFontEntry
import vn.connectopen.doc.data.CustomFontManager
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.DocHeading
import vn.connectopen.doc.data.DocxParser
import vn.connectopen.doc.data.EpubChapter
import vn.connectopen.doc.data.ExtraFormatParsers
import vn.connectopen.doc.data.GitHubUpdateChecker
import vn.connectopen.doc.data.LibraryFilter
import vn.connectopen.doc.data.LibrarySortHelper
import vn.connectopen.doc.data.LibrarySortOption
import vn.connectopen.doc.data.OdtRtfParser
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.PptxParser
import vn.connectopen.doc.data.PresentationSlide
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.ReaderOutlineHelper
import vn.connectopen.doc.data.ReaderOutlineKind
import vn.connectopen.doc.data.RecentDocEntry
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.data.RichStructuredHtmlRenderer
import vn.connectopen.doc.data.ScrollChromeGuard
import vn.connectopen.doc.data.SpreadsheetParser
import vn.connectopen.doc.data.SpreadsheetSheet
import vn.connectopen.doc.data.StorageDeleteHelper
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.data.WebViewPdfExporter
import vn.connectopen.doc.data.WordAlign
import vn.connectopen.doc.data.WordBlock
import vn.connectopen.doc.data.WordRun
import vn.connectopen.doc.data.XmlHelper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocV5ProEngineTest {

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
    fun formatDetection_supportsOdtRtfXlsOdsAndMatchesLibraryFilters() {
        assertEquals(DocFormat.ODT, TextNormalizeUtils.detectFormat("cong-van.odt", null))
        assertEquals(DocFormat.RTF, TextNormalizeUtils.detectFormat("phieu.rtf", null))
        assertEquals(DocFormat.XLS, TextNormalizeUtils.detectFormat("bang-luong-97.xls", null))
        assertEquals(DocFormat.ODS, TextNormalizeUtils.detectFormat("thong-ke.ods", null))

        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.ODT, LibraryFilter.WORD))
        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.RTF, LibraryFilter.WORD))
        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.XLS, LibraryFilter.EXCEL))
        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.ODS, LibraryFilter.EXCEL))
    }

    @Test
    fun wordParserAndRenderer_detectsBorderlessAdminTableIndentAndZeroBase64MediaStream() {
        val docXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
                        xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:body>
                <w:tbl>
                  <w:tblPr>
                    <w:tblW w:w="9746" w:type="dxa"/>
                    <w:tblInd w:w="5637" w:type="dxa"/>
                  </w:tblPr>
                  <w:tr>
                    <w:tc><w:tcPr><w:tcBorders/></w:tcPr><w:p><w:r><w:t>T/M CHI BỘ</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
                <w:p>
                  <w:r>
                    <w:drawing><a:blip r:embed="rIdImg1"/></w:drawing>
                  </w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val relsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rIdImg1" Target="media/photo1.jpeg"/>
            </Relationships>
        """.trimIndent()
        val zip = createZip(
            mapOf(
                "word/document.xml" to docXml.toByteArray(Charsets.UTF_8),
                "word/_rels/document.xml.rels" to relsXml.toByteArray(Charsets.UTF_8),
                "word/media/photo1.jpeg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
            )
        )
        val parsed = DocxParser.parse(ByteArrayInputStream(zip), "chi_uy.docx", zip.size.toLong(), "/tmp/chi_uy.docx")
        val tbl = parsed.blocks[0] as WordBlock.Table
        assertFalse(tbl.hasBorders)
        assertEquals(281.85f, tbl.indentPt, 0.2f)
        assertEquals("/tmp/chi_uy.docx", parsed.sourceFilePath)

        val html = RichOfficeHtmlRenderer.renderWordHtml(parsed, a4PageMode = true, darkCanvas = false, sepiaCanvas = false, fontSizeSp = 15f, searchQuery = "")
        assertTrue(html.contains("table class=\"borderless\""))
        assertTrue(html.contains("margin-left:282pt"))
        assertTrue(html.contains("https://offline.docconnect.local/media/word%2Fmedia%2Fphoto1.jpeg"))
        assertFalse(html.contains("data:image/jpeg;base64"))
    }

    @Test
    fun excelParserV5_resolvesThemeTintNumFmtFormulasBordersWrapAndLargeRows() {
        val themeXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <a:themeElements>
                <a:clrScheme name="Office">
                  <a:dk1><a:srgbClr val="000000"/></a:dk1>
                  <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                  <a:dk2><a:srgbClr val="1F497D"/></a:dk2>
                  <a:lt2><a:srgbClr val="EEECE1"/></a:lt2>
                  <a:accent1><a:srgbClr val="0055CC"/></a:accent1>
                </a:clrScheme>
              </a:themeElements>
            </a:theme>
        """.trimIndent()
        val stylesXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <numFmts count="2">
                <numFmt numFmtId="164" formatCode="#,##0 &quot;₫&quot;"/>
                <numFmt numFmtId="165" formatCode="0.0%"/>
              </numFmts>
              <fonts count="2">
                <font><sz val="11"/></font>
                <font><b/><sz val="12"/><color theme="0"/></font>
              </fonts>
              <fills count="3">
                <fill><patternFill patternType="none"/></fill>
                <fill><patternFill patternType="gray125"/></fill>
                <fill><patternFill patternType="solid"><fgColor theme="4" tint="0.4"/></patternFill></fill>
              </fills>
              <borders count="2">
                <border/>
                <border><bottom style="medium"><color rgb="FF0F172A"/></bottom></border>
              </borders>
              <cellXfs count="4">
                <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                <xf numFmtId="0" fontId="1" fillId="2" borderId="1"><alignment horizontal="center" wrapText="1"/></xf>
                <xf numFmtId="164" fontId="0" fillId="0" borderId="0"/>
                <xf numFmtId="165" fontId="0" fillId="0" borderId="0"/>
              </cellXfs>
            </styleSheet>
        """.trimIndent()

        val rowsXml = buildString {
            append("""<row r="1" ht="28"><c r="A1" t="inlineStr" s="1"><is><t>TỔNG THU</t></is></c><c r="B1" t="inlineStr" s="1"><is><t>TỶ LỆ</t></is></c></row>""")
            append("""<row r="2"><c r="A2" s="2"><f>SUM(A3:A10)</f><v>483029540</v></c><c r="B2" s="3"><v>0.125</v></c></row>""")
            for (r in 3..520) {
                append("""<row r="$r"><c r="A$r"><v>$r</v></c></row>""")
            }
        }
        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>$rowsXml</sheetData>
            </worksheet>
        """.trimIndent()

        val zip = createZip(
            mapOf(
                "xl/theme/theme1.xml" to themeXml.toByteArray(Charsets.UTF_8),
                "xl/styles.xml" to stylesXml.toByteArray(Charsets.UTF_8),
                "xl/worksheets/sheet1.xml" to sheetXml.toByteArray(Charsets.UTF_8)
            )
        )
        val doc = SpreadsheetParser.parseXlsx(ByteArrayInputStream(zip), "tai_chinh.xlsx", zip.size.toLong())
        val sheet = doc.sheets[0]
        assertEquals(520, sheet.rows.size)
        assertEquals("483,029,540 ₫", sheet.rows[1][0])
        assertEquals("12.5%", sheet.rows[1][1])
        assertEquals("=SUM(A3:A10)", sheet.formulas[SpreadsheetSheet.cellKey(1, 0)])

        val headerStyle = sheet.cellStyles[SpreadsheetSheet.cellKey(0, 0)]
        assertNotNull(headerStyle)
        assertNotNull(headerStyle?.fillHex) // resolved from theme=4 + tint=0.4!
        assertTrue(headerStyle?.wrapText == true)
        assertEquals("1.5px solid #0F172A", headerStyle?.borderBottom)

        val html = RichOfficeHtmlRenderer.renderSpreadsheetHtml(sheet, darkCanvas = false, freezeHeader = true, searchQuery = "")
        assertTrue(html.contains("483,029,540 ₫"))
        assertTrue(html.contains("=SUM(A3:A10)"))
        assertTrue(html.contains("class=\"deferred\""))
        assertTrue(html.contains("showMoreRows()"))
    }

    @Test
    fun pptxParserV5_inheritsSlideLayoutPlaceholderBoundsThemeGradientAndRendersSlideTables() {
        val themeXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <a:themeElements>
                <a:clrScheme name="Connect">
                  <a:dk1><a:srgbClr val="0F172A"/></a:dk1>
                  <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                  <a:dk2><a:srgbClr val="1E3A8A"/></a:dk2>
                  <a:lt2><a:srgbClr val="F8FAFC"/></a:lt2>
                  <a:accent1><a:srgbClr val="004BE5"/></a:accent1>
                </a:clrScheme>
              </a:themeElements>
            </a:theme>
        """.trimIndent()
        val masterXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sldMaster xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                         xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:bg><p:bgPr><a:gradFill><a:gsLst><a:gs pos="0"><a:schemeClr val="dk2"/></a:gs><a:gs pos="100000"><a:schemeClr val="accent1"/></a:gs></a:gsLst><a:lin ang="2700000"/></a:gradFill></p:bgPr></p:bg>
                <p:spTree/>
              </p:cSld>
            </p:sldMaster>
        """.trimIndent()
        val layoutXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sldLayout xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                         xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                    <p:spPr><a:xfrm><a:off x="609600" y="342900"/><a:ext cx="10972800" cy="1028700"/></a:xfrm></p:spPr>
                  </p:sp>
                </p:spTree>
              </p:cSld>
            </p:sldLayout>
        """.trimIndent()
        val layoutRels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="../slideMasters/slideMaster1.xml"/>
            </Relationships>
        """.trimIndent()
        // Note: Slide 1 title shape has NO <a:xfrm> — it MUST inherit bounds from slideLayout1.xml!
        val slide1Xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                   xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
              <p:cSld>
                <p:spTree>
                  <p:sp>
                    <p:nvSpPr><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                    <p:spPr/>
                    <p:txBody><a:p><a:r><a:rPr b="1"><a:schemeClr val="lt1"/></a:rPr><a:t>Kế thừa Layout thành công</a:t></a:r></a:p></p:txBody>
                  </p:sp>
                  <p:graphicFrame>
                    <p:xfrm><a:off x="609600" y="1800000"/><a:ext cx="9000000" cy="2400000"/></p:xfrm>
                    <a:graphic><a:graphicData><a:tbl>
                      <a:tr><a:tc><a:txBody><a:p><a:r><a:t>Chỉ tiêu</a:t></a:r></a:p></a:txBody></a:tc><a:tc><a:txBody><a:p><a:r><a:t>Giá trị</a:t></a:r></a:p></a:txBody></a:tc></a:tr>
                      <a:tr><a:tc><a:txBody><a:p><a:r><a:t>Doanh thu</a:t></a:r></a:p></a:txBody></a:tc><a:tc><a:txBody><a:p><a:r><a:t>483 triệu</a:t></a:r></a:p></a:txBody></a:tc></a:tr>
                    </a:tbl></a:graphicData></a:graphic>
                  </p:graphicFrame>
                </p:spTree>
              </p:cSld>
            </p:sld>
        """.trimIndent()
        val slide1Rels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="../slideLayouts/slideLayout1.xml"/>
            </Relationships>
        """.trimIndent()

        val zip = createZip(
            mapOf(
                "ppt/theme/theme1.xml" to themeXml.toByteArray(Charsets.UTF_8),
                "ppt/slideMasters/slideMaster1.xml" to masterXml.toByteArray(Charsets.UTF_8),
                "ppt/slideLayouts/slideLayout1.xml" to layoutXml.toByteArray(Charsets.UTF_8),
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to layoutRels.toByteArray(Charsets.UTF_8),
                "ppt/slides/slide1.xml" to slide1Xml.toByteArray(Charsets.UTF_8),
                "ppt/slides/_rels/slide1.xml.rels" to slide1Rels.toByteArray(Charsets.UTF_8)
            )
        )
        val parsed = PptxParser.parse(ByteArrayInputStream(zip), "master_deck.pptx", zip.size.toLong())
        val slide = parsed.slides[0]
        assertTrue(slide.backgroundGradientCss?.contains("linear-gradient") == true)
        assertEquals(2, slide.elements.size) // inherited title + table
        assertEquals(2, slide.elements[1].tableRows.size)

        val html = RichOfficeHtmlRenderer.renderSlideHtml(slide, parsed.media, darkStage = false)
        assertTrue(html.contains("Kế thừa Layout thành công"))
        assertTrue(html.contains("<table>"))
        assertTrue(html.contains("483 triệu"))
        assertTrue(html.contains("linear-gradient"))
    }

    @Test
    fun odtAndRtfParsers_decodeVietnameseUnicodeFormattingAndTables() {
        val odtContent = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-content
                xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
                xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
                xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
              <office:automatic-styles>
                <style:style style:name="P1"><style:paragraph-properties fo:text-align="center"/></style:style>
                <style:style style:name="T1"><style:text-properties fo:font-weight="bold"/></style:style>
              </office:automatic-styles>
              <office:body><office:text>
                <text:h text:outline-level="1" text:style-name="P1"><text:span text:style-name="T1">CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</text:span></text:h>
                <table:table><table:table-row><table:table-cell><text:p>Ô 1</text:p></table:table-cell><table:table-cell><text:p>Ô 2</text:p></table:table-cell></table:table-row></table:table>
              </office:text></office:body>
            </office:document-content>
        """.trimIndent()
        val odtZip = createZip(mapOf("content.xml" to odtContent.toByteArray(Charsets.UTF_8)))
        val odtDoc = OdtRtfParser.parseOdt(ByteArrayInputStream(odtZip), "mau.odt", odtZip.size.toLong())
        assertEquals(DocFormat.ODT, odtDoc.format)
        val odtH1 = odtDoc.blocks[0] as WordBlock.Paragraph
        assertEquals(WordAlign.CENTER, odtH1.align)
        assertTrue(odtH1.runs[0].bold)
        assertEquals(1, odtDoc.outline.size)
        val odtTbl = odtDoc.blocks[1] as WordBlock.Table
        assertEquals(listOf("Ô 1", "Ô 2"), odtTbl.rows[0])

        val rtfRaw = """{\rtf1\ansi{\fonttbl{\f0 Times New Roman;}}\qc\b C\u7897?ng h\u242?a Vi\u7879?t Nam\b0\par\ql N\u7897?i dung chi ti\u7871?t\par}"""
        val rtfDoc = OdtRtfParser.parseRtf(ByteArrayInputStream(rtfRaw.toByteArray(Charsets.ISO_8859_1)), "mau.rtf", rtfRaw.length.toLong())
        assertEquals(DocFormat.RTF, rtfDoc.format)
        val rtfP0 = rtfDoc.blocks[0] as WordBlock.Paragraph
        assertEquals(WordAlign.CENTER, rtfP0.align)
        assertEquals("Cộng hòa Việt Nam", rtfP0.plainText)
        assertTrue(rtfP0.runs[0].bold)
        assertEquals("Nội dung chi tiết", (rtfDoc.blocks[1] as WordBlock.Paragraph).plainText)
    }

    @Test
    fun customFontManager_parsesBinarySfntNameTableValidatesMagicAndEmitsTier1Css() {
        // Synthesize minimal valid TrueType SFNT binary containing a 'name' table (Family="VNI-Times", Sub="Bold Italic")
        val familyBytes = "VNI-Times".toByteArray(Charsets.UTF_16BE)
        val subBytes = "Bold Italic".toByteArray(Charsets.UTF_16BE)
        val nameTableOffset = 28 // 12-byte offset table + 16-byte single directory entry
        val stringOffset = 6 + 2 * 12 // header + 2 NameRecords
        val nameTableLen = stringOffset + familyBytes.size + subBytes.size
        val buf = ByteBuffer.allocate(nameTableOffset + nameTableLen).order(ByteOrder.BIG_ENDIAN)
        // SFNT header (TrueType 0x00010000, numTables=1)
        buf.putInt(0x00010000)
        buf.putShort(1); buf.putShort(16); buf.putShort(0); buf.putShort(0)
        // Directory entry for 'name'
        buf.put("name".toByteArray(Charsets.US_ASCII))
        buf.putInt(0) // checksum
        buf.putInt(nameTableOffset)
        buf.putInt(nameTableLen)
        // Name table header (format=0, count=2, stringOffset)
        buf.putShort(0); buf.putShort(2); buf.putShort(stringOffset.toShort())
        // Record 1: platformID=3 (Windows), enc=1, lang=0x0409, nameID=1 (Family)
        buf.putShort(3); buf.putShort(1); buf.putShort(0x0409); buf.putShort(1)
        buf.putShort(familyBytes.size.toShort()); buf.putShort(0)
        // Record 2: platformID=3, enc=1, lang=0x0409, nameID=2 (Subfamily)
        buf.putShort(3); buf.putShort(1); buf.putShort(0x0409); buf.putShort(2)
        buf.putShort(subBytes.size.toShort()); buf.putShort(familyBytes.size.toShort())
        buf.put(familyBytes)
        buf.put(subBytes)
        val ttfBytes = buf.array()

        assertTrue(CustomFontManager.hasValidFontMagic(ttfBytes))
        assertFalse(CustomFontManager.hasValidFontMagic("not a font file".toByteArray()))

        val meta = CustomFontManager.inspectFontMetadata(ttfBytes, "unknown_file.ttf")
        assertEquals("VNI-Times", meta.familyName)
        assertEquals(700, meta.weight)
        assertTrue(meta.isItalic)

        val fallbackMeta = CustomFontManager.inferFromFileName("timesbd.ttf")
        assertEquals("Times New Roman", fallbackMeta.familyName)
        assertEquals(700, fallbackMeta.weight)

        val css = CustomFontManager.buildCustomFontsCss(
            listOf(CustomFontEntry("VNI Times.ttf", "VNI-Times", 700, true, 120_000L))
        )
        assertTrue(css.contains("font-family: 'VNI-Times'"))
        assertTrue(css.contains("font-weight: 700"))
        assertTrue(css.contains("font-style: italic"))
        assertTrue(css.contains("https://offline.docconnect.local/user-fonts/VNI%20Times.ttf"))

        val sampleDoc = ParsedDocument.WordDocument(
            title = "test.odt",
            sizeBytes = 100L,
            blocks = listOf(WordBlock.Paragraph(listOf(WordRun("Xin chào")))),
            outline = emptyList(),
            media = emptyMap()
        )
        val sysHtml = RichOfficeHtmlRenderer.renderWordHtml(
            sampleDoc, a4PageMode = false, darkCanvas = false, sepiaCanvas = false,
            fontSizeSp = 15f, searchQuery = "", fontPreset = ReaderFontPreset.SYSTEM_ANDROID
        )
        assertTrue(sysHtml.contains("user-fonts/custom.css"))
        assertTrue(sysHtml.contains("system-ui"))
    }

    @Test
    fun scrollChromeGuard_preventsOscillationCooldownOverscrollAndShortDocFlicker() {
        val guard = ScrollChromeGuard(hideThresholdPx = 100, showThresholdPx = 80, topShowZonePx = 20, cooldownMs = 400L)

        // 1) Short document barely scrollable: must NEVER flicker hide
        assertEquals(ScrollChromeGuard.Decision.NONE, guard.onScroll(scrollY = 120, maxScrollY = 140, nowMs = 1000L))

        // 2) Normal scrollable doc: small wobble (< 100px) must NOT toggle
        guard.reset(0)
        assertEquals(ScrollChromeGuard.Decision.NONE, guard.onScroll(scrollY = 40, maxScrollY = 2500, nowMs = 1000L))
        assertEquals(ScrollChromeGuard.Decision.NONE, guard.onScroll(scrollY = 85, maxScrollY = 2500, nowMs = 1050L))

        // 3) Deliberate swipe-up crossing hideThresholdPx -> HIDE_CHROME once
        assertEquals(ScrollChromeGuard.Decision.HIDE_CHROME, guard.onScroll(scrollY = 130, maxScrollY = 2500, nowMs = 1100L))

        // 4) Immediate bounce/clamp inside 400ms cooldown -> MUST be ignored (zero oscillation!)
        assertEquals(ScrollChromeGuard.Decision.NONE, guard.onScroll(scrollY = 30, maxScrollY = 2500, nowMs = 1250L))

        // 5) Bottom-edge overscroll rebound after cooldown -> MUST be ignored
        assertEquals(ScrollChromeGuard.Decision.NONE, guard.onScroll(scrollY = 2500, maxScrollY = 2500, nowMs = 1800L))
        assertEquals(ScrollChromeGuard.Decision.NONE, guard.onScroll(scrollY = 2470, maxScrollY = 2500, nowMs = 1900L))

        // 6) Deliberate downward swipe (scrollY decreasing by >= 80px) after cooldown -> SHOW_CHROME
        assertEquals(ScrollChromeGuard.Decision.SHOW_CHROME, guard.onScroll(scrollY = 2350, maxScrollY = 2500, nowMs = 2000L))

        // 7) Returning to top zone restores chrome cleanly
        assertEquals(ScrollChromeGuard.Decision.HIDE_CHROME, guard.onScroll(scrollY = 2500, maxScrollY = 2500, nowMs = 2600L))
        assertEquals(ScrollChromeGuard.Decision.SHOW_CHROME, guard.onScroll(scrollY = 8, maxScrollY = 2500, nowMs = 2700L))
    }

    @Test
    fun spreadsheetV52_preservesOriginalFontsSpillIntoEmptyCellsAndPrintHtml() {
        val xlsxBytes = createZip(
            mapOf(
                "xl/workbook.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="DuToan" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                """.trimIndent().toByteArray(),
                "xl/_rels/workbook.xml.rels" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                """.trimIndent().toByteArray(),
                "xl/styles.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <fonts count="2">
                        <font><sz val="12"/><name val="Times New Roman"/></font>
                        <font><b/><sz val="14"/><name val="Arial"/><color rgb="FF1D4ED8"/></font>
                      </fonts>
                      <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
                      <borders count="2">
                        <border><left/><right/><top/><bottom/></border>
                        <border><left style="thin"/><right style="thin"/><top style="thin"/><bottom style="thin"/></border>
                      </borders>
                      <cellXfs count="2">
                        <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                        <xf numFmtId="0" fontId="1" fillId="0" borderId="1"/>
                      </cellXfs>
                    </styleSheet>
                """.trimIndent().toByteArray(),
                "xl/worksheets/sheet1.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <cols><col min="1" max="1" width="14"/><col min="2" max="2" width="12"/></cols>
                      <sheetData>
                        <row r="1">
                          <c r="A1" t="inlineStr" s="1"><is><t>BẢNG TỔNG HỢP KINH PHÍ THỰC HIỆN NĂM 2026</t></is></c>
                          <c r="B1" t="inlineStr"><is><t></t></is></c>
                        </row>
                        <row r="2">
                          <c r="A2" t="inlineStr" s="0"><is><t>Hạng mục 1</t></is></c>
                          <c r="B2"><v>500000</v></c>
                        </row>
                      </sheetData>
                    </worksheet>
                """.trimIndent().toByteArray()
            )
        )

        val parsed = SpreadsheetParser.parseXlsx(ByteArrayInputStream(xlsxBytes), "DuToan.xlsx", xlsxBytes.size.toLong())
        val sheet = parsed.sheets.single()
        assertEquals("Times New Roman", sheet.defaultFontFamily)
        assertTrue(sheet.hasExplicitStyles)
        val a1Style = sheet.cellStyles[SpreadsheetSheet.cellKey(0, 0)]
        assertNotNull(a1Style)
        assertEquals("Arial", a1Style?.fontFamily)
        assertEquals(14f, a1Style?.fontSizePt)

        val html = RichOfficeHtmlRenderer.renderSpreadsheetHtml(sheet, darkCanvas = false, freezeHeader = true, searchQuery = "")
        assertTrue(html.contains("'Times New Roman', 'Tinos'"))
        assertTrue(html.contains("font-family:'Arial'"))
        assertTrue(html.contains("class=\"spill\""))
        assertTrue(html.contains("font-size:14.0pt"))

        val printHtml = RichOfficeHtmlRenderer.renderSpreadsheetPrintHtml(parsed)
        assertTrue(printHtml.contains("@page { size: A4 landscape"))
        assertTrue(printHtml.contains("onPrintReady"))
        assertTrue(printHtml.contains("BẢNG TỔNG HỢP KINH PHÍ"))
    }

    @Test
    fun pptxV52_preservesThemeFontSchemeMixedRunsBodyPrVerticalAlignAndAllSlidesPrintHtml() {
        val pptxBytes = createZip(
            mapOf(
                "ppt/presentation.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                                    xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <p:sldIdLst><p:sldId id="256" r:id="rId1"/></p:sldIdLst>
                      <p:sldSz cx="12192000" cy="6858000"/>
                    </p:presentation>
                """.trimIndent().toByteArray(),
                "ppt/_rels/presentation.xml.rels" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
                    </Relationships>
                """.trimIndent().toByteArray(),
                "ppt/theme/theme1.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <a:themeElements>
                        <a:clrScheme name="Office">
                          <a:dk1><a:srgbClr val="111827"/></a:dk1>
                          <a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
                          <a:accent1><a:srgbClr val="004BE5"/></a:accent1>
                        </a:clrScheme>
                        <a:fontScheme name="VN">
                          <a:majorFont><a:latin typeface="Times New Roman"/></a:majorFont>
                          <a:minorFont><a:latin typeface="Arial"/></a:minorFont>
                        </a:fontScheme>
                      </a:themeElements>
                    </a:theme>
                """.trimIndent().toByteArray(),
                "ppt/slides/slide1.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main"
                           xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
                      <p:cSld>
                        <p:spTree>
                          <p:sp>
                            <p:nvSpPr><p:cNvPr id="2" name="Box"/><p:cNvSpPr/><p:nvPr><p:ph type="title"/></p:nvPr></p:nvSpPr>
                            <p:spPr>
                              <a:xfrm><a:off x="600000" y="500000"/><a:ext cx="10900000" cy="1800000"/></a:xfrm>
                            </p:spPr>
                            <p:txBody>
                              <a:bodyPr anchor="ctr" lIns="127000" rIns="127000" tIns="63500" bIns="63500"/>
                              <a:p>
                                <a:pPr algn="ctr"><a:lnSpc><a:spcPct val="130000"/></a:lnSpc></a:pPr>
                                <a:r><a:rPr b="1" sz="3200"><a:latin typeface="+mj-lt"/><a:solidFill><a:schemeClr val="accent1"/></a:solidFill></a:rPr><a:t>Báo cáo </a:t></a:r>
                                <a:r><a:rPr b="0" i="1" sz="2400"><a:latin typeface="+mn-lt"/></a:rPr><a:t>Tổng kết 2026</a:t></a:r>
                              </a:p>
                            </p:txBody>
                          </p:sp>
                        </p:spTree>
                      </p:cSld>
                    </p:sld>
                """.trimIndent().toByteArray()
            )
        )

        val pres = PptxParser.parse(ByteArrayInputStream(pptxBytes), "Report.pptx", pptxBytes.size.toLong())
        val slide = pres.slides.single()
        val el = slide.elements.single()
        assertEquals("center", el.vAlign)
        val p = el.paragraphs.single()
        assertEquals(2, p.runs.size)
        assertEquals("Times New Roman", p.runs[0].fontFamily)
        assertTrue(p.runs[0].bold)
        assertEquals("#004BE5", p.runs[0].colorHex)
        assertEquals("Arial", p.runs[1].fontFamily)
        assertFalse(p.runs[1].bold)
        assertTrue(p.runs[1].italic)
        assertEquals(1.3f, p.lineSpacingMult ?: 0f, 0.01f)

        val printHtml = RichOfficeHtmlRenderer.renderPresentationPrintHtml(pres)
        assertTrue(printHtml.contains("class=\"slide-page\""))
        assertTrue(printHtml.contains("justify-content:center"))
        assertTrue(printHtml.contains("font-family:'Times New Roman', 'Tinos'"))
        assertTrue(printHtml.contains("font-family:'Arial'"))
        assertTrue(printHtml.contains("onPrintReady"))
    }

    @Test
    fun spreadsheetV53_googleSheetsWidthsHyperlinksFrozenPanesAndExplicitTableWidth() {
        val xlsxBytes = createZip(
            mapOf(
                "xl/workbook.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="SuKien70" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                """.trimIndent().toByteArray(),
                "xl/_rels/workbook.xml.rels" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                """.trimIndent().toByteArray(),
                "xl/worksheets/_rels/sheet1.xml.rels" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rLink1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink" Target="https://iuh.edu.vn/bai-viet-70-nam" TargetMode="External"/>
                    </Relationships>
                """.trimIndent().toByteArray(),
                "xl/styles.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                      <fonts count="2">
                        <font><sz val="11"/><name val="Arial"/></font>
                        <font><b/><sz val="13"/><name val="Arial"/></font>
                      </fonts>
                      <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>
                      <borders count="1"><border><left/><right/><top/><bottom/></border></borders>
                      <cellXfs count="3">
                        <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
                        <xf numFmtId="0" fontId="1" fillId="0" borderId="0"/>
                        <xf numFmtId="0" fontId="0" fillId="0" borderId="0" applyAlignment="1"><alignment wrapText="1" vertical="top"/></xf>
                      </cellXfs>
                    </styleSheet>
                """.trimIndent().toByteArray(),
                "xl/worksheets/sheet1.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                               xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheetViews>
                        <sheetView workbookViewId="0">
                          <pane ySplit="3" xSplit="1" topLeftCell="B4" activePane="bottomRight" state="frozen"/>
                        </sheetView>
                      </sheetViews>
                      <sheetData>
                        <row r="1">
                          <c r="A1" t="inlineStr" s="1"><is><t>Phương án đề xuất: 7 nhóm hoạt động IUH 70 năm hướng tới hội nhập quốc tế</t></is></c>
                        </row>
                        <row r="3">
                          <c r="A3" t="inlineStr" s="1"><is><t>Nhóm chủ đề</t></is></c>
                          <c r="B3" t="inlineStr" s="1"><is><t>Nội dung tập hợp</t></is></c>
                          <c r="C3" t="inlineStr" s="1"><is><t>Link bài</t></is></c>
                          <c r="D3" t="inlineStr" s="1"><is><t>Link hình</t></is></c>
                        </row>
                        <row r="4">
                          <c r="A4" t="inlineStr"><is><t>Nhóm 1</t></is></c>
                          <c r="B4" t="inlineStr" s="2"><is><t>• Hoạt động tri ân, gặp mặt cựu giáo chức, cựu sinh viên tiêu biểu qua các thời kỳ.</t></is></c>
                          <c r="C4" t="inlineStr"><is><t>Xem bài viết</t></is></c>
                          <c r="D4" t="inlineStr"><is><t>https://iuh.edu.vn/gallery/anh1.jpg</t></is></c>
                        </row>
                      </sheetData>
                      <hyperlinks>
                        <hyperlink ref="C4" r:id="rLink1"/>
                      </hyperlinks>
                    </worksheet>
                """.trimIndent().toByteArray()
            )
        )

        val extRels = XmlHelper.parseExternalRelationships(null)
        assertTrue(extRels.isEmpty())

        val parsed = SpreadsheetParser.parseXlsx(ByteArrayInputStream(xlsxBytes), "SuKien70.xlsx", xlsxBytes.size.toLong())
        val sheet = parsed.sheets.single()
        assertEquals(3, sheet.frozenRows)
        assertEquals(1, sheet.frozenCols)
        assertEquals("https://iuh.edu.vn/bai-viet-70-nam", sheet.hyperlinks[SpreadsheetSheet.cellKey(3, 2)])

        val widths = RichOfficeHtmlRenderer.computeColumnWidthsPx(sheet, listOf(0, 1, 2, 3), emptyMap(), emptySet())
        // Banner in A1 must NOT bloat Col A past ~135px, while Col B prose gets generous readable width >= 220px!
        assertTrue("Expected Col A <= 160px, was ${widths[0]}", (widths[0] ?: 999) <= 160)
        assertTrue("Expected Col B >= 220px, was ${widths[1]}", (widths[1] ?: 0) >= 220)

        val html = RichOfficeHtmlRenderer.renderSpreadsheetHtml(
            sheet = sheet,
            darkCanvas = false,
            freezeHeader = true,
            searchQuery = "",
            topInsetDp = 104
        )
        assertTrue(html.contains("<table id=\"gsTable\" style=\"width:"))
        assertTrue(html.contains("padding: 104px 0 36px 0"))
        assertTrue(html.contains("word-break: normal"))
        assertTrue(html.contains("link-cell"))
        assertTrue(html.contains("onCellSelectedDetail"))
        assertTrue(html.contains("frozen-row"))
    }

    @Test
    fun vectorPdfExporter_buildsCleanPayloadsWithoutRasterFallback() {
        val textDoc = ParsedDocument.PlainTextDocument(
            title = "GhiChu.md",
            format = DocFormat.MARKDOWN,
            sizeBytes = 64L,
            lines = listOf("# Tiêu đề", "Nội dung tiếng Việt"),
            isMarkdown = true
        )
        val payload = WebViewPdfExporter.buildVectorPrintPayload(textDoc, ReaderFontPreset.DOCUMENT_DEFAULT)
        assertTrue(payload is WebViewPdfExporter.VectorPrintPayload.InlineHtml)
        val inline = payload as WebViewPdfExporter.VectorPrintPayload.InlineHtml
        assertFalse(inline.isLandscape)
        assertTrue(inline.html.contains("@page { size: A4 portrait"))
        assertTrue(inline.html.contains("Nội dung tiếng Việt"))
        assertTrue(inline.html.contains("onPrintReady"))
    }

    @Test
    fun githubUpdateChecker_neverPicksPlayApkWhenReleaseApkExists() {
        val json = """
            {
              "tag_name": "v5.2.0",
              "name": "Doc Connect v5.2.0",
              "html_url": "https://github.com/yeusaigon/DocConnect-APK/releases/tag/v5.2.0",
              "assets": [
                {"name": "Doc-Connect_2026-12-27_v5.2.0_play.apk", "browser_download_url": "https://github.com/yeusaigon/DocConnect-APK/releases/download/v5.2.0/Doc-Connect_2026-12-27_v5.2.0_play.apk"},
                {"name": "Doc-Connect_2026-12-27_v5.2.0_release.apk", "browser_download_url": "https://github.com/yeusaigon/DocConnect-APK/releases/download/v5.2.0/Doc-Connect_2026-12-27_v5.2.0_release.apk"}
              ]
            }
        """.trimIndent()
        val info = GitHubUpdateChecker.parseReleaseJson(json)
        assertNotNull(info)
        assertTrue(info!!.apkDownloadUrl!!.endsWith("_release.apk"))

        val html = """
            <a href="/yeusaigon/DocConnect-APK/releases/download/v5.2.0/Doc-Connect_2026-12-27_v5.2.0_play.apk">play</a>
            <a href="/yeusaigon/DocConnect-APK/releases/download/v5.2.0/Doc-Connect_2026-12-27_v5.2.0_release.apk">release</a>
        """.trimIndent()
        val picked = GitHubUpdateChecker.extractApkUrlFromExpandedAssetsHtml(html)
        assertEquals(
            "https://github.com/yeusaigon/DocConnect-APK/releases/download/v5.2.0/Doc-Connect_2026-12-27_v5.2.0_release.apk",
            picked
        )

        val formatted = GitHubUpdateChecker.formatConciseReleaseNotes(
            """
            ## Doc Connect v5.7.1 (Build 15)

            - **Đọc nhanh XML & EPUB:** Tự động hiển thị gọn (ReaderScreen.kt).
            - **Sửa lỗi cuộn ngang:** Mượt mà hơn trên Tablet.

            **SHA-256 (`Doc-Connect_release.apk`):** `abc123`
            """.trimIndent()
        )
        assertFalse(formatted.contains("##"))
        assertFalse(formatted.contains("**"))
        assertFalse(formatted.contains("SHA-256"))
        assertFalse(formatted.contains("ReaderScreen.kt"))
        assertTrue(formatted.contains("• Đọc nhanh XML & EPUB"))
    }

    @Test
    fun readerOutlineHelper_buildsEntriesOnlyWhenDocumentHasNavigableStructure() {
        val wordWithOutline = ParsedDocument.WordDocument(
            title = "BaoCao.docx",
            sizeBytes = 1024L,
            blocks = emptyList(),
            outline = listOf(
                DocHeading("I. Tổng quan", level = 1, blockIndex = 0),
                DocHeading("1.1 Mục tiêu", level = 2, blockIndex = 4)
            ),
            media = emptyMap()
        )
        val wordEmptyOutline = wordWithOutline.copy(outline = emptyList())
        assertTrue(ReaderOutlineHelper.hasNavigableOutline(wordWithOutline))
        assertFalse(ReaderOutlineHelper.hasNavigableOutline(wordEmptyOutline))

        val wordEntries = ReaderOutlineHelper.buildOutlineEntries(wordWithOutline, activeWordHeadingIndex = 1)
        assertEquals(2, wordEntries.size)
        assertEquals(ReaderOutlineKind.HEADING, wordEntries[0].kind)
        assertEquals(1, wordEntries[0].level)
        assertFalse(wordEntries[0].isActive)
        assertTrue(wordEntries[1].isActive)
        assertEquals(2, wordEntries[1].level)

        val singlePagePdf = ParsedDocument.PdfHandle(
            title = "Don.pdf",
            sizeBytes = 500L,
            cacheFilePath = "/tmp/a.pdf",
            renderFilePath = "/tmp/a.pdf",
            pageCount = 1
        )
        assertFalse(ReaderOutlineHelper.hasNavigableOutline(singlePagePdf))
        assertTrue(ReaderOutlineHelper.buildOutlineEntries(singlePagePdf).isEmpty())

        val multiPagePdf = singlePagePdf.copy(pageCount = 4)
        assertTrue(ReaderOutlineHelper.hasNavigableOutline(multiPagePdf))
        val pdfEntries = ReaderOutlineHelper.buildOutlineEntries(multiPagePdf, currentPdfPage = 2)
        assertEquals(4, pdfEntries.size)
        assertEquals("Trang 3", pdfEntries[2].label)
        assertTrue(pdfEntries[2].isActive)

        val singleSheetExcel = ParsedDocument.SpreadsheetDocument(
            title = "Bang.xlsx",
            format = DocFormat.XLSX,
            sizeBytes = 512L,
            sheets = listOf(SpreadsheetSheet(name = "Sheet1", rows = emptyList(), maxColumns = 1))
        )
        assertFalse(ReaderOutlineHelper.hasNavigableOutline(singleSheetExcel))

        val multiSheetExcel = singleSheetExcel.copy(
            sheets = listOf(
                SpreadsheetSheet(name = "TongHop", rows = emptyList(), maxColumns = 1),
                SpreadsheetSheet(name = "ChiTiet", rows = emptyList(), maxColumns = 1)
            )
        )
        assertTrue(ReaderOutlineHelper.hasNavigableOutline(multiSheetExcel))
        val sheetEntries = ReaderOutlineHelper.buildOutlineEntries(multiSheetExcel, activeSheetIndex = 1)
        assertEquals(2, sheetEntries.size)
        assertEquals("ChiTiet", sheetEntries[1].label)
        assertTrue(sheetEntries[1].isActive)

        val slidesDoc = ParsedDocument.PresentationDocument(
            title = "Deck.pptx",
            sizeBytes = 900L,
            slides = listOf(
                PresentationSlide(1, "Mở đầu", emptyList(), emptyList(), emptyList(), ""),
                PresentationSlide(2, "", emptyList(), emptyList(), emptyList(), "")
            ),
            media = emptyMap()
        )
        assertTrue(ReaderOutlineHelper.hasNavigableOutline(slidesDoc))
        val slideEntries = ReaderOutlineHelper.buildOutlineEntries(slidesDoc, currentSlideIndex = 1)
        assertEquals("S1 · Mở đầu", slideEntries[0].label)
        assertEquals("Slide 2", slideEntries[1].label)
        assertTrue(slideEntries[1].isActive)
    }

    @Test
    fun librarySortHelper_sortsByDateNameTypeSizeAndGroupsByFolderWithVietnameseCollator() {
        val docs = listOf(
            RecentDocEntry("1", "u1", "", "Đề án.docx", sourceLabel = "Zalo", format = DocFormat.DOCX, sizeBytes = 400_000L, lastOpenedMillis = 2000L),
            RecentDocEntry("2", "u2", "", "Báo cáo.pdf", sourceLabel = "Documents", format = DocFormat.PDF, sizeBytes = 3_200_000L, lastOpenedMillis = 1000L),
            RecentDocEntry("3", "u3", "", "Bảng tính.xlsx", sourceLabel = "Download", format = DocFormat.XLSX, sizeBytes = 120_000L, lastOpenedMillis = 3000L),
            RecentDocEntry("4", "u4", "", "Ảnh lẻ.txt", sourceLabel = "", format = DocFormat.TEXT, sizeBytes = 50_000L, lastOpenedMillis = 500L),
            RecentDocEntry("5", "u5", "", "Slide họp.pptx", sourceLabel = "Documents", format = DocFormat.PPTX, sizeBytes = 1_500_000L, lastOpenedMillis = 2500L)
        )

        val byDateDesc = LibrarySortHelper.sortDocs(docs, LibrarySortOption.DATE, ascending = false)
        assertEquals(listOf("3", "5", "1", "2", "4"), byDateDesc.map { it.id })

        val byDateAsc = LibrarySortHelper.sortDocs(docs, LibrarySortOption.DATE, ascending = true)
        assertEquals(listOf("4", "2", "1", "5", "3"), byDateAsc.map { it.id })

        val byNameAsc = LibrarySortHelper.sortDocs(docs, LibrarySortOption.NAME, ascending = true)
        assertEquals(listOf("4", "3", "2", "1", "5"), byNameAsc.map { it.id })

        val byTypeAsc = LibrarySortHelper.sortDocs(docs, LibrarySortOption.TYPE, ascending = true)
        assertEquals(listOf(DocFormat.PDF, DocFormat.DOCX, DocFormat.XLSX, DocFormat.PPTX, DocFormat.TEXT), byTypeAsc.map { it.format })

        val bySizeDesc = LibrarySortHelper.sortDocs(docs, LibrarySortOption.SIZE, ascending = false)
        assertEquals(listOf("2", "5", "1", "3", "4"), bySizeDesc.map { it.id })

        val groups = LibrarySortHelper.groupByFolder(docs, ascending = true, unknownFolderLabel = "Tệp lẻ")
        assertEquals(listOf("Documents", "Download", "Zalo", "Tệp lẻ"), groups.map { it.folderLabel })
        assertEquals(listOf("5", "2"), groups[0].docs.map { it.id })
    }

    @Test
    fun storageDeleteHelper_protectsSystemFoldersAndAllowsCustomSubfolders() {
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("Download"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("downloads"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("Documents"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("Zalo"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("Telegram"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("Download/TaiLieu"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder("Tệp lẻ khác"))
        assertTrue(StorageDeleteHelper.isProtectedSystemFolder(""))

        assertFalse(StorageDeleteHelper.isProtectedSystemFolder("Hồ sơ công tác 2026"))
        assertFalse(StorageDeleteHelper.isProtectedSystemFolder("CongVan_IUH"))
    }

    @Test
    fun extraParsers_xmlInvoiceExtractsVnSummaryAndNestedRows() {
        val invoiceXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <HDon>
              <DLHDon>
                <TTChung>
                  <KHMSHDon>1</KHMSHDon>
                  <KHHDon>C26TYY</KHHDon>
                  <SHDon>0000128</SHDon>
                  <NLap>2026-12-28</NLap>
                  <DVTTe>VND</DVTTe>
                </TTChung>
                <NDHDon>
                  <NBan>
                    <Ten>Công ty Phần mềm Connect Open</Ten>
                    <MST>0312345678</MST>
                  </NBan>
                  <TToan>
                    <TgTCThue>1000000</TgTCThue>
                    <TgTThue>100000</TgTThue>
                    <TgTTTBSo>1100000</TgTTTBSo>
                  </TToan>
                </NDHDon>
              </DLHDon>
            </HDon>
        """.trimIndent().toByteArray()

        val doc = ExtraFormatParsers.parseXml(ByteArrayInputStream(invoiceXml), "hoadon.xml", invoiceXml.size.toLong())
        assertEquals(DocFormat.XML, doc.format)
        assertTrue(doc.supportsDualView)
        assertNotNull(doc.summaryTitle)
        assertTrue(doc.summaryBadges.any { it.second.contains("0000128") })
        assertTrue(doc.summaryBadges.any { it.second.contains("1100000") })
        assertTrue(doc.rows.any { it.key.contains("Mã số thuế") && it.value == "0312345678" })
        assertTrue(doc.rows.any { it.key.contains("Số hóa đơn") && it.value == "0000128" })
        assertTrue(doc.prettySource.contains("<SHDon>0000128</SHDon>"))
    }

    @Test
    fun extraParsers_xmlStaysResilientWithEntityDeclaration() {
        val trickyXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE note [ <!ENTITY test "safe"> ]>
            <note><msg>Hello &amp; OK</msg></note>
        """.trimIndent().toByteArray()

        val doc = ExtraFormatParsers.parseXml(ByteArrayInputStream(trickyXml), "note.xml", trickyXml.size.toLong())
        assertEquals(DocFormat.XML, doc.format)
        assertTrue(doc.prettySource.contains("<note>"))
        assertTrue(doc.plainTextLines.any { it.contains("Hello") })
    }

    @Test
    fun extraParsers_jsonFormatsPrettyAndExtractsRows() {
        val json = """{"app":"Doc Connect","version":5.7,"features":["XML","EPUB","EML"],"meta":{"offline":true}}""".toByteArray()
        val doc = ExtraFormatParsers.parseJson(ByteArrayInputStream(json), "config.json", json.size.toLong())
        assertEquals(DocFormat.JSON, doc.format)
        assertTrue(doc.supportsDualView)
        assertTrue(doc.rows.any { it.key == "app" && it.value == "Doc Connect" })
        assertTrue(doc.rows.any { it.key == "offline" && it.value == "true" })
        assertTrue(doc.prettySource.contains("\"app\""))
    }

    @Test
    fun extraParsers_utilityFormatsParseIcsVcfSrtAndYaml() {
        val ics = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            SUMMARY:Họp triển khai Doc Connect v5.7
            DTSTART:20261228T090000
            LOCATION:Phòng A1
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().toByteArray()
        val icsDoc = ExtraFormatParsers.parseCodeOrUtility(ByteArrayInputStream(ics), "meeting.ics", DocFormat.CODE, "ics", ics.size.toLong())
        assertTrue(icsDoc.supportsDualView)
        assertTrue(icsDoc.rows.any { it.value.contains("Doc Connect") })

        val vcf = """
            BEGIN:VCARD
            FN:Nguyễn Văn A
            TEL;TYPE=CELL:0909123456
            EMAIL:nguyenvana@example.com
            END:VCARD
        """.trimIndent().toByteArray()
        val vcfDoc = ExtraFormatParsers.parseCodeOrUtility(ByteArrayInputStream(vcf), "contact.vcf", DocFormat.CODE, "vcf", vcf.size.toLong())
        assertTrue(vcfDoc.rows.any { it.value.contains("0909123456") })

        val srt = """
            1
            00:00:01,000 --> 00:00:04,000
            Xin chào Doc Connect!
        """.trimIndent().toByteArray()
        val srtDoc = ExtraFormatParsers.parseCodeOrUtility(ByteArrayInputStream(srt), "sub.srt", DocFormat.CODE, "srt", srt.size.toLong())
        assertTrue(srtDoc.rows.any { it.value.contains("Xin chào Doc Connect!") })

        val yaml = """
            server:
              host: localhost
              port: 8080
        """.trimIndent().toByteArray()
        val yamlDoc = ExtraFormatParsers.parseCodeOrUtility(ByteArrayInputStream(yaml), "app.yaml", DocFormat.CODE, "yaml", yaml.size.toLong())
        assertTrue(yamlDoc.supportsDualView)
        assertTrue(yamlDoc.rows.any { it.key == "port" && it.value == "8080" })
    }

    @Test
    fun extraParsers_emlDecodesRfc2047SubjectAndHtmlBody() {
        val encodedSubject = "=?UTF-8?B?VGjDtG5nIGLDoW8gaOG7jXA=?=" // "Thông báo họp"
        val eml = """
            From: sender@connectopen.vn
            To: team@connectopen.vn
            Subject: $encodedSubject
            MIME-Version: 1.0
            Content-Type: text/html; charset=UTF-8

            <html><body><p>Nội dung <b>email offline</b></p></body></html>
        """.trimIndent().toByteArray()

        val doc = ExtraFormatParsers.parseEml(ByteArrayInputStream(eml), "thongbao.eml", eml.size.toLong())
        assertEquals(DocFormat.EMAIL, doc.format)
        assertEquals("Thông báo họp", doc.title)
        assertTrue(doc.htmlBody.contains("email offline"))
        assertTrue(doc.headers.any { it.first == "From" || it.first.contains("Gửi") || it.second.contains("sender@connectopen.vn") })
    }

    @Test
    fun extraParsers_epubParsesChaptersMediaAndFeedsThreeBarOutline() {
        val epubBytes = createZip(
            mapOf(
                "mimetype" to "application/epub+zip".toByteArray(),
                "META-INF/container.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                      <rootfiles>
                        <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                      </rootfiles>
                    </container>
                """.trimIndent().toByteArray(),
                "OEBPS/content.opf" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <package xmlns="http://www.idpf.org/2007/opf" version="2.0">
                      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                        <dc:title>Cẩm nang Doc Connect</dc:title>
                        <dc:creator>Connect Open</dc:creator>
                      </metadata>
                      <manifest>
                        <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                        <item id="ch1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/>
                        <item id="ch2" href="text/ch2.xhtml" media-type="application/xhtml+xml"/>
                        <item id="img1" href="images/cover.png" media-type="image/png"/>
                      </manifest>
                      <spine toc="ncx">
                        <itemref idref="ch1"/>
                        <itemref idref="ch2"/>
                      </spine>
                    </package>
                """.trimIndent().toByteArray(),
                "OEBPS/toc.ncx" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
                      <navMap>
                        <navPoint id="p1" playOrder="1"><navLabel><text>Chương 1: Giới thiệu</text></navLabel><content src="text/ch1.xhtml"/></navPoint>
                        <navPoint id="p2" playOrder="2"><navLabel><text>Chương 2: Thực hành</text></navLabel><content src="text/ch2.xhtml"/></navPoint>
                      </navMap>
                    </ncx>
                """.trimIndent().toByteArray(),
                "OEBPS/text/ch1.xhtml" to """
                    <html><body><h1>Chương 1</h1><img src="../images/cover.png"/><p>Đoạn mở đầu.</p></body></html>
                """.trimIndent().toByteArray(),
                "OEBPS/text/ch2.xhtml" to """
                    <html><body><h1>Chương 2</h1><p>Đoạn tiếp theo.</p></body></html>
                """.trimIndent().toByteArray(),
                "OEBPS/images/cover.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
            )
        )

        val doc = ExtraFormatParsers.parseEpub(ByteArrayInputStream(epubBytes), "fallback.epub", epubBytes.size.toLong())
        assertEquals("Cẩm nang Doc Connect", doc.title)
        assertEquals("Connect Open", doc.author)
        assertEquals(2, doc.chapters.size)
        assertTrue(doc.chapters[0].title.contains("Giới thiệu"))
        assertTrue(doc.chapters[0].htmlBody.contains("/media/"))
        assertTrue(doc.media.containsKey("OEBPS/images/cover.png"))

        assertTrue(ReaderOutlineHelper.hasNavigableOutline(doc))
        val outline = ReaderOutlineHelper.buildOutlineEntries(doc = doc, currentEpubChapterIndex = 1)
        assertEquals(2, outline.size)
        assertEquals(ReaderOutlineKind.CHAPTER, outline[1].kind)
        assertTrue(outline[1].isActive)
        assertFalse(outline[0].isActive)
    }

    @Test
    fun extraParsers_smartFallbackDetectsMagicAndRejectsBinary() {
        assertTrue(ExtraFormatParsers.isProbablyReadableText("{\"hello\":\"world\"}".toByteArray()))
        assertFalse(ExtraFormatParsers.isProbablyReadableText(byteArrayOf(0x00, 0x01, 0x7F, 0x10, 0x00, 0x45)))

        assertEquals(DocFormat.XML, ExtraFormatParsers.detectTextFormatFromMagic("<?xml version=\"1.0\"?><root/>".toByteArray()))
        assertEquals(DocFormat.HTML, ExtraFormatParsers.detectTextFormatFromMagic("<!DOCTYPE html><html></html>".toByteArray()))
        assertEquals(DocFormat.JSON, ExtraFormatParsers.detectTextFormatFromMagic("  {\"key\": \"val\"}".toByteArray()))
        assertEquals(DocFormat.EMAIL, ExtraFormatParsers.detectTextFormatFromMagic("From: a@b.com\nSubject: Hi\nMIME-Version: 1.0\n\nHi".toByteArray()))

        assertEquals(DocFormat.XML, TextNormalizeUtils.detectFormat("invoice.xml", null))
        assertEquals(DocFormat.EPUB, TextNormalizeUtils.detectFormat("sach.epub", null))
        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.XML, LibraryFilter.OTHER))
        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.EPUB, LibraryFilter.OTHER))
    }

    @Test
    fun extraRenderers_buildStructuredWebEpubHtmlAndVectorPrintPayloads() {
        val xmlBytes = "<root><item>Giá trị</item></root>".toByteArray()
        val xmlDoc = ExtraFormatParsers.parseXml(ByteArrayInputStream(xmlBytes), "test.xml", xmlBytes.size.toLong())
        val xmlHtml = RichStructuredHtmlRenderer.renderStructuredHtml(xmlDoc, darkCanvas = false, sepiaCanvas = false, searchQuery = "Giá trị")
        assertTrue(xmlHtml.contains("mark class=\"dc-hit\""))
        assertTrue(xmlHtml.contains("setViewMode"))
        assertNotNull(WebViewPdfExporter.buildVectorPrintPayload(xmlDoc))

        val webDoc = ParsedDocument.WebHtmlDocument(
            title = "mail.eml",
            format = DocFormat.EMAIL,
            sizeBytes = 128,
            htmlBody = "<p>Hello offline reader</p>",
            plainTextLines = listOf("Hello offline reader"),
            headers = listOf("Subject" to "Chào bạn")
        )
        val webHtml = RichStructuredHtmlRenderer.renderWebHtml(webDoc, darkCanvas = true, sepiaCanvas = false, searchQuery = "offline")
        assertTrue(webHtml.contains("theme-dark"))
        assertTrue(webHtml.contains("<mark class=\"dc-hit\">offline</mark>"))
        assertNotNull(WebViewPdfExporter.buildVectorPrintPayload(webDoc))

        val epubDoc = ParsedDocument.EpubDocument(
            title = "Sách",
            author = "Tác giả",
            sizeBytes = 512,
            chapters = listOf(EpubChapter("Chương 1", "<p>Nội dung sách</p>", "Nội dung sách")),
            media = emptyMap()
        )
        val chHtml = RichStructuredHtmlRenderer.renderEpubChapterHtml(epubDoc.chapters.first(), epubDoc.title, epubDoc.author, false, true)
        assertTrue(chHtml.contains("theme-sepia"))
        assertNotNull(WebViewPdfExporter.buildVectorPrintPayload(epubDoc))
    }

    @Test
    fun extraParsers_v58_zipArchiveListsAndExtractsSafelyWithZipSlipGuard() {
        val tempDir = java.nio.file.Files.createTempDirectory("dc_zip_test").toFile()
        try {
            val zipBytes = createZip(
                mapOf(
                    "__MACOSX/._junk" to byteArrayOf(1, 2, 3),
                    "hoadon/C26TYY.xml" to "<HDon><SHDon>999</SHDon></HDon>".toByteArray(),
                    "notes/readme.txt" to "Tài liệu đính kèm".toByteArray(),
                    "../evil.txt" to "hack".toByteArray(),
                    "assets/raw.bin" to byteArrayOf(0x01, 0x02, 0x03)
                )
            )
            val zipFile = java.io.File(tempDir, "hoadon.zip").apply { writeBytes(zipBytes) }
            val parsed = ExtraFormatParsers.parseZipArchive(
                ByteArrayInputStream(zipBytes),
                zipFile.absolutePath,
                "hoadon.zip",
                zipBytes.size.toLong()
            )
            assertEquals(DocFormat.ARCHIVE, parsed.format)
            assertFalse(parsed.entries.any { it.entryPath.contains("__MACOSX") })
            assertTrue(parsed.entries.any { it.displayName == "C26TYY.xml" && it.isSupported && it.format == DocFormat.XML })
            assertTrue(parsed.entries.any { it.displayName == "raw.bin" && !it.isSupported })

            val outDir = java.io.File(tempDir, "extracted")
            val extractedXml = ExtraFormatParsers.extractZipEntryToTempFile(zipFile, "hoadon/C26TYY.xml", outDir)
            assertNotNull(extractedXml)
            assertTrue(extractedXml!!.readText().contains("<SHDon>999</SHDon>"))

            // Zip Slip entries stay safely confined inside outDir and never write outside
            val safeNested = ExtraFormatParsers.extractZipEntryToTempFile(zipFile, "../evil.txt", outDir)
            if (safeNested != null) {
                assertTrue(safeNested.canonicalPath.startsWith(outDir.canonicalPath))
            }
            assertNotNull(WebViewPdfExporter.buildVectorPrintPayload(parsed))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun extraParsers_v58_xpsAndOdpParseCleanly() {
        val xpsBytes = createZip(
            mapOf(
                "Documents/1/Pages/1.fpage" to """
                    <FixedPage Width="793.76" Height="1122.56" xmlns="http://schemas.microsoft.com/xps/2005/06">
                      <Glyphs OriginX="72" OriginY="96" UnicodeString="Biên bản bàn giao XPS"/>
                      <Glyphs OriginX="72" OriginY="126" UnicodeString="Dòng thứ hai trên trang"/>
                    </FixedPage>
                """.trimIndent().toByteArray()
            )
        )
        val xpsDoc = ExtraFormatParsers.parseXps(ByteArrayInputStream(xpsBytes), "banin.xps", xpsBytes.size.toLong())
        assertEquals(DocFormat.XPS, xpsDoc.format)
        assertTrue(xpsDoc.plainTextLines.any { it.contains("Biên bản bàn giao XPS") })
        assertTrue(xpsDoc.htmlBody.contains("Trang 1 / 1"))

        val odpBytes = createZip(
            mapOf(
                "mimetype" to "application/vnd.oasis.opendocument.presentation".toByteArray(),
                "content.xml" to """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <office:document-content
                      xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                      xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
                      xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                      xmlns:presentation="urn:oasis:names:tc:opendocument:xmlns:presentation:1.0">
                      <office:body><office:presentation>
                        <draw:page draw:name="Slide1">
                          <draw:frame><draw:text-box>
                            <text:p>Báo cáo ODP 2026</text:p>
                            <text:p>Nội dung chi tiết slide 1</text:p>
                          </draw:text-box></draw:frame>
                          <presentation:notes><draw:frame><draw:text-box>
                            <text:p>Ghi chú trình chiếu</text:p>
                          </draw:text-box></draw:frame></presentation:notes>
                        </draw:page>
                      </office:presentation></office:body>
                    </office:document-content>
                """.trimIndent().toByteArray()
            )
        )
        val odpDoc = ExtraFormatParsers.parseOdp(ByteArrayInputStream(odpBytes), "baocao.odp", odpBytes.size.toLong())
        assertEquals(1, odpDoc.slides.size)
        assertEquals("Báo cáo ODP 2026", odpDoc.slides[0].title)
        assertEquals("Ghi chú trình chiếu", odpDoc.slides[0].speakerNotes)
    }

    @Test
    fun extraParsers_v58_fb2CbzSvgNdjsonAndMsgWorkOffline() {
        val pngStub = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4)
        val b64Png = java.util.Base64.getEncoder().encodeToString(pngStub)
        val fb2 = """
            <?xml version="1.0" encoding="utf-8"?>
            <FictionBook xmlns:l="http://www.w3.org/1999/xlink">
              <description><title-info>
                <book-title>Truyện ngắn offline</book-title>
                <author><first-name>Minh</first-name><last-name>Trí</last-name></author>
              </title-info></description>
              <body>
                <section><title><p>Mở đầu</p></title><image l:href="#pic1"/><p>Xin chào FB2.</p></section>
                <section><title><p>Chương 2</p></title><p>Tiếp nối.</p></section>
              </body>
              <binary id="pic1" content-type="image/png">$b64Png</binary>
            </FictionBook>
        """.trimIndent().toByteArray()
        val fb2Doc = ExtraFormatParsers.parseFb2(ByteArrayInputStream(fb2), "truyen.fb2", fb2.size.toLong())
        assertEquals("Truyện ngắn offline", fb2Doc.title)
        assertEquals("Minh Trí", fb2Doc.author)
        assertEquals(2, fb2Doc.chapters.size)
        assertTrue(fb2Doc.media.containsKey("pic1"))
        assertTrue(ReaderOutlineHelper.hasNavigableOutline(fb2Doc))

        val cbzBytes = createZip(
            mapOf(
                "02_page.png" to pngStub,
                "01_page.jpg" to pngStub,
                "10_page.webp" to pngStub
            )
        )
        val cbzDoc = ExtraFormatParsers.parseCbz(ByteArrayInputStream(cbzBytes), "comic.cbz", cbzBytes.size.toLong())
        assertEquals(3, cbzDoc.media.size)
        assertTrue(cbzDoc.chapters[0].htmlBody.indexOf("01_page.jpg") < cbzDoc.chapters[0].htmlBody.indexOf("10_page.webp"))

        val svg = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><title>Biểu đồ SVG</title><circle cx="50" cy="50" r="40"/><script>alert(1)</script></svg>""".toByteArray()
        val svgDoc = ExtraFormatParsers.parseSvg(ByteArrayInputStream(svg), "icon.svg", "svg", svg.size.toLong())
        assertEquals(DocFormat.SVG, svgDoc.format)
        assertFalse(svgDoc.htmlBody.contains("<script>"))
        assertTrue(svgDoc.htmlBody.contains("<svg"))

        val ndjson = "{\"id\":1,\"name\":\"A\"}\n{\"id\":2,\"name\":\"B\"}\n".toByteArray()
        val ndjsonDoc = ExtraFormatParsers.parseNdjson(ByteArrayInputStream(ndjson), "events.ndjson", ndjson.size.toLong())
        assertEquals(DocFormat.JSON, ndjsonDoc.format)
        assertTrue(ndjsonDoc.rows.any { it.key.contains("Dòng #1") })
        assertTrue(ndjsonDoc.rows.any { it.key == "name" && it.value == "B" })

        val utf16Sample = "Thông báo từ Outlook".toByteArray(Charsets.UTF_16LE)
        val msgBytes = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte()) +
            utf16Sample + "\u0000\u0000".toByteArray(Charsets.UTF_16LE) +
            "<html><body><p>Email nội dung MSG</p></body></html>".toByteArray(Charsets.UTF_8)
        val msgDoc = ExtraFormatParsers.parseMsg(ByteArrayInputStream(msgBytes), "mail.msg", msgBytes.size.toLong())
        assertEquals(DocFormat.EMAIL, msgDoc.format)
        assertTrue(msgDoc.htmlBody.contains("Email nội dung MSG"))
    }

    @Test
    fun extraParsers_v58_detectFormatCoversTemplatesSqliteAndArchive() {
        assertEquals(DocFormat.ARCHIVE, TextNormalizeUtils.detectFormat("hoso.zip", null))
        assertEquals(DocFormat.XPS, TextNormalizeUtils.detectFormat("phieu.oxps", null))
        assertEquals(DocFormat.SVG, TextNormalizeUtils.detectFormat("sodo.svgz", null))
        assertEquals(DocFormat.SQLITE, TextNormalizeUtils.detectFormat("ketoan.sqlite", null))
        assertEquals(DocFormat.SQLITE, TextNormalizeUtils.detectFormat("backup.db", null))
        assertEquals(DocFormat.DOCX, TextNormalizeUtils.detectFormat("mau.dotx", null))
        assertEquals(DocFormat.XLSX, TextNormalizeUtils.detectFormat("mau.xltx", null))
        assertEquals(DocFormat.PPTX, TextNormalizeUtils.detectFormat("trinhchieu.ppsx", null))
        assertEquals(DocFormat.PPTX, TextNormalizeUtils.detectFormat("baocao.odp", null))
        assertEquals(DocFormat.EMAIL, TextNormalizeUtils.detectFormat("thu.msg", null))
        assertEquals(DocFormat.EPUB, TextNormalizeUtils.detectFormat("truyen.cbz", null))
        assertEquals(DocFormat.EPUB, TextNormalizeUtils.detectFormat("sach.fb2", null))
        assertEquals(DocFormat.JSON, TextNormalizeUtils.detectFormat("logs.ndjson", null))
    }
}
