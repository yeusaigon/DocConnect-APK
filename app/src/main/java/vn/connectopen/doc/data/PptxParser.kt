package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Commercial-grade OpenXML PowerPoint (.pptx) parser.
 * v5.0 upgrades:
 * - Parses ppt/theme/theme*.xml clrScheme + schemeClr tint/shade/lumMod/lumOff color math
 * - Resolves SlideMaster -> SlideLayout -> Slide inheritance for background, placeholders (type/idx), and logos
 * - Parses group shapes (<p:grpSp>) with nested child-to-slide coordinate transforms
 * - Parses positioned tables (<p:graphicFrame><a:tbl>) with cell fill, bold, alignment, and spans
 * - Parses gradient fills (<a:gradFill>), slide background images (<a:blipFill>), shape presets, and rotation
 */
object PptxParser {

    private const val DEFAULT_SLIDE_CX = 12_192_000f
    private const val DEFAULT_SLIDE_CY = 6_858_000f

    private data class FracBounds(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
        val rotationDeg: Float = 0f
    )

    private data class BgSpec(
        val solidHex: String? = null,
        val gradientCss: String? = null,
        val imageKey: String? = null
    )

    private data class FontScheme(
        val majorFont: String = "Calibri",
        val minorFont: String = "Calibri"
    )

    private data class TextStyleDefaults(
        val fontSizePt: Float? = null,
        val colorHex: String? = null,
        val fontFamily: String? = null,
        val bold: Boolean = false
    )

    private data class PlaceholderDefaults(
        val bounds: FracBounds,
        val fillHex: String? = null,
        val gradientCss: String? = null,
        val borderHex: String? = null,
        val defaultFontSizePt: Float? = null,
        val defaultColorHex: String? = null,
        val defaultFontFamily: String? = null
    )

    private data class InheritedLayer(
        val bg: BgSpec,
        val placeholders: Map<String, PlaceholderDefaults>,
        val decorativeElements: List<SlideElement>,
        val themeColors: Map<String, String>,
        val fontScheme: FontScheme = FontScheme(),
        val titleStyle: TextStyleDefaults = TextStyleDefaults(),
        val bodyStyle: TextStyleDefaults = TextStyleDefaults()
    )

    fun parse(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long,
        sourceFilePath: String? = null
    ): ParsedDocument.PresentationDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val media = LinkedHashMap<String, ByteArray>()
        for ((k, v) in entries) {
            if (k.startsWith("ppt/media/")) {
                media[k] = v
            }
        }

        val defaultTheme = parseThemeScheme(entries["ppt/theme/theme1.xml"])
        val defaultFontScheme = parseFontScheme(entries["ppt/theme/theme1.xml"])
        val (slideCx, slideCy) = resolveSlideDimensions(entries["ppt/presentation.xml"])
        val aspectRatio = (slideCx / slideCy.coerceAtLeast(1f)).coerceIn(1.2f, 2.2f)
        val slidePaths = resolveOrderedSlidePaths(entries)

        val masterCache = HashMap<String, InheritedLayer>()
        val layoutCache = HashMap<String, InheritedLayer>()

        val slides = slidePaths.mapIndexedNotNull { idx, slidePath ->
            val slideBytes = entries[slidePath] ?: return@mapIndexedNotNull null
            runCatching {
                parseSlide(
                    slideNumber = idx + 1,
                    slidePath = slidePath,
                    slideBytes = slideBytes,
                    entries = entries,
                    media = media,
                    slideCx = slideCx,
                    slideCy = slideCy,
                    aspectRatio = aspectRatio,
                    defaultTheme = defaultTheme,
                    defaultFontScheme = defaultFontScheme,
                    masterCache = masterCache,
                    layoutCache = layoutCache
                )
            }.getOrNull()
        }

