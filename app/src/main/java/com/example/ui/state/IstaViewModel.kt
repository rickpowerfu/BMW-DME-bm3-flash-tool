package com.example.ui.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.protocol.IstaBridgeConfig
import com.example.protocol.IstaControlItem
import com.example.protocol.IstaDiagnoseReport
import com.example.protocol.IstaMcpClient
import com.example.protocol.IstaStateSnapshot
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class IstaSubTab(val label: String) {
    DOC("State & Doc"),
    FRAME("Live Frame"),
    LOGS("Logs"),
    CONTROLS("Controls")
}

data class IstaUiState(
    val config: IstaBridgeConfig = IstaBridgeConfig(),
    val activeSubTab: IstaSubTab = IstaSubTab.DOC,
    val isSimMode: Boolean = false,
    val allowInput: Boolean = false,
    val isBusy: Boolean = false,
    val isConfigDialogOpen: Boolean = false,
    val isDiagnoseDialogOpen: Boolean = false,
    val snapshot: IstaStateSnapshot = IstaStateSnapshot(),
    val showRawHtml: Boolean = false,
    val frameBytes: ByteArray? = null,
    val isStreaming: Boolean = false,
    val diagnoseReport: IstaDiagnoseReport? = null,
    val sessions: List<String> = emptyList(),
    val selectedLogPath: String = "C:\\ProgramData\\BMW\\ISPI\\Logs\\TRIC\\ISTA",
    val logFilter: String = "",
    val logTail: Int = 200,
    val logContent: String = "",
    val controls: List<IstaControlItem> = emptyList(),
    val controlFilter: String = "",
    val lastActionResult: String? = null,
    val elevationStatus: String? = null,
    val errorMessage: String? = null
)

class IstaViewModel : ViewModel() {

    private val client = IstaMcpClient()
    private val _uiState = MutableStateFlow(IstaUiState())
    val uiState: StateFlow<IstaUiState> = _uiState.asStateFlow()

    private var streamJob: Job? = null

    override fun onCleared() {
        super.onCleared()
        streamJob?.cancel()
    }

    fun selectSubTab(tab: IstaSubTab) {
        _uiState.update { it.copy(activeSubTab = tab) }
    }

