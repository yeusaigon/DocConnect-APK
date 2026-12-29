package vn.connectopen.doc

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.launch
import vn.connectopen.doc.data.DeviceDocumentScanner
import vn.connectopen.doc.data.DeviceLayoutMode
import vn.connectopen.doc.data.DevicePostureResolver
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.HingeGeometry
import vn.connectopen.doc.data.LibraryFilter
import vn.connectopen.doc.data.StorageDeleteHelper
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.data.WebViewPdfExporter
import vn.connectopen.doc.ui.DeletePermissionAction
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.DocViewModel
import vn.connectopen.doc.ui.MainTab
import vn.connectopen.doc.ui.PendingPasswordRequest
import vn.connectopen.doc.ui.components.DocConnectLogoImage
import vn.connectopen.doc.ui.screens.GuideScreen
import vn.connectopen.doc.ui.screens.LibraryScreen
import vn.connectopen.doc.ui.screens.OnboardingScreen
import vn.connectopen.doc.ui.screens.ReaderScreen
import vn.connectopen.doc.ui.screens.SettingsScreen
import vn.connectopen.doc.ui.screens.ToolsHubScreen
import vn.connectopen.doc.ui.theme.DocConnectTheme
import vn.connectopen.doc.ui.theme.LocalBrandPalette

class MainActivity : ComponentActivity() {

    private val viewModel: DocViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsState()
            val density = LocalDensity.current
            var hinge by remember { mutableStateOf(HingeGeometry()) }

            LaunchedEffect(this) {
                WindowInfoTracker.getOrCreate(this@MainActivity)
                    .windowLayoutInfo(this@MainActivity)
                    .collect { info ->
                        val fold = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                        hinge = if (fold != null) {
                            val isVert = fold.orientation == FoldingFeature.Orientation.VERTICAL
                            val sizePx = if (isVert) fold.bounds.width() else fold.bounds.height()
                            HingeGeometry(
                                isPresent = true,
                                isVertical = isVert,
                                isHalfOpened = fold.state == FoldingFeature.State.HALF_OPENED,
                                isSeparating = fold.isSeparating,
                                hingeSizeDp = with(density) { sizePx.toDp().value.toInt().coerceAtLeast(12) }
                            )
                        } else {
                            HingeGeometry()
                        }
                    }
            }

            DocConnectTheme(
                themeMode = state.themeMode,
                dynamicColorEnabled = state.dynamicColorEnabled
            ) {
                DocConnectAppShell(
                    viewModel = viewModel,
                    state = state,
                    hinge = hinge
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onDestroy() {
        WebViewPdfExporter.releasePrintSession()
        super.onDestroy()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
            }
            else -> null
        }
        if (uri != null) {
            viewModel.openUri(uri, enterFullscreen = true)
        }
    }
}

private val SUPPORTED_DOC_MIMES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.oasis.opendocument.text",
    "application/rtf",
    "text/rtf",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "application/vnd.oasis.opendocument.spreadsheet",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/vnd.ms-powerpoint",
    "application/xml",
    "text/xml",
    "application/json",
    "text/html",
    "application/xhtml+xml",
    "application/epub+zip",
    "message/rfc822",
    "text/calendar",
    "text/vcard",
    "text/x-vcard",
    "image/svg+xml",
    "application/zip",
    "application/x-zip-compressed",
    "application/vnd.ms-xpsdocument",
    "application/oxps",
    "application/vnd.oasis.opendocument.presentation",
    "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
    "application/vnd.ms-outlook",
    "application/vnd.sqlite3",
    "application/x-sqlite3",
    "application/x-cbz",
    "application/x-ndjson",
    "text/*",
    "application/csv",
    "application/octet-stream"
)

private val FONT_IMPORT_MIMES = arrayOf(
    "font/ttf",
    "font/otf",
    "font/woff2",
    "application/x-font-ttf",
    "application/x-font-otf",
    "application/octet-stream",
    "*/*"
)

private val OFFICE_MEDIA_MIMES = arrayOf(
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
)

