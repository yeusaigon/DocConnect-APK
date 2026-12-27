package vn.connectopen.doc.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.TableView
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.ReaderTtsController
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.ConciseBanner
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.screens.readers.PdfReaderPane
import vn.connectopen.doc.ui.screens.readers.PlainTextReaderPane
import vn.connectopen.doc.ui.screens.readers.PresentationReaderPane
import vn.connectopen.doc.ui.screens.readers.SpreadsheetReaderPane
import vn.connectopen.doc.ui.screens.readers.WordReaderPane
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.resolveReaderSurfaceColors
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
    onToggleReadAloud: () -> Unit,
    onSearchPdf: (String) -> Unit,
    onJumpPdfPage: (Int) -> Unit,
    onPdfJumpHandled: () -> Unit,
    onShareOriginal: () -> Unit,
    onConvertToPdf: () -> Unit,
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
    onRenderPdfPage: suspend (String, Int, Int) -> Bitmap?,
    onProgressChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val doc = state.activeDocument
    val entry = state.activeEntry
    val surface = resolveReaderSurfaceColors(state.readerCanvasTheme, palette)
    val isSpeaking by ttsController.isSpeaking.collectAsState()
    val speechRate by ttsController.speechRate.collectAsState()

    var showChrome by rememberSaveable(entry?.id) { mutableStateOf(true) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var inDocQuery by rememberSaveable { mutableStateOf("") }
    var showReaderMenuSheet by rememberSaveable { mutableStateOf(false) }
    var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }

    var activeSheetIndex by rememberSaveable(entry?.id) { mutableIntStateOf(0) }
    var currentPdfPage by rememberSaveable(entry?.id) { mutableIntStateOf(entry?.lastPageOrSlide ?: 0) }
    var webSearchCurrent by remember(entry?.id) { mutableIntStateOf(0) }
    var webSearchTotal by remember(entry?.id) { mutableIntStateOf(0) }
    val webController = remember(entry?.id) { OfflineWebViewController() }

    val toggleChrome = {
        if (!showSearchBar) showChrome = !showChrome
    }
    val onScrollDirection: (Boolean) -> Unit = { scrollingDown ->
        if (!showSearchBar) {
            if (scrollingDown && showChrome) showChrome = false
            else if (!scrollingDown && !showChrome) showChrome = true
        }
    }

    // Format-aware commercial header gradient (PDF Ruby, Word Cobalt, Excel Emerald, Slide Amber, Text Indigo)
    val headerColors = when (doc?.format ?: entry?.format) {
        DocFormat.PDF -> listOf(Color(0xFFE11D48), Color(0xFFBE123C))
        DocFormat.XLSX, DocFormat.XLS, DocFormat.ODS, DocFormat.CSV -> listOf(Color(0xFF059669), Color(0xFF047857))
        DocFormat.PPTX -> listOf(Color(0xFFEA580C), Color(0xFFC2410C))
        DocFormat.TEXT, DocFormat.MARKDOWN -> listOf(Color(0xFF7C3AED), Color(0xFF5B21B6))
        else -> listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
    }

    // Reader panes ALWAYS stay full-size (never resize when TopBar hides/shows!) to prevent WebView/LazyColumn scroll-jitter feedback loops!
    val hasStatusBarInset = showBackButton

    Box(modifier = modifier.fillMaxSize().background(surface.background)) {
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
                    showTabletPageRail = isTabletExpanded,
                    hasStatusBarInset = hasStatusBarInset,
                    chromeVisible = showChrome,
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
                    onSearchMatches = { cur, tot ->
                        webSearchCurrent = cur
                        webSearchTotal = tot
                    },
                    showTabletOutlineRail = isTabletExpanded,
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
                    surface = surface,
                    showTabletSlideRail = isTabletExpanded,
                    isTabletopPosture = isTabletopPosture,
                    chromeVisible = showChrome,
                    onToggleChrome = toggleChrome,
                    onToggleReadAloud = onToggleReadAloud,
                    onSlideChanged = { idx -> onProgressChange(idx, doc.slides.size) },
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
                    hasStatusBarInset = hasStatusBarInset,
                    onToggleChrome = toggleChrome,
                    onScrollDirection = onScrollDirection,
                    onFontSizeChange = onFontSizeChange,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Auto-hiding format-colored TopAppBar overlay
        AnimatedVisibility(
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
                                IconButton(onClick = onBack, modifier = Modifier.size(46.dp)) {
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
                            if (doc is ParsedDocument.PdfHandle ||
                                doc is ParsedDocument.WordDocument ||
                                doc is ParsedDocument.SpreadsheetDocument ||
                                doc is ParsedDocument.PlainTextDocument
                            ) {
                                IconButton(
                                    onClick = { showSearchBar = !showSearchBar },
                                    modifier = Modifier.size(44.dp)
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
                                    modifier = Modifier.size(44.dp)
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

                if (state.isProcessingTool) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.brandCobalt)
                }

                if (isSpeaking) {
                    ConciseBanner(
                        text = stringResource(R.string.tts_playing_banner),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clickable(onClick = onToggleReadAloud)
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
                            } else if ((doc is ParsedDocument.WordDocument || doc is ParsedDocument.SpreadsheetDocument) && inDocQuery.isNotBlank()) {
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
                        icon = if (isSpeaking) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                        label = stringResource(if (isSpeaking) R.string.tts_stop else R.string.t_tts),
                        highlighted = isSpeaking,
                        onClick = {
                            showReaderMenuSheet = false
                            onToggleReadAloud()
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
                    Text(String.format(Locale.US, "%.2fx", speechRate), color = palette.brandCobalt, fontWeight = FontWeight.ExtraBold)
                }
                Slider(value = speechRate, onValueChange = { ttsController.setSpeechRate(it) }, valueRange = 0.75f..1.75f, steps = 3)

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

                if (doc !is ParsedDocument.PdfHandle) {
                    SheetActionRow(
                        icon = Icons.Outlined.PictureAsPdf,
                        label = stringResource(R.string.convert_to_pdf),
                        highlighted = true,
                        onClick = { showReaderMenuSheet = false; onConvertToPdf() }
                    )
                }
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
