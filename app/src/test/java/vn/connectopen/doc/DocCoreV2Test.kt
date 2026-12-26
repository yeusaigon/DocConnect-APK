package vn.connectopen.doc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.GitHubUpdateChecker
import vn.connectopen.doc.data.LibraryFilter
import vn.connectopen.doc.data.RecentDocEntry
import vn.connectopen.doc.data.ScreenWidthTier
import vn.connectopen.doc.data.TextNormalizeUtils

class DocCoreV2Test {

    @Test
    fun deduplicateEntries_mergesDuplicateDocsAndPreservesPinnedAndProgress() {
        val fromFolder = RecentDocEntry(
            id = "folder-1",
            uriString = "content://tree/1",
            cachedFileName = "",
            displayName = "Hop-Dong-2026.pdf",
            sourceLabel = "Download",
            format = DocFormat.PDF,
            sizeBytes = 204800L,
            lastOpenedMillis = 1000L,
            lastPageOrSlide = 0,
            totalPagesOrSlides = 0,
            isPinned = false
        )
        val fromRecent = RecentDocEntry(
            id = "recent-1",
            uriString = "content://doc/9",
            cachedFileName = "recent-1_Hop-Dong-2026.pdf",
            displayName = "Hop-Dong-2026.pdf",
            sourceLabel = "",
            format = DocFormat.PDF,
            sizeBytes = 204800L,
            lastOpenedMillis = 5000L,
            lastPageOrSlide = 7,
            totalPagesOrSlides = 24,
            isPinned = true
        )
        val other = RecentDocEntry(
            id = "doc-2",
            uriString = "content://tree/2",
            cachedFileName = "",
            displayName = "Bang-luong.xlsx",
            sourceLabel = "Zalo",
            format = DocFormat.XLSX,
            sizeBytes = 10240L,
            lastOpenedMillis = 3000L
        )

        val result = TextNormalizeUtils.deduplicateEntries(listOf(fromFolder, fromRecent, other))
        assertEquals(2, result.size)
        val merged = result.first { it.displayName == "Hop-Dong-2026.pdf" }
        assertTrue(merged.isPinned)
        assertEquals(7, merged.lastPageOrSlide)
        assertEquals(24, merged.totalPagesOrSlides)
        assertEquals("Download", merged.sourceLabel)
        assertEquals("recent-1_Hop-Dong-2026.pdf", merged.cachedFileName)
    }

    @Test
    fun parsePageRangeSpec_validatesSingleRangesAndRejectsInvalidInput() {
        assertEquals(listOf(1, 2, 3, 5, 7, 8), TextNormalizeUtils.parsePageRangeSpec("1-3, 5, 7-8", 10))
        assertEquals(listOf(4), TextNormalizeUtils.parsePageRangeSpec("4", 10))
        assertTrue(TextNormalizeUtils.parsePageRangeSpec("1-15", 10).isEmpty())
        assertTrue(TextNormalizeUtils.parsePageRangeSpec("5-2", 10).isEmpty())
        assertTrue(TextNormalizeUtils.parsePageRangeSpec("0", 10).isEmpty())
        assertTrue(TextNormalizeUtils.parsePageRangeSpec("abc", 10).isEmpty())
    }

    @Test
    fun textNormalize_handlesVietnameseAndFormatDetection() {
        assertEquals("van ban tai chinh", TextNormalizeUtils.normalizeForSearch("Văn bản Tài chính"))
        assertEquals("dinh dang doc", TextNormalizeUtils.normalizeForSearch("Định dạng đọc"))
        assertEquals(DocFormat.PDF, TextNormalizeUtils.detectFormat("Sao-ke.PDF", null))
        assertEquals(DocFormat.DOCX, TextNormalizeUtils.detectFormat("Bien-ban.docx", null))
        assertTrue(TextNormalizeUtils.matchesFilter(DocFormat.CSV, LibraryFilter.EXCEL))
        assertFalse(TextNormalizeUtils.matchesFilter(DocFormat.PDF, LibraryFilter.WORD))
        assertEquals(ScreenWidthTier.COMPACT, ScreenWidthTier.fromWidthDp(390))
        assertEquals(ScreenWidthTier.MEDIUM, ScreenWidthTier.fromWidthDp(700))
        assertEquals(ScreenWidthTier.EXPANDED, ScreenWidthTier.fromWidthDp(840))
    }

    @Test
    fun githubUpdateChecker_targetsDocConnectApkRepository() {
        assertEquals("https://github.com/yeusaigon/DocConnect-APK", GitHubUpdateChecker.REPO_URL)
        assertTrue(GitHubUpdateChecker.isNewerVersion("v2.0.1", "2.0.0", 2))
        assertFalse(GitHubUpdateChecker.isNewerVersion("v2.0.0", "2.0.0", 2))

        assertEquals(
            "v2.1.0",
            GitHubUpdateChecker.extractTagFromLocationUrl("https://github.com/yeusaigon/DocConnect-APK/releases/tag/v2.1.0")
        )
        assertNull(GitHubUpdateChecker.extractTagFromLocationUrl("https://github.com/yeusaigon/DocConnect-APK/releases"))

        val html = """<a href="/yeusaigon/DocConnect-APK/releases/download/v2.0.0/Doc-Connect_v2.0.0.apk">APK</a>"""
        assertEquals(
            "https://github.com/yeusaigon/DocConnect-APK/releases/download/v2.0.0/Doc-Connect_v2.0.0.apk",
            GitHubUpdateChecker.extractApkUrlFromExpandedAssetsHtml(html)
        )
    }
}
