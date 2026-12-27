package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale

object PptxParser {

    // Default widescreen 16:9 PowerPoint canvas in EMUs (12192000 x 6858000)
    private const val DEFAULT_SLIDE_CX = 12_192_000f
    private const val DEFAULT_SLIDE_CY = 6_858_000f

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

        val (slideCx, slideCy) = resolveSlideDimensions(entries["ppt/presentation.xml"])
        val aspectRatio = (slideCx / slideCy.coerceAtLeast(1f)).coerceIn(1.2f, 2.2f)
        val slidePaths = resolveOrderedSlidePaths(entries)

        val slides = slidePaths.mapIndexedNotNull { idx, slidePath ->
            val slideBytes = entries[slidePath] ?: return@mapIndexedNotNull null
            parseSlide(idx + 1, slidePath, slideBytes, entries, media, slideCx, slideCy, aspectRatio)
        }

        return ParsedDocument.PresentationDocument(
            title = title,
            sizeBytes = sizeBytes,
            slides = slides,
            media = media
        )
    }

    private fun resolveSlideDimensions(presBytes: ByteArray?): Pair<Float, Float> {
        if (presBytes == null) return DEFAULT_SLIDE_CX to DEFAULT_SLIDE_CY
        val doc = runCatching { XmlHelper.parseXml(presBytes) }.getOrNull() ?: return DEFAULT_SLIDE_CX to DEFAULT_SLIDE_CY
        val sldSz = doc.documentElement.firstChildElement("sldSz")
        val cx = sldSz?.attrByLocalName("cx")?.toFloatOrNull()?.takeIf { it > 0f } ?: DEFAULT_SLIDE_CX
        val cy = sldSz?.attrByLocalName("cy")?.toFloatOrNull()?.takeIf { it > 0f } ?: DEFAULT_SLIDE_CY
        return cx to cy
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
        media: Map<String, ByteArray>,
        slideCx: Float,
        slideCy: Float,
        aspectRatio: Float
    ): PresentationSlide {
        val fileName = slidePath.substringAfterLast('/')
        val folder = slidePath.substringBeforeLast('/', "ppt/slides")
        val relsPath = "$folder/_rels/$fileName.rels"
        val slideRels = XmlHelper.parseRelationships(entries[relsPath], folder)

        val doc = XmlHelper.parseXml(slideBytes)
        val root = doc.documentElement
        val cSld = root.firstChildElement("cSld")

        // Background solid fill color if explicitly defined on slide
        val bgHex = extractSolidColorHex(cSld?.firstChildElement("bg")?.firstChildElement("bgPr"))

        var titleText = ""
        val bodyParagraphs = ArrayList<PresentationParagraph>()
        val tables = ArrayList<List<List<String>>>()
        val imageKeys = ArrayList<String>()
        val elements = ArrayList<SlideElement>()

        val spTree = cSld?.firstChildElement("spTree")
        for (shape in spTree?.descendantsByLocalName("sp").orEmpty()) {
            val phType = shape.firstChildElement("nvSpPr")
                ?.firstChildElement("nvPr")
                ?.firstChildElement("ph")
                ?.attrByLocalName("type")
                ?.lowercase(Locale.ROOT)
                .orEmpty()
            val isTitlePlaceholder = phType == "title" || phType == "ctrtitle"

            val spPr = shape.firstChildElement("spPr")
            val bounds = extractBoundsFrac(spPr, slideCx, slideCy)
            val fillHex = extractSolidColorHex(spPr)
            val borderHex = extractSolidColorHex(spPr?.firstChildElement("ln"))

            val txBody = shape.firstChildElement("txBody")
            val paragraphs = txBody?.let { extractParagraphs(it) }.orEmpty()

            if (paragraphs.isNotEmpty()) {
                if (isTitlePlaceholder && titleText.isBlank()) {
                    titleText = paragraphs.joinToString(" ") { it.text }.trim()
                } else {
                    bodyParagraphs.addAll(paragraphs)
                }
            }

            if (bounds != null && (paragraphs.isNotEmpty() || fillHex != null)) {
                elements.add(
                    SlideElement(
                        leftFrac = bounds.left,
                        topFrac = bounds.top,
                        widthFrac = bounds.width,
                        heightFrac = bounds.height,
                        fillHex = fillHex,
                        borderHex = borderHex,
                        paragraphs = paragraphs
                    )
                )
            }
        }

        // Positioned pictures (<p:pic>)
        for (pic in spTree?.descendantsByLocalName("pic").orEmpty()) {
            val blip = pic.descendantsByLocalName("blip").firstOrNull() ?: continue
            val rId = blip.attrByLocalName("embed")
            val target = slideRels[rId] ?: continue
            if (!media.containsKey(target)) continue
            if (target !in imageKeys) imageKeys.add(target)

            val bounds = extractBoundsFrac(pic.firstChildElement("spPr"), slideCx, slideCy)
            if (bounds != null) {
                elements.add(
                    SlideElement(
                        leftFrac = bounds.left,
                        topFrac = bounds.top,
                        widthFrac = bounds.width,
                        heightFrac = bounds.height,
                        imageKey = target
                    )
                )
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
            speakerNotes = notesText,
            aspectRatio = aspectRatio,
            backgroundHex = bgHex,
            elements = elements
        )
    }

    private data class FracBounds(val left: Float, val top: Float, val width: Float, val height: Float)

    private fun extractBoundsFrac(spPr: Element?, slideCx: Float, slideCy: Float): FracBounds? {
        val xfrm = spPr?.firstChildElement("xfrm") ?: return null
        val off = xfrm.firstChildElement("off") ?: return null
        val ext = xfrm.firstChildElement("ext") ?: return null
        val x = off.attrByLocalName("x").toFloatOrNull() ?: return null
        val y = off.attrByLocalName("y").toFloatOrNull() ?: return null
        val cx = ext.attrByLocalName("cx").toFloatOrNull() ?: return null
        val cy = ext.attrByLocalName("cy").toFloatOrNull() ?: return null
        if (cx <= 0f || cy <= 0f) return null
        return FracBounds(
            left = (x / slideCx).coerceIn(0f, 0.96f),
            top = (y / slideCy).coerceIn(0f, 0.96f),
            width = (cx / slideCx).coerceIn(0.04f, 1f),
            height = (cy / slideCy).coerceIn(0.04f, 1f)
        )
    }

    private fun extractSolidColorHex(parent: Element?): String? {
        val solidFill = parent?.firstChildElement("solidFill") ?: return null
        val rgb = solidFill.firstChildElement("srgbClr")?.attrByLocalName("val")?.trim().orEmpty()
        if (rgb.length == 6 && rgb.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            return "#${rgb.uppercase(Locale.ROOT)}"
        }
        return null
    }

    private fun extractParagraphs(txBody: Element): List<PresentationParagraph> {
        val result = ArrayList<PresentationParagraph>()
        for (p in txBody.childElements("p")) {
            val pPr = p.firstChildElement("pPr")
            val lvl = pPr?.attrByLocalName("lvl")?.toIntOrNull() ?: 0
            val algn = when (pPr?.attrByLocalName("algn")?.lowercase(Locale.ROOT)) {
                "ctr" -> "center"
                "r" -> "right"
                else -> "left"
            }
            val sb = StringBuilder()
            var anyBold = false
            var colorHex: String? = null
            var fontSizePt: Float? = null

            for (child in p.childElements()) {
                when (child.localTagName()) {
                    "r" -> {
                        val rPr = child.firstChildElement("rPr")
                        val b = rPr?.attrByLocalName("b")
                        if (b == "1" || b.equals("true", ignoreCase = true)) anyBold = true
                        if (colorHex == null) colorHex = extractSolidColorHex(rPr)
                        if (fontSizePt == null) {
                            fontSizePt = rPr?.attrByLocalName("sz")?.toFloatOrNull()?.div(100f)?.takeIf { it in 8f..72f }
                        }
                        sb.append(child.firstChildElement("t")?.textContent.orEmpty())
                    }
                    "fld" -> sb.append(child.firstChildElement("t")?.textContent.orEmpty())
                    "br" -> sb.append('\n')
                }
            }
            val text = sb.toString().trim()
            if (text.isNotEmpty()) {
                result.add(
                    PresentationParagraph(
                        text = text,
                        level = lvl,
                        isBold = anyBold,
                        colorHex = colorHex,
                        fontSizePt = fontSizePt,
                        align = algn
                    )
                )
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
