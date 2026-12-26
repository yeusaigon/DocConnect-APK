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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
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
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ReaderTtsController
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.ConciseBanner
import vn.connectopen.doc.ui.screens.readers.PdfReaderPane
import vn.connectopen.doc.ui.screens.readers.PlainTextReaderPane
import vn.connectopen.doc.ui.screens.readers.PresentationReaderPane
import vn.connectopen.doc.ui.screens.readers.SpreadsheetReaderPane
import vn.connectopen.doc.ui.screens.readers.WordReaderPane
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.resolveReaderSurfaceColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    state: DocUiState,
    ttsController: ReaderTtsController,
    isTabletExpanded: Boolean,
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
    val scope = rememberCoroutineScope()

    var showChrome by rememberSaveable(entry?.id) { mutableStateOf(true) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var inDocQuery by rememberSaveable { mutableStateOf("") }
    var showReaderMenuSheet by rememberSaveable { mutableStateOf(false) }
    var showOutlineSheet by rememberSaveable { mutableStateOf(false) }
    var showJumpPageDialog by rememberSaveable { mutableStateOf(false) }

    var activeSheetIndex by rememberSaveable(entry?.id) { mutableIntStateOf(0) }
    var currentPdfPage by rememberSaveable(entry?.id) { mutableIntStateOf(entry?.lastPageOrSlide ?: 0) }
    val wordListState = rememberLazyListState()

    val toggleChrome = {
        if (!showSearchBar) {
            showChrome = !showChrome
        }
    }

    val contentTopMod = if (showChrome || showSearchBar) {
        if (showBackButton) Modifier.statusBarsPadding().padding(top = 64.dp)
        else Modifier.padding(top = 64.dp)
    } else {
        Modifier
    }

    // Full-screen overlay Box so hiding TopAppBar gives ~95-100% document viewport with zero layout jump!
    Box(modifier = modifier.fillMaxSize().background(surface.background)) {
        when {
            state.isLoadingDocument -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = palette.brandCobalt)
                        Text(
                            text = stringResource(R.string.loading_document),
                            color = surface.textSecondary,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            doc == null -> {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.tablet_select_prompt_title),
                            color = surface.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.tablet_select_prompt_subtitle),
                            color = surface.textSecondary,
                            fontSize = 14.sp
                        )
                    }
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
                    chromeVisible = showChrome,
                    onToggleChrome = toggleChrome,
                    onRequestJumpDialog = { showJumpPageDialog = true },
                    onRenderPage = onRenderPdfPage,
                    onCurrentPageChanged = { page ->
                        currentPdfPage = page
                        onProgressChange(page, doc.pageCount)
                    },
                    modifier = Modifier.fillMaxSize().then(contentTopMod)
                )
            }
            doc is ParsedDocument.WordDocument -> {
                WordReaderPane(
                    doc = doc,
                    surface = surface,
                    fontSizeSp = state.fontSizeSp,
                    searchQuery = inDocQuery,
                    showTabletOutlineRail = isTabletExpanded,
                    chromeVisible = showChrome,
                    onToggleChrome = toggleChrome,
                    onFontSizeChange = onFontSizeChange,
                    listState = wordListState,
                    modifier = Modifier.fillMaxSize().then(contentTopMod)
                )
            }
            doc is ParsedDocument.SpreadsheetDocument -> {
                SpreadsheetReaderPane(
                    doc = doc,
                    activeSheetIndex = activeSheetIndex,
                    onSelectSheet = { activeSheetIndex = it },
                    surface = surface,
                    freezeHeaderRow = state.freezeHeaderRow,
                    searchQuery = inDocQuery,
                    modifier = Modifier.fillMaxSize().then(contentTopMod)
                )
            }
            doc is ParsedDocument.PresentationDocument -> {
                PresentationReaderPane(
                    doc = doc,
                    initialSlideIndex = entry?.lastPageOrSlide ?: 0,
                    surface = surface,
                    fontSizeSp = state.fontSizeSp,
                    showTabletSlideRail = isTabletExpanded,
                    chromeVisible = showChrome,
                    onToggleChrome = toggleChrome,
                    onSlideChanged = { idx -> onProgressChange(idx, doc.slides.size) },
                    modifier = Modifier.fillMaxSize().then(contentTopMod)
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
                    onToggleChrome = toggleChrome,
                    onFontSizeChange = onFontSizeChange,
                    modifier = Modifier.fillMaxSize().then(contentTopMod)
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
                    onToggleChrome = toggleChrome,
                    onFontSizeChange = onFontSizeChange,
                    modifier = Modifier.fillMaxSize().then(contentTopMod)
                )
            }
        }

        // Ultra-clean TopAppBar overlay (only 4 essentials: Back, Title, Search, ⋮ Reader Menu)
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
                        .background(
                            Brush.linearGradient(
                                colors = listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
                            )
                        )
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
                                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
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
                                fontSize = 16.sp,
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
                                    modifier = Modifier.size(46.dp)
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
                                    modifier = Modifier.size(46.dp)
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
                                placeholder = {
                                    Text(text = stringResource(R.string.search_in_doc_hint), fontSize = 13.5.sp)
                                }
                            )
                            if (doc is ParsedDocument.PdfHandle) {
                                Button(
                                    onClick = { onSearchPdf(inDocQuery) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(imageVector = Icons.Outlined.Search, contentDescription = null)
                                }
                            }
                            IconButton(
                                onClick = {
                                    inDocQuery = ""
                                    if (doc is ParsedDocument.PdfHandle) onSearchPdf("")
                                    showSearchBar = false
                                }
                            ) {
                                Icon(imageVector = Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                            }
                        }

                        if (doc is ParsedDocument.PdfHandle && state.pdfSearchHits.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.pdf_search_hits_title, state.pdfSearchHits.size),
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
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

    // Unified Reader Menu Sheet (replaces 5 crowded TopAppBar buttons + bottom 6-pill bar!)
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
                Text(
                    text = stringResource(R.string.reader_menu_more),
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                // Quick icon strip: TTS, Pin, Outline (if Word), Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickSheetTile(
                        icon = if (isSpeaking) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                        label = stringResource(if (isSpeaking) R.string.tts_stop else R.string.tts_read_aloud),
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
                    if (doc is ParsedDocument.WordDocument && !isTabletExpanded) {
                        QuickSheetTile(
                            icon = Icons.AutoMirrored.Outlined.FormatListBulleted,
                            label = stringResource(R.string.outline_toc),
                            highlighted = false,
                            onClick = {
                                showReaderMenuSheet = false
                                showOutlineSheet = true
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
                }

                // Canvas Theme Row
                Text(
                    text = stringResource(R.string.canvas_theme_label),
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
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
                                .defaultMinSize(minHeight = 44.dp)
                                .clickable { onCanvasThemeChange(theme) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) palette.brandContainer else palette.tonalButtonBg,
                            border = BorderStroke(1.dp, if (selected) palette.brandCobalt else palette.surfaceStroke)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    color = if (selected) palette.brandCobalt else palette.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                if (doc !is ParsedDocument.PdfHandle) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = stringResource(R.string.font_size_label), color = palette.textPrimary, fontSize = 14.sp)
                        Text(text = "${state.fontSizeSp.roundToInt()} sp", color = palette.brandCobalt, fontWeight = FontWeight.ExtraBold)
                    }
                    Slider(
                        value = state.fontSizeSp,
                        onValueChange = onFontSizeChange,
                        valueRange = 11f..32f
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(text = stringResource(R.string.tts_speed_label), color = palette.textPrimary, fontSize = 14.sp)
                    Text(text = String.format(java.util.Locale.US, "%.2fx", speechRate), color = palette.brandCobalt, fontWeight = FontWeight.ExtraBold)
                }
                Slider(
                    value = speechRate,
                    onValueChange = { ttsController.setSpeechRate(it) },
                    valueRange = 0.75f..1.75f,
                    steps = 3
                )

                if (doc is ParsedDocument.PdfHandle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.pdf_night_invert),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Switch(checked = state.pdfNightInvert, onCheckedChange = onPdfNightInvertChange)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.fit_width_default),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Switch(checked = state.fitWidthLocked, onCheckedChange = onFitWidthChange)
                    }
                }

                if (doc is ParsedDocument.SpreadsheetDocument) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.freeze_header_row),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp)
                        )
                        Switch(checked = state.freezeHeaderRow, onCheckedChange = onFreezeHeaderChange)
                    }
                }

                HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = stringResource(R.string.convert_and_share),
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )

                if (doc !is ParsedDocument.PdfHandle) {
                    SheetActionRow(
                        icon = Icons.Outlined.PictureAsPdf,
                        label = stringResource(R.string.convert_to_pdf),
                        highlighted = true,
                        onClick = {
                            showReaderMenuSheet = false
                            onConvertToPdf()
                        }
                    )
                }
                SheetActionRow(
                    icon = Icons.Outlined.Description,
                    label = stringResource(R.string.export_to_txt),
                    onClick = {
                        showReaderMenuSheet = false
                        onExportToTxt()
                    }
                )
                if (doc is ParsedDocument.SpreadsheetDocument) {
                    SheetActionRow(
                        icon = Icons.Outlined.TableView,
                        label = stringResource(R.string.export_sheet_csv),
                        onClick = {
                            showReaderMenuSheet = false
                            onExportSheetCsv(activeSheetIndex)
                        }
                    )
                }
                if (doc is ParsedDocument.PdfHandle) {
                    SheetActionRow(
                        icon = Icons.Outlined.Image,
                        label = stringResource(R.string.export_pdf_page_png),
                        onClick = {
                            showReaderMenuSheet = false
                            onExportPdfPagePng(currentPdfPage)
                        }
                    )
                }
                SheetActionRow(
                    icon = Icons.Outlined.Print,
                    label = stringResource(R.string.print_document),
                    onClick = {
                        showReaderMenuSheet = false
                        onPrintDocument()
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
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
                        if (num != null && num in 1..doc.pageCount) {
                            onJumpPdfPage(num - 1)
                        }
                        showJumpPageDialog = false
                    }
                ) {
                    Text(stringResource(R.string.jump_go))
                }
            },
            dismissButton = {
                TextButton(onClick = { showJumpPageDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    if (showOutlineSheet && doc is ParsedDocument.WordDocument) {
        ModalBottomSheet(
            onDismissRequest = { showOutlineSheet = false },
            containerColor = palette.surfaceLowest
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.outline_toc),
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (doc.outline.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_outline_found),
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(doc.outline) { item ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 46.dp)
                                    .clickable {
                                        showOutlineSheet = false
                                        scope.launch { wordListState.animateScrollToItem(item.blockIndex) }
                                    },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.surface
                            ) {
                                Text(
                                    text = item.title,
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = if (item.level == 1) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(
                                        start = ((item.level - 1) * 12 + 12).dp,
                                        end = 12.dp,
                                        top = 11.dp,
                                        bottom = 11.dp
                                    )
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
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
            .defaultMinSize(minHeight = 64.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (highlighted) palette.brandContainer else palette.surface,
        border = BorderStroke(1.dp, if (highlighted) palette.brandCobalt else palette.surfaceStroke)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) palette.brandCobalt else palette.textPrimary,
                modifier = Modifier.size(21.dp)
            )
            Text(
                text = label,
                color = if (highlighted) palette.brandCobalt else palette.textPrimary,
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
            .defaultMinSize(minHeight = 50.dp)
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
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
