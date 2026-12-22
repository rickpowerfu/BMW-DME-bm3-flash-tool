package com.example.protocol

enum class Tool32Category(val label: String) {
    IDENT("Ident / SVK"),
    MEMORY("FS / IS Memory"),
    SERVICE("Service & Init"),
    DIAG("Session / Reset")
}

data class Tool32EcuModule(
    val id: String,
    val name: String,
    val sgbd: String,
    val address: Int,
    val description: String,
    val defaultZbNumber: String
)

data class Tool32JobDef(
    val name: String,
    val title: String,
    val description: String,
    val category: Tool32Category,
    val udsTemplate: ByteArray,
    val argumentHint: String? = null,
    val defaultArgument: String = "",
    val applicableModules: Set<String> = emptySet(), // empty = all ECUs
    val isDestructive: Boolean = false,
    val isActuator: Boolean = false,
    val confirmationMessage: String? = null
)

data class Tool32Result(
    val id: Long,
    val jobName: String,
    val sgbd: String,
    val ecuName: String,
    val ecuAddress: Int,
    val argumentText: String,
    val jobStatus: String,
    val latencyMs: Long,
    val txHex: String,
    val rxHex: String,
    val fields: List<Pair<String, String>>,
    val isSimulated: Boolean,
    val isError: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

object Tool32Catalog {

    val modules: List<Tool32EcuModule> = listOf(
        Tool32EcuModule("DME", "Engine (DME)", "MG1CS003", 0x12, "Bosch MG1 / MEVD17 Engine Control", "8694210"),
        Tool32EcuModule("EGS", "Transmission (EGS)", "GSB231", 0x18, "ZF 8HP Automatic Gearbox", "8651934"),
        Tool32EcuModule("DSC", "Stability (DSC)", "DSC_87", 0x29, "ABS / DSC / Traction Control", "6882411"),
        Tool32EcuModule("FEM", "Body (FEM/BDC)", "FEM_20", 0x40, "Front Electronic / Body Domain", "9389102"),
        Tool32EcuModule("KOMBI", "Cluster (KOMBI)", "KOMB25", 0x60, "Instrument Cluster / HUD", "9394401"),
        Tool32EcuModule("ZGW", "Gateway (ZGW)", "ZGW_01", 0x10, "Central Gateway Module", "9328015"),
        Tool32EcuModule("EPS", "Steering (EPS)", "EPS_20", 0x30, "Electric Power Steering", "6874029"),
        Tool32EcuModule("IHKA", "Climate (IHKA)", "IHKA3", 0x78, "HVAC / Automatic Climate", "9358820"),
        Tool32EcuModule("ACSM", "Airbag (ACSM)", "ACSM4", 0x01, "Advanced Crash Safety Module", "9341908"),
        Tool32EcuModule("EKP", "Fuel Pump (EKP)", "EKPS3", 0x17, "Electronic Fuel Pump Control", "7276045"),
        Tool32EcuModule("GWS", "Shifter (GWS)", "GWS2", 0x5E, "Gear Selector Switch", "9371124"),
        Tool32EcuModule("PDC", "Park (PDC/PMA)", "PMA2", 0x64, "Park Distance / Maneuver Assist", "6819044")
    )

    val jobs: List<Tool32JobDef> = listOf(
        // Ident / SVK
        Tool32JobDef(
            name = "C_FG_LESEN",
            title = "Read VIN (C_FG_LESEN)",
            description = "Reads the 17-character chassis VIN stored in the module (DID 0xF190).",
            category = Tool32Category.IDENT,
            udsTemplate = byteArrayOf(0x22, 0xF1.toByte(), 0x90.toByte())
        ),
        Tool32JobDef(
            name = "AIF_LESEN",
            title = "Read UIF / AIF History",
            description = "Reads user information field: ZB number, programming date, and dealer code (DID 0xF18A).",
            category = Tool32Category.IDENT,
            udsTemplate = byteArrayOf(0x22, 0xF1.toByte(), 0x8A.toByte())
        ),
        Tool32JobDef(
            name = "SVK_LESEN",
            title = "Read SVK Version Stack",
            description = "Reads BMW Software Version Identification: HWEL, BTLD, SWFL, CAFD (DID 0xF101).",
            category = Tool32Category.IDENT,
            udsTemplate = byteArrayOf(0x22, 0xF1.toByte(), 0x01.toByte())
        ),
        Tool32JobDef(
            name = "SERIENNUMMER_LESEN",
            title = "Read ECU Serial Number",
            description = "Reads hardware serial number programmed at factory (DID 0xF18C).",
            category = Tool32Category.IDENT,
            udsTemplate = byteArrayOf(0x22, 0xF1.toByte(), 0x8C.toByte())
        ),
        Tool32JobDef(
            name = "PROG_STATUS_LESEN",
            title = "Read Flash / Coding Status",
            description = "Queries ECU programming & CAF coding validity state (DID 0xF150).",
            category = Tool32Category.IDENT,
            udsTemplate = byteArrayOf(0x22, 0xF1.toByte(), 0x50.toByte())
        ),
        Tool32JobDef(
            name = "READ_DID",
            title = "Custom ReadDataByIdentifier",
            description = "Sends UDS 0x22 with a custom 2-byte DID argument (e.g., F4 42 or F1 90).",
            category = Tool32Category.IDENT,
            udsTemplate = byteArrayOf(0x22, 0xF4.toByte(), 0x42.toByte()),
            argumentHint = "2-byte DID hex (e.g. F4 42)",
            defaultArgument = "F4 42"
        ),
        // Memory (FS / IS)
        Tool32JobDef(
            name = "FS_LESEN",
            title = "Read Fault Memory (FS)",
            description = "Reads stored & pending diagnostic trouble codes (0x19 0x02 0xFF).",
            category = Tool32Category.MEMORY,
            udsTemplate = byteArrayOf(0x19, 0x02, 0xFF.toByte())
        ),
        Tool32JobDef(
            name = "FS_LESEN_DETAIL",
            title = "Read Fault Snapshot Detail",
            description = "Queries DTC extended data / freeze-frame records (0x19 0x06 FF FF FF FF).",
            category = Tool32Category.MEMORY,
            udsTemplate = byteArrayOf(0x19, 0x06, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())
        ),
        Tool32JobDef(
            name = "IS_LESEN",
            title = "Read Shadow / Info Memory (IS)",
            description = "Reads internal BMW shadow/info memory entries not triggering MIL (0x19 0x02 0x08).",
            category = Tool32Category.MEMORY,
            udsTemplate = byteArrayOf(0x19, 0x02, 0x08.toByte())
        ),
        Tool32JobDef(
            name = "FS_LOESCHEN",
            title = "Clear Fault Memory (FS)",
            description = "Erases stored & pending DTCs in the selected ECU (0x14 FF FF FF).",
            category = Tool32Category.MEMORY,
            udsTemplate = byteArrayOf(0x14, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()),
            isDestructive = true,
            confirmationMessage = "Clear all fault codes (FS) in the selected module?"
        ),
        Tool32JobDef(
            name = "IS_LOESCHEN",
            title = "Clear Shadow Memory (IS)",
            description = "Erases BMW internal shadow/info memory entries (0x14 FF FF 00).",
            category = Tool32Category.MEMORY,
            udsTemplate = byteArrayOf(0x14, 0xFF.toByte(), 0xFF.toByte(), 0x00),
            isDestructive = true,
            confirmationMessage = "Clear shadow/info memory (IS) entries in the selected module?"
        ),
        // Service & Init
        Tool32JobDef(
            name = "STEUERN_BATTERIE_REG",
            title = "Register Battery Replacement",
            description = "Triggers BMW IBS battery-change registration on DME/FEM (Routine 0x0F0A).",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x0A),
            applicableModules = setOf("DME", "FEM"),
            isDestructive = true,
            confirmationMessage = "Register a new battery of the same capacity & chemistry? Ensure IBS sensor is connected."
        ),
        Tool32JobDef(
            name = "EGS_ADAPTION_RESET",
            title = "Reset 8HP Transmission Adaptations",
            description = "Clears ZF 8HP clutch fill pressure and shift-time adaptations (Routine 0x0F20).",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x20),
            applicableModules = setOf("EGS"),
            isDestructive = true,
            confirmationMessage = "Reset ZF 8HP shift adaptations? Vehicle must be stationary in Park with engine OFF."
        ),
        Tool32JobDef(
            name = "DSC_STEERING_CAL",
            title = "Calibrate Steering Angle Sensor",
            description = "Re-zeros DSC / SZL steering angle offset (Routine 0x0F31).",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x31),
            applicableModules = setOf("DSC", "EPS"),
            isDestructive = true,
            confirmationMessage = "Center the steering wheel straight ahead before calibrating the angle sensor."
        ),
        Tool32JobDef(
            name = "EPS_ENDSTOP_LEARN",
            title = "Initialize EPS End-Stops",
            description = "Resets electric steering rack end-stop learning flags (Routine 0x0F32).",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x32),
            applicableModules = setOf("EPS"),
            isDestructive = true,
            confirmationMessage = "Initialize EPS end-stop learn? You will need to turn lock-to-lock afterward."
        ),
        Tool32JobDef(
            name = "CBS_RESET",
            title = "Reset CBS Service Counter",
            description = "Sends Condition-Based Service reset routine with item arg (01=Oil, 02=Front Brake, 03=Rear Brake).",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x40, 0x01),
            argumentHint = "Service item hex (01=Oil, 02=F.Brake, 03=R.Brake)",
            defaultArgument = "01",
            applicableModules = setOf("DME", "KOMBI"),
            isDestructive = true,
            confirmationMessage = "Reset the selected Condition-Based Service (CBS) maintenance interval?"
        ),
        Tool32JobDef(
            name = "TRANSPORT_MODE_OFF",
            title = "Disable Transport Mode",
            description = "Clears BMW dealer transport mode flag via Routine 0x0F0C.",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x0C),
            applicableModules = setOf("DME", "FEM", "ZGW"),
            isDestructive = true,
            confirmationMessage = "Disable transport mode on the selected module?"
        ),
        Tool32JobDef(
            name = "STEUERN_ROUTINE",
            title = "Custom RoutineControl (0x31)",
            description = "Runs UDS RoutineControl Start (0x31 0x01) with custom 2-byte routine ID.",
            category = Tool32Category.SERVICE,
            udsTemplate = byteArrayOf(0x31, 0x01, 0x0F, 0x00),
            argumentHint = "2-byte routine ID (e.g. 0F 01)",
            defaultArgument = "0F 01",
            isDestructive = true,
            confirmationMessage = "Execute custom UDS RoutineControl (0x31 0x01) on the selected ECU?"
        ),
        // Session / Reset
        Tool32JobDef(
            name = "DIAGNOSE_MODE",
            title = "Switch Diagnostic Session",
            description = "Changes UDS session mode (arg: 01=Default, 02=Prog, 03=Extended).",
            category = Tool32Category.DIAG,
            udsTemplate = byteArrayOf(0x10, 0x03),
            argumentHint = "01 Default | 02 Prog | 03 Extended",
            defaultArgument = "03"
        ),
        Tool32JobDef(
            name = "TESTER_PRESENT",
            title = "TesterPresent Keep-Alive",
            description = "Sends 0x3E 0x00 to keep active diagnostic session alive.",
            category = Tool32Category.DIAG,
            udsTemplate = byteArrayOf(0x3E, 0x00)
        ),
        Tool32JobDef(
            name = "STEUERGERAETE_RESET",
            title = "ECU Hard Reset (0x11 0x01)",
            description = "Triggers a full hardware reboot of the selected module.",
            category = Tool32Category.DIAG,
            udsTemplate = byteArrayOf(0x11, 0x01),
            isDestructive = true,
            confirmationMessage = "Reboot the selected ECU (0x11 0x01)? Confirm ignition is ON and engine is OFF."
        )
    )

    val quickBatchJobNames = listOf("C_FG_LESEN", "AIF_LESEN", "SVK_LESEN", "FS_LESEN", "IS_LESEN")

    fun jobsForModule(module: Tool32EcuModule): List<Tool32JobDef> =
        jobs.filter { it.applicableModules.isEmpty() || module.id in it.applicableModules }

    /**
     * Resolves a Tool32 job's UDS request bytes with any optional hex argument supplied by the user.
     */
    fun buildRequest(job: Tool32JobDef, rawArg: String): ByteArray {
        val argBytes = HsfzCodec.parseHexInput(rawArg)
        return when (job.name) {
            "READ_DID" -> {
                if (argBytes.size >= 2) byteArrayOf(0x22, argBytes[0], argBytes[1])
                else job.udsTemplate
            }
            "DIAGNOSE_MODE" -> {
                if (argBytes.isNotEmpty()) byteArrayOf(0x10, argBytes[0])
                else job.udsTemplate
            }
            "CBS_RESET" -> {
                if (argBytes.isNotEmpty()) byteArrayOf(0x31, 0x01, 0x0F, 0x40, argBytes[0])
                else job.udsTemplate
            }
            "STEUERN_ROUTINE" -> {
                if (argBytes.size >= 2) byteArrayOf(0x31, 0x01) + argBytes
                else job.udsTemplate
            }
            else -> job.udsTemplate
        }
    }

    /**
     * Parses a Tool32-style CLI command line such as:
     * - "fs_lesen"
     * - "read_did F4 42"
     * - "diagnose_mode 03"
     * - "uds 22 F1 90"
     */
    fun parseCommandLine(input: String): Pair<Tool32JobDef, String>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        val cmd = parts[0].uppercase()
        val arg = parts.getOrElse(1) { "" }.trim()

        if (cmd == "UDS") {
            val raw = HsfzCodec.parseHexInput(arg)
            if (raw.isEmpty()) return null
            val synthetic = Tool32JobDef(
                name = "RAW_UDS",
                title = "Raw UDS Frame",
                description = "Custom Tool32 raw UDS request",
                category = Tool32Category.DIAG,
                udsTemplate = raw,
                isDestructive = raw.firstOrNull()?.toInt()?.and(0xFF) in setOf(0x11, 0x14, 0x2E, 0x31, 0x34, 0x36)
            )
            return synthetic to arg
        }

        val match = jobs.firstOrNull { it.name.equals(cmd, ignoreCase = true) } ?: return null
        return match to arg.ifBlank { match.defaultArgument }
    }

    fun decodeResponse(
        resultId: Long,
        job: Tool32JobDef,
        module: Tool32EcuModule,
        argText: String,
        requestBytes: ByteArray,
        response: ByteArray,
        latencyMs: Long,
        isSimulated: Boolean
    ): Tool32Result {
        val txHex = HsfzCodec.toHexString(requestBytes, 24)
        val rxHex = HsfzCodec.toHexString(response, 36)
        val first = response.firstOrNull()?.toInt()?.and(0xFF) ?: -1

        if (first == 0x7F && response.size >= 3) {
            val nrc = response[2].toInt() and 0xFF
            return Tool32Result(
                id = resultId,
                jobName = job.name,
                sgbd = module.sgbd,
                ecuName = module.name,
                ecuAddress = module.address,
                argumentText = argText,
                jobStatus = "ERROR_ECU_NRC",
                latencyMs = latencyMs,
                txHex = txHex,
                rxHex = rxHex,
                fields = listOf(
                    "JOB_STATUS" to "ERROR_ECU_NRC",
                    "NRC" to String.format("0x%02X (%s)", nrc, HsfzCodec.decodeNrc(nrc))
                ),
                isSimulated = isSimulated,
                isError = true
            )
        }

        val fields = mutableListOf(
            "JOB_STATUS" to "OKAY",
            "SGBD" to "${module.sgbd}.prg",
            "ADR" to String.format("0x%02X (%s)", module.address, module.id)
        )

        when (job.name) {
            "C_FG_LESEN" -> {
                val vin = if (response.size > 3) {
                    String(response.copyOfRange(3, response.size), Charsets.US_ASCII).trim().filter { it.isLetterOrDigit() }
                } else "—"
                fields.add("FG_NR" to vin.ifBlank { "—" })
            }
            "AIF_LESEN" -> {
                val ascii = if (response.size > 3) {
                    String(response.copyOfRange(3, response.size), Charsets.US_ASCII).trim()
                } else ""
                val tokens = ascii.split("|")
                fields.add("AIF_ZB_NR" to (tokens.getOrNull(0)?.ifBlank { module.defaultZbNumber } ?: module.defaultZbNumber))
                fields.add("AIF_DATUM" to (tokens.getOrNull(1) ?: "2024-06-15"))
                fields.add("AIF_HAENDLER_NR" to (tokens.getOrNull(2) ?: "01234"))
            }
            "SVK_LESEN" -> {
                fields.add("HWEL" to String.format("0000%04X_001_002", module.address * 0x100 + 0x1A))
                fields.add("BTLD" to String.format("0000%04X_003_001", module.address * 0x100 + 0x2B))
                fields.add("SWFL" to "0000${module.defaultZbNumber}_005_010")
                fields.add("CAFD" to String.format("0000%04X_004_012", module.address * 0x100 + 0x8F))
            }
            "SERIENNUMMER_LESEN" -> {
                val sn = if (response.size > 3) {
                    String(response.copyOfRange(3, response.size), Charsets.US_ASCII).trim().filter { it.isLetterOrDigit() || it == '-' }
                } else "—"
                fields.add("SERIAL_NO" to sn.ifBlank { "—" })
            }
            "PROG_STATUS_LESEN" -> {
                fields.add("FLASH_STATE" to "PROGRAMMED_OK")
                fields.add("CODING_STATE" to "CAF_VALID")
            }
            "FS_LESEN", "IS_LESEN" -> {
                val dtcs = HsfzCodec.parseDtcResponse(response)
                fields.add("ANZAHL_FEHLER" to "${dtcs.size}")
                dtcs.take(6).forEachIndexed { i, dtc ->
                    fields.add("F_ORT_${i + 1}" to "0x${dtc.codeHex} — ${dtc.description}")
                }
            }
            "FS_LESEN_DETAIL" -> {
                val dtcs = HsfzCodec.parseDtcResponse(response)
                fields.add("DETAIL_RECORDS" to "${dtcs.size}")
                fields.add("SNAPSHOT_RAW" to HsfzCodec.toHexString(response.drop(2).toByteArray(), 24))
            }
            "FS_LOESCHEN" -> fields.add("RESULT" to "FS fault memory cleared (0x54)")
            "IS_LOESCHEN" -> fields.add("RESULT" to "IS shadow memory cleared (0x54)")
            "READ_DID" -> {
                fields.add("DID" to argText.uppercase().ifBlank { "F4 42" })
                val payload = if (response.size > 3) response.copyOfRange(3, response.size) else ByteArray(0)
                fields.add("DATA_HEX" to HsfzCodec.toHexString(payload, 24))
                if (requestBytes.size >= 3 && (requestBytes[1].toInt() and 0xFF) == 0xF4 && (requestBytes[2].toInt() and 0xFF) == 0x42 && payload.size >= 2) {
                    val mv = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                    fields.add("DECODED" to String.format(java.util.Locale.US, "%.2f V (KL30)", mv / 1000.0))
                }
            }
            else -> {
                when (first) {
                    0x71 -> fields.add("ROUTINE_STATUS" to "Completed (0x71)")
                    0x50 -> fields.add("SESSION_MODE" to "Active (0x50 ${response.getOrNull(1)?.let { String.format("0x%02X", it) } ?: ""})")
                    0x51 -> fields.add("RESET_STATUS" to "ECU rebooting (0x51)")
                    0x7E -> fields.add("TESTER_PRESENT" to "Alive (0x7E)")
                    else -> fields.add("SID_ACK" to String.format("0x%02X", first))
                }
            }
        }

        return Tool32Result(
            id = resultId,
            jobName = job.name,
            sgbd = module.sgbd,
            ecuName = module.name,
            ecuAddress = module.address,
            argumentText = argText,
            jobStatus = "OKAY",
            latencyMs = latencyMs,
            txHex = txHex,
            rxHex = rxHex,
            fields = fields,
            isSimulated = isSimulated
        )
    }

    fun simulateResponse(job: Tool32JobDef, module: Tool32EcuModule, requestBytes: ByteArray): ByteArray {
        return when (job.name) {
            "C_FG_LESEN" -> byteArrayOf(0x62, 0xF1.toByte(), 0x90.toByte()) +
                "WBA8B7G59HK001234".toByteArray(Charsets.US_ASCII)
            "AIF_LESEN" -> byteArrayOf(0x62, 0xF1.toByte(), 0x8A.toByte()) +
                "${module.defaultZbNumber}|2025-02-11|04821".toByteArray(Charsets.US_ASCII)
            "SVK_LESEN" -> byteArrayOf(0x62, 0xF1.toByte(), 0x01.toByte(), 0x01, 0x04, module.address.toByte(), 0x10)
            "SERIENNUMMER_LESEN" -> byteArrayOf(0x62, 0xF1.toByte(), 0x8C.toByte()) +
                "BM-${module.id}-0094821".toByteArray(Charsets.US_ASCII)
            "PROG_STATUS_LESEN" -> byteArrayOf(0x62, 0xF1.toByte(), 0x50.toByte(), 0x01, 0x00)
            "READ_DID" -> {
                val didHi = requestBytes.getOrElse(1) { 0xF4.toByte() }
                val didLo = requestBytes.getOrElse(2) { 0x42.toByte() }
                byteArrayOf(0x62, didHi, didLo, 0x35, 0xE8.toByte()) // 13.80 V if F442
            }
            "FS_LESEN" -> when (module.id) {
                "DME" -> byteArrayOf(0x59, 0x02, 0xFF.toByte(), 0x12, 0x04, 0x08, 0x28)
                "FEM" -> byteArrayOf(0x59, 0x02, 0xFF.toByte(), 0x80.toByte(), 0x44, 0x15, 0x24)
                else -> byteArrayOf(0x59, 0x02, 0xFF.toByte())
            }
            "FS_LESEN_DETAIL" -> byteArrayOf(0x59, 0x06, 0x12, 0x04, 0x08, 0x28, 0x01, 0x3A, 0x02, 0x5A)
            "IS_LESEN" -> when (module.id) {
                "DME", "EGS" -> byteArrayOf(0x59, 0x02, 0x08, 0x10, 0x20, 0x01, 0x08)
                else -> byteArrayOf(0x59, 0x02, 0x08)
            }
            "FS_LOESCHEN", "IS_LOESCHEN" -> byteArrayOf(0x54)
            "DIAGNOSE_MODE" -> byteArrayOf(0x50, requestBytes.getOrElse(1) { 0x03 }, 0x00, 0x32, 0x01, 0xF4.toByte())
            "TESTER_PRESENT" -> byteArrayOf(0x7E, 0x00)
            "STEUERGERAETE_RESET" -> byteArrayOf(0x51, 0x01)
            else -> {
                val sid = requestBytes.firstOrNull()?.toInt()?.and(0xFF) ?: 0x31
                if (sid == 0x31) byteArrayOf(0x71, 0x01, requestBytes.getOrElse(2) { 0x0F }, requestBytes.getOrElse(3) { 0x00 })
                else byteArrayOf((sid + 0x40).toByte(), 0x00)
            }
        }
    }
}
