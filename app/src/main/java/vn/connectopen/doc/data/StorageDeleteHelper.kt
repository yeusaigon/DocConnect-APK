package vn.connectopen.doc.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.connectopen.doc.BuildConfig
import java.io.File
import java.util.Locale

sealed interface DeleteOutcome {
    data class Completed(val deletedIds: Set<String>, val failedCount: Int) : DeleteOutcome
    data object NeedsAllFilesPermission : DeleteOutcome
    data object NeedsLegacyWritePermission : DeleteOutcome
    data class NeedsSafWritePermission(val initialTreeUri: Uri?) : DeleteOutcome
    data class NeedsMediaStoreDeleteConfirm(val intentSender: IntentSender) : DeleteOutcome
}

object StorageDeleteHelper {

    private val PROTECTED_SYSTEM_FOLDERS = setOf(
        "",
        "download",
        "downloads",
        "documents",
        "tài liệu",
        "zalo",
        "telegram",
        "messenger",
        "whatsapp",
        "viber",
        "dcim",
        "pictures",
        "music",
        "movies",
        "tệp lẻ khác",
        "other files",
        "khác"
    )

    /**
     * System root folders like Download, Documents, Zalo contain personal non-document files
     * (photos, installers, archives). Never allow wiping the whole folder directly.
     */
    fun isProtectedSystemFolder(folderLabel: String): Boolean {
        val norm = folderLabel.trim().lowercase(Locale.ROOT)
        if (norm in PROTECTED_SYSTEM_FOLDERS) return true
        val rootSegment = norm.substringBefore('/').substringBefore('\\').trim()
        return rootSegment in PROTECTED_SYSTEM_FOLDERS
    }

    fun hasFileUriWriteAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BuildConfig.ALLOW_ALL_FILES_ACCESS && Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun performDelete(
        context: Context,
        targets: List<RecentDocEntry>,
        authorizedFolders: List<AuthorizedFolder>,
        deleteEmptyCustomFolderLabel: String? = null
    ): DeleteOutcome = withContext(Dispatchers.IO) {
        if (targets.isEmpty()) return@withContext DeleteOutcome.Completed(emptySet(), 0)

        val fileTargets = targets.filter { runCatching { Uri.parse(it.uriString).scheme }.getOrNull() == "file" }
        val contentTargets = targets - fileTargets.toSet()

        if (fileTargets.isNotEmpty() && !hasFileUriWriteAccess(context)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (BuildConfig.ALLOW_ALL_FILES_ACCESS) {
                    return@withContext DeleteOutcome.NeedsAllFilesPermission
                }
                val mediaUris = queryMediaStoreUrisForFiles(
                    context,
                    fileTargets.mapNotNull { runCatching { Uri.parse(it.uriString).path }.getOrNull() }
                )
                if (mediaUris.isNotEmpty()) {
                    val sender = MediaStore.createDeleteRequest(context.contentResolver, mediaUris).intentSender
                    return@withContext DeleteOutcome.NeedsMediaStoreDeleteConfirm(sender)
                }
                return@withContext DeleteOutcome.NeedsSafWritePermission(null)
            } else {
                return@withContext DeleteOutcome.NeedsLegacyWritePermission
            }
        }

        val deletedIds = HashSet<String>()
        var failedCount = 0
        var firstSafNeedingWrite: Uri? = null
        val mediaConfirmUris = ArrayList<Uri>()

        for (entry in fileTargets) {
            val path = runCatching { Uri.parse(entry.uriString).path }.getOrNull()
            if (path.isNullOrBlank()) {
                failedCount++
                continue
            }
            val file = File(path)
            val ok = runCatching { !file.exists() || file.delete() }.getOrDefault(false)
            if (ok) {
                deletedIds.add(entry.id)
            } else {
                failedCount++
            }
        }

