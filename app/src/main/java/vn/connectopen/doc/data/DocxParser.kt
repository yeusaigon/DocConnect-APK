package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale

object DocxParser {

    fun parse(inputStream: InputStream, title: String, sizeBytes: Long): ParsedDocument.WordDocument {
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
                    val rows = parseTable(child)
                    if (rows.isNotEmpty()) {
                        blocks.add(WordBlock.Table(rows = rows))
                    }
                }
            }
        }

        return ParsedDocument.WordDocument(
            title = title,
            sizeBytes = sizeBytes,
            blocks = blocks,
            outline = outline,
            media = media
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
            else -> WordAlign.START
        }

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
                    last.strike == isStrike
                ) {
                    runs[runs.lastIndex] = last.copy(text = last.text + text)
                } else {
                    runs.add(
                        WordRun(
                            text = text,
                            bold = isBold,
                            italic = isItalic,
                            underline = isUnderline,
                            strike = isStrike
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
                align = align
            ),
            imageKeys = imageKeys
        )
    }

    private fun hasFlag(rPr: Element?, tagName: String): Boolean {
        val el = rPr?.firstChildElement(tagName) ?: return false
        val value = el.attrByLocalName("val").lowercase(Locale.ROOT)
        return value != "0" && value != "false"
    }

    private fun parseTable(tblElement: Element): List<List<String>> {
        val rows = ArrayList<List<String>>()
        for (tr in tblElement.childElements("tr")) {
            val cells = ArrayList<String>()
            for (tc in tr.childElements("tc")) {
                val cellLines = ArrayList<String>()
                for (p in tc.childElements("p")) {
                    val sb = StringBuilder()
                    for (t in p.descendantsByLocalName("t")) {
                        sb.append(t.textContent ?: "")
                    }
                    val line = sb.toString().trim()
                    if (line.isNotEmpty()) {
                        cellLines.add(line)
                    }
                }
                cells.add(cellLines.joinToString("\n"))
            }
            if (cells.isNotEmpty()) {
                rows.add(cells)
            }
        }
        return rows
    }
}
