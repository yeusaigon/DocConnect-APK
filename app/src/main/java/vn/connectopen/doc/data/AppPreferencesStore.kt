package vn.connectopen.doc.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.docDataStore: DataStore<Preferences> by preferencesDataStore(name = "doc_connect_v2_prefs")

data class StoredAppState(
    val docs: List<RecentDocEntry> = emptyList(),
    val authorizedFolders: List<AuthorizedFolder> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val readerCanvasTheme: ReaderCanvasTheme = ReaderCanvasTheme.FOLLOW_APP,
    val readerFontPreset: ReaderFontPreset = ReaderFontPreset.DOCUMENT_DEFAULT,
    val fontSizeSp: Float = 16f,
    val pdfNightInvert: Boolean = true,
    val freezeHeaderRow: Boolean = true,
    val fitWidthLocked: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val gestureHintsHidden: Boolean = false,
    val librarySortOption: LibrarySortOption = LibrarySortOption.DATE,
    val librarySortAscending: Boolean = false,
    val hiddenDocIds: Set<String> = emptySet(),
    val hiddenFolderKeys: Set<String> = emptySet(),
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
    val bookmarks: List<DocBookmark> = emptyList()
)

class AppPreferencesStore(private val context: Context) {

    private val store = context.docDataStore

    val stateFlow: Flow<StoredAppState> = store.data.map { prefs ->
        StoredAppState(
            docs = decodeDocs(prefs[KEY_RECENT_DOCS]),
            authorizedFolders = decodeFolders(prefs[KEY_FOLDERS]),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[KEY_THEME_MODE] ?: ThemeMode.SYSTEM.name)
            }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColorEnabled = prefs[KEY_DYNAMIC_COLOR] ?: false,
            readerCanvasTheme = runCatching {
                ReaderCanvasTheme.valueOf(prefs[KEY_CANVAS_THEME] ?: ReaderCanvasTheme.FOLLOW_APP.name)
            }.getOrDefault(ReaderCanvasTheme.FOLLOW_APP),
            readerFontPreset = runCatching {
                ReaderFontPreset.valueOf(prefs[KEY_FONT_PRESET] ?: ReaderFontPreset.DOCUMENT_DEFAULT.name)
            }.getOrDefault(ReaderFontPreset.DOCUMENT_DEFAULT),
            fontSizeSp = (prefs[KEY_FONT_SIZE] ?: 16f).coerceIn(13f, 24f),
            pdfNightInvert = prefs[KEY_PDF_INVERT] ?: true,
            freezeHeaderRow = prefs[KEY_FREEZE_HEADER] ?: true,
            fitWidthLocked = prefs[KEY_FIT_WIDTH] ?: true,
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false,
            gestureHintsHidden = prefs[KEY_GESTURE_HINTS_HIDDEN] ?: false,
            librarySortOption = runCatching {
                LibrarySortOption.valueOf(prefs[KEY_LIBRARY_SORT_OPTION] ?: LibrarySortOption.DATE.name)
            }.getOrDefault(LibrarySortOption.DATE),
            librarySortAscending = prefs[KEY_LIBRARY_SORT_ASC] ?: false,
            hiddenDocIds = prefs[KEY_HIDDEN_DOC_IDS] ?: emptySet(),
            hiddenFolderKeys = prefs[KEY_HIDDEN_FOLDER_KEYS] ?: emptySet(),
            readingPointerStyle = runCatching {
                ReadingPointerStyle.valueOf(prefs[KEY_READING_POINTER_STYLE] ?: ReadingPointerStyle.CARET.name)
            }.getOrDefault(ReadingPointerStyle.CARET),
            autoScrollSpeedLevel = (prefs[KEY_AUTO_SCROLL_SPEED] ?: 2).coerceIn(1, 5),
            keepScreenOnMode = runCatching {
                KeepScreenOnMode.valueOf(prefs[KEY_KEEP_SCREEN_ON_MODE] ?: KeepScreenOnMode.DURING_TTS_OR_SCROLL.name)
            }.getOrDefault(KeepScreenOnMode.DURING_TTS_OR_SCROLL),
            enableMultiBookmarks = prefs[KEY_ENABLE_MULTI_BOOKMARKS] ?: true,
            enableSmartTextSelection = prefs[KEY_ENABLE_SMART_SELECTION] ?: true,
            enableDocumentXRay = prefs[KEY_ENABLE_XRAY] ?: true,
            ttsKaraokeHighlight = prefs[KEY_TTS_KARAOKE] ?: true,
            ttsStrictScanCheck = prefs[KEY_TTS_STRICT_SCAN] ?: true,
            ttsAutoDetectLanguage = prefs[KEY_TTS_AUTO_LANG] ?: true,
            ttsVoiceNameVi = prefs[KEY_TTS_VOICE_VI] ?: "",
            ttsVoiceNameEn = prefs[KEY_TTS_VOICE_EN] ?: "",
            ttsVoiceNameDefault = prefs[KEY_TTS_VOICE_DEFAULT] ?: "",
            ttsSpeechRate = (prefs[KEY_TTS_SPEECH_RATE] ?: 1.0f).coerceIn(0.75f, 1.75f),
            ttsSleepTimerMinutes = (prefs[KEY_TTS_SLEEP_TIMER_MIN] ?: 0).coerceAtLeast(0),
            bookmarks = decodeBookmarks(prefs[KEY_BOOKMARKS_JSON])
        )
    }

    suspend fun snapshot(): StoredAppState = stateFlow.first()

    suspend fun saveDocs(docs: List<RecentDocEntry>) {
        val clean = TextNormalizeUtils.deduplicateEntries(docs).take(MAX_DOCS)
        store.edit { it[KEY_RECENT_DOCS] = encodeDocs(clean) }
    }

    suspend fun saveAuthorizedFolders(folders: List<AuthorizedFolder>) {
        val unique = folders.distinctBy { it.treeUriString }
        store.edit { it[KEY_FOLDERS] = encodeFolders(unique) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        store.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setReaderCanvasTheme(theme: ReaderCanvasTheme) {
        store.edit { it[KEY_CANVAS_THEME] = theme.name }
    }

    suspend fun setReaderFontPreset(preset: ReaderFontPreset) {
        store.edit { it[KEY_FONT_PRESET] = preset.name }
    }

    suspend fun setFontSizeSp(size: Float) {
        store.edit { it[KEY_FONT_SIZE] = size.coerceIn(13f, 24f) }
    }

    suspend fun setPdfNightInvert(enabled: Boolean) {
        store.edit { it[KEY_PDF_INVERT] = enabled }
    }

    suspend fun setFreezeHeaderRow(enabled: Boolean) {
        store.edit { it[KEY_FREEZE_HEADER] = enabled }
    }

    suspend fun setFitWidthLocked(enabled: Boolean) {
        store.edit { it[KEY_FIT_WIDTH] = enabled }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        store.edit { it[KEY_ONBOARDING_DONE] = done }
    }

    suspend fun setGestureHintsHidden(hidden: Boolean) {
        store.edit { it[KEY_GESTURE_HINTS_HIDDEN] = hidden }
    }

    suspend fun setLibrarySort(option: LibrarySortOption, ascending: Boolean) {
        store.edit {
            it[KEY_LIBRARY_SORT_OPTION] = option.name
            it[KEY_LIBRARY_SORT_ASC] = ascending
        }
    }

    suspend fun saveHiddenDocIds(ids: Set<String>) {
        store.edit { it[KEY_HIDDEN_DOC_IDS] = ids }
    }

    suspend fun saveHiddenFolderKeys(keys: Set<String>) {
        store.edit { it[KEY_HIDDEN_FOLDER_KEYS] = keys }
    }

    suspend fun setReadingPointerStyle(style: ReadingPointerStyle) {
        store.edit { it[KEY_READING_POINTER_STYLE] = style.name }
    }

    suspend fun setAutoScrollSpeedLevel(level: Int) {
        store.edit { it[KEY_AUTO_SCROLL_SPEED] = level.coerceIn(1, 5) }
    }

    suspend fun setKeepScreenOnMode(mode: KeepScreenOnMode) {
        store.edit { it[KEY_KEEP_SCREEN_ON_MODE] = mode.name }
    }

    suspend fun setEnableMultiBookmarks(enabled: Boolean) {
        store.edit { it[KEY_ENABLE_MULTI_BOOKMARKS] = enabled }
    }

    suspend fun setEnableSmartTextSelection(enabled: Boolean) {
        store.edit { it[KEY_ENABLE_SMART_SELECTION] = enabled }
    }

    suspend fun setEnableDocumentXRay(enabled: Boolean) {
        store.edit { it[KEY_ENABLE_XRAY] = enabled }
    }

    suspend fun setTtsKaraokeHighlight(enabled: Boolean) {
        store.edit { it[KEY_TTS_KARAOKE] = enabled }
    }

    suspend fun setTtsStrictScanCheck(enabled: Boolean) {
        store.edit { it[KEY_TTS_STRICT_SCAN] = enabled }
    }

    suspend fun setTtsAutoDetectLanguage(enabled: Boolean) {
        store.edit { it[KEY_TTS_AUTO_LANG] = enabled }
    }

    suspend fun setTtsVoiceNameVi(name: String) {
        store.edit { it[KEY_TTS_VOICE_VI] = name }
    }

    suspend fun setTtsVoiceNameEn(name: String) {
        store.edit { it[KEY_TTS_VOICE_EN] = name }
    }

    suspend fun setTtsVoiceNameDefault(name: String) {
        store.edit { it[KEY_TTS_VOICE_DEFAULT] = name }
    }

    suspend fun setTtsSpeechRate(rate: Float) {
        store.edit { it[KEY_TTS_SPEECH_RATE] = rate.coerceIn(0.75f, 1.75f) }
    }

    suspend fun setTtsSleepTimerMinutes(minutes: Int) {
        store.edit { it[KEY_TTS_SLEEP_TIMER_MIN] = minutes.coerceAtLeast(0) }
    }

    suspend fun saveBookmarks(items: List<DocBookmark>) {
        val clean = items.take(MAX_BOOKMARKS)
        store.edit { it[KEY_BOOKMARKS_JSON] = encodeBookmarks(clean) }
    }

    private fun encodeDocs(items: List<RecentDocEntry>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("uriString", item.uriString)
                    put("cachedFileName", item.cachedFileName)
                    put("displayName", item.displayName)
                    put("sourceLabel", item.sourceLabel)
                    put("format", item.format.name)
                    put("sizeBytes", item.sizeBytes)
                    put("lastOpenedMillis", item.lastOpenedMillis)
                    put("lastPageOrSlide", item.lastPageOrSlide)
                    put("totalPagesOrSlides", item.totalPagesOrSlides)
                    put("isPinned", item.isPinned)
                    put("isPasswordProtected", item.isPasswordProtected)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeDocs(raw: String?): List<RecentDocEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<RecentDocEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val fmt = runCatching {
                    DocFormat.valueOf(obj.optString("format", DocFormat.UNKNOWN.name))
                }.getOrDefault(DocFormat.UNKNOWN)
                list.add(
                    RecentDocEntry(
                        id = obj.getString("id"),
                        uriString = obj.optString("uriString", ""),
                        cachedFileName = obj.optString("cachedFileName", ""),
                        displayName = obj.getString("displayName"),
                        sourceLabel = obj.optString("sourceLabel", ""),
                        format = fmt,
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        lastOpenedMillis = obj.optLong("lastOpenedMillis", 0L),
                        lastPageOrSlide = obj.optInt("lastPageOrSlide", 0),
                        totalPagesOrSlides = obj.optInt("totalPagesOrSlides", 0),
                        isPinned = obj.optBoolean("isPinned", false),
                        isPasswordProtected = obj.optBoolean("isPasswordProtected", false)
                    )
                )
            }
            TextNormalizeUtils.deduplicateEntries(list)
        }.getOrDefault(emptyList())
    }

    private fun encodeFolders(items: List<AuthorizedFolder>): String {
        val arr = JSONArray()
        items.forEach { f ->
            arr.put(
                JSONObject().apply {
                    put("treeUriString", f.treeUriString)
                    put("displayName", f.displayName)
                    put("addedAtMillis", f.addedAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeFolders(raw: String?): List<AuthorizedFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<AuthorizedFolder>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    AuthorizedFolder(
                        treeUriString = obj.getString("treeUriString"),
                        displayName = obj.optString("displayName", "Folder"),
                        addedAtMillis = obj.optLong("addedAtMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun encodeBookmarks(items: List<DocBookmark>): String {
        val arr = JSONArray()
        items.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("docId", b.docId)
                    put("label", b.label)
                    put("targetIndex", b.targetIndex)
                    put("scrollFraction", b.scrollFraction.toDouble())
                    put("createdAtMillis", b.createdAtMillis)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeBookmarks(raw: String?): List<DocBookmark> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = ArrayList<DocBookmark>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    DocBookmark(
                        id = obj.getString("id"),
                        docId = obj.getString("docId"),
                        label = obj.optString("label", ""),
                        targetIndex = obj.optInt("targetIndex", 0),
                        scrollFraction = obj.optDouble("scrollFraction", 0.0).toFloat(),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_DOCS = 200
        private const val MAX_BOOKMARKS = 500
        private val KEY_RECENT_DOCS = stringPreferencesKey("recent_docs_json")
        private val KEY_FOLDERS = stringPreferencesKey("authorized_folders_json")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_CANVAS_THEME = stringPreferencesKey("canvas_theme")
        private val KEY_FONT_PRESET = stringPreferencesKey("reader_font_preset")
        private val KEY_FONT_SIZE = floatPreferencesKey("font_size_sp")
        private val KEY_PDF_INVERT = booleanPreferencesKey("pdf_night_invert")
        private val KEY_FREEZE_HEADER = booleanPreferencesKey("freeze_header_row")
        private val KEY_FIT_WIDTH = booleanPreferencesKey("fit_width_locked")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val KEY_GESTURE_HINTS_HIDDEN = booleanPreferencesKey("gesture_hints_hidden")
        private val KEY_LIBRARY_SORT_OPTION = stringPreferencesKey("library_sort_option")
        private val KEY_LIBRARY_SORT_ASC = booleanPreferencesKey("library_sort_ascending")
        private val KEY_HIDDEN_DOC_IDS = stringSetPreferencesKey("hidden_doc_ids")
        private val KEY_HIDDEN_FOLDER_KEYS = stringSetPreferencesKey("hidden_folder_keys")
        private val KEY_READING_POINTER_STYLE = stringPreferencesKey("reading_pointer_style")
        private val KEY_AUTO_SCROLL_SPEED = intPreferencesKey("auto_scroll_speed_level")
        private val KEY_KEEP_SCREEN_ON_MODE = stringPreferencesKey("keep_screen_on_mode")
        private val KEY_ENABLE_MULTI_BOOKMARKS = booleanPreferencesKey("enable_multi_bookmarks")
        private val KEY_ENABLE_SMART_SELECTION = booleanPreferencesKey("enable_smart_selection")
        private val KEY_ENABLE_XRAY = booleanPreferencesKey("enable_document_xray")
        private val KEY_TTS_KARAOKE = booleanPreferencesKey("tts_karaoke_highlight")
        private val KEY_TTS_STRICT_SCAN = booleanPreferencesKey("tts_strict_scan_check")
        private val KEY_TTS_AUTO_LANG = booleanPreferencesKey("tts_auto_detect_lang")
        private val KEY_TTS_VOICE_VI = stringPreferencesKey("tts_voice_vi")
        private val KEY_TTS_VOICE_EN = stringPreferencesKey("tts_voice_en")
        private val KEY_TTS_VOICE_DEFAULT = stringPreferencesKey("tts_voice_default")
        private val KEY_TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        private val KEY_TTS_SLEEP_TIMER_MIN = intPreferencesKey("tts_sleep_timer_min")
        private val KEY_BOOKMARKS_JSON = stringPreferencesKey("doc_bookmarks_json")
    }
}
