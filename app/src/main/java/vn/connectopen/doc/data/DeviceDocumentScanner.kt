package vn.connectopen.doc.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.connectopen.doc.BuildConfig
import java.io.File
import java.util.UUID

/**
 * Dual-flavor smart device scanner:
 * - GitHub flavor (`ALLOW_ALL_FILES_ACCESS = true`): uses MANAGE_EXTERNAL_STORAGE (API 30+)
 *   or READ_EXTERNAL_STORAGE (API 26-29) for 1-tap full-device document discovery.
 * - Play flavor (`ALLOW_ALL_FILES_ACCESS = false`): 100% Play-safe. Uses READ_EXTERNAL_STORAGE on
 *   API 26-29 and pre-targeted SAF initial URIs (Download / Documents) on API 30+.
 */
object DeviceDocumentScanner {

    private const val MAX_DEPTH = 5
    private const val MAX_SCANNED_FILES = 600

    private val SKIPPED_TOP_DIRS = setOf(
        "android", "dcim", "pictures", "movies", "music",
        "ringtones", "notifications", "alarms", "podcasts",
        "audiobooks", "recordings", "lost.dir", "cache"
    )

    fun canUseAllFilesToggle(): Boolean =
        BuildConfig.ALLOW_ALL_FILES_ACCESS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun needsLegacyReadPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R

    fun hasDeviceScanPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BuildConfig.ALLOW_ALL_FILES_ACCESS && Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun buildAllFilesAccessIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildAllFilesAccessFallbackIntent(): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } else {
            Intent(Settings.ACTION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    /**
     * Points Android's SAF OpenDocumentTree picker directly at "Download" or "Documents"
     * so users never get stuck hunting through root folders.
     */
    fun buildInitialFolderTreeUri(subFolderName: String): Uri? {
        return runCatching {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:$subFolderName"
            )
        }.getOrNull()
    }

    internal fun shouldSkipDirectoryName(name: String, depth: Int): Boolean {
        if (name.isBlank() || name.startsWith(".")) return true
        val lower = name.lowercase()
        if (depth == 0 && lower in SKIPPED_TOP_DIRS) return true
        return lower == "thumbnails" || lower == "trash" || lower == ".trash"
    }

    internal fun formatSourceLabel(relativePath: String): String {
        val parts = relativePath.split(File.separatorChar, '/').filter { it.isNotBlank() }
        return if (parts.size <= 1) {
            "Bộ nhớ"
        } else {
            parts[parts.size - 2]
        }
    }

    suspend fun scanEntireDevice(context: Context): List<RecentDocEntry> = withContext(Dispatchers.IO) {
        if (!hasDeviceScanPermission(context)) return@withContext emptyList()
        val root = Environment.getExternalStorageDirectory()
        if (root == null || !root.exists() || !root.canRead()) return@withContext emptyList()

        val found = ArrayList<File>(256)
        walkLocalDirectory(root, root, depth = 0, out = found)

        // Prioritize most recently modified documents so huge drives stay fast
        val newest = found
            .sortedByDescending { it.lastModified() }
            .take(MAX_SCANNED_FILES)

        val entries = newest.mapNotNull { file ->
            val name = file.name
            val fmt = TextNormalizeUtils.detectFormat(name, null)
            if (fmt == DocFormat.UNKNOWN) return@mapNotNull null
            val rel = runCatching { file.relativeTo(root).path }.getOrDefault(name)
            val uri = Uri.fromFile(file).toString()
            RecentDocEntry(
                id = UUID.nameUUIDFromBytes(uri.toByteArray()).toString(),
                uriString = uri,
                cachedFileName = "",
                displayName = name,
                sourceLabel = formatSourceLabel(rel),
                format = fmt,
                sizeBytes = file.length().coerceAtLeast(0L),
                lastOpenedMillis = file.lastModified().coerceAtLeast(0L),
                isPinned = false
            )
        }
        TextNormalizeUtils.deduplicateEntries(entries)
    }

    private fun walkLocalDirectory(
        root: File,
        current: File,
        depth: Int,
        out: MutableList<File>
    ) {
        if (depth > MAX_DEPTH || out.size >= MAX_SCANNED_FILES * 2) return
        val children = current.listFiles() ?: return
        for (child in children) {
            if (out.size >= MAX_SCANNED_FILES * 2) break
            val name = child.name
            if (child.isDirectory) {
                if (!shouldSkipDirectoryName(name, depth)) {
                    walkLocalDirectory(root, child, depth + 1, out)
                }
            } else if (child.isFile && child.canRead() && child.length() > 0L) {
                if (!name.startsWith(".") && TextNormalizeUtils.detectFormat(name, null) != DocFormat.UNKNOWN) {
                    out.add(child)
                }
            }
        }
    }
}
