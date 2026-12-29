package vn.connectopen.doc.ui.screens

import android.graphics.Bitmap
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DocBookmark
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.KeepScreenOnMode
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.ReaderOutlineEntry
import vn.connectopen.doc.data.ReaderOutlineHelper
import vn.connectopen.doc.data.ReaderOutlineKind
import vn.connectopen.doc.data.ReaderTtsController
import vn.connectopen.doc.data.ReadingPointerStyle
import vn.connectopen.doc.data.SystemVoiceOption
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.ConciseBanner
import vn.connectopen.doc.ui.components.DocumentXRaySheet
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.components.ReadingPointerOverlay
import vn.connectopen.doc.ui.components.SystemVoicePickerSheet
import vn.connectopen.doc.ui.components.TtsFloatingKaraokeDock
import vn.connectopen.doc.ui.screens.readers.EpubReaderPane
import vn.connectopen.doc.ui.screens.readers.PdfReaderPane
import vn.connectopen.doc.ui.screens.readers.PlainTextReaderPane
import vn.connectopen.doc.ui.screens.readers.PresentationReaderPane
import vn.connectopen.doc.ui.screens.readers.SpreadsheetReaderPane
import vn.connectopen.doc.ui.screens.readers.StructuredDocReaderPane
import vn.connectopen.doc.ui.screens.readers.WebHtmlReaderPane
import vn.connectopen.doc.ui.screens.readers.WordReaderPane
import vn.connectopen.doc.ui.screens.readers.ZipArchiveReaderPane
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.resolveReaderSurfaceColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: DocUiState,
    ttsController: ReaderTtsController,
    isTabletExpanded: Boolean,
    isTabletopPosture: Boolean,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleReadAloud: (currentPageOrSlide: Int) -> Unit,
    onSpeakFromCaret: (extractedText: String, currentPageOrSlide: Int) -> Unit,
    onSpeakSelectedSnippet: (String) -> Unit,
    onShareSelectedSnippet: (String) -> Unit,
    onSearchPdf: (String) -> Unit,
    onJumpPdfPage: (Int) -> Unit,
    onPdfJumpHandled: () -> Unit,
    onShareOriginal: () -> Unit,
    onExportToTxt: () -> Unit,
    onExportSheetCsv: (Int) -> Unit,
    onExportPdfPagePng: (Int) -> Unit,
    onPrintDocument: () -> Unit,
    onCanvasThemeChange: (ReaderCanvasTheme) -> Unit,
    onFontPresetChange: (ReaderFontPreset) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onPdfNightInvertChange: (Boolean) -> Unit,
    onFreezeHeaderChange: (Boolean) -> Unit,
    onFitWidthChange: (Boolean) -> Unit,
    onReadingPointerStyleChange: (ReadingPointerStyle) -> Unit,
    onAutoScrollSpeedChange: (Int) -> Unit,
    onSelectSystemVoice: (SystemVoiceOption) -> Unit,
    onTtsAutoDetectLanguageChange: (Boolean) -> Unit,
    onTtsSpeedChange: (Float) -> Unit,
    onTtsSleepTimerChange: (Int) -> Unit,
    onAddBookmark: (label: String, targetIndex: Int) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onOpenXRay: () -> Unit,
    onDismissXRay: () -> Unit,
    onDismissTtsUnsupported: () -> Unit,
    onRenderPdfPage: suspend (String, Int, Int) -> Bitmap?,
    onProgressChange: (Int, Int) -> Unit,
    onOpenZipEntry: (String, String, String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val hostView = LocalView.current

    val doc = state.activeDocument
    val entry = state.activeEntry
    val surface = resolveReaderSurfaceColors(state.readerCanvasTheme, palette)
    val ttsState by ttsController.ttsState.collectAsState()

    var showChrome by rememberSaveable(entry?.id) { mutableStateOf(true) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var inDocQuery by rememberSaveable { mutableStateOf("") }
    var showReaderMenuSheet by rememberSaveable { mutableStateOf(false) }
    var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }
    var showOutlineDrawer by rememberSaveable(entry?.id) { mutableStateOf(false) }
    var isOutlinePinned by rememberSaveable { mutableStateOf(false) }
    var showVoicePickerSheet by rememberSaveable { mutableStateOf(false) }
    var autoScrollEnabled by rememberSaveable(entry?.id) { mutableStateOf(false) }

    var activeSheetIndex by rememberSaveable(entry?.id) { mutableIntStateOf(0) }
    var currentPdfPage by rememberSaveable(entry?.id) { mutableIntStateOf(entry?.lastPageOrSlide ?: 0) }
    var currentSlideIndex by rememberSaveable(entry?.id) { mutableIntStateOf(entry?.lastPageOrSlide ?: 0) }
    var jumpToSlideRequest by remember(entry?.id) { mutableStateOf<Int?>(null) }
    var currentEpubChapterIndex by rememberSaveable(entry?.id) { mutableIntStateOf(entry?.lastPageOrSlide ?: 0) }
    var jumpToEpubChapterRequest by remember(entry?.id) { mutableStateOf<Int?>(null) }
    var activeWordHeadingIndex by rememberSaveable(entry?.id) { mutableIntStateOf(-1) }
    var webSearchCurrent by remember(entry?.id) { mutableIntStateOf(0) }
    var webSearchTotal by remember(entry?.id) { mutableIntStateOf(0) }
    val webController = remember(entry?.id) { OfflineWebViewController() }

    // 1C Reading Pointer coordinates (caret placed -20dp above finger)
    var viewportW by remember { mutableFloatStateOf(360f) }
    var viewportH by remember { mutableFloatStateOf(640f) }
    var caretNormX by remember(entry?.id) { mutableFloatStateOf(0.5f) }
    var caretNormY by remember(entry?.id) { mutableFloatStateOf(0.38f) }
    var caretHasAnchor by remember(entry?.id) { mutableStateOf(false) }
    var isPointerFingerDown by remember(entry?.id) { mutableStateOf(false) }
    var rulerNormY by remember(entry?.id) { mutableFloatStateOf(0.42f) }
    var plainSpeakSeq by remember { mutableIntStateOf(0) }
    var plainSpeakRequest by remember(entry?.id) { mutableStateOf<Pair<Int, Float>?>(null) }

    // Smart Text Selection Bar state
    var webSelectedText by remember(entry?.id) { mutableStateOf("") }
    var plainSelectReadAction by remember(entry?.id) { mutableStateOf<(() -> Unit)?>(null) }
    var plainSelectShareAction by remember(entry?.id) { mutableStateOf<(() -> Unit)?>(null) }

    // Auto-stop auto-scroll when doc closes or TTS starts
    LaunchedEffect(ttsState.isSpeaking) {
        if (ttsState.isSpeaking && autoScrollEnabled) autoScrollEnabled = false
    }

    // Keep Screen On policy
    val shouldKeepScreenOn = doc != null && when (state.keepScreenOnMode) {
        KeepScreenOnMode.ALWAYS_WHEN_READING -> true
        KeepScreenOnMode.DURING_TTS_OR_SCROLL -> ttsState.isDockVisible || autoScrollEnabled
        KeepScreenOnMode.OFF -> false
    }
    DisposableEffect(hostView, shouldKeepScreenOn) {
        hostView.keepScreenOn = shouldKeepScreenOn
        onDispose { hostView.keepScreenOn = false }
    }

    // Active page/slide index synced for bookmarks, outline, and TTS page turn
    val currentPositionIndex = when (doc) {
        is ParsedDocument.PdfHandle -> currentPdfPage
        is ParsedDocument.PresentationDocument -> currentSlideIndex
        is ParsedDocument.EpubDocument -> currentEpubChapterIndex
        is ParsedDocument.SpreadsheetDocument -> activeSheetIndex
        else -> 0
    }

    val currentPositionLabel = when (doc) {
        is ParsedDocument.PdfHandle -> stringResource(R.string.bookmark_default_page, currentPdfPage + 1)
        is ParsedDocument.PresentationDocument -> stringResource(R.string.bookmark_default_slide, currentSlideIndex + 1)
        is ParsedDocument.EpubDocument -> {
            val chTitle = doc.chapters.getOrNull(currentEpubChapterIndex)?.title?.trim().orEmpty()
            if (chTitle.isNotEmpty()) "${currentEpubChapterIndex + 1}. $chTitle"
            else stringResource(R.string.bookmark_default_chapter, currentEpubChapterIndex + 1)
        }
        is ParsedDocument.SpreadsheetDocument -> doc.sheets.getOrNull(activeSheetIndex)?.name ?: "Sheet ${activeSheetIndex + 1}"
        else -> stringResource(R.string.bookmark_default_note, SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()))
    }

    val docBookmarks = remember(state.bookmarks, entry?.id) {
        val docId = entry?.id ?: return@remember emptyList()
        state.bookmarks.filter { it.docId == docId }
    }
    val isCurrentPositionBookmarked = remember(docBookmarks, doc, currentPositionIndex) {
        docBookmarks.any { it.targetIndex == currentPositionIndex && doc !is ParsedDocument.WordDocument && doc !is ParsedDocument.PlainTextDocument }
    }

    val hasOutline = remember(doc) { ReaderOutlineHelper.hasNavigableOutline(doc) }
    val canShowOutlineButton = hasOutline || (state.enableMultiBookmarks && entry != null)
    val outlineEntries = remember(
        doc,
        currentPdfPage,
        currentSlideIndex,
        activeSheetIndex,
        activeWordHeadingIndex,
        currentEpubChapterIndex
    ) {
        ReaderOutlineHelper.buildOutlineEntries(
            doc = doc,
            currentPdfPage = currentPdfPage,
            currentSlideIndex = currentSlideIndex,
            activeSheetIndex = activeSheetIndex,
            activeWordHeadingIndex = activeWordHeadingIndex,
            currentEpubChapterIndex = currentEpubChapterIndex,
            pageLabelFormatter = { num -> context.getString(R.string.page_label, num) },
            slideFallbackFormatter = { num -> "Slide $num" },
            chapterFallbackFormatter = { num -> context.getString(R.string.epub_chapter_fallback, num) }
        )
    }

    val toggleChrome = {
        if (!showSearchBar) showChrome = !showChrome
    }
    val onScrollDirection: (Boolean) -> Unit = { scrollingDown ->
        if (!showSearchBar && !autoScrollEnabled) {
            if (scrollingDown && showChrome) showChrome = false
            else if (!scrollingDown && !showChrome) showChrome = true
        }
    }

    val onPointerTouch: (Float, Float, Int, Int) -> Unit = { xPx, yPx, actionMasked, pointerCount ->
        if (state.readingPointerStyle == ReadingPointerStyle.CARET && pointerCount < 2) {
            val liftPx = with(density) { 20.dp.toPx() }
            when (actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    caretNormX = (xPx / viewportW.coerceAtLeast(1f)).coerceIn(0.03f, 0.97f)
                    caretNormY = ((yPx - liftPx) / viewportH.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                    caretHasAnchor = true
                    isPointerFingerDown = true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    isPointerFingerDown = false
                }
            }
        }
    }

    // Format-aware commercial header gradient
    val headerColors = when (doc?.format ?: entry?.format) {
        DocFormat.PDF -> listOf(Color(0xFFE11D48), Color(0xFFBE123C))
        DocFormat.XLSX, DocFormat.XLS, DocFormat.ODS, DocFormat.CSV -> listOf(Color(0xFF059669), Color(0xFF047857))
        DocFormat.PPTX -> listOf(Color(0xFFEA580C), Color(0xFFC2410C))
        DocFormat.TEXT, DocFormat.MARKDOWN -> listOf(Color(0xFF7C3AED), Color(0xFF5B21B6))
        DocFormat.XML -> listOf(Color(0xFF0891B2), Color(0xFF0E7490))
        DocFormat.JSON -> listOf(Color(0xFFD97706), Color(0xFFB45309))
        DocFormat.HTML -> listOf(Color(0xFFEA580C), Color(0xFFC2410C))
        DocFormat.EPUB -> listOf(Color(0xFF0D9488), Color(0xFF0F766E))
        DocFormat.EMAIL -> listOf(Color(0xFF4F46E5), Color(0xFF4338CA))
        DocFormat.SVG -> listOf(Color(0xFFF43F5E), Color(0xFFBE123C))
        DocFormat.XPS -> listOf(Color(0xFF475569), Color(0xFF334155))
        DocFormat.SQLITE -> listOf(Color(0xFF0D9488), Color(0xFF115E59))
        DocFormat.ARCHIVE -> listOf(Color(0xFFD97706), Color(0xFFB45309))
        DocFormat.CODE -> listOf(Color(0xFF334155), Color(0xFF1E293B))
        else -> listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
    }
    val outlineAccent = headerColors.first()

    val hasStatusBarInset = showBackButton
    val showPinnedRail = isTabletExpanded && isOutlinePinned && (outlineEntries.isNotEmpty() || docBookmarks.isNotEmpty()) && !state.isLoadingDocument

    val onSelectOutlineItem: (Int, ReaderOutlineEntry) -> Unit = { idx, item ->
        when (item.kind) {
            ReaderOutlineKind.HEADING -> {
                activeWordHeadingIndex = idx
                val headingTitle = item.scrollHeadingQuery ?: item.label
                webController.evaluateJs("window.scrollToHeading && window.scrollToHeading(${JSONObject.quote(headingTitle)});")
            }
            ReaderOutlineKind.PAGE -> onJumpPdfPage(item.targetIndex)
            ReaderOutlineKind.SLIDE -> {
                currentSlideIndex = item.targetIndex
                jumpToSlideRequest = item.targetIndex
            }
            ReaderOutlineKind.SHEET -> activeSheetIndex = item.targetIndex
            ReaderOutlineKind.CHAPTER -> {
                currentEpubChapterIndex = item.targetIndex
                jumpToEpubChapterRequest = item.targetIndex
            }
        }
        if (!(isTabletExpanded && isOutlinePinned)) {
            showOutlineDrawer = false
        }
    }

    val onSelectBookmarkItem: (DocBookmark) -> Unit = { bm ->
        when (doc) {
            is ParsedDocument.PdfHandle -> onJumpPdfPage(bm.targetIndex)
            is ParsedDocument.PresentationDocument -> {
                currentSlideIndex = bm.targetIndex
                jumpToSlideRequest = bm.targetIndex
            }
            is ParsedDocument.EpubDocument -> {
                currentEpubChapterIndex = bm.targetIndex
                jumpToEpubChapterRequest = bm.targetIndex
            }
            is ParsedDocument.SpreadsheetDocument -> activeSheetIndex = bm.targetIndex
            else -> Unit
        }
        if (!(isTabletExpanded && isOutlinePinned)) {
            showOutlineDrawer = false
        }
    }

    val triggerSpeakFromPointer = {
        val targetNormY = if (state.readingPointerStyle == ReadingPointerStyle.RULER) rulerNormY else caretNormY
        when (doc) {
            is ParsedDocument.PdfHandle,
            is ParsedDocument.PresentationDocument -> onToggleReadAloud(currentPositionIndex)
            is ParsedDocument.PlainTextDocument,
            is ParsedDocument.LegacyOfficeDocument -> {
                plainSpeakSeq += 1
                plainSpeakRequest = plainSpeakSeq to targetNormY
            }
            is ParsedDocument.WordDocument,
            is ParsedDocument.StructuredTextDocument,
            is ParsedDocument.WebHtmlDocument,
            is ParsedDocument.EpubDocument -> {
                webController.evaluateJs(
                    "window.extractTextFromViewportPoint && window.extractTextFromViewportPoint($caretNormX, $targetNormY);"
                )
            }
            else -> onToggleReadAloud(currentPositionIndex)
        }
    }

    BackHandler(enabled = showOutlineDrawer) {
        showOutlineDrawer = false
    }

    Box(modifier = modifier.fillMaxSize().background(surface.background)) {
        Row(modifier = Modifier.fillMaxSize()) {
            if (showPinnedRail) {
                Surface(
                    modifier = Modifier
                        .width(264.dp)
                        .fillMaxHeight()
                        .then(if (hasStatusBarInset) Modifier.background(palette.surfaceLowest).statusBarsPadding() else Modifier),
                    color = palette.surfaceLowest,
                    border = BorderStroke(1.dp, palette.surfaceStroke)
                ) {
                    ReaderOutlinePanel(
                        entries = outlineEntries,
                        bookmarks = docBookmarks,
                        enableBookmarks = state.enableMultiBookmarks,
                        currentPositionLabel = currentPositionLabel,
                        currentTargetIndex = currentPositionIndex,
                        accentColor = outlineAccent,
                        showPinToggle = true,
                        isPinned = true,
                        onTogglePin = { isOutlinePinned = false },
                        onClose = { isOutlinePinned = false },
                        onSelectEntry = onSelectOutlineItem,
                        onAddBookmark = { label, idx -> onAddBookmark(label, idx) },
                        onRemoveBookmark = onRemoveBookmark,
                        onSelectBookmark = onSelectBookmarkItem
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { sz ->
                        viewportW = sz.width.toFloat().coerceAtLeast(100f)
                        viewportH = sz.height.toFloat().coerceAtLeast(100f)
                    }
            ) {
                val activeTtsPageOrSlide = if (ttsState.isDockVisible) ttsState.activeSegment?.pageOrSlideIndex else null

                when {
                    state.isLoadingDocument -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = palette.brandCobalt)
                        }
                    }
                    doc == null -> {
                        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.tablet_select_prompt_title),
                                color = surface.textSecondary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    doc is ParsedDocument.PdfHandle -> {
                        PdfReaderPane(
                            doc = doc,
                            initialPage = entry?.lastPageOrSlide ?: 0,
                            jumpToPageRequest = state.pdfJumpRequestPage,
                            onJumpHandled = onPdfJumpHandled,
                            surface = surface,
                            invertInDark = state.pdfNightInvert,
                            fitWidthLocked = state.fitWidthLocked,
                            hasStatusBarInset = hasStatusBarInset,
                            chromeVisible = showChrome,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            ttsActivePage = activeTtsPageOrSlide?.takeIf { it >= 0 },
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onPointerTouch = onPointerTouch,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            onRequestJumpDialog = { showJumpPageDialog = true },
                            onRenderPage = onRenderPdfPage,
                            onCurrentPageChanged = { page ->
                                currentPdfPage = page
                                onProgressChange(page, doc.pageCount)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.WordDocument -> {
                        WordReaderPane(
                            doc = doc,
                            surface = surface,
                            canvasTheme = state.readerCanvasTheme,
                            fontPreset = state.readerFontPreset,
                            fontSizeSp = state.fontSizeSp,
                            searchQuery = inDocQuery,
                            webController = webController,
                            ttsState = ttsState,
                            ttsKaraokeHighlight = state.ttsKaraokeHighlight,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onTextSelected = { webSelectedText = it },
                            onCaretSpeakText = { txt -> onSpeakFromCaret(txt, currentPositionIndex) },
                            onPointerTouch = onPointerTouch,
                            onSearchMatches = { cur, tot ->
                                webSearchCurrent = cur
                                webSearchTotal = tot
                            },
                            hasStatusBarInset = hasStatusBarInset,
                            chromeVisible = showChrome && !showSearchBar,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.SpreadsheetDocument -> {
                        SpreadsheetReaderPane(
                            doc = doc,
                            activeSheetIndex = activeSheetIndex,
                            onSelectSheet = { activeSheetIndex = it },
                            surface = surface,
                            fontPreset = state.readerFontPreset,
                            freezeHeaderRow = state.freezeHeaderRow,
                            searchQuery = inDocQuery,
                            webController = webController,
                            onSearchMatches = { cur, tot ->
                                webSearchCurrent = cur
                                webSearchTotal = tot
                            },
                            hasStatusBarInset = hasStatusBarInset,
                            chromeVisible = showChrome && !showSearchBar,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.PresentationDocument -> {
                        PresentationReaderPane(
                            doc = doc,
                            initialSlideIndex = entry?.lastPageOrSlide ?: 0,
                            jumpToSlideRequest = jumpToSlideRequest,
                            ttsActiveSlide = activeTtsPageOrSlide?.takeIf { it >= 0 },
                            onSlideJumpHandled = { jumpToSlideRequest = null },
                            surface = surface,
                            isTabletopPosture = isTabletopPosture,
                            chromeVisible = showChrome,
                            onPointerTouch = onPointerTouch,
                            onToggleChrome = toggleChrome,
                            onToggleReadAloud = { onToggleReadAloud(currentSlideIndex) },
                            onSlideChanged = { idx ->
                                currentSlideIndex = idx
                                onProgressChange(idx, doc.slides.size)
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.PlainTextDocument -> {
                        PlainTextReaderPane(
                            lines = doc.lines,
                            isMarkdown = doc.isMarkdown,
                            legacyExtension = null,
                            surface = surface,
                            fontSizeSp = state.fontSizeSp,
                            searchQuery = inDocQuery,
                            ttsState = ttsState,
                            ttsKaraokeHighlight = state.ttsKaraokeHighlight,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            speakFromNormYRequest = plainSpeakRequest,
                            onCaretSpeakText = { txt -> onSpeakFromCaret(txt, currentPositionIndex) },
                            onShareSelectedText = onShareSelectedSnippet,
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onNativeSelectionReady = { rAct, sAct ->
                                plainSelectReadAction = rAct
                                plainSelectShareAction = sAct
                            },
                            onPointerTouch = onPointerTouch,
                            hasStatusBarInset = hasStatusBarInset,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            onFontSizeChange = onFontSizeChange,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.LegacyOfficeDocument -> {
                        PlainTextReaderPane(
                            lines = doc.extractedLines,
                            isMarkdown = false,
                            legacyExtension = doc.originalExtension,
                            surface = surface,
                            fontSizeSp = state.fontSizeSp,
                            searchQuery = inDocQuery,
                            ttsState = ttsState,
                            ttsKaraokeHighlight = state.ttsKaraokeHighlight,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            speakFromNormYRequest = plainSpeakRequest,
                            onCaretSpeakText = { txt -> onSpeakFromCaret(txt, currentPositionIndex) },
                            onShareSelectedText = onShareSelectedSnippet,
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onNativeSelectionReady = { rAct, sAct ->
                                plainSelectReadAction = rAct
                                plainSelectShareAction = sAct
                            },
                            onPointerTouch = onPointerTouch,
                            hasStatusBarInset = hasStatusBarInset,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            onFontSizeChange = onFontSizeChange,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.StructuredTextDocument -> {
                        StructuredDocReaderPane(
                            doc = doc,
                            surface = surface,
                            canvasTheme = state.readerCanvasTheme,
                            fontSizeSp = state.fontSizeSp,
                            searchQuery = inDocQuery,
                            webController = webController,
                            ttsState = ttsState,
                            ttsKaraokeHighlight = state.ttsKaraokeHighlight,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onTextSelected = { webSelectedText = it },
                            onCaretSpeakText = { txt -> onSpeakFromCaret(txt, currentPositionIndex) },
                            onPointerTouch = onPointerTouch,
                            onSearchMatches = { cur, tot ->
                                webSearchCurrent = cur
                                webSearchTotal = tot
                            },
                            hasStatusBarInset = hasStatusBarInset,
                            chromeVisible = showChrome,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.WebHtmlDocument -> {
                        WebHtmlReaderPane(
                            doc = doc,
                            surface = surface,
                            canvasTheme = state.readerCanvasTheme,
                            fontSizeSp = state.fontSizeSp,
                            searchQuery = inDocQuery,
                            webController = webController,
                            ttsState = ttsState,
                            ttsKaraokeHighlight = state.ttsKaraokeHighlight,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onTextSelected = { webSelectedText = it },
                            onCaretSpeakText = { txt -> onSpeakFromCaret(txt, currentPositionIndex) },
                            onPointerTouch = onPointerTouch,
                            onSearchMatches = { cur, tot ->
                                webSearchCurrent = cur
                                webSearchTotal = tot
                            },
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.EpubDocument -> {
                        EpubReaderPane(
                            doc = doc,
                            initialChapterIndex = entry?.lastPageOrSlide ?: 0,
                            jumpToChapterRequest = jumpToEpubChapterRequest,
                            onJumpHandled = { jumpToEpubChapterRequest = null },
                            onChapterChanged = { chIdx ->
                                currentEpubChapterIndex = chIdx
                                onProgressChange(chIdx, doc.chapters.size)
                            },
                            surface = surface,
                            canvasTheme = state.readerCanvasTheme,
                            fontSizeSp = state.fontSizeSp,
                            searchQuery = inDocQuery,
                            webController = webController,
                            ttsState = ttsState,
                            ttsKaraokeHighlight = state.ttsKaraokeHighlight,
                            autoScrollEnabled = autoScrollEnabled,
                            autoScrollSpeedLevel = state.autoScrollSpeedLevel,
                            onAutoScrollEnded = { autoScrollEnabled = false },
                            onTextSelected = { webSelectedText = it },
                            onCaretSpeakText = { txt -> onSpeakFromCaret(txt, chIdxOrCurrent(currentEpubChapterIndex)) },
                            onPointerTouch = onPointerTouch,
                            onSearchMatches = { cur, tot ->
                                webSearchCurrent = cur
                                webSearchTotal = tot
                            },
                            chromeVisible = showChrome,
                            onToggleChrome = toggleChrome,
                            onScrollDirection = onScrollDirection,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    doc is ParsedDocument.ZipArchiveDocument -> {
                        ZipArchiveReaderPane(
                            doc = doc,
                            surface = surface,
                            searchQuery = inDocQuery,
                            hasStatusBarInset = hasStatusBarInset,
                            onOpenZipEntry = onOpenZipEntry,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // 1C Reading Pointer Overlay (Caret 1A or Focus Ruler 1B)
                if (doc != null && doc !is ParsedDocument.ZipArchiveDocument) {
                    ReadingPointerOverlay(
                        style = state.readingPointerStyle,
                        caretNormX = caretNormX,
                        caretNormY = caretNormY,
                        caretHasAnchor = caretHasAnchor,
                        isFingerDown = isPointerFingerDown,
                        rulerNormY = rulerNormY,
                        onRulerNormYChange = { rulerNormY = it },
                        chromeVisible = showChrome && !ttsState.isDockVisible && !autoScrollEnabled && webSelectedText.isBlank(),
                        hasStatusBarInset = hasStatusBarInset,
                        canSpeakFromPointer = doc !is ParsedDocument.SpreadsheetDocument,
                        onStyleChange = onReadingPointerStyleChange,
                        onSpeakFromPointer = triggerSpeakFromPointer,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Smart Text Selection Action Pill (Speak snippet / Share excerpt / Copy)
                val hasSelectionPill = state.enableSmartTextSelection && (webSelectedText.isNotBlank() || plainSelectReadAction != null)
                androidx.compose.animation.AnimatedVisibility(
                    visible = hasSelectionPill,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            bottom = if (ttsState.isDockVisible) 160.dp else 18.dp,
                            start = 12.dp,
                            end = 12.dp
                        )
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF0F172A),
                        shadowElevation = 10.dp,
                        border = BorderStroke(1.dp, palette.brandSky.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (webSelectedText.isNotBlank()) {
                                            val sel = webSelectedText
                                            webSelectedText = ""
                                            webController.evaluateJs("window.getSelection && window.getSelection().removeAllRanges();")
                                            onSpeakSelectedSnippet(sel)
                                        } else {
                                            plainSelectReadAction?.invoke()
                                            plainSelectReadAction = null
                                            plainSelectShareAction = null
                                        }
                                    },
                                shape = RoundedCornerShape(999.dp),
                                color = palette.brandCobalt
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = stringResource(R.string.selection_speak_btn),
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (webSelectedText.isNotBlank()) {
                                            val sel = webSelectedText
                                            webSelectedText = ""
                                            webController.evaluateJs("window.getSelection && window.getSelection().removeAllRanges();")
                                            onShareSelectedSnippet(sel)
                                        } else {
                                            plainSelectShareAction?.invoke()
                                            plainSelectReadAction = null
                                            plainSelectShareAction = null
                                        }
                                    },
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.Share, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(14.dp))
                                    Text(
                                        text = stringResource(R.string.selection_share_btn),
                                        color = Color.White,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (webSelectedText.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(webSelectedText))
                                        webSelectedText = ""
                                        webController.evaluateJs("window.getSelection && window.getSelection().removeAllRanges();")
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copy_text), tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                            IconButton(
                                onClick = {
                                    webSelectedText = ""
                                    plainSelectReadAction = null
                                    plainSelectShareAction = null
                                    webController.evaluateJs("window.getSelection && window.getSelection().removeAllRanges();")
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.close), tint = Color(0xFFCBD5E1), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Auto-Scroll compact floating controller
                androidx.compose.animation.AnimatedVisibility(
                    visible = autoScrollEnabled && !ttsState.isDockVisible,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF0F172A),
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, palette.brandSky.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Outlined.SwipeVertical, null, tint = Color(0xFF7DD3FC), modifier = Modifier.size(16.dp))
                            Text(
                                text = stringResource(R.string.auto_scroll_running, state.autoScrollSpeedLevel),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val next = (state.autoScrollSpeedLevel - 1).coerceAtLeast(1)
                                        onAutoScrollSpeedChange(next)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text("–", color = Color.White, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                            }
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val next = (state.autoScrollSpeedLevel + 1).coerceAtMost(5)
                                        onAutoScrollSpeedChange(next)
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.14f)
                            ) {
                                Text("+", color = Color.White, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp))
                            }
                            IconButton(
                                onClick = { autoScrollEnabled = false },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Outlined.Close, stringResource(R.string.close), tint = Color(0xFFCBD5E1), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                // Floating Karaoke & Voice Control Dock
                val needsKaraokeBox = doc is ParsedDocument.PdfHandle ||
                    doc is ParsedDocument.PresentationDocument ||
                    doc is ParsedDocument.SpreadsheetDocument ||
                    doc is ParsedDocument.ZipArchiveDocument ||
                    !state.ttsKaraokeHighlight

                TtsFloatingKaraokeDock(
                    ttsState = ttsState,
                    showKaraokePrompterBox = needsKaraokeBox,
                    accentColor = outlineAccent,
                    onTogglePauseResume = {
                        if (ttsState.isSpeaking) ttsController.pause() else ttsController.resume()
                    },
                    onPrevSentence = { ttsController.previousSentence() },
                    onNextSentence = { ttsController.nextSentence() },
                    onCycleSpeed = {
                        val steps = listOf(0.85f, 1.0f, 1.25f, 1.5f)
                        val idx = steps.indexOfFirst { kotlin.math.abs(it - ttsState.speechRate) < 0.08f }
                        val nextRate = steps[(idx + 1) % steps.size]
                        onTtsSpeedChange(nextRate)
                    },
                    onSelectSleepTimer = onTtsSleepTimerChange,
                    onOpenVoicePicker = {
                        ttsController.ensureVoicesLoaded()
                        showVoicePickerSheet = true
                    },
                    onStop = { ttsController.stop() },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )

                // Auto-hiding format-colored TopAppBar overlay
                androidx.compose.animation.AnimatedVisibility(
                    visible = showChrome || showSearchBar,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.linearGradient(colors = headerColors))
                                .then(if (showBackButton) Modifier.statusBarsPadding() else Modifier)
                        ) {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color.Transparent,
                                    titleContentColor = Color.White,
                                    navigationIconContentColor = Color.White,
                                    actionIconContentColor = Color.White
                                ),
                                navigationIcon = {
                                    if (showBackButton) {
                                        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                                contentDescription = stringResource(R.string.back)
                                            )
                                        }
                                    }
                                },
                                title = {
                                    Text(
                                        text = doc?.title ?: entry?.displayName.orEmpty(),
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                actions = {
                                    if (state.enableMultiBookmarks && entry != null && doc != null) {
                                        IconButton(
                                            onClick = { onAddBookmark(currentPositionLabel, currentPositionIndex) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrentPositionBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkAdd,
                                                contentDescription = stringResource(R.string.bookmark_add),
                                                tint = if (isCurrentPositionBookmarked) Color(0xFFFDE047) else Color.White
                                            )
                                        }
                                    }
                                    if (canShowOutlineButton) {
                                        IconButton(
                                            onClick = {
                                                if (showPinnedRail) {
                                                    isOutlinePinned = false
                                                } else {
                                                    showOutlineDrawer = !showOutlineDrawer
                                                }
                                            },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.FormatListBulleted,
                                                contentDescription = stringResource(R.string.outline_toc)
                                            )
                                        }
                                    }
                                    if (doc is ParsedDocument.PdfHandle ||
                                        doc is ParsedDocument.WordDocument ||
                                        doc is ParsedDocument.SpreadsheetDocument ||
                                        doc is ParsedDocument.PlainTextDocument ||
                                        doc is ParsedDocument.StructuredTextDocument ||
                                        doc is ParsedDocument.WebHtmlDocument ||
                                        doc is ParsedDocument.EpubDocument ||
                                        doc is ParsedDocument.ZipArchiveDocument
                                    ) {
                                        IconButton(
                                            onClick = { showSearchBar = !showSearchBar },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Search,
                                                contentDescription = stringResource(R.string.search_in_doc)
                                            )
                                        }
                                    }
                                    if (doc != null) {
                                        IconButton(
                                            onClick = { showReaderMenuSheet = true },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.MoreVert,
                                                contentDescription = stringResource(R.string.reader_menu_more)
                                            )
                                        }
                                    }
                                }
                            )
                        }

                        if (state.isProcessingTool || state.isPreparingTts) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.brandCobalt)
                        }

                        if (state.isPreparingTts) {
                            ConciseBanner(
                                text = stringResource(R.string.tts_preparing),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }

                        if (showSearchBar && doc != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.surfaceLowest)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = inDocQuery,
                                        onValueChange = {
                                            inDocQuery = it
                                            if (doc is ParsedDocument.PdfHandle) onSearchPdf(it)
                                        },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        placeholder = { Text(stringResource(R.string.search_in_doc_hint), fontSize = 13.5.sp) }
                                    )
                                    if (doc is ParsedDocument.PdfHandle) {
                                        Button(
                                            onClick = { onSearchPdf(inDocQuery) },
                                            modifier = Modifier.defaultMinSize(minHeight = 46.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) { Icon(Icons.Outlined.Search, contentDescription = null) }
                                    } else if ((doc is ParsedDocument.WordDocument ||
                                            doc is ParsedDocument.SpreadsheetDocument ||
                                            doc is ParsedDocument.StructuredTextDocument ||
                                            doc is ParsedDocument.WebHtmlDocument ||
                                            doc is ParsedDocument.EpubDocument) && inDocQuery.isNotBlank()
                                    ) {
                                        Text(
                                            text = "$webSearchCurrent/$webSearchTotal",
                                            color = palette.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = { webController.evaluateJs("window.prevSearchHit && window.prevSearchHit();") },
                                            enabled = webSearchTotal > 0,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.search_prev))
                                        }
                                        IconButton(
                                            onClick = { webController.evaluateJs("window.nextSearchHit && window.nextSearchHit();") },
                                            enabled = webSearchTotal > 0,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = stringResource(R.string.search_next))
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            inDocQuery = ""
                                            webSearchCurrent = 0
                                            webSearchTotal = 0
                                            if (doc is ParsedDocument.PdfHandle) onSearchPdf("")
                                            showSearchBar = false
                                        }
                                    ) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close)) }
                                }

                                if (doc is ParsedDocument.PdfHandle && state.pdfSearchHits.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        state.pdfSearchHits.forEach { hit ->
                                            Surface(
                                                modifier = Modifier.clickable { onJumpPdfPage(hit.pageIndex) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = palette.brandContainer
                                            ) {
                                                Text(
                                                    text = stringResource(R.string.pdf_search_page_chip, hit.pageIndex + 1),
                                                    color = palette.brandCobalt,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = palette.dividerSep)
                        }
                    }
                }
            }
        }

        // Slide-out Outline & Multi-Bookmarks Drawer
        AnimatedVisibility(
            visible = showOutlineDrawer && !showPinnedRail && canShowOutlineButton,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showOutlineDrawer = false }
                    )
            )
        }

        AnimatedVisibility(
            visible = showOutlineDrawer && !showPinnedRail && canShowOutlineButton,
            enter = slideInHorizontally { -it } + fadeIn(),
            exit = slideOutHorizontally { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart).fillMaxHeight()
        ) {
            Surface(
                modifier = Modifier
                    .width(292.dp)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                color = palette.surfaceLowest,
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (hasStatusBarInset) Modifier.statusBarsPadding() else Modifier)
                ) {
                    ReaderOutlinePanel(
                        entries = outlineEntries,
                        bookmarks = docBookmarks,
                        enableBookmarks = state.enableMultiBookmarks,
                        currentPositionLabel = currentPositionLabel,
                        currentTargetIndex = currentPositionIndex,
                        accentColor = outlineAccent,
                        showPinToggle = isTabletExpanded,
                        isPinned = false,
                        onTogglePin = {
                            isOutlinePinned = true
                            showOutlineDrawer = false
                        },
                        onClose = { showOutlineDrawer = false },
                        onSelectEntry = onSelectOutlineItem,
                        onAddBookmark = { label, idx -> onAddBookmark(label, idx) },
                        onRemoveBookmark = onRemoveBookmark,
                        onSelectBookmark = onSelectBookmarkItem
                    )
                }
            }
        }
    }

    // Reader Overflow Menu Sheet
    if (showReaderMenuSheet && doc != null) {
        ModalBottomSheet(
            onDismissRequest = { showReaderMenuSheet = false },
            containerColor = palette.surfaceLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickSheetTile(
                        icon = if (ttsState.isDockVisible) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                        label = stringResource(if (ttsState.isDockVisible) R.string.tts_stop else R.string.t_tts),
                        highlighted = ttsState.isDockVisible,
                        onClick = {
                            showReaderMenuSheet = false
                            onToggleReadAloud(currentPositionIndex)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (entry != null) {
                        QuickSheetTile(
                            icon = if (entry.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            label = stringResource(if (entry.isPinned) R.string.action_unpin else R.string.action_pin),
                            highlighted = entry.isPinned,
                            onClick = {
                                showReaderMenuSheet = false
                                onTogglePin()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    QuickSheetTile(
                        icon = Icons.Outlined.Share,
                        label = stringResource(R.string.share_action),
                        highlighted = false,
                        onClick = {
                            showReaderMenuSheet = false
                            onShareOriginal()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuickSheetTile(
                        icon = Icons.Outlined.Print,
                        label = stringResource(R.string.t_print),
                        highlighted = false,
                        onClick = {
                            showReaderMenuSheet = false
                            onPrintDocument()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Row 2: Smart Tools (Pointer, Auto-Scroll, X-Ray, Voice Picker)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickSheetTile(
                        icon = Icons.Outlined.TextFields,
                        label = stringResource(R.string.pointer_style_label),
                        highlighted = state.readingPointerStyle != ReadingPointerStyle.OFF,
                        onClick = {
                            val next = when (state.readingPointerStyle) {
                                ReadingPointerStyle.OFF -> ReadingPointerStyle.CARET
                                ReadingPointerStyle.CARET -> ReadingPointerStyle.RULER
                                ReadingPointerStyle.RULER -> ReadingPointerStyle.OFF
                            }
                            onReadingPointerStyleChange(next)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (doc !is ParsedDocument.PresentationDocument && doc !is ParsedDocument.ZipArchiveDocument && doc !is ParsedDocument.SpreadsheetDocument) {
                        QuickSheetTile(
                            icon = Icons.Outlined.SwipeVertical,
                            label = stringResource(R.string.auto_scroll_title),
                            highlighted = autoScrollEnabled,
                            onClick = {
                                autoScrollEnabled = !autoScrollEnabled
                                showReaderMenuSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (state.enableDocumentXRay) {
                        QuickSheetTile(
                            icon = Icons.Outlined.Analytics,
                            label = stringResource(R.string.xray_action),
                            highlighted = false,
                            onClick = {
                                showReaderMenuSheet = false
                                onOpenXRay()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    QuickSheetTile(
                        icon = Icons.Outlined.RecordVoiceOver,
                        label = stringResource(R.string.tts_voice_choose),
                        highlighted = false,
                        onClick = {
                            showReaderMenuSheet = false
                            ttsController.ensureVoicesLoaded()
                            showVoicePickerSheet = true
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Reading Pointer 1C Segmented Selector right inside menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.pointer_style_label),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    listOf(
                        ReadingPointerStyle.OFF to R.string.pointer_off,
                        ReadingPointerStyle.CARET to R.string.pointer_caret,
                        ReadingPointerStyle.RULER to R.string.pointer_ruler
                    ).forEach { (styleOpt, labelRes) ->
                        val active = state.readingPointerStyle == styleOpt
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clickable { onReadingPointerStyleChange(styleOpt) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) palette.brandCobalt else palette.tonalButtonBg
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp)) {
                                Text(
                                    text = stringResource(labelRes),
                                    color = if (active) Color.White else palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Reading Surface Theme
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        ReaderCanvasTheme.FOLLOW_APP to R.string.canvas_follow_app,
                        ReaderCanvasTheme.PAPER_LIGHT to R.string.canvas_paper,
                        ReaderCanvasTheme.SEPIA to R.string.canvas_sepia,
                        ReaderCanvasTheme.OLED_NIGHT to R.string.canvas_oled
                    ).forEach { (theme, labelRes) ->
                        val selected = state.readerCanvasTheme == theme
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 42.dp)
                                .clickable { onCanvasThemeChange(theme) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.brandCobalt else palette.tonalButtonBg
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    color = if (selected) Color.White else palette.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (doc is ParsedDocument.WordDocument || doc is ParsedDocument.SpreadsheetDocument) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            ReaderFontPreset.DOCUMENT_DEFAULT to R.string.font_preset_default,
                            ReaderFontPreset.SYSTEM_ANDROID to R.string.font_preset_system,
                            ReaderFontPreset.BE_VIETNAM_PRO to R.string.font_preset_bevietnam,
                            ReaderFontPreset.CLASSIC_SERIF to R.string.font_preset_serif
                        ).forEach { (preset, labelRes) ->
                            val selected = state.readerFontPreset == preset
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 40.dp)
                                    .clickable { onFontPresetChange(preset) },
                                shape = RoundedCornerShape(11.dp),
                                color = if (selected) palette.brandCobalt else palette.tonalButtonBg
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        color = if (selected) Color.White else palette.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                if (doc !is ParsedDocument.PdfHandle && doc !is ParsedDocument.SpreadsheetDocument) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.font_size_label), color = palette.textPrimary, fontSize = 14.sp)
                        Text("${state.fontSizeSp.roundToInt()} sp", color = palette.brandCobalt, fontWeight = FontWeight.ExtraBold)
                    }
                    Slider(value = state.fontSizeSp, onValueChange = onFontSizeChange, valueRange = 11f..32f)
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.tts_speed_label), color = palette.textPrimary, fontSize = 14.sp)
                    Text(String.format(Locale.US, "%.2fx", ttsState.speechRate), color = palette.brandCobalt, fontWeight = FontWeight.ExtraBold)
                }
                Slider(value = ttsState.speechRate, onValueChange = onTtsSpeedChange, valueRange = 0.75f..1.75f, steps = 3)

                // Sleep Timer Quick Chips inside Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tts_sleep_timer),
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    listOf(0, 15, 30, 60).forEach { mins ->
                        val active = state.ttsSleepTimerMinutes == mins
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 34.dp)
                                .clickable { onTtsSleepTimerChange(mins) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) palette.brandCobalt else palette.tonalButtonBg
                        ) {
                            Text(
                                text = if (mins == 0) stringResource(R.string.tts_sleep_off) else stringResource(R.string.tts_sleep_mins, mins),
                                color = if (active) Color.White else palette.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (doc is ParsedDocument.PdfHandle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.pdf_night_invert), color = palette.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(checked = state.pdfNightInvert, onCheckedChange = onPdfNightInvertChange)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.fit_width_default), color = palette.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(checked = state.fitWidthLocked, onCheckedChange = onFitWidthChange)
                    }
                }

                if (doc is ParsedDocument.SpreadsheetDocument) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.freeze_header_row), color = palette.textPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(checked = state.freezeHeaderRow, onCheckedChange = onFreezeHeaderChange)
                    }
                }

                HorizontalDivider(color = palette.dividerSep)

                SheetActionRow(
                    icon = Icons.Outlined.Description,
                    label = stringResource(R.string.export_to_txt),
                    onClick = { showReaderMenuSheet = false; onExportToTxt() }
                )
                if (doc is ParsedDocument.SpreadsheetDocument) {
                    SheetActionRow(
                        icon = Icons.Outlined.TableView,
                        label = stringResource(R.string.export_sheet_csv),
                        onClick = { showReaderMenuSheet = false; onExportSheetCsv(activeSheetIndex) }
                    )
                }
                if (doc is ParsedDocument.PdfHandle) {
                    SheetActionRow(
                        icon = Icons.Outlined.Image,
                        label = stringResource(R.string.export_pdf_page_png),
                        onClick = { showReaderMenuSheet = false; onExportPdfPagePng(currentPdfPage) }
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showVoicePickerSheet) {
        SystemVoicePickerSheet(
            voices = ttsState.availableVoices,
            autoDetectLanguage = state.ttsAutoDetectLanguage,
            selectedViVoiceName = state.ttsVoiceNameVi,
            selectedEnVoiceName = state.ttsVoiceNameEn,
            selectedDefaultVoiceName = state.ttsVoiceNameDefault,
            previewingVoiceName = ttsState.previewingVoiceName,
            speechRate = ttsState.speechRate,
            onDismiss = { showVoicePickerSheet = false },
            onAutoDetectChange = onTtsAutoDetectLanguageChange,
            onSelectVoice = onSelectSystemVoice,
            onPreviewVoice = { ttsController.previewVoice(it) },
            onSpeechRateChange = onTtsSpeedChange
        )
    }

    state.activeXRayReport?.let { report ->
        DocumentXRaySheet(
            docTitle = doc?.title ?: entry?.displayName.orEmpty(),
            report = report,
            onDismiss = onDismissXRay
        )
    }

    if (state.pendingTtsUnsupportedNotice) {
        AlertDialog(
            onDismissRequest = onDismissTtsUnsupported,
            title = {
                Text(
                    text = stringResource(R.string.tts_unsupported_title),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.tts_unsupported_scan_msg),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(onClick = onDismissTtsUnsupported) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showJumpPageDialog && doc is ParsedDocument.PdfHandle) {
        var pageInput by remember { mutableStateOf((currentPdfPage + 1).toString()) }
        AlertDialog(
            onDismissRequest = { showJumpPageDialog = false },
            title = { Text(stringResource(R.string.jump_page_title), fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter(Char::isDigit) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    placeholder = { Text(stringResource(R.string.jump_page_hint, doc.pageCount)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val num = pageInput.toIntOrNull()
                        if (num != null && num in 1..doc.pageCount) onJumpPdfPage(num - 1)
                        showJumpPageDialog = false
                    }
                ) { Text(stringResource(R.string.jump_go)) }
            },
            dismissButton = {
                TextButton(onClick = { showJumpPageDialog = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

private fun chIdxOrCurrent(v: Int): Int = v.coerceAtLeast(0)

@Composable
private fun QuickSheetTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 62.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) palette.brandCobalt else palette.surface,
        border = BorderStroke(1.dp, if (highlighted) palette.brandCobalt else palette.surfaceStroke)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) Color.White else palette.textPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                color = if (highlighted) Color.White else palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) palette.brandContainer else palette.surface
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = palette.brandCobalt)
            Text(
                text = label,
                color = if (highlighted) palette.onBrandContainer else palette.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ReaderOutlinePanel(
    entries: List<ReaderOutlineEntry>,
    bookmarks: List<DocBookmark>,
    enableBookmarks: Boolean,
    currentPositionLabel: String,
    currentTargetIndex: Int,
    accentColor: Color,
    showPinToggle: Boolean,
    isPinned: Boolean,
    onTogglePin: () -> Unit,
    onClose: () -> Unit,
    onSelectEntry: (Int, ReaderOutlineEntry) -> Unit,
    onAddBookmark: (String, Int) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onSelectBookmark: (DocBookmark) -> Unit
) {
    val palette = LocalBrandPalette.current
    val listState = rememberLazyListState()
    var showBookmarksTab by rememberSaveable(entries.isEmpty()) {
        mutableStateOf(entries.isEmpty() && enableBookmarks)
    }

    LaunchedEffect(entries.size, isPinned) {
        val activeIdx = entries.indexOfFirst { it.isActive }
        if (activeIdx >= 0) {
            listState.scrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (showBookmarksTab) Icons.Rounded.Bookmark else Icons.AutoMirrored.Outlined.FormatListBulleted,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = if (showBookmarksTab) stringResource(R.string.bookmarks_tab, bookmarks.size) else stringResource(R.string.outline_toc),
                color = palette.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (showPinToggle) {
                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .clickable(onClick = onTogglePin),
                    shape = RoundedCornerShape(9.dp),
                    color = if (isPinned) accentColor.copy(alpha = 0.14f) else palette.tonalButtonBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = null,
                            tint = if (isPinned) accentColor else palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(if (isPinned) R.string.action_unpin else R.string.action_pin),
                            color = if (isPinned) accentColor else palette.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            if (!isPinned) {
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (enableBookmarks && entries.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showBookmarksTab = false },
                    shape = RoundedCornerShape(10.dp),
                    color = if (!showBookmarksTab) accentColor.copy(alpha = 0.14f) else palette.tonalButtonBg
                ) {
                    Text(
                        text = "${stringResource(R.string.outline_toc)} (${entries.size})",
                        color = if (!showBookmarksTab) accentColor else palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showBookmarksTab = true },
                    shape = RoundedCornerShape(10.dp),
                    color = if (showBookmarksTab) accentColor.copy(alpha = 0.14f) else palette.tonalButtonBg
                ) {
                    Text(
                        text = stringResource(R.string.bookmarks_tab, bookmarks.size),
                        color = if (showBookmarksTab) accentColor else palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = palette.dividerSep)

        if (showBookmarksTab && enableBookmarks) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddBookmark(currentPositionLabel, currentTargetIndex) },
                    shape = RoundedCornerShape(12.dp),
                    color = accentColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                        Text(
                            text = "${stringResource(R.string.bookmark_add)}: $currentPositionLabel",
                            color = accentColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.bookmarks_empty),
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(bookmarks, key = { _, bm -> bm.id }) { _, bm ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectBookmark(bm) },
                                shape = RoundedCornerShape(11.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.surfaceStroke)
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Bookmark, null, tint = Color(0xFFF59E0B), modifier = Modifier.size(17.dp))
                                    Text(
                                        text = bm.label,
                                        color = palette.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onRemoveBookmark(bm.id) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(entries) { idx, item ->
                    val indentStart = when {
                        item.kind == ReaderOutlineKind.HEADING -> ((item.level - 1) * 12 + 10).dp
                        else -> 12.dp
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 42.dp)
                            .clickable { onSelectEntry(idx, item) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (item.isActive) accentColor.copy(alpha = 0.12f) else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = indentStart, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (item.isActive) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(18.dp)
                                        .background(accentColor, RoundedCornerShape(2.dp))
                                )
                            }
                            Text(
                                text = item.label,
                                color = if (item.isActive) accentColor else palette.textPrimary,
                                fontSize = if (item.level == 1) 13.5.sp else 12.5.sp,
                                fontWeight = when {
                                    item.isActive -> FontWeight.Bold
                                    item.level == 1 -> FontWeight.SemiBold
                                    else -> FontWeight.Normal
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
