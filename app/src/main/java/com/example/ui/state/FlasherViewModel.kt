package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.BimmerRepository
import com.example.data.local.EcuMapEntity
import com.example.data.local.FlashLogEntity
import com.example.data.local.VehicleProfileEntity
import com.example.data.map.DiffResult
import com.example.data.map.HexRow
import com.example.data.map.MapFileManager
import com.example.integration.BimmerUtilityBridge
import com.example.integration.BimmerUtilityStatus
import com.example.protocol.ConnectionState
import com.example.protocol.ConsoleFrame
import com.example.protocol.DiscoveredGateway
import com.example.protocol.DtcFault
import com.example.protocol.EcuInfo
import com.example.protocol.EdiabasCatalog
import com.example.protocol.EdiabasDmeProfile
import com.example.protocol.EdiabasJob
import com.example.protocol.EdiabasJobResult
import com.example.protocol.EnetConfig
import com.example.protocol.LiveSensorSnapshot
import com.example.protocol.EnetProtocol
import com.example.protocol.EnetTransport
import com.example.protocol.EthernetInterfaceInfo
import com.example.protocol.FrameDirection
import com.example.protocol.HsfzCodec
import com.example.protocol.SafetySimulator
import com.example.protocol.TransferDirection
import com.example.protocol.TransferPhase
import com.example.protocol.TransferProgress
import com.example.protocol.UdsDmeClient
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class AppTab(val label: String) {
    DASHBOARD("DME"),
    MAPS("Maps"),
    CONSOLE("Console"),
    LOGS("Logs")
}

sealed interface SecondaryScreen {
    data class HexViewer(val map: EcuMapEntity) : SecondaryScreen
    data class MapDiff(val baseMap: EcuMapEntity, val compareMap: EcuMapEntity) : SecondaryScreen
    data object EdiabasTools : SecondaryScreen
    data object IstaRemote : SecondaryScreen
    data object Tool32Inpa : SecondaryScreen
    data object EsysPrep : SecondaryScreen
}

