package com.example.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real binary codec for BMW HSFZ (TCP 6801 / UDP 6811) and ISO 13400 DoIP (TCP/UDP 13400) frames,
 * plus UDS (ISO 14229-1) negative response code and BMW DME fault decoding.
 */
object HsfzCodec {

    // HSFZ control words
    const val HSFZ_CTRL_DIAG: Short = 0x0001
    const val HSFZ_CTRL_ACK: Short = 0x0002
    const val HSFZ_CTRL_ALIVE_CHECK: Short = 0x0010
    const val HSFZ_CTRL_ALIVE_RESPONSE: Short = 0x0011
    const val HSFZ_CTRL_NACK: Short = 0x00FF.toShort()

    // DoIP constants (ISO 13400-2)
    const val DOIP_PROTO_VERSION: Byte = 0x02
    const val DOIP_INVERSE_VERSION: Byte = 0xFD.toByte()
    const val DOIP_TYPE_VEHICLE_ID_REQ: Short = 0x0001
    const val DOIP_TYPE_VEHICLE_ID_RES: Short = 0x0004
    const val DOIP_TYPE_ROUTING_ACT_REQ: Short = 0x0005
    const val DOIP_TYPE_ROUTING_ACT_RES: Short = 0x0006
    const val DOIP_TYPE_ALIVE_REQ: Short = 0x0007
    const val DOIP_TYPE_ALIVE_RES: Short = 0x0008
    const val DOIP_TYPE_DIAG_MSG: Short = 0x8001.toShort()
    const val DOIP_TYPE_DIAG_ACK: Short = 0x8002.toShort()
    const val DOIP_TYPE_DIAG_NACK: Short = 0x8003.toShort()

