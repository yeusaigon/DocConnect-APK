package vn.connectopen.doc.data

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object SpreadsheetParser {

    private const val MAX_ROWS_PER_SHEET = 5000
    private const val MAX_COLS_PER_SHEET = 150

    fun parseXlsx(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long
    ): ParsedDocument.SpreadsheetDocument {
        val entries = XmlHelper.unzipEntries(inputStream)
        val sharedStrings = parseSharedStrings(entries["xl/sharedStrings.xml"])
        val dateStyleIndices = parseDateCellStyleIndices(entries["xl/styles.xml"])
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
            parseWorksheet(name, bytes, sharedStrings, dateStyleIndices)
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

    private fun parseDateCellStyleIndices(stylesBytes: ByteArray?): Set<Int> {
        if (stylesBytes == null) return emptySet()
        val doc = runCatching { XmlHelper.parseXml(stylesBytes) }.getOrNull() ?: return emptySet()
        val customDateFmtIds = HashSet<Int>()
        val numFmtsEl = doc.documentElement.firstChildElement("numFmts")
        for (fmt in numFmtsEl?.childElements("numFmt").orEmpty()) {
            val id = fmt.attrByLocalName("numFmtId").toIntOrNull() ?: continue
            val code = fmt.attrByLocalName("formatCode").lowercase(Locale.ROOT)
            if (looksLikeDateFormat(code)) {
                customDateFmtIds.add(id)
            }
        }
        val dateXfIndices = HashSet<Int>()
        val cellXfs = doc.documentElement.firstChildElement("cellXfs")
        cellXfs?.childElements("xf")?.forEachIndexed { idx, xf ->
            val fmtId = xf.attrByLocalName("numFmtId").toIntOrNull() ?: return@forEachIndexed
            if (fmtId in 14..22 || fmtId in 45..47 || fmtId in customDateFmtIds) {
                dateXfIndices.add(idx)
            }
        }
        return dateXfIndices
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
        dateStyleIndices: Set<Int>
    ): SpreadsheetSheet {
        val doc = XmlHelper.parseXml(bytes)
        val sheetData = doc.documentElement.firstChildElement("sheetData")
            ?: return SpreadsheetSheet(name, emptyList(), 0)

        val rowMap = LinkedHashMap<Int, MutableMap<Int, String>>()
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

                val value = extractCellValue(cEl, sharedStrings, dateStyleIndices)
                if (value.isNotEmpty()) {
                    cols[colIdx] = value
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

        // Trim trailing completely empty rows
        while (rows.isNotEmpty() && rows.last().all { it.isEmpty() }) {
            rows.removeAt(rows.lastIndex)
        }

        return SpreadsheetSheet(
            name = name,
            rows = rows,
            maxColumns = colCount,
            truncated = truncated
        )
    }

    private fun extractCellValue(
        cEl: Element,
        sharedStrings: List<String>,
        dateStyleIndices: Set<Int>
    ): String {
        val type = cEl.attrByLocalName("t")
        val styleIdx = cEl.attrByLocalName("s").toIntOrNull()
        val vText = cEl.firstChildElement("v")?.textContent.orEmpty()

        return when (type) {
            "s" -> {
                val idx = vText.trim().toIntOrNull()
                if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
            }
            "inlineStr" -> {
                val isEl = cEl.firstChildElement("is") ?: return ""
                val directT = isEl.firstChildElement("t")
                if (directT != null) {
                    directT.textContent.orEmpty()
                } else {
                    isEl.childElements("r").joinToString("") { it.firstChildElement("t")?.textContent.orEmpty() }
                }
            }
            "str", "e" -> vText
            "b" -> if (vText.trim() == "1") "TRUE" else "FALSE"
            else -> {
                if (vText.isBlank()) return ""
                val numeric = vText.trim().toDoubleOrNull() ?: return vText
                if (styleIdx != null && styleIdx in dateStyleIndices && numeric in 1.0..2958465.0) {
                    formatExcelSerialDate(numeric)
                } else {
                    formatNumberCleanly(vText.trim(), numeric)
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
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(1899, Calendar.DECEMBER, 31)
            add(Calendar.DAY_OF_YEAR, adjustedDays)
        }
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(cal.time)
    }

    private fun decodeUtf8StrippingBom(bytes: ByteArray): String {
        val raw = String(bytes, Charsets.UTF_8)
        return if (raw.startsWith("\uFEFF")) raw.substring(1) else raw
    }

    private fun detectDelimiter(text: String): Char {
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val counts = listOf(',' , ';', '\t').associateWith { ch -> firstLine.count { it == ch } }
        return counts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: ','
    }

    private fun parseDelimitedText(text: String, delimiter: Char): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var currentRow = ArrayList<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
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
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(cell.toString())
                        cell.clear()
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') i += 1
                        currentRow.add(cell.toString())
                        cell.clear()
                        rows.add(currentRow)
                        currentRow = ArrayList()
                    }
                    '\n' -> {
                        currentRow.add(cell.toString())
                        cell.clear()
                        rows.add(currentRow)
                        currentRow = ArrayList()
                    }
                    else -> cell.append(ch)
                }
            }
            i += 1
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString())
            rows.add(currentRow)
        }
        return rows.filterNot { row -> row.size == 1 && row[0].isEmpty() }
    }
}
