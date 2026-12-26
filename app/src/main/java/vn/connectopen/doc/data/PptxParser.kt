package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale

object PptxParser {

    fun parse(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long
    ): ParsedDocument.PresentationDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val media = LinkedHashMap<String, ByteArray>()
        for ((k, v) in entries) {
            if (k.startsWith("ppt/media/")) {
                media[k] = v
            }
        }

        val slidePaths = resolveOrderedSlidePaths(entries)
        val slides = slidePaths.mapIndexedNotNull { idx, slidePath ->
            val slideBytes = entries[slidePath] ?: return@mapIndexedNotNull null
            parseSlide(idx + 1, slidePath, slideBytes, entries, media)
        }

        return ParsedDocument.PresentationDocument(
            title = title,
            sizeBytes = sizeBytes,
            slides = slides,
            media = media
        )
    }

    private fun resolveOrderedSlidePaths(entries: Map<String, ByteArray>): List<String> {
        val presBytes = entries["ppt/presentation.xml"]
        val presRels = XmlHelper.parseRelationships(entries["ppt/_rels/presentation.xml.rels"], "ppt")

        if (presBytes != null) {
            val doc = runCatching { XmlHelper.parseXml(presBytes) }.getOrNull()
            val sldIdLst = doc?.documentElement?.firstChildElement("sldIdLst")
            val ordered = sldIdLst?.childElements("sldId")?.mapNotNull { el ->
                val rId = el.attrByLocalName("id")
                presRels[rId]?.takeIf { entries.containsKey(it) }
            }.orEmpty()
            if (ordered.isNotEmpty()) return ordered
        }

        return entries.keys
            .filter { it.startsWith("ppt/slides/slide") && it.endsWith(".xml") }
            .sortedWith(compareBy { path ->
                path.substringAfterLast("/slide").substringBefore(".xml").toIntOrNull() ?: Int.MAX_VALUE
            })
    }

    private fun parseSlide(
        slideNumber: Int,
        slidePath: String,
        slideBytes: ByteArray,
        entries: Map<String, ByteArray>,
        media: Map<String, ByteArray>
    ): PresentationSlide {
        val fileName = slidePath.substringAfterLast('/')
        val folder = slidePath.substringBeforeLast('/', "ppt/slides")
        val relsPath = "$folder/_rels/$fileName.rels"
        val slideRels = XmlHelper.parseRelationships(entries[relsPath], folder)

        val doc = XmlHelper.parseXml(slideBytes)
        val root = doc.documentElement

        var titleText = ""
        val bodyParagraphs = ArrayList<PresentationParagraph>()
        val tables = ArrayList<List<List<String>>>()
        val imageKeys = ArrayList<String>()

        val spTree = root.firstChildElement("cSld")?.firstChildElement("spTree")
        for (shape in spTree?.descendantsByLocalName("sp").orEmpty()) {
            val phType = shape.firstChildElement("nvSpPr")
                ?.firstChildElement("nvPr")
                ?.firstChildElement("ph")
                ?.attrByLocalName("type")
                ?.lowercase(Locale.ROOT)
                .orEmpty()
            val isTitlePlaceholder = phType == "title" || phType == "ctrtitle"

            val txBody = shape.firstChildElement("txBody") ?: continue
            val paragraphs = extractParagraphs(txBody)
            if (paragraphs.isEmpty()) continue

            if (isTitlePlaceholder && titleText.isBlank()) {
                titleText = paragraphs.joinToString(" ") { it.text }.trim()
            } else {
                bodyParagraphs.addAll(paragraphs)
            }
        }

        for (tbl in root.descendantsByLocalName("tbl")) {
            val rows = ArrayList<List<String>>()
            for (tr in tbl.childElements("tr")) {
                val cells = ArrayList<String>()
                for (tc in tr.childElements("tc")) {
                    val txBody = tc.firstChildElement("txBody")
                    val text = txBody?.let { extractParagraphs(it).joinToString("\n") { p -> p.text } }.orEmpty()
                    cells.add(text)
                }
                if (cells.isNotEmpty()) rows.add(cells)
            }
            if (rows.isNotEmpty()) tables.add(rows)
        }

        for (blip in root.descendantsByLocalName("blip")) {
            val rId = blip.attrByLocalName("embed")
            val target = slideRels[rId]
            if (target != null && media.containsKey(target) && target !in imageKeys) {
                imageKeys.add(target)
            }
        }

        val notesPath = slideRels.values.firstOrNull { it.contains("notesSlides/") && entries.containsKey(it) }
        val notesText = notesPath?.let { parseNotes(entries[it]) }.orEmpty()

        return PresentationSlide(
            number = slideNumber,
            title = titleText,
            body = bodyParagraphs,
            tables = tables,
            imageKeys = imageKeys,
            speakerNotes = notesText
        )
    }

    private fun extractParagraphs(txBody: Element): List<PresentationParagraph> {
        val result = ArrayList<PresentationParagraph>()
        for (p in txBody.childElements("p")) {
            val pPr = p.firstChildElement("pPr")
            val lvl = pPr?.attrByLocalName("lvl")?.toIntOrNull() ?: 0
            val sb = StringBuilder()
            var anyBold = false

            for (child in p.childElements()) {
                when (child.localTagName()) {
                    "r" -> {
                        val rPr = child.firstChildElement("rPr")
                        val b = rPr?.attrByLocalName("b")
                        if (b == "1" || b.equals("true", ignoreCase = true)) {
                            anyBold = true
                        }
                        sb.append(child.firstChildElement("t")?.textContent.orEmpty())
                    }
                    "fld" -> sb.append(child.firstChildElement("t")?.textContent.orEmpty())
                    "br" -> sb.append('\n')
                }
            }
            val text = sb.toString().trim()
            if (text.isNotEmpty()) {
                result.add(PresentationParagraph(text = text, level = lvl, isBold = anyBold))
            }
        }
        return result
    }

    private fun parseNotes(bytes: ByteArray?): String {
        if (bytes == null) return ""
        val doc = runCatching { XmlHelper.parseXml(bytes) }.getOrNull() ?: return ""
        val lines = ArrayList<String>()
        for (sp in doc.documentElement.descendantsByLocalName("sp")) {
            val phType = sp.firstChildElement("nvSpPr")
                ?.firstChildElement("nvPr")
                ?.firstChildElement("ph")
                ?.attrByLocalName("type")
                ?.lowercase(Locale.ROOT)
                .orEmpty()
            if (phType == "sldimg" || phType == "sldnum") continue
            val txBody = sp.firstChildElement("txBody") ?: continue
            val text = extractParagraphs(txBody).joinToString("\n") { it.text }.trim()
            if (text.isNotEmpty()) lines.add(text)
        }
        return lines.joinToString("\n\n")
    }
}