    fun setConfigDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isConfigDialogOpen = open) }
    }

    fun setDiagnoseDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isDiagnoseDialogOpen = open) }
    }

    fun updateConfig(config: IstaBridgeConfig) {
        _uiState.update { it.copy(config = config, isConfigDialogOpen = false, errorMessage = null) }
    }

    fun setSimMode(enabled: Boolean) {
        if (!enabled) stopStream()
        _uiState.update {
            it.copy(
                isSimMode = enabled,
                errorMessage = null,
                lastActionResult = if (enabled) "ISTA Safety Simulation enabled (no garage laptop connected)" else "Switched to live ISTA-MCP bridge mode"
            )
        }
        if (enabled) readState(withFrame = true)
    }

    fun setAllowInput(enabled: Boolean, isFlashActive: Boolean) {
        if (enabled && isFlashActive) {
            _uiState.update { it.copy(allowInput = false, errorMessage = "HARD RULE: Input cannot be enabled during an active flash or write.") }
            return
        }
        _uiState.update { it.copy(allowInput = enabled, errorMessage = null) }
    }

    fun enforceFlashSafetyLock() {
        if (_uiState.value.allowInput) {
            _uiState.update { it.copy(allowInput = false, lastActionResult = "Input auto-locked during active DME transfer") }
        }
    }

    fun toggleRawHtml(raw: Boolean) {
        _uiState.update { it.copy(showRawHtml = raw) }
    }

    fun readState(withFrame: Boolean = true) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.readState(state.config, withFrame = withFrame, simulated = state.isSimMode)
            }.onSuccess { snap ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        snapshot = snap,
                        frameBytes = snap.frameBytes ?: it.frameBytes
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, errorMessage = err.message ?: "Failed to read ISTA state")
                }
            }
        }
    }

    fun runDiagnose() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, isDiagnoseDialogOpen = true, errorMessage = null) }
            runCatching {
                client.diagnose(state.config, simulated = state.isSimMode)
            }.onSuccess { report ->
                _uiState.update { it.copy(isBusy = false, diagnoseReport = report, sessions = report.sessions.ifEmpty { it.sessions }) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Diagnose failed") }
            }
        }
    }

    fun captureScreenshot(format: String = "jpg") {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.screenshot(state.config, format = format, simulated = state.isSimMode)
            }.onSuccess { bytes ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        frameBytes = bytes,
                        lastActionResult = "Captured ${format.uppercase()} frame (${bytes.size / 1024} KB)"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Screenshot failed") }
            }
        }
    }

    fun toggleStream() {
        if (_uiState.value.isStreaming) {
            stopStream()
            return
        }
        val state = _uiState.value
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }
            runCatching {
                client.startStream(state.config, simulated = state.isSimMode)
            }.onSuccess { msg ->
                _uiState.update { it.copy(isStreaming = true, lastActionResult = msg) }
                while (isActive) {
                    val cur = _uiState.value
                    runCatching {
                        client.latestFrame(cur.config, simulated = cur.isSimMode)
                    }.onSuccess { bytes ->
                        _uiState.update { it.copy(frameBytes = bytes) }
                    }.onFailure { err ->
                        _uiState.update { it.copy(errorMessage = err.message) }
                    }
                    delay(cur.config.streamIntervalMs.coerceIn(350, 4000).toLong())
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isStreaming = false, errorMessage = err.message ?: "Stream start failed") }
            }
        }
    }

    fun stopStream() {
        streamJob?.cancel()
        streamJob = null
        val state = _uiState.value
        if (state.isStreaming) {
            _uiState.update { it.copy(isStreaming = false) }
            viewModelScope.launch {
                val msg = runCatching { client.stopStream(state.config, simulated = state.isSimMode) }
                    .getOrDefault("Stream stopped.")
                _uiState.update { it.copy(lastActionResult = msg) }
            }
        }
    }

    fun loadSessions() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.listSessions(state.config, limit = 12, simulated = state.isSimMode)
            }.onSuccess { list ->
                _uiState.update {
                    val defaultPath = list.firstOrNull()?.let { s ->
                        "C:\\ProgramData\\BMW\\ISPI\\Logs\\TRIC\\ISTA\\$s\\ISTAGUI.log"
                    } ?: it.selectedLogPath
                    it.copy(isBusy = false, sessions = list, selectedLogPath = defaultPath)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Session list failed") }
            }
        }
    }

    fun updateLogQuery(path: String, filter: String, tail: Int) {
        _uiState.update { it.copy(selectedLogPath = path, logFilter = filter, logTail = tail) }
    }

    fun readLog() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.readLog(state.config, state.selectedLogPath, state.logFilter, state.logTail, simulated = state.isSimMode)
            }.onSuccess { text ->
                _uiState.update { it.copy(isBusy = false, logContent = text) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Read log failed") }
            }
        }
    }

    fun updateControlFilter(filter: String) {
        _uiState.update { it.copy(controlFilter = filter) }
    }

    fun loadControls() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.listControls(state.config, state.controlFilter, simulated = state.isSimMode)
            }.onSuccess { items ->
                _uiState.update { it.copy(isBusy = false, controls = items) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "List controls failed") }
            }
        }
    }

    fun clickControl(name: String, isFlashActive: Boolean) {
        val state = _uiState.value
        if (!state.allowInput || isFlashActive) {
            _uiState.update { it.copy(errorMessage = "Input is locked — enable Allow Input (only when NOT flashing).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.clickControl(state.config, name, simulated = state.isSimMode)
            }.onSuccess { res ->
                _uiState.update { it.copy(isBusy = false, lastActionResult = res) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Click failed") }
            }
        }
    }

    fun checkOrSetElevation(mode: String) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                client.setElevation(state.config, mode, simulated = state.isSimMode)
            }.onSuccess { res ->
                _uiState.update { it.copy(isBusy = false, elevationStatus = res, lastActionResult = res) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = err.message ?: "Elevation check failed") }
            }
        }
    }

    fun sendInputVerb(verb: String, arg: String, isFlashActive: Boolean) {
        val state = _uiState.value
        if (!state.allowInput || isFlashActive) {
            _uiState.update { it.copy(errorMessage = "Input is locked — enable Allow Input (only when NOT flashing).") }
            return
        }
        viewModelScope.launch {
            runCatching {
                client.sendInputVerb(state.config, verb, arg, simulated = state.isSimMode)
            }.onSuccess { res ->
                _uiState.update { it.copy(lastActionResult = res) }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = err.message ?: "Input failed") }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
