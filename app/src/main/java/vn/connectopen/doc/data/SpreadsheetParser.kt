package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * High-fidelity OpenXML Spreadsheet (.xlsx) & CSV parser.
 * v5.0 upgrades:
 * - Full xl/theme/theme1.xml clrScheme + Office HLS tint math + 64-color BIFF indexed palette
 * - Rich numFmt formatting (currency, thousands separators, percentages, dates, times, accounting)
 * - Cell borders, wrapText, vertical alignment, font sizes, row heights, hidden rows/cols, and original formulas (<f>)
 * - Supports up to 10,000 rows x 200 columns with streaming/chunked WebView rendering
 */
object SpreadsheetParser {

    private const val MAX_ROWS_PER_SHEET = 10_000
    private const val MAX_COLS_PER_SHEET = 200

    private val INDEXED_COLORS = arrayOf(
        "#000000", "#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "#FFFF00", "#FF00FF", "#00FFFF",
        "#000000", "#FFFFFF", "#FF0000", "#00FF00", "#0000FF", "#FFFF00", "#FF00FF", "#00FFFF",
        "#800000", "#008000", "#000080", "#808000", "#800080", "#008080", "#C0C0C0", "#808080",
        "#9999FF", "#993366", "#FFFFCC", "#CCFFFF", "#660066", "#FF8080", "#0066CC", "#CCCCFF",
        "#000080", "#FF00FF", "#FFFF00", "#00FFFF", "#800080", "#800000", "#008080", "#0000FF",
        "#00CCFF", "#CCFFFF", "#CCFFCC", "#FFFF99", "#99CCFF", "#FF99CC", "#CC99FF", "#FFCC99",
        "#3366FF", "#33CCCC", "#99CC00", "#FFCC00", "#FF9900", "#FF6600", "#666699", "#969696",
        "#003366", "#339966", "#003300", "#333300", "#993300", "#993366", "#333399", "#333333"
    )

    private val BUILTIN_NUM_FMTS = mapOf(
        1 to "0",
        2 to "0.00",
        3 to "#,##0",
        4 to "#,##0.00",
        9 to "0%",
        10 to "0.00%",
        11 to "0.00E+00",
        14 to "dd/MM/yyyy",
        15 to "dd-MMM-yy",
        16 to "dd-MMM",
        17 to "MMM-yy",
        18 to "h:mm a",
        19 to "h:mm:ss a",
        20 to "HH:mm",
        21 to "HH:mm:ss",
        22 to "dd/MM/yyyy HH:mm",
        37 to "#,##0",
        38 to "#,##0",
        39 to "#,##0.00",
        40 to "#,##0.00",
        45 to "mm:ss",
        46 to "HH:mm:ss",
        47 to "mm:ss"
    )

    private data class ParsedStyles(
        val xfNumFmtCodes: Map<Int, String>,
        val xfStyles: Map<Int, SpreadsheetCellStyle>,
        val dateStyleIndices: Set<Int>,
        val defaultFontFamily: String? = null
    )

    fun parseXlsx(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long,
        sourceFilePath: String? = null
    ): ParsedDocument.SpreadsheetDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val themeColors = parseThemeColors(entries["xl/theme/theme1.xml"])
        val styles = parseStyles(entries["xl/styles.xml"], themeColors)
        val workbookRels = XmlHelper.parseRelationships(entries["xl/_rels/workbook.xml.rels"], "xl")

        val sheetTargets = ArrayList<Pair<String, String>>()
        val workbookBytes = entries["xl/workbook.xml"]
        if (workbookBytes != null) {
            val wbDoc = runCatching { XmlHelper.parseXml(workbookBytes) }.getOrNull()
            val sheetsEl = wbDoc?.documentElement?.firstChildElement("sheets")
            for (sheetEl in sheetsEl?.childElements("sheet").orEmpty()) {
                val state = sheetEl.attrByLocalName("state")
                if (state.equals("veryHidden", ignoreCase = true)) continue
                val name = sheetEl.attrByLocalName("name").ifBlank { "Sheet" }
                val rId = sheetEl.attrByLocalName("id")
                val target = workbookRels[rId]
                if (target != null && entries.containsKey(target)) {
                    sheetTargets.add(name to target)
                }
            }
        }

        if (sheetTargets.isEmpty()) {
            entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sortedWith(compareBy { path ->
                    path.substringAfterLast("/sheet").substringBefore(".xml").toIntOrNull() ?: Int.MAX_VALUE
                })
                .forEachIndexed { idx, path ->
                    sheetTargets.add("Sheet ${idx + 1}" to path)
                }
        }

