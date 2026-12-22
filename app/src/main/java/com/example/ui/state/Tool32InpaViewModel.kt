package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.protocol.HsfzCodec
import com.example.protocol.InpaActuatorTest
import com.example.protocol.InpaAnalogChannel
import com.example.protocol.InpaCatalog
import com.example.protocol.InpaDigitalBit
import com.example.protocol.InpaLiveSnapshot
import com.example.protocol.InpaUifEntry
import com.example.protocol.Tool32Catalog
import com.example.protocol.Tool32Category
import com.example.protocol.Tool32EcuModule
import com.example.protocol.Tool32JobDef
import com.example.protocol.Tool32Result
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

enum class Tool32InpaTab(val label: String) {
    TOOL32("Tool32"),
    INPA_SCAN("INPA Scan"),
    INPA_LIVE("INPA Live"),
    ACTUATORS("Actuators")
}

data class Tool32InpaUiState(
    val activeTab: Tool32InpaTab = Tool32InpaTab.TOOL32,
    val selectedModule: Tool32EcuModule = Tool32Catalog.modules.first(),
    val selectedCategory: Tool32Category? = null,
    val jobSearchQuery: String = "",
    val argumentInput: String = "",
    val commandLineInput: String = "",
    val isBusy: Boolean = false,
    val results: List<Tool32Result> = emptyList(),
    // INPA quick scan
    val isScanning: Boolean = false,
    val scanProgressText: String = "",
    val scanFraction: Float = 0f,
    val uifEntries: List<InpaUifEntry> = emptyList(),
    // INPA live values
    val isPollingLive: Boolean = false,
    val liveSnapshot: InpaLiveSnapshot = InpaLiveSnapshot(),
    // Actuator feedback
    val lastActuatorStatus: String? = null,
    val errorMessage: String? = null
)

