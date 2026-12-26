package vn.connectopen.doc.data

import java.io.InputStream

/**
 * Extracts readable text runs from legacy 97-2003 OLE2 Office binaries (.doc/.xls/.ppt)
 * so users get a safe, honest quick-preview without multi-MB binary dependencies.
 */
object LegacyOfficeExtractor {

    fun parse(
        inputStream: InputStream,
        title: String,
        sizeBytes: Long
    ): ParsedDocument.LegacyOfficeDocument {
        val bytes = inputStream.readBytes()
        val ext = title.substringAfterLast('.', "").lowercase().ifBlank { "doc" }

        // If the file actually starts with ZIP magic (PK\x03\x04), some servers misname .docx/.xlsx/.pptx as .doc/.xls/.ppt
        val utf16Runs = extractUtf16LeStrings(bytes)
        val asciiRuns = extractAsciiStrings(bytes)

        val combined = if (utf16Runs.sumOf { it.length } >= asciiRuns.sumOf { it.length } / 2) {
            utf16Runs
        } else {
            asciiRuns
        }

        val cleaned = combined
            .map { it.trim() }
            .filter { it.length >= 4 && !isLikelyMetadataNoise(it) }
            .distinct()
            .take(500)

        return ParsedDocument.LegacyOfficeDocument(
            title = title,
            sizeBytes = sizeBytes,
            originalExtension = ext,
            extractedLines = cleaned
        )
    }

    private fun extractUtf16LeStrings(bytes: ByteArray): List<String> {
        val result = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i + 1 < bytes.size) {
            val code = (bytes[i].toInt() and 0xFF) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
            val ch = code.toChar()
            if (isReadableChar(ch)) {
                sb.append(ch)
                i += 2
            } else {
                if (sb.length >= 6) {
                    result.add(sb.toString())
                }
                sb.clear()
                i += 2
            }
        }
        if (sb.length >= 6) result.add(sb.toString())
        return result
    }

    private fun extractAsciiStrings(bytes: ByteArray): List<String> {
        val result = ArrayList<String>()
        val sb = StringBuilder()
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            val ch = v.toChar()
            if (v in 0x20..0x7E || ch == '\n' || ch == '\t') {
                sb.append(ch)
            } else {
                if (sb.length >= 6) {
                    result.add(sb.toString())
                }
                sb.clear()
            }
        }
        if (sb.length >= 6) result.add(sb.toString())
        return result
    }

    private fun isReadableChar(ch: Char): Boolean {
        if (ch == '\n' || ch == '\r' || ch == '\t' || ch == ' ') return true
        val cat = Character.getType(ch)
        return cat == Character.UPPERCASE_LETTER.toInt() ||
            cat == Character.LOWERCASE_LETTER.toInt() ||
            cat == Character.TITLECASE_LETTER.toInt() ||
            cat == Character.DECIMAL_DIGIT_NUMBER.toInt() ||
            cat == Character.OTHER_PUNCTUATION.toInt() ||
            cat == Character.DASH_PUNCTUATION.toInt() ||
            cat == Character.START_PUNCTUATION.toInt() ||
            cat == Character.END_PUNCTUATION.toInt() ||
            cat == Character.CURRENCY_SYMBOL.toInt() ||
            cat == Character.MATH_SYMBOL.toInt()
    }

    private fun isLikelyMetadataNoise(s: String): Boolean {
        val lower = s.lowercase()
        return lower.startsWith("root entry") ||
            lower.startsWith("worddocument") ||
            lower.startsWith("summaryinformation") ||
            lower.startsWith("documenttable") ||
            lower.contains("microsoft word") ||
            lower.contains("normal.dot") ||
            lower.all { !it.isLetterOrDigit() }
    }
}
