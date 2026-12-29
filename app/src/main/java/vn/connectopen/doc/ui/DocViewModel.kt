package vn.connectopen.doc.ui

import android.app.Application
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.connectopen.doc.BuildConfig
import vn.connectopen.doc.R
import vn.connectopen.doc.data.AuthorizedFolder
import vn.connectopen.doc.data.CustomFontEntry
import vn.connectopen.doc.data.CustomFontManager
import vn.connectopen.doc.data.DeleteOutcome
import vn.connectopen.doc.data.DeviceDocumentScanner
import vn.connectopen.doc.data.DocBookmark
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.DocumentExporter
import vn.connectopen.doc.data.DocumentRepository
import vn.connectopen.doc.data.DocumentXRayAnalyzer
import vn.connectopen.doc.data.DocumentXRayReport
import vn.connectopen.doc.data.FolderScanner
import vn.connectopen.doc.data.GitHubReleaseInfo
import vn.connectopen.doc.data.GitHubUpdateChecker
import vn.connectopen.doc.data.KeepScreenOnMode
import vn.connectopen.doc.data.LibraryFilter
import vn.connectopen.doc.data.LibrarySortHelper
import vn.connectopen.doc.data.LibrarySortOption
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.PdfInvalidPasswordException
import vn.connectopen.doc.data.PdfPasswordRequiredException
import vn.connectopen.doc.data.PdfSearchHit
import vn.connectopen.doc.data.PdfToolkit
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.ReaderTtsController
import vn.connectopen.doc.data.ReadingPointerStyle
import vn.connectopen.doc.data.RecentDocEntry
import vn.connectopen.doc.data.StorageDeleteHelper
import vn.connectopen.doc.data.SystemVoiceOption
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.data.TextReadabilityAnalyzer
import vn.connectopen.doc.data.ThemeMode
import vn.connectopen.doc.data.TtsReadabilityStatus
import vn.connectopen.doc.data.WebViewPdfExporter
import java.io.File

enum class MainTab {
    LIBRARY,
    TOOLS,
    GUIDE,
    SETTINGS
}

sealed interface PendingPasswordRequest {
    data class FromUri(val uri: Uri, val fileName: String, val enterFullscreen: Boolean, val wrongAttempt: Boolean = false) : PendingPasswordRequest
    data class FromEntry(val entry: RecentDocEntry, val enterFullscreen: Boolean, val wrongAttempt: Boolean = false) : PendingPasswordRequest
}

data class PendingSplitPdfRequest(
    val sourceUri: Uri,
    val sourceFile: File,
    val displayName: String,
    val totalPages: Int
)

data class PendingPdfToolTarget(
    val sourceUri: Uri,
    val sourceFile: File,
    val displayName: String
)

data class PendingDeleteConfirm(
    val entries: List<RecentDocEntry>,
    val targetLabel: String,
    val folderLabelIfBulk: String? = null
)

sealed interface DeletePermissionAction {
    data object OpenAllFilesSettings : DeletePermissionAction
    data object RequestLegacyWritePermission : DeletePermissionAction
    data class RequestSafWriteTree(val initialTreeUri: Uri?) : DeletePermissionAction
    data class LaunchMediaStoreDelete(val intentSender: IntentSender) : DeletePermissionAction
}

data class DocUiState(
    val isPrefsLoaded: Boolean = false,
    val onboardingCompleted: Boolean = true,
    val selectedTab: MainTab = MainTab.LIBRARY,
    val recentDocs: List<RecentDocEntry> = emptyList(),
    val authorizedFolders: List<AuthorizedFolder> = emptyList(),
    val searchQuery: String = "",
    val selectedFilter: LibraryFilter = LibraryFilter.ALL,
    val pinnedOnly: Boolean = false,
    val sortOption: LibrarySortOption = LibrarySortOption.DATE,
    val sortAscending: Boolean = false,
    val hiddenDocIds: Set<String> = emptySet(),
    val hiddenFolderKeys: Set<String> = emptySet(),
    val pendingDeleteConfirm: PendingDeleteConfirm? = null,
    val pendingDeletePermAction: DeletePermissionAction? = null,
    val hasDeviceScanAccess: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val readerCanvasTheme: ReaderCanvasTheme = ReaderCanvasTheme.FOLLOW_APP,
    val readerFontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT,
    val customFonts: List<CustomFontEntry> = emptyList(),
    val fontSizeSp: Float = 16f,
    val pdfNightInvert: Boolean = true,
    val freezeHeaderRow: Boolean = true,
    val fitWidthLocked: Boolean = true,
    val gestureHintsHidden: Boolean = false,
    val activeEntry: RecentDocEntry? = null,
    val activeDocument: ParsedDocument? = null,
    val parentZipEntry: RecentDocEntry? = null,
    val isReaderFullscreen: Boolean = false,
    val isLoadingDocument: Boolean = false,
    val isScanningFolders: Boolean = false,
    val isProcessingTool: Boolean = false,
    val syncSummaryBanner: String? = null,
    val readerStatusBanner: String? = null,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val pdfSearchHits: List<PdfSearchHit> = emptyList(),
    val pdfJumpRequestPage: Int? = null,
    val pendingPasswordRequest: PendingPasswordRequest? = null,
    val pendingSplitRequest: PendingSplitPdfRequest? = null,
    val pendingRotatePdf: PendingPdfToolTarget? = null,
    val pendingWatermarkPdf: PendingPdfToolTarget? = null,
    val pendingProtectPdf: PendingPdfToolTarget? = null,
    val pendingUnlockPdf: PendingPdfToolTarget? = null,
    val cacheFileCount: Int = 0,
    val cacheSizeBytes: Long = 0L,
    val isCheckingUpdate: Boolean = false,
    val latestFoundUpdate: GitHubReleaseInfo? = null,
    val pendingUpdateDialog: GitHubReleaseInfo? = null,
    val readingPointerStyle: ReadingPointerStyle = ReadingPointerStyle.CARET,
    val autoScrollSpeedLevel: Int = 2,
    val keepScreenOnMode: KeepScreenOnMode = KeepScreenOnMode.DURING_TTS_OR_SCROLL,
    val enableMultiBookmarks: Boolean = true,
    val enableSmartTextSelection: Boolean = true,
    val enableDocumentXRay: Boolean = true,
    val ttsKaraokeHighlight: Boolean = true,
    val ttsStrictScanCheck: Boolean = true,
    val ttsAutoDetectLanguage: Boolean = true,
    val ttsVoiceNameVi: String = "",
    val ttsVoiceNameEn: String = "",
    val ttsVoiceNameDefault: String = "",
    val ttsSpeechRate: Float = 1.0f,
    val ttsSleepTimerMinutes: Int = 0,
    val bookmarks: List<DocBookmark> = emptyList(),
    val pendingTtsUnsupportedNotice: Boolean = false,
    val activeXRayReport: DocumentXRayReport? = null,
    val isPreparingTts: Boolean = false
)

class DocViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = DocumentRepository(application.applicationContext)
    val ttsController = ReaderTtsController(application.applicationContext)

    private val _uiState = MutableStateFlow(DocUiState())
    val uiState: StateFlow<DocUiState> = _uiState.asStateFlow()

    private var inProgressDeleteTargets: List<RecentDocEntry> = emptyList()
    private var inProgressDeleteFolderLabel: String? = null

    init {
        ttsController.setOnSleepTimerElapsedListener {
            val ctx = getApplication<Application>()
            _uiState.update { it.copy(readerStatusBanner = ctx.getString(R.string.tts_sleep_ended_toast)) }
        }
        loadPersistedState()
    }

    private fun loadPersistedState() {
        viewModelScope.launch {
            val saved = repo.prefsStore.snapshot()
            val (count, bytes) = repo.cacheStats()
            val hasFullAccess = DeviceDocumentScanner.hasDeviceScanPermission(getApplication())
            val installedFonts = withContext(Dispatchers.IO) {
                CustomFontManager.listInstalledFonts(getApplication())
            }
            ttsController.applyPreferences(
                speechRate = saved.ttsSpeechRate,
                autoDetectLanguage = saved.ttsAutoDetectLanguage,
                voiceNameVi = saved.ttsVoiceNameVi,
                voiceNameEn = saved.ttsVoiceNameEn,
                voiceNameDefault = saved.ttsVoiceNameDefault,
                sleepTimerMinutes = saved.ttsSleepTimerMinutes
            )
            _uiState.update {
                it.copy(
                    isPrefsLoaded = true,
                    onboardingCompleted = saved.onboardingCompleted,
                    recentDocs = saved.docs,
                    authorizedFolders = saved.authorizedFolders,
                    hasDeviceScanAccess = hasFullAccess,
                    themeMode = saved.themeMode,
                    dynamicColorEnabled = saved.dynamicColorEnabled,
                    readerCanvasTheme = saved.readerCanvasTheme,
                    readerFontPreset = saved.readerFontPreset,
                    customFonts = installedFonts,
                    fontSizeSp = saved.fontSizeSp,
                    pdfNightInvert = saved.pdfNightInvert,
                    freezeHeaderRow = saved.freezeHeaderRow,
                    fitWidthLocked = saved.fitWidthLocked,
                    gestureHintsHidden = saved.gestureHintsHidden,
                    sortOption = saved.librarySortOption,
                    sortAscending = saved.librarySortAscending,
                    hiddenDocIds = saved.hiddenDocIds,
                    hiddenFolderKeys = saved.hiddenFolderKeys,
                    cacheFileCount = count,
                    cacheSizeBytes = bytes,
                    readingPointerStyle = saved.readingPointerStyle,
                    autoScrollSpeedLevel = saved.autoScrollSpeedLevel,
                    keepScreenOnMode = saved.keepScreenOnMode,
                    enableMultiBookmarks = saved.enableMultiBookmarks,
                    enableSmartTextSelection = saved.enableSmartTextSelection,
                    enableDocumentXRay = saved.enableDocumentXRay,
                    ttsKaraokeHighlight = saved.ttsKaraokeHighlight,
                    ttsStrictScanCheck = saved.ttsStrictScanCheck,
                    ttsAutoDetectLanguage = saved.ttsAutoDetectLanguage,
                    ttsVoiceNameVi = saved.ttsVoiceNameVi,
                    ttsVoiceNameEn = saved.ttsVoiceNameEn,
                    ttsVoiceNameDefault = saved.ttsVoiceNameDefault,
                    ttsSpeechRate = saved.ttsSpeechRate,
                    ttsSleepTimerMinutes = saved.ttsSleepTimerMinutes,
                    bookmarks = saved.bookmarks
                )
            }
            if (hasFullAccess || saved.authorizedFolders.isNotEmpty()) {
                rescanAllSources(silent = true)
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch { repo.prefsStore.setOnboardingCompleted(true) }
        _uiState.update { it.copy(onboardingCompleted = true) }
    }

    fun setReaderFontPreset(preset: ReaderFontPreset) {
        viewModelScope.launch { repo.prefsStore.setReaderFontPreset(preset) }
        _uiState.update { it.copy(readerFontPreset = preset) }
    }

    fun importCustomFonts(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val imported = CustomFontManager.importFontUris(ctx, uris)
            val all = withContext(Dispatchers.IO) { CustomFontManager.listInstalledFonts(ctx) }
            val msg = if (imported.isNotEmpty()) {
                ctx.getString(R.string.custom_fonts_imported_toast, imported.size)
            } else {
                ctx.getString(R.string.custom_fonts_invalid_toast)
            }
            _uiState.update { it.copy(customFonts = all, statusMessage = msg) }
        }
    }

    fun deleteCustomFont(fileName: String) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { CustomFontManager.deleteFont(ctx, fileName) }
            val all = withContext(Dispatchers.IO) { CustomFontManager.listInstalledFonts(ctx) }
            _uiState.update { it.copy(customFonts = all) }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        if (tab == MainTab.SETTINGS || tab == MainTab.GUIDE) {
            refreshCacheStats()
            checkUpdates(manual = false)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateFilter(filter: LibraryFilter, pinnedOnly: Boolean = false) {
        _uiState.update { it.copy(selectedFilter = filter, pinnedOnly = pinnedOnly) }
    }

    fun updateSort(option: LibrarySortOption) {
        val current = _uiState.value
        val newAscending = if (current.sortOption == option) {
            !current.sortAscending
        } else {
            option.defaultAscending
        }
        _uiState.update { it.copy(sortOption = option, sortAscending = newAscending) }
        viewModelScope.launch { repo.prefsStore.setLibrarySort(option, newAscending) }
    }

    fun setPinnedOnly(pinnedOnly: Boolean) {
        _uiState.update {
            it.copy(
                pinnedOnly = pinnedOnly,
                selectedFilter = if (pinnedOnly) LibraryFilter.ALL else it.selectedFilter
            )
        }
    }

    fun refreshDeviceScanPermission(autoScanIfNewlyGranted: Boolean) {
        val ctx = getApplication<Application>()
        val granted = DeviceDocumentScanner.hasDeviceScanPermission(ctx)
        val wasGranted = _uiState.value.hasDeviceScanAccess
        _uiState.update {
            it.copy(
                hasDeviceScanAccess = granted,
                onboardingCompleted = if (granted) true else it.onboardingCompleted
            )
        }
        if (granted) {
            viewModelScope.launch { repo.prefsStore.setOnboardingCompleted(true) }
            if (autoScanIfNewlyGranted && !wasGranted) {
                rescanAllSources(silent = false)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repo.prefsStore.setThemeMode(mode) }
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setDynamicColorEnabled(enabled) }
        _uiState.update { it.copy(dynamicColorEnabled = enabled) }
    }

    fun setReaderCanvasTheme(theme: ReaderCanvasTheme) {
        viewModelScope.launch { repo.prefsStore.setReaderCanvasTheme(theme) }
        _uiState.update { it.copy(readerCanvasTheme = theme) }
    }

    fun setFontSizeSp(size: Float) {
        val clamped = size.coerceIn(13f, 24f)
        viewModelScope.launch { repo.prefsStore.setFontSizeSp(clamped) }
        _uiState.update { it.copy(fontSizeSp = clamped) }
    }

    fun setPdfNightInvert(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setPdfNightInvert(enabled) }
        _uiState.update { it.copy(pdfNightInvert = enabled) }
    }

    fun setFreezeHeaderRow(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setFreezeHeaderRow(enabled) }
        _uiState.update { it.copy(freezeHeaderRow = enabled) }
    }

    fun setFitWidthLocked(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setFitWidthLocked(enabled) }
        _uiState.update { it.copy(fitWidthLocked = enabled) }
    }

    fun hideGestureHints() {
        viewModelScope.launch { repo.prefsStore.setGestureHintsHidden(true) }
        _uiState.update { it.copy(gestureHintsHidden = true) }
    }

    fun setReadingPointerStyle(style: ReadingPointerStyle) {
        viewModelScope.launch { repo.prefsStore.setReadingPointerStyle(style) }
        _uiState.update { it.copy(readingPointerStyle = style) }
    }

    fun setAutoScrollSpeedLevel(level: Int) {
        val clamped = level.coerceIn(1, 5)
        viewModelScope.launch { repo.prefsStore.setAutoScrollSpeedLevel(clamped) }
        _uiState.update { it.copy(autoScrollSpeedLevel = clamped) }
    }

    fun setKeepScreenOnMode(mode: KeepScreenOnMode) {
        viewModelScope.launch { repo.prefsStore.setKeepScreenOnMode(mode) }
        _uiState.update { it.copy(keepScreenOnMode = mode) }
    }

    fun setEnableMultiBookmarks(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setEnableMultiBookmarks(enabled) }
        _uiState.update { it.copy(enableMultiBookmarks = enabled) }
    }

    fun setEnableSmartTextSelection(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setEnableSmartTextSelection(enabled) }
        _uiState.update { it.copy(enableSmartTextSelection = enabled) }
    }

    fun setEnableDocumentXRay(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setEnableDocumentXRay(enabled) }
        _uiState.update { it.copy(enableDocumentXRay = enabled) }
    }

    fun setTtsKaraokeHighlight(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setTtsKaraokeHighlight(enabled) }
        _uiState.update { it.copy(ttsKaraokeHighlight = enabled) }
    }

    fun setTtsStrictScanCheck(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setTtsStrictScanCheck(enabled) }
        _uiState.update { it.copy(ttsStrictScanCheck = enabled) }
    }

    fun setTtsAutoDetectLanguage(enabled: Boolean) {
        viewModelScope.launch { repo.prefsStore.setTtsAutoDetectLanguage(enabled) }
        _uiState.update { it.copy(ttsAutoDetectLanguage = enabled) }
        syncTtsControllerPrefs()
    }

    fun selectSystemVoice(option: SystemVoiceOption) {
        val s = _uiState.value
        if (s.ttsAutoDetectLanguage) {
            when {
                option.isVietnamese -> {
                    viewModelScope.launch { repo.prefsStore.setTtsVoiceNameVi(option.name) }
                    _uiState.update { it.copy(ttsVoiceNameVi = option.name) }
                }
                option.isEnglish -> {
                    viewModelScope.launch { repo.prefsStore.setTtsVoiceNameEn(option.name) }
                    _uiState.update { it.copy(ttsVoiceNameEn = option.name) }
                }
                else -> {
                    viewModelScope.launch { repo.prefsStore.setTtsVoiceNameDefault(option.name) }
                    _uiState.update { it.copy(ttsVoiceNameDefault = option.name) }
                }
            }
        } else {
            viewModelScope.launch { repo.prefsStore.setTtsVoiceNameDefault(option.name) }
            _uiState.update { it.copy(ttsVoiceNameDefault = option.name) }
        }
        syncTtsControllerPrefs()
        if (ttsController.ttsState.value.isSpeaking) {
            ttsController.resume()
        }
    }

    fun setTtsSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.75f, 1.75f)
        viewModelScope.launch { repo.prefsStore.setTtsSpeechRate(clamped) }
        _uiState.update { it.copy(ttsSpeechRate = clamped) }
        ttsController.setSpeechRate(clamped)
    }

    fun setTtsSleepTimerMinutes(minutes: Int) {
        val safe = minutes.coerceAtLeast(0)
        viewModelScope.launch { repo.prefsStore.setTtsSleepTimerMinutes(safe) }
        _uiState.update { it.copy(ttsSleepTimerMinutes = safe) }
        ttsController.setSleepTimerMinutes(safe)
    }

    private fun syncTtsControllerPrefs() {
        val s = _uiState.value
        ttsController.applyPreferences(
            speechRate = s.ttsSpeechRate,
            autoDetectLanguage = s.ttsAutoDetectLanguage,
            voiceNameVi = s.ttsVoiceNameVi,
            voiceNameEn = s.ttsVoiceNameEn,
            voiceNameDefault = s.ttsVoiceNameDefault,
            sleepTimerMinutes = s.ttsSleepTimerMinutes
        )
    }

    fun addOrToggleBookmark(label: String, targetIndex: Int, scrollFraction: Float = 0f) {
        val entry = _uiState.value.activeEntry ?: return
        val ctx = getApplication<Application>()
        val existing = _uiState.value.bookmarks
        val duplicate = existing.firstOrNull { it.docId == entry.id && it.targetIndex == targetIndex && targetIndex >= 0 }
        if (duplicate != null) {
            removeBookmark(duplicate.id)
            return
        }
        val item = DocBookmark(
            id = "bm_${System.currentTimeMillis()}_${targetIndex}",
            docId = entry.id,
            label = label,
            targetIndex = targetIndex,
            scrollFraction = scrollFraction,
            createdAtMillis = System.currentTimeMillis()
        )
        val updated = listOf(item) + existing
        viewModelScope.launch { repo.prefsStore.saveBookmarks(updated) }
        _uiState.update {
            it.copy(
                bookmarks = updated,
                readerStatusBanner = ctx.getString(R.string.bookmark_added_toast, label)
            )
        }
    }

    fun removeBookmark(bookmarkId: String) {
        val ctx = getApplication<Application>()
        val updated = _uiState.value.bookmarks.filterNot { it.id == bookmarkId }
        viewModelScope.launch { repo.prefsStore.saveBookmarks(updated) }
        _uiState.update {
            it.copy(
                bookmarks = updated,
                readerStatusBanner = ctx.getString(R.string.bookmark_removed_toast)
            )
        }
    }

    fun openActiveDocumentXRay() {
        val doc = _uiState.value.activeDocument ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            val extractedPdf = if (doc is ParsedDocument.PdfHandle) {
                runCatching { PdfToolkit.extractAllText(ctx, File(doc.renderFilePath)) }.getOrNull()
            } else null
            val report = withContext(Dispatchers.Default) {
                DocumentXRayAnalyzer.analyze(
                    doc = doc,
                    extractedTextOverride = extractedPdf,
                    speechRate = _uiState.value.ttsSpeechRate
                )
            }
            _uiState.update { it.copy(isProcessingTool = false, activeXRayReport = report) }
        }
    }

    fun dismissXRaySheet() {
        _uiState.update { it.copy(activeXRayReport = null) }
    }

    fun dismissTtsUnsupportedNotice() {
        _uiState.update { it.copy(pendingTtsUnsupportedNotice = false) }
    }

    fun addAuthorizedFolder(treeUri: Uri) {
        val ctx = getApplication<Application>()
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val rwGranted = runCatching {
            ctx.contentResolver.takePersistableUriPermission(treeUri, rwFlags)
        }.isSuccess
        if (!rwGranted) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        val name = FolderScanner.resolveFolderName(ctx, treeUri)
        val newFolder = AuthorizedFolder(
            treeUriString = treeUri.toString(),
            displayName = name,
            addedAtMillis = System.currentTimeMillis()
        )
        val updatedFolders = (_uiState.value.authorizedFolders + newFolder).distinctBy { it.treeUriString }
        val updatedHiddenFolders = _uiState.value.hiddenFolderKeys - name.trim().lowercase()
        viewModelScope.launch {
            repo.prefsStore.setOnboardingCompleted(true)
            repo.prefsStore.saveAuthorizedFolders(updatedFolders)
            if (updatedHiddenFolders.size != _uiState.value.hiddenFolderKeys.size) {
                repo.prefsStore.saveHiddenFolderKeys(updatedHiddenFolders)
            }
        }
        _uiState.update {
            it.copy(
                onboardingCompleted = true,
                authorizedFolders = updatedFolders,
                hiddenFolderKeys = updatedHiddenFolders
            )
        }
        rescanAuthorizedFolders(silent = false)
    }

    fun removeAuthorizedFolder(folder: AuthorizedFolder) {
        val updated = _uiState.value.authorizedFolders.filterNot { it.treeUriString == folder.treeUriString }
        viewModelScope.launch { repo.prefsStore.saveAuthorizedFolders(updated) }
        _uiState.update { it.copy(authorizedFolders = updated) }
    }

    fun rescanAuthorizedFolders(silent: Boolean) = rescanAllSources(silent)

    fun rescanAllSources(silent: Boolean) {
        val ctx = getApplication<Application>()
        val folders = _uiState.value.authorizedFolders
        val hasDeviceAccess = DeviceDocumentScanner.hasDeviceScanPermission(ctx)
        if (!hasDeviceAccess && folders.isEmpty()) return
        _uiState.update { it.copy(isScanningFolders = true, hasDeviceScanAccess = hasDeviceAccess) }
        viewModelScope.launch {
            val deviceDocs = if (hasDeviceAccess) DeviceDocumentScanner.scanEntireDevice(ctx) else emptyList()
            val folderDocs = if (folders.isNotEmpty()) FolderScanner.scanFolders(ctx, folders) else emptyList()
            val hiddenIds = _uiState.value.hiddenDocIds
            val hiddenFolders = _uiState.value.hiddenFolderKeys
            val combinedNew = (deviceDocs + folderDocs).filterNot { doc ->
                doc.id in hiddenIds || doc.sourceLabel.trim().lowercase() in hiddenFolders
            }
            val merged = TextNormalizeUtils.deduplicateEntries(_uiState.value.recentDocs + combinedNew)
            repo.prefsStore.saveDocs(merged)
            val banner = when {
                hasDeviceAccess -> ctx.getString(R.string.device_scan_banner, deviceDocs.size + folderDocs.size)
                combinedNew.isNotEmpty() -> ctx.getString(R.string.sync_summary_banner, combinedNew.size, folders.size)
                else -> ctx.getString(R.string.device_scan_done_empty)
            }
            _uiState.update {
                it.copy(
                    recentDocs = merged,
                    isScanningFolders = false,
                    syncSummaryBanner = banner,
                    statusMessage = if (silent) it.statusMessage else banner
                )
            }
        }
    }

    fun openUri(uri: Uri, enterFullscreen: Boolean = true, password: String? = null) {
        ttsController.stop()
        _uiState.update {
            it.copy(
                onboardingCompleted = true,
                isLoadingDocument = true,
                errorMessage = null,
                pdfSearchHits = emptyList()
            )
        }
        viewModelScope.launch {
            repo.prefsStore.setOnboardingCompleted(true)
            runCatching {
                repo.importAndOpenUri(uri, password)
            }.onSuccess { (entry, parsed) ->
                val merged = TextNormalizeUtils.deduplicateEntries(listOf(entry) + _uiState.value.recentDocs)
                val updatedHiddenIds = _uiState.value.hiddenDocIds - entry.id
                repo.prefsStore.saveDocs(merged)
                if (updatedHiddenIds.size != _uiState.value.hiddenDocIds.size) {
                    repo.prefsStore.saveHiddenDocIds(updatedHiddenIds)
                }
                val (count, bytes) = repo.cacheStats()
                _uiState.update {
                    it.copy(
                        recentDocs = merged,
                        hiddenDocIds = updatedHiddenIds,
                        activeEntry = entry,
                        activeDocument = parsed,
                        parentZipEntry = null,
                        isReaderFullscreen = enterFullscreen,
                        isLoadingDocument = false,
                        pendingPasswordRequest = null,
                        cacheFileCount = count,
                        cacheSizeBytes = bytes
                    )
                }
            }.onFailure { err ->
                when (err) {
                    is PdfPasswordRequiredException -> _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            pendingPasswordRequest = PendingPasswordRequest.FromUri(uri, err.fileName, enterFullscreen, wrongAttempt = false)
                        )
                    }
                    is PdfInvalidPasswordException -> _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            pendingPasswordRequest = PendingPasswordRequest.FromUri(uri, err.fileName, enterFullscreen, wrongAttempt = true)
                        )
                    }
                    else -> _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorMessage = err.localizedMessage
                                ?: getApplication<Application>().getString(R.string.error_open_document)
                        )
                    }
                }
            }
        }
    }

    fun openEntry(entry: RecentDocEntry, enterFullscreen: Boolean = true, password: String? = null) {
        ttsController.stop()
        _uiState.update { it.copy(isLoadingDocument = true, errorMessage = null, pdfSearchHits = emptyList()) }
        viewModelScope.launch {
            runCatching {
                repo.openEntry(entry, password)
            }.onSuccess { (updatedEntry, parsed) ->
                val merged = TextNormalizeUtils.deduplicateEntries(listOf(updatedEntry) + _uiState.value.recentDocs)
                repo.prefsStore.saveDocs(merged)
                _uiState.update {
                    it.copy(
                        recentDocs = merged,
                        activeEntry = updatedEntry,
                        activeDocument = parsed,
                        parentZipEntry = null,
                        isReaderFullscreen = enterFullscreen,
                        isLoadingDocument = false,
                        pendingPasswordRequest = null
                    )
                }
            }.onFailure { err ->
                when (err) {
                    is PdfPasswordRequiredException -> _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            pendingPasswordRequest = PendingPasswordRequest.FromEntry(entry, enterFullscreen, wrongAttempt = false)
                        )
                    }
                    is PdfInvalidPasswordException -> _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            pendingPasswordRequest = PendingPasswordRequest.FromEntry(entry, enterFullscreen, wrongAttempt = true)
                        )
                    }
                    else -> _uiState.update {
                        it.copy(
                            isLoadingDocument = false,
                            errorMessage = getApplication<Application>().getString(R.string.error_open_document)
                        )
                    }
                }
            }
        }
    }

    fun submitPdfPassword(password: String) {
        val req = _uiState.value.pendingPasswordRequest ?: return
        when (req) {
            is PendingPasswordRequest.FromUri -> openUri(req.uri, req.enterFullscreen, password)
            is PendingPasswordRequest.FromEntry -> openEntry(req.entry, req.enterFullscreen, password)
        }
    }

    fun dismissPasswordPrompt() {
        _uiState.update { it.copy(pendingPasswordRequest = null) }
    }

    fun searchActivePdf(query: String) {
        val pdf = _uiState.value.activeDocument as? ParsedDocument.PdfHandle ?: return
        if (query.isBlank()) {
            _uiState.update { it.copy(pdfSearchHits = emptyList()) }
            return
        }
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val hits = runCatching {
                PdfToolkit.searchTextInPdf(ctx, File(pdf.renderFilePath), query)
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(pdfSearchHits = hits) }
        }
    }

    fun requestJumpToPdfPage(pageIndex: Int) {
        _uiState.update { it.copy(pdfJumpRequestPage = pageIndex) }
    }

    fun clearPdfJumpRequest() {
        _uiState.update { it.copy(pdfJumpRequestPage = null) }
    }

    fun setReaderFullscreen(fullscreen: Boolean) {
        _uiState.update { it.copy(isReaderFullscreen = fullscreen) }
    }

    fun openZipNestedEntry(zipFilePath: String, entryPath: String, displayName: String) {
        val currentZipEntry = _uiState.value.activeEntry
        ttsController.stop()
        _uiState.update { it.copy(isLoadingDocument = true, errorMessage = null, pdfSearchHits = emptyList()) }
        viewModelScope.launch {
            runCatching {
                repo.openZipNestedEntry(zipFilePath, entryPath, displayName)
            }.onSuccess { (nestedEntry, parsed) ->
                _uiState.update {
                    it.copy(
                        activeEntry = nestedEntry,
                        activeDocument = parsed,
                        parentZipEntry = currentZipEntry ?: it.parentZipEntry,
                        isReaderFullscreen = true,
                        isLoadingDocument = false,
                        pendingPasswordRequest = null
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isLoadingDocument = false,
                        errorMessage = getApplication<Application>().getString(R.string.zip_entry_open_error)
                    )
                }
            }
        }
    }

    fun closeReader() {
        val returnZip = _uiState.value.parentZipEntry
        if (returnZip != null) {
            openEntry(returnZip, enterFullscreen = true)
            return
        }
        ttsController.stop()
        viewModelScope.launch { repo.closePdfRenderer() }
        _uiState.update {
            it.copy(
                activeDocument = null,
                activeEntry = null,
                parentZipEntry = null,
                isReaderFullscreen = false,
                pdfSearchHits = emptyList(),
                readerStatusBanner = null,
                activeXRayReport = null,
                pendingTtsUnsupportedNotice = false,
                isPreparingTts = false
            )
        }
    }

    fun updateReadingProgress(pageOrSlide: Int, total: Int) {
        val current = _uiState.value.activeEntry ?: return
        if (current.lastPageOrSlide == pageOrSlide && current.totalPagesOrSlides == total) return
        val updated = current.copy(lastPageOrSlide = pageOrSlide, totalPagesOrSlides = total)
        val newList = _uiState.value.recentDocs.map { if (it.id == updated.id) updated else it }
        viewModelScope.launch { repo.prefsStore.saveDocs(newList) }
        _uiState.update { it.copy(activeEntry = updated, recentDocs = newList) }
    }

    fun togglePin(entry: RecentDocEntry) {
        val updated = entry.copy(isPinned = !entry.isPinned)
        val newList = TextNormalizeUtils.deduplicateEntries(
            _uiState.value.recentDocs.map { if (it.id == entry.id) updated else it }
        )
        viewModelScope.launch { repo.prefsStore.saveDocs(newList) }
        _uiState.update { state ->
            state.copy(
                recentDocs = newList,
                activeEntry = if (state.activeEntry?.id == entry.id) updated else state.activeEntry
            )
        }
    }

    fun removeRecent(entry: RecentDocEntry) {
        repo.deleteCachedFile(entry)
        val newList = _uiState.value.recentDocs.filterNot { it.id == entry.id }
        val newHiddenIds = _uiState.value.hiddenDocIds + entry.id
        viewModelScope.launch {
            repo.prefsStore.saveDocs(newList)
            repo.prefsStore.saveHiddenDocIds(newHiddenIds)
        }
        val (count, bytes) = repo.cacheStats()
        _uiState.update { state ->
            val closedActive = state.activeEntry?.id == entry.id
            state.copy(
                recentDocs = newList,
                hiddenDocIds = newHiddenIds,
                activeEntry = if (closedActive) null else state.activeEntry,
                activeDocument = if (closedActive) null else state.activeDocument,
                isReaderFullscreen = if (closedActive) false else state.isReaderFullscreen,
                cacheFileCount = count,
                cacheSizeBytes = bytes
            )
        }
    }

    fun hideFolderFromLibrary(folderLabel: String, entriesInFolder: List<RecentDocEntry>) {
        val folderNorm = folderLabel.trim().lowercase()
        val idsToRemove = entriesInFolder.map { it.id }.toSet()
        entriesInFolder.forEach { repo.deleteCachedFile(it) }
        val newList = _uiState.value.recentDocs.filterNot { it.id in idsToRemove }
        val newHiddenFolders = _uiState.value.hiddenFolderKeys + folderNorm
        viewModelScope.launch {
            repo.prefsStore.saveDocs(newList)
            repo.prefsStore.saveHiddenFolderKeys(newHiddenFolders)
        }
        val (count, bytes) = repo.cacheStats()
        _uiState.update { state ->
            val closedActive = state.activeEntry?.id in idsToRemove
            state.copy(
                recentDocs = newList,
                hiddenFolderKeys = newHiddenFolders,
                activeEntry = if (closedActive) null else state.activeEntry,
                activeDocument = if (closedActive) null else state.activeDocument,
                isReaderFullscreen = if (closedActive) false else state.isReaderFullscreen,
                cacheFileCount = count,
                cacheSizeBytes = bytes,
                statusMessage = getApplication<Application>().getString(R.string.folder_hidden_banner, folderLabel)
            )
        }
    }

    fun restoreHiddenItems() {
        viewModelScope.launch {
            repo.prefsStore.saveHiddenDocIds(emptySet())
            repo.prefsStore.saveHiddenFolderKeys(emptySet())
        }
        _uiState.update { it.copy(hiddenDocIds = emptySet(), hiddenFolderKeys = emptySet()) }
        rescanAllSources(silent = false)
    }

    fun requestDeleteEntryFromDevice(entry: RecentDocEntry) {
        _uiState.update {
            it.copy(
                pendingDeleteConfirm = PendingDeleteConfirm(
                    entries = listOf(entry),
                    targetLabel = entry.displayName,
                    folderLabelIfBulk = null
                )
            )
        }
    }

    fun requestDeleteFolderDocsFromDevice(folderLabel: String, entries: List<RecentDocEntry>) {
        if (StorageDeleteHelper.isProtectedSystemFolder(folderLabel)) {
            _uiState.update {
                it.copy(errorMessage = getApplication<Application>().getString(R.string.system_folder_delete_blocked))
            }
            return
        }
        _uiState.update {
            it.copy(
                pendingDeleteConfirm = PendingDeleteConfirm(
                    entries = entries,
                    targetLabel = folderLabel,
                    folderLabelIfBulk = folderLabel
                )
            )
        }
    }

    fun dismissDeleteConfirm() {
        _uiState.update { it.copy(pendingDeleteConfirm = null) }
    }

    fun confirmDeleteFromDevice() {
        val req = _uiState.value.pendingDeleteConfirm ?: return
        _uiState.update { it.copy(pendingDeleteConfirm = null) }
        inProgressDeleteTargets = req.entries
        inProgressDeleteFolderLabel = req.folderLabelIfBulk
        executeInProgressDelete()
    }

    fun clearDeletePermAction() {
        _uiState.update { it.copy(pendingDeletePermAction = null) }
    }

    fun retryInProgressDelete() {
        if (inProgressDeleteTargets.isNotEmpty()) {
            executeInProgressDelete()
        }
    }

    fun onSafWriteGrantedForDelete(treeUri: Uri) {
        addAuthorizedFolder(treeUri)
        retryInProgressDelete()
    }

    fun onMediaStoreDeleteConfirmed() {
        val targets = inProgressDeleteTargets
        val folderLabel = inProgressDeleteFolderLabel
        inProgressDeleteTargets = emptyList()
        inProgressDeleteFolderLabel = null
        finalizeDeletedIds(targets.map { it.id }.toSet(), failedCount = 0, folderLabel = folderLabel)
    }

    fun cancelInProgressDelete(deniedByUser: Boolean = true) {
        inProgressDeleteTargets = emptyList()
        inProgressDeleteFolderLabel = null
        if (deniedByUser) {
            _uiState.update {
                it.copy(statusMessage = getApplication<Application>().getString(R.string.delete_permission_denied))
            }
        }
    }

    private fun executeInProgressDelete() {
        val ctx = getApplication<Application>()
        val targets = inProgressDeleteTargets
        val folderLabel = inProgressDeleteFolderLabel
        if (targets.isEmpty()) return
        viewModelScope.launch {
            when (
                val outcome = StorageDeleteHelper.performDelete(
                    context = ctx,
                    targets = targets,
                    authorizedFolders = _uiState.value.authorizedFolders,
                    deleteEmptyCustomFolderLabel = folderLabel
                )
            ) {
                is DeleteOutcome.Completed -> {
                    inProgressDeleteTargets = emptyList()
                    inProgressDeleteFolderLabel = null
                    finalizeDeletedIds(outcome.deletedIds, outcome.failedCount, folderLabel)
                }
                is DeleteOutcome.NeedsAllFilesPermission -> {
                    _uiState.update { it.copy(pendingDeletePermAction = DeletePermissionAction.OpenAllFilesSettings) }
                }
                is DeleteOutcome.NeedsLegacyWritePermission -> {
                    _uiState.update { it.copy(pendingDeletePermAction = DeletePermissionAction.RequestLegacyWritePermission) }
                }
                is DeleteOutcome.NeedsSafWritePermission -> {
                    _uiState.update {
                        it.copy(pendingDeletePermAction = DeletePermissionAction.RequestSafWriteTree(outcome.initialTreeUri))
                    }
                }
                is DeleteOutcome.NeedsMediaStoreDeleteConfirm -> {
                    _uiState.update {
                        it.copy(pendingDeletePermAction = DeletePermissionAction.LaunchMediaStoreDelete(outcome.intentSender))
                    }
                }
            }
        }
    }

    private fun finalizeDeletedIds(deletedIds: Set<String>, failedCount: Int, folderLabel: String?) {
        val ctx = getApplication<Application>()
        val currentList = _uiState.value.recentDocs
        val deletedEntries = currentList.filter { it.id in deletedIds }
        deletedEntries.forEach { repo.deleteCachedFile(it) }

        val remainingDocs = currentList.filterNot { it.id in deletedIds }
        val updatedFolders = if (folderLabel != null && failedCount == 0 && !StorageDeleteHelper.isProtectedSystemFolder(folderLabel)) {
            _uiState.value.authorizedFolders.filterNot { it.displayName.equals(folderLabel, ignoreCase = true) }
        } else {
            _uiState.value.authorizedFolders
        }

        viewModelScope.launch {
            repo.prefsStore.saveDocs(remainingDocs)
            if (updatedFolders.size != _uiState.value.authorizedFolders.size) {
                repo.prefsStore.saveAuthorizedFolders(updatedFolders)
            }
        }
        val (count, bytes) = repo.cacheStats()
        val msg = when {
            deletedIds.isNotEmpty() && failedCount == 0 -> ctx.getString(R.string.delete_success_banner, deletedIds.size)
            deletedIds.isNotEmpty() -> ctx.getString(R.string.delete_partial_banner, deletedIds.size, failedCount)
            else -> ctx.getString(R.string.delete_failed_banner)
        }
        _uiState.update { state ->
            val closedActive = state.activeEntry?.id in deletedIds
            state.copy(
                recentDocs = remainingDocs,
                authorizedFolders = updatedFolders,
                activeEntry = if (closedActive) null else state.activeEntry,
                activeDocument = if (closedActive) null else state.activeDocument,
                isReaderFullscreen = if (closedActive) false else state.isReaderFullscreen,
                cacheFileCount = count,
                cacheSizeBytes = bytes,
                statusMessage = msg
            )
        }
    }

    fun clearUnpinnedCache() {
        val pinnedNames = _uiState.value.recentDocs.filter { it.isPinned }.map { it.cachedFileName }.toSet()
        repo.clearUnpinnedCache(pinnedNames)
        val remaining = _uiState.value.recentDocs.filter { it.isPinned }
        viewModelScope.launch { repo.prefsStore.saveDocs(remaining) }
        val (count, bytes) = repo.cacheStats()
        _uiState.update {
            it.copy(
                recentDocs = remaining,
                cacheFileCount = count,
                cacheSizeBytes = bytes,
                statusMessage = getApplication<Application>().getString(R.string.cache_cleared_toast)
            )
        }
    }

    fun clearTransientMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null, readerStatusBanner = null) }
    }

    // ---------- Open-Source Tools & Converters ----------

    fun convertImagesToPdf(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                DocumentExporter.exportImagesToPdf(ctx, uris, "Images_${System.currentTimeMillis() % 10000}")
            }.onSuccess { pdfFile ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        statusMessage = ctx.getString(R.string.tool_done_banner, pdfFile.name)
                    )
                }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure {
                _uiState.update {
                    it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error))
                }
            }
        }
    }

    fun mergeSelectedPdfs(uris: List<Uri>) {
        val ctx = getApplication<Application>()
        if (uris.size < 2) {
            _uiState.update { it.copy(errorMessage = ctx.getString(R.string.pick_at_least_two_pdfs)) }
            return
        }
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val files = repo.copyUrisToTempFiles(uris, "merge")
                val outDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                val outFile = File(outDir, "DocConnect_Merged_${System.currentTimeMillis() % 10000}.pdf")
                PdfToolkit.mergePdfs(ctx, files, outFile)
            }.onSuccess { mergedFile ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        statusMessage = ctx.getString(R.string.tool_done_banner, mergedFile.name)
                    )
                }
                launchShareIntent(mergedFile, "application/pdf")
            }.onFailure { err ->
                val msg = if (err is com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException ||
                    err is PdfPasswordRequiredException
                ) {
                    ctx.getString(R.string.pdf_locked_for_tool_error)
                } else {
                    ctx.getString(R.string.export_error)
                }
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = msg) }
            }
        }
    }

    fun extractPdfUriToTxt(uri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (_, parsed) = repo.importAndOpenUri(uri)
                DocumentExporter.exportToTxt(ctx, parsed)
            }.onSuccess { txtFile ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        statusMessage = ctx.getString(R.string.tool_done_banner, txtFile.name)
                    )
                }
                launchShareIntent(txtFile, "text/plain")
            }.onFailure { err ->
                val msg = if (err is PdfPasswordRequiredException) {
                    ctx.getString(R.string.pdf_locked_for_tool_error)
                } else {
                    ctx.getString(R.string.export_error)
                }
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = msg) }
            }
        }
    }

    fun exportExcelUriToCsv(uri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (_, parsed) = repo.importAndOpenUri(uri)
                val sheetDoc = parsed as? ParsedDocument.SpreadsheetDocument
                    ?: throw IllegalStateException("Not a spreadsheet")
                DocumentExporter.exportToCsv(ctx, sheetDoc, 0)
            }.onSuccess { outFile ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        statusMessage = ctx.getString(R.string.tool_done_banner, outFile.name)
                    )
                }
                launchShareIntent(outFile, "text/csv")
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun printUriDirectly(uri: Uri, activityContext: android.content.Context) {
        val fontPreset = _uiState.value.readerFontPreset
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (_, parsed) = repo.importAndOpenUri(uri)
                WebViewPdfExporter.printDocumentWithVectorPdf(activityContext, parsed, fontPreset)
            }.onSuccess {
                _uiState.update { it.copy(isProcessingTool = false) }
            }.onFailure { err ->
                val msg = if (err is PdfPasswordRequiredException) {
                    activityContext.getString(R.string.pdf_locked_for_tool_error)
                } else {
                    activityContext.getString(R.string.export_error)
                }
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = msg) }
            }
        }
    }

    fun prepareSplitPdf(uri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (name, _) = repo.queryDisplayNameAndSize(uri)
                val files = repo.copyUrisToTempFiles(listOf(uri), "split")
                val srcFile = files.firstOrNull() ?: throw IllegalStateException("Cannot copy PDF")
                val count = PdfToolkit.getPageCount(ctx, srcFile)
                PendingSplitPdfRequest(uri, srcFile, name, count)
            }.onSuccess { req ->
                _uiState.update { it.copy(isProcessingTool = false, pendingSplitRequest = req) }
            }.onFailure { err ->
                val msg = if (err is com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
                    ctx.getString(R.string.pdf_locked_for_tool_error)
                } else {
                    ctx.getString(R.string.export_error)
                }
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = msg) }
            }
        }
    }

    private fun stagePdfTarget(uri: Uri, prefix: String, onReady: (PendingPdfToolTarget) -> Unit) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (name, _) = repo.queryDisplayNameAndSize(uri)
                val src = repo.copyUrisToTempFiles(listOf(uri), prefix).firstOrNull()
                    ?: throw IllegalStateException("Cannot copy PDF")
                PendingPdfToolTarget(uri, src, name)
            }.onSuccess { target ->
                _uiState.update { it.copy(isProcessingTool = false) }
                onReady(target)
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun prepareRotatePdf(uri: Uri) = stagePdfTarget(uri, "rot") { t -> _uiState.update { it.copy(pendingRotatePdf = t) } }
    fun dismissRotatePdf() = _uiState.update { it.copy(pendingRotatePdf = null) }

    fun executeRotatePdf(degrees: Int) {
        val target = _uiState.value.pendingRotatePdf ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true, pendingRotatePdf = null) }
        viewModelScope.launch {
            runCatching {
                val out = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "Rotated_${degrees}_${target.displayName}")
                PdfToolkit.rotatePdfPages(ctx, target.sourceFile, degrees, out)
            }.onSuccess { pdfFile ->
                _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.tool_done_banner, pdfFile.name)) }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun prepareWatermarkPdf(uri: Uri) = stagePdfTarget(uri, "wm") { t -> _uiState.update { it.copy(pendingWatermarkPdf = t) } }
    fun dismissWatermarkPdf() = _uiState.update { it.copy(pendingWatermarkPdf = null) }

    fun executeWatermarkPdf(text: String) {
        val target = _uiState.value.pendingWatermarkPdf ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true, pendingWatermarkPdf = null) }
        viewModelScope.launch {
            runCatching {
                val out = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "Watermark_${target.displayName}")
                PdfToolkit.addWatermarkToPdf(ctx, target.sourceFile, text, out)
            }.onSuccess { pdfFile ->
                _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.tool_done_banner, pdfFile.name)) }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun addPageNumbersToPdfUri(uri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (name, _) = repo.queryDisplayNameAndSize(uri)
                val src = repo.copyUrisToTempFiles(listOf(uri), "num").firstOrNull() ?: throw IllegalStateException("Copy failed")
                val out = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "Numbered_$name")
                PdfToolkit.addPageNumbersToPdf(ctx, src, out)
            }.onSuccess { pdfFile ->
                _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.tool_done_banner, pdfFile.name)) }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun compressPdfUri(uri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (name, _) = repo.queryDisplayNameAndSize(uri)
                val src = repo.copyUrisToTempFiles(listOf(uri), "cmp").firstOrNull() ?: throw IllegalStateException("Copy failed")
                val out = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "Compact_$name")
                PdfToolkit.compressPdf(ctx, src, out)
            }.onSuccess { pdfFile ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        statusMessage = ctx.getString(R.string.tool_done_banner, "${pdfFile.name} (${TextNormalizeUtils.formatFileSize(pdfFile.length())})")
                    )
                }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun prepareProtectPdf(uri: Uri) = stagePdfTarget(uri, "lock") { t -> _uiState.update { it.copy(pendingProtectPdf = t) } }
    fun dismissProtectPdf() = _uiState.update { it.copy(pendingProtectPdf = null) }

    fun executeProtectPdf(password: String) {
        val target = _uiState.value.pendingProtectPdf ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true, pendingProtectPdf = null) }
        viewModelScope.launch {
            runCatching {
                val out = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "Protected_${target.displayName}")
                PdfToolkit.protectPdfWithPassword(ctx, target.sourceFile, password, out)
            }.onSuccess { pdfFile ->
                _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.tool_done_banner, pdfFile.name)) }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun prepareUnlockPdf(uri: Uri) = stagePdfTarget(uri, "unlk") { t -> _uiState.update { it.copy(pendingUnlockPdf = t) } }
    fun dismissUnlockPdf() = _uiState.update { it.copy(pendingUnlockPdf = null) }

    fun executeUnlockPdf(password: String) {
        val target = _uiState.value.pendingUnlockPdf ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true, pendingUnlockPdf = null) }
        viewModelScope.launch {
            runCatching {
                val out = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "Unlocked_${target.displayName}")
                PdfToolkit.unlockPdfPermanent(ctx, target.sourceFile, password, out)
            }.onSuccess { pdfFile ->
                _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.tool_done_banner, pdfFile.name)) }
                launchShareIntent(pdfFile, "application/pdf")
            }.onFailure { err ->
                val msg = if (err is com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
                    ctx.getString(R.string.pdf_password_wrong)
                } else {
                    ctx.getString(R.string.export_error)
                }
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = msg) }
            }
        }
    }

    fun extractOfficeMediaUri(uri: Uri) {
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val (name, _) = repo.queryDisplayNameAndSize(uri)
                val baseName = name.substringBeforeLast('.').ifBlank { "Office" }
                val outZip = File(File(ctx.cacheDir, "exports").apply { mkdirs() }, "${baseName}_images.zip")
                val input = ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Cannot read file")
                input.use { PdfToolkit.extractOfficeMediaZip(it, outZip) }
            }.onSuccess { (count, zipFile) ->
                if (count == 0) {
                    zipFile.delete()
                    _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.t_no_media_found)) }
                } else {
                    _uiState.update { it.copy(isProcessingTool = false, statusMessage = ctx.getString(R.string.t_media_extracted, count)) }
                    launchShareIntent(zipFile, "application/zip")
                }
            }.onFailure {
                _uiState.update { it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun executeSplitPdf(rangeSpec: String) {
        val req = _uiState.value.pendingSplitRequest ?: return
        val ctx = getApplication<Application>()
        val pages = TextNormalizeUtils.parsePageRangeSpec(rangeSpec, req.totalPages)
        if (pages.isEmpty()) {
            _uiState.update { it.copy(errorMessage = ctx.getString(R.string.invalid_page_range)) }
            return
        }
        _uiState.update { it.copy(pendingSplitRequest = null, isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                val outDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                val stem = req.displayName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9._-]"), "_").take(36)
                val outFile = File(outDir, "${stem}_split.pdf")
                PdfToolkit.splitPdfPages(ctx, req.sourceFile, pages, outFile)
            }.onSuccess { outFile ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        statusMessage = ctx.getString(R.string.tool_done_banner, outFile.name)
                    )
                }
                launchShareIntent(outFile, "application/pdf")
            }.onFailure {
                _uiState.update {
                    it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error))
                }
            }
        }
    }

    fun dismissSplitDialog() {
        _uiState.update { it.copy(pendingSplitRequest = null) }
    }

    suspend fun renderPdfPage(pdfPath: String, pageIndex: Int, targetWidthPx: Int): Bitmap? =
        repo.renderPdfPage(pdfPath, pageIndex, targetWidthPx)

    fun shareOriginalActiveDocument() {
        val entry = _uiState.value.activeEntry ?: return
        val cached = repo.getCachedFileForEntry(entry) ?: return
        val mime = when (entry.format) {
            DocFormat.PDF -> "application/pdf"
            DocFormat.DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            DocFormat.ODT -> "application/vnd.oasis.opendocument.text"
            DocFormat.RTF -> "application/rtf"
            DocFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            DocFormat.XLS -> "application/vnd.ms-excel"
            DocFormat.ODS -> "application/vnd.oasis.opendocument.spreadsheet"
            DocFormat.CSV -> "text/csv"
            DocFormat.PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            DocFormat.MARKDOWN -> "text/markdown"
            DocFormat.XML -> "application/xml"
            DocFormat.JSON -> "application/json"
            DocFormat.HTML -> "text/html"
            DocFormat.EPUB -> "application/epub+zip"
            DocFormat.EMAIL -> "message/rfc822"
            DocFormat.SVG -> "image/svg+xml"
            DocFormat.XPS -> "application/vnd.ms-xpsdocument"
            DocFormat.SQLITE -> "application/vnd.sqlite3"
            DocFormat.ARCHIVE -> "application/zip"
            else -> "text/plain"
        }
        launchShareIntent(cached, mime)
    }

    fun exportAndShareActiveAsTxt() {
        val doc = _uiState.value.activeDocument ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                DocumentExporter.exportToTxt(ctx, doc)
            }.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        readerStatusBanner = ctx.getString(R.string.tool_done_banner, file.name)
                    )
                }
                launchShareIntent(file, "text/plain")
            }.onFailure {
                _uiState.update {
                    it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error))
                }
            }
        }
    }

    fun exportAndShareActiveSheetCsv(sheetIndex: Int) {
        val doc = _uiState.value.activeDocument as? ParsedDocument.SpreadsheetDocument ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                DocumentExporter.exportToCsv(ctx, doc, sheetIndex)
            }.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        readerStatusBanner = ctx.getString(R.string.tool_done_banner, file.name)
                    )
                }
                launchShareIntent(file, "text/csv")
            }.onFailure {
                _uiState.update {
                    it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error))
                }
            }
        }
    }

    fun exportAndSharePdfPagePng(pageIndex: Int) {
        val doc = _uiState.value.activeDocument as? ParsedDocument.PdfHandle ?: return
        val ctx = getApplication<Application>()
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                DocumentExporter.exportPdfPageAsPng(ctx, doc.renderFilePath, doc.title, pageIndex)
            }.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        readerStatusBanner = ctx.getString(R.string.tool_done_banner, file.name)
                    )
                }
                launchShareIntent(file, "image/png")
            }.onFailure {
                _uiState.update {
                    it.copy(isProcessingTool = false, errorMessage = ctx.getString(R.string.export_error))
                }
            }
        }
    }

    fun printActiveDocument(activityContext: android.content.Context) {
        val doc = _uiState.value.activeDocument ?: return
        val fontPreset = _uiState.value.readerFontPreset
        _uiState.update { it.copy(isProcessingTool = true) }
        viewModelScope.launch {
            runCatching {
                WebViewPdfExporter.printDocumentWithVectorPdf(activityContext, doc, fontPreset)
            }.onSuccess {
                _uiState.update { it.copy(isProcessingTool = false) }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isProcessingTool = false,
                        errorMessage = activityContext.getString(R.string.export_error)
                    )
                }
            }
        }
    }

    fun toggleReadAloud(currentPageOrSlide: Int = 0) {
        if (ttsController.ttsState.value.isDockVisible) {
            ttsController.stop()
            return
        }
        startReadAloudInternal(currentPageOrSlide = currentPageOrSlide, startFromText = null)
    }

    fun speakFromCaretText(extractedText: String, currentPageOrSlide: Int = 0) {
        if (extractedText.isBlank()) {
            startReadAloudInternal(currentPageOrSlide = currentPageOrSlide, startFromText = null)
            return
        }
        startReadAloudInternal(currentPageOrSlide = currentPageOrSlide, startFromText = extractedText)
    }

    fun speakSelectedSnippet(selectedText: String) {
        val cleaned = selectedText.trim()
        if (cleaned.isEmpty()) return
        syncTtsControllerPrefs()
        ttsController.speakText(cleaned)
    }

    fun shareSelectedSnippet(selectedText: String) {
        val cleaned = selectedText.trim()
        if (cleaned.isEmpty()) return
        val ctx = getApplication<Application>()
        val docTitle = _uiState.value.activeDocument?.title ?: _uiState.value.activeEntry?.displayName.orEmpty()
        val body = if (docTitle.isNotBlank()) "[$docTitle]\n\n$cleaned" else cleaned
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, docTitle)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        val chooser = Intent.createChooser(sendIntent, ctx.getString(R.string.selection_share_btn)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(chooser) }
    }

    private fun startReadAloudInternal(currentPageOrSlide: Int, startFromText: String?) {
        val doc = _uiState.value.activeDocument ?: return
        val ctx = getApplication<Application>()
        val strictScan = _uiState.value.ttsStrictScanCheck
        syncTtsControllerPrefs()

        _uiState.update { it.copy(isPreparingTts = true) }
        viewModelScope.launch {
            when (doc) {
                is ParsedDocument.PdfHandle -> {
                    val pages = runCatching { PdfToolkit.extractPagesText(ctx, File(doc.renderFilePath)) }.getOrDefault(emptyList())
                    val result = withContext(Dispatchers.Default) {
                        TextReadabilityAnalyzer.evaluatePdfPages(pages, enforceStrictCheck = strictScan)
                    }
                    _uiState.update { it.copy(isPreparingTts = false) }
                    if (result.status == TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY || result.segments.isEmpty()) {
                        _uiState.update { it.copy(pendingTtsUnsupportedNotice = true) }
                        return@launch
                    }
                    val startSegIdx = if (currentPageOrSlide > 0) {
                        result.segments.indexOfFirst { it.pageOrSlideIndex >= currentPageOrSlide }.takeIf { it >= 0 } ?: 0
                    } else 0
                    ttsController.speakSegments(result.segments, startIndex = startSegIdx)
                }
                is ParsedDocument.PresentationDocument -> {
                    val result = withContext(Dispatchers.Default) {
                        TextReadabilityAnalyzer.evaluatePresentationSlides(doc, enforceStrictCheck = strictScan)
                    }
                    _uiState.update { it.copy(isPreparingTts = false) }
                    if (result.status == TtsReadabilityStatus.UNSUPPORTED_SCAN_OR_BLURRY || result.segments.isEmpty()) {
                        _uiState.update { it.copy(pendingTtsUnsupportedNotice = true) }
                        return@launch
                    }
                    val startSegIdx = if (currentPageOrSlide > 0) {
                        result.segments.indexOfFirst { it.pageOrSlideIndex >= currentPageOrSlide }.takeIf { it >= 0 } ?: 0
                    } else 0
                    ttsController.speakSegments(result.segments, startIndex = startSegIdx)
                }
                is ParsedDocument.LegacyOfficeDocument -> {
                    val raw = doc.extractedLines.joinToString("\n")
                    val readable = !strictScan || TextReadabilityAnalyzer.isTextReadableForTts(raw, minAlphaNum = 6)
                    _uiState.update { it.copy(isPreparingTts = false) }
                    if (!readable) {
                        _uiState.update { it.copy(pendingTtsUnsupportedNotice = true) }
                        return@launch
                    }
                    val segs = TextReadabilityAnalyzer.buildSegmentsFromDocument(doc, startFromText, currentPageOrSlide)
                    if (segs.isNotEmpty()) ttsController.speakSegments(segs)
                }
                else -> {
                    val segs = withContext(Dispatchers.Default) {
                        TextReadabilityAnalyzer.buildSegmentsFromDocument(
                            doc = doc,
                            startFromText = startFromText,
                            startPageOrSlide = currentPageOrSlide
                        )
                    }
                    _uiState.update { it.copy(isPreparingTts = false) }
                    if (segs.isNotEmpty()) {
                        ttsController.speakSegments(segs)
                    } else {
                        _uiState.update { it.copy(pendingTtsUnsupportedNotice = true) }
                    }
                }
            }
        }
    }

    fun checkUpdates(manual: Boolean) {
        val ctx = getApplication<Application>()
        if (!BuildConfig.ENABLE_GITHUB_UPDATES) {
            if (manual) {
                _uiState.update {
                    it.copy(statusMessage = ctx.getString(R.string.update_status_latest, "v${BuildConfig.VERSION_NAME}"))
                }
            }
            return
        }
        val existing = _uiState.value.latestFoundUpdate
        if (manual && existing != null) {
            _uiState.update { it.copy(pendingUpdateDialog = existing) }
            return
        }
        if (_uiState.value.isCheckingUpdate) return

        _uiState.update { it.copy(isCheckingUpdate = true) }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                GitHubUpdateChecker.checkLatestRelease(
                    context = ctx,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    currentVersionCode = BuildConfig.VERSION_CODE.toLong(),
                    manual = manual,
                    minIntervalMs = if (manual) 0L else 60_000L
                )
            }
            when (res) {
                is GitHubUpdateChecker.CheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            latestFoundUpdate = res.release,
                            pendingUpdateDialog = res.release
                        )
                    }
                }
                is GitHubUpdateChecker.CheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            latestFoundUpdate = null,
                            statusMessage = if (manual) {
                                ctx.getString(R.string.update_status_latest, "v${BuildConfig.VERSION_NAME}")
                            } else {
                                it.statusMessage
                            }
                        )
                    }
                }
                is GitHubUpdateChecker.CheckResult.SkippedOrThrottled -> {
                    _uiState.update { it.copy(isCheckingUpdate = false) }
                }
                is GitHubUpdateChecker.CheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            statusMessage = if (manual) {
                                ctx.getString(R.string.update_check_failed, res.reason)
                            } else {
                                it.statusMessage
                            }
                        )
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(pendingUpdateDialog = null) }
    }

    fun shareEntry(entry: RecentDocEntry) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                val cached = repo.getCachedFileForEntry(entry)
                val targetFile = if (cached != null) {
                    cached
                } else {
                    val uri = Uri.parse(entry.uriString)
                    val outDir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                    val safeName = entry.displayName.replace(Regex("[^A-Za-z0-9._\\-\\p{L} ]"), "_")
                    val temp = File(outDir, safeName)
                    if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                        File(uri.path!!).copyTo(temp, overwrite = true)
                    } else {
                        ctx.contentResolver.openInputStream(uri)?.use { input ->
                            temp.outputStream().use { out -> input.copyTo(out) }
                        } ?: throw IllegalStateException("File unavailable")
                    }
                    temp
                }
                val mime = when (entry.format) {
                    DocFormat.PDF -> "application/pdf"
                    DocFormat.DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    DocFormat.ODT -> "application/vnd.oasis.opendocument.text"
                    DocFormat.RTF -> "application/rtf"
                    DocFormat.XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    DocFormat.XLS -> "application/vnd.ms-excel"
                    DocFormat.ODS -> "application/vnd.oasis.opendocument.spreadsheet"
                    DocFormat.CSV -> "text/csv"
                    DocFormat.PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                    DocFormat.MARKDOWN -> "text/markdown"
                    DocFormat.XML -> "application/xml"
                    DocFormat.JSON -> "application/json"
                    DocFormat.HTML -> "text/html"
                    DocFormat.EPUB -> "application/epub+zip"
                    DocFormat.EMAIL -> "message/rfc822"
                    DocFormat.SVG -> "image/svg+xml"
                    DocFormat.XPS -> "application/vnd.ms-xpsdocument"
                    DocFormat.SQLITE -> "application/vnd.sqlite3"
                    DocFormat.ARCHIVE -> "application/zip"
                    else -> "*/*"
                }
                launchShareIntent(targetFile, mime)
            }.onFailure {
                _uiState.update { it.copy(errorMessage = ctx.getString(R.string.export_error)) }
            }
        }
    }

    fun filteredDocs(): List<RecentDocEntry> {
        val state = _uiState.value
        val normQuery = TextNormalizeUtils.normalizeForSearch(state.searchQuery)
        val filtered = state.recentDocs.filter { doc ->
            val pinOk = !state.pinnedOnly || doc.isPinned
            val filterOk = TextNormalizeUtils.matchesFilter(doc.format, state.selectedFilter)
            val queryOk = normQuery.isEmpty() ||
                TextNormalizeUtils.normalizeForSearch(doc.displayName).contains(normQuery)
            pinOk && filterOk && queryOk
        }
        return LibrarySortHelper.sortDocs(filtered, state.sortOption, state.sortAscending)
    }

    private fun refreshCacheStats() {
        val (count, bytes) = repo.cacheStats()
        _uiState.update { it.copy(cacheFileCount = count, cacheSizeBytes = bytes) }
    }

    private fun launchShareIntent(file: File, mimeType: String) {
        val ctx = getApplication<Application>()
        val intent = DocumentExporter.buildShareIntent(
            context = ctx,
            file = file,
            mimeType = mimeType,
            chooserTitle = ctx.getString(R.string.convert_and_share)
        )
        ctx.startActivity(intent)
    }

    override fun onCleared() {
        super.onCleared()
        ttsController.release()
    }
}
