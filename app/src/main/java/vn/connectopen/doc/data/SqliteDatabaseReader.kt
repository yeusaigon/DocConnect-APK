package vn.connectopen.doc.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * Pure Android OS SQLite reader (0 KB external dependencies) that inspects local .sqlite/.db files
 * in strict READ_ONLY mode and maps every table into Google-Sheets-style SpreadsheetSheet tabs.
 */
object SqliteDatabaseReader {

    private const val MAX_TABLES = 24
    private const val MAX_ROWS_PER_TABLE = 250
    private const val MAX_COLUMNS = 40

    fun parse(
        file: File,
        displayName: String,
        sizeBytes: Long
    ): ParsedDocument.SpreadsheetDocument {
        val sheets = ArrayList<SpreadsheetSheet>()
        val db = SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
        )
        db.use { database ->
            val tables = ArrayList<String>()
            database.rawQuery(
                "SELECT name FROM sqlite_master WHERE type IN ('table','view') " +
                    "AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata' ORDER BY name",
                null
            ).use { cursor ->
                while (cursor.moveToNext() && tables.size < MAX_TABLES) {
                    val tbl = cursor.getString(0)
                    if (!tbl.isNullOrBlank()) tables.add(tbl)
                }
            }

            tables.forEach { tableName ->
                val escapedName = tableName.replace("\"", "\"\"")
                val totalRows = runCatching {
                    database.rawQuery("SELECT COUNT(*) FROM \"$escapedName\"", null).use { c ->
                        if (c.moveToFirst()) c.getLong(0) else 0L
                    }
                }.getOrDefault(0L)

                val plainRows = ArrayList<List<String>>()
                val cellStyles = LinkedHashMap<Long, SpreadsheetCellStyle>()
                var maxCols = 0

                database.rawQuery("SELECT * FROM \"$escapedName\" LIMIT $MAX_ROWS_PER_TABLE", null).use { cursor ->
                    val colCount = cursor.columnCount.coerceAtMost(MAX_COLUMNS)
                    maxCols = colCount
                    if (colCount > 0) {
                        val headerPlain = ArrayList<String>(colCount)
                        val headerStyle = SpreadsheetCellStyle(
                            fillHex = "#0F766E",
                            textColorHex = "#FFFFFF",
                            bold = true,
                            align = "left",
                            wrapText = true,
                            borderBottom = "thin"
                        )
                        for (c in 0 until colCount) {
                            headerPlain.add(cursor.getColumnName(c).orEmpty())
                            cellStyles[SpreadsheetSheet.cellKey(0, c)] = headerStyle
                        }
                        plainRows.add(headerPlain)

                        var rowIdx = 1
                        while (cursor.moveToNext()) {
                            val rPlain = ArrayList<String>(colCount)
                            for (c in 0 until colCount) {
                                val cellValue = readCursorCell(cursor, c)
                                val isNum = cursor.getType(c) == Cursor.FIELD_TYPE_INTEGER ||
                                    cursor.getType(c) == Cursor.FIELD_TYPE_FLOAT
                                rPlain.add(cellValue)
                                if (isNum) {
                                    cellStyles[SpreadsheetSheet.cellKey(rowIdx, c)] = SpreadsheetCellStyle(
                                        align = "right",
                                        isNumber = true
                                    )
                                }
                            }
                            plainRows.add(rPlain)
                            rowIdx++
                        }
                    }
                }

                val widthsChars = (0 until maxCols).map { colIdx ->
                    val maxLen = plainRows.take(60).maxOfOrNull { r -> r.getOrNull(colIdx)?.length ?: 0 } ?: 8
                    (maxLen + 3f).coerceIn(8f, 34f)
                }

                val sheetLabel = if (totalRows > MAX_ROWS_PER_TABLE) {
                    "$tableName ($MAX_ROWS_PER_TABLE/$totalRows)"
                } else {
                    "$tableName ($totalRows)"
                }

                sheets.add(
                    SpreadsheetSheet(
                        name = sheetLabel,
                        rows = plainRows,
                        maxColumns = maxCols,
                        truncated = totalRows > MAX_ROWS_PER_TABLE,
                        colWidthsChars = widthsChars,
                        cellStyles = cellStyles,
                        frozenRows = 1,
                        hasExplicitStyles = true
                    )
                )
            }
        }

        if (sheets.isEmpty()) {
            sheets.add(
                SpreadsheetSheet(
                    name = "Database",
                    rows = listOf(listOf("Cơ sở dữ liệu trống hoặc chưa có bảng dữ liệu.")),
                    maxColumns = 1
                )
            )
        }

        return ParsedDocument.SpreadsheetDocument(
            title = displayName,
            format = DocFormat.SQLITE,
            sizeBytes = sizeBytes,
            sheets = sheets,
            sourceFilePath = file.absolutePath,
            useSheetJsEngine = false
        )
    }

    private fun readCursorCell(cursor: Cursor, colIndex: Int): String = when (cursor.getType(colIndex)) {
        Cursor.FIELD_TYPE_NULL -> ""
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(colIndex).toString()
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(colIndex).toString()
        Cursor.FIELD_TYPE_STRING -> cursor.getString(colIndex).orEmpty()
        Cursor.FIELD_TYPE_BLOB -> {
            val len = runCatching { cursor.getBlob(colIndex)?.size ?: 0 }.getOrDefault(0)
            "[BLOB $len bytes]"
        }
        else -> ""
    }
}
