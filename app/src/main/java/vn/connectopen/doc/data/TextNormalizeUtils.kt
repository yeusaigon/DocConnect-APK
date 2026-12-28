package vn.connectopen.doc.data

import java.text.Normalizer
import java.util.Locale

object TextNormalizeUtils {

    private val combiningMarksRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalizeForSearch(input: String): String {
        if (input.isBlank()) return ""
        val replaced = input
            .replace('đ', 'd')
            .replace('Đ', 'D')
        val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
        return combiningMarksRegex.replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .trim()
    }

    fun dedupKey(displayName: String, sizeBytes: Long): String =
        "${displayName.trim().lowercase(Locale.ROOT)}#$sizeBytes"

    fun deduplicateEntries(entries: List<RecentDocEntry>): List<RecentDocEntry> {
        val byKey = LinkedHashMap<String, RecentDocEntry>()
        for (item in entries) {
            val key = dedupKey(item.displayName, item.sizeBytes)
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = item
            } else {
                val merged = existing.copy(
                    uriString = existing.uriString.ifBlank { item.uriString },
                    cachedFileName = existing.cachedFileName.ifBlank { item.cachedFileName },
                    sourceLabel = existing.sourceLabel.ifBlank { item.sourceLabel },
                    lastOpenedMillis = maxOf(existing.lastOpenedMillis, item.lastOpenedMillis),
                    lastPageOrSlide = maxOf(existing.lastPageOrSlide, item.lastPageOrSlide),
                    totalPagesOrSlides = maxOf(existing.totalPagesOrSlides, item.totalPagesOrSlides),
                    isPinned = existing.isPinned || item.isPinned,
                    isPasswordProtected = existing.isPasswordProtected || item.isPasswordProtected
                )
                byKey[key] = merged
            }
        }
        return byKey.values.sortedWith(
            compareByDescending<RecentDocEntry> { it.isPinned }
                .thenByDescending { it.lastOpenedMillis }
                .thenBy { it.displayName.lowercase(Locale.ROOT) }
        )
    }

    /**
     * Parses a user-entered 1-based page specification like "1-3, 5, 7-8" into ordered 1-based page numbers.
     */
    fun parsePageRangeSpec(spec: String, maxPages: Int): List<Int> {
        if (maxPages <= 0 || spec.isBlank()) return emptyList()
        val result = LinkedHashSet<Int>()
        val parts = spec.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            if (part.contains('-')) {
                val bounds = part.split('-').map { it.trim().toIntOrNull() }
                if (bounds.size != 2 || bounds[0] == null || bounds[1] == null) return emptyList()
                val start = bounds[0]!!
                val end = bounds[1]!!
                if (start < 1 || end > maxPages || start > end) return emptyList()
                for (p in start..end) result.add(p)
            } else {
                val single = part.toIntOrNull() ?: return emptyList()
                if (single < 1 || single > maxPages) return emptyList()
                result.add(single)
            }
        }
        return result.toList()
    }

    fun detectFormat(fileName: String?, mimeType: String?): DocFormat {
        val ext = fileName
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            ?.trim()
            .orEmpty()

        when (ext) {
            "pdf" -> return DocFormat.PDF
            "docx", "docm", "dotx", "dotm" -> return DocFormat.DOCX
            "odt" -> return DocFormat.ODT
            "rtf" -> return DocFormat.RTF
            "xlsx", "xlsm", "xltx", "xltm" -> return DocFormat.XLSX
            "xls" -> return DocFormat.XLS
            "ods" -> return DocFormat.ODS
            "csv", "tsv" -> return DocFormat.CSV
            "pptx", "pptm", "potx", "potm", "ppsx", "ppsm", "odp" -> return DocFormat.PPTX
            "md", "markdown" -> return DocFormat.MARKDOWN
            "xml", "xsd", "xsl", "rss", "atom", "gpx", "kml", "opml" -> return DocFormat.XML
            "json", "geojson", "har", "ndjson", "jsonl" -> return DocFormat.JSON
            "html", "htm", "xhtml", "mhtml", "mht" -> return DocFormat.HTML
            "epub", "fb2", "cbz" -> return DocFormat.EPUB
            "eml", "msg" -> return DocFormat.EMAIL
            "svg", "svgz" -> return DocFormat.SVG
            "xps", "oxps" -> return DocFormat.XPS
            "sqlite", "sqlite3", "db" -> return DocFormat.SQLITE
            "zip" -> return DocFormat.ARCHIVE
            "yaml", "yml", "log", "sql", "ini", "conf", "cfg", "properties",
            "toml", "env", "sh", "py", "js", "ts", "kt", "java", "css",
            "c", "cpp", "h", "srt", "vtt", "ics", "vcf", "tex" -> return DocFormat.CODE
            "txt" -> return DocFormat.TEXT
            "doc", "ppt", "pps" -> return DocFormat.LEGACY_OFFICE
        }

        val mime = mimeType?.lowercase(Locale.ROOT)?.substringBefore(';')?.trim().orEmpty()
        return when (mime) {
            "application/pdf" -> DocFormat.PDF
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.template" -> DocFormat.DOCX
            "application/vnd.oasis.opendocument.text" -> DocFormat.ODT
            "application/rtf", "text/rtf" -> DocFormat.RTF
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.template" -> DocFormat.XLSX
            "application/vnd.ms-excel" -> DocFormat.XLS
            "application/vnd.oasis.opendocument.spreadsheet" -> DocFormat.ODS
            "text/csv", "text/comma-separated-values", "application/csv", "text/tab-separated-values" -> DocFormat.CSV
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.openxmlformats-officedocument.presentationml.template",
            "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
            "application/vnd.oasis.opendocument.presentation" -> DocFormat.PPTX
            "text/markdown" -> DocFormat.MARKDOWN
            "text/xml", "application/xml", "application/xhtml+xml" -> if (mime.contains("xhtml")) DocFormat.HTML else DocFormat.XML
            "application/json", "text/json", "application/x-ndjson", "application/jsonl" -> DocFormat.JSON
            "text/html", "multipart/related", "application/x-mimearchive" -> DocFormat.HTML
            "application/epub+zip", "application/x-cbz", "application/vnd.comicbook+zip", "application/x-fictionbook+xml" -> DocFormat.EPUB
            "message/rfc822", "application/vnd.ms-outlook" -> DocFormat.EMAIL
            "image/svg+xml" -> DocFormat.SVG
            "application/vnd.ms-xpsdocument", "application/oxps" -> DocFormat.XPS
            "application/vnd.sqlite3", "application/x-sqlite3" -> DocFormat.SQLITE
            "application/zip", "application/x-zip-compressed" -> DocFormat.ARCHIVE
            "text/calendar", "text/vcard", "text/x-vcard", "application/x-subrip", "text/vtt",
            "text/x-yaml", "application/x-yaml", "text/x-sql", "text/css", "application/javascript" -> DocFormat.CODE
            "text/plain" -> DocFormat.TEXT
            "application/msword", "application/vnd.ms-powerpoint" -> DocFormat.LEGACY_OFFICE
            else -> DocFormat.UNKNOWN
        }
    }

    fun isSupportedDocument(fileName: String?, mimeType: String?): Boolean =
        detectFormat(fileName, mimeType) != DocFormat.UNKNOWN

    fun matchesFilter(format: DocFormat, filter: LibraryFilter): Boolean = when (filter) {
        LibraryFilter.ALL -> true
        LibraryFilter.PDF -> format == DocFormat.PDF
        LibraryFilter.WORD -> format == DocFormat.DOCX || format == DocFormat.ODT || format == DocFormat.RTF
        LibraryFilter.EXCEL -> format == DocFormat.XLSX || format == DocFormat.XLS || format == DocFormat.ODS || format == DocFormat.CSV
        LibraryFilter.SLIDES -> format == DocFormat.PPTX
        LibraryFilter.OTHER -> format == DocFormat.TEXT ||
            format == DocFormat.MARKDOWN ||
            format == DocFormat.XML ||
            format == DocFormat.JSON ||
            format == DocFormat.HTML ||
            format == DocFormat.EPUB ||
            format == DocFormat.EMAIL ||
            format == DocFormat.SVG ||
            format == DocFormat.XPS ||
            format == DocFormat.SQLITE ||
            format == DocFormat.ARCHIVE ||
            format == DocFormat.CODE ||
            format == DocFormat.LEGACY_OFFICE ||
            format == DocFormat.UNKNOWN
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun columnIndexToName(index: Int): String {
        if (index < 0) return ""
        val sb = StringBuilder()
        var cur = index
        while (cur >= 0) {
            sb.append(('A'.code + (cur % 26)).toChar())
            cur = (cur / 26) - 1
        }
        return sb.reverse().toString()
    }

    fun parseColumnReference(cellRef: String): Int {
        var col = 0
        var foundLetter = false
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
                foundLetter = true
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
                foundLetter = true
            } else {
                break
            }
        }
        return if (foundLetter) col - 1 else -1
    }
}
