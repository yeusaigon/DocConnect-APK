package vn.connectopen.doc.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Play-policy-safe document folder scanner using Storage Access Framework (ACTION_OPEN_DOCUMENT_TREE).
 * Avoids MANAGE_EXTERNAL_STORAGE while enabling offline listing across Downloads, Documents, Zalo, etc.
 */
object FolderScanner {

    private const val MAX_DEPTH = 3
    private const val MAX_FILES_PER_TREE = 150

    fun resolveFolderName(context: Context, treeUri: Uri): String {
        val doc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        return doc?.name?.takeIf { it.isNotBlank() }
            ?: treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.ifBlank { "Folder" }
            ?: "Folder"
    }

    suspend fun scanFolders(
        context: Context,
        folders: List<AuthorizedFolder>
    ): List<RecentDocEntry> = withContext(Dispatchers.IO) {
        val collected = ArrayList<RecentDocEntry>()
        for (folder in folders) {
            val treeUri = runCatching { Uri.parse(folder.treeUriString) }.getOrNull() ?: continue
            val root = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: continue
            if (!root.canRead()) continue
            walkFolder(
                node = root,
                sourceLabel = folder.displayName,
                depth = 0,
                out = collected,
                limitRemaining = intArrayOf(MAX_FILES_PER_TREE)
            )
        }
        TextNormalizeUtils.deduplicateEntries(collected)
    }

    private fun walkFolder(
        node: DocumentFile,
        sourceLabel: String,
        depth: Int,
        out: MutableList<RecentDocEntry>,
        limitRemaining: IntArray
    ) {
        if (limitRemaining[0] <= 0 || depth > MAX_DEPTH) return
        val children = runCatching { node.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (limitRemaining[0] <= 0) break
            if (child.isDirectory) {
                val dirName = child.name.orEmpty()
                if (!dirName.startsWith(".") && dirName != "Android") {
                    walkFolder(child, sourceLabel, depth + 1, out, limitRemaining)
                }
            } else if (child.isFile) {
                val name = child.name ?: continue
                val mime = child.type
                val fmt = TextNormalizeUtils.detectFormat(name, mime)
                if (fmt != DocFormat.UNKNOWN) {
                    limitRemaining[0] -= 1
                    out.add(
                        RecentDocEntry(
                            id = UUID.nameUUIDFromBytes(child.uri.toString().toByteArray()).toString(),
                            uriString = child.uri.toString(),
                            cachedFileName = "",
                            displayName = name,
                            sourceLabel = sourceLabel,
                            format = fmt,
                            sizeBytes = child.length().coerceAtLeast(0L),
                            lastOpenedMillis = child.lastModified().coerceAtLeast(0L),
                            isPinned = false
                        )
                    )
                }
            }
        }
    }
}
