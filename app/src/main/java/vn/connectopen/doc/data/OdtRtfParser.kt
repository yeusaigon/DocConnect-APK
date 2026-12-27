package vn.connectopen.doc.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.InputStream
import java.nio.charset.Charset
import java.util.Locale

/**
 * 100% offline open-source parser for OpenDocument Text (.odt) and Rich Text Format (.rtf).
 * Produces rich WordDocument blocks so ODT and RTF render with identical A4/Mobile/Search/TTS capabilities.
 */
object OdtRtfParser {

    fun parseOdt(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long,
        sourceFilePath: String? = null
    ): ParsedDocument.WordDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val contentBytes = entries["content.xml"]
            ?: throw IllegalArgumentException("Missing content.xml in ODT")
        val media = LinkedHashMap<String, ByteArray>()
        for ((k, v) in entries) {
            if (k.startsWith("Pictures/")) media[k] = v
        }

        val doc = XmlHelper.parseXml(contentBytes)
        val styleMeta = parseOdtAutomaticStyles(doc.documentElement)
        val textBody = doc.documentElement.descendantsByLocalName("text").firstOrNull()
            ?: doc.documentElement

        val blocks = ArrayList<WordBlock>()
        val outline = ArrayList<DocHeading>()

        fun processBlockContainer(container: Element) {
            for (child in container.childElements()) {
                when (child.localTagName()) {
                    "h", "p" -> {
                        val isHeading = child.localTagName() == "h"
                        val level = if (isHeading) {
                            (child.attrByLocalName("outline-level").toIntOrNull() ?: 1).coerceIn(1, 3)
                        } else 0
                        val pStyle = styleMeta[child.attrByLocalName("style-name")]
                        val runs = ArrayList<WordRun>()
                        val images = ArrayList<String>()
                        collectOdtInline(child, pStyle, styleMeta, media, runs, images)
                        if (runs.isNotEmpty() && runs.joinToString("") { it.text }.isNotBlank()) {
                            val idx = blocks.size
                            val para = WordBlock.Paragraph(
                                runs = runs,
                                headingLevel = level,
                                align = pStyle?.align ?: WordAlign.START
                            )
                            blocks.add(para)
                            if (level in 1..3) {
                                outline.add(DocHeading(para.plainText.trim(), level, idx))
                            }
                        }
                        images.forEach { blocks.add(WordBlock.Image(it)) }
                    }
                    "list" -> {
                        for (item in child.descendantsByLocalName("list-item")) {
                            for (p in item.childElements("p")) {
                                val pStyle = styleMeta[p.attrByLocalName("style-name")]
                                val runs = ArrayList<WordRun>()
                                val images = ArrayList<String>()
                                collectOdtInline(p, pStyle, styleMeta, media, runs, images)
                                if (runs.isNotEmpty() && runs.joinToString("") { it.text }.isNotBlank()) {
                                    blocks.add(
                                        WordBlock.Paragraph(
                                            runs = runs,
                                            isListItem = true,
                                            listBullet = "• ",
                                            align = pStyle?.align ?: WordAlign.START
                                        )
                                    )
                                }
                                images.forEach { blocks.add(WordBlock.Image(it)) }
                            }
                        }
                    }
                    "table" -> {
                        val plainRows = ArrayList<List<String>>()
                        val richRows = ArrayList<List<WordTableCell>>()
                        for (tr in child.childElements("table-row")) {
                            val pCells = ArrayList<String>()
                            val rCells = ArrayList<WordTableCell>()
                            for (tc in tr.childElements("table-cell")) {
                                val colSpan = tc.attrByLocalName("number-columns-spanned").toIntOrNull()?.coerceAtLeast(1) ?: 1
                                val rowSpan = tc.attrByLocalName("number-rows-spanned").toIntOrNull()?.coerceAtLeast(1) ?: 1
                                val txt = tc.childElements("p").joinToString("\n") { it.textContent.orEmpty().trim() }.trim()
                                pCells.add(txt)
                                rCells.add(WordTableCell(text = txt, colSpan = colSpan, rowSpan = rowSpan))
                            }
                            if (pCells.isNotEmpty()) {
                                plainRows.add(pCells)
                                richRows.add(rCells)
                            }
                        }
                        if (plainRows.isNotEmpty()) {
                            blocks.add(WordBlock.Table(rows = plainRows, richRows = richRows, hasBorders = true))
                        }
                    }
                    "section" -> processBlockContainer(child)
                }
            }
        }

        processBlockContainer(textBody)

