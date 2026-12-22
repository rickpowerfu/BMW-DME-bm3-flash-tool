package com.example.ui.state

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.protocol.EsysMappingConfig
import com.example.protocol.EsysXmlProcessor
import com.example.protocol.SvtPatchResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class EsysPrepTab(val label: String) {
    MAPPINGS("PSdZData"),
    SVT_PATCH("SVT Patcher"),
    CHECKLIST("Guide")
}

data class EsysPrepUiState(
    val activeTab: EsysPrepTab = EsysPrepTab.MAPPINGS,
    val mapping: EsysMappingConfig = EsysMappingConfig(),
    // Imported optional mapping XMLs
    val componentFileName: String? = null,
    val componentXmlPatched: String? = null,
    val cvnPosFileName: String? = null,
    val cvnPosXmlPatched: String? = null,
    // SVT_ist -> SVT_ist_mod
    val svtFileName: String? = null,
    val svtIsSample: Boolean = false,
    val svtInputXml: String = "",
    val svtTargetAddr: String = "12",
    val svtVariantHint: String = "DME2",
    val patchCafd: Boolean = true,
    val patchBtld: Boolean = true,
    val patchSwfl: Boolean = true,
    val svtPatchResult: SvtPatchResult? = null,
    // Interactive checklist
    val stepChecks: List<Boolean> = listOf(false, false, false, false, false),
    val statusMessage: String? = null
)

class EsysPrepViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(EsysPrepUiState())
    val uiState: StateFlow<EsysPrepUiState> = _uiState.asStateFlow()

    fun selectTab(tab: EsysPrepTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateMapping(transform: (EsysMappingConfig) -> EsysMappingConfig) {
        _uiState.update { it.copy(mapping = transform(it.mapping)) }
    }

    fun updateSvtTarget(addr: String, variant: String) {
        _uiState.update { it.copy(svtTargetAddr = addr, svtVariantHint = variant) }
    }

    fun togglePatchClass(procClass: String) {
        _uiState.update { state ->
            when (procClass) {
                "CAFD" -> state.copy(patchCafd = !state.patchCafd)
                "BTLD" -> state.copy(patchBtld = !state.patchBtld)
                "SWFL" -> state.copy(patchSwfl = !state.patchSwfl)
                else -> state
            }
        }
    }

    fun toggleChecklistStep(index: Int) {
        _uiState.update { state ->
            val updated = state.stepChecks.toMutableList()
            if (index in updated.indices) updated[index] = !updated[index]
            state.copy(stepChecks = updated)
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun notify(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    fun loadSampleSvt() {
        _uiState.update {
            it.copy(
                svtFileName = "sample_SVT_ist_dme2-12.xml",
                svtIsSample = true,
                svtInputXml = EsysXmlProcessor.sampleSvtIstXml,
                svtTargetAddr = "12",
                svtVariantHint = "DME2",
                svtPatchResult = null,
                statusMessage = "Loaded sample DME2 SVT_ist.xml for dry-run testing."
            )
        }
    }

    fun patchCurrentSvt() {
        val state = _uiState.value
        val targets = buildSet {
            if (state.patchCafd) add("CAFD")
            if (state.patchBtld) add("BTLD")
            if (state.patchSwfl) add("SWFL")
        }
        if (targets.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Select at least one processClass (CAFD, BTLD, or SWFL).") }
            return
        }
        val result = EsysXmlProcessor.patchSvtIstXml(
            originalXml = state.svtInputXml,
            targetClasses = targets,
            targetDiagAddress = state.svtTargetAddr,
            targetVariantHint = state.svtVariantHint
        )
        _uiState.update {
            it.copy(
                svtPatchResult = result,
                statusMessage = result.error ?: "Patched ${result.changes.size} entries to Patchversion=000 on ${result.targetEcuUsed}."
            )
        }
    }

    fun importComponentXml(uri: Uri) {
        viewModelScope.launch {
            val content = readTextFromUri(uri) ?: return@launch
            val cfg = _uiState.value.mapping
            val (patched, inserted) = EsysXmlProcessor.insertMappingEntry(
                originalXml = content,
                entryXml = cfg.componentEntryXml,
                dedupeKey = cfg.normalizedKeyLower
            )
            _uiState.update {
                it.copy(
                    componentFileName = uri.lastPathSegment ?: "component_mapping.xml",
                    componentXmlPatched = patched,
                    statusMessage = if (inserted) "Inserted ${cfg.eeComponent} key=${cfg.normalizedKeyLower}."
                    else "Key ${cfg.normalizedKeyLower} already exists in file."
                )
            }
        }
    }

    fun importCvnPosXml(uri: Uri) {
        viewModelScope.launch {
            val content = readTextFromUri(uri) ?: return@launch
            val cfg = _uiState.value.mapping
            val (patched, inserted) = EsysXmlProcessor.insertMappingEntry(
                originalXml = content,
                entryXml = cfg.cvnPosEntryXml,
                dedupeKey = "BTLD-${cfg.normalizedKeyUpper}"
            )
            _uiState.update {
                it.copy(
                    cvnPosFileName = uri.lastPathSegment ?: "cvnpos.xml",
                    cvnPosXmlPatched = patched,
                    statusMessage = if (inserted) "Inserted BTLD-${cfg.normalizedKeyUpper} into cvnpos.xml preview."
                    else "BTLD-${cfg.normalizedKeyUpper} already exists in cvnpos.xml."
                )
            }
        }
    }

    fun importSvtIstXml(uri: Uri) {
        viewModelScope.launch {
            val content = readTextFromUri(uri) ?: return@launch
            _uiState.update {
                it.copy(
                    svtFileName = uri.lastPathSegment ?: "SVT_ist.xml",
                    svtIsSample = false,
                    svtInputXml = content,
                    svtPatchResult = null,
                    statusMessage = "Loaded SVT_ist XML (${content.length} chars). Tap Patch to 000."
                )
            }
        }
    }

    fun exportXmlToUri(xmlText: String, targetUri: Uri, label: String) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openOutputStream(targetUri)?.use { out ->
                        out.write(xmlText.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open output stream")
                }.isSuccess
            }
            _uiState.update {
                it.copy(statusMessage = if (ok) "Exported $label" else "Failed to export $label")
            }
        }
    }

    private suspend fun readTextFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Cannot open file")
        }.onFailure { err ->
            _uiState.update { it.copy(statusMessage = "Import failed: ${err.message}") }
        }.getOrNull()
    }
}
