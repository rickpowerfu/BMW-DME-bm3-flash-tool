package com.example.protocol

import java.util.Locale

data class EsysMappingConfig(
    val eeComponent: String = "DME-MEVD172G",
    val btldKeyHex: String = "00001A90",
    val ecuLabel: String = "DME2",
    val smac: Boolean = false,
    val byteOrder: String = "MSB",
    val cvnPosValue: String = "1",
    val targetDiagAddr: String = "12"
) {
    val normalizedKeyLower: String
        get() = btldKeyHex.trim().removePrefix("0x").removePrefix("0X")
            .filter { it.isLetterOrDigit() }
            .padStart(8, '0')
            .takeLast(8)
            .lowercase(Locale.US)

    val normalizedKeyUpper: String
        get() = normalizedKeyLower.uppercase(Locale.US)

    val componentEntryXml: String
        get() = """<entry smac="$smac" eeComponent="${eeComponent.trim()}" byteorder="${byteOrder.trim().uppercase(Locale.US)}" key="$normalizedKeyLower">${ecuLabel.trim()}</entry>"""

    val cvnPosEntryXml: String
        get() = """<entry key="BTLD-$normalizedKeyUpper">${cvnPosValue.trim().ifBlank { "1" }}</entry>"""
}

data class SvtPatchChange(
    val ecuNode: String,
    val processClass: String,
    val partId: String,
    val oldPatch: String,
    val newPatch: String = "000"
)

data class SvtPatchResult(
    val modifiedXml: String,
    val changes: List<SvtPatchChange>,
    val detectedEcuNodes: List<String>,
    val targetEcuUsed: String,
    val error: String? = null
)

object EsysXmlProcessor {

    val commonDmeComponents = listOf(
        "DME-MEVD172G",
        "DME-MEVD1728",
        "DME-MEVD172Y",
        "DME-MEVD1724",
        "DME-MG1CS003",
        "DME-MG1CS201",
        "DME-MSD85",
        "DME-MSD87",
        "DDE-EDC17C50"
    )