private val EXCEL_MIMES = arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "text/csv",
    "text/comma-separated-values",
    "application/csv"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocConnectAppShell(
    viewModel: DocViewModel,
    state: DocUiState,
    hinge: HingeGeometry
) {
    val palette = LocalBrandPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current
    val layoutDir = LocalLayoutDirection.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val layoutMode = remember(config.screenWidthDp, config.screenHeightDp, config.smallestScreenWidthDp, hinge) {
        DevicePostureResolver.resolve(
            widthDp = config.screenWidthDp,
            heightDp = config.screenHeightDp,
            smallestWidthDp = config.smallestScreenWidthDp,
            hinge = hinge
        )
    }
    val usesDualPane = layoutMode.usesDualPaneLibrary
    val isTabletop = layoutMode == DeviceLayoutMode.FOLDABLE_TABLETOP
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(
        canScroll = { state.selectedTab == MainTab.LIBRARY && state.recentDocs.size >= 5 }
    )

    var showLibrarySearch by rememberSaveable { mutableStateOf(false) }

    val supportsFullDeviceScan = remember {
        DeviceDocumentScanner.canUseAllFilesToggle() || DeviceDocumentScanner.needsLegacyReadPermission()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDeviceScanPermission(autoScanIfNewlyGranted = true)
                if (StorageDeleteHelper.hasFileUriWriteAccess(context)) {
                    viewModel.retryInProgressDelete()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyReadPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDeviceScanPermission(autoScanIfNewlyGranted = true)
        if (granted) viewModel.rescanAllSources(silent = false)
    }

    val legacyWritePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.retryInProgressDelete() else viewModel.cancelInProgressDelete()
    }

    val safWriteDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) viewModel.onSafWriteGrantedForDelete(treeUri)
        else viewModel.cancelInProgressDelete()
    }

    val mediaDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) viewModel.onMediaStoreDeleteConfirmed()
        else viewModel.cancelInProgressDelete()
    }

    LaunchedEffect(state.pendingDeletePermAction) {
        val action = state.pendingDeletePermAction ?: return@LaunchedEffect
        viewModel.clearDeletePermAction()
        when (action) {
            is DeletePermissionAction.OpenAllFilesSettings -> {
                val primary = DeviceDocumentScanner.buildAllFilesAccessIntent(context)
                runCatching { context.startActivity(primary) }.onFailure {
                    runCatching { context.startActivity(DeviceDocumentScanner.buildAllFilesAccessFallbackIntent()) }
                }
            }
            is DeletePermissionAction.RequestLegacyWritePermission -> {
                legacyWritePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            is DeletePermissionAction.RequestSafWriteTree -> {
                safWriteDeleteLauncher.launch(action.initialTreeUri)
            }
            is DeletePermissionAction.LaunchMediaStoreDelete -> {
                mediaDeleteLauncher.launch(IntentSenderRequest.Builder(action.intentSender).build())
            }
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.openUri(uri, enterFullscreen = !usesDualPane) }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri -> if (treeUri != null) viewModel.addAuthorizedFolder(treeUri) }

    val importFontsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.importCustomFonts(uris) }

    val requestFullDeviceScan: () -> Unit = {
        if (DeviceDocumentScanner.needsLegacyReadPermission()) {
            legacyReadPermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else if (DeviceDocumentScanner.canUseAllFilesToggle()) {
            if (DeviceDocumentScanner.hasDeviceScanPermission(context)) {
                viewModel.rescanAllSources(silent = false)
            } else {
                val primary = DeviceDocumentScanner.buildAllFilesAccessIntent(context)
                runCatching { context.startActivity(primary) }.onFailure {
                    runCatching { context.startActivity(DeviceDocumentScanner.buildAllFilesAccessFallbackIntent()) }
                }
            }
        } else {
            openFolderLauncher.launch(DeviceDocumentScanner.buildInitialFolderTreeUri("Download"))
        }
    }

    val launchQuickFolder: (String) -> Unit = { folderName ->
        openFolderLauncher.launch(DeviceDocumentScanner.buildInitialFolderTreeUri(folderName))
    }

    // Launchers for all 17 offline tools
    val imagesToPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.convertImagesToPdf(uris)
    }
    val openPdfOnlyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openUri(uri, enterFullscreen = true)
    }
    val pdfToTxtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.extractPdfUriToTxt(uri)
    }
    val openExcelToCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.exportExcelUriToCsv(uri)
    }
    val mergePdfsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.mergeSelectedPdfs(uris)
    }
    val splitPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareSplitPdf(uri)
    }
    val rotatePdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareRotatePdf(uri)
    }
    val watermarkPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareWatermarkPdf(uri)
    }
    val pageNumPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.addPageNumbersToPdfUri(uri)
    }
    val compressPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.compressPdfUri(uri)
    }
    val protectPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareProtectPdf(uri)
    }
    val unlockPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.prepareUnlockPdf(uri)
    }
    val extractMediaLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.extractOfficeMediaUri(uri)
    }
    val printDocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.printUriDirectly(uri, context)
    }

    LaunchedEffect(state.errorMessage, state.statusMessage, state.readerStatusBanner) {
        val msg = state.errorMessage ?: state.statusMessage ?: state.readerStatusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearTransientMessages()
        }
    }

    if (!state.isPrefsLoaded && state.activeDocument == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep))),
            contentAlignment = Alignment.Center
        ) {
            DocConnectLogoImage(size = 88.dp, cornerRadius = 22.dp)
        }
    } else if (!state.onboardingCompleted && state.activeDocument == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = palette.bgPrimary
        ) { innerPadding ->
            OnboardingScreen(
                supportsFullDeviceScan = supportsFullDeviceScan,
                onRequestFullDeviceScan = requestFullDeviceScan,
                onQuickScanDownload = { launchQuickFolder("Download") },
                onQuickScanDocuments = { launchQuickFolder("Documents") },
                onPickSingleFile = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                onSkipToLibrary = viewModel::completeOnboarding,
                modifier = Modifier.padding(
                    start = innerPadding.calculateStartPadding(layoutDir),
                    end = innerPadding.calculateEndPadding(layoutDir),
                    bottom = innerPadding.calculateBottomPadding()
                )
            )
        }
    } else if ((state.activeDocument != null || state.isLoadingDocument) && (!usesDualPane || state.isReaderFullscreen)) {
        BackHandler {
            if (usesDualPane) viewModel.setReaderFullscreen(false) else viewModel.closeReader()
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = palette.bgPrimary
        ) { innerPadding ->
            ReaderScreen(
                state = state,
                ttsController = viewModel.ttsController,
                isTabletExpanded = layoutMode.isTablet,
                isTabletopPosture = isTabletop,
                showBackButton = true,
                onBack = {
                    if (usesDualPane && state.parentZipEntry == null) viewModel.setReaderFullscreen(false)
                    else viewModel.closeReader()
                },
                onTogglePin = { state.activeEntry?.let(viewModel::togglePin) },
                onToggleReadAloud = viewModel::toggleReadAloud,
                onSpeakFromCaret = viewModel::speakFromCaretText,
                onSpeakSelectedSnippet = viewModel::speakSelectedSnippet,
                onShareSelectedSnippet = viewModel::shareSelectedSnippet,
                onSearchPdf = viewModel::searchActivePdf,
                onJumpPdfPage = viewModel::requestJumpToPdfPage,
                onPdfJumpHandled = viewModel::clearPdfJumpRequest,
                onShareOriginal = viewModel::shareOriginalActiveDocument,
                onExportToTxt = viewModel::exportAndShareActiveAsTxt,
                onExportSheetCsv = viewModel::exportAndShareActiveSheetCsv,
                onExportPdfPagePng = viewModel::exportAndSharePdfPagePng,
                onPrintDocument = { viewModel.printActiveDocument(context) },
                onCanvasThemeChange = viewModel::setReaderCanvasTheme,
                onFontPresetChange = viewModel::setReaderFontPreset,
                onFontSizeChange = viewModel::setFontSizeSp,
                onPdfNightInvertChange = viewModel::setPdfNightInvert,
                onFreezeHeaderChange = viewModel::setFreezeHeaderRow,
                onFitWidthChange = viewModel::setFitWidthLocked,
                onReadingPointerStyleChange = viewModel::setReadingPointerStyle,
                onAutoScrollSpeedChange = viewModel::setAutoScrollSpeedLevel,
                onSelectSystemVoice = viewModel::selectSystemVoice,
                onTtsAutoDetectLanguageChange = viewModel::setTtsAutoDetectLanguage,
                onTtsSpeedChange = viewModel::setTtsSpeechRate,
                onTtsSleepTimerChange = viewModel::setTtsSleepTimerMinutes,
                onAddBookmark = viewModel::addOrToggleBookmark,
                onRemoveBookmark = viewModel::removeBookmark,
                onOpenXRay = viewModel::openActiveDocumentXRay,
                onDismissXRay = viewModel::dismissXRaySheet,
                onDismissTtsUnsupported = viewModel::dismissTtsUnsupportedNotice,
                onRenderPdfPage = viewModel::renderPdfPage,
                onProgressChange = viewModel::updateReadingProgress,
                onOpenZipEntry = viewModel::openZipNestedEntry,
                modifier = Modifier.padding(
                    start = innerPadding.calculateStartPadding(layoutDir),
                    end = innerPadding.calculateEndPadding(layoutDir),
                    bottom = innerPadding.calculateBottomPadding()
                )
            )
        }
    } else {
        val filteredDocs = remember(
            state.recentDocs,
            state.searchQuery,
            state.selectedFilter,
            state.pinnedOnly,
            state.sortOption,
            state.sortAscending
        ) {
            viewModel.filteredDocs()
        }

        val mainScaffold: @Composable () -> Unit = {
            Scaffold(
                modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = palette.bgPrimary,
                topBar = {
                    val headerTitle = when (state.selectedTab) {
                        MainTab.LIBRARY -> when {
                            state.pinnedOnly -> stringResource(R.string.filter_pinned)
                            state.selectedFilter == LibraryFilter.PDF -> "PDF"
                            state.selectedFilter == LibraryFilter.WORD -> "Word"
                            state.selectedFilter == LibraryFilter.EXCEL -> "Excel / CSV"
                            state.selectedFilter == LibraryFilter.SLIDES -> "Slide"
                            state.selectedFilter == LibraryFilter.OTHER -> stringResource(R.string.filter_other)
                            else -> stringResource(R.string.app_name)
                        }
                        MainTab.TOOLS -> stringResource(R.string.tools_title)
                        MainTab.GUIDE -> stringResource(R.string.guide_title)
                        MainTab.SETTINGS -> stringResource(R.string.nav_settings)
                    }
                    // Auto-hiding commercial gradient TopAppBar (slides away smoothly when scrolling!)
                    TopAppBar(
                        scrollBehavior = scrollBehavior,
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = palette.brandCobalt,
                            scrolledContainerColor = palette.brandDeep,
                            titleContentColor = Color.White,
                            navigationIconContentColor = Color.White,
                            actionIconContentColor = Color.White
                        ),
                        navigationIcon = {
                            if (!layoutMode.usesNavigationRail) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Icon(Icons.Outlined.Menu, contentDescription = stringResource(R.string.nav_menu))
                                }
                            }
                        },
                        title = {
                            Text(
                                text = headerTitle,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        actions = {
                            if (state.selectedTab == MainTab.LIBRARY) {
                                IconButton(
                                    onClick = { showLibrarySearch = !showLibrarySearch },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.search_documents_hint))
                                }
                                IconButton(
                                    onClick = {
                                        if (state.hasDeviceScanAccess || state.authorizedFolders.isNotEmpty()) {
                                            viewModel.rescanAllSources(silent = false)
                                        } else {
                                            requestFullDeviceScan()
                                        }
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.refresh_folders))
                                }
                            }
                        }
                    )
                },
                floatingActionButton = {
                    if (state.selectedTab == MainTab.LIBRARY) {
                        // Compact 48dp circular FAB (unobtrusive, keeps list rows visible)
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                            shape = CircleShape,
                            shadowElevation = 6.dp,
                            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                            color = Color.Transparent
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Brush.linearGradient(listOf(palette.brandBright, palette.brandCobalt))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.NoteAdd,
                                    contentDescription = stringResource(R.string.open_file),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val contentMod = Modifier.padding(innerPadding).fillMaxSize()
                when (state.selectedTab) {
                    MainTab.LIBRARY -> {
                        if (usesDualPane) {
                            // Tablet Landscape (35/65) OR Foldable Book (hinge-aware gap so text never crosses the fold!)
                            val hingeGap = if (layoutMode == DeviceLayoutMode.FOLDABLE_BOOK) hinge.hingeSizeDp.coerceAtLeast(12).dp else 1.dp
                            val listWeight = if (layoutMode == DeviceLayoutMode.FOLDABLE_BOOK) 0.48f else 0.36f
                            val detailWeight = 1f - listWeight

                            Row(modifier = contentMod) {
                                LibraryScreen(
                                    state = state,
                                    filteredDocs = filteredDocs,
                                    showSearchBar = showLibrarySearch,
                                    useTwoColumnGrid = false,
                                    supportsFullDeviceScan = supportsFullDeviceScan,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onCloseSearch = { showLibrarySearch = false },
                                    onClearFilter = { viewModel.updateFilter(LibraryFilter.ALL, pinnedOnly = false) },
                                    onSortChange = viewModel::updateSort,
                                    onOpenPicker = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                                    onRequestFullDeviceScan = requestFullDeviceScan,
                                    onQuickScanDownload = { launchQuickFolder("Download") },
                                    onQuickScanDocuments = { launchQuickFolder("Documents") },
                                    onSelectDoc = { doc -> viewModel.openEntry(doc, enterFullscreen = false) },
                                    onTogglePin = viewModel::togglePin,
                                    onShareDoc = viewModel::shareEntry,
                                    onRemoveDoc = viewModel::removeRecent,
                                    onDeleteDocFromDevice = viewModel::requestDeleteEntryFromDevice,
                                    onHideFolder = viewModel::hideFolderFromLibrary,
                                    onDeleteFolderDocsFromDevice = viewModel::requestDeleteFolderDocsFromDevice,
                                    modifier = Modifier.weight(listWeight).fillMaxHeight()
                                )
                                Box(
                                    modifier = Modifier
                                        .width(hingeGap)
                                        .fillMaxHeight()
                                        .background(palette.dividerSep)
                                )
                                Box(modifier = Modifier.weight(detailWeight).fillMaxHeight()) {
                                    ReaderScreen(
                                        state = state,
                                        ttsController = viewModel.ttsController,
                                        isTabletExpanded = false,
                                        isTabletopPosture = false,
                                        showBackButton = false,
                                        onBack = {},
                                        onTogglePin = { state.activeEntry?.let(viewModel::togglePin) },
                                        onToggleReadAloud = viewModel::toggleReadAloud,
                                        onSpeakFromCaret = viewModel::speakFromCaretText,
                                        onSpeakSelectedSnippet = viewModel::speakSelectedSnippet,
                                        onShareSelectedSnippet = viewModel::shareSelectedSnippet,
                                        onSearchPdf = viewModel::searchActivePdf,
                                        onJumpPdfPage = viewModel::requestJumpToPdfPage,
                                        onPdfJumpHandled = viewModel::clearPdfJumpRequest,
                                        onShareOriginal = viewModel::shareOriginalActiveDocument,
                                        onExportToTxt = viewModel::exportAndShareActiveAsTxt,
                                        onExportSheetCsv = viewModel::exportAndShareActiveSheetCsv,
                                        onExportPdfPagePng = viewModel::exportAndSharePdfPagePng,
                                        onPrintDocument = { viewModel.printActiveDocument(context) },
                                        onCanvasThemeChange = viewModel::setReaderCanvasTheme,
                                        onFontPresetChange = viewModel::setReaderFontPreset,
                                        onFontSizeChange = viewModel::setFontSizeSp,
                                        onPdfNightInvertChange = viewModel::setPdfNightInvert,
                                        onFreezeHeaderChange = viewModel::setFreezeHeaderRow,
                                        onFitWidthChange = viewModel::setFitWidthLocked,
                                        onReadingPointerStyleChange = viewModel::setReadingPointerStyle,
                                        onAutoScrollSpeedChange = viewModel::setAutoScrollSpeedLevel,
                                        onSelectSystemVoice = viewModel::selectSystemVoice,
                                        onTtsAutoDetectLanguageChange = viewModel::setTtsAutoDetectLanguage,
                                        onTtsSpeedChange = viewModel::setTtsSpeechRate,
                                        onTtsSleepTimerChange = viewModel::setTtsSleepTimerMinutes,
                                        onAddBookmark = viewModel::addOrToggleBookmark,
                                        onRemoveBookmark = viewModel::removeBookmark,
                                        onOpenXRay = viewModel::openActiveDocumentXRay,
                                        onDismissXRay = viewModel::dismissXRaySheet,
                                        onDismissTtsUnsupported = viewModel::dismissTtsUnsupportedNotice,
                                        onRenderPdfPage = viewModel::renderPdfPage,
                                        onProgressChange = viewModel::updateReadingProgress,
                                        onOpenZipEntry = viewModel::openZipNestedEntry
                                    )
                                    if (state.activeDocument != null) {
                                        Surface(
                                            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                                            shape = RoundedCornerShape(14.dp),
                                            color = palette.navSurface,
                                            border = BorderStroke(1.dp, palette.surfaceStroke)
                                        ) {
                                            IconButton(
                                                onClick = { viewModel.setReaderFullscreen(true) },
                                                modifier = Modifier.size(46.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.OpenInFull,
                                                    contentDescription = stringResource(R.string.expand_fullscreen),
                                                    tint = palette.brandCobalt
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            LibraryScreen(
                                state = state,
                                filteredDocs = filteredDocs,
                                showSearchBar = showLibrarySearch,
                                useTwoColumnGrid = layoutMode.usesTwoColumnGrid,
                                supportsFullDeviceScan = supportsFullDeviceScan,
                                onSearchChange = viewModel::updateSearchQuery,
                                onCloseSearch = { showLibrarySearch = false },
                                onClearFilter = { viewModel.updateFilter(LibraryFilter.ALL, pinnedOnly = false) },
                                onSortChange = viewModel::updateSort,
                                onOpenPicker = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                                onRequestFullDeviceScan = requestFullDeviceScan,
                                onQuickScanDownload = { launchQuickFolder("Download") },
                                onQuickScanDocuments = { launchQuickFolder("Documents") },
                                onSelectDoc = { doc -> viewModel.openEntry(doc, enterFullscreen = true) },
                                onTogglePin = viewModel::togglePin,
                                onShareDoc = viewModel::shareEntry,
                                onRemoveDoc = viewModel::removeRecent,
                                onDeleteDocFromDevice = viewModel::requestDeleteEntryFromDevice,
                                onHideFolder = viewModel::hideFolderFromLibrary,
                                onDeleteFolderDocsFromDevice = viewModel::requestDeleteFolderDocsFromDevice,
                                modifier = contentMod
                            )
                        }
                    }
                    MainTab.TOOLS -> {
                        ToolsHubScreen(
                            state = state,
                            layoutMode = layoutMode,
                            onImagesToPdfClick = { imagesToPdfLauncher.launch(arrayOf("image/*")) },
                            onOfficePdfPrintClick = { printDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                            onPdfOpenForPngClick = { openPdfOnlyLauncher.launch(arrayOf("application/pdf")) },
                            onPdfToTxtClick = { pdfToTxtLauncher.launch(arrayOf("application/pdf")) },
                            onExcelToCsvClick = { openExcelToCsvLauncher.launch(EXCEL_MIMES) },
                            onMergePdfsClick = { mergePdfsLauncher.launch(arrayOf("application/pdf")) },
                            onSplitPdfClick = { splitPdfLauncher.launch(arrayOf("application/pdf")) },
                            onRotatePdfClick = { rotatePdfLauncher.launch(arrayOf("application/pdf")) },
                            onWatermarkPdfClick = { watermarkPdfLauncher.launch(arrayOf("application/pdf")) },
                            onPageNumberPdfClick = { pageNumPdfLauncher.launch(arrayOf("application/pdf")) },
                            onCompressPdfClick = { compressPdfLauncher.launch(arrayOf("application/pdf")) },
                            onProtectPdfClick = { protectPdfLauncher.launch(arrayOf("application/pdf")) },
                            onUnlockPdfClick = { unlockPdfLauncher.launch(arrayOf("application/pdf")) },
                            onExtractOfficeImagesClick = { extractMediaLauncher.launch(OFFICE_MEDIA_MIMES) },
                            onExecuteSplit = viewModel::executeSplitPdf,
                            onDismissSplit = viewModel::dismissSplitDialog,
                            onExecuteRotate = viewModel::executeRotatePdf,
                            onDismissRotate = viewModel::dismissRotatePdf,
                            onExecuteWatermark = viewModel::executeWatermarkPdf,
                            onDismissWatermark = viewModel::dismissWatermarkPdf,
                            onExecuteProtect = viewModel::executeProtectPdf,
                            onDismissProtect = viewModel::dismissProtectPdf,
                            onExecuteUnlock = viewModel::executeUnlockPdf,
                            onDismissUnlock = viewModel::dismissUnlockPdf,
                            modifier = contentMod
                        )
                    }
                    MainTab.GUIDE -> {
                        GuideScreen(
                            state = state,
                            onAddFolder = { openFolderLauncher.launch(null) },
                            onRemoveFolder = viewModel::removeAuthorizedFolder,
                            modifier = contentMod
                        )
                    }
                    MainTab.SETTINGS -> {
                        SettingsScreen(
                            state = state,
                            ttsController = viewModel.ttsController,
                            onThemeModeChange = viewModel::setThemeMode,
                            onDynamicColorChange = viewModel::setDynamicColorEnabled,
                            onCanvasThemeChange = viewModel::setReaderCanvasTheme,
                            onFontPresetChange = viewModel::setReaderFontPreset,
                            onImportCustomFonts = { importFontsLauncher.launch(FONT_IMPORT_MIMES) },
                            onDeleteCustomFont = viewModel::deleteCustomFont,
                            onFontSizeChange = viewModel::setFontSizeSp,
                            onPdfNightInvertChange = viewModel::setPdfNightInvert,
                            onFreezeHeaderChange = viewModel::setFreezeHeaderRow,
                            onFitWidthDefaultChange = viewModel::setFitWidthLocked,
                            onReadingPointerStyleChange = viewModel::setReadingPointerStyle,
                            onAutoScrollSpeedChange = viewModel::setAutoScrollSpeedLevel,
                            onKeepScreenOnModeChange = viewModel::setKeepScreenOnMode,
                            onEnableMultiBookmarksChange = viewModel::setEnableMultiBookmarks,
                            onEnableSmartTextSelectionChange = viewModel::setEnableSmartTextSelection,
                            onEnableDocumentXRayChange = viewModel::setEnableDocumentXRay,
                            onTtsKaraokeChange = viewModel::setTtsKaraokeHighlight,
                            onTtsStrictScanChange = viewModel::setTtsStrictScanCheck,
                            onTtsAutoDetectLanguageChange = viewModel::setTtsAutoDetectLanguage,
                            onSelectSystemVoice = viewModel::selectSystemVoice,
                            onTtsSpeedChange = viewModel::setTtsSpeechRate,
                            onTtsSleepTimerChange = viewModel::setTtsSleepTimerMinutes,
                            onClearCache = viewModel::clearUnpinnedCache,
                            onCheckUpdates = { viewModel.checkUpdates(manual = true) },
                            modifier = contentMod
                        )
                    }
                }
            }
        }

        if (layoutMode.usesNavigationRail) {
            // Tablet Portrait & Tablet Landscape: Slim 72dp Deep-Navy Navigation Rail (+176dp more space!)
            Row(modifier = Modifier.fillMaxSize()) {
                TabletCompactNavRail(
                    state = state,
                    onSelectAll = {
                        viewModel.selectTab(MainTab.LIBRARY)
                        viewModel.updateFilter(LibraryFilter.ALL, pinnedOnly = false)
                    },
                    onSelectPinned = {
                        viewModel.selectTab(MainTab.LIBRARY)
                        viewModel.setPinnedOnly(true)
                    },
                    onSelectTab = viewModel::selectTab
                )
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    mainScaffold()
                }
            }
        } else {
            // Phone Portrait, Phone Landscape & Foldable: Clean Hamburger ModalNavigationDrawer (0px wasted!)
            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(288.dp),
                        drawerContainerColor = palette.surfaceLowest
                    ) {
                        DocDrawerContent(
                            state = state,
                            supportsFullDeviceScan = supportsFullDeviceScan,
                            onSelectAllDocs = {
                                viewModel.selectTab(MainTab.LIBRARY)
                                viewModel.updateFilter(LibraryFilter.ALL, pinnedOnly = false)
                                scope.launch { drawerState.close() }
                            },
                            onSelectPinned = {
                                viewModel.selectTab(MainTab.LIBRARY)
                                viewModel.setPinnedOnly(true)
                                scope.launch { drawerState.close() }
                            },
                            onSelectFilter = { filter ->
                                viewModel.selectTab(MainTab.LIBRARY)
                                viewModel.updateFilter(filter, pinnedOnly = false)
                                scope.launch { drawerState.close() }
                            },
                            onRequestFullScan = {
                                scope.launch { drawerState.close() }
                                requestFullDeviceScan()
                            },
                            onQuickFolder = { folder ->
                                scope.launch { drawerState.close() }
                                launchQuickFolder(folder)
                            },
                            onAddOtherFolder = {
                                scope.launch { drawerState.close() }
                                openFolderLauncher.launch(null)
                            },
                            onSelectTab = { tab ->
                                viewModel.selectTab(tab)
                                scope.launch { drawerState.close() }
                            },
                            onRestoreHidden = {
                                scope.launch { drawerState.close() }
                                viewModel.restoreHiddenItems()
                            }
                        )
                    }
                },
                content = mainScaffold
            )
        }
    }

    // Confirm Permanent Delete from Device Storage (with JIT Permission)
    state.pendingDeleteConfirm?.let { confirm ->
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteConfirm,
            title = { Text(stringResource(R.string.delete_confirm_title), fontWeight = FontWeight.ExtraBold) },
            text = {
                val msg = if (confirm.folderLabelIfBulk != null) {
                    stringResource(R.string.delete_confirm_folder_msg, confirm.entries.size, confirm.folderLabelIfBulk)
                } else {
                    stringResource(R.string.delete_confirm_file_msg, confirm.targetLabel)
                }
                Text(text = msg, fontSize = 13.5.sp)
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDeleteFromDevice,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48), contentColor = Color.White)
                ) {
                    Text(stringResource(R.string.delete_confirm_cta), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDeleteConfirm) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    // Offline Password-Protected PDF Prompt Dialog
    state.pendingPasswordRequest?.let { req ->
        val fileName = when (req) {
            is PendingPasswordRequest.FromUri -> req.fileName
            is PendingPasswordRequest.FromEntry -> req.entry.displayName
        }
        val wrongAttempt = when (req) {
            is PendingPasswordRequest.FromUri -> req.wrongAttempt
            is PendingPasswordRequest.FromEntry -> req.wrongAttempt
        }
        var passwordInput by remember(req) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = viewModel::dismissPasswordPrompt,
            title = { Text(stringResource(R.string.pdf_password_title), fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.pdf_password_desc, fileName), fontSize = 13.5.sp)
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        placeholder = { Text(stringResource(R.string.pdf_password_hint)) },
                        isError = wrongAttempt,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (wrongAttempt) {
                        Text(
                            text = stringResource(R.string.pdf_password_wrong),
                            color = palette.badgePdf,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.submitPdfPassword(passwordInput) }, enabled = passwordInput.isNotEmpty()) {
                    Text(stringResource(R.string.unlock_and_read))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPasswordPrompt) { Text(stringResource(R.string.close)) }
            }
        )
    }

    // GitHub Flavor Update Dialog (Connect Family Standard: concise notes + Update / Later only)
    state.pendingUpdateDialog?.let { release ->
        val conciseNotes = release.notes.ifBlank { stringResource(R.string.update_available_default_notes) }
        val summaryText = "${stringResource(R.string.update_version_compare, "v${BuildConfig.VERSION_NAME}", release.tagName)}\n\n$conciseNotes"
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            title = { Text(stringResource(R.string.update_available_title, release.tagName), fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    text = summaryText,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUpdateDialog()
                        val targetUrl = release.apkDownloadUrl ?: release.htmlUrl
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))) }
                    }
                ) { Text(stringResource(R.string.download_update)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                    Text(stringResource(R.string.skip_update))
                }
            }
        )
    }
}

