package vn.connectopen.doc

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch
import vn.connectopen.doc.data.DeviceDocumentScanner
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.LibraryFilter
import vn.connectopen.doc.data.ScreenWidthTier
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
            DocConnectTheme(
                themeMode = state.themeMode,
                dynamicColorEnabled = state.dynamicColorEnabled
            ) {
                DocConnectAppShell(
                    viewModel = viewModel,
                    state = state
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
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
    "application/msword",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/vnd.ms-powerpoint",
    "text/*",
    "application/csv"
)

private val EXCEL_MIMES = arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "text/csv",
    "text/comma-separated-values",
    "application/csv"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun DocConnectAppShell(
    viewModel: DocViewModel,
    state: DocUiState
) {
    val palette = LocalBrandPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val config = LocalConfiguration.current
    val layoutDir = LocalLayoutDirection.current
    val tier = ScreenWidthTier.fromWidthDp(config.screenWidthDp)
    val isExpanded = tier == ScreenWidthTier.EXPANDED
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()

    var showLibrarySearch by rememberSaveable { mutableStateOf(false) }

    val supportsFullDeviceScan = remember {
        DeviceDocumentScanner.canUseAllFilesToggle() || DeviceDocumentScanner.needsLegacyReadPermission()
    }

    // Auto-scan the moment user grants All Files Access in Settings and returns to the app
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshDeviceScanPermission(autoScanIfNewlyGranted = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val legacyReadPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshDeviceScanPermission(autoScanIfNewlyGranted = true)
        if (granted) {
            viewModel.rescanAllSources(silent = false)
        }
    }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openUri(uri, enterFullscreen = !isExpanded)
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.addAuthorizedFolder(treeUri)
        }
    }

    val requestFullDeviceScan: () -> Unit = {
        if (DeviceDocumentScanner.needsLegacyReadPermission()) {
            legacyReadPermLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else if (DeviceDocumentScanner.canUseAllFilesToggle()) {
            if (DeviceDocumentScanner.hasDeviceScanPermission(context)) {
                viewModel.rescanAllSources(silent = false)
            } else {
                val primaryIntent = DeviceDocumentScanner.buildAllFilesAccessIntent(context)
                runCatching { context.startActivity(primaryIntent) }
                    .onFailure {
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

    val imagesToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.convertImagesToPdf(uris) }

    val mergePdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) viewModel.mergeSelectedPdfs(uris) }

    val splitPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.prepareSplitPdf(uri) }

    val openPdfOnlyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.openUri(uri, enterFullscreen = true) }

    val openExcelToCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.convertExcelUri(uri, toCsv = true) }

    val openExcelToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.convertExcelUri(uri, toCsv = false) }

    val officeToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.convertOfficeUriToPdf(uri) }

    val pdfToTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.extractPdfUriToTxt(uri) }

    val printDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) viewModel.printUriDirectly(uri, context) }

    LaunchedEffect(state.errorMessage, state.statusMessage) {
        val msg = state.errorMessage ?: state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearTransientMessages()
        }
    }

    if (!state.isPrefsLoaded && state.activeDocument == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
                    )
                ),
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
    } else if ((state.activeDocument != null || state.isLoadingDocument) && (!isExpanded || state.isReaderFullscreen)) {
        // Fullscreen Immersive Reader (Phone & Tablet Expanded)
        BackHandler {
            if (isExpanded) viewModel.setReaderFullscreen(false) else viewModel.closeReader()
        }
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = palette.bgPrimary
        ) { innerPadding ->
            ReaderScreen(
                state = state,
                ttsController = viewModel.ttsController,
                isTabletExpanded = isExpanded,
                showBackButton = true,
                onBack = {
                    if (isExpanded) viewModel.setReaderFullscreen(false) else viewModel.closeReader()
                },
                onTogglePin = { state.activeEntry?.let(viewModel::togglePin) },
                onToggleReadAloud = viewModel::toggleReadAloud,
                onSearchPdf = viewModel::searchActivePdf,
                onJumpPdfPage = viewModel::requestJumpToPdfPage,
                onPdfJumpHandled = viewModel::clearPdfJumpRequest,
                onShareOriginal = viewModel::shareOriginalActiveDocument,
                onConvertToPdf = viewModel::convertAndShareActiveAsPdf,
                onExportToTxt = viewModel::exportAndShareActiveAsTxt,
                onExportSheetCsv = viewModel::exportAndShareActiveSheetCsv,
                onExportPdfPagePng = viewModel::exportAndSharePdfPagePng,
                onPrintDocument = { viewModel.printActiveDocument(context) },
                onCanvasThemeChange = viewModel::setReaderCanvasTheme,
                onFontSizeChange = viewModel::setFontSizeSp,
                onPdfNightInvertChange = viewModel::setPdfNightInvert,
                onFreezeHeaderChange = viewModel::setFreezeHeaderRow,
                onFitWidthChange = viewModel::setFitWidthLocked,
                onRenderPdfPage = viewModel::renderPdfPage,
                onProgressChange = viewModel::updateReadingProgress,
                modifier = Modifier.padding(
                    start = innerPadding.calculateStartPadding(layoutDir),
                    end = innerPadding.calculateEndPadding(layoutDir),
                    bottom = innerPadding.calculateBottomPadding()
                )
            )
        }
    } else {
        // Hamburger Menu (≡) Drawer Architecture — maximizes vertical screen space on phones & tablets!
        val filteredDocs = remember(state.recentDocs, state.searchQuery, state.selectedFilter, state.pinnedOnly) {
            viewModel.filteredDocs()
        }

        val drawerContent: @Composable () -> Unit = {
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
                }
            )
        }

        val mainScaffoldContent: @Composable () -> Unit = {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = palette.bgPrimary,
                topBar = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
                                )
                            )
                    ) {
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
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                titleContentColor = Color.White,
                                navigationIconContentColor = Color.White,
                                actionIconContentColor = Color.White
                            ),
                            navigationIcon = {
                                if (!isExpanded) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Menu,
                                            contentDescription = stringResource(R.string.nav_menu)
                                        )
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
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Search,
                                            contentDescription = stringResource(R.string.search_documents_hint)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (state.hasDeviceScanAccess || state.authorizedFolders.isNotEmpty()) {
                                                viewModel.rescanAllSources(silent = false)
                                            } else {
                                                requestFullDeviceScan()
                                            }
                                        },
                                        modifier = Modifier.size(46.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = stringResource(R.string.refresh_folders)
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                floatingActionButton = {
                    if (state.selectedTab == MainTab.LIBRARY) {
                        FloatingActionButton(
                            onClick = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                            containerColor = palette.brandCobalt,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = stringResource(R.string.open_file)
                            )
                        }
                    }
                }
            ) { innerPadding ->
                val contentMod = Modifier.padding(innerPadding).fillMaxSize()
                when (state.selectedTab) {
                    MainTab.LIBRARY -> {
                        BackHandler(enabled = listDetailNavigator.canNavigateBack()) {
                            scope.launch { listDetailNavigator.navigateBack() }
                        }
                        ListDetailPaneScaffold(
                            directive = listDetailNavigator.scaffoldDirective,
                            value = listDetailNavigator.scaffoldValue,
                            modifier = contentMod,
                            listPane = {
                                AnimatedPane {
                                    LibraryScreen(
                                        state = state,
                                        filteredDocs = filteredDocs,
                                        showSearchBar = showLibrarySearch,
                                        supportsFullDeviceScan = supportsFullDeviceScan,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onCloseSearch = { showLibrarySearch = false },
                                        onFilterChange = { viewModel.updateFilter(it, pinnedOnly = false) },
                                        onOpenPicker = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                                        onRequestFullDeviceScan = requestFullDeviceScan,
                                        onQuickScanDownload = { launchQuickFolder("Download") },
                                        onQuickScanDocuments = { launchQuickFolder("Documents") },
                                        onSelectDoc = { doc ->
                                            viewModel.openEntry(doc, enterFullscreen = !isExpanded)
                                            if (isExpanded) {
                                                scope.launch {
                                                    listDetailNavigator.navigateTo(ListDetailPaneScaffoldRole.Detail, doc.id)
                                                }
                                            }
                                        },
                                        onTogglePin = viewModel::togglePin,
                                        onShareDoc = viewModel::shareEntry,
                                        onRemoveDoc = viewModel::removeRecent
                                    )
                                }
                            },
                            detailPane = {
                                AnimatedPane {
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        ReaderScreen(
                                            state = state,
                                            ttsController = viewModel.ttsController,
                                            isTabletExpanded = false,
                                            showBackButton = false,
                                            onBack = {},
                                            onTogglePin = { state.activeEntry?.let(viewModel::togglePin) },
                                            onToggleReadAloud = viewModel::toggleReadAloud,
                                            onSearchPdf = viewModel::searchActivePdf,
                                            onJumpPdfPage = viewModel::requestJumpToPdfPage,
                                            onPdfJumpHandled = viewModel::clearPdfJumpRequest,
                                            onShareOriginal = viewModel::shareOriginalActiveDocument,
                                            onConvertToPdf = viewModel::convertAndShareActiveAsPdf,
                                            onExportToTxt = viewModel::exportAndShareActiveAsTxt,
                                            onExportSheetCsv = viewModel::exportAndShareActiveSheetCsv,
                                            onExportPdfPagePng = viewModel::exportAndSharePdfPagePng,
                                            onPrintDocument = { viewModel.printActiveDocument(context) },
                                            onCanvasThemeChange = viewModel::setReaderCanvasTheme,
                                            onFontSizeChange = viewModel::setFontSizeSp,
                                            onPdfNightInvertChange = viewModel::setPdfNightInvert,
                                            onFreezeHeaderChange = viewModel::setFreezeHeaderRow,
                                            onFitWidthChange = viewModel::setFitWidthLocked,
                                            onRenderPdfPage = viewModel::renderPdfPage,
                                            onProgressChange = viewModel::updateReadingProgress
                                        )
                                        if (state.activeDocument != null && isExpanded) {
                                            Surface(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(16.dp),
                                                shape = RoundedCornerShape(14.dp),
                                                color = palette.navSurface,
                                                border = BorderStroke(1.dp, palette.surfaceStroke)
                                            ) {
                                                IconButton(
                                                    onClick = { viewModel.setReaderFullscreen(true) },
                                                    modifier = Modifier.size(48.dp)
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
                            }
                        )
                    }
                    MainTab.TOOLS -> {
                        ToolsHubScreen(
                            state = state,
                            onImagesToPdfClick = { imagesToPdfLauncher.launch(arrayOf("image/*")) },
                            onOfficeToPdfClick = { officeToPdfLauncher.launch(SUPPORTED_DOC_MIMES) },
                            onMergePdfsClick = { mergePdfsLauncher.launch(arrayOf("application/pdf")) },
                            onSplitPdfClick = { splitPdfLauncher.launch(arrayOf("application/pdf")) },
                            onPdfToTxtClick = { pdfToTxtLauncher.launch(arrayOf("application/pdf")) },
                            onPdfOpenForPngClick = { openPdfOnlyLauncher.launch(arrayOf("application/pdf")) },
                            onExcelToCsvClick = { openExcelToCsvLauncher.launch(EXCEL_MIMES) },
                            onExcelToPdfClick = { openExcelToPdfLauncher.launch(EXCEL_MIMES) },
                            onOpenForTtsClick = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                            onPrintFileClick = { printDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                            onExecuteSplit = viewModel::executeSplitPdf,
                            onDismissSplit = viewModel::dismissSplitDialog,
                            modifier = contentMod
                        )
                    }
                    MainTab.GUIDE -> {
                        GuideScreen(
                            state = state,
                            onAddFolder = { openFolderLauncher.launch(null) },
                            onRemoveFolder = viewModel::removeAuthorizedFolder,
                            onCheckUpdates = { viewModel.checkUpdates(manual = true) },
                            modifier = contentMod
                        )
                    }
                    MainTab.SETTINGS -> {
                        SettingsScreen(
                            state = state,
                            onThemeModeChange = viewModel::setThemeMode,
                            onDynamicColorChange = viewModel::setDynamicColorEnabled,
                            onCanvasThemeChange = viewModel::setReaderCanvasTheme,
                            onFontSizeChange = viewModel::setFontSizeSp,
                            onPdfNightInvertChange = viewModel::setPdfNightInvert,
                            onFreezeHeaderChange = viewModel::setFreezeHeaderRow,
                            onFitWidthDefaultChange = viewModel::setFitWidthLocked,
                            onClearCache = viewModel::clearUnpinnedCache,
                            onCheckUpdates = { viewModel.checkUpdates(manual = true) },
                            modifier = contentMod
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(248.dp),
                        drawerContainerColor = palette.surfaceLowest
                    ) {
                        drawerContent()
                    }
                },
                content = mainScaffoldContent
            )
        } else {
            BackHandler(enabled = drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(292.dp),
                        drawerContainerColor = palette.surfaceLowest
                    ) {
                        drawerContent()
                    }
                },
                content = mainScaffoldContent
            )
        }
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
                Button(
                    onClick = { viewModel.submitPdfPassword(passwordInput) },
                    enabled = passwordInput.isNotEmpty()
                ) {
                    Text(stringResource(R.string.unlock_and_read))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPasswordPrompt) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }

    // GitHub Flavor Update Dialog (never shown on Play flavor)
    state.pendingUpdateDialog?.let { release ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog(skipTag = false) },
            title = { Text(stringResource(R.string.update_available_title, release.tagName), fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    text = release.notes.ifBlank { stringResource(R.string.update_available_default_notes) },
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUpdateDialog(skipTag = false)
                        val targetUrl = release.apkDownloadUrl ?: release.htmlUrl
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        }
                    }
                ) {
                    Text(stringResource(R.string.download_update))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdateDialog(skipTag = true) }) {
                    Text(stringResource(R.string.skip_update))
                }
            }
        )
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
    onSelectTab: (MainTab) -> Unit
) {
    val palette = LocalBrandPalette.current
    val allCount = state.recentDocs.size
    val pinnedCount = state.recentDocs.count { it.isPinned }
    val pdfCount = state.recentDocs.count { it.format == DocFormat.PDF }
    val wordCount = state.recentDocs.count { it.format == DocFormat.DOCX }
    val excelCount = state.recentDocs.count { it.format == DocFormat.XLSX || it.format == DocFormat.CSV }
    val slideCount = state.recentDocs.count { it.format == DocFormat.PPTX }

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
        // Brand Header inside Hamburger Drawer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DocConnectLogoImage(size = 48.dp, cornerRadius = 13.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.White.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = sourceBadge,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        DrawerSectionTitle(stringResource(R.string.drawer_section_library))
        DrawerRowItem(
            icon = Icons.Outlined.Folder,
            label = stringResource(R.string.filter_all),
            trailing = allCount.toString(),
            selected = state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.ALL,
            onClick = onSelectAllDocs
        )
        DrawerRowItem(
            icon = Icons.Outlined.PushPin,
            label = stringResource(R.string.nav_pinned),
            trailing = pinnedCount.toString(),
            selected = state.selectedTab == MainTab.LIBRARY && state.pinnedOnly,
            onClick = onSelectPinned
        )

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(6.dp))

        DrawerSectionTitle(stringResource(R.string.drawer_section_formats))
        DrawerRowItem(
            icon = Icons.Outlined.PictureAsPdf,
            label = stringResource(R.string.filter_pdf),
            trailing = pdfCount.toString(),
            selected = state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.PDF,
            onClick = { onSelectFilter(LibraryFilter.PDF) }
        )
        DrawerRowItem(
            icon = Icons.Outlined.Description,
            label = stringResource(R.string.filter_word),
            trailing = wordCount.toString(),
            selected = state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.WORD,
            onClick = { onSelectFilter(LibraryFilter.WORD) }
        )
        DrawerRowItem(
            icon = Icons.Outlined.TableView,
            label = stringResource(R.string.filter_excel),
            trailing = excelCount.toString(),
            selected = state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.EXCEL,
            onClick = { onSelectFilter(LibraryFilter.EXCEL) }
        )
        DrawerRowItem(
            icon = Icons.Outlined.Slideshow,
            label = stringResource(R.string.filter_slides),
            trailing = slideCount.toString(),
            selected = state.selectedTab == MainTab.LIBRARY && !state.pinnedOnly && state.selectedFilter == LibraryFilter.SLIDES,
            onClick = { onSelectFilter(LibraryFilter.SLIDES) }
        )

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(6.dp))

        DrawerSectionTitle(stringResource(R.string.drawer_section_sources))
        if (supportsFullDeviceScan) {
            DrawerRowItem(
                icon = Icons.AutoMirrored.Outlined.ManageSearch,
                label = stringResource(R.string.scan_all_device_short),
                trailing = if (state.hasDeviceScanAccess) "✓" else "",
                selected = false,
                onClick = onRequestFullScan
            )
        } else {
            DrawerRowItem(
                icon = Icons.Outlined.CreateNewFolder,
                label = stringResource(R.string.quick_folder_download),
                trailing = "",
                selected = false,
                onClick = { onQuickFolder("Download") }
            )
            DrawerRowItem(
                icon = Icons.Outlined.CreateNewFolder,
                label = stringResource(R.string.quick_folder_documents),
                trailing = "",
                selected = false,
                onClick = { onQuickFolder("Documents") }
            )
        }
        DrawerRowItem(
            icon = Icons.Outlined.CreateNewFolder,
            label = stringResource(R.string.quick_folder_other),
            trailing = if (state.authorizedFolders.isNotEmpty()) "${state.authorizedFolders.size}" else "",
            selected = false,
            onClick = onAddOtherFolder
        )

        Spacer(modifier = Modifier.height(6.dp))
        HorizontalDivider(color = palette.dividerSep, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(modifier = Modifier.height(6.dp))

        DrawerSectionTitle(stringResource(R.string.drawer_section_tools))
        DrawerRowItem(
            icon = Icons.Outlined.Build,
            label = stringResource(R.string.nav_tools),
            trailing = "",
            selected = state.selectedTab == MainTab.TOOLS,
            onClick = { onSelectTab(MainTab.TOOLS) }
        )
        DrawerRowItem(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            label = stringResource(R.string.nav_guide),
            trailing = "",
            selected = state.selectedTab == MainTab.GUIDE,
            onClick = { onSelectTab(MainTab.GUIDE) }
        )
        DrawerRowItem(
            icon = Icons.Outlined.Settings,
            label = stringResource(R.string.nav_settings),
            trailing = "",
            selected = state.selectedTab == MainTab.SETTINGS,
            onClick = { onSelectTab(MainTab.SETTINGS) }
        )
    }
}

@Composable
private fun DrawerSectionTitle(text: String) {
    val palette = LocalBrandPalette.current
    Text(
        text = text.uppercase(),
        color = palette.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
    )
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
        icon = { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(21.dp)) },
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
        shape = RoundedCornerShape(14.dp),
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
            .defaultMinSize(minHeight = 46.dp)
    )
}