        val parsedSheets = sheetTargets.mapNotNull { (name, path) ->
            val bytes = entries[path] ?: return@mapNotNull null
            val relsPath = buildSheetRelsPath(path)
            val extRels = XmlHelper.parseExternalRelationships(entries[relsPath])
            runCatching { parseWorksheet(name, bytes, sharedStrings, styles, extRels) }.getOrNull()
        }

        return ParsedDocument.SpreadsheetDocument(
            title = title,
            format = DocFormat.XLSX,
            sizeBytes = sizeBytes,
            sheets = parsedSheets,
            sourceFilePath = sourceFilePath
        )
    }

    private fun buildSheetRelsPath(sheetPath: String): String {
        val dir = sheetPath.substringBeforeLast('/', "")
        val fileName = sheetPath.substringAfterLast('/')
        return if (dir.isBlank()) "_rels/$fileName.rels" else "$dir/_rels/$fileName.rels"
    }

    fun parseCsv(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long
    ): ParsedDocument.SpreadsheetDocument {
        val rawBytes = inputStream.readBytes()
        val text = decodeUtf8StrippingBom(rawBytes)
        val delimiter = detectDelimiter(text)
        val rows = parseDelimitedText(text, delimiter)
        val maxCols = rows.maxOfOrNull { it.size } ?: 0
        val normalized = rows.take(MAX_ROWS_PER_SHEET).map { row ->
            if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row.take(MAX_COLS_PER_SHEET)
        }
        return ParsedDocument.SpreadsheetDocument(
            title = title,
            format = DocFormat.CSV,
            sizeBytes = sizeBytes,
            sheets = listOf(
                SpreadsheetSheet(
                    name = title.substringBeforeLast('.').ifBlank { "CSV" },
                    rows = normalized,
                    maxColumns = minOf(maxCols, MAX_COLS_PER_SHEET),
                    truncated = rows.size > MAX_ROWS_PER_SHEET,
                    hasExplicitStyles = false
                )
            )
        )
    }

    /**
     * Parses xl/theme/theme1.xml color scheme in Excel's exact 12-slot order:
     * 0:lt1, 1:dk1, 2:lt2, 3:dk2, 4:accent1..9:accent6, 10:hlink, 11:folHlink.
     */
    internal fun parseThemeColors(themeBytes: ByteArray?): List<String> {
        val defaults = listOf(
            "#FFFFFF", "#000000", "#E7E6E6", "#44546A",
            "#4472C4", "#ED7D31", "#A5A5A5", "#FFC000",
            "#5B9BD5", "#70AD47", "#0563C1", "#954F72"
        )
        if (themeBytes == null) return defaults
        val doc = runCatching { XmlHelper.parseXml(themeBytes) }.getOrNull() ?: return defaults
        val clrScheme = doc.documentElement.descendantsByLocalName("clrScheme").firstOrNull() ?: return defaults
        val slotNames = listOf(
            "lt1", "dk1", "lt2", "dk2",
            "accent1", "accent2", "accent3", "accent4", "accent5", "accent6",
            "hlink", "folHlink"
        )
        return slotNames.mapIndexed { idx, slot ->
            val el = clrScheme.firstChildElement(slot)
            val srgb = el?.firstChildElement("srgbClr")?.attrByLocalName("val")
            val sys = el?.firstChildElement("sysClr")?.attrByLocalName("lastClr")
            normalizeArgbToHex(srgb) ?: normalizeArgbToHex(sys) ?: defaults[idx]
        }
    }

    /**
     * Applies Microsoft Office OpenXML HLS tint transformation to a base #RRGGBB color.
     */
    internal fun applyThemeTint(hex: String, tint: Double): String {
        val clean = hex.removePrefix("#")
        if (clean.length != 6 || abs(tint) < 0.001) return hex
        val r = (clean.substring(0, 2).toIntOrNull(16) ?: return hex) / 255.0
        val g = (clean.substring(2, 4).toIntOrNull(16) ?: return hex) / 255.0
        val b = (clean.substring(4, 6).toIntOrNull(16) ?: return hex) / 255.0

        val cMax = max(r, max(g, b))
        val cMin = min(r, min(g, b))
        val delta = cMax - cMin
        var l = (cMax + cMin) / 2.0
        val s = if (delta == 0.0) 0.0 else delta / (1.0 - abs(2.0 * l - 1.0))
        val h = when {
            delta == 0.0 -> 0.0
            cMax == r -> ((g - b) / delta) % 6.0
            cMax == g -> ((b - r) / delta) + 2.0
            else -> ((r - g) / delta) + 4.0
        } * 60.0
        val hNorm = if (h < 0.0) h + 360.0 else h

        l = if (tint < 0.0) {
            l * (1.0 + tint)
        } else {
            l * (1.0 - tint) + tint
        }.coerceIn(0.0, 1.0)

        val c = (1.0 - abs(2.0 * l - 1.0)) * s
        val x = c * (1.0 - abs(((hNorm / 60.0) % 2.0) - 1.0))
        val m = l - c / 2.0
        val (rr, gg, bb) = when {
            hNorm < 60.0 -> Triple(c, x, 0.0)
            hNorm < 120.0 -> Triple(x, c, 0.0)
            hNorm < 180.0 -> Triple(0.0, c, x)
            hNorm < 240.0 -> Triple(0.0, x, c)
            hNorm < 300.0 -> Triple(x, 0.0, c)
            else -> Triple(c, 0.0, x)
        }
        val rOut = ((rr + m) * 255.0).roundToInt().coerceIn(0, 255)
        val gOut = ((gg + m) * 255.0).roundToInt().coerceIn(0, 255)
        val bOut = ((bb + m) * 255.0).roundToInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%02X%02X", rOut, gOut, bOut)
    }

    private fun resolveColorElement(el: Element?, themeColors: List<String>): String? {
        if (el == null) return null
        val auto = el.attrByLocalName("auto")
        if (auto == "1" || auto.equals("true", true)) return null

        val rgbHex = normalizeArgbToHex(el.attrByLocalName("rgb"))
        val themeIdx = el.attrByLocalName("theme").toIntOrNull()
        val indexedIdx = el.attrByLocalName("indexed").toIntOrNull()
        val tint = el.attrByLocalName("tint").toDoubleOrNull() ?: 0.0

        val baseHex = when {
            rgbHex != null -> rgbHex
            themeIdx != null && themeIdx in themeColors.indices -> themeColors[themeIdx]
            indexedIdx != null && indexedIdx in INDEXED_COLORS.indices -> INDEXED_COLORS[indexedIdx]
            else -> null
        } ?: return null

        return if (abs(tint) >= 0.001) applyThemeTint(baseHex, tint) else baseHex
    }

    private fun parseSharedStrings(bytes: ByteArray?): List<String> {
        if (bytes == null) return emptyList()
        val doc = runCatching { XmlHelper.parseXml(bytes) }.getOrNull() ?: return emptyList()
        val list = ArrayList<String>()
        for (si in doc.documentElement.childElements("si")) {
            val sb = StringBuilder()
            val directT = si.firstChildElement("t")
            if (directT != null) {
                sb.append(directT.textContent ?: "")
            } else {
                for (r in si.childElements("r")) {
                    sb.append(r.firstChildElement("t")?.textContent ?: "")
                }
            }
            list.add(sb.toString())
        }
        return list
    }

    private fun parseStyles(stylesBytes: ByteArray?, themeColors: List<String>): ParsedStyles {
        if (stylesBytes == null) return ParsedStyles(emptyMap(), emptyMap(), emptySet())
        val doc = runCatching { XmlHelper.parseXml(stylesBytes) }.getOrNull()
            ?: return ParsedStyles(emptyMap(), emptyMap(), emptySet())

        val numFmts = HashMap<Int, String>(BUILTIN_NUM_FMTS)
        val customDateFmtIds = HashSet<Int>()
        doc.documentElement.firstChildElement("numFmts")?.childElements("numFmt")?.forEach { fmt ->
            val id = fmt.attrByLocalName("numFmtId").toIntOrNull() ?: return@forEach
            val code = fmt.attrByLocalName("formatCode")
            if (code.isNotBlank()) {
                numFmts[id] = code
                if (looksLikeDateFormat(code.lowercase(Locale.ROOT))) customDateFmtIds.add(id)
            }
        }

        data class FontMeta(
            val bold: Boolean,
            val italic: Boolean,
            val underline: Boolean,
            val colorHex: String?,
            val sizePt: Float?,
            val family: String?
        )
        val fonts = doc.documentElement.firstChildElement("fonts")?.childElements("font")?.map { f ->
            val bold = f.firstChildElement("b")?.let { it.attrByLocalName("val") != "0" } ?: false
            val italic = f.firstChildElement("i")?.let { it.attrByLocalName("val") != "0" } ?: false
            val underline = f.firstChildElement("u")?.let { it.attrByLocalName("val").lowercase(Locale.ROOT) != "none" } ?: false
            val colorHex = resolveColorElement(f.firstChildElement("color"), themeColors)
            val sz = f.firstChildElement("sz")?.attrByLocalName("val")?.toFloatOrNull()?.takeIf { it in 7f..48f }
            val family = f.firstChildElement("name")?.attrByLocalName("val")?.trim()?.takeIf { it.isNotEmpty() }
            FontMeta(bold, italic, underline, colorHex, sz, family)
        }.orEmpty()
        val defaultFontFamily = fonts.firstOrNull()?.family

        val fills = doc.documentElement.firstChildElement("fills")?.childElements("fill")?.map { fill ->
            val pf = fill.firstChildElement("patternFill")
            val pattern = pf?.attrByLocalName("patternType").orEmpty()
            if (pattern == "solid") {
                resolveColorElement(pf?.firstChildElement("fgColor"), themeColors)
                    ?: resolveColorElement(pf?.firstChildElement("bgColor"), themeColors)
            } else null
        }.orEmpty()

        data class BorderMeta(val top: String?, val right: String?, val bottom: String?, val left: String?)
        fun parseSideBorder(sideEl: Element?): String? {
            if (sideEl == null) return null
            val style = sideEl.attrByLocalName("style").lowercase(Locale.ROOT)
            if (style.isBlank() || style == "none") return null
            val width = when {
                style.contains("thick") -> "2px"
                style.contains("medium") -> "1.5px"
                else -> "1px"
            }
            val lineType = when {
                style.contains("dashed") -> "dashed"
                style.contains("dotted") -> "dotted"
                style == "double" -> "double"
                else -> "solid"
            }
            val col = resolveColorElement(sideEl.firstChildElement("color"), themeColors) ?: "#94A3B8"
            return "$width $lineType $col"
        }
        val borders = doc.documentElement.firstChildElement("borders")?.childElements("border")?.map { b ->
            BorderMeta(
                top = parseSideBorder(b.firstChildElement("top")),
                right = parseSideBorder(b.firstChildElement("right")),
                bottom = parseSideBorder(b.firstChildElement("bottom")),
                left = parseSideBorder(b.firstChildElement("left"))
            )
        }.orEmpty()

        val dateXfIndices = HashSet<Int>()
        val xfNumFmtCodes = HashMap<Int, String>()
        val xfStyles = HashMap<Int, SpreadsheetCellStyle>()
        doc.documentElement.firstChildElement("cellXfs")?.childElements("xf")?.forEachIndexed { idx, xf ->
            val fmtId = xf.attrByLocalName("numFmtId").toIntOrNull() ?: 0
            numFmts[fmtId]?.let { xfNumFmtCodes[idx] = it }
            if (fmtId in 14..22 || fmtId in 45..47 || fmtId in customDateFmtIds) {
                dateXfIndices.add(idx)
            }
            val fontIdx = xf.attrByLocalName("fontId").toIntOrNull() ?: -1
            val fillIdx = xf.attrByLocalName("fillId").toIntOrNull() ?: -1
            val borderIdx = xf.attrByLocalName("borderId").toIntOrNull() ?: -1
            val font = fonts.getOrNull(fontIdx)
            val fillHex = if (fillIdx >= 2) fills.getOrNull(fillIdx) else null // Excel reserves fillId 0=none, 1=gray125
            val border = borders.getOrNull(borderIdx)

            val alignEl = xf.firstChildElement("alignment")
            val alignAttr = alignEl?.attrByLocalName("horizontal")?.lowercase(Locale.ROOT).orEmpty()
            val align = when (alignAttr) {
                "center", "centercontinuous" -> "center"
                "right" -> "right"
                "justify" -> "justify"
                else -> "left"
            }
            val vAlignAttr = alignEl?.attrByLocalName("vertical")?.lowercase(Locale.ROOT).orEmpty()
            val vAlign = when (vAlignAttr) {
                "top" -> "top"
                "bottom" -> "bottom"
                else -> "middle"
            }
            val wrapText = alignEl?.attrByLocalName("wrapText") == "1" ||
                alignEl?.attrByLocalName("wrapText").equals("true", true)

            val hasCustomFont = font?.family != null && !font.family.equals(defaultFontFamily, ignoreCase = true)
            if (fillHex != null || font?.bold == true || font?.italic == true || font?.underline == true ||
                font?.colorHex != null || font?.sizePt != null || hasCustomFont || align != "left" || wrapText ||
                border?.top != null || border?.right != null || border?.bottom != null || border?.left != null
            ) {
                xfStyles[idx] = SpreadsheetCellStyle(
                    fillHex = fillHex,
                    textColorHex = font?.colorHex,
                    bold = font?.bold == true,
                    italic = font?.italic == true,
                    underline = font?.underline == true,
                    align = align,
                    vAlign = vAlign,
                    wrapText = wrapText,
                    fontSizePt = font?.sizePt,
                    fontFamily = font?.family,
                    borderTop = border?.top,
                    borderRight = border?.right,
                    borderBottom = border?.bottom,
                    borderLeft = border?.left
                )
            }
        }
        return ParsedStyles(xfNumFmtCodes, xfStyles, dateXfIndices, defaultFontFamily)
    }

    private fun normalizeArgbToHex(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("#").orEmpty()
        val rgb = when (cleaned.length) {
            8 -> cleaned.substring(2)
            6 -> cleaned
            else -> return null
        }
        if (rgb.equals("000000", true) && cleaned.startsWith("00")) return null
        return if (rgb.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#${rgb.uppercase(Locale.ROOT)}"
        } else null
    }

    private fun looksLikeDateFormat(code: String): Boolean {
        val cleaned = code.replace(Regex("\"[^\"]*\""), "").replace(Regex("\\[[^]]*]"), "")
        return (cleaned.contains("yy") || cleaned.contains("dd") || cleaned.contains("mm") || cleaned.contains("hh")) &&
            !cleaned.contains("#") &&
            !cleaned.contains("0.0")
    }

    private fun parseWorksheet(
        name: String,
        bytes: ByteArray,
        sharedStrings: List<String>,
        styles: ParsedStyles,
        externalRels: Map<String, String>
    ): SpreadsheetSheet {
        val doc = XmlHelper.parseXml(bytes)
        val root = doc.documentElement
        val sheetData = root.firstChildElement("sheetData")
            ?: return SpreadsheetSheet(name, emptyList(), 0)

        var frozenRows = 0
        var frozenCols = 0
        val sheetView = root.firstChildElement("sheetViews")?.firstChildElement("sheetView")
        val paneEl = sheetView?.firstChildElement("pane")
        val paneState = paneEl?.attrByLocalName("state")?.lowercase(Locale.ROOT).orEmpty()
        if (paneState.startsWith("frozen")) {
            frozenRows = (paneEl?.attrByLocalName("ySplit")?.toFloatOrNull()?.roundToInt() ?: 0).coerceIn(0, 6)
            frozenCols = (paneEl?.attrByLocalName("xSplit")?.toFloatOrNull()?.roundToInt() ?: 0).coerceIn(0, 3)
        }

        val colWidthMap = HashMap<Int, Float>()
        val customWidthCols = HashSet<Int>()
        val hiddenCols = HashSet<Int>()
        root.firstChildElement("cols")?.childElements("col")?.forEach { colEl ->
            val minC = (colEl.attrByLocalName("min").toIntOrNull() ?: return@forEach) - 1
            val maxC = (colEl.attrByLocalName("max").toIntOrNull() ?: minC + 1) - 1
            val isHidden = colEl.attrByLocalName("hidden") == "1" || colEl.attrByLocalName("hidden").equals("true", true)
            val width = colEl.attrByLocalName("width").toFloatOrNull()
            val isCustom = colEl.attrByLocalName("customWidth").let { it == "1" || it.equals("true", true) } ||
                colEl.attrByLocalName("bestFit").let { it == "1" || it.equals("true", true) }
            for (c in minC..minOf(maxC, MAX_COLS_PER_SHEET - 1)) {
                if (c < 0) continue
                if (isHidden) hiddenCols.add(c)
                if (width != null) {
                    val safeW = width.coerceIn(3f, 95f)
                    colWidthMap[c] = safeW
                    if (isCustom || safeW >= 14f) customWidthCols.add(c)
                }
            }
        }

        val merges = ArrayList<SpreadsheetMerge>()
        root.firstChildElement("mergeCells")?.childElements("mergeCell")?.forEach { mEl ->
            val ref = mEl.attrByLocalName("ref")
            val parts = ref.split(':')
            if (parts.size == 2) {
                val c1 = TextNormalizeUtils.parseColumnReference(parts[0])
                val r1 = parts[0].dropWhile { it.isLetter() }.toIntOrNull()?.minus(1) ?: -1
                val c2 = TextNormalizeUtils.parseColumnReference(parts[1])
                val r2 = parts[1].dropWhile { it.isLetter() }.toIntOrNull()?.minus(1) ?: -1
                if (c1 >= 0 && r1 >= 0 && c2 >= c1 && r2 >= r1 && r1 < MAX_ROWS_PER_SHEET && c1 < MAX_COLS_PER_SHEET) {
                    merges.add(SpreadsheetMerge(r1, minOf(r2, MAX_ROWS_PER_SHEET - 1), c1, minOf(c2, MAX_COLS_PER_SHEET - 1)))
                }
            }
        }

        val hyperlinks = HashMap<Long, String>()
        root.firstChildElement("hyperlinks")?.childElements("hyperlink")?.forEach { hEl ->
            val ref = hEl.attrByLocalName("ref").trim()
            val rId = hEl.attrByLocalName("id").trim()
            val targetUrl = externalRels[rId] ?: return@forEach
            val boundsParts = ref.split(':')
            if (boundsParts.size == 2) {
                val c1 = TextNormalizeUtils.parseColumnReference(boundsParts[0])
                val r1 = boundsParts[0].dropWhile { it.isLetter() }.toIntOrNull()?.minus(1) ?: -1
                val c2 = TextNormalizeUtils.parseColumnReference(boundsParts[1])
                val r2 = boundsParts[1].dropWhile { it.isLetter() }.toIntOrNull()?.minus(1) ?: -1
                if (c1 >= 0 && r1 >= 0 && c2 >= c1 && r2 >= r1) {
                    for (rr in r1..minOf(r2, MAX_ROWS_PER_SHEET - 1)) {
                        for (cc in c1..minOf(c2, MAX_COLS_PER_SHEET - 1)) {
                            hyperlinks[SpreadsheetSheet.cellKey(rr, cc)] = targetUrl
                        }
                    }
                }
            } else {
                val c = TextNormalizeUtils.parseColumnReference(ref)
                val r = ref.dropWhile { it.isLetter() }.toIntOrNull()?.minus(1) ?: -1
                if (c >= 0 && r >= 0 && r < MAX_ROWS_PER_SHEET && c < MAX_COLS_PER_SHEET) {
                    hyperlinks[SpreadsheetSheet.cellKey(r, c)] = targetUrl
                }
            }
        }

        val rowMap = LinkedHashMap<Int, MutableMap<Int, String>>()
        val cellStyles = HashMap<Long, SpreadsheetCellStyle>()
        val formulas = HashMap<Long, String>()
        val rowHeightsPt = HashMap<Int, Float>()
        val hiddenRows = HashSet<Int>()
        var hasExplicitStyles = false
        var maxRowIdx = -1
        var maxColIdx = -1
        var truncated = false

        for (rowEl in sheetData.childElements("row")) {
            val rowAttr = rowEl.attrByLocalName("r").toIntOrNull()
            val rowIdx = if (rowAttr != null && rowAttr > 0) rowAttr - 1 else maxRowIdx + 1
            if (rowIdx >= MAX_ROWS_PER_SHEET) {
                truncated = true
                continue
            }
            if (rowIdx > maxRowIdx) maxRowIdx = rowIdx
            if (rowEl.attrByLocalName("hidden") == "1" || rowEl.attrByLocalName("hidden").equals("true", true)) {
                hiddenRows.add(rowIdx)
            }
            val ht = rowEl.attrByLocalName("ht").toFloatOrNull()
            if (ht != null && ht in 10f..220f) {
                rowHeightsPt[rowIdx] = ht
            }

            val cols = rowMap.getOrPut(rowIdx) { LinkedHashMap() }
            var fallbackCol = 0

            for (cEl in rowEl.childElements("c")) {
                val ref = cEl.attrByLocalName("r")
                val parsedCol = if (ref.isNotBlank()) TextNormalizeUtils.parseColumnReference(ref) else -1
                val colIdx = if (parsedCol >= 0) parsedCol else fallbackCol
                fallbackCol = colIdx + 1
                if (colIdx >= MAX_COLS_PER_SHEET) continue
                if (colIdx > maxColIdx) maxColIdx = colIdx

                val key = SpreadsheetSheet.cellKey(rowIdx, colIdx)
                val fText = cEl.firstChildElement("f")?.textContent?.trim().orEmpty()
                if (fText.isNotEmpty()) {
                    formulas[key] = if (fText.startsWith("=")) fText else "=$fText"
                }

                val (value, isNumeric) = extractCellValue(cEl, sharedStrings, styles)
                if (value.isNotEmpty()) {
                    cols[colIdx] = value
                }
                val styleIdx = cEl.attrByLocalName("s").toIntOrNull()
                val baseStyle = styleIdx?.let { styles.xfStyles[it] }
                if (baseStyle?.fillHex != null || baseStyle?.bold == true ||
                    baseStyle?.borderTop != null || baseStyle?.borderBottom != null ||
                    baseStyle?.borderLeft != null || baseStyle?.borderRight != null
                ) {
                    hasExplicitStyles = true
                }
                if (baseStyle != null || isNumeric) {
                    val effective = (baseStyle ?: SpreadsheetCellStyle()).copy(
                        isNumber = isNumeric,
                        align = if (baseStyle != null && baseStyle.align != "left") baseStyle.align
                        else if (isNumeric) "right" else "left"
                    )
                    cellStyles[key] = effective
                }
            }
        }

        if (maxRowIdx < 0 || maxColIdx < 0) {
            return SpreadsheetSheet(name, emptyList(), 0)
        }

        val colCount = maxColIdx + 1
        val rows = ArrayList<List<String>>(maxRowIdx + 1)
        for (r in 0..maxRowIdx) {
            val cols = rowMap[r]
            if (cols == null) {
                rows.add(List(colCount) { "" })
            } else {
                rows.add(List(colCount) { c -> cols[c].orEmpty() })
            }
        }

        while (rows.isNotEmpty() && rows.last().all { it.isEmpty() }) {
            rows.removeAt(rows.lastIndex)
        }

        val widths = List(colCount) { c -> colWidthMap[c] ?: 0f }

        return SpreadsheetSheet(
            name = name,
            rows = rows,
            maxColumns = colCount,
            truncated = truncated,
            colWidthsChars = widths,
            customWidthCols = customWidthCols,
            merges = merges,
            cellStyles = cellStyles,
            formulas = formulas,
            hyperlinks = hyperlinks,
            rowHeightsPt = rowHeightsPt,
            hiddenRows = hiddenRows,
            hiddenCols = hiddenCols,
            frozenRows = frozenRows,
            frozenCols = frozenCols,
            hasExplicitStyles = hasExplicitStyles,
            defaultFontFamily = styles.defaultFontFamily
        )
    }

    private fun extractCellValue(
        cEl: Element,
        sharedStrings: List<String>,
        styles: ParsedStyles
    ): Pair<String, Boolean> {
        val type = cEl.attrByLocalName("t")
        val styleIdx = cEl.attrByLocalName("s").toIntOrNull()
        val vText = cEl.firstChildElement("v")?.textContent.orEmpty()

        return when (type) {
            "s" -> {
                val idx = vText.trim().toIntOrNull()
                (if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else "") to false
            }
            "inlineStr" -> {
                val isEl = cEl.firstChildElement("is") ?: return "" to false
                val directT = isEl.firstChildElement("t")
                val str = if (directT != null) {
                    directT.textContent.orEmpty()
                } else {
                    isEl.childElements("r").joinToString("") { it.firstChildElement("t")?.textContent.orEmpty() }
                }
                str to false
            }
            "str", "e" -> vText to false
            "b" -> (if (vText.trim() == "1") "TRUE" else "FALSE") to false
            else -> {
                if (vText.isBlank()) return "" to false
                val numeric = vText.trim().toDoubleOrNull() ?: return vText to false
                val fmtCode = styleIdx?.let { styles.xfNumFmtCodes[it] }
                if (styleIdx != null && styleIdx in styles.dateStyleIndices && numeric in 0.0..2958465.0) {
                    formatExcelSerialDate(numeric, fmtCode) to false
                } else {
                    formatByNumFmt(vText.trim(), numeric, fmtCode) to true
                }
            }
        }
    }

    internal fun formatByNumFmt(raw: String, value: Double, formatCode: String?): String {
        if (formatCode.isNullOrBlank() || formatCode.equals("General", ignoreCase = true)) {
            return formatNumberCleanly(raw, value)
        }
        val firstSection = formatCode.substringBefore(';')
        val cleaned = firstSection
            .replace(Regex("\\[[^]]*]"), "")
            .replace("_)", "")
            .replace("_(", "")
            .replace("* ", "")
            .replace("\\", "")

        // Extract optional currency token (₫, VND, $, €, £, ¥)
        val currencySymbol = when {
            firstSection.contains("₫") -> " ₫"
            firstSection.contains("VND", ignoreCase = true) -> " VND"
            firstSection.contains("$") && !firstSection.contains("[$-") -> "$"
            firstSection.contains("€") -> "€"
            else -> ""
        }

        // Percentage format
        if (cleaned.contains('%')) {
            val pct = value * 100.0
            val decimals = countDecimalZeros(cleaned)
            val pattern = if (decimals > 0) "0." + "0".repeat(decimals) else "0"
            val df = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
            return "${df.format(pct)}%"
        }

        // Grouping / fixed decimals
        val hasGrouping = cleaned.contains(',')
        val decimals = countDecimalZeros(cleaned)
        if (hasGrouping || decimals > 0 || currencySymbol.isNotEmpty()) {
            val intPart = if (hasGrouping) "#,##0" else "0"
            val decPart = if (decimals > 0) "." + "0".repeat(decimals) else ""
            val df = DecimalFormat(intPart + decPart, DecimalFormatSymbols(Locale.US))
            val formatted = df.format(value)
            return when {
                currencySymbol == "$" || currencySymbol == "€" -> "$currencySymbol$formatted"
                currencySymbol.isNotEmpty() -> "$formatted$currencySymbol"
                else -> formatted
            }
        }
        return formatNumberCleanly(raw, value)
    }

    private fun countDecimalZeros(cleanedFmt: String): Int {
        val dotIdx = cleanedFmt.indexOf('.')
        if (dotIdx < 0) return 0
        var count = 0
        for (i in (dotIdx + 1) until cleanedFmt.length) {
            val ch = cleanedFmt[i]
            if (ch == '0' || ch == '#') count++ else break
        }
        return count.coerceIn(0, 4)
    }

    private fun formatNumberCleanly(raw: String, value: Double): String {
        if (value % 1.0 == 0.0 && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
            return value.toLong().toString()
        }
        return runCatching {
            BigDecimal(raw).stripTrailingZeros().toPlainString()
        }.getOrElse { value.toString() }
    }

    private fun formatExcelSerialDate(serial: Double, formatCode: String?): String {
        val wholeDays = serial.toInt()
        val fracDay = (serial - wholeDays).coerceIn(0.0, 0.999999)
        val totalSeconds = (fracDay * 86400.0).roundToInt()
        val lower = formatCode?.lowercase(Locale.ROOT).orEmpty()

        // Pure time value (< 1 day and time format)
        if (wholeDays == 0 && (lower.contains("h") || lower.contains(":s") || lower.contains("m:s"))) {
            val hh = totalSeconds / 3600
            val mm = (totalSeconds % 3600) / 60
            return String.format(Locale.US, "%02d:%02d", hh, mm)
        }

        val adjustedDays = if (wholeDays >= 60) wholeDays - 1 else wholeDays
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(1899, Calendar.DECEMBER, 31, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, adjustedDays)
        cal.add(Calendar.SECOND, totalSeconds)

        val pattern = when {
            lower.contains("hh") && (lower.contains("dd") || lower.contains("yy")) -> "dd/MM/yyyy HH:mm"
            lower.contains("yyyy-mm-dd") -> "yyyy-MM-dd"
            else -> "dd/MM/yyyy"
        }
        val sdf = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(cal.time)
    }

    private fun decodeUtf8StrippingBom(bytes: ByteArray): String {
        val text = String(bytes, Charsets.UTF_8)
        return if (text.startsWith("\uFEFF")) text.substring(1) else text
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val commas = firstLine.count { it == ',' }
        val semis = firstLine.count { it == ';' }
        val tabs = firstLine.count { it == '\t' }
        return when {
            tabs >= commas && tabs >= semis && tabs > 0 -> '\t'
            semis > commas -> ';'
            else -> ','
        }
    }

    private fun parseDelimitedText(text: String, delimiter: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var currentRow = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            cell.append('"')
                            i += 1
                        } else {
                            inQuotes = false
                        }
                    } else {
                        cell.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    currentRow.add(cell.toString())
                    cell.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') i += 1
                    currentRow.add(cell.toString())
                    cell.setLength(0)
                    rows.add(currentRow)
                    currentRow = ArrayList()
                }
                ch == '\n' -> {
                    currentRow.add(cell.toString())
                    cell.setLength(0)
                    rows.add(currentRow)
                    currentRow = ArrayList()
                }
                else -> cell.append(ch)
            }
            i += 1
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            rows.add(currentRow)
        }
        return rows
    }
}
