package com.example.protocol

import java.util.Locale
import kotlin.math.sin

enum class EdiabasCategory(val label: String) {
    STATUS("Status & PIDs"),
    ADAPTATIONS("Adaptations"),
    FAULTS("Fault Memory"),
    SESSION("Session / Reset")
}

enum class EdiabasDmeProfile(
    val sgbd: String,
    val engines: String,
    val description: String
) {
    MG1CS003("MG1CS003", "B58 Gen1 (F-Series)", "F30/F32/F22/G30 340i / M240i"),
    MG1CS201("MG1CS201", "B58TU / S58 (G-Series)", "G20 M340i / G80 M3 / G82 M4"),
    MEVD172G("MEVD172G", "N55 / S55 (F-Series)", "F30 335i / F87 M2 / F80 M3"),
    MEVD1728("MEVD1728", "S63TU / N63TU (V8)", "F10 M5 / F06 M6 / X5M"),
    MSD85("MSD85", "N54 / N63 (E/F-Series)", "E90 335i / E60 535i / F01"),
    DDE751("DDE751", "N47 / N57 / B57 (Diesel)", "330d / 335d / 530d / X5 30d")
}

data class EdiabasJob(
    val jobName: String,
    val title: String,
    val description: String,
    val category: EdiabasCategory,
    val udsRequest: ByteArray,
    val isDestructive: Boolean = false,
    val confirmationMessage: String? = null
)

