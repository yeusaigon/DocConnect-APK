package vn.connectopen.doc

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.launch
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
    val config = LocalConfiguration.current
    val layoutDir = LocalLayoutDirection.current
    val tier = ScreenWidthTier.fromWidthDp(config.screenWidthDp)
    val isExpanded = tier == ScreenWidthTier.EXPANDED
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()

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

    val imagesToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.convertImagesToPdf(uris)
        }
    }

    val mergePdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.mergeSelectedPdfs(uris)
        }
    }

    val splitPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.prepareSplitPdf(uri)
        }
    }

    val openPdfOnlyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openUri(uri, enterFullscreen = true)
        }
    }

    val openExcelToCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.convertExcelUri(uri, toCsv = true)
        }
    }

    val openExcelToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.convertExcelUri(uri, toCsv = false)
        }
    }

    val officeToPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.convertOfficeUriToPdf(uri)
        }
    }

    val pdfToTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.extractPdfUriToTxt(uri)
        }
    }

    val printDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.printUriDirectly(uri, context)
        }
    }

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
            DocConnectLogoImage(size = 84.dp, cornerRadius = 20.dp)
        }
    } else if (!state.onboardingCompleted && state.activeDocument == null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = palette.bgPrimary
        ) { innerPadding ->
            OnboardingScreen(
                onGrantFolderAccess = { openFolderLauncher.launch(null) },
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
        // 2. Fullscreen Reader Mode (Phone or Expanded Tablet Fullscreen)
        BackHandler {
            if (isExpanded) {
                viewModel.setReaderFullscreen(false)
            } else {
                viewModel.closeReader()
            }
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
                    if (isExpanded) viewModel.setReaderFullscreen(false)
                    else viewModel.closeReader()
                },
                onTogglePin = { state.activeEntry?.let(viewModel::togglePin) },
                onToggleReadAloud = viewModel::toggleReadAloud,
                onSearchPdf = viewModel::searchActivePdf,
                onJumpPdfPage = viewModel::requestJumpToPdfPage,
                onPdfJumpHandled = viewModel::clearPdfJumpRequest,
                onHideGestureHints = viewModel::hideGestureHints,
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
        // 3. Main 4-Tab Adaptive Shell (NavigationSuiteScaffold + ListDetailPaneScaffold)
        val filteredDocs = remember(state.recentDocs, state.searchQuery, state.selectedFilter) {
            viewModel.filteredDocs()
        }

        NavigationSuiteScaffold(
            navigationSuiteColors = NavigationSuiteDefaults.colors(
                navigationBarContainerColor = palette.navSurface,
                navigationRailContainerColor = palette.surfaceLowest,
                navigationDrawerContainerColor = palette.surfaceLowest
            ),
            navigationSuiteItems = {
                listOf(
                    Triple(MainTab.LIBRARY, R.string.nav_library, Icons.Rounded.Folder to Icons.Outlined.Folder),
                    Triple(MainTab.TOOLS, R.string.nav_tools, Icons.Rounded.Build to Icons.Outlined.Build),
                    Triple(MainTab.GUIDE, R.string.nav_guide, Icons.AutoMirrored.Rounded.Help to Icons.AutoMirrored.Outlined.HelpOutline),
                    Triple(MainTab.SETTINGS, R.string.nav_settings, Icons.Rounded.Settings to Icons.Outlined.Settings)
                ).forEach { (tab, labelRes, icons) ->
                    val selected = state.selectedTab == tab
                    item(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab) },
                        icon = {
                            Icon(
                                imageVector = if (selected) icons.first else icons.second,
                                contentDescription = stringResource(labelRes)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(labelRes),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        ) {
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
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = Color.Transparent,
                                titleContentColor = Color.White,
                                actionIconContentColor = Color.White
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    DocConnectLogoImage(size = 36.dp, cornerRadius = 10.dp)
                                    Column {
                                        Text(
                                            text = when (state.selectedTab) {
                                                MainTab.LIBRARY -> stringResource(R.string.app_name)
                                                MainTab.TOOLS -> stringResource(R.string.tools_title)
                                                MainTab.GUIDE -> stringResource(R.string.guide_title)
                                                MainTab.SETTINGS -> stringResource(R.string.nav_settings)
                                            },
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = if (isExpanded) {
                                                stringResource(R.string.tablet_workspace_subtitle)
                                            } else if (state.selectedTab == MainTab.LIBRARY) {
                                                stringResource(R.string.library_count_banner, state.recentDocs.size)
                                            } else {
                                                stringResource(R.string.app_tagline)
                                            },
                                            fontSize = 11.sp,
                                            color = Color.White.copy(alpha = 0.88f)
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (state.selectedTab == MainTab.LIBRARY) {
                                    if (state.authorizedFolders.isNotEmpty()) {
                                        IconButton(
                                            onClick = { viewModel.rescanAuthorizedFolders(silent = false) },
                                            modifier = Modifier.size(44.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = stringResource(R.string.refresh_folders)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.selectTab(MainTab.GUIDE) },
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                                            contentDescription = stringResource(R.string.nav_guide)
                                        )
                                    }
                                }
                                if (tier != ScreenWidthTier.COMPACT && state.selectedTab == MainTab.LIBRARY) {
                                    Button(
                                        onClick = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                                        modifier = Modifier
                                            .padding(end = 10.dp)
                                            .defaultMinSize(minHeight = 44.dp),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White,
                                            contentColor = palette.brandDeep
                                        )
                                    ) {
                                        Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                                        Spacer(modifier = Modifier.size(4.dp))
                                        Text(
                                            text = stringResource(R.string.open_file),
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                floatingActionButton = {
                    if (state.selectedTab == MainTab.LIBRARY && tier == ScreenWidthTier.COMPACT) {
                        ExtendedFloatingActionButton(
                            onClick = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                            containerColor = palette.brandCobalt,
                            contentColor = Color.White,
                            shape = RoundedCornerShape(18.dp),
                            icon = { Icon(imageVector = Icons.Outlined.Add, contentDescription = null) },
                            text = {
                                Text(
                                    text = stringResource(R.string.open_file),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        )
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
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onFilterChange = viewModel::updateFilter,
                                        onOpenPicker = { openDocLauncher.launch(SUPPORTED_DOC_MIMES) },
                                        onGrantFolder = { openFolderLauncher.launch(null) },
                                        onSelectDoc = { doc ->
                                            viewModel.openEntry(doc, enterFullscreen = !isExpanded)
                                            if (isExpanded) {
                                                scope.launch {
                                                    listDetailNavigator.navigateTo(ListDetailPaneScaffoldRole.Detail, doc.id)
                                                }
                                            }
                                        },
                                        onTogglePin = viewModel::togglePin,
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
                                            onHideGestureHints = viewModel::hideGestureHints,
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
    }

    // Password-Protected PDF Unlock Dialog (in-memory only, never persisted)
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
            title = {
                Text(
                    text = stringResource(R.string.pdf_password_title),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.pdf_password_desc, fileName),
                        fontSize = 13.5.sp
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = wrongAttempt,
                        label = { Text(text = stringResource(R.string.pdf_password_hint)) },
                        supportingText = if (wrongAttempt) {
                            { Text(text = stringResource(R.string.pdf_password_wrong)) }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.submitPdfPassword(passwordInput) },
                    enabled = passwordInput.isNotEmpty()
                ) {
                    Text(text = stringResource(R.string.unlock_and_read))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPasswordPrompt) {
                    Text(text = stringResource(R.string.close))
                }
            }
        )
    }

    // GitHub Release Update Dialog (only active on github flavor)
    state.pendingUpdateDialog?.let { release ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog(skipTag = false) },
            title = {
                Text(
                    text = stringResource(R.string.update_available_title, release.tagName),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Text(
                    text = release.notes.ifBlank { stringResource(R.string.update_available_default_notes) },
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = release.apkDownloadUrl ?: release.htmlUrl
                        viewModel.dismissUpdateDialog(skipTag = false)
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                ) {
                    Text(text = stringResource(R.string.download_update))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdateDialog(skipTag = true) }) {
                    Text(text = stringResource(R.string.skip_update))
                }
            }
        )
    }
}
