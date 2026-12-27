package vn.connectopen.doc.data

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?
)

object GitHubUpdateChecker {

    const val REPO_URL = "https://github.com/yeusaigon/DocConnect-APK"
    const val RELEASES_URL = "$REPO_URL/releases/latest"
    private const val API_LATEST_URL = "https://api.github.com/repos/yeusaigon/DocConnect-APK/releases/latest"
    private const val EXPANDED_ASSETS_PREFIX = "$REPO_URL/releases/expanded_assets/"
    private const val PREFS_NAME = "doc_connect_updates"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_SKIPPED_TAG = "skipped_tag"
    private const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L
    private const val TIMEOUT_MS = 12_000

    sealed class CheckResult {
        data class UpdateAvailable(val release: GitHubReleaseInfo) : CheckResult()
        data object UpToDate : CheckResult()
        data object SkippedOrThrottled : CheckResult()
        data class Error(val reason: String) : CheckResult()
    }

    fun checkLatestRelease(
        context: Context,
        currentVersionName: String,
        currentVersionCode: Long,
        manual: Boolean,
        minIntervalMs: Long = if (manual) 0L else AUTO_CHECK_INTERVAL_MS
    ): CheckResult {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!manual && minIntervalMs > 0L) {
            val last = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            if (now - last < minIntervalMs) return CheckResult.SkippedOrThrottled
        }

        val apiOutcome = fetchViaApi(currentVersionName)
        val release: GitHubReleaseInfo = when (apiOutcome) {
            is FetchOutcome.Success -> apiOutcome.release
            is FetchOutcome.Failure -> {
                val webOutcome = fetchViaWebRedirect(currentVersionName)
                when (webOutcome) {
                    is FetchOutcome.Success -> webOutcome.release
                    is FetchOutcome.Failure -> {
                        val reason = webOutcome.reason.ifBlank { apiOutcome.reason }
                        return CheckResult.Error(reason)
                    }
                }
            }
        }

        prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()