        return ParsedDocument.WordDocument(
            title = title,
            sizeBytes = sizeBytes,
            blocks = blocks,
            outline = outline,
            media = media,
            sourceFilePath = sourceFilePath,
            docFormat = DocFormat.ODT
        )
    }

    private data class OdtStyle(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val colorHex: String? = null,
        val align: WordAlign = WordAlign.START
    )

    private fun parseOdtAutomaticStyles(root: Element): Map<String, OdtStyle> {
        val map = HashMap<String, OdtStyle>()
        for (st in root.descendantsByLocalName("style")) {
            val name = st.attrByLocalName("name")
            if (name.isBlank()) continue
            val tp = st.firstChildElement("text-properties")
            val pp = st.firstChildElement("paragraph-properties")
            val bold = tp?.attrByLocalName("font-weight")?.equals("bold", true) == true
            val italic = tp?.attrByLocalName("font-style")?.equals("italic", true) == true
            val underline = tp?.attrByLocalName("text-underline-style")?.let { it.isNotBlank() && it != "none" } == true
            val color = tp?.attrByLocalName("color")?.takeIf { it.startsWith("#") && it.length == 7 }
            val align = when (pp?.attrByLocalName("text-align")?.lowercase(Locale.ROOT)) {
                "center" -> WordAlign.CENTER
                "end", "right" -> WordAlign.END
                "justify" -> WordAlign.JUSTIFY
                else -> WordAlign.START
            }
            map[name] = OdtStyle(bold, italic, underline, color, align)
        }
        return map
    }

    private fun collectOdtInline(
        el: Element,
        inherited: OdtStyle?,
        styles: Map<String, OdtStyle>,
        media: Map<String, ByteArray>,
        runsOut: MutableList<WordRun>,
        imagesOut: MutableList<String>
    ) {
        var node: Node? = el.firstChild
        while (node != null) {
            when (node.nodeType) {
                Node.TEXT_NODE -> {
                    val txt = node.nodeValue.orEmpty()
                    if (txt.isNotEmpty()) {
                        runsOut.add(
                            WordRun(
                                text = txt,
                                bold = inherited?.bold == true,
                                italic = inherited?.italic == true,
                                underline = inherited?.underline == true,
                                colorHex = inherited?.colorHex
                            )
                        )
                    }
                }
                Node.ELEMENT_NODE -> {
                    val child = node as Element
                    when (child.localTagName()) {
                        "span" -> {
                            val st = styles[child.attrByLocalName("style-name")]
                            val merged = OdtStyle(
                                bold = (st?.bold == true) || (inherited?.bold == true),
                                italic = (st?.italic == true) || (inherited?.italic == true),
                                underline = (st?.underline == true) || (inherited?.underline == true),
                                colorHex = st?.colorHex ?: inherited?.colorHex,
                                align = inherited?.align ?: WordAlign.START
                            )
                            collectOdtInline(child, merged, styles, media, runsOut, imagesOut)
                        }
                        "s" -> {
                            val count = child.attrByLocalName("c").toIntOrNull()?.coerceIn(1, 20) ?: 1
                            runsOut.add(WordRun(" ".repeat(count)))
                        }
                        "tab" -> runsOut.add(WordRun("    "))
                        "line-break" -> runsOut.add(WordRun("\n"))
                        "frame" -> {
                            val img = child.descendantsByLocalName("image").firstOrNull()
                            val href = img?.attrByLocalName("href").orEmpty()
                            if (href.isNotBlank() && media.containsKey(href)) {
                                imagesOut.add(href)
                            }
                        }
                        else -> collectOdtInline(child, inherited, styles, media, runsOut, imagesOut)
                    }
                }
            }
            node = node.nextSibling
        }
    }

    fun parseRtf(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long,
        sourceFilePath: String? = null
    ): ParsedDocument.WordDocument {
        val raw = String(inputStream.readBytes(), Charsets.ISO_8859_1)
        val blocks = ArrayList<WordBlock>()

        data class RtfState(
            var bold: Boolean = false,
            var italic: Boolean = false,
            var underline: Boolean = false,
            var align: WordAlign = WordAlign.START,
            var skipGroup: Boolean = false,
            var ucSkip: Int = 1
        )

        val skipDestinations = setOf(
            "fonttbl", "colortbl", "stylesheet", "info", "pict", "object",
            "header", "footer", "headerl", "headerr", "footerl", "footerr",
            "listtable", "listoverridetable", "revtbl", "rsidtbl", "xmlnstbl", "datastore", "themedata"
        )

        val stack = ArrayDeque<RtfState>()
        var state = RtfState()
        val currentRuns = ArrayList<WordRun>()
        val runBuf = StringBuilder()

        fun flushRun() {
            if (runBuf.isNotEmpty()) {
                val txt = runBuf.toString()
                val last = currentRuns.lastOrNull()
                if (last != null && last.bold == state.bold && last.italic == state.italic && last.underline == state.underline) {
                    currentRuns[currentRuns.lastIndex] = last.copy(text = last.text + txt)
                } else {
                    currentRuns.add(WordRun(txt, bold = state.bold, italic = state.italic, underline = state.underline))
                }
                runBuf.setLength(0)
            }
        }

        fun flushParagraph() {
            flushRun()
            if (currentRuns.isNotEmpty()) {
                val plain = currentRuns.joinToString("") { it.text }.trim()
                if (plain.isNotEmpty()) {
                    blocks.add(WordBlock.Paragraph(runs = currentRuns.toList(), align = state.align))
                }
                currentRuns.clear()
            }
        }

        val win1252 = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
        var i = 0
        val n = raw.length
        while (i < n) {
            val ch = raw[i]
            when (ch) {
                '{' -> {
                    flushRun()
                    stack.addLast(state.copy())
                    i++
                }
                '}' -> {
                    flushRun()
                    state = if (stack.isNotEmpty()) stack.removeLast() else RtfState()
                    i++
                }
                '\r', '\n' -> i++
                '\\' -> {
                    i++
                    if (i >= n) break
                    val next = raw[i]
                    when {
                        next == '\\' || next == '{' || next == '}' -> {
                            if (!state.skipGroup) runBuf.append(next)
                            i++
                        }
                        next == '*' -> {
                            state.skipGroup = true
                            i++
                        }
                        next == '~' -> {
                            if (!state.skipGroup) runBuf.append(' ')
                            i++
                        }
                        next == '-' || next == '_' -> {
                            if (!state.skipGroup) runBuf.append('-')
                            i++
                        }
                        next == '\'' && i + 2 < n -> {
                            val hex = raw.substring(i + 1, i + 3)
                            val bVal = hex.toIntOrNull(16)
                            if (!state.skipGroup && bVal != null) {
                                runBuf.append(String(byteArrayOf(bVal.toByte()), win1252))
                            }
                            i += 3
                        }
                        next.isLetter() -> {
                            val start = i
                            while (i < n && raw[i].isLetter()) i++
                            val word = raw.substring(start, i)
                            var param: Int? = null
                            if (i < n && (raw[i] == '-' || raw[i].isDigit())) {
                                val pStart = i
                                if (raw[i] == '-') i++
                                while (i < n && raw[i].isDigit()) i++
                                param = raw.substring(pStart, i).toIntOrNull()
                            }
                            if (i < n && raw[i] == ' ') i++

                            if (word in skipDestinations) {
                                state.skipGroup = true
                            } else if (!state.skipGroup) {
                                when (word) {
                                    "par" -> flushParagraph()
                                    "line" -> runBuf.append('\n')
                                    "tab" -> runBuf.append("    ")
                                    "b" -> { flushRun(); state.bold = (param != 0) }
                                    "i" -> { flushRun(); state.italic = (param != 0) }
                                    "ul" -> { flushRun(); state.underline = (param != 0) }
                                    "ulnone" -> { flushRun(); state.underline = false }
                                    "plain" -> { flushRun(); state.bold = false; state.italic = false; state.underline = false }
                                    "pard" -> { state.align = WordAlign.START }
                                    "qc" -> state.align = WordAlign.CENTER
                                    "qr" -> state.align = WordAlign.END
                                    "qj" -> state.align = WordAlign.JUSTIFY
                                    "ql" -> state.align = WordAlign.START
                                    "uc" -> if (param != null && param in 0..8) state.ucSkip = param
                                    "u" -> {
                                        if (param != null) {
                                            val cp = if (param < 0) param + 65536 else param
                                            if (cp in 1..0xFFFF) runBuf.append(cp.toChar())
                                            // Skip fallback ANSI characters following \uN
                                            var skipped = 0
                                            while (skipped < state.ucSkip && i < n && raw[i] != '}' && raw[i] != '{') {
                                                if (raw[i] == '\\' && i + 3 < n && raw[i + 1] == '\'') {
                                                    i += 4
                                                } else {
                                                    i++
                                                }
                                                skipped++
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> i++
                    }
                }
                else -> {
                    if (!state.skipGroup) runBuf.append(ch)
                    i++
                }
            }
        }
        flushParagraph()

        return ParsedDocument.WordDocument(
            title = title,
            sizeBytes = sizeBytes,
            blocks = blocks,
            outline = emptyList(),
            media = emptyMap(),
            sourceFilePath = sourceFilePath,
            docFormat = DocFormat.RTF
        )
    }
}