class Tool32InpaViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(Tool32InpaUiState())
    val uiState: StateFlow<Tool32InpaUiState> = _uiState.asStateFlow()

    private val resultIdGen = AtomicLong(1L)
    private var livePollJob: Job? = null
    private var scanJob: Job? = null

    override fun onCleared() {
        super.onCleared()
        stopAllBackground()
    }

    fun stopAllBackground() {
        livePollJob?.cancel()
        livePollJob = null
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(isPollingLive = false, isScanning = false) }
    }

    fun selectTab(tab: Tool32InpaTab) {
        if (tab != Tool32InpaTab.INPA_LIVE) {
            stopLivePolling()
        }
        _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
    }

    fun selectModule(module: Tool32EcuModule) {
        _uiState.update { it.copy(selectedModule = module, errorMessage = null) }
    }

    fun selectCategory(category: Tool32Category?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(jobSearchQuery = query) }
    }

    fun updateArgumentInput(arg: String) {
        _uiState.update { it.copy(argumentInput = arg) }
    }

    fun updateCommandLineInput(cmd: String) {
        _uiState.update { it.copy(commandLineInput = cmd) }
    }

    fun clearResults() {
        _uiState.update { it.copy(results = emptyList(), errorMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun runJob(
        job: Tool32JobDef,
        argOverride: String? = null,
        isConnected: Boolean,
        isSimulated: Boolean,
        isFlashActive: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray,
        onLogEvent: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> }
    ) {
        if (!isConnected) {
            _uiState.update { it.copy(errorMessage = "Connect to ENET or launch Safety Simulation first.") }
            return
        }
        if (isFlashActive && (job.isDestructive || job.isActuator)) {
            _uiState.update { it.copy(errorMessage = "Safety Lock: Destructive/actuator jobs are blocked during an active flash.") }
            return
        }

        val module = _uiState.value.selectedModule
        val arg = (argOverride ?: _uiState.value.argumentInput.ifBlank { job.defaultArgument }).trim()
        val req = Tool32Catalog.buildRequest(job, arg)

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val startMs = System.currentTimeMillis()
            try {
                val resp = if (isSimulated) {
                    delay(120)
                    Tool32Catalog.simulateResponse(job, module, req)
                } else {
                    executeUds(module.address, req, "${module.sgbd}.${job.name}")
                }
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                val decoded = Tool32Catalog.decodeResponse(
                    resultId = resultIdGen.getAndIncrement(),
                    job = job,
                    module = module,
                    argText = arg,
                    requestBytes = req,
                    response = resp,
                    latencyMs = latency,
                    isSimulated = isSimulated
                )
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        results = (listOf(decoded) + state.results).take(30)
                    )
                }
                if (job.isDestructive || job.name in setOf("FS_LESEN", "FS_LOESCHEN", "IS_LOESCHEN")) {
                    onLogEvent("TOOL32", "${module.id}.${job.name}", decoded.jobStatus, decoded.isError)
                }
            } catch (e: Exception) {
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                val errRes = Tool32Result(
                    id = resultIdGen.getAndIncrement(),
                    jobName = job.name,
                    sgbd = module.sgbd,
                    ecuName = module.name,
                    ecuAddress = module.address,
                    argumentText = arg,
                    jobStatus = "ERROR_IO",
                    latencyMs = latency,
                    txHex = HsfzCodec.toHexString(req, 24),
                    rxHex = "—",
                    fields = listOf("ERROR" to (e.message ?: "Request failed")),
                    isSimulated = isSimulated,
                    isError = true
                )
                _uiState.update { state ->
                    state.copy(
                        isBusy = false,
                        results = (listOf(errRes) + state.results).take(30),
                        errorMessage = "${job.name} failed: ${e.message}"
                    )
                }
            }
        }
    }

    fun runCommandLine(
        isConnected: Boolean,
        isSimulated: Boolean,
        isFlashActive: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray,
        onLogEvent: (String, String, String, Boolean) -> Unit
    ) {
        val raw = _uiState.value.commandLineInput.trim()
        val parsed = Tool32Catalog.parseCommandLine(raw)
        if (parsed == null) {
            _uiState.update { it.copy(errorMessage = "Unknown Tool32 job. Try: fs_lesen, svk_lesen, read_did F4 42, or uds 22 F1 90") }
            return
        }
        val (job, arg) = parsed
        runJob(
            job = job,
            argOverride = arg,
            isConnected = isConnected,
            isSimulated = isSimulated,
            isFlashActive = isFlashActive,
            executeUds = executeUds,
            onLogEvent = onLogEvent
        )
    }

    fun runQuickBatch(
        isConnected: Boolean,
        isSimulated: Boolean,
        isFlashActive: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray
    ) {
        if (!isConnected) {
            _uiState.update { it.copy(errorMessage = "Connect to ENET or launch Safety Simulation first.") }
            return
        }
        val module = _uiState.value.selectedModule
        val batchJobs = Tool32Catalog.quickBatchJobNames.mapNotNull { name ->
            Tool32Catalog.jobs.firstOrNull { it.name == name }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val newResults = mutableListOf<Tool32Result>()
            for (job in batchJobs) {
                if (isFlashActive && job.isDestructive) continue
                val req = Tool32Catalog.buildRequest(job, job.defaultArgument)
                val startMs = System.currentTimeMillis()
                try {
                    val resp = if (isSimulated) {
                        delay(80)
                        Tool32Catalog.simulateResponse(job, module, req)
                    } else {
                        executeUds(module.address, req, "${module.sgbd}.${job.name}")
                    }
                    newResults.add(
                        Tool32Catalog.decodeResponse(
                            resultId = resultIdGen.getAndIncrement(),
                            job = job,
                            module = module,
                            argText = "",
                            requestBytes = req,
                            response = resp,
                            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
                            isSimulated = isSimulated
                        )
                    )
                } catch (e: Exception) {
                    newResults.add(
                        Tool32Result(
                            id = resultIdGen.getAndIncrement(),
                            jobName = job.name,
                            sgbd = module.sgbd,
                            ecuName = module.name,
                            ecuAddress = module.address,
                            argumentText = "",
                            jobStatus = "ERROR_IO",
                            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
                            txHex = HsfzCodec.toHexString(req, 24),
                            rxHex = "—",
                            fields = listOf("ERROR" to (e.message ?: "No response")),
                            isSimulated = isSimulated,
                            isError = true
                        )
                    )
                }
            }
            _uiState.update { state ->
                state.copy(
                    isBusy = false,
                    results = (newResults.reversed() + state.results).take(30)
                )
            }
        }
    }

    fun runInpaFullScan(
        isConnected: Boolean,
        isSimulated: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray,
        onLogEvent: (String, String, String, Boolean) -> Unit
    ) {
        if (!isConnected) {
            _uiState.update { it.copy(errorMessage = "Connect to ENET or launch Safety Simulation first.") }
            return
        }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val modules = Tool32Catalog.modules
            val collected = mutableListOf<InpaUifEntry>()
            _uiState.update {
                it.copy(
                    isScanning = true,
                    uifEntries = emptyList(),
                    scanFraction = 0f,
                    scanProgressText = "Scanning ${modules.size} BMW ECUs (INPA UIF + FS)…",
                    errorMessage = null
                )
            }
            modules.forEachIndexed { idx, mod ->
                if (!isActive) return@launch
                _uiState.update {
                    it.copy(
                        scanProgressText = "Querying ${mod.id} (0x${String.format("%02X", mod.address)}) — ${mod.sgbd}.prg…",
                        scanFraction = (idx.toFloat() / modules.size.toFloat())
                    )
                }
                val startMs = System.currentTimeMillis()
                val entry = if (isSimulated) {
                    delay(110)
                    InpaCatalog.simulateUifEntry(mod)
                } else {
                    try {
                        val vinBytes = executeUds(mod.address, byteArrayOf(0x22, 0xF1.toByte(), 0x90.toByte()), "INPA UIF ${mod.id}")
                        val vin = if (vinBytes.size > 3) {
                            String(vinBytes.copyOfRange(3, vinBytes.size), Charsets.US_ASCII).trim().filter { it.isLetterOrDigit() }
                        } else "—"
                        val fsBytes = runCatching {
                            executeUds(mod.address, byteArrayOf(0x19, 0x02, 0xFF.toByte()), "INPA FS ${mod.id}")
                        }.getOrNull()
                        val faults = if (fsBytes != null) HsfzCodec.parseDtcResponse(fsBytes) else emptyList()
                        InpaUifEntry(
                            module = mod,
                            status = "OKAY",
                            zbNumber = mod.defaultZbNumber,
                            date = "—",
                            vin = vin.ifBlank { "—" },
                            faultCount = faults.size,
                            faults = faults,
                            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
                            isSimulated = false
                        )
                    } catch (_: Exception) {
                        InpaUifEntry(
                            module = mod,
                            status = "NO RESP",
                            zbNumber = "—",
                            date = "—",
                            vin = "—",
                            faultCount = 0,
                            faults = emptyList(),
                            latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1),
                            isSimulated = false
                        )
                    }
                }
                collected.add(entry)
                _uiState.update { it.copy(uifEntries = collected.toList()) }
            }
            val totalFaults = collected.sumOf { it.faultCount }
            val responding = collected.count { it.status == "OKAY" }
            _uiState.update {
                it.copy(
                    isScanning = false,
                    scanFraction = 1f,
                    scanProgressText = "Scan complete: $responding/${modules.size} ECUs responded, $totalFaults fault(s)."
                )
            }
            onLogEvent("INPA", "UIF+FS_ALL", "$responding/${modules.size} OK, $totalFaults DTCs", false)
        }
    }

    fun clearAllInpaFaults(
        isConnected: Boolean,
        isSimulated: Boolean,
        isFlashActive: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray,
        onLogEvent: (String, String, String, Boolean) -> Unit
    ) {
        if (!isConnected) {
            _uiState.update { it.copy(errorMessage = "Connect to ENET or launch Safety Simulation first.") }
            return
        }
        if (isFlashActive) {
            _uiState.update { it.copy(errorMessage = "Safety Lock: Clearing faults is blocked during an active flash.") }
            return
        }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val modules = Tool32Catalog.modules
            _uiState.update {
                it.copy(isScanning = true, scanFraction = 0f, scanProgressText = "Clearing fault memory across all ECUs…")
            }
            var cleared = 0
            modules.forEachIndexed { idx, mod ->
                if (!isActive) return@launch
                if (isSimulated) {
                    delay(60)
                    cleared++
                } else {
                    val ok = runCatching {
                        executeUds(mod.address, byteArrayOf(0x14, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()), "INPA CLEAR ${mod.id}")
                    }.isSuccess
                    if (ok) cleared++
                }
                _uiState.update {
                    it.copy(
                        scanFraction = (idx + 1).toFloat() / modules.size.toFloat(),
                        scanProgressText = "Clearing ${mod.id} (${idx + 1}/${modules.size})…"
                    )
                }
            }
            _uiState.update { state ->
                state.copy(
                    isScanning = false,
                    scanFraction = 1f,
                    scanProgressText = "Cleared fault memory on $cleared/${modules.size} ECU(s).",
                    uifEntries = state.uifEntries.map { it.copy(faultCount = 0, faults = emptyList()) }
                )
            }
            onLogEvent("INPA", "FS_LOESCHEN_ALL", "$cleared/${modules.size} cleared", false)
        }
    }

    fun toggleLivePolling(
        isConnected: Boolean,
        isSimulated: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray
    ) {
        if (_uiState.value.isPollingLive) {
            stopLivePolling()
            return
        }
        if (!isConnected) {
            _uiState.update { it.copy(errorMessage = "Connect to ENET or launch Safety Simulation first.") }
            return
        }
        livePollJob?.cancel()
        _uiState.update { it.copy(isPollingLive = true, errorMessage = null) }
        livePollJob = viewModelScope.launch {
            var tick = 0L
            while (isActive) {
                if (isSimulated) {
                    _uiState.update { it.copy(liveSnapshot = InpaCatalog.simulateLiveSnapshot(tick++)) }
                    delay(600)
                } else {
                    val dmeAddr = 0x12
                    val rpm = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x0C), "INPA RPM")
                        if (r.size >= 5) (((r[3].toInt() and 0xFF) shl 8) or (r[4].toInt() and 0xFF)) / 4.0 else 0.0
                    }.getOrDefault(0.0)
                    val ect = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x05), "INPA ECT")
                        if (r.size >= 4) (r[3].toInt() and 0xFF) - 40.0 else 0.0
                    }.getOrDefault(0.0)
                    val iat = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x0F), "INPA IAT")
                        if (r.size >= 4) (r[3].toInt() and 0xFF) - 40.0 else 0.0
                    }.getOrDefault(0.0)
                    val mapKpa = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x0B), "INPA MAP")
                        if (r.size >= 4) (r[3].toInt() and 0xFF).toDouble() else 0.0
                    }.getOrDefault(0.0)
                    val ubatt = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x42), "INPA KL30")
                        if (r.size >= 5) (((r[3].toInt() and 0xFF) shl 8) or (r[4].toInt() and 0xFF)) / 1000.0 else 0.0
                    }.getOrDefault(0.0)
                    val railBar = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x23), "INPA RAIL")
                        if (r.size >= 5) ((((r[3].toInt() and 0xFF) shl 8) or (r[4].toInt() and 0xFF)) * 10.0) / 100.0 else 0.0
                    }.getOrDefault(0.0)
                    val thr = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x11), "INPA THR")
                        if (r.size >= 4) (r[3].toInt() and 0xFF) * 100.0 / 255.0 else 0.0
                    }.getOrDefault(0.0)
                    val load = runCatching {
                        val r = executeUds(dmeAddr, byteArrayOf(0x22, 0xF4.toByte(), 0x04), "INPA LOAD")
                        if (r.size >= 4) (r[3].toInt() and 0xFF) * 100.0 / 255.0 else 0.0
                    }.getOrDefault(0.0)

                    val snap = InpaLiveSnapshot(
                        analogs = listOf(
                            InpaAnalogChannel("rpm", "Engine Speed", "rpm", rpm, 0.0, 7000.0, 6200.0),
                            InpaAnalogChannel("ect", "Coolant Temp", "°C", ect, -20.0, 130.0, 112.0),
                            InpaAnalogChannel("iat", "Intake Air", "°C", iat, -20.0, 90.0, 65.0),
                            InpaAnalogChannel("map", "Manifold / Boost", "kPa", mapKpa, 20.0, 280.0, 240.0),
                            InpaAnalogChannel("rail", "Fuel Rail Press.", "bar", railBar, 0.0, 350.0, 300.0),
                            InpaAnalogChannel("ubatt", "Battery (KL30)", "V", ubatt, 9.0, 16.0, 12.2, warnBelow = true),
                            InpaAnalogChannel("thr", "Throttle Valve", "%", thr, 0.0, 100.0),
                            InpaAnalogChannel("load", "Engine Load", "%", load, 0.0, 100.0, 92.0)
                        ),
                        digitals = listOf(
                            InpaDigitalBit("kl30", "KL30 Voltage OK", ubatt >= 12.2),
                            InpaDigitalBit("idle", "Idle Speed", rpm in 550.0..950.0),
                            InpaDigitalBit("hot", "Operating Temp", ect >= 80.0),
                            InpaDigitalBit("boost", "Positive Boost", mapKpa > 108.0)
                        ),
                        roughRunningCyls = emptyList(),
                        timestampMs = System.currentTimeMillis(),
                        isSimulated = false
                    )
                    _uiState.update { it.copy(liveSnapshot = snap) }
                    delay(750)
                }
            }
        }
    }

    private fun stopLivePolling() {
        livePollJob?.cancel()
        livePollJob = null
        _uiState.update { it.copy(isPollingLive = false) }
    }

    fun runActuatorTest(
        test: InpaActuatorTest,
        isConnected: Boolean,
        isSimulated: Boolean,
        isFlashActive: Boolean,
        executeUds: suspend (targetAddress: Int, request: ByteArray, label: String) -> ByteArray,
        onLogEvent: (String, String, String, Boolean) -> Unit
    ) {
        if (!isConnected) {
            _uiState.update { it.copy(errorMessage = "Connect to ENET or launch Safety Simulation first.") }
            return
        }
        if (isFlashActive) {
            _uiState.update { it.copy(errorMessage = "Safety Lock: Actuator activation is blocked while flashing.") }
            return
        }
        val module = Tool32Catalog.modules.firstOrNull { it.id == test.moduleId } ?: Tool32Catalog.modules.first()
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, lastActuatorStatus = null) }
            try {
                if (isSimulated) {
                    delay(220)
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            lastActuatorStatus = "SIM OK: ${test.name} acknowledged on ${module.id} (0x${String.format("%02X", module.address)})"
                        )
                    }
                } else {
                    executeUds(module.address, test.udsCommand, "INPA ACT ${test.id}")
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            lastActuatorStatus = "LIVE OK: ${test.name} sent to ${module.id} (0x${String.format("%02X", module.address)})"
                        )
                    }
                }
                onLogEvent("INPA_ACT", test.id, if (isSimulated) "SIM_OK" else "LIVE_OK", false)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = "${test.name} failed: ${e.message}"
                    )
                }
                onLogEvent("INPA_ACT", test.id, "FAILED", true)
            }
        }
    }
}