data class FlasherUiState(
    val activeTab: AppTab = AppTab.DASHBOARD,
    val secondaryScreen: SecondaryScreen? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val config: EnetConfig = EnetConfig(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val discoveredGateways: List<DiscoveredGateway> = emptyList(),
    val ecuInfo: EcuInfo = EcuInfo(),
    val dtcs: List<DtcFault> = emptyList(),
    val isDtcDialogOpen: Boolean = false,
    val isDtcLoading: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isDirectIpDialogOpen: Boolean = false,
    val isFlashSheetOpen: Boolean = false,
    val flashSheetMode: TransferDirection = TransferDirection.READ,
    val selectedWriteMap: EcuMapEntity? = null,
    val hasStockBackupForVin: Boolean = false,
    val transferProgress: TransferProgress = TransferProgress(),
    val consoleFrames: List<ConsoleFrame> = emptyList(),
    val snackbarMessage: String? = null,
    val isSimModeEnabled: Boolean = false,
    // Hex viewer state
    val hexRows: List<HexRow> = emptyList(),
    val hexOffset: Long = 0L,
    val hexSearchStatus: String? = null,
    // Diff state
    val diffResult: DiffResult? = null,
    val isDiffLoading: Boolean = false,
    // Keep screen on during active transfer
    val keepScreenOn: Boolean = false,
    // BimmerUtility companion app status (com.BimmerUtility)
    val bimmerUtilityStatus: BimmerUtilityStatus = BimmerUtilityStatus(),
    // DME EDIABAS Tools state
    val selectedEdiabasProfile: EdiabasDmeProfile = EdiabasDmeProfile.MG1CS003,
    val ediabasResults: List<EdiabasJobResult> = emptyList(),
    val isEdiabasJobRunning: Boolean = false,
    val liveSensors: LiveSensorSnapshot = LiveSensorSnapshot(),
    val isPollingSensors: Boolean = false
)

class FlasherViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    private val repository = BimmerRepository(database)
    private val fileManager = MapFileManager(application)
    private val transport = EnetTransport(application)
    private val frameIdGen = AtomicLong(1L)

    private val _uiState = MutableStateFlow(FlasherUiState())
    val uiState: StateFlow<FlasherUiState> = _uiState.asStateFlow()

    val ethernetInfo: StateFlow<EthernetInterfaceInfo> = transport.interfaceInfo

    val ecuMaps: StateFlow<List<EcuMapEntity>> = repository.maps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashLogs: StateFlow<List<FlashLogEntity>> = repository.logs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vehicleProfiles: StateFlow<List<VehicleProfileEntity>> = repository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val udsClient = UdsDmeClient(transport, ::appendFrame)
    private val simulator = SafetySimulator(::appendFrame)

    private var transferJob: Job? = null
    private var sensorPollingJob: Job? = null

    init {
        transport.startMonitoring()
        refreshBimmerUtilityStatus()
        appendFrame(
            FrameDirection.INFO,
            "SYS",
            "READY",
            "BimmerFlash ENET engine initialized (HSFZ TCP 6801 / DoIP TCP 13400)"
        )
    }

    fun refreshBimmerUtilityStatus() {
        val status = BimmerUtilityBridge.inspectStatus(getApplication())
        _uiState.update { it.copy(bimmerUtilityStatus = status) }
    }

    fun openBimmerUtility() {
        val conn = _uiState.value.connectionState
        if (conn is ConnectionState.Connected && !conn.isSimulated) {
            disconnect()
            appendFrame(
                FrameDirection.INFO,
                "IPC",
                BimmerUtilityBridge.PACKAGE_NAME,
                "Released live ENET socket before switching to BimmerUtility"
            )
        }
        val result = BimmerUtilityBridge.launchAppOrStore(getApplication())
        result.onSuccess { msg ->
            appendFrame(FrameDirection.INFO, "IPC", BimmerUtilityBridge.PACKAGE_NAME, msg)
            showSnackbar(msg)
        }.onFailure { err ->
            showSnackbar("Could not open BimmerUtility: ${err.message}")
        }
    }

    fun copyEcuIdForCompanion() {
        val msg = BimmerUtilityBridge.copyVehicleSummary(getApplication(), _uiState.value.ecuInfo)
        showSnackbar(msg)
    }

    fun shareMap(map: EcuMapEntity) {
        val result = BimmerUtilityBridge.shareMapBinary(getApplication(), map)
        result.onSuccess { showSnackbar(it) }
            .onFailure { showSnackbar("Share failed: ${it.message}") }
    }

    override fun onCleared() {
        super.onCleared()
        transferJob?.cancel()
        sensorPollingJob?.cancel()
        transport.disconnect()
        transport.stopMonitoring()
    }

    fun selectTab(tab: AppTab) {
        stopLiveSensorPolling()
        _uiState.update { it.copy(activeTab = tab, secondaryScreen = null) }
    }

    fun navigateBack(): Boolean {
        return if (_uiState.value.secondaryScreen != null) {
            stopLiveSensorPolling()
            _uiState.update { it.copy(secondaryScreen = null, hexSearchStatus = null, diffResult = null) }
            true
        } else {
            false
        }
    }

    fun openEdiabasTools() {
        _uiState.update { it.copy(secondaryScreen = SecondaryScreen.EdiabasTools) }
    }

    fun openIstaRemote() {
        _uiState.update { it.copy(secondaryScreen = SecondaryScreen.IstaRemote) }
    }

    fun openTool32Inpa() {
        _uiState.update { it.copy(secondaryScreen = SecondaryScreen.Tool32Inpa) }
    }

    fun openEsysPrep() {
        _uiState.update { it.copy(secondaryScreen = SecondaryScreen.EsysPrep) }
    }

    suspend fun executeDiagnosticUds(targetAddress: Int, request: ByteArray, label: String): ByteArray {
        val cfg = _uiState.value.config.copy(targetAddress = targetAddress)
        appendFrame(
            FrameDirection.TX,
            "DIAG-0x${String.format("%02X", targetAddress)}",
            HsfzCodec.toHexString(request, 20),
            label
        )
        return udsClient.sendRaw(cfg, request)
    }

    fun recordDiagnosticLog(opType: String, itemName: String, summary: String, isError: Boolean) {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: return
        viewModelScope.launch {
            repository.insertLog(
                FlashLogEntity(
                    operationType = opType,
                    mapName = itemName,
                    vin = _uiState.value.ecuInfo.vin,
                    dmeFamily = _uiState.value.ecuInfo.dmeFamily,
                    gatewayIp = conn.gatewayIp,
                    protocol = conn.protocol.name,
                    durationMs = 0L,
                    bytesTransferred = 0L,
                    status = if (isError) "FAILED" else "SUCCESS",
                    isSimulated = conn.isSimulated,
                    summary = summary
                )
            )
        }
    }

    fun openTool32Inpa() {
        _uiState.update { it.copy(secondaryScreen = SecondaryScreen.Tool32Inpa) }
    }

    fun openEsysPrep() {
        _uiState.update { it.copy(secondaryScreen = SecondaryScreen.EsysPrep) }
    }

    suspend fun executeDiagnosticUds(targetAddress: Int, request: ByteArray, label: String): ByteArray {
        val cfg = _uiState.value.config.copy(targetAddress = targetAddress)
        appendFrame(
            FrameDirection.TX,
            "DIAG-0x${String.format("%02X", targetAddress)}",
            HsfzCodec.toHexString(request, 20),
            label
        )
        return udsClient.sendRaw(cfg, request)
    }

    fun recordDiagnosticLog(opType: String, itemName: String, summary: String, isError: Boolean) {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: return
        viewModelScope.launch {
            repository.insertLog(
                FlashLogEntity(
                    operationType = opType,
                    mapName = itemName,
                    vin = _uiState.value.ecuInfo.vin,
                    dmeFamily = _uiState.value.ecuInfo.dmeFamily,
                    gatewayIp = conn.gatewayIp,
                    protocol = conn.protocol.name,
                    durationMs = 0L,
                    bytesTransferred = 0L,
                    status = if (isError) "FAILED" else "SUCCESS",
                    isSimulated = conn.isSimulated,
                    summary = summary
                )
            )
        }
    }

    fun selectEdiabasProfile(profile: EdiabasDmeProfile) {
        _uiState.update { it.copy(selectedEdiabasProfile = profile) }
    }

    fun clearEdiabasResults() {
        _uiState.update { it.copy(ediabasResults = emptyList()) }
    }

    fun runEdiabasJob(job: EdiabasJob) {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: run {
            showSnackbar("Connect to ENET or enable Safety Simulation Mode first.")
            return
        }
        val sgbd = _uiState.value.selectedEdiabasProfile.sgbd
        viewModelScope.launch {
            _uiState.update { it.copy(isEdiabasJobRunning = true) }
            val startMs = System.currentTimeMillis()
            try {
                val resp = if (conn.isSimulated) {
                    appendFrame(FrameDirection.TX, "SIM-EDIABAS", HsfzCodec.toHexString(job.udsRequest, 16), "${job.jobName} ($sgbd) [SIM]")
                    delay(140)
                    val simBytes = EdiabasCatalog.simulateJobResponse(job)
                    appendFrame(FrameDirection.RX, "SIM-EDIABAS", HsfzCodec.toHexString(simBytes, 24), "${job.jobName} response [SIM]")
                    simBytes
                } else {
                    udsClient.sendRaw(_uiState.value.config, job.udsRequest)
                }
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                val decoded = EdiabasCatalog.decodeResponse(job, sgbd, resp, latency, conn.isSimulated)
                _uiState.update { state ->
                    state.copy(
                        isEdiabasJobRunning = false,
                        ediabasResults = (listOf(decoded) + state.ediabasResults).take(20)
                    )
                }
                if (job.isDestructive || job.jobName == "FS_LESEN" || job.jobName == "FS_LOESCHEN") {
                    repository.insertLog(
                        FlashLogEntity(
                            operationType = "EDIABAS",
                            mapName = job.jobName,
                            vin = _uiState.value.ecuInfo.vin,
                            dmeFamily = sgbd,
                            gatewayIp = conn.gatewayIp,
                            protocol = conn.protocol.name,
                            durationMs = latency,
                            bytesTransferred = 0L,
                            status = if (decoded.isError) "FAILED" else "SUCCESS",
                            isSimulated = conn.isSimulated,
                            summary = "${job.jobName}: ${decoded.jobStatus}"
                        )
                    )
                }
                showSnackbar(
                    if (decoded.isError) "${job.jobName}: ${decoded.jobStatus}"
                    else "${job.jobName} OK (${latency} ms)"
                )
            } catch (e: Exception) {
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                val errResult = EdiabasJobResult(
                    jobName = job.jobName,
                    sgbd = sgbd,
                    jobStatus = "ERROR_IO",
                    latencyMs = latency,
                    txHex = HsfzCodec.toHexString(job.udsRequest, 16),
                    rxHex = "—",
                    fields = listOf("ERROR" to (e.message ?: "Request failed")),
                    isSimulated = conn.isSimulated,
                    isError = true
                )
                _uiState.update { state ->
                    state.copy(
                        isEdiabasJobRunning = false,
                        ediabasResults = (listOf(errResult) + state.ediabasResults).take(20),
                        snackbarMessage = "${job.jobName} failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun toggleLiveSensorPolling() {
        if (_uiState.value.isPollingSensors) {
            stopLiveSensorPolling()
            return
        }
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: run {
            showSnackbar("Connect to ENET or enable Safety Simulation Mode first.")
            return
        }
        sensorPollingJob?.cancel()
        _uiState.update { it.copy(isPollingSensors = true) }
        sensorPollingJob = viewModelScope.launch {
            var tick = 0L
            while (isActive) {
                if (conn.isSimulated) {
                    val snap = EdiabasCatalog.simulateLiveSnapshot(tick++)
                    _uiState.update { it.copy(liveSensors = snap) }
                    delay(650)
                } else {
                    val cfg = _uiState.value.config
                    var rpm: Double? = null
                    var ect: Double? = null
                    var iat: Double? = null
                    var mapKpa: Double? = null
                    var throttle: Double? = null
                    var load: Double? = null
                    var voltage: Double? = null
                    var ign: Double? = null
                    var rail: Double? = null
                    for ((key, req) in EdiabasCatalog.liveSensorPids) {
                        if (!isActive) break
                        val resp = runCatching { udsClient.sendRaw(cfg, req) }.getOrNull() ?: continue
                        when (key) {
                            "rpm" -> rpm = EdiabasCatalog.parseTwoByteUnsigned(resp)?.div(4.0)
                            "coolant" -> ect = EdiabasCatalog.parseOneByteUnsigned(resp)?.minus(40)?.toDouble()
                            "iat" -> iat = EdiabasCatalog.parseOneByteUnsigned(resp)?.minus(40)?.toDouble()
                            "boost" -> mapKpa = EdiabasCatalog.parseOneByteUnsigned(resp)?.toDouble()
                            "throttle" -> throttle = EdiabasCatalog.parseOneByteUnsigned(resp)?.let { it * 100.0 / 255.0 }
                            "load" -> load = EdiabasCatalog.parseOneByteUnsigned(resp)?.let { it * 100.0 / 255.0 }
                            "voltage" -> voltage = EdiabasCatalog.parseTwoByteUnsigned(resp)?.div(1000.0)
                            "ign" -> ign = EdiabasCatalog.parseOneByteUnsigned(resp)?.let { it / 2.0 - 64.0 }
                            "rail" -> rail = EdiabasCatalog.parseTwoByteUnsigned(resp)?.times(10.0)
                        }
                    }
                    _uiState.update {
                        it.copy(
                            liveSensors = LiveSensorSnapshot(
                                rpm = rpm,
                                coolantTempC = ect,
                                intakeTempC = iat,
                                boostKpa = mapKpa,
                                throttlePct = throttle,
                                engineLoadPct = load,
                                batteryVoltageV = voltage,
                                ignitionDeg = ign,
                                railPressureKpa = rail,
                                timestampMs = System.currentTimeMillis(),
                                isSimulated = false
                            )
                        )
                    }
                    delay(750)
                }
            }
        }
    }

    private fun stopLiveSensorPolling() {
        sensorPollingJob?.cancel()
        sensorPollingJob = null
        _uiState.update { it.copy(isPollingSensors = false) }
    }

    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun updateConfig(newConfig: EnetConfig) {
        _uiState.update { it.copy(config = newConfig) }
        appendFrame(
            FrameDirection.INFO,
            newConfig.protocol.name,
            "${newConfig.gatewayIp}:${newConfig.port}",
            "Config updated (Tester 0x${newConfig.testerAddress.toString(16).uppercase()} → Target 0x${newConfig.targetAddress.toString(16).uppercase()}, Block ${newConfig.blockSizeBytes}B)"
        )
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = open) }
    }

    fun setDirectIpDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isDirectIpDialogOpen = open) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun notifyMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    private fun showSnackbar(msg: String) = notifyMessage(msg)

    private fun appendFrame(
        direction: FrameDirection,
        protocolTag: String,
        hexPayload: String,
        annotation: String
    ) {
        val frame = ConsoleFrame(
            id = frameIdGen.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            direction = direction,
            protocolTag = protocolTag,
            hexPayload = hexPayload,
            annotation = annotation
        )
        _uiState.update { state ->
            val updated = (state.consoleFrames + frame).takeLast(300)
            state.copy(consoleFrames = updated)
        }
    }

    fun clearConsole() {
        _uiState.update { it.copy(consoleFrames = emptyList()) }
    }

    fun refreshEthernetLink() {
        val info = transport.refreshInterfaceInfo()
        appendFrame(
            FrameDirection.INFO,
            "ETH",
            info.localIp,
            if (info.isEthernetAvailable) "Interface ${info.interfaceName} active" else "No Ethernet/ENET adapter detected"
        )
    }

    fun scanEnetGateways() {
        if (_uiState.value.connectionState is ConnectionState.Scanning) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.Scanning("Broadcasting ZGW (UDP 6811) & DoIP (UDP 13400)…"),
                    discoveredGateways = emptyList()
                )
            }
            appendFrame(FrameDirection.TX, "UDP", "00 00 00 00 00 11", "ZGW Discovery broadcast (port 6811)")
            appendFrame(FrameDirection.TX, "UDP", "02 FD 00 01 00 00 00 00", "DoIP Vehicle ID broadcast (port 13400)")

            val found = transport.discoverGateways(timeoutMs = 2400)
            if (found.isEmpty()) {
                appendFrame(FrameDirection.INFO, "UDP", "0 FOUND", "No BMW gateway responded on local LAN")
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Disconnected,
                        discoveredGateways = emptyList(),
                        snackbarMessage = "No ENET gateway detected. Check cable, ignition KL15, or use Direct IP / Safety Simulation."
                    )
                }
            } else {
                appendFrame(
                    FrameDirection.RX,
                    "UDP",
                    "${found.size} GATEWAY(S)",
                    "Found ${found.joinToString { it.ipAddress }}"
                )
                val first = found.first()
                _uiState.update {
                    it.copy(
                        discoveredGateways = found,
                        config = it.config.copy(
                            gatewayIp = first.ipAddress,
                            protocol = first.protocol,
                            port = first.protocol.defaultPort
                        ),
                        connectionState = ConnectionState.Disconnected
                    )
                }
                connectToGateway(first.ipAddress, first.protocol)
            }
        }
    }

    fun connectToGateway(
        ip: String = _uiState.value.config.gatewayIp,
        protocol: EnetProtocol = _uiState.value.config.protocol
    ) {
        val port = if (protocol == _uiState.value.config.protocol) _uiState.value.config.port else protocol.defaultPort
        val cfg = _uiState.value.config.copy(gatewayIp = ip.trim(), protocol = protocol, port = port)
        _uiState.update {
            it.copy(
                config = cfg,
                isSimModeEnabled = false,
                isDirectIpDialogOpen = false,
                connectionState = ConnectionState.Connecting(cfg.gatewayIp, cfg.protocol)
            )
        }
        viewModelScope.launch {
            appendFrame(FrameDirection.INFO, cfg.protocol.name, "${cfg.gatewayIp}:${cfg.port}", "Opening TCP socket…")
            try {
                transport.connect(cfg)
                _uiState.update {
                    it.copy(connectionState = ConnectionState.Connected(cfg.gatewayIp, cfg.protocol, isSimulated = false))
                }
                appendFrame(FrameDirection.INFO, cfg.protocol.name, "CONNECTED", "TCP link established to ${cfg.gatewayIp}")
                val info = udsClient.identifyDme(cfg)
                val hasBackup = repository.hasStockBackupForVin(info.vin)
                _uiState.update { it.copy(ecuInfo = info, hasStockBackupForVin = hasBackup) }
                if (info.vin != "—") {
                    repository.upsertProfile(
                        VehicleProfileEntity(
                            vin = info.vin,
                            chassis = info.chassis,
                            dmeFamily = info.dmeFamily,
                            hardwareId = info.hardwareId,
                            softwareId = info.softwareId,
                            lastGatewayIp = cfg.gatewayIp
                        )
                    )
                }
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "IDENTIFY",
                        mapName = "—",
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = cfg.gatewayIp,
                        protocol = cfg.protocol.name,
                        durationMs = 0L,
                        bytesTransferred = 0L,
                        status = "SUCCESS",
                        isSimulated = false,
                        summary = "Connected & identified ${info.dmeFamily}"
                    )
                )
            } catch (e: Exception) {
                transport.disconnect()
                val msg = e.message ?: "Connection failed"
                appendFrame(FrameDirection.ERR, cfg.protocol.name, "ERR", msg)
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Error(msg, cfg.gatewayIp),
                        snackbarMessage = "ENET connect failed: $msg"
                    )
                }
            }
        }
    }

    fun enableSafetySimulation() {
        transport.disconnect()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSimModeEnabled = true,
                    connectionState = ConnectionState.Connected(
                        gatewayIp = "SIM-BENCH",
                        protocol = EnetProtocol.HSFZ,
                        isSimulated = true
                    ),
                    snackbarMessage = "Safety Simulation Mode active — no real ECU connected"
                )
            }
            appendFrame(
                FrameDirection.INFO,
                "SIM",
                "BENCH",
                "SAFETY SIMULATION MODE enabled (isolated dry-run, zero live vehicle traffic)"
            )
            val info = simulator.identify()
            val hasBackup = repository.hasStockBackupForVin(info.vin)
            _uiState.update { it.copy(ecuInfo = info, hasStockBackupForVin = hasBackup) }
            repository.upsertProfile(
                VehicleProfileEntity(
                    vin = info.vin,
                    chassis = info.chassis,
                    dmeFamily = info.dmeFamily,
                    hardwareId = info.hardwareId,
                    softwareId = info.softwareId,
                    lastGatewayIp = "SIM-BENCH"
                )
            )
        }
    }

    fun disconnect() {
        transferJob?.cancel()
        stopLiveSensorPolling()
        transport.disconnect()
        _uiState.update {
            it.copy(
                connectionState = ConnectionState.Disconnected,
                isSimModeEnabled = false,
                ecuInfo = EcuInfo(),
                dtcs = emptyList(),
                transferProgress = TransferProgress(),
                liveSensors = LiveSensorSnapshot(),
                keepScreenOn = false
            )
        }
        appendFrame(FrameDirection.INFO, "SYS", "CLOSED", "Disconnected from ENET session")
    }

    fun openFlashSheet(direction: TransferDirection, preselectedMap: EcuMapEntity? = null) {
        val conn = _uiState.value.connectionState
        if (conn !is ConnectionState.Connected) {
            showSnackbar("Connect to ENET or enable Safety Simulation Mode first.")
            return
        }
        viewModelScope.launch {
            val hasBackup = repository.hasStockBackupForVin(_uiState.value.ecuInfo.vin)
            val chosen = preselectedMap ?: _uiState.value.selectedWriteMap ?: ecuMaps.value.firstOrNull { !it.isStockBackup } ?: ecuMaps.value.firstOrNull()
            _uiState.update {
                it.copy(
                    isFlashSheetOpen = true,
                    flashSheetMode = direction,
                    selectedWriteMap = chosen,
                    hasStockBackupForVin = hasBackup,
                    transferProgress = TransferProgress()
                )
            }
        }
    }

    fun closeFlashSheet() {
        if (_uiState.value.transferProgress.isActive) return
        _uiState.update { it.copy(isFlashSheetOpen = false) }
    }

    fun selectWriteMap(map: EcuMapEntity) {
        _uiState.update { it.copy(selectedWriteMap = map) }
    }

    fun startReadMap(mapLabel: String) {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: return
        val cfg = _uiState.value.config
        val info = _uiState.value.ecuInfo
        val safeName = mapLabel.ifBlank { "stock_${info.vin.takeLast(7).ifBlank { "dme" }}_${timestampTag()}" }
        val fileName = if (safeName.endsWith(".bin", ignoreCase = true)) safeName else "$safeName.bin"

        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            _uiState.update { it.copy(keepScreenOn = true) }
            val startMs = System.currentTimeMillis()
            try {
                val bytes = if (conn.isSimulated) {
                    simulator.simulateRead(sizeBytes = 64 * 1024) { prog ->
                        _uiState.update { it.copy(transferProgress = prog) }
                    }
                } else {
                    udsClient.readMapMemory(
                        config = cfg,
                        startAddress = cfg.startAddress,
                        totalLengthBytes = cfg.defaultReadLengthBytes
                    ) { prog ->
                        _uiState.update { it.copy(transferProgress = prog) }
                    }
                }

                val (savedFile, analysis) = fileManager.saveBytes(fileName, bytes)
                val entity = EcuMapEntity(
                    name = fileName,
                    filePath = savedFile.absolutePath,
                    fileSizeBytes = analysis.fileSizeBytes,
                    sha256 = analysis.sha256,
                    crc32Hex = analysis.crc32Hex,
                    checksum16Hex = analysis.checksum16Hex,
                    dmeFamily = info.dmeFamily.takeIf { it != "—" } ?: analysis.detectedFamily,
                    vin = info.vin.takeIf { it != "—" } ?: analysis.detectedVin,
                    softwareId = info.softwareId.takeIf { it != "—" } ?: analysis.detectedSoftwareId,
                    isStockBackup = true,
                    isSimulated = conn.isSimulated,
                    notes = if (conn.isSimulated) "Safety simulation backup" else "Read via ${cfg.protocol.name} (${cfg.gatewayIp})"
                )
                repository.insertMap(entity)
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "READ",
                        mapName = fileName,
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = System.currentTimeMillis() - startMs,
                        bytesTransferred = analysis.fileSizeBytes,
                        status = "SUCCESS",
                        isSimulated = conn.isSimulated,
                        summary = "Saved stock backup (CRC32 ${analysis.crc32Hex})"
                    )
                )
                _uiState.update {
                    it.copy(
                        hasStockBackupForVin = true,
                        keepScreenOn = false,
                        snackbarMessage = "Backup saved: $fileName (CRC32 ${analysis.crc32Hex})"
                    )
                }
            } catch (_: CancellationException) {
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "READ",
                        mapName = fileName,
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = System.currentTimeMillis() - startMs,
                        bytesTransferred = _uiState.value.transferProgress.bytesTransferred.toLong(),
                        status = "ABORTED",
                        isSimulated = conn.isSimulated,
                        summary = "Read cancelled by user"
                    )
                )
                _uiState.update { it.copy(keepScreenOn = false) }
            } catch (e: Exception) {
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "READ",
                        mapName = fileName,
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = System.currentTimeMillis() - startMs,
                        bytesTransferred = _uiState.value.transferProgress.bytesTransferred.toLong(),
                        status = "FAILED",
                        isSimulated = conn.isSimulated,
                        summary = e.message ?: "Read failed"
                    )
                )
                _uiState.update { it.copy(keepScreenOn = false, snackbarMessage = "Read failed: ${e.message}") }
            }
        }
    }

    fun startWriteMap(map: EcuMapEntity) {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: return
        val cfg = _uiState.value.config
        val info = _uiState.value.ecuInfo

        transferJob?.cancel()
        transferJob = viewModelScope.launch {
            _uiState.update { it.copy(keepScreenOn = true) }
            val startMs = System.currentTimeMillis()
            try {
                val bytes = fileManager.readFileBytes(map.filePath)
                if (conn.isSimulated) {
                    simulator.simulateWrite(bytes.size) { prog ->
                        _uiState.update { it.copy(transferProgress = prog) }
                    }
                } else {
                    udsClient.flashMapBytes(
                        config = cfg,
                        startAddress = cfg.startAddress,
                        payload = bytes,
                        securityKeyProvider = { seed ->
                            // Standard XOR/complement placeholder transform; real Bosch seed/key requires OEM RSA/AES key file
                            ByteArray(seed.size) { idx -> (seed[idx].toInt() xor 0xA5).toByte() }
                        }
                    ) { prog ->
                        _uiState.update { it.copy(transferProgress = prog) }
                    }
                }

                repository.insertLog(
                    FlashLogEntity(
                        operationType = "WRITE",
                        mapName = map.name,
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = System.currentTimeMillis() - startMs,
                        bytesTransferred = bytes.size.toLong(),
                        status = "SUCCESS",
                        isSimulated = conn.isSimulated,
                        summary = if (conn.isSimulated) "Dry-run flash verified (${map.crc32Hex})" else "Flashed & verified (${map.crc32Hex})"
                    )
                )
                _uiState.update {
                    it.copy(
                        keepScreenOn = false,
                        snackbarMessage = if (conn.isSimulated) "Dry-run flash complete: ${map.name}" else "Flash complete: ${map.name}"
                    )
                }
            } catch (_: CancellationException) {
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "WRITE",
                        mapName = map.name,
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = System.currentTimeMillis() - startMs,
                        bytesTransferred = _uiState.value.transferProgress.bytesTransferred.toLong(),
                        status = "ABORTED",
                        isSimulated = conn.isSimulated,
                        summary = "Write aborted by user"
                    )
                )
                _uiState.update { it.copy(keepScreenOn = false) }
            } catch (e: Exception) {
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "WRITE",
                        mapName = map.name,
                        vin = info.vin,
                        dmeFamily = info.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = System.currentTimeMillis() - startMs,
                        bytesTransferred = _uiState.value.transferProgress.bytesTransferred.toLong(),
                        status = "FAILED",
                        isSimulated = conn.isSimulated,
                        summary = e.message ?: "Write failed"
                    )
                )
                _uiState.update { it.copy(keepScreenOn = false, snackbarMessage = "Flash failed: ${e.message}") }
            }
        }
    }

    fun abortTransfer() {
        transferJob?.cancel()
    }

    fun readDtcs() {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: run {
            showSnackbar("Connect to ENET or enable Safety Simulation Mode first.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDtcDialogOpen = true, isDtcLoading = true) }
            try {
                val faults = if (conn.isSimulated) {
                    simulator.readDtcs()
                } else {
                    udsClient.readDtcs(_uiState.value.config)
                }
                _uiState.update { it.copy(dtcs = faults, isDtcLoading = false) }
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "READ_DTC",
                        mapName = "—",
                        vin = _uiState.value.ecuInfo.vin,
                        dmeFamily = _uiState.value.ecuInfo.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = 0L,
                        bytesTransferred = 0L,
                        status = "SUCCESS",
                        isSimulated = conn.isSimulated,
                        summary = "${faults.size} fault code(s) read"
                    )
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(isDtcLoading = false, snackbarMessage = "DTC read failed: ${e.message}") }
            }
        }
    }

    fun clearDtcs() {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isDtcLoading = true) }
            try {
                if (conn.isSimulated) {
                    simulator.clearDtcs()
                } else {
                    udsClient.clearDtcs(_uiState.value.config)
                }
                _uiState.update { it.copy(dtcs = emptyList(), isDtcLoading = false, snackbarMessage = "Fault memory cleared") }
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "CLEAR_DTC",
                        mapName = "—",
                        vin = _uiState.value.ecuInfo.vin,
                        dmeFamily = _uiState.value.ecuInfo.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = 0L,
                        bytesTransferred = 0L,
                        status = "SUCCESS",
                        isSimulated = conn.isSimulated,
                        summary = "Cleared DME fault codes"
                    )
                )
            } catch (e: Exception) {
                _uiState.update { it.copy(isDtcLoading = false, snackbarMessage = "Clear failed: ${e.message}") }
            }
        }
    }

    fun closeDtcDialog() {
        _uiState.update { it.copy(isDtcDialogOpen = false) }
    }

    fun resetEcu() {
        val conn = _uiState.value.connectionState as? ConnectionState.Connected ?: run {
            showSnackbar("Connect to ENET or enable Safety Simulation Mode first.")
            return
        }
        viewModelScope.launch {
            try {
                if (conn.isSimulated) simulator.resetEcu() else udsClient.ecuReset(_uiState.value.config, hardReset = true)
                repository.insertLog(
                    FlashLogEntity(
                        operationType = "RESET",
                        mapName = "—",
                        vin = _uiState.value.ecuInfo.vin,
                        dmeFamily = _uiState.value.ecuInfo.dmeFamily,
                        gatewayIp = conn.gatewayIp,
                        protocol = conn.protocol.name,
                        durationMs = 0L,
                        bytesTransferred = 0L,
                        status = "SUCCESS",
                        isSimulated = conn.isSimulated,
                        summary = "Hard ECU reset (0x11 0x01)"
                    )
                )
                showSnackbar("DME hard reset sent")
            } catch (e: Exception) {
                showSnackbar("Reset failed: ${e.message}")
            }
        }
    }

    fun sendRawUdsCommand(hexText: String) {
        val bytes = HsfzCodec.parseHexInput(hexText)
        if (bytes.isEmpty()) {
            showSnackbar("Enter valid hex bytes (e.g. 22 F4 42)")
            return
        }
        val conn = _uiState.value.connectionState as? ConnectionState.Connected
        if (conn == null) {
            appendFrame(FrameDirection.ERR, "SYS", hexText.uppercase(), "Not connected — connect ENET or enable Safety Simulation")
            return
        }
        viewModelScope.launch {
            try {
                if (conn.isSimulated) {
                    simulator.sendRaw(bytes)
                } else {
                    udsClient.sendRaw(_uiState.value.config, bytes)
                }
            } catch (e: Exception) {
                appendFrame(FrameDirection.ERR, conn.protocol.name, "ERR", e.message ?: "Command failed")
            }
        }
    }

    fun importMapUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val (file, nameAndAnalysis) = fileManager.importFromUri(uri)
                val (name, analysis) = nameAndAnalysis
                repository.insertMap(
                    EcuMapEntity(
                        name = name,
                        filePath = file.absolutePath,
                        fileSizeBytes = analysis.fileSizeBytes,
                        sha256 = analysis.sha256,
                        crc32Hex = analysis.crc32Hex,
                        checksum16Hex = analysis.checksum16Hex,
                        dmeFamily = analysis.detectedFamily,
                        vin = analysis.detectedVin,
                        softwareId = analysis.detectedSoftwareId,
                        isStockBackup = name.contains("stock", ignoreCase = true) || name.contains("orig", ignoreCase = true),
                        notes = "Imported via Android File Picker"
                    )
                )
                showSnackbar("Imported $name (CRC32 ${analysis.crc32Hex})")
            } catch (e: Exception) {
                showSnackbar("Import failed: ${e.message}")
            }
        }
    }

    fun exportMapToUri(map: EcuMapEntity, targetUri: Uri) {
        viewModelScope.launch {
            try {
                fileManager.exportToUri(map.filePath, targetUri)
                showSnackbar("Exported ${map.name}")
            } catch (e: Exception) {
                showSnackbar("Export failed: ${e.message}")
            }
        }
    }

    fun exportLogsCsvToUri(targetUri: Uri) {
        viewModelScope.launch {
            try {
                val header = "timestamp,operation,status,simulated,vin,dme,map,bytes,duration_ms,gateway,protocol,summary\n"
                val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                val body = flashLogs.value.joinToString("\n") { log ->
                    val ts = sdf.format(Date(log.createdAt))
                    val safeSummary = log.summary.replace("\"", "'")
                    "$ts,${log.operationType},${log.status},${log.isSimulated},${log.vin},${log.dmeFamily},\"${log.mapName}\",${log.bytesTransferred},${log.durationMs},${log.gatewayIp},${log.protocol},\"$safeSummary\""
                }
                fileManager.exportTextToUri(header + body, targetUri)
                showSnackbar("Exported ${flashLogs.value.size} log entries")
            } catch (e: Exception) {
                showSnackbar("Log export failed: ${e.message}")
            }
        }
    }

    fun deleteMap(map: EcuMapEntity) {
        viewModelScope.launch {
            fileManager.deleteFile(map.filePath)
            repository.deleteMap(map.id)
            showSnackbar("Deleted ${map.name}")
        }
    }

    fun clearAllLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            showSnackbar("Flash audit history cleared")
        }
    }

    fun openHexViewer(map: EcuMapEntity) {
        _uiState.update {
            it.copy(
                secondaryScreen = SecondaryScreen.HexViewer(map),
                hexOffset = 0L,
                hexSearchStatus = null,
                hexRows = emptyList()
            )
        }
        loadHexPage(map.filePath, 0L)
    }

    fun loadHexPage(filePath: String, offset: Long) {
        viewModelScope.launch {
            val safe = offset.coerceAtLeast(0L)
            val rows = fileManager.readHexPage(filePath, safe, rowCount = 48, bytesPerRow = 8)
            _uiState.update { it.copy(hexOffset = safe, hexRows = rows) }
        }
    }

    fun searchHex(filePath: String, query: String) {
        viewModelScope.launch {
            val found = fileManager.searchHexOrAscii(filePath, query)
            if (found != null) {
                val aligned = (found / 8L) * 8L
                val rows = fileManager.readHexPage(filePath, aligned, rowCount = 48, bytesPerRow = 8)
                _uiState.update {
                    it.copy(
                        hexOffset = aligned,
                        hexRows = rows,
                        hexSearchStatus = String.format("Match at 0x%08X", found)
                    )
                }
            } else {
                _uiState.update { it.copy(hexSearchStatus = "No match found for '$query'") }
            }
        }
    }

    fun openMapDiff(base: EcuMapEntity, compare: EcuMapEntity) {
        _uiState.update {
            it.copy(
                secondaryScreen = SecondaryScreen.MapDiff(base, compare),
                isDiffLoading = true,
                diffResult = null
            )
        }
        viewModelScope.launch {
            val result = fileManager.diffFiles(base.filePath, compare.filePath)
            _uiState.update { it.copy(diffResult = result, isDiffLoading = false) }
        }
    }

    private fun timestampTag(): String =
        SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
}