@Composable
private fun TabletCompactNavRail(
    state: DocUiState,
    onSelectAll: () -> Unit,
    onSelectPinned: () -> Unit,
    onSelectTab: (MainTab) -> Unit
) {
    val palette = LocalBrandPalette.current
    Column(
        modifier = Modifier
            .width(72.dp)
            .fillMaxHeight()
            .background(Color(0xFF0B1938))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DocConnectLogoImage(size = 40.dp, cornerRadius = 11.dp)
        Spacer(modifier = Modifier.height(6.dp))
        RailIconTile(
            icon = Icons.Outlined.Folder,
            selected = state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly,
            accent = palette.brandBright,
            onClick = onSelectAll
        )
        RailIconTile(
            icon = Icons.Outlined.PushPin,
            selected = state.selectedTab == MainTab.LIBRARY && state.pinnedOnly,
            accent = Color(0xFFFF6B4A),
            onClick = onSelectPinned
        )
        RailIconTile(
            icon = Icons.Outlined.Build,
            selected = state.selectedTab == MainTab.TOOLS,
            accent = Color(0xFF10B981),
            onClick = { onSelectTab(MainTab.TOOLS) }
        )
        RailIconTile(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            selected = state.selectedTab == MainTab.GUIDE,
            accent = Color(0xFF8B5CF6),
            onClick = { onSelectTab(MainTab.GUIDE) }
        )
        Spacer(modifier = Modifier.weight(1f))
        RailIconTile(
            icon = Icons.Outlined.Settings,
            selected = state.selectedTab == MainTab.SETTINGS,
            accent = palette.brandSky,
            onClick = { onSelectTab(MainTab.SETTINGS) }
        )
    }
}