    /**
     * BMW ENET ZGW UDP vehicle identification broadcast packet (6 bytes).
     */
    val ZGW_DISCOVERY_PAYLOAD: ByteArray = byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x11)

    /**
     * Encodes an HSFZ diagnostic frame:
     * [4B BE length (2 + udsPayload.size)] [2B BE control word 0x0001] [1B src] [1B dst] [uds...]
     */
    fun encodeHsfzDiag(srcAddr: Int, dstAddr: Int, udsPayload: ByteArray): ByteArray {
        val bodyLength = 2 + udsPayload.size
        val buf = ByteBuffer.allocate(6 + bodyLength).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(bodyLength)
        buf.putShort(HSFZ_CTRL_DIAG)
        buf.put((srcAddr and 0xFF).toByte())
        buf.put((dstAddr and 0xFF).toByte())
        buf.put(udsPayload)
        return buf.array()
    }

    /**
     * Encodes an HSFZ alive check response (used to keep ZGW TCP session alive).
     */
    fun encodeHsfzAliveResponse(srcAddr: Int = 0xF4): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(2)
        buf.putShort(HSFZ_CTRL_ALIVE_RESPONSE)
        buf.put(0x00)
        buf.put((srcAddr and 0xFF).toByte())
        return buf.array()
    }

    data class HsfzFrame(
        val controlWord: Short,
        val payload: ByteArray
    ) {
        val srcAddress: Int get() = if (payload.isNotEmpty()) payload[0].toInt() and 0xFF else 0
        val dstAddress: Int get() = if (payload.size >= 2) payload[1].toInt() and 0xFF else 0
        val udsData: ByteArray
            get() = if (payload.size > 2) payload.copyOfRange(2, payload.size) else ByteArray(0)
    }

    fun decodeHsfzHeader(header: ByteArray): Pair<Int, Short>? {
        if (header.size < 6) return null
        val buf = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        val length = buf.int
        val control = buf.short
        if (length < 0 || length > 1024 * 1024) return null
        return length to control
    }

    /**
     * Encodes a DoIP Vehicle Identification Request (UDP 13400).
     */
    fun encodeDoipVehicleIdRequest(): ByteArray {
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        buf.put(DOIP_PROTO_VERSION)
        buf.put(DOIP_INVERSE_VERSION)
        buf.putShort(DOIP_TYPE_VEHICLE_ID_REQ)
        buf.putInt(0)
        return buf.array()
    }

    /**
     * Encodes a DoIP Routing Activation Request (required after TCP 13400 connect on G-series).
     */
    fun encodeDoipRoutingActivation(sourceAddr: Int): ByteArray {
        val buf = ByteBuffer.allocate(8 + 7).order(ByteOrder.BIG_ENDIAN)
        buf.put(DOIP_PROTO_VERSION)
        buf.put(DOIP_INVERSE_VERSION)
        buf.putShort(DOIP_TYPE_ROUTING_ACT_REQ)
        buf.putInt(7)
        buf.putShort((sourceAddr and 0xFFFF).toShort())
        buf.put(0x00) // Activation type: default
        buf.putInt(0x00000000) // ISO reserved
        return buf.array()
    }

    /**
     * Encodes a DoIP diagnostic message wrapping a UDS payload.
     */
    fun encodeDoipDiag(srcAddr: Int, dstAddr: Int, udsPayload: ByteArray): ByteArray {
        val payloadLen = 4 + udsPayload.size
        val buf = ByteBuffer.allocate(8 + payloadLen).order(ByteOrder.BIG_ENDIAN)
        buf.put(DOIP_PROTO_VERSION)
        buf.put(DOIP_INVERSE_VERSION)
        buf.putShort(DOIP_TYPE_DIAG_MSG)
        buf.putInt(payloadLen)
        buf.putShort((srcAddr and 0xFFFF).toShort())
        buf.putShort((dstAddr and 0xFFFF).toShort())
        buf.put(udsPayload)
        return buf.array()
    }

    fun decodeDoipHeader(header: ByteArray): Pair<Short, Int>? {
        if (header.size < 8) return null
        if (header[0] != DOIP_PROTO_VERSION || header[1] != DOIP_INVERSE_VERSION) return null
        val buf = ByteBuffer.wrap(header, 2, 6).order(ByteOrder.BIG_ENDIAN)
        val type = buf.short
        val length = buf.int
        if (length < 0 || length > 1024 * 1024) return null
        return type to length
    }

    /**
     * Parses a 17-character ASCII VIN from a ZGW UDP response text or raw bytes.
     */
    fun extractVinFromBytes(bytes: ByteArray): String? {
        val ascii = String(bytes, Charsets.US_ASCII)
        val match = Regex("[A-HJ-NPR-Z0-9]{17}").find(ascii)
        return match?.value
    }

    /**
     * Parses a 3-byte BMW DTC + 1-byte status records from UDS 0x59 0x02 response.
     */
    fun parseDtcResponse(uds: ByteArray): List<DtcFault> {
        if (uds.size < 3 || (uds[0].toInt() and 0xFF) != 0x59) return emptyList()
        val result = mutableListOf<DtcFault>()
        var idx = 3 // Skip 0x59, subfunction 0x02, statusAvailabilityMask
        while (idx + 3 < uds.size) {
            val b0 = uds[idx].toInt() and 0xFF
            val b1 = uds[idx + 1].toInt() and 0xFF
            val b2 = uds[idx + 2].toInt() and 0xFF
            val status = uds[idx + 3].toInt() and 0xFF
            val hex = String.format("%02X%02X%02X", b0, b1, b2)
            result.add(
                DtcFault(
                    codeHex = hex,
                    statusByte = status,
                    description = describeBmwDtc(hex),
                    isConfirmed = (status and 0x08) != 0,
                    isPending = (status and 0x04) != 0
                )
            )
            idx += 4
        }
        return result
    }

    fun decodeNrc(nrc: Int): String = when (nrc and 0xFF) {
        0x10 -> "General Reject"
        0x11 -> "Service Not Supported"
        0x12 -> "Sub-Function Not Supported"
        0x13 -> "Incorrect Message Length / Format"
        0x14 -> "Response Too Long"
        0x21 -> "Busy — Repeat Request"
        0x22 -> "Conditions Not Correct (check KL15 ignition / engine off)"
        0x24 -> "Request Sequence Error"
        0x31 -> "Request Out Of Range"
        0x33 -> "Security Access Denied (seed/key required)"
        0x35 -> "Invalid Security Key"
        0x36 -> "Exceeded Number Of Attempts"
        0x37 -> "Required Time Delay Not Expired"
        0x70 -> "Upload/Download Not Accepted"
        0x71 -> "Transfer Data Suspended"
        0x72 -> "General Programming Failure"
        0x73 -> "Wrong Block Sequence Counter"
        0x78 -> "Response Pending (ECU busy)"
        0x7E -> "Sub-Function Not Supported In Active Session"
        0x7F -> "Service Not Supported In Active Session"
        else -> String.format("NRC 0x%02X", nrc and 0xFF)
    }

    fun describeBmwDtc(codeHex: String): String = when (codeHex.uppercase()) {
        "120408" -> "Charging pressure control: Switch-off as consequence"
        "120308" -> "Charging pressure control, plausibility: Pressure too low"
        "140010" -> "Combustion misfires, several cylinders: Detected"
        "140110" -> "Combustion misfire, cylinder 1: Detected"
        "130F20" -> "Exhaust camshaft: Angle offset to crankshaft outside tolerance"
        "118001" -> "Mixture control: Mixture too lean"
        "118002" -> "Mixture control: Mixture too rich"
        "12B701" -> "Oxygen sensor heating after cat: Activation open circuit"
        "1F0515" -> "Valvetronic supply voltage: Malfunction"
        "213901" -> "Power management: Closed-circuit current violation"
        "CD9304" -> "Local CAN / FlexRay gateway communication timeout"
        "108931" -> "Intake air temperature sensor: Signal implausible"
        else -> "BMW DME Diagnostic Trouble Code ($codeHex)"
    }

    fun describeUdsRequest(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "Empty frame"
        return when (val sid = bytes[0].toInt() and 0xFF) {
            0x10 -> {
                val sub = bytes.getOrNull(1)?.toInt()?.and(0xFF) ?: 0
                "DiagnosticSessionControl (${
                    when (sub) {
                        0x01 -> "Default"
                        0x02 -> "Programming"
                        0x03 -> "Extended"
                        else -> String.format("0x%02X", sub)
                    }
                })"
            }
            0x11 -> "ECUReset (0x${String.format("%02X", bytes.getOrNull(1)?.toInt()?.and(0xFF) ?: 0)})"
            0x14 -> "ClearDiagnosticInformation"
            0x19 -> "ReadDTCInformation"
            0x22 -> {
                val did = if (bytes.size >= 3) {
                    String.format("%02X%02X", bytes[1].toInt() and 0xFF, bytes[2].toInt() and 0xFF)
                } else "?"
                "ReadDataByIdentifier (0x$did)"
            }
            0x23 -> "ReadMemoryByAddress"
            0x27 -> {
                val sub = bytes.getOrNull(1)?.toInt()?.and(0xFF) ?: 0
                if (sub % 2 == 1) "SecurityAccess: RequestSeed" else "SecurityAccess: SendKey"
            }
            0x31 -> "RoutineControl"
            0x34 -> "RequestDownload (map write)"
            0x35 -> "RequestUpload (map read)"
            0x36 -> "TransferData (block #${bytes.getOrNull(1)?.toInt()?.and(0xFF) ?: 0})"
            0x37 -> "RequestTransferExit"
            0x3E -> "TesterPresent"
            else -> String.format("UDS SID 0x%02X", sid)
        }
    }

    fun toHexString(bytes: ByteArray, limit: Int = 64): String {
        if (bytes.isEmpty()) return ""
        val count = minOf(bytes.size, limit)
        val sb = StringBuilder(count * 3 + 12)
        for (i in 0 until count) {
            if (i > 0) sb.append(' ')
            sb.append(String.format("%02X", bytes[i].toInt() and 0xFF))
        }
        if (bytes.size > limit) {
            sb.append(" … (+${bytes.size - limit}B)")
        }
        return sb.toString()
    }

    fun parseHexInput(hex: String): ByteArray {
        val cleaned = hex.replace(Regex("[^0-9A-Fa-f]"), "")
        if (cleaned.isEmpty()) return ByteArray(0)
        val padded = if (cleaned.length % 2 == 1) "0$cleaned" else cleaned
        val out = ByteArray(padded.length / 2)
        for (i in out.indices) {
            out[i] = padded.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }
}
