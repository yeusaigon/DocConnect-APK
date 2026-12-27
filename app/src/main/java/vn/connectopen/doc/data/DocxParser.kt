package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale

object DocxParser {

    private val HIGHLIGHT_HEX = mapOf(
        "yellow" to "#FEF08A",
        "green" to "#BBF7D0",
        "cyan" to "#A5F3FC",
        "magenta" to "#F5D0FE",
        "blue" to "#BFDBFE",
        "red" to "#FECACA",
        "darkyellow" to "#FDE047",
        "lightgray" to "#E2E8F0",
        "darkgray" to "#CBD5E1"
    )

    fun parse(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long,
        sourceFilePath: String? = null
    ): ParsedDocument.WordDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val documentBytes = entries["word/document.xml"]
            ?: throw IllegalArgumentException("Missing word/document.xml")

        val styleHeadings = parseStyleHeadingLevels(entries["word/styles.xml"])
        val rels = XmlHelper.parseRelationships(entries["word/_rels/document.xml.rels"], "word")
        val media = LinkedHashMap<String, ByteArray>()
        for ((key, value) in entries) {
            if (key.startsWith("word/media/")) {
                media[key] = value
            }
        }

        val doc = XmlHelper.parseXml(documentBytes)
        val body = doc.documentElement.firstChildElement("body") ?: doc.documentElement

        val blocks = ArrayList<WordBlock>()
        val outline = ArrayList<DocHeading>()
        var numberedCounters = 0

        for (child in body.childElements()) {
            when (child.localTagName()) {
                "p" -> {
                    val parsedParagraph = parseParagraph(
                        pElement = child,
                        styleHeadings = styleHeadings,
                        rels = rels,
                        media = media,
                        nextNumberIndex = { numberedCounters += 1; numberedCounters }
                    )
                    if (!parsedParagraph.paragraph.isListItem) {
                        numberedCounters = 0
                    }
                    val p = parsedParagraph.paragraph
                    if (p.runs.isNotEmpty() || parsedParagraph.imageKeys.isEmpty()) {
                        if (p.plainText.isNotBlank()) {
                            val idx = blocks.size
                            blocks.add(p)
                            if (p.headingLevel in 1..3) {
                                outline.add(
                                    DocHeading(
                                        title = p.plainText.trim(),
                                        level = p.headingLevel,
                                        blockIndex = idx
                                    )
                                )
                            }
                        }
                    }
                    for (imgKey in parsedParagraph.imageKeys) {
                        blocks.add(WordBlock.Image(mediaKey = imgKey))
                    }
                }
                "tbl" -> {
                    numberedCounters = 0
                    val tblResult = parseTable(child)
                    if (tblResult.plainRows.isNotEmpty()) {
                        blocks.add(
                            WordBlock.Table(
                                rows = tblResult.plainRows,
                                richRows = tblResult.richRows,
                                hasBorders = tblResult.hasBorders,
                                indentPt = tblResult.indentPt
                            )
                        )
                    }
                }
            }
        }