@Composable
private fun RailIconTile(
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.size(46.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent else Color.Transparent
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else Color(0xFF94A3B8),
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun DocDrawerContent(
    state: DocUiState,
    supportsFullDeviceScan: Boolean,
    onSelectAllDocs: () -> Unit,
    onSelectPinned: () -> Unit,
    onSelectFilter: (LibraryFilter) -> Unit,
    onRequestFullScan: () -> Unit,
    onQuickFolder: (String) -> Unit,
    onAddOtherFolder: () -> Unit,
    onSelectTab: (MainTab) -> Unit,
    onRestoreHidden: () -> Unit = {}
) {
    val palette = LocalBrandPalette.current
    val allCount = state.recentDocs.size
    val pinnedCount = state.recentDocs.count { it.isPinned }
    val pdfCount = state.recentDocs.count { TextNormalizeUtils.matchesFilter(it.format, LibraryFilter.PDF) }
    val wordCount = state.recentDocs.count { TextNormalizeUtils.matchesFilter(it.format, LibraryFilter.WORD) }
    val excelCount = state.recentDocs.count { TextNormalizeUtils.matchesFilter(it.format, LibraryFilter.EXCEL) }
    val slideCount = state.recentDocs.count { TextNormalizeUtils.matchesFilter(it.format, LibraryFilter.SLIDES) }
    val otherCount = state.recentDocs.count { TextNormalizeUtils.matchesFilter(it.format, LibraryFilter.OTHER) }

    val sourceBadge = when {
        state.hasDeviceScanAccess -> stringResource(R.string.source_full_device_on)
        state.authorizedFolders.isNotEmpty() -> stringResource(R.string.source_folder_count, state.authorizedFolders.size)
        else -> stringResource(R.string.source_none)
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)))
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DocConnectLogoImage(size = 46.dp, cornerRadius = 12.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.app_name), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                        Surface(shape = RoundedCornerShape(6.dp), color = Color.White.copy(alpha = 0.22f)) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(sourceBadge, color = Color.White.copy(alpha = 0.9f), fontSize = 11.5.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        DrawerRowItem(Icons.Outlined.Folder, stringResource(R.string.filter_all), "$allCount", state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.ALL, onSelectAllDocs)
        DrawerRowItem(Icons.Outlined.PushPin, stringResource(R.string.nav_pinned), "$pinnedCount", state.selectedTab == MainTab.LIBRARY && state.pinnedOnly, onSelectPinned)

        HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        DrawerRowItem(Icons.Outlined.PictureAsPdf, stringResource(R.string.filter_pdf), "$pdfCount", state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.PDF) { onSelectFilter(LibraryFilter.PDF) }
        DrawerRowItem(Icons.Outlined.Description, stringResource(R.string.filter_word), "$wordCount", state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.WORD) { onSelectFilter(LibraryFilter.WORD) }
        DrawerRowItem(Icons.Outlined.TableView, stringResource(R.string.filter_excel), "$excelCount", state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.EXCEL) { onSelectFilter(LibraryFilter.EXCEL) }
        DrawerRowItem(Icons.Outlined.Slideshow, stringResource(R.string.filter_slides), "$slideCount", state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.SLIDES) { onSelectFilter(LibraryFilter.SLIDES) }
        if (otherCount > 0) {
            DrawerRowItem(Icons.Outlined.Category, stringResource(R.string.filter_other), "$otherCount", state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.OTHER) { onSelectFilter(LibraryFilter.OTHER) }
        }

        HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        if (supportsFullDeviceScan) {
            DrawerRowItem(Icons.AutoMirrored.Outlined.ManageSearch, stringResource(R.string.scan_all_device_short), if (state.hasDeviceScanAccess) "✓" else "", false, onRequestFullScan)
        } else {
            DrawerRowItem(Icons.Outlined.CreateNewFolder, stringResource(R.string.quick_folder_download), "", false) { onQuickFolder("Download") }
            DrawerRowItem(Icons.Outlined.CreateNewFolder, stringResource(R.string.quick_folder_documents), "", false) { onQuickFolder("Documents") }
        }
        DrawerRowItem(Icons.Outlined.CreateNewFolder, stringResource(R.string.quick_folder_other), if (state.authorizedFolders.isNotEmpty()) "${state.authorizedFolders.size}" else "", false, onAddOtherFolder)

        HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        DrawerRowItem(Icons.Outlined.Build, stringResource(R.string.nav_tools), "", state.selectedTab == MainTab.TOOLS) { onSelectTab(MainTab.TOOLS) }
        DrawerRowItem(Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.nav_guide), "", state.selectedTab == MainTab.GUIDE) { onSelectTab(MainTab.GUIDE) }
        DrawerRowItem(Icons.Outlined.Settings, stringResource(R.string.nav_settings), "", state.selectedTab == MainTab.SETTINGS) { onSelectTab(MainTab.SETTINGS) }
        val hiddenCount = state.hiddenDocIds.size + state.hiddenFolderKeys.size
        if (hiddenCount > 0) {
            DrawerRowItem(Icons.Outlined.Visibility, stringResource(R.string.restore_hidden_items), "$hiddenCount", false, onRestoreHidden)
        }
    }
}

@Composable
private fun DrawerRowItem(
    icon: ImageVector,
    label: String,
    trailing: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    NavigationDrawerItem(
        icon = { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
        label = {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        badge = if (trailing.isNotBlank()) {
            {
                Text(
                    text = trailing,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) palette.brandCobalt else palette.textSecondary
                )
            }
        } else null,
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        colors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = palette.brandContainer,
            selectedIconColor = palette.brandCobalt,
            selectedTextColor = palette.brandCobalt,
            unselectedContainerColor = Color.Transparent,
            unselectedIconColor = palette.textSecondary,
            unselectedTextColor = palette.textPrimary
        ),
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 1.dp)
            .defaultMinSize(minHeight = 44.dp)
    )
}
