package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.InputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object SpreadsheetParser {

    private const val MAX_ROWS_PER_SHEET = 5000
    private const val MAX_COLS_PER_SHEET = 150

    private data class ParsedStyles(
        val dateStyleIndices: Set<Int>,
        val xfStyles: Map<Int, SpreadsheetCellStyle>
    )

    fun parseXlsx(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long
    ): ParsedDocument.SpreadsheetDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val styles = parseStyles(entries["xl/styles.xml"])
        val workbookRels = XmlHelper.parseRelationships(entries["xl/_rels/workbook.xml.rels"], "xl")

        val sheetTargets = ArrayList<Pair<String, String>>()
        val workbookBytes = entries["xl/workbook.xml"]
        if (workbookBytes != null) {
            val wbDoc = XmlHelper.parseXml(workbookBytes)
            val sheetsEl = wbDoc.documentElement.firstChildElement("sheets")
            for (sheetEl in sheetsEl?.childElements("sheet").orEmpty()) {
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
            parseWorksheet(name, bytes, sharedStrings, styles)
        }

        return ParsedDocument.SpreadsheetDocument(
            title = title,
            format = DocFormat.XLSX,
            sizeBytes = sizeBytes,
            sheets = parsedSheets
        )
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
                    truncated = rows.size > MAX_ROWS_PER_SHEET
                )
            )
        )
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

    private fun parseStyles(stylesBytes: ByteArray?): ParsedStyles {
        if (stylesBytes == null) return ParsedStyles(emptySet(), emptyMap())
        val doc = runCatching { XmlHelper.parseXml(stylesBytes) }.getOrNull()
            ?: return ParsedStyles(emptySet(), emptyMap())

        val customDateFmtIds = HashSet<Int>()
        doc.documentElement.firstChildElement("numFmts")?.childElements("numFmt")?.forEach { fmt ->
            val id = fmt.attrByLocalName("numFmtId").toIntOrNull() ?: return@forEach
            val code = fmt.attrByLocalName("formatCode").lowercase(Locale.ROOT)
            if (looksLikeDateFormat(code)) customDateFmtIds.add(id)
        }

        // Fonts: (bold, italic, rgbHex)
        data class FontMeta(val bold: Boolean, val italic: Boolean, val colorHex: String?)
        val fonts = doc.documentElement.firstChildElement("fonts")?.childElements("font")?.map { f ->
            val bold = f.firstChildElement("b") != null
            val italic = f.firstChildElement("i") != null
            val colorHex = normalizeArgbToHex(f.firstChildElement("color")?.attrByLocalName("rgb"))
            FontMeta(bold, italic, colorHex)
        }.orEmpty()

        // Fills: background RGB hex
        val fills = doc.documentElement.firstChildElement("fills")?.childElements("fill")?.map { fill ->
            val pf = fill.firstChildElement("patternFill")
            val pattern = pf?.attrByLocalName("patternType").orEmpty()
            if (pattern == "solid") {
                normalizeArgbToHex(pf?.firstChildElement("fgColor")?.attrByLocalName("rgb"))
                    ?: normalizeArgbToHex(pf?.firstChildElement("bgColor")?.attrByLocalName("rgb"))
            } else null
        }.orEmpty()

        val dateXfIndices = HashSet<Int>()
        val xfStyles = HashMap<Int, SpreadsheetCellStyle>()
        doc.documentElement.firstChildElement("cellXfs")?.childElements("xf")?.forEachIndexed { idx, xf ->
            val fmtId = xf.attrByLocalName("numFmtId").toIntOrNull() ?: 0
            if (fmtId in 14..22 || fmtId in 45..47 || fmtId in customDateFmtIds) {
                dateXfIndices.add(idx)
            }
            val fontIdx = xf.attrByLocalName("fontId").toIntOrNull() ?: -1
            val fillIdx = xf.attrByLocalName("fillId").toIntOrNull() ?: -1
            val font = fonts.getOrNull(fontIdx)
            val fillHex = fills.getOrNull(fillIdx)
            val alignAttr = xf.firstChildElement("alignment")?.attrByLocalName("horizontal")?.lowercase(Locale.ROOT).orEmpty()
            val align = when (alignAttr) {
                "center", "centercontinuous" -> "center"
                "right" -> "right"
                else -> "left"
            }
            if (fillHex != null || font?.bold == true || font?.italic == true || font?.colorHex != null || align != "left") {
                xfStyles[idx] = SpreadsheetCellStyle(
                    fillHex = fillHex,
                    textColorHex = font?.colorHex,
                    bold = font?.bold == true,
                    italic = font?.italic == true,
                    align = align
                )
            }
        }
        return ParsedStyles(dateXfIndices, xfStyles)
    }

    private fun normalizeArgbToHex(raw: String?): String? {
        val cleaned = raw?.trim()?.removePrefix("#").orEmpty()
        val rgb = when (cleaned.length) {
            8 -> cleaned.substring(2) // strip alpha FF
            6 -> cleaned
            else -> return null
        }
        if (rgb.equals("000000", true) && cleaned.startsWith("00")) return null
        return if (rgb.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            "#${rgb.uppercase(Locale.ROOT)}"
        } else null
    }

    private fun looksLikeDateFormat(code: String): Boolean {
        val cleaned = code.replace(Regex("\"[^\"]*\""), "")
        return (cleaned.contains("yy") || cleaned.contains("dd") || cleaned.contains("mm")) &&
            !cleaned.contains("#") &&
            !cleaned.contains("0.0")
    }

    private fun parseWorksheet(
        name: String,
        bytes: ByteArray,
        sharedStrings: List<String>,
        styles: ParsedStyles
    ): SpreadsheetSheet {
        val doc = XmlHelper.parseXml(bytes)
        val root = doc.documentElement
        val sheetData = root.firstChildElement("sheetData")
            ?: return SpreadsheetSheet(name, emptyList(), 0)

        // Parse explicit column widths (<cols><col min max width/>)
        val colWidthMap = HashMap<Int, Float>()
        root.firstChildElement("cols")?.childElements("col")?.forEach { colEl ->
            val minC = (colEl.attrByLocalName("min").toIntOrNull() ?: return@forEach) - 1
            val maxC = (colEl.attrByLocalName("max").toIntOrNull() ?: minC + 1) - 1
            val width = colEl.attrByLocalName("width").toFloatOrNull() ?: return@forEach
            val clamped = width.coerceIn(5f, 48f)
            for (c in minC..minOf(maxC, MAX_COLS_PER_SHEET - 1)) {
                if (c >= 0) colWidthMap[c] = clamped
            }
        }

        // Parse merged cell regions (<mergeCells><mergeCell ref="A1:C1"/></mergeCells>)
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

        val rowMap = LinkedHashMap<Int, MutableMap<Int, String>>()
        val cellStyles = HashMap<Long, SpreadsheetCellStyle>()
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
            val cols = rowMap.getOrPut(rowIdx) { LinkedHashMap() }
            var fallbackCol = 0

            for (cEl in rowEl.childElements("c")) {
                val ref = cEl.attrByLocalName("r")
                val parsedCol = if (ref.isNotBlank()) TextNormalizeUtils.parseColumnReference(ref) else -1
                val colIdx = if (parsedCol >= 0) parsedCol else fallbackCol
                fallbackCol = colIdx + 1
                if (colIdx >= MAX_COLS_PER_SHEET) continue
                if (colIdx > maxColIdx) maxColIdx = colIdx

                val (value, isNumeric) = extractCellValue(cEl, sharedStrings, styles.dateStyleIndices)
                if (value.isNotEmpty()) {
                    cols[colIdx] = value
                }
                val styleIdx = cEl.attrByLocalName("s").toIntOrNull()
                val baseStyle = styleIdx?.let { styles.xfStyles[it] }
                if (baseStyle != null || isNumeric) {
                    val effective = (baseStyle ?: SpreadsheetCellStyle()).copy(
                        isNumber = isNumeric,
                        align = if (baseStyle != null && baseStyle.align != "left") baseStyle.align
                        else if (isNumeric) "right" else "left"
                    )
                    cellStyles[SpreadsheetSheet.cellKey(rowIdx, colIdx)] = effective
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
            merges = merges,
            cellStyles = cellStyles
        )
    }

    private fun extractCellValue(
        cEl: Element,
        sharedStrings: List<String>,
        dateStyleIndices: Set<Int>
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
                if (styleIdx != null && styleIdx in dateStyleIndices && numeric in 1.0..2958465.0) {
                    formatExcelSerialDate(numeric) to false
                } else {
                    formatNumberCleanly(vText.trim(), numeric) to true
                }
            }
        }
    }

    private fun formatNumberCleanly(raw: String, value: Double): String {
        if (value % 1.0 == 0.0 && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
            return value.toLong().toString()
        }
        return runCatching {
            BigDecimal(raw).stripTrailingZeros().toPlainString()
        }.getOrElse { value.toString() }
    }

    private fun formatExcelSerialDate(serial: Double): String {
        val wholeDays = serial.toInt()
        val adjustedDays = if (wholeDays >= 60) wholeDays - 1 else wholeDays
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(1899, Calendar.DECEMBER, 31, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, adjustedDays)
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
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