        return ParsedDocument.WordDocument(
            title = title,
            sizeBytes = sizeBytes,
            blocks = blocks,
            outline = outline,
            media = media,
            sourceFilePath = sourceFilePath,
            docFormat = DocFormat.DOCX
        )
    }

    private data class ParsedParagraphResult(
        val paragraph: WordBlock.Paragraph,
        val imageKeys: List<String>
    )

    private fun parseStyleHeadingLevels(stylesBytes: ByteArray?): Map<String, Int> {
        if (stylesBytes == null) return emptyMap()
        val doc = runCatching { XmlHelper.parseXml(stylesBytes) }.getOrNull() ?: return emptyMap()
        val map = LinkedHashMap<String, Int>()
        for (styleEl in doc.documentElement.childElements("style")) {
            val styleId = styleEl.attrByLocalName("styleId")
            if (styleId.isBlank()) continue
            val nameVal = styleEl.firstChildElement("name")?.attrByLocalName("val").orEmpty()
            val outlineLvl = styleEl.firstChildElement("pPr")
                ?.firstChildElement("outlineLvl")
                ?.attrByLocalName("val")
                ?.toIntOrNull()

            val level = when {
                outlineLvl != null && outlineLvl in 0..2 -> outlineLvl + 1
                nameVal.equals("Title", ignoreCase = true) -> 1
                nameVal.equals("Subtitle", ignoreCase = true) -> 2
                else -> detectHeadingFromName(nameVal).takeIf { it > 0 }
                    ?: detectHeadingFromName(styleId)
            }
            if (level in 1..3) {
                map[styleId] = level
            }
        }
        return map
    }

    private fun detectHeadingFromName(raw: String): Int {
        val lower = raw.lowercase(Locale.ROOT).trim()
        return when {
            lower == "heading 1" || lower == "heading1" || lower == "tieude1" -> 1
            lower == "heading 2" || lower == "heading2" || lower == "tieude2" -> 2
            lower == "heading 3" || lower == "heading3" || lower == "tieude3" -> 3
            else -> 0
        }
    }

    private fun parseParagraph(
        pElement: Element,
        styleHeadings: Map<String, Int>,
        rels: Map<String, String>,
        media: Map<String, ByteArray>,
        nextNumberIndex: () -> Int
    ): ParsedParagraphResult {
        val pPr = pElement.firstChildElement("pPr")
        val styleId = pPr?.firstChildElement("pStyle")?.attrByLocalName("val").orEmpty()
        val outlineLvl = pPr?.firstChildElement("outlineLvl")?.attrByLocalName("val")?.toIntOrNull()
        val headingLevel = when {
            outlineLvl != null && outlineLvl in 0..2 -> outlineLvl + 1
            styleHeadings.containsKey(styleId) -> styleHeadings[styleId] ?: 0
            else -> detectHeadingFromName(styleId)
        }

        val jcVal = pPr?.firstChildElement("jc")?.attrByLocalName("val")?.lowercase(Locale.ROOT)
        val align = when (jcVal) {
            "center" -> WordAlign.CENTER
            "right", "end" -> WordAlign.END
            "both", "distribute" -> WordAlign.JUSTIFY
            else -> WordAlign.START
        }

        val indEl = pPr?.firstChildElement("ind")
        val indentStartPt = ((indEl?.attrByLocalName("left")?.toIntOrNull()
            ?: indEl?.attrByLocalName("start")?.toIntOrNull() ?: 0) / 20f).coerceIn(0f, 120f)
        val firstLinePt = ((indEl?.attrByLocalName("firstLine")?.toIntOrNull() ?: 0) / 20f).coerceIn(0f, 60f)
        val shadingHex = parseColorHex(pPr?.firstChildElement("shd")?.attrByLocalName("fill"))

        val numPr = pPr?.firstChildElement("numPr")
        val isListItem = numPr != null
        val ilvl = numPr?.firstChildElement("ilvl")?.attrByLocalName("val")?.toIntOrNull() ?: 0
        val numId = numPr?.firstChildElement("numId")?.attrByLocalName("val").orEmpty()
        val listBullet = if (isListItem) {
            if (numId == "2" && ilvl == 0) "${nextNumberIndex()}. " else if (ilvl > 0) "◦ " else "• "
        } else {
            ""
        }

        val runs = ArrayList<WordRun>()
        val imageKeys = ArrayList<String>()

        fun collectFromRun(rEl: Element) {
            val rPr = rEl.firstChildElement("rPr")
            val isBold = headingLevel in 1..3 || hasFlag(rPr, "b")
            val isItalic = hasFlag(rPr, "i")
            val isUnderline = rPr?.firstChildElement("u")?.let {
                it.attrByLocalName("val").lowercase(Locale.ROOT) != "none"
            } ?: false
            val isStrike = hasFlag(rPr, "strike") || hasFlag(rPr, "dstrike")
            val colorHex = parseColorHex(rPr?.firstChildElement("color")?.attrByLocalName("val"))
            val hlName = rPr?.firstChildElement("highlight")?.attrByLocalName("val")?.lowercase(Locale.ROOT)
            val highlightHex = HIGHLIGHT_HEX[hlName]
                ?: parseColorHex(rPr?.firstChildElement("shd")?.attrByLocalName("fill"))
            val szHalfPt = rPr?.firstChildElement("sz")?.attrByLocalName("val")?.toFloatOrNull()
            val fontSizePt = szHalfPt?.div(2f)?.takeIf { it in 7f..72f }

            val textBuilder = StringBuilder()
            for (child in rEl.childElements()) {
                when (child.localTagName()) {
                    "t", "delText" -> textBuilder.append(child.textContent ?: "")
                    "tab" -> textBuilder.append("    ")
                    "br", "cr" -> textBuilder.append('\n')
                    "drawing", "pict" -> {
                        val blips = child.descendantsByLocalName("blip")
                        for (blip in blips) {
                            val rId = blip.attrByLocalName("embed")
                            val target = rels[rId]
                            if (target != null && media.containsKey(target)) {
                                imageKeys.add(target)
                            }
                        }
                        val vImages = child.descendantsByLocalName("imagedata")
                        for (img in vImages) {
                            val rId = img.attrByLocalName("id")
                            val target = rels[rId]
                            if (target != null && media.containsKey(target)) {
                                imageKeys.add(target)
                            }
                        }
                    }
                }
            }
            val text = textBuilder.toString()
            if (text.isNotEmpty()) {
                val last = runs.lastOrNull()
                if (last != null &&
                    last.bold == isBold &&
                    last.italic == isItalic &&
                    last.underline == isUnderline &&
                    last.strike == isStrike &&
                    last.colorHex == colorHex &&
                    last.highlightHex == highlightHex &&
                    last.fontSizePt == fontSizePt
                ) {
                    runs[runs.lastIndex] = last.copy(text = last.text + text)
                } else {
                    runs.add(
                        WordRun(
                            text = text,
                            bold = isBold,
                            italic = isItalic,
                            underline = isUnderline,
                            strike = isStrike,
                            colorHex = colorHex,
                            highlightHex = highlightHex,
                            fontSizePt = fontSizePt
                        )
                    )
                }
            }
        }

        for (child in pElement.childElements()) {
            when (child.localTagName()) {
                "r" -> collectFromRun(child)
                "hyperlink", "sdt", "ins" -> {
                    for (nested in child.descendantsByLocalName("r")) {
                        collectFromRun(nested)
                    }
                }
            }
        }

        return ParsedParagraphResult(
            paragraph = WordBlock.Paragraph(
                runs = runs,
                headingLevel = headingLevel,
                isListItem = isListItem,
                listBullet = listBullet,
                align = align,
                indentStartPt = indentStartPt,
                firstLineIndentPt = firstLinePt,
                shadingHex = shadingHex
            ),
            imageKeys = imageKeys
        )
    }

    private fun hasFlag(rPr: Element?, tagName: String): Boolean {
        val el = rPr?.firstChildElement(tagName) ?: return false
        val value = el.attrByLocalName("val").lowercase(Locale.ROOT)
        return value != "0" && value != "false"
    }

    private fun parseColorHex(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("#").orEmpty()
        if (cleaned.length != 6 || cleaned.equals("auto", true) || cleaned.equals("FFFFFF", true)) return null
        return if (cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#${cleaned.uppercase(Locale.ROOT)}"
        } else null
    }

    private data class ParsedTableResult(
        val plainRows: List<List<String>>,
        val richRows: List<List<WordTableCell>>,
        val hasBorders: Boolean,
        val indentPt: Float
    )

    private fun parseTable(tblElement: Element): ParsedTableResult {
        val plainRows = ArrayList<List<String>>()
        val richRows = ArrayList<MutableList<WordTableCell>>()
        val vMergeAnchor = HashMap<Int, Pair<Int, Int>>()

        val tblPr = tblElement.firstChildElement("tblPr")
        val indentPt = ((tblPr?.firstChildElement("tblInd")?.attrByLocalName("w")?.toIntOrNull() ?: 0) / 20f)
            .coerceIn(0f, 360f)
        val tblBorders = tblPr?.firstChildElement("tblBorders")
        val hasExplicitVisibleBorder = tblBorders != null && tblBorders.childElements().any { b ->
            val v = b.attrByLocalName("val").lowercase(Locale.ROOT)
            v.isNotBlank() && v != "none" && v != "nil"
        }
        val hasExplicitNoBorders = tblBorders != null && !hasExplicitVisibleBorder
        val hasBorderStyle = tblPr?.firstChildElement("tblStyle")?.attrByLocalName("val")
            ?.lowercase(Locale.ROOT)?.contains("grid") == true
        var anyCellBorder = false

        for (tr in tblElement.childElements("tr")) {
            val plainCells = ArrayList<String>()
            val richCells = ArrayList<WordTableCell>()
            var logicalCol = 0

            for (tc in tr.childElements("tc")) {
                val tcPr = tc.firstChildElement("tcPr")
                val tcBorders = tcPr?.firstChildElement("tcBorders")
                if (tcBorders != null && tcBorders.childElements().any { b ->
                        val v = b.attrByLocalName("val").lowercase(Locale.ROOT)
                        v.isNotBlank() && v != "none" && v != "nil"
                    }
                ) {
                    anyCellBorder = true
                }
                val gridSpan = tcPr?.firstChildElement("gridSpan")?.attrByLocalName("val")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
                val vMergeEl = tcPr?.firstChildElement("vMerge")
                val vMergeVal = vMergeEl?.attrByLocalName("val").orEmpty()
                val isVMergeContinue = vMergeEl != null && vMergeVal != "restart"

                val fillHex = parseColorHex(tcPr?.firstChildElement("shd")?.attrByLocalName("fill"))
                val paragraphs = tc.childElements("p")
                val cellText = paragraphs.mapNotNull { p ->
                    val txt = p.descendantsByLocalName("t").joinToString("") { it.textContent ?: "" }.trim()
                    txt.takeIf { it.isNotEmpty() }
                }.joinToString("\n")
                plainCells.add(cellText)

                val firstP = paragraphs.firstOrNull()
                val jc = firstP?.firstChildElement("pPr")?.firstChildElement("jc")?.attrByLocalName("val")?.lowercase(Locale.ROOT)
                val align = when (jc) {
                    "center" -> WordAlign.CENTER
                    "right", "end" -> WordAlign.END
                    "both" -> WordAlign.JUSTIFY
                    else -> WordAlign.START
                }
                val firstRPr = firstP?.firstChildElement("r")?.firstChildElement("rPr")
                val isBold = hasFlag(firstRPr, "b")
                val textColor = parseColorHex(firstRPr?.firstChildElement("color")?.attrByLocalName("val"))

                if (isVMergeContinue) {
                    val anchor = vMergeAnchor[logicalCol]
                    if (anchor != null && anchor.first in richRows.indices && anchor.second in richRows[anchor.first].indices) {
                        val old = richRows[anchor.first][anchor.second]
                        richRows[anchor.first][anchor.second] = old.copy(rowSpan = old.rowSpan + 1)
                    }
                } else {
                    val rowIdx = richRows.size
                    val cellIdx = richCells.size
                    richCells.add(
                        WordTableCell(
                            text = cellText,
                            colSpan = gridSpan,
                            rowSpan = 1,
                            fillHex = fillHex,
                            textColorHex = textColor,
                            bold = isBold,
                            align = align
                        )
                    )
                    if (vMergeEl != null && vMergeVal == "restart") {
                        for (c in logicalCol until logicalCol + gridSpan) {
                            vMergeAnchor[c] = rowIdx to cellIdx
                        }
                    } else {
                        for (c in logicalCol until logicalCol + gridSpan) {
                            vMergeAnchor.remove(c)
                        }
                    }
                }
                logicalCol += gridSpan
            }
            if (plainCells.isNotEmpty()) {
                plainRows.add(plainCells)
                richRows.add(richCells)
            }
        }
        val hasBorders = !hasExplicitNoBorders && (hasExplicitVisibleBorder || hasBorderStyle || anyCellBorder)
        return ParsedTableResult(plainRows, richRows, hasBorders, indentPt)
    }
}