        if (!isNewerVersion(release.tagName, currentVersionName, currentVersionCode)) {
            return CheckResult.UpToDate
        }
        if (!manual && prefs.getString(KEY_SKIPPED_TAG, null) == release.tagName) {
            return CheckResult.SkippedOrThrottled
        }
        return CheckResult.UpdateAvailable(release)
    }

    private sealed class FetchOutcome {
        data class Success(val release: GitHubReleaseInfo) : FetchOutcome()
        data class Failure(val reason: String) : FetchOutcome()
    }

    private fun fetchViaApi(currentVersionName: String): FetchOutcome {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(API_LATEST_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "DocConnect/$currentVersionName (Android)")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val hint = when (code) {
                    404 -> "404"
                    403, 429 -> "HTTP $code"
                    else -> "HTTP $code"
                }
                return FetchOutcome.Failure(hint)
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val parsed = parseReleaseJson(body) ?: return FetchOutcome.Failure("Empty release")
            FetchOutcome.Success(parsed)
        } catch (e: Exception) {
            FetchOutcome.Failure(describeNetworkError(e))
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchViaWebRedirect(currentVersionName: String): FetchOutcome {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(RELEASES_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "DocConnect/$currentVersionName (Android)")
            }
            val code = conn.responseCode
            val location = conn.getHeaderField("Location").orEmpty()
            val tag = extractTagFromLocationUrl(location)
                ?: return FetchOutcome.Failure("HTTP $code")
            val htmlUrl = "$REPO_URL/releases/tag/$tag"
            val apkUrl = fetchApkUrlFromExpandedAssets(tag, currentVersionName)
            FetchOutcome.Success(
                GitHubReleaseInfo(
                    tagName = tag,
                    title = "Doc Connect $tag",
                    notes = "",
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl
                )
            )
        } catch (e: Exception) {
            FetchOutcome.Failure(describeNetworkError(e))
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchApkUrlFromExpandedAssets(tag: String, currentVersionName: String): String? {
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL("$EXPANDED_ASSETS_PREFIX$tag").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", "DocConnect/$currentVersionName (Android)")
            }
            if (conn!!.responseCode !in 200..299) return@runCatching null
            val html = conn!!.inputStream.bufferedReader().use { it.readText() }
            extractApkUrlFromExpandedAssetsHtml(html)
        }.getOrNull().also {
            conn?.disconnect()
        }
    }

    internal fun extractTagFromLocationUrl(location: String?): String? {
        if (location.isNullOrBlank()) return null
        val marker = "/releases/tag/"
        val idx = location.indexOf(marker)
        if (idx < 0) return null
        return location.substring(idx + marker.length)
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore('/')
            .trim()
            .takeIf { it.isNotEmpty() }
    }

    internal fun extractApkUrlFromExpandedAssetsHtml(html: String): String? {
        val regex = Regex("""/yeusaigon/DocConnect-APK/releases/download/[^"'\s<>]+\.apk""", RegexOption.IGNORE_CASE)
        val urls = regex.findAll(html).map { "https://github.com${it.value}" }.toList()
        return pickPreferredGithubApkUrl(urls)
    }

    internal fun pickPreferredGithubApkUrl(urls: List<String>): String? {
        val valid = urls.filter { it.startsWith("https://") && it.endsWith(".apk", ignoreCase = true) }
        if (valid.isEmpty()) return null
        val nonPlay = valid.filterNot { isPlayFlavorApkName(it) }
        val pool = if (nonPlay.isNotEmpty()) nonPlay else valid
        return pool.firstOrNull { url ->
            val lower = url.lowercase()
            lower.endsWith("_release.apk") || lower.endsWith("_github.apk") || lower.endsWith("-release.apk")
        } ?: pool.first()
    }

    private fun isPlayFlavorApkName(nameOrUrl: String): Boolean {
        val fileName = nameOrUrl.substringAfterLast('/').lowercase()
        return fileName.contains("_play.apk") || fileName.contains("-play.apk")
    }

    private fun describeNetworkError(e: Exception): String = when (e) {
        is UnknownHostException -> "Offline / DNS"
        is SocketTimeoutException -> "Timeout"
        is SSLException -> "SSL error"
        else -> e.localizedMessage?.take(60) ?: e.javaClass.simpleName
    }

    fun markTagSkipped(context: Context, tagName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SKIPPED_TAG, tagName)
            .apply()
    }

    internal fun parseReleaseJson(jsonText: String): GitHubReleaseInfo? {
        val obj = JSONObject(jsonText)
        if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) return null
        val tag = obj.optString("tag_name").trim()
        if (tag.isEmpty()) return null
        val title = obj.optString("name").trim().ifEmpty { tag }
        val rawBody = obj.optString("body").trim()
        val notes = if (rawBody.length > 420) rawBody.take(420).trimEnd() + "…" else rawBody
        val htmlUrl = obj.optString("html_url").trim().ifEmpty { RELEASES_URL }

        val candidateApkUrls = ArrayList<String>()
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val dl = asset.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && dl.startsWith("https://")) {
                    candidateApkUrls.add(dl)
                }
            }
        }
        val apkUrl = pickPreferredGithubApkUrl(candidateApkUrls)
        return GitHubReleaseInfo(
            tagName = tag,
            title = title,
            notes = notes,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkUrl
        )
    }

    internal fun isNewerVersion(
        remoteTag: String,
        currentVersionName: String,
        currentVersionCode: Long
    ): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val localParts = parseVersionParts(currentVersionName)
        if (remoteParts.isEmpty() || localParts.isEmpty()) {
            val cleanRemote = remoteTag.trimStart('v', 'V')
            return cleanRemote.isNotEmpty() && cleanRemote != currentVersionName && cleanRemote != currentVersionCode.toString()
        }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().trimStart('v', 'V').substringBefore('-').substringBefore('+')
        if (cleaned.isEmpty()) return emptyList()
        return cleaned.split('.').mapNotNull { seg ->
            seg.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }
}
