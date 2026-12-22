package com.example.protocol

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * High-level UDS (ISO 14229-1) service client operating over a real [EnetTransport].
 */
class UdsDmeClient(
    private val transport: EnetTransport,
    private val onLogFrame: (FrameDirection, String, String, String) -> Unit
) {

    private suspend fun sendUds(config: EnetConfig, request: ByteArray): ByteArray {
        val tag = config.protocol.name
        onLogFrame(
            FrameDirection.TX,
            tag,
            HsfzCodec.toHexString(request, 32),
            HsfzCodec.describeUdsRequest(request)
        )
        val response = transport.exchangeUds(config, request)
        val first = response.firstOrNull()?.toInt()?.and(0xFF) ?: -1
        if (first == 0x7F && response.size >= 3) {
            val nrc = response[2].toInt() and 0xFF
            onLogFrame(
                FrameDirection.ERR,
                tag,
                HsfzCodec.toHexString(response, 32),
                "Negative Response: ${HsfzCodec.decodeNrc(nrc)}"
            )
            throw UdsNegativeResponseException(response[1].toInt() and 0xFF, nrc)
        } else {
            onLogFrame(
                FrameDirection.RX,
                tag,
                HsfzCodec.toHexString(response, 32),
                "Positive Response (SID 0x${String.format("%02X", first)})"
            )
        }
        return response
    }

    suspend fun sendRaw(config: EnetConfig, rawBytes: ByteArray): ByteArray {
        return sendUds(config, rawBytes)
    }

    suspend fun identifyDme(config: EnetConfig): EcuInfo {
        val vin = runCatching {
            val r = sendUds(config, byteArrayOf(0x22, 0xF1.toByte(), 0x90.toByte()))
            if (r.size > 3) String(r.copyOfRange(3, r.size), Charsets.US_ASCII).trim().filter { it.isLetterOrDigit() } else "—"
        }.getOrDefault("—")

        val hwId = runCatching {
            val r = sendUds(config, byteArrayOf(0x22, 0xF1.toByte(), 0x50.toByte()))
            if (r.size > 3) HsfzCodec.toHexString(r.copyOfRange(3, r.size), 12) else "—"
        }.getOrDefault("—")

        val swId = runCatching {
            val r = sendUds(config, byteArrayOf(0x22, 0xF1.toByte(), 0x51.toByte()))
            if (r.size > 3) HsfzCodec.toHexString(r.copyOfRange(3, r.size), 12) else "—"
        }.getOrDefault("—")

        val voltage = readBatteryVoltage(config)
        val chassis = inferChassisFromVin(vin)

        return EcuInfo(
            vin = vin.ifBlank { "—" },
            chassis = chassis,
            dmeFamily = inferDmeFamily(vin, hwId),
            hardwareId = hwId,
            softwareId = swId,
            activeSession = UdsSession.DEFAULT,
            batteryVoltage = voltage,
            ecuAddress = config.targetAddress
        )
    }

    suspend fun readBatteryVoltage(config: EnetConfig): Double? {
        // Try BMW DID F101 first, then OBD-II Control Module Voltage DID F442
        return runCatching {
            val resp = sendUds(config, byteArrayOf(0x22, 0xF4.toByte(), 0x42.toByte()))
            if (resp.size >= 5) {
                val mv = ((resp[3].toInt() and 0xFF) shl 8) or (resp[4].toInt() and 0xFF)
                mv / 1000.0
            } else null
        }.getOrNull()
    }

    suspend fun readDtcs(config: EnetConfig): List<DtcFault> {
        val resp = sendUds(config, byteArrayOf(0x19, 0x02, 0xFF.toByte()))
        return HsfzCodec.parseDtcResponse(resp)
    }

    suspend fun clearDtcs(config: EnetConfig) {
        sendUds(config, byteArrayOf(0x14, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))
    }

    suspend fun ecuReset(config: EnetConfig, hardReset: Boolean = true) {
        val sub: Byte = if (hardReset) 0x01 else 0x03
        sendUds(config, byteArrayOf(0x11, sub))
    }

    suspend fun testerPresent(config: EnetConfig) {
        sendUds(config, byteArrayOf(0x3E, 0x00))
    }

    /**
     * Reads ECU flash/calibration memory over UDS 0x23 ReadMemoryByAddress.
     */
    suspend fun readMapMemory(
        config: EnetConfig,
        startAddress: Long,
        totalLengthBytes: Int,
        onProgress: (TransferProgress) -> Unit
    ): ByteArray {
        val startMs = System.currentTimeMillis()
        val blockSize = config.blockSizeBytes.coerceIn(256, 4096)
        val totalBlocks = ((totalLengthBytes + blockSize - 1) / blockSize).coerceAtLeast(1)
        val output = ByteArray(totalLengthBytes)

        try {
            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.SESSION,
                    totalBytes = totalLengthBytes,
                    totalBlocks = totalBlocks,
                    message = "Entering Extended Diagnostic Session (0x10 0x03)"
                )
            )
            sendUds(config, byteArrayOf(0x10, UdsSession.EXTENDED.id))

            var offset = 0
            var blockIndex = 0
            while (offset < totalLengthBytes) {
                currentCoroutineContext().ensureActive()
                val chunkLen = minOf(blockSize, totalLengthBytes - offset)
                val addr = startAddress + offset
                val req = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
                    .put(0x23)
                    .put(0x24) // 2-byte length, 4-byte address
                    .putInt(addr.toInt())
                    .putShort(chunkLen.toShort())
                    .array()

                val resp = sendUds(config, req)
                if (resp.size < 1 + chunkLen) {
                    throw IOException("Short read response at 0x${addr.toString(16).uppercase()}")
                }
                System.arraycopy(resp, 1, output, offset, chunkLen)

                offset += chunkLen
                blockIndex++
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                val bps = (offset.toLong() * 1000L) / elapsed

                onProgress(
                    TransferProgress(
                        isActive = true,
                        direction = TransferDirection.READ,
                        phase = TransferPhase.TRANSFERRING,
                        bytesTransferred = offset,
                        totalBytes = totalLengthBytes,
                        currentBlock = blockIndex,
                        totalBlocks = totalBlocks,
                        speedBytesPerSec = bps,
                        elapsedMs = elapsed,
                        message = String.format("Reading 0x%08X", addr)
                    )
                )
            }

            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.COMPLETED,
                    bytesTransferred = totalLengthBytes,
                    totalBytes = totalLengthBytes,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    message = "Map read complete"
                )
            )
            return output
        } catch (ce: CancellationException) {
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.ABORTED,
                    message = "Read aborted by user"
                )
            )
            throw ce
        } catch (t: Throwable) {
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.FAILED,
                    errorMessage = t.message ?: "Read failed",
                    message = "Read failed"
                )
            )
            throw t
        }
    }

    /**
     * Flashes a binary map buffer to the DME using UDS Programming Session (0x10 02),
     * SecurityAccess (0x27), Erase (0x31), RequestDownload (0x34), TransferData (0x36),
     * RequestTransferExit (0x37), Dependency Check (0x31), and Hard Reset (0x11 01).
     */
    suspend fun flashMapBytes(
        config: EnetConfig,
        startAddress: Long,
        payload: ByteArray,
        securityKeyProvider: (ByteArray) -> ByteArray,
        onProgress: (TransferProgress) -> Unit
    ) {
        val startMs = System.currentTimeMillis()
        val totalLen = payload.size
        val blockSize = config.blockSizeBytes.coerceIn(256, 4096)
        val totalBlocks = ((totalLen + blockSize - 1) / blockSize).coerceAtLeast(1)

        try {
            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.SESSION,
                    totalBytes = totalLen,
                    totalBlocks = totalBlocks,
                    message = "Entering Programming Session (0x10 0x02)"
                )
            )
            sendUds(config, byteArrayOf(0x10, UdsSession.PROGRAMMING.id))

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.SECURITY,
                    totalBytes = totalLen,
                    totalBlocks = totalBlocks,
                    message = "Requesting SecurityAccess seed (0x27 0x11)"
                )
            )
            val seedResp = sendUds(config, byteArrayOf(0x27, 0x11))
            val seed = if (seedResp.size > 2) seedResp.copyOfRange(2, seedResp.size) else ByteArray(0)
            val key = securityKeyProvider(seed)
            sendUds(config, byteArrayOf(0x27, 0x12) + key)

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.ERASING,
                    totalBytes = totalLen,
                    totalBlocks = totalBlocks,
                    message = "Erasing flash sector (Routine 0xFF00)"
                )
            )
            val eraseReq = ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN)
                .put(0x31).put(0x01).putShort(0xFF00.toShort()).put(0x44)
                .putInt(startAddress.toInt()).putInt(totalLen)
                .array()
            sendUds(config, eraseReq)

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.REQUESTING,
                    totalBytes = totalLen,
                    totalBlocks = totalBlocks,
                    message = "Requesting Download (0x34)"
                )
            )
            val reqDl = ByteBuffer.allocate(11).order(ByteOrder.BIG_ENDIAN)
                .put(0x34).put(0x00).put(0x44)
                .putInt(startAddress.toInt()).putInt(totalLen)
                .array()
            sendUds(config, reqDl)

            var offset = 0
            var seq = 1
            var blockNum = 0
            while (offset < totalLen) {
                currentCoroutineContext().ensureActive()
                val chunkLen = minOf(blockSize, totalLen - offset)
                val chunk = payload.copyOfRange(offset, offset + chunkLen)
                val tx = ByteArray(2 + chunkLen)
                tx[0] = 0x36
                tx[1] = (seq and 0xFF).toByte()
                System.arraycopy(chunk, 0, tx, 2, chunkLen)
                sendUds(config, tx)

                offset += chunkLen
                seq = (seq + 1) and 0xFF
                if (seq == 0) seq = 0
                blockNum++

                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                val bps = (offset.toLong() * 1000L) / elapsed
                onProgress(
                    TransferProgress(
                        isActive = true,
                        direction = TransferDirection.WRITE,
                        phase = TransferPhase.TRANSFERRING,
                        bytesTransferred = offset,
                        totalBytes = totalLen,
                        currentBlock = blockNum,
                        totalBlocks = totalBlocks,
                        speedBytesPerSec = bps,
                        elapsedMs = elapsed,
                        message = "Writing block $blockNum / $totalBlocks"
                    )
                )
            }

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.VERIFYING,
                    bytesTransferred = totalLen,
                    totalBytes = totalLen,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    message = "Verifying transfer & dependencies (0x37 / 0x31 0xFF01)"
                )
            )
            sendUds(config, byteArrayOf(0x37))
            sendUds(config, byteArrayOf(0x31, 0x01, 0xFF.toByte(), 0x01))

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.RESETTING,
                    bytesTransferred = totalLen,
                    totalBytes = totalLen,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    message = "Sending DME Hard Reset (0x11 0x01)"
                )
            )
            runCatching { ecuReset(config, hardReset = true) }

            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.COMPLETED,
                    bytesTransferred = totalLen,
                    totalBytes = totalLen,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    message = "Flash completed & verified"
                )
            )
        } catch (ce: CancellationException) {
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.ABORTED,
                    message = "Write aborted — do not turn off ignition until recovered"
                )
            )
            throw ce
        } catch (t: Throwable) {
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.FAILED,
                    errorMessage = t.message ?: "Flash failed",
                    message = "Flash failed"
                )
            )
            throw t
        }
    }

    private fun inferChassisFromVin(vin: String): String = when {
        vin.startsWith("WBA") -> "BMW F/G-Series"
        vin.startsWith("WBS") -> "BMW M-Series"
        vin.startsWith("WBY") -> "BMW i-Series"
        else -> "Unknown Chassis"
    }

    private fun inferDmeFamily(vin: String, hwId: String): String = when {
        hwId.contains("17") -> "Bosch MEVD17.2.x"
        hwId.contains("86") -> "Bosch MG1CS003"
        vin.startsWith("WBS") -> "BMW M DME"
        else -> "BMW DME (0x12)"
    }
}

class UdsNegativeResponseException(val serviceId: Int, val nrc: Int) :
    IOException("UDS 0x${String.format("%02X", serviceId)} rejected: ${HsfzCodec.decodeNrc(nrc)}")
