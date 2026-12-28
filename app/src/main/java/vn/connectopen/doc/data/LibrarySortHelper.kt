package vn.connectopen.doc.data

import java.text.Collator
import java.util.Locale

enum class LibrarySortOption(val defaultAscending: Boolean) {
    DATE(defaultAscending = false),
    NAME(defaultAscending = true),
    TYPE(defaultAscending = true),
    SIZE(defaultAscending = false),
    FOLDER(defaultAscending = true)
}

data class LibraryFolderGroup(
    val folderKey: String,
    val folderLabel: String,
    val docs: List<RecentDocEntry>
)

object LibrarySortHelper {

    private fun vietnameseCollator(): Collator =
        Collator.getInstance(Locale("vi", "VN")).apply {
            strength = Collator.SECONDARY
        }

    private fun formatRank(format: DocFormat): Int = when (format) {
        DocFormat.PDF -> 0
        DocFormat.DOCX, DocFormat.ODT, DocFormat.RTF -> 1
        DocFormat.XLSX, DocFormat.XLS, DocFormat.ODS, DocFormat.CSV -> 2
        DocFormat.PPTX -> 3
        DocFormat.EPUB -> 4
        DocFormat.XPS, DocFormat.HTML, DocFormat.EMAIL, DocFormat.SVG -> 5
        DocFormat.XML, DocFormat.JSON, DocFormat.SQLITE, DocFormat.ARCHIVE -> 6
        DocFormat.MARKDOWN, DocFormat.TEXT, DocFormat.CODE, DocFormat.LEGACY_OFFICE, DocFormat.UNKNOWN -> 7
    }

    fun sortDocs(
        docs: List<RecentDocEntry>,
        option: LibrarySortOption,
        ascending: Boolean
    ): List<RecentDocEntry> {
        if (docs.size <= 1) return docs
        val collator = vietnameseCollator()
        val baseComparator = Comparator<RecentDocEntry> { a, b ->
            val primary = when (option) {
                LibrarySortOption.DATE -> a.lastOpenedMillis.compareTo(b.lastOpenedMillis)
                LibrarySortOption.NAME -> collator.compare(a.displayName, b.displayName)
                LibrarySortOption.TYPE -> {
                    val r = formatRank(a.format).compareTo(formatRank(b.format))
                    if (r != 0) r else a.format.badge.compareTo(b.format.badge)
                }
                LibrarySortOption.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
                LibrarySortOption.FOLDER -> {
                    val fa = a.sourceLabel.trim()
                    val fb = b.sourceLabel.trim()
                    when {
                        fa.isEmpty() && fb.isEmpty() -> 0
                        fa.isEmpty() -> if (ascending) 1 else -1
                        fb.isEmpty() -> if (ascending) -1 else 1
                        else -> collator.compare(fa, fb)
                    }
                }
            }
            if (primary != 0) {
                if (ascending) primary else -primary
            } else {
                // Stable tie-breaker: most recent first, then Vietnamese name ascending
                val byDate = b.lastOpenedMillis.compareTo(a.lastOpenedMillis)
                if (byDate != 0) byDate else collator.compare(a.displayName, b.displayName)
            }
        }
        return docs.sortedWith(baseComparator)
    }

    fun groupByFolder(
        docs: List<RecentDocEntry>,
        ascending: Boolean,
        unknownFolderLabel: String = "Khác"
    ): List<LibraryFolderGroup> {
        if (docs.isEmpty()) return emptyList()
        val collator = vietnameseCollator()
        val grouped = docs.groupBy { it.sourceLabel.trim() }
        val sortedKeys = grouped.keys.sortedWith { ka, kb ->
            when {
                ka.isEmpty() && kb.isEmpty() -> 0
                ka.isEmpty() -> 1
                kb.isEmpty() -> -1
                else -> {
                    val cmp = collator.compare(ka, kb)
                    if (ascending) cmp else -cmp
                }
            }
        }
        return sortedKeys.map { key ->
            val label = key.ifEmpty { unknownFolderLabel }
            val itemsInFolder = grouped[key].orEmpty().sortedWith { a, b ->
                val byDate = b.lastOpenedMillis.compareTo(a.lastOpenedMillis)
                if (byDate != 0) byDate else collator.compare(a.displayName, b.displayName)
            }
            LibraryFolderGroup(
                folderKey = key.ifEmpty { "__unknown__" },
                folderLabel = label,
                docs = itemsInFolder
            )
        }
    }
}