data class EdiabasJobResult(
    val jobName: String,
    val sgbd: String,
    val jobStatus: String,
    val latencyMs: Long,
    val txHex: String,
    val rxHex: String,
    val fields: List<Pair<String, String>>,
    val isSimulated: Boolean,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class LiveSensorSnapshot(
    val rpm: Double? = null,
    val coolantTempC: Double? = null,
    val intakeTempC: Double? = null,
    val boostKpa: Double? = null,
    val throttlePct: Double? = null,
    val engineLoadPct: Double? = null,
    val batteryVoltageV: Double? = null,
    val ignitionDeg: Double? = null,
    val railPressureKpa: Double? = null,
    val timestampMs: Long = 0L,
    val isSimulated: Boolean = false
)

object EdiabasCatalog {

    val jobs: List<EdiabasJob> = listOf(
        // Identification & Status PIDs (UDS 0x22)
        EdiabasJob(
            jobName = "IDENT",
            title = "Read VIN / Hardware ID",
            description = "Queries DME DID 0xF190 (VIN) for ECU identity verification.",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF1.toByte(), 0x90.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_BORDNETZ",
            title = "Terminal 30 Voltage",
            description = "Reads control module supply voltage (DID 0xF442).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x42.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_MOTORDREHZAHL",
            title = "Engine RPM",
            description = "Reads live crankshaft speed (DID 0xF40C).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x0C.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_KUEHLMITTEL",
            title = "Coolant Temperature",
            description = "Reads ECT sensor value (DID 0xF405).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x05.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_ANSAUGLUFT",
            title = "Intake Air Temperature",
            description = "Reads charge-air / IAT temperature (DID 0xF40F).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x0F.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_LADELUFT",
            title = "Manifold / Boost Pressure",
            description = "Reads absolute intake manifold pressure (DID 0xF40B).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x0B.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_RAIL_PRESSURE",
            title = "High-Pressure Fuel Rail",
            description = "Reads direct-injection fuel rail pressure (DID 0xF423).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x23.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_LESEN_IGN_ADVANCE",
            title = "Ignition Timing Advance",
            description = "Reads cylinder 1 timing advance before TDC (DID 0xF40E).",
            category = EdiabasCategory.STATUS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x0E.toByte())
        ),
        // Adaptations & Service Routines (UDS 0x31)
        EdiabasJob(
            jobName = "STEUERN_RESET_ADAPTIONEN",
            title = "Reset All DME Adaptations",
            description = "Clears learned fuel, idle, knock, and throttle adaptation tables (Routine 0x0F00).",
            category = EdiabasCategory.ADAPTATIONS,
            udsRequest = byteArrayOf(0x31, 0x01, 0x0F, 0x00),
            isDestructive = true,
            confirmationMessage = "Reset all DME adaptations? Perform with ignition ON (KL15), engine OFF. Expect rough idle briefly during re-learn."
        ),
        EdiabasJob(
            jobName = "STEUERN_THROTTLE_RESET",
            title = "Reset Throttle / Valvetronic",
            description = "Re-learns electronic throttle body and Valvetronic end-stops (Routine 0x0F01).",
            category = EdiabasCategory.ADAPTATIONS,
            udsRequest = byteArrayOf(0x31, 0x01, 0x0F, 0x01),
            isDestructive = true,
            confirmationMessage = "Reset throttle & Valvetronic end-stop adaptations? Keep ignition ON (engine OFF) for 30s afterward."
        ),
        EdiabasJob(
            jobName = "STEUERN_FUEL_ADAPT_RESET",
            title = "Reset Lambda & Fuel Trims",
            description = "Zeros LTFT/STFT mixture adaptation values (Routine 0x0F02).",
            category = EdiabasCategory.ADAPTATIONS,
            udsRequest = byteArrayOf(0x31, 0x01, 0x0F, 0x02),
            isDestructive = true,
            confirmationMessage = "Reset fuel trim and oxygen-sensor mixture adaptations?"
        ),
        EdiabasJob(
            jobName = "STEUERN_OCTANE_ADAPT_RESET",
            title = "Reset Knock / Octane Learn",
            description = "Resets octane rating & knock-retard adaptation after fueling changes (Routine 0x0F03).",
            category = EdiabasCategory.ADAPTATIONS,
            udsRequest = byteArrayOf(0x31, 0x01, 0x0F, 0x03),
            isDestructive = true,
            confirmationMessage = "Reset knock and octane rating adaptation tables?"
        ),
        EdiabasJob(
            jobName = "STEUERN_INJECTOR_LEARN",
            title = "Reset Smooth-Running Learn",
            description = "Clears injector flow compensation & idle smoothness values (Routine 0x0F04).",
            category = EdiabasCategory.ADAPTATIONS,
            udsRequest = byteArrayOf(0x31, 0x01, 0x0F, 0x04),
            isDestructive = true,
            confirmationMessage = "Reset injector smooth-running compensation values?"
        ),
        EdiabasJob(
            jobName = "STEUERN_TRANSPORT_MODE_OFF",
            title = "Disable Transport Mode",
            description = "Clears factory/dealer transport mode flag on DME (Routine 0x0F0C).",
            category = EdiabasCategory.ADAPTATIONS,
            udsRequest = byteArrayOf(0x31, 0x01, 0x0F, 0x0C),
            isDestructive = true,
            confirmationMessage = "Send routine to disable DME transport mode?"
        ),
        // Fault Memory & Readiness
        EdiabasJob(
            jobName = "FS_LESEN",
            title = "Read Fault Memory (FS)",
            description = "Queries stored & pending DME diagnostic trouble codes (0x19 0x02 0xFF).",
            category = EdiabasCategory.FAULTS,
            udsRequest = byteArrayOf(0x19, 0x02, 0xFF.toByte())
        ),
        EdiabasJob(
            jobName = "STATUS_READINESS",
            title = "OBD Readiness Monitors",
            description = "Reads MIL lamp state, DTC count, and emissions readiness bitmask (DID 0xF401).",
            category = EdiabasCategory.FAULTS,
            udsRequest = byteArrayOf(0x22, 0xF4.toByte(), 0x01.toByte())
        ),
        EdiabasJob(
            jobName = "FS_LOESCHEN",
            title = "Clear Fault Memory (FS)",
            description = "Erases all stored DTCs and freeze-frame entries from DME (0x14 FF FF FF).",
            category = EdiabasCategory.FAULTS,
            udsRequest = byteArrayOf(0x14, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()),
            isDestructive = true,
            confirmationMessage = "Clear all DME fault codes and reset emissions readiness monitors?"
        ),
        // Session & Reset
        EdiabasJob(
            jobName = "DIAG_SESSION_EXTENDED",
            title = "Extended Diagnostic Session",
            description = "Switches DME into UDS Extended Session (0x10 0x03) for service routines.",
            category = EdiabasCategory.SESSION,
            udsRequest = byteArrayOf(0x10, 0x03)
        ),
        EdiabasJob(
            jobName = "DIAG_SESSION_DEFAULT",
            title = "Default Diagnostic Session",
            description = "Returns DME to standard UDS Default Session (0x10 0x01).",
            category = EdiabasCategory.SESSION,
            udsRequest = byteArrayOf(0x10, 0x01)
        ),
        EdiabasJob(
            jobName = "TESTER_PRESENT",
            title = "TesterPresent Keep-Alive",
            description = "Prevents diagnostic session timeout (0x3E 0x00).",
            category = EdiabasCategory.SESSION,
            udsRequest = byteArrayOf(0x3E, 0x00)
        ),
        EdiabasJob(
            jobName = "STEUERGERAETE_RESET_SOFT",
            title = "Soft ECU Reset",
            description = "Restarts DME application layer without cutting bus power (0x11 0x03).",
            category = EdiabasCategory.SESSION,
            udsRequest = byteArrayOf(0x11, 0x03),
            isDestructive = true,
            confirmationMessage = "Trigger a soft DME reset (0x11 0x03)?"
        ),
        EdiabasJob(
            jobName = "STEUERGERAETE_RESET",
            title = "Hard ECU Reset",
            description = "Full DME hardware reboot (0x11 0x01). Engine must be OFF.",
            category = EdiabasCategory.SESSION,
            udsRequest = byteArrayOf(0x11, 0x01),
            isDestructive = true,
            confirmationMessage = "Trigger a hard DME reboot (0x11 0x01)? Confirm engine is OFF."
        )
    )

    val liveSensorPids: List<Pair<String, ByteArray>> = listOf(
        "rpm" to byteArrayOf(0x22, 0xF4.toByte(), 0x0C),
        "coolant" to byteArrayOf(0x22, 0xF4.toByte(), 0x05),
        "iat" to byteArrayOf(0x22, 0xF4.toByte(), 0x0F),
        "boost" to byteArrayOf(0x22, 0xF4.toByte(), 0x0B),
        "throttle" to byteArrayOf(0x22, 0xF4.toByte(), 0x11),
        "load" to byteArrayOf(0x22, 0xF4.toByte(), 0x04),
        "voltage" to byteArrayOf(0x22, 0xF4.toByte(), 0x42),
        "ign" to byteArrayOf(0x22, 0xF4.toByte(), 0x0E),
        "rail" to byteArrayOf(0x22, 0xF4.toByte(), 0x23)
    )

    fun decodeResponse(
        job: EdiabasJob,
        sgbd: String,
        response: ByteArray,
        latencyMs: Long,
        isSimulated: Boolean
    ): EdiabasJobResult {
        val txHex = HsfzCodec.toHexString(job.udsRequest, 24)
        val rxHex = HsfzCodec.toHexString(response, 32)
        val first = response.firstOrNull()?.toInt()?.and(0xFF) ?: -1

        if (first == 0x7F && response.size >= 3) {
            val nrc = response[2].toInt() and 0xFF
            return EdiabasJobResult(
                jobName = job.jobName,
                sgbd = sgbd,
                jobStatus = "ERROR_ECU_NRC",
                latencyMs = latencyMs,
                txHex = txHex,
                rxHex = rxHex,
                fields = listOf(
                    "JOB_STATUS" to "ERROR_ECU_NRC",
                    "NRC_CODE" to String.format("0x%02X", nrc),
                    "NRC_TEXT" to HsfzCodec.decodeNrc(nrc)
                ),
                isSimulated = isSimulated,
                isError = true
            )
        }

        val fields = mutableListOf(
            "JOB_STATUS" to "OKAY",
            "SGBD" to sgbd
        )

        when (job.jobName) {
            "IDENT" -> {
                val vin = if (response.size > 3) {
                    String(response.copyOfRange(3, response.size), Charsets.US_ASCII).trim().filter { it.isLetterOrDigit() }
                } else "—"
                fields.add("STAT_FGNR" to vin.ifBlank { "—" })
            }
            "STATUS_LESEN_BORDNETZ" -> {
                parseTwoByteUnsigned(response)?.let { mv ->
                    fields.add("STAT_UBATT_WERT" to String.format(Locale.US, "%.2f V", mv / 1000.0))
                }
            }
            "STATUS_LESEN_MOTORDREHZAHL" -> {
                parseTwoByteUnsigned(response)?.let { raw ->
                    fields.add("STAT_NMOT_WERT" to String.format(Locale.US, "%.0f rpm", raw / 4.0))
                }
            }
            "STATUS_LESEN_KUEHLMITTEL" -> {
                parseOneByteUnsigned(response)?.let { a ->
                    val c = a - 40
                    fields.add("STAT_TMOT_WERT" to "$c °C (${c * 9 / 5 + 32} °F)")
                }
            }
            "STATUS_LESEN_ANSAUGLUFT" -> {
                parseOneByteUnsigned(response)?.let { a ->
                    val c = a - 40
                    fields.add("STAT_TANS_WERT" to "$c °C (${c * 9 / 5 + 32} °F)")
                }
            }
            "STATUS_LESEN_LADELUFT" -> {
                parseOneByteUnsigned(response)?.let { kpa ->
                    val relPsi = (kpa - 101.325) * 0.145038
                    fields.add("STAT_MAP_ABS" to "$kpa kPa")
                    fields.add("STAT_BOOST_REL" to String.format(Locale.US, "%+.1f psi", relPsi))
                }
            }
            "STATUS_LESEN_RAIL_PRESSURE" -> {
                parseTwoByteUnsigned(response)?.let { raw ->
                    val kpa = raw * 10.0
                    fields.add("STAT_PRL_WERT" to String.format(Locale.US, "%.0f kPa (%.1f bar)", kpa, kpa / 100.0))
                }
            }
            "STATUS_LESEN_IGN_ADVANCE" -> {
                parseOneByteUnsigned(response)?.let { a ->
                    fields.add("STAT_ZW_WERT" to String.format(Locale.US, "%.1f °BTDC", a / 2.0 - 64.0))
                }
            }
            "STATUS_READINESS" -> {
                if (response.size >= 7) {
                    val b0 = response[3].toInt() and 0xFF
                    val milOn = (b0 and 0x80) != 0
                    val dtcCount = b0 and 0x7F
                    fields.add("STAT_MIL" to if (milOn) "ON" else "OFF")
                    fields.add("STAT_DTC_COUNT" to "$dtcCount")
                    fields.add("STAT_MONITORS_HEX" to HsfzCodec.toHexString(response.copyOfRange(4, minOf(7, response.size)), 4))
                }
            }
            "FS_LESEN" -> {
                val dtcs = HsfzCodec.parseDtcResponse(response)
                fields.add("F_ORT_ANZAHL" to "${dtcs.size}")
                dtcs.take(6).forEachIndexed { idx, dtc ->
                    fields.add("F_ORT_${idx + 1}" to "0x${dtc.codeHex} — ${dtc.description}")
                }
            }
            "FS_LOESCHEN" -> {
                fields.add("RESULT" to "Fault memory cleared (0x54)")
            }
            else -> {
                if (first == 0x71) fields.add("ROUTINE_ACK" to "Completed (0x71)")
                else if (first == 0x50) fields.add("SESSION_ACK" to "Active (0x50)")
                else if (first == 0x51) fields.add("RESET_ACK" to "Reboot initiated (0x51)")
                else if (first == 0x7E) fields.add("KEEP_ALIVE" to "TesterPresent OK (0x7E)")
            }
        }

        return EdiabasJobResult(
            jobName = job.jobName,
            sgbd = sgbd,
            jobStatus = "OKAY",
            latencyMs = latencyMs,
            txHex = txHex,
            rxHex = rxHex,
            fields = fields,
            isSimulated = isSimulated
        )
    }

    fun simulateJobResponse(job: EdiabasJob): ByteArray {
        return when (job.jobName) {
            "IDENT" -> byteArrayOf(0x62, 0xF1.toByte(), 0x90.toByte()) +
                "WBA8B7G59HK001234".toByteArray(Charsets.US_ASCII)
            "STATUS_LESEN_BORDNETZ" -> byteArrayOf(0x62, 0xF4.toByte(), 0x42, 0x33, 0x2C) // 13.10 V
            "STATUS_LESEN_MOTORDREHZAHL" -> byteArrayOf(0x62, 0xF4.toByte(), 0x0C, 0x0A, 0xC8.toByte()) // 690 rpm
            "STATUS_LESEN_KUEHLMITTEL" -> byteArrayOf(0x62, 0xF4.toByte(), 0x05, 0x82.toByte()) // 90 C
            "STATUS_LESEN_ANSAUGLUFT" -> byteArrayOf(0x62, 0xF4.toByte(), 0x0F, 0x4A) // 34 C
            "STATUS_LESEN_LADELUFT" -> byteArrayOf(0x62, 0xF4.toByte(), 0x0B, 0x67) // 103 kPa (~0.3 psi)
            "STATUS_LESEN_RAIL_PRESSURE" -> byteArrayOf(0x62, 0xF4.toByte(), 0x23, 0x05, 0xDC.toByte()) // 15000 kPa (150 bar)
            "STATUS_LESEN_IGN_ADVANCE" -> byteArrayOf(0x62, 0xF4.toByte(), 0x0E, 0x92.toByte()) // 9.0 deg
            "STATUS_READINESS" -> byteArrayOf(0x62, 0xF4.toByte(), 0x01, 0x02, 0x07, 0xE5.toByte(), 0x00)
            "FS_LESEN" -> byteArrayOf(
                0x59, 0x02, 0xFF.toByte(),
                0x12, 0x04, 0x08, 0x28,
                0x13, 0x0F, 0x20, 0x24
            )
            "FS_LOESCHEN" -> byteArrayOf(0x54)
            "DIAG_SESSION_EXTENDED" -> byteArrayOf(0x50, 0x03, 0x00, 0x32, 0x01, 0xF4.toByte())
            "DIAG_SESSION_DEFAULT" -> byteArrayOf(0x50, 0x01, 0x00, 0x32, 0x01, 0xF4.toByte())
            "TESTER_PRESENT" -> byteArrayOf(0x7E, 0x00)
            "STEUERGERAETE_RESET_SOFT" -> byteArrayOf(0x51, 0x03)
            "STEUERGERAETE_RESET" -> byteArrayOf(0x51, 0x01)
            else -> byteArrayOf(0x71, 0x01, job.udsRequest.getOrElse(2) { 0x0F }, job.udsRequest.getOrElse(3) { 0x00 })
        }
    }

    fun simulateLiveSnapshot(tick: Long): LiveSensorSnapshot {
        val phase = tick * 0.45
        return LiveSensorSnapshot(
            rpm = 685.0 + sin(phase) * 28.0,
            coolantTempC = 91.0 + sin(phase * 0.2) * 1.5,
            intakeTempC = 34.0 + sin(phase * 0.3) * 1.0,
            boostKpa = 101.0 + sin(phase * 0.6) * 4.0,
            throttlePct = 4.3 + sin(phase) * 0.8,
            engineLoadPct = 18.5 + sin(phase * 0.7) * 2.5,
            batteryVoltageV = 13.85 + sin(phase * 0.35) * 0.12,
            ignitionDeg = 8.5 + sin(phase * 0.8) * 1.8,
            railPressureKpa = 14950.0 + sin(phase * 0.5) * 320.0,
            timestampMs = System.currentTimeMillis(),
            isSimulated = true
        )
    }

    fun parseOneByteUnsigned(response: ByteArray): Int? =
        if (response.size >= 4 && (response[0].toInt() and 0xFF) == 0x62) {
            response[3].toInt() and 0xFF
        } else null

    fun parseTwoByteUnsigned(response: ByteArray): Int? =
        if (response.size >= 5 && (response[0].toInt() and 0xFF) == 0x62) {
            ((response[3].toInt() and 0xFF) shl 8) or (response[4].toInt() and 0xFF)
        } else null
}