        return ParsedDocument.PresentationDocument(
            title = title,
            sizeBytes = sizeBytes,
            slides = slides,
            media = media,
            sourceFilePath = sourceFilePath
        )
    }

    internal fun parseThemeScheme(themeBytes: ByteArray?): Map<String, String> {
        val map = LinkedHashMap<String, String>().apply {
            put("dk1", "#0F172A")
            put("lt1", "#FFFFFF")
            put("dk2", "#1E3A8A")
            put("lt2", "#F1F5F9")
            put("accent1", "#2563EB")
            put("accent2", "#EA580C")
            put("accent3", "#64748B")
            put("accent4", "#F59E0B")
            put("accent5", "#0284C7")
            put("accent6", "#16A34A")
            put("hlink", "#0284C7")
            put("folHlink", "#7C3AED")
        }
        if (themeBytes != null) {
            val doc = runCatching { XmlHelper.parseXml(themeBytes) }.getOrNull()
            val clrScheme = doc?.documentElement?.descendantsByLocalName("clrScheme")?.firstOrNull()
            if (clrScheme != null) {
                for (slot in listOf("dk1", "lt1", "dk2", "lt2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")) {
                    val el = clrScheme.firstChildElement(slot)
                    val srgb = el?.firstChildElement("srgbClr")?.attrByLocalName("val")
                    val sys = el?.firstChildElement("sysClr")?.attrByLocalName("lastClr")
                    val hex = cleanHex(srgb) ?: cleanHex(sys)
                    if (hex != null) map[slot] = hex
                }
            }
        }
        map["tx1"] = map["dk1"] ?: "#0F172A"
        map["bg1"] = map["lt1"] ?: "#FFFFFF"
        map["tx2"] = map["dk2"] ?: "#1E3A8A"
        map["bg2"] = map["lt2"] ?: "#F1F5F9"
        return map
    }

    private fun parseFontScheme(themeBytes: ByteArray?): FontScheme {
        if (themeBytes == null) return FontScheme()
        val doc = runCatching { XmlHelper.parseXml(themeBytes) }.getOrNull() ?: return FontScheme()
        val fontScheme = doc.documentElement.descendantsByLocalName("fontScheme").firstOrNull() ?: return FontScheme()
        val major = fontScheme.firstChildElement("majorFont")
            ?.firstChildElement("latin")
            ?.attrByLocalName("typeface")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Calibri"
        val minor = fontScheme.firstChildElement("minorFont")
            ?.firstChildElement("latin")
            ?.attrByLocalName("typeface")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Calibri"
        return FontScheme(majorFont = major, minorFont = minor)
    }

    private fun resolveFontTypeface(raw: String?, scheme: FontScheme): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return when (cleaned) {
            "+mj-lt", "+mj-ea", "+mj-cs" -> scheme.majorFont
            "+mn-lt", "+mn-ea", "+mn-cs" -> scheme.minorFont
            else -> cleaned
        }
    }

    private fun extractMasterTextStyle(
        styleContainer: Element?,
        theme: Map<String, String>,
        scheme: FontScheme
    ): TextStyleDefaults {
        if (styleContainer == null) return TextStyleDefaults()
        val lvl1 = styleContainer.firstChildElement("lvl1pPr") ?: styleContainer.firstChildElement("defPPr")
        val defRPr = lvl1?.firstChildElement("defRPr") ?: return TextStyleDefaults()
        val sz = defRPr.attrByLocalName("sz").toFloatOrNull()?.div(100f)?.takeIf { it in 8f..96f }
        val color = extractSolidColorHex(defRPr, theme)
        val face = resolveFontTypeface(defRPr.firstChildElement("latin")?.attrByLocalName("typeface"), scheme)
        val bold = defRPr.attrByLocalName("b").let { it == "1" || it.equals("true", true) }
        return TextStyleDefaults(sz, color, face, bold)
    }

    private fun loadMasterLayer(
        masterPath: String,
        entries: Map<String, ByteArray>,
        media: Map<String, ByteArray>,
        slideCx: Float,
        slideCy: Float,
        defaultTheme: Map<String, String>,
        defaultFontScheme: FontScheme,
        cache: MutableMap<String, InheritedLayer>
    ): InheritedLayer {
        cache[masterPath]?.let { return it }
        val bytes = entries[masterPath]
            ?: return InheritedLayer(BgSpec(), emptyMap(), emptyList(), defaultTheme, defaultFontScheme)
        val fileName = masterPath.substringAfterLast('/')
        val folder = masterPath.substringBeforeLast('/', "ppt/slideMasters")
        val rels = XmlHelper.parseRelationships(entries["$folder/_rels/$fileName.rels"], folder)
        val themePath = rels.values.firstOrNull { it.contains("theme/") && entries.containsKey(it) }
        val theme = if (themePath != null) parseThemeScheme(entries[themePath]) else defaultTheme
        val fontScheme = if (themePath != null) parseFontScheme(entries[themePath]) else defaultFontScheme

        val doc = runCatching { XmlHelper.parseXml(bytes) }.getOrNull()
            ?: return InheritedLayer(BgSpec(), emptyMap(), emptyList(), theme, fontScheme)
        val txStyles = doc.documentElement.firstChildElement("txStyles")
        val titleStyle = extractMasterTextStyle(txStyles?.firstChildElement("titleStyle"), theme, fontScheme)
        val bodyStyle = extractMasterTextStyle(txStyles?.firstChildElement("bodyStyle"), theme, fontScheme)
        val cSld = doc.documentElement.firstChildElement("cSld")
        val bg = extractBackground(cSld?.firstChildElement("bg"), rels, media, theme)
        val placeholders = LinkedHashMap<String, PlaceholderDefaults>()
        val decorative = ArrayList<SlideElement>()
        val spTree = cSld?.firstChildElement("spTree")
        if (spTree != null) {
            collectLayerItems(spTree, rels, media, theme, slideCx, slideCy, placeholders, decorative)
        }
        return InheritedLayer(bg, placeholders, decorative, theme, fontScheme, titleStyle, bodyStyle)
            .also { cache[masterPath] = it }
    }

    private fun loadLayoutLayer(
        layoutPath: String,
        entries: Map<String, ByteArray>,
        media: Map<String, ByteArray>,
        slideCx: Float,
        slideCy: Float,
        defaultTheme: Map<String, String>,
        defaultFontScheme: FontScheme,
        masterCache: MutableMap<String, InheritedLayer>,
        layoutCache: MutableMap<String, InheritedLayer>
    ): InheritedLayer {
        layoutCache[layoutPath]?.let { return it }
        val bytes = entries[layoutPath]
            ?: return InheritedLayer(BgSpec(), emptyMap(), emptyList(), defaultTheme, defaultFontScheme)
        val fileName = layoutPath.substringAfterLast('/')
        val folder = layoutPath.substringBeforeLast('/', "ppt/slideLayouts")
        val rels = XmlHelper.parseRelationships(entries["$folder/_rels/$fileName.rels"], folder)
        val masterPath = rels.values.firstOrNull { it.contains("slideMasters/") && entries.containsKey(it) }
        val master = masterPath?.let {
            loadMasterLayer(it, entries, media, slideCx, slideCy, defaultTheme, defaultFontScheme, masterCache)
        }
        val theme = master?.themeColors ?: defaultTheme
        val fontScheme = master?.fontScheme ?: defaultFontScheme
        val titleStyle = master?.titleStyle ?: TextStyleDefaults()
        val bodyStyle = master?.bodyStyle ?: TextStyleDefaults()

        val doc = runCatching { XmlHelper.parseXml(bytes) }.getOrNull()
            ?: return master ?: InheritedLayer(BgSpec(), emptyMap(), emptyList(), theme, fontScheme, titleStyle, bodyStyle)
        val cSld = doc.documentElement.firstChildElement("cSld")
        val layoutBg = extractBackground(cSld?.firstChildElement("bg"), rels, media, theme)
        val mergedBg = BgSpec(
            solidHex = layoutBg.solidHex ?: master?.bg?.solidHex,
            gradientCss = layoutBg.gradientCss ?: master?.bg?.gradientCss,
            imageKey = layoutBg.imageKey ?: master?.bg?.imageKey
        )
        val mergedPlaceholders = LinkedHashMap<String, PlaceholderDefaults>()
        master?.placeholders?.let { mergedPlaceholders.putAll(it) }
        val decorative = ArrayList<SlideElement>()
        master?.decorativeElements?.let { decorative.addAll(it) }
        val spTree = cSld?.firstChildElement("spTree")
        if (spTree != null) {
            collectLayerItems(spTree, rels, media, theme, slideCx, slideCy, mergedPlaceholders, decorative)
        }
        return InheritedLayer(mergedBg, mergedPlaceholders, decorative, theme, fontScheme, titleStyle, bodyStyle)
            .also { layoutCache[layoutPath] = it }
    }

    private fun collectLayerItems(
        spTree: Element,
        rels: Map<String, String>,
        media: Map<String, ByteArray>,
        theme: Map<String, String>,
        slideCx: Float,
        slideCy: Float,
        placeholdersOut: MutableMap<String, PlaceholderDefaults>,
        decorativeOut: MutableList<SlideElement>
    ) {
        for (child in spTree.childElements()) {
            when (child.localTagName()) {
                "sp" -> {
                    val phEl = child.firstChildElement("nvSpPr")?.firstChildElement("nvPr")?.firstChildElement("ph")
                    val spPr = child.firstChildElement("spPr")
                    val bounds = extractBoundsFrac(spPr, slideCx, slideCy) ?: continue
                    val fillHex = extractSolidColorHex(spPr, theme)
                    val gradCss = extractGradientCss(spPr, theme)
                    val borderHex = extractSolidColorHex(spPr?.firstChildElement("ln"), theme)
                    if (phEl != null) {
                        val phKey = placeholderKey(phEl)
                        val def = PlaceholderDefaults(
                            bounds = bounds,
                            fillHex = fillHex,
                            gradientCss = gradCss,
                            borderHex = borderHex
                        )
                        placeholdersOut[phKey] = def
                        val phType = phEl.attrByLocalName("type").lowercase(Locale.ROOT)
                        if (phType.isNotEmpty() && !placeholdersOut.containsKey("type:$phType")) {
                            placeholdersOut["type:$phType"] = def
                        }
                    } else if (fillHex != null || gradCss != null || borderHex != null) {
                        val preset = spPr?.firstChildElement("prstGeom")?.attrByLocalName("prst").orEmpty().ifBlank { "rect" }
                        decorativeOut.add(
                            SlideElement(
                                leftFrac = bounds.left,
                                topFrac = bounds.top,
                                widthFrac = bounds.width,
                                heightFrac = bounds.height,
                                fillHex = fillHex,
                                gradientCss = gradCss,
                                borderHex = borderHex,
                                shapePreset = preset,
                                rotationDeg = bounds.rotationDeg
                            )
                        )
                    }
                }
                "pic" -> {
                    val blip = child.descendantsByLocalName("blip").firstOrNull() ?: continue
                    val target = rels[blip.attrByLocalName("embed")] ?: continue
                    if (!media.containsKey(target)) continue
                    val bounds = extractBoundsFrac(child.firstChildElement("spPr"), slideCx, slideCy) ?: continue
                    decorativeOut.add(
                        SlideElement(
                            leftFrac = bounds.left,
                            topFrac = bounds.top,
                            widthFrac = bounds.width,
                            heightFrac = bounds.height,
                            imageKey = target,
                            rotationDeg = bounds.rotationDeg
                        )
                    )
                }
            }
        }
    }

    private fun placeholderKey(phEl: Element): String {
        val type = phEl.attrByLocalName("type").lowercase(Locale.ROOT)
        val idx = phEl.attrByLocalName("idx")
        return "t:$type|i:$idx"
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
        aspectRatio: Float,
        defaultTheme: Map<String, String>,
        defaultFontScheme: FontScheme,
        masterCache: MutableMap<String, InheritedLayer>,
        layoutCache: MutableMap<String, InheritedLayer>
    ): PresentationSlide {
        val fileName = slidePath.substringAfterLast('/')
        val folder = slidePath.substringBeforeLast('/', "ppt/slides")
        val slideRels = XmlHelper.parseRelationships(entries["$folder/_rels/$fileName.rels"], folder)

        val layoutPath = slideRels.values.firstOrNull { it.contains("slideLayouts/") && entries.containsKey(it) }
        val inherited = layoutPath?.let {
            loadLayoutLayer(it, entries, media, slideCx, slideCy, defaultTheme, defaultFontScheme, masterCache, layoutCache)
        }
        val theme = inherited?.themeColors ?: defaultTheme
        val fontScheme = inherited?.fontScheme ?: defaultFontScheme
        val titleStyle = inherited?.titleStyle ?: TextStyleDefaults()
        val bodyStyle = inherited?.bodyStyle ?: TextStyleDefaults()

        val doc = XmlHelper.parseXml(slideBytes)
        val root = doc.documentElement
        val cSld = root.firstChildElement("cSld")

        val slideBg = extractBackground(cSld?.firstChildElement("bg"), slideRels, media, theme)
        val effectiveBgHex = slideBg.solidHex ?: inherited?.bg?.solidHex
        val effectiveBgGrad = slideBg.gradientCss ?: inherited?.bg?.gradientCss
        val effectiveBgImg = slideBg.imageKey ?: inherited?.bg?.imageKey

        var titleText = ""
        val bodyParagraphs = ArrayList<PresentationParagraph>()
        val tables = ArrayList<List<List<String>>>()
        val imageKeys = ArrayList<String>()
        val elements = ArrayList<SlideElement>()

        // Layer 0: Master/Layout decorative background graphics (logos, bars, shapes)
        inherited?.decorativeElements?.let { decs ->
            elements.addAll(decs)
            decs.mapNotNull { it.imageKey }.forEach { if (it !in imageKeys) imageKeys.add(it) }
        }
        effectiveBgImg?.let { if (it !in imageKeys) imageKeys.add(it) }

        fun parseTreeContainer(
            container: Element,
            parentBounds: FracBounds,
            childOffX: Float,
            childOffY: Float,
            childExtX: Float,
            childExtY: Float
        ) {
            fun mapBounds(raw: FracBounds): FracBounds {
                val relL = (raw.left * slideCx - childOffX) / childExtX.coerceAtLeast(1f)
                val relT = (raw.top * slideCy - childOffY) / childExtY.coerceAtLeast(1f)
                val relW = (raw.width * slideCx) / childExtX.coerceAtLeast(1f)
                val relH = (raw.height * slideCy) / childExtY.coerceAtLeast(1f)
                return FracBounds(
                    left = (parentBounds.left + relL * parentBounds.width).coerceIn(0f, 0.98f),
                    top = (parentBounds.top + relT * parentBounds.height).coerceIn(0f, 0.98f),
                    width = (relW * parentBounds.width).coerceIn(0.01f, 1f),
                    height = (relH * parentBounds.height).coerceIn(0.01f, 1f),
                    rotationDeg = raw.rotationDeg
                )
            }

            for (child in container.childElements()) {
                when (child.localTagName()) {
                    "sp", "cxnSp" -> {
                        val phEl = child.firstChildElement("nvSpPr")?.firstChildElement("nvPr")?.firstChildElement("ph")
                        val phType = phEl?.attrByLocalName("type")?.lowercase(Locale.ROOT).orEmpty()
                        val isTitlePlaceholder = phType == "title" || phType == "ctrtitle"

                        val phFallback = phEl?.let { ph ->
                            inherited?.placeholders?.get(placeholderKey(ph))
                                ?: inherited?.placeholders?.get("type:$phType")
                        }

                        val spPr = child.firstChildElement("spPr")
                        val rawBounds = extractBoundsFrac(spPr, slideCx, slideCy)
                        val bounds = when {
                            rawBounds != null -> mapBounds(rawBounds)
                            phFallback != null -> phFallback.bounds
                            else -> null
                        }
                        val fillHex = extractSolidColorHex(spPr, theme)
                            ?: extractStyleFillHex(child.firstChildElement("style"), theme)
                            ?: phFallback?.fillHex
                        val gradCss = extractGradientCss(spPr, theme) ?: phFallback?.gradientCss
                        val lnEl = spPr?.firstChildElement("ln")
                        val borderHex = extractSolidColorHex(lnEl, theme) ?: phFallback?.borderHex
                        val borderW = (lnEl?.attrByLocalName("w")?.toFloatOrNull()?.div(12700f) ?: 1f).coerceIn(0.8f, 6f)
                        val preset = spPr?.firstChildElement("prstGeom")?.attrByLocalName("prst").orEmpty()
                            .ifBlank { if (child.localTagName() == "cxnSp") "line" else "rect" }

                        val txBody = child.firstChildElement("txBody")
                        val styleDef = if (isTitlePlaceholder) titleStyle else bodyStyle
                        val defaultPt = styleDef.fontSizePt ?: if (isTitlePlaceholder) 28f else 16f
                        val defaultFont = styleDef.fontFamily ?: if (isTitlePlaceholder) fontScheme.majorFont else fontScheme.minorFont
                        val defaultColor = styleDef.colorHex
                        val bodyPr = txBody?.firstChildElement("bodyPr")
                        val vAlign = when (bodyPr?.attrByLocalName("anchor")?.lowercase(Locale.ROOT)) {
                            "ctr" -> "center"
                            "b" -> "flex-end"
                            else -> "flex-start"
                        }
                        val emuToCanvasPx = 960f / slideCx.coerceAtLeast(1f)
                        val padL = ((bodyPr?.attrByLocalName("lIns")?.toFloatOrNull() ?: 91440f) * emuToCanvasPx).roundToInt().coerceIn(0, 40)
                        val padR = ((bodyPr?.attrByLocalName("rIns")?.toFloatOrNull() ?: 91440f) * emuToCanvasPx).roundToInt().coerceIn(0, 40)
                        val padT = ((bodyPr?.attrByLocalName("tIns")?.toFloatOrNull() ?: 45720f) * emuToCanvasPx).roundToInt().coerceIn(0, 32)
                        val padB = ((bodyPr?.attrByLocalName("bIns")?.toFloatOrNull() ?: 45720f) * emuToCanvasPx).roundToInt().coerceIn(0, 32)
                        val paragraphs = txBody?.let {
                            extractParagraphs(it, theme, fontScheme, defaultPt, defaultFont, defaultColor, styleDef.bold)
                        }.orEmpty()

                        if (paragraphs.isNotEmpty()) {
                            if (isTitlePlaceholder && titleText.isBlank()) {
                                titleText = paragraphs.joinToString(" ") { it.text }.trim()
                            } else {
                                bodyParagraphs.addAll(paragraphs)
                            }
                        }

                        if (bounds != null && (paragraphs.isNotEmpty() || fillHex != null || gradCss != null || borderHex != null)) {
                            elements.add(
                                SlideElement(
                                    leftFrac = bounds.left,
                                    topFrac = bounds.top,
                                    widthFrac = bounds.width,
                                    heightFrac = bounds.height,
                                    fillHex = fillHex,
                                    gradientCss = gradCss,
                                    borderHex = borderHex,
                                    borderWidthPx = borderW,
                                    shapePreset = preset,
                                    rotationDeg = bounds.rotationDeg,
                                    vAlign = vAlign,
                                    padLeftPx = padL,
                                    padRightPx = padR,
                                    padTopPx = padT,
                                    padBottomPx = padB,
                                    paragraphs = paragraphs
                                )
                            )
                        }
                    }
                    "pic" -> {
                        val blip = child.descendantsByLocalName("blip").firstOrNull() ?: continue
                        val target = slideRels[blip.attrByLocalName("embed")] ?: continue
                        if (!media.containsKey(target)) continue
                        if (target !in imageKeys) imageKeys.add(target)

                        val rawBounds = extractBoundsFrac(child.firstChildElement("spPr"), slideCx, slideCy) ?: continue
                        val bounds = mapBounds(rawBounds)
                        elements.add(
                            SlideElement(
                                leftFrac = bounds.left,
                                topFrac = bounds.top,
                                widthFrac = bounds.width,
                                heightFrac = bounds.height,
                                imageKey = target,
                                rotationDeg = bounds.rotationDeg
                            )
                        )
                    }
                    "graphicFrame" -> {
                        val tbl = child.descendantsByLocalName("tbl").firstOrNull() ?: continue
                        val rawBounds = extractBoundsFracFromXfrm(child.firstChildElement("xfrm"), slideCx, slideCy)
                        val bounds = rawBounds?.let { mapBounds(it) } ?: FracBounds(0.06f, 0.2f, 0.88f, 0.65f)
                        val (plainRows, richRows) = parseSlideTable(tbl, theme, fontScheme)
                        if (plainRows.isNotEmpty()) {
                            tables.add(plainRows)
                            elements.add(
                                SlideElement(
                                    leftFrac = bounds.left,
                                    topFrac = bounds.top,
                                    widthFrac = bounds.width,
                                    heightFrac = bounds.height,
                                    tableRows = richRows
                                )
                            )
                        }
                    }
                    "grpSp" -> {
                        val grpSpPr = child.firstChildElement("grpSpPr")
                        val xfrm = grpSpPr?.firstChildElement("xfrm")
                        val rawGrpBounds = extractBoundsFracFromXfrm(xfrm, slideCx, slideCy)
                        val grpBounds = rawGrpBounds?.let { mapBounds(it) } ?: parentBounds
                        val chOff = xfrm?.firstChildElement("chOff")
                        val chExt = xfrm?.firstChildElement("chExt")
                        val cOffX = chOff?.attrByLocalName("x")?.toFloatOrNull() ?: 0f
                        val cOffY = chOff?.attrByLocalName("y")?.toFloatOrNull() ?: 0f
                        val cExtX = chExt?.attrByLocalName("cx")?.toFloatOrNull()?.takeIf { it > 0f } ?: slideCx
                        val cExtY = chExt?.attrByLocalName("cy")?.toFloatOrNull()?.takeIf { it > 0f } ?: slideCy
                        parseTreeContainer(child, grpBounds, cOffX, cOffY, cExtX, cExtY)
                    }
                }
            }
        }

        val spTree = cSld?.firstChildElement("spTree")
        if (spTree != null) {
            parseTreeContainer(
                container = spTree,
                parentBounds = FracBounds(0f, 0f, 1f, 1f),
                childOffX = 0f,
                childOffY = 0f,
                childExtX = slideCx,
                childExtY = slideCy
            )
        }

        // Catch any remaining blips in AlternateContent/SmartArt
        for (blip in root.descendantsByLocalName("blip")) {
            val target = slideRels[blip.attrByLocalName("embed")]
            if (target != null && media.containsKey(target) && target !in imageKeys) {
                imageKeys.add(target)
            }
        }

        val notesPath = slideRels.values.firstOrNull { it.contains("notesSlides/") && entries.containsKey(it) }
        val notesText = notesPath?.let { parseNotes(entries[it], theme, fontScheme) }.orEmpty()

        return PresentationSlide(
            number = slideNumber,
            title = titleText,
            body = bodyParagraphs,
            tables = tables,
            imageKeys = imageKeys,
            speakerNotes = notesText,
            aspectRatio = aspectRatio,
            backgroundHex = effectiveBgHex,
            backgroundGradientCss = effectiveBgGrad,
            backgroundImageKey = effectiveBgImg,
            elements = elements
        )
    }

    private fun parseSlideTable(
        tbl: Element,
        theme: Map<String, String>,
        fontScheme: FontScheme
    ): Pair<List<List<String>>, List<List<SlideTableCell>>> {
        val plainRows = ArrayList<List<String>>()
        val richRows = ArrayList<List<SlideTableCell>>()
        val tblPr = tbl.firstChildElement("tblPr")
        val hasHeaderRowStyle = tblPr?.attrByLocalName("firstRow") == "1" ||
            tblPr?.attrByLocalName("firstRow").equals("true", true)
        tbl.childElements("tr").forEachIndexed { rIdx, tr ->
            val pRow = ArrayList<String>()
            val rRow = ArrayList<SlideTableCell>()
            for (tc in tr.childElements("tc")) {
                if (tc.attrByLocalName("hMerge") == "1" || tc.attrByLocalName("vMerge") == "1") continue
                val colSpan = tc.attrByLocalName("gridSpan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val rowSpan = tc.attrByLocalName("rowSpan").toIntOrNull()?.coerceAtLeast(1) ?: 1
                val tcPr = tc.firstChildElement("tcPr")
                val fillHex = extractSolidColorHex(tcPr, theme)
                val txBody = tc.firstChildElement("txBody")
                val paras = txBody?.let {
                    extractParagraphs(it, theme, fontScheme, 13f, fontScheme.minorFont, null, false)
                }.orEmpty()
                val txt = paras.joinToString("\n") { it.text }
                val firstP = paras.firstOrNull()
                val applyAccentHeader = rIdx == 0 && hasHeaderRowStyle && fillHex == null
                pRow.add(txt)
                rRow.add(
                    SlideTableCell(
                        text = txt,
                        fillHex = fillHex ?: if (applyAccentHeader) theme["accent1"] else null,
                        textColorHex = firstP?.colorHex ?: if (applyAccentHeader) "#FFFFFF" else null,
                        bold = firstP?.isBold == true || applyAccentHeader,
                        align = firstP?.align ?: "left",
                        colSpan = colSpan,
                        rowSpan = rowSpan
                    )
                )
            }
            if (pRow.isNotEmpty()) {
                plainRows.add(pRow)
                richRows.add(rRow)
            }
        }
        return plainRows to richRows
    }

    private fun extractBackground(
        bgEl: Element?,
        rels: Map<String, String>,
        media: Map<String, ByteArray>,
        theme: Map<String, String>
    ): BgSpec {
        if (bgEl == null) return BgSpec()
        val bgPr = bgEl.firstChildElement("bgPr")
        if (bgPr != null) {
            val solid = extractSolidColorHex(bgPr, theme)
            val grad = extractGradientCss(bgPr, theme)
            val blip = bgPr.firstChildElement("blipFill")?.firstChildElement("blip")
            val imgKey = blip?.attrByLocalName("embed")?.let { rels[it] }?.takeIf { media.containsKey(it) }
            if (solid != null || grad != null || imgKey != null) {
                return BgSpec(solidHex = solid, gradientCss = grad, imageKey = imgKey)
            }
        }
        val bgRef = bgEl.firstChildElement("bgRef")
        if (bgRef != null) {
            val col = resolveDrawingColor(bgRef, theme)
            if (col != null) return BgSpec(solidHex = col)
        }
        return BgSpec()
    }

    private fun extractStyleFillHex(styleEl: Element?, theme: Map<String, String>): String? {
        val fillRef = styleEl?.firstChildElement("fillRef") ?: return null
        val idx = fillRef.attrByLocalName("idx").toIntOrNull() ?: 0
        if (idx <= 0) return null
        return resolveDrawingColor(fillRef, theme)
    }

    private fun extractBoundsFrac(spPr: Element?, slideCx: Float, slideCy: Float): FracBounds? =
        extractBoundsFracFromXfrm(spPr?.firstChildElement("xfrm"), slideCx, slideCy)

    private fun extractBoundsFracFromXfrm(xfrm: Element?, slideCx: Float, slideCy: Float): FracBounds? {
        if (xfrm == null) return null
        val off = xfrm.firstChildElement("off") ?: return null
        val ext = xfrm.firstChildElement("ext") ?: return null
        val x = off.attrByLocalName("x").toFloatOrNull() ?: return null
        val y = off.attrByLocalName("y").toFloatOrNull() ?: return null
        val cx = ext.attrByLocalName("cx").toFloatOrNull() ?: return null
        val cy = ext.attrByLocalName("cy").toFloatOrNull() ?: return null
        if (cx <= 0f && cy <= 0f) return null
        val rot = (xfrm.attrByLocalName("rot").toFloatOrNull() ?: 0f) / 60_000f
        return FracBounds(
            left = (x / slideCx).coerceIn(0f, 0.98f),
            top = (y / slideCy).coerceIn(0f, 0.98f),
            width = (cx / slideCx).coerceIn(0.006f, 1f),
            height = (cy / slideCy).coerceIn(0.006f, 1f),
            rotationDeg = rot
        )
    }

    private fun extractSolidColorHex(parent: Element?, theme: Map<String, String>): String? {
        val solidFill = parent?.firstChildElement("solidFill") ?: return null
        return resolveDrawingColor(solidFill, theme)
    }

    private fun extractGradientCss(parent: Element?, theme: Map<String, String>): String? {
        val gradFill = parent?.firstChildElement("gradFill") ?: return null
        val gsLst = gradFill.firstChildElement("gsLst") ?: return null
        val stops = gsLst.childElements("gs").mapNotNull { gs ->
            val pos = (gs.attrByLocalName("pos").toFloatOrNull() ?: 0f) / 1000f
            val color = resolveDrawingColor(gs, theme) ?: return@mapNotNull null
            pos.coerceIn(0f, 100f) to color
        }.sortedBy { it.first }
        if (stops.size < 2) return null
        val angRaw = gradFill.firstChildElement("lin")?.attrByLocalName("ang")?.toFloatOrNull() ?: 5_400_000f
        val cssDeg = ((angRaw / 60_000f) + 90f) % 360f
        val stopStr = stops.joinToString(", ") { (p, c) -> "$c ${p.roundToInt()}%" }
        return "linear-gradient(${cssDeg.roundToInt()}deg, $stopStr)"
    }

    internal fun resolveDrawingColor(parent: Element, theme: Map<String, String>): String? {
        val srgbEl = parent.firstChildElement("srgbClr")
        val schemeEl = parent.firstChildElement("schemeClr")
        val targetEl = srgbEl ?: schemeEl ?: return null
        val baseHex = when {
            srgbEl != null -> cleanHex(srgbEl.attrByLocalName("val"))
            schemeEl != null -> theme[schemeEl.attrByLocalName("val")]
            else -> null
        } ?: return null

        var hex = baseHex
        val lumMod = targetEl.firstChildElement("lumMod")?.attrByLocalName("val")?.toDoubleOrNull()?.div(100_000.0)
        val lumOff = targetEl.firstChildElement("lumOff")?.attrByLocalName("val")?.toDoubleOrNull()?.div(100_000.0)
        val tint = targetEl.firstChildElement("tint")?.attrByLocalName("val")?.toDoubleOrNull()?.div(100_000.0)
        val shade = targetEl.firstChildElement("shade")?.attrByLocalName("val")?.toDoubleOrNull()?.div(100_000.0)

        if (lumMod != null || lumOff != null) {
            val delta = ((lumMod ?: 1.0) - 1.0) + (lumOff ?: 0.0)
            hex = SpreadsheetParser.applyThemeTint(hex, delta.coerceIn(-0.9, 0.9))
        } else if (tint != null) {
            hex = SpreadsheetParser.applyThemeTint(hex, (1.0 - tint).coerceIn(0.0, 0.95))
        } else if (shade != null) {
            hex = SpreadsheetParser.applyThemeTint(hex, -(1.0 - shade).coerceIn(0.0, 0.95))
        }
        return hex
    }

    private fun cleanHex(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("#").orEmpty()
        return if (cleaned.length == 6 && cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#${cleaned.uppercase(Locale.ROOT)}"
        } else null
    }

    private fun extractParagraphs(
        txBody: Element,
        theme: Map<String, String>,
        fontScheme: FontScheme,
        defaultSizePt: Float,
        defaultFontFamily: String?,
        defaultColorHex: String?,
        defaultBold: Boolean
    ): List<PresentationParagraph> {
        val result = ArrayList<PresentationParagraph>()
        for (p in txBody.childElements("p")) {
            val pPr = p.firstChildElement("pPr")
            val lvl = pPr?.attrByLocalName("lvl")?.toIntOrNull() ?: 0
            val algn = when (pPr?.attrByLocalName("algn")?.lowercase(Locale.ROOT)) {
                "ctr" -> "center"
                "r" -> "right"
                "just" -> "justify"
                else -> "left"
            }
            val bulletChar = when {
                pPr?.firstChildElement("buNone") != null -> ""
                pPr?.firstChildElement("buChar") != null -> pPr.firstChildElement("buChar")?.attrByLocalName("char").orEmpty() + " "
                pPr?.firstChildElement("buAutoNum") != null -> "• "
                else -> ""
            }
            val lnSpcPct = pPr?.firstChildElement("lnSpc")
                ?.firstChildElement("spcPct")
                ?.attrByLocalName("val")
                ?.toFloatOrNull()
                ?.div(100_000f)
                ?.coerceIn(0.9f, 2.4f)
            val spcBefPt = pPr?.firstChildElement("spcBef")
                ?.firstChildElement("spcPts")
                ?.attrByLocalName("val")
                ?.toFloatOrNull()
                ?.div(100f)
                ?.coerceIn(0f, 36f)
                ?: 0f
            val spcAftPt = pPr?.firstChildElement("spcAft")
                ?.firstChildElement("spcPts")
                ?.attrByLocalName("val")
                ?.toFloatOrNull()
                ?.div(100f)
                ?.coerceIn(0f, 36f)
                ?: 4f

            val defRPr = pPr?.firstChildElement("defRPr")
            val pDefSize = defRPr?.attrByLocalName("sz")?.toFloatOrNull()?.div(100f)?.takeIf { it in 8f..96f } ?: defaultSizePt
            val pDefColor = extractSolidColorHex(defRPr, theme) ?: defaultColorHex
            val pDefFont = resolveFontTypeface(defRPr?.firstChildElement("latin")?.attrByLocalName("typeface"), fontScheme) ?: defaultFontFamily

            val sb = StringBuilder()
            val runs = ArrayList<SlideTextRun>()
            var anyBold = false
            var anyItalic = false
            var firstColorHex: String? = null
            var firstFontSizePt: Float? = null
            var firstFontFamily: String? = null

            for (child in p.childElements()) {
                when (child.localTagName()) {
                    "r" -> {
                        val rPr = child.firstChildElement("rPr")
                        val bAttr = rPr?.attrByLocalName("b")
                        val isBold = when {
                            bAttr == "1" || bAttr.equals("true", ignoreCase = true) -> true
                            bAttr == "0" || bAttr.equals("false", ignoreCase = true) -> false
                            else -> defaultBold
                        }
                        val itAttr = rPr?.attrByLocalName("i")
                        val isItalic = itAttr == "1" || itAttr.equals("true", ignoreCase = true)
                        val uAttr = rPr?.attrByLocalName("u")?.lowercase(Locale.ROOT).orEmpty()
                        val isUnder = uAttr.isNotEmpty() && uAttr != "none"
                        val rColor = extractSolidColorHex(rPr, theme) ?: pDefColor
                        val rSize = rPr?.attrByLocalName("sz")?.toFloatOrNull()?.div(100f)?.takeIf { it in 8f..96f } ?: pDefSize
                        val rFont = resolveFontTypeface(rPr?.firstChildElement("latin")?.attrByLocalName("typeface"), fontScheme) ?: pDefFont
                        val txt = child.firstChildElement("t")?.textContent.orEmpty()
                        if (txt.isNotEmpty()) {
                            if (isBold) anyBold = true
                            if (isItalic) anyItalic = true
                            if (firstColorHex == null && rColor != null) firstColorHex = rColor
                            if (firstFontSizePt == null) firstFontSizePt = rSize
                            if (firstFontFamily == null && rFont != null) firstFontFamily = rFont
                            runs.add(
                                SlideTextRun(
                                    text = txt,
                                    bold = isBold,
                                    italic = isItalic,
                                    underline = isUnder,
                                    colorHex = rColor,
                                    fontSizePt = rSize,
                                    fontFamily = rFont
                                )
                            )
                            sb.append(txt)
                        }
                    }
                    "fld" -> {
                        val txt = child.firstChildElement("t")?.textContent.orEmpty()
                        if (txt.isNotEmpty()) {
                            runs.add(SlideTextRun(text = txt, colorHex = pDefColor, fontSizePt = pDefSize, fontFamily = pDefFont))
                            sb.append(txt)
                        }
                    }
                    "br" -> {
                        runs.add(SlideTextRun(text = "\n", colorHex = pDefColor, fontSizePt = pDefSize, fontFamily = pDefFont))
                        sb.append('\n')
                    }
                }
            }
            val text = sb.toString().trim()
            if (text.isNotEmpty()) {
                result.add(
                    PresentationParagraph(
                        text = text,
                        level = lvl,
                        isBold = anyBold,
                        isItalic = anyItalic,
                        colorHex = firstColorHex ?: pDefColor,
                        fontSizePt = firstFontSizePt ?: pDefSize,
                        fontFamily = firstFontFamily ?: pDefFont,
                        align = algn,
                        bulletChar = bulletChar,
                        lineSpacingMult = lnSpcPct,
                        spaceBeforePt = spcBefPt,
                        spaceAfterPt = spcAftPt,
                        runs = runs
                    )
                )
            }
        }
        return result
    }

    private fun parseNotes(bytes: ByteArray?, theme: Map<String, String>, fontScheme: FontScheme): String {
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
            val text = extractParagraphs(txBody, theme, fontScheme, 14f, fontScheme.minorFont, null, false)
                .joinToString("\n") { it.text }.trim()
            if (text.isNotEmpty()) lines.add(text)
        }
        return lines.joinToString("\n\n")
    }
}
