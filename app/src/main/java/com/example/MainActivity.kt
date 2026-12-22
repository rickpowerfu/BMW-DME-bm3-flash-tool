package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.EcuMapEntity
import com.example.protocol.ConnectionState
import com.example.protocol.TransferDirection
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DirectIpDialog
import com.example.ui.screens.DtcDialog
import com.example.ui.screens.EdiabasToolsScreen
import com.example.ui.screens.EsysPrepScreen
import com.example.ui.screens.FlashSheetModal
import com.example.ui.screens.HexViewerScreen
import com.example.ui.screens.IstaScreen
import com.example.ui.screens.LogsScreen
import com.example.ui.screens.MapDiffScreen
import com.example.ui.screens.MapsLibraryScreen
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.Tool32InpaScreen
import com.example.ui.state.AppTab
import com.example.ui.state.EsysPrepViewModel
import com.example.ui.state.FlasherViewModel
import com.example.ui.state.IstaViewModel
import com.example.ui.state.SecondaryScreen
import com.example.ui.state.Tool32InpaViewModel
import com.example.ui.theme.BimmerFlashTheme

class MainActivity : ComponentActivity() {
    private val viewModel: FlasherViewModel by viewModels()
    private val istaViewModel: IstaViewModel by viewModels()
    private val tool32InpaViewModel: Tool32InpaViewModel by viewModels()
    private val esysPrepViewModel: EsysPrepViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        viewModel.refreshBimmerUtilityStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val istaState by istaViewModel.uiState.collectAsStateWithLifecycle()
            val tool32State by tool32InpaViewModel.uiState.collectAsStateWithLifecycle()
            val esysState by esysPrepViewModel.uiState.collectAsStateWithLifecycle()
            val ethernetInfo by viewModel.ethernetInfo.collectAsStateWithLifecycle()
            val maps by viewModel.ecuMaps.collectAsStateWithLifecycle()
            val logs by viewModel.flashLogs.collectAsStateWithLifecycle()
            val profiles by viewModel.vehicleProfiles.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.transferProgress.isActive) {
                if (uiState.transferProgress.isActive) {
                    istaViewModel.enforceFlashSafetyLock()
                }
            }

            // Keep screen awake while actively reading/flashing an ECU
            DisposableEffect(uiState.keepScreenOn) {
                if (uiState.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
                onDispose {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            // Zero-permission SAF launchers for .bin import/export and CSV log export
            val importBinLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) viewModel.importMapUri(uri)
            }

            var pendingExportMap by remember { mutableStateOf<EcuMapEntity?>(null) }
            val exportBinLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream")
            ) { uri ->
                val target = pendingExportMap
                pendingExportMap = null
                if (uri != null && target != null) {
                    viewModel.exportMapToUri(target, uri)
                }
            }

            val exportCsvLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri != null) viewModel.exportLogsCsvToUri(uri)
            }

            // Zero-permission SAF launchers for E-Sys / PSdZData XML files
            var pendingXmlImportTarget by remember { mutableStateOf<String?>(null) }
            val importXmlLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val target = pendingXmlImportTarget
                pendingXmlImportTarget = null
                if (uri != null) {
                    when (target) {
                        "component" -> esysPrepViewModel.importComponentXml(uri)
                        "cvnpos" -> esysPrepViewModel.importCvnPosXml(uri)
                        "svt" -> esysPrepViewModel.importSvtIstXml(uri)
                    }
                }
            }

            var pendingXmlExportPayload by remember { mutableStateOf<Pair<String, String>?>(null) }
            val exportXmlLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/xml")
            ) { uri ->
                val payload = pendingXmlExportPayload
                pendingXmlExportPayload = null
                if (uri != null && payload != null) {
                    esysPrepViewModel.exportXmlToUri(payload.second, uri, payload.first)
                }
            }

            // Zero-permission SAF launchers for E-Sys / PSdZData XML files
            var pendingXmlImportTarget by remember { mutableStateOf<String?>(null) }
            val importXmlLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri ->
                val target = pendingXmlImportTarget
                pendingXmlImportTarget = null
                if (uri != null) {
                    when (target) {
                        "component" -> esysPrepViewModel.importComponentXml(uri)
                        "cvnpos" -> esysPrepViewModel.importCvnPosXml(uri)
                        "svt" -> esysPrepViewModel.importSvtIstXml(uri)
                    }
                }
            }

            var pendingXmlExportPayload by remember { mutableStateOf<Pair<String, String>?>(null) }
            val exportXmlLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/xml")
            ) { uri ->
                val payload = pendingXmlExportPayload
                pendingXmlExportPayload = null
                if (uri != null && payload != null) {
                    esysPrepViewModel.exportXmlToUri(payload.second, uri, payload.first)
                }
            }

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(uiState.snackbarMessage) {
                val msg = uiState.snackbarMessage ?: return@LaunchedEffect
                snackbarHostState.showSnackbar(msg)
                viewModel.consumeSnackbar()
            }

            BimmerFlashTheme(themeMode = uiState.themeMode) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail && uiState.secondaryScreen == null) {
                                BimmerNavigationBar(
                                    activeTab = uiState.activeTab,
                                    onSelectTab = viewModel::selectTab
                                )
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail && uiState.secondaryScreen == null) {
                                BimmerNavigationRail(
                                    activeTab = uiState.activeTab,
                                    onSelectTab = viewModel::selectTab
                                )
                            }

                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                when (val secondary = uiState.secondaryScreen) {
                                    is SecondaryScreen.HexViewer -> {
                                        HexViewerScreen(
                                            map = secondary.map,
                                            rows = uiState.hexRows,
                                            currentOffset = uiState.hexOffset,
                                            searchStatus = uiState.hexSearchStatus,
                                            onNavigateBack = { viewModel.navigateBack() },
                                            onJumpToOffset = { viewModel.loadHexPage(secondary.map.filePath, it) },
                                            onSearch = { viewModel.searchHex(secondary.map.filePath, it) }
                                        )
                                    }
                                    is SecondaryScreen.MapDiff -> {
                                        MapDiffScreen(
                                            baseMap = secondary.baseMap,
                                            compareMap = secondary.compareMap,
                                            diffResult = uiState.diffResult,
                                            isLoading = uiState.isDiffLoading,
                                            onNavigateBack = { viewModel.navigateBack() }
                                        )
                                    }
                                    SecondaryScreen.EdiabasTools -> {
                                        EdiabasToolsScreen(
                                            connectionState = uiState.connectionState,
                                            selectedProfile = uiState.selectedEdiabasProfile,
                                            isJobRunning = uiState.isEdiabasJobRunning,
                                            results = uiState.ediabasResults,
                                            liveSensors = uiState.liveSensors,
                                            isPollingSensors = uiState.isPollingSensors,
                                            onNavigateBack = { viewModel.navigateBack() },
                                            onSelectProfile = viewModel::selectEdiabasProfile,
                                            onRunJob = viewModel::runEdiabasJob,
                                            onTogglePolling = viewModel::toggleLiveSensorPolling,
                                            onClearResults = viewModel::clearEdiabasResults,
                                            onExitSimulation = viewModel::disconnect
                                        )
                                    }
                                    SecondaryScreen.IstaRemote -> {
                                        IstaScreen(
                                            uiState = istaState,
                                            isFlashActive = uiState.transferProgress.isActive,
                                            onNavigateBack = {
                                                istaViewModel.stopStream()
                                                viewModel.navigateBack()
                                            },
                                            onSelectSubTab = istaViewModel::selectSubTab,
                                            onReadState = istaViewModel::readState,
                                            onToggleRawHtml = istaViewModel::toggleRawHtml,
                                            onDiagnose = istaViewModel::runDiagnose,
                                            onCaptureScreenshot = istaViewModel::captureScreenshot,
                                            onToggleStream = istaViewModel::toggleStream,
                                            onLoadSessions = istaViewModel::loadSessions,
                                            onUpdateLogQuery = istaViewModel::updateLogQuery,
                                            onReadLog = istaViewModel::readLog,
                                            onUpdateControlFilter = istaViewModel::updateControlFilter,
                                            onLoadControls = istaViewModel::loadControls,
                                            onClickControl = { name -> istaViewModel.clickControl(name, uiState.transferProgress.isActive) },
                                            onCheckElevation = istaViewModel::checkOrSetElevation,
                                            onSendInputVerb = { verb, arg -> istaViewModel.sendInputVerb(verb, arg, uiState.transferProgress.isActive) },
                                            onToggleAllowInput = { allow -> istaViewModel.setAllowInput(allow, uiState.transferProgress.isActive) },
                                            onToggleSimMode = istaViewModel::setSimMode,
                                            onOpenConfig = { istaViewModel.setConfigDialogOpen(true) },
                                            onCloseConfig = { istaViewModel.setConfigDialogOpen(false) },
                                            onSaveConfig = istaViewModel::updateConfig,
                                            onCloseDiagnose = { istaViewModel.setDiagnoseDialogOpen(false) },
                                            onClearError = istaViewModel::clearError
                                        )
                                    }
                                    SecondaryScreen.Tool32Inpa -> {
                                        val isConn = uiState.connectionState is ConnectionState.Connected
                                        val isSim = (uiState.connectionState as? ConnectionState.Connected)?.isSimulated == true
                                        val flashActive = uiState.transferProgress.isActive
                                        Tool32InpaScreen(
                                            uiState = tool32State,
                                            connectionState = uiState.connectionState,
                                            isFlashActive = flashActive,
                                            onNavigateBack = {
                                                tool32InpaViewModel.stopAllBackground()
                                                viewModel.navigateBack()
                                            },
                                            onSelectTab = tool32InpaViewModel::selectTab,
                                            onSelectModule = tool32InpaViewModel::selectModule,
                                            onSelectCategory = tool32InpaViewModel::selectCategory,
                                            onUpdateSearch = tool32InpaViewModel::updateSearchQuery,
                                            onUpdateArgument = tool32InpaViewModel::updateArgumentInput,
                                            onUpdateCommandLine = tool32InpaViewModel::updateCommandLineInput,
                                            onRunJob = { job, arg ->
                                                tool32InpaViewModel.runJob(
                                                    job = job,
                                                    argOverride = arg,
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    isFlashActive = flashActive,
                                                    executeUds = viewModel::executeDiagnosticUds,
                                                    onLogEvent = viewModel::recordDiagnosticLog
                                                )
                                            },
                                            onRunCommandLine = {
                                                tool32InpaViewModel.runCommandLine(
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    isFlashActive = flashActive,
                                                    executeUds = viewModel::executeDiagnosticUds,
                                                    onLogEvent = viewModel::recordDiagnosticLog
                                                )
                                            },
                                            onRunQuickBatch = {
                                                tool32InpaViewModel.runQuickBatch(
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    isFlashActive = flashActive,
                                                    executeUds = viewModel::executeDiagnosticUds
                                                )
                                            },
                                            onClearResults = tool32InpaViewModel::clearResults,
                                            onRunInpaScan = {
                                                tool32InpaViewModel.runInpaFullScan(
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    executeUds = viewModel::executeDiagnosticUds,
                                                    onLogEvent = viewModel::recordDiagnosticLog
                                                )
                                            },
                                            onClearAllFaults = {
                                                tool32InpaViewModel.clearAllInpaFaults(
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    isFlashActive = flashActive,
                                                    executeUds = viewModel::executeDiagnosticUds,
                                                    onLogEvent = viewModel::recordDiagnosticLog
                                                )
                                            },
                                            onToggleLivePolling = {
                                                tool32InpaViewModel.toggleLivePolling(
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    executeUds = viewModel::executeDiagnosticUds
                                                )
                                            },
                                            onRunActuator = { test ->
                                                tool32InpaViewModel.runActuatorTest(
                                                    test = test,
                                                    isConnected = isConn,
                                                    isSimulated = isSim,
                                                    isFlashActive = flashActive,
                                                    executeUds = viewModel::executeDiagnosticUds,
                                                    onLogEvent = viewModel::recordDiagnosticLog
                                                )
                                            },
                                            onEnableSimulation = viewModel::enableSafetySimulation,
                                            onExitSimulation = viewModel::disconnect,
                                            onClearError = tool32InpaViewModel::clearError
                                        )
                                    }
                                    SecondaryScreen.EsysPrep -> {
                                        EsysPrepScreen(
                                            uiState = esysState,
                                            onNavigateBack = { viewModel.navigateBack() },
                                            onSelectTab = esysPrepViewModel::selectTab,
                                            onUpdateMapping = esysPrepViewModel::updateMapping,
                                            onImportComponentXml = {
                                                pendingXmlImportTarget = "component"
                                                importXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
                                            },
                                            onExportComponentXml = { xml ->
                                                pendingXmlExportPayload = "component_mapping_mod.xml" to xml
                                                exportXmlLauncher.launch("component_mapping_mod.xml")
                                            },
                                            onImportCvnPosXml = {
                                                pendingXmlImportTarget = "cvnpos"
                                                importXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
                                            },
                                            onExportCvnPosXml = { xml ->
                                                pendingXmlExportPayload = "cvnpos_mod.xml" to xml
                                                exportXmlLauncher.launch("cvnpos_mod.xml")
                                            },
                                            onImportSvtXml = {
                                                pendingXmlImportTarget = "svt"
                                                importXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*"))
                                            },
                                            onLoadSampleSvt = esysPrepViewModel::loadSampleSvt,
                                            onUpdateSvtTarget = esysPrepViewModel::updateSvtTarget,
                                            onTogglePatchClass = esysPrepViewModel::togglePatchClass,
                                            onPatchSvt = esysPrepViewModel::patchCurrentSvt,
                                            onExportSvtModXml = { xml ->
                                                pendingXmlExportPayload = "SVT_ist_mod.xml" to xml
                                                exportXmlLauncher.launch("SVT_ist_mod.xml")
                                            },
                                            onToggleChecklistStep = esysPrepViewModel::toggleChecklistStep,
                                            onNotify = esysPrepViewModel::notify,
                                            onClearStatus = esysPrepViewModel::clearStatus
                                        )
                                    }
                                    null -> {
                                        when (uiState.activeTab) {
                                            AppTab.DASHBOARD -> DashboardScreen(
                                                uiState = uiState,
                                                ethernetInfo = ethernetInfo,
                                                mapCount = maps.size,
                                                onScanEnet = viewModel::scanEnetGateways,
                                                onOpenDirectIp = { viewModel.setDirectIpDialogOpen(true) },
                                                onEnableSimulation = viewModel::enableSafetySimulation,
                                                onDisconnect = viewModel::disconnect,
                                                onOpenSettings = { viewModel.setSettingsOpen(true) },
                                                onOpenReadSheet = { viewModel.openFlashSheet(TransferDirection.READ) },
                                                onOpenWriteSheet = { viewModel.openFlashSheet(TransferDirection.WRITE) },
                                                onReadDtcs = viewModel::readDtcs,
                                                onResetEcu = viewModel::resetEcu,
                                                onRefreshEthernet = viewModel::refreshEthernetLink,
                                                onOpenBimmerUtility = viewModel::openBimmerUtility,
                                                onCopyEcuId = viewModel::copyEcuIdForCompanion,
                                                onOpenEdiabasTools = viewModel::openEdiabasTools,
                                                onOpenIstaRemote = viewModel::openIstaRemote,
                                                onOpenTool32Inpa = viewModel::openTool32Inpa,
                                                onOpenEsysPrep = viewModel::openEsysPrep
                                            )
                                            AppTab.MAPS -> MapsLibraryScreen(
                                                maps = maps,
                                                onImportBin = { importBinLauncher.launch(arrayOf("*/*")) },
                                                onExportBin = { map ->
                                                    pendingExportMap = map
                                                    exportBinLauncher.launch(map.name)
                                                },
                                                onInspectHex = viewModel::openHexViewer,
                                                onFlashMap = { map ->
                                                    viewModel.openFlashSheet(TransferDirection.WRITE, map)
                                                },
                                                onCompareMaps = viewModel::openMapDiff,
                                                onShareMap = viewModel::shareMap,
                                                onDeleteMap = viewModel::deleteMap
                                            )
                                            AppTab.CONSOLE -> ConsoleScreen(
                                                frames = uiState.consoleFrames,
                                                onSendRaw = viewModel::sendRawUdsCommand,
                                                onClearConsole = viewModel::clearConsole,
                                                onShowMessage = viewModel::notifyMessage
                                            )
                                            AppTab.LOGS -> LogsScreen(
                                                logs = logs,
                                                profiles = profiles,
                                                onExportCsv = {
                                                    exportCsvLauncher.launch("bimmerflash_logs.csv")
                                                },
                                                onClearLogs = viewModel::clearAllLogs
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Modals & Dialogs
                    if (uiState.isDirectIpDialogOpen) {
                        DirectIpDialog(
                            currentConfig = uiState.config,
                            onConnect = viewModel::connectToGateway,
                            onDismiss = { viewModel.setDirectIpDialogOpen(false) }
                        )
                    }

                    if (uiState.isDtcDialogOpen) {
                        DtcDialog(
                            dtcs = uiState.dtcs,
                            isLoading = uiState.isDtcLoading,
                            isSimulated = uiState.isSimModeEnabled,
                            onRefresh = viewModel::readDtcs,
                            onClearAll = viewModel::clearDtcs,
                            onDismiss = viewModel::closeDtcDialog
                        )
                    }

                    if (uiState.isSettingsOpen) {
                        SettingsDialog(
                            config = uiState.config,
                            themeMode = uiState.themeMode,
                            onUpdateConfig = viewModel::updateConfig,
                            onChangeTheme = viewModel::setThemeMode,
                            onDismiss = { viewModel.setSettingsOpen(false) }
                        )
                    }

                    if (uiState.isFlashSheetOpen) {
                        FlashSheetModal(
                            uiState = uiState,
                            maps = maps,
                            onSelectWriteMap = viewModel::selectWriteMap,
                            onStartRead = viewModel::startReadMap,
                            onStartWrite = viewModel::startWriteMap,
                            onAbort = viewModel::abortTransfer,
                            onDismiss = viewModel::closeFlashSheet
                        )
                    }
                }
            }
        }
    }
}

private fun tabIcons(tab: AppTab): Pair<ImageVector, ImageVector> = when (tab) {
    AppTab.DASHBOARD -> Icons.Filled.Speed to Icons.Outlined.Speed
    AppTab.MAPS -> Icons.Filled.FolderCopy to Icons.Outlined.FolderCopy
    AppTab.CONSOLE -> Icons.Filled.Terminal to Icons.Outlined.Terminal
    AppTab.LOGS -> Icons.Filled.History to Icons.Outlined.History
}

@Composable
private fun BimmerNavigationBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationBar(windowInsets = WindowInsets.navigationBars) {
        AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val (filled, outlined) = tabIcons(tab)
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(if (selected) filled else outlined, contentDescription = tab.label) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun BimmerNavigationRail(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationRail {
        AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val (filled, outlined) = tabIcons(tab)
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(if (selected) filled else outlined, contentDescription = tab.label) },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
            )
        }
    }
}