        for (entry in contentTargets) {
            val uri = runCatching { Uri.parse(entry.uriString) }.getOrNull()
            if (uri == null) {
                failedCount++
                continue
            }
            val docFile = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
            val deleted = runCatching {
                when {
                    docFile != null && !docFile.exists() -> true
                    DocumentsContract.isDocumentUri(context, uri) ->
                        DocumentsContract.deleteDocument(context.contentResolver, uri)
                    docFile != null -> docFile.delete()
                    else -> context.contentResolver.delete(uri, null, null) > 0
                }
            }.getOrDefault(false)

            if (deleted) {
                deletedIds.add(entry.id)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri.authority == MediaStore.AUTHORITY) {
                mediaConfirmUris.add(uri)
            } else {
                if (firstSafNeedingWrite == null) {
                    firstSafNeedingWrite = findMatchingTreeUri(entry, uri, authorizedFolders)
                }
                failedCount++
            }
        }

        if (mediaConfirmUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sender = MediaStore.createDeleteRequest(context.contentResolver, mediaConfirmUris).intentSender
            return@withContext DeleteOutcome.NeedsMediaStoreDeleteConfirm(sender)
        }

        if (deletedIds.isEmpty() && firstSafNeedingWrite != null) {
            return@withContext DeleteOutcome.NeedsSafWritePermission(firstSafNeedingWrite)
        }

        // Remove empty custom folder safely if all tracked document files inside were deleted
        if (deleteEmptyCustomFolderLabel != null &&
            !isProtectedSystemFolder(deleteEmptyCustomFolderLabel) &&
            failedCount == 0
        ) {
            tryDeleteEmptyFolder(context, targets, deleteEmptyCustomFolderLabel, authorizedFolders)
        }

        DeleteOutcome.Completed(deletedIds = deletedIds, failedCount = failedCount)
    }

    private fun tryDeleteEmptyFolder(
        context: Context,
        targets: List<RecentDocEntry>,
        folderLabel: String,
        authorizedFolders: List<AuthorizedFolder>
    ) {
        val sampleFile = targets.firstOrNull {
            runCatching { Uri.parse(it.uriString).scheme }.getOrNull() == "file"
        }
        val parentDir = sampleFile
            ?.let { runCatching { Uri.parse(it.uriString).path }.getOrNull() }
            ?.let { File(it).parentFile }
        if (parentDir != null &&
            parentDir.exists() &&
            parentDir.isDirectory &&
            parentDir.name.equals(folderLabel, ignoreCase = true) &&
            parentDir.list()?.isEmpty() == true
        ) {
            runCatching { parentDir.delete() }
            return
        }

        val matchingTree = authorizedFolders.firstOrNull { it.displayName.equals(folderLabel, ignoreCase = true) }
        val treeUri = matchingTree?.let { runCatching { Uri.parse(it.treeUriString) }.getOrNull() } ?: return
        val treeDoc = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull() ?: return
        if (treeDoc.exists() && treeDoc.isDirectory && treeDoc.listFiles().isEmpty()) {
            runCatching { treeDoc.delete() }
        }
    }

    private fun findMatchingTreeUri(
        entry: RecentDocEntry,
        docUri: Uri,
        authorizedFolders: List<AuthorizedFolder>
    ): Uri? {
        val byLabel = authorizedFolders.firstOrNull {
            entry.sourceLabel.isNotBlank() &&
                (it.displayName.equals(entry.sourceLabel, ignoreCase = true) ||
                    entry.sourceLabel.startsWith(it.displayName + "/", ignoreCase = true))
        }
        if (byLabel != null) {
            return runCatching { Uri.parse(byLabel.treeUriString) }.getOrNull()
        }
        val sub = entry.sourceLabel.substringBefore('/').trim()
        if (sub.isNotEmpty()) {
            return DeviceDocumentScanner.buildInitialFolderTreeUri(sub)
        }
        return docUri
    }

    private fun queryMediaStoreUrisForFiles(context: Context, paths: List<String>): List<Uri> {
        if (paths.isEmpty()) return emptyList()
        val result = ArrayList<Uri>()
        val contentUri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(MediaStore.Files.FileColumns._ID)
        for (path in paths) {
            runCatching {
                context.contentResolver.query(
                    contentUri,
                    projection,
                    "${MediaStore.MediaColumns.DATA} = ?",
                    arrayOf(path),
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(0)
                        result.add(ContentUris.withAppendedId(contentUri, id))
                    }
                }
            }
        }
        return result
    }
}