    val sampleSvtIstXml: String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<svt version="01">
    <ecu>
        <diagnosticAddress>12</diagnosticAddress>
        <baseVariant>DME2</baseVariant>
        <standardSVK>
            <partIdentification>
                <processClass>HWEL</processClass>
                <id>00001A90</id>
                <mainVersion>001</mainVersion>
                <subVersion>002</subVersion>
                <patchVersion>004</patchVersion>
            </partIdentification>
            <partIdentification>
                <processClass>CAFD</processClass>
                <id>000017BE</id>
                <mainVersion>005</mainVersion>
                <subVersion>022</subVersion>
                <patchVersion>013</patchVersion>
            </partIdentification>
            <partIdentification>
                <processClass>BTLD</processClass>
                <id>00001A90</id>
                <mainVersion>003</mainVersion>
                <subVersion>001</subVersion>
                <patchVersion>008</patchVersion>
            </partIdentification>
            <partIdentification>
                <processClass>SWFL</processClass>
                <id>00001A91</id>
                <mainVersion>004</mainVersion>
                <subVersion>010</subVersion>
                <patchVersion>019</patchVersion>
            </partIdentification>
            <partIdentification>
                <processClass>SWFL</processClass>
                <id>00001A92</id>
                <mainVersion>004</mainVersion>
                <subVersion>010</subVersion>
                <patchVersion>021</patchVersion>
            </partIdentification>
        </standardSVK>
    </ecu>
    <ecu>
        <diagnosticAddress>18</diagnosticAddress>
        <baseVariant>EGS</baseVariant>
        <standardSVK>
            <partIdentification>
                <processClass>BTLD</processClass>
                <id>00002310</id>
                <mainVersion>002</mainVersion>
                <subVersion>000</subVersion>
                <patchVersion>005</patchVersion>
            </partIdentification>
        </standardSVK>
    </ecu>
</svt>"""

    /**
     * Inserts a new `<entry ...>` line before the closing root tag if the key isn't already present.
     */
    fun insertMappingEntry(originalXml: String, entryXml: String, dedupeKey: String): Pair<String, Boolean> {
        if (originalXml.isBlank()) {
            return "<mapping>\n    $entryXml\n</mapping>" to true
        }
        if (originalXml.contains("key=\"$dedupeKey\"", ignoreCase = true)) {
            return originalXml to false
        }
        val closeRegex = Regex("</([A-Za-z0-9_:-]+)>\\s*$")
        val match = closeRegex.find(originalXml)
        return if (match != null) {
            val insertPos = match.range.first
            val prefix = originalXml.substring(0, insertPos).trimEnd()
            val suffix = originalXml.substring(insertPos)
            "$prefix\n    $entryXml\n$suffix" to true
        } else {
            "${originalXml.trimEnd()}\n$entryXml" to true
        }
    }

    /**
     * Patches CAFD, BTLD, and SWFL patch versions inside `<standardSVK>` for the target DME ECU
     * node to `000` (matching the E-Sys SVT_ist -> SVT_ist_mod one-shot programming workflow).
     */
    fun patchSvtIstXml(
        originalXml: String,
        targetClasses: Set<String> = setOf("CAFD", "BTLD", "SWFL"),
        targetDiagAddress: String = "12",
        targetVariantHint: String = "DME2"
    ): SvtPatchResult {
        if (originalXml.isBlank()) {
            return SvtPatchResult(
                modifiedXml = "",
                changes = emptyList(),
                detectedEcuNodes = emptyList(),
                targetEcuUsed = "—",
                error = "SVT XML is empty. Import an SVT_ist.xml file or load the sample."
            )
        }

        val ecuBlockRegex = Regex("<ecu\\b[^>]*>.*?</ecu>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val partBlockRegex = Regex("<partIdentification\\b[^>]*>.*?</partIdentification>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val diagRegex = Regex("<diagnosticAddress[^>]*>\\s*([^<\\s]+)\\s*</diagnosticAddress>", RegexOption.IGNORE_CASE)
        val baseVarRegex = Regex("<baseVariant[^>]*>\\s*([^<]+)\\s*</baseVariant>", RegexOption.IGNORE_CASE)
        val procClassRegex = Regex("<processClass[^>]*>\\s*([A-Za-z0-9_]+)\\s*</processClass>", RegexOption.IGNORE_CASE)
        val idRegex = Regex("<id[^>]*>\\s*([^<\\s]+)\\s*</id>", RegexOption.IGNORE_CASE)
        val patchTagRegex = Regex("(<patchVersion[^>]*>\\s*)([^<\\s]+)(\\s*</patchVersion>)", RegexOption.IGNORE_CASE)
        val patchAttrRegex = Regex("""(patchVersion\s*=\s*")([^"]+)(")""", RegexOption.IGNORE_CASE)

        val ecuMatches = ecuBlockRegex.findAll(originalXml).toList()
        val detectedNodes = mutableListOf<String>()
        val changes = mutableListOf<SvtPatchChange>()
        val normAddr = targetDiagAddress.trim().removePrefix("0x").removePrefix("0X").lowercase(Locale.US)
        val normHint = targetVariantHint.trim().lowercase(Locale.US)

        if (ecuMatches.isEmpty()) {
            // Fallback for fragment-style StandardSVK snippets without enclosing <ecu> tags
            var fragXml = originalXml
            fragXml = patchStandardSvkBlock(
                block = fragXml,
                ecuLabel = "${targetVariantHint}-$targetDiagAddress",
                targetClasses = targetClasses,
                partBlockRegex = partBlockRegex,
                procClassRegex = procClassRegex,
                idRegex = idRegex,
                patchTagRegex = patchTagRegex,
                patchAttrRegex = patchAttrRegex,
                changes = changes
            )
            return SvtPatchResult(
                modifiedXml = fragXml,
                changes = changes,
                detectedEcuNodes = listOf("${targetVariantHint}-$targetDiagAddress"),
                targetEcuUsed = "${targetVariantHint}-$targetDiagAddress",
                error = if (changes.isEmpty()) "No matching CAFD/BTLD/SWFL patchVersion tags found." else null
            )
        }

        val sb = StringBuilder(originalXml.length + 64)
        var cursor = 0
        var chosenLabel = "—"

        for (m in ecuMatches) {
            sb.append(originalXml, cursor, m.range.first)
            val ecuText = m.value
            val addr = diagRegex.find(ecuText)?.groupValues?.getOrNull(1)?.trim()?.lowercase(Locale.US) ?: ""
            val variant = baseVarRegex.find(ecuText)?.groupValues?.getOrNull(1)?.trim() ?: "ECU"
            val label = if (addr.isNotEmpty()) "${variant.lowercase(Locale.US)}-$addr" else variant.lowercase(Locale.US)
            detectedNodes.add(label)

            val isMatch = (normAddr.isNotEmpty() && addr == normAddr) ||
                (normHint.isNotEmpty() && variant.lowercase(Locale.US).contains(normHint))

            if (isMatch) {
                chosenLabel = label
                val svkRegex = Regex("<standardSVK\\b[^>]*>.*?</standardSVK>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                val svkMatch = svkRegex.find(ecuText)
                if (svkMatch != null) {
                    val patchedSvk = patchStandardSvkBlock(
                        block = svkMatch.value,
                        ecuLabel = label,
                        targetClasses = targetClasses,
                        partBlockRegex = partBlockRegex,
                        procClassRegex = procClassRegex,
                        idRegex = idRegex,
                        patchTagRegex = patchTagRegex,
                        patchAttrRegex = patchAttrRegex,
                        changes = changes
                    )
                    sb.append(ecuText.replaceRange(svkMatch.range, patchedSvk))
                } else {
                    sb.append(ecuText)
                }
            } else {
                sb.append(ecuText)
            }
            cursor = m.range.last + 1
        }
        sb.append(originalXml, cursor, originalXml.length)

        val err = when {
            chosenLabel == "—" -> "No ECU matched address 0x$targetDiagAddress or variant '$targetVariantHint'. Found: ${detectedNodes.joinToString()}"
            changes.isEmpty() -> "Matched $chosenLabel, but no CAFD/BTLD/SWFL patchVersion tags needed updating."
            else -> null
        }

        return SvtPatchResult(
            modifiedXml = sb.toString(),
            changes = changes,
            detectedEcuNodes = detectedNodes,
            targetEcuUsed = chosenLabel,
            error = err
        )
    }

    private fun patchStandardSvkBlock(
        block: String,
        ecuLabel: String,
        targetClasses: Set<String>,
        partBlockRegex: Regex,
        procClassRegex: Regex,
        idRegex: Regex,
        patchTagRegex: Regex,
        patchAttrRegex: Regex,
        changes: MutableList<SvtPatchChange>
    ): String {
        val upperTargets = targetClasses.map { it.uppercase(Locale.US) }.toSet()
        return partBlockRegex.replace(block) { partMatch ->
            val partText = partMatch.value
            val procClass = procClassRegex.find(partText)?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
                ?: return@replace partText
            if (procClass !in upperTargets) return@replace partText
            val partId = idRegex.find(partText)?.groupValues?.getOrNull(1) ?: "—"

            var updated = partText
            val tagMatch = patchTagRegex.find(updated)
            if (tagMatch != null) {
                val oldVal = tagMatch.groupValues[2]
                updated = updated.replaceRange(
                    tagMatch.range,
                    "${tagMatch.groupValues[1]}000${tagMatch.groupValues[3]}"
                )
                changes.add(SvtPatchChange(ecuLabel, procClass, partId, oldVal, "000"))
            } else {
                val attrMatch = patchAttrRegex.find(updated)
                if (attrMatch != null) {
                    val oldVal = attrMatch.groupValues[2]
                    updated = updated.replaceRange(
                        attrMatch.range,
                        "${attrMatch.groupValues[1]}000${attrMatch.groupValues[3]}"
                    )
                    changes.add(SvtPatchChange(ecuLabel, procClass, partId, oldVal, "000"))
                }
            }
            updated
        }
    }
}
