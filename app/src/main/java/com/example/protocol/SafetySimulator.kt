package com.example.protocol

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Explicit opt-in Safety Simulation Engine for dry-run bench testing when no physical BMW ENET
 * vehicle is attached. All frames, logs, and UI states produced here are visibly stamped
 * `isSimulated = true` and trigger a persistent SAFETY SIMULATION MODE banner.
 */
class SafetySimulator(
    private val onLogFrame: (FrameDirection, String, String, String) -> Unit
) {
    private var simulatedDtcs = listOf(
        DtcFault("120408", 0x28, HsfzCodec.describeBmwDtc("120408"), isConfirmed = true, isPending = false),
        DtcFault("130F20", 0x24, HsfzCodec.describeBmwDtc("130F20"), isConfirmed = false, isPending = true)
    )

    suspend fun identify(): EcuInfo {
        delay(280)
        onLogFrame(FrameDirection.TX, "SIM-HSFZ", "22 F1 90", "ReadDataByIdentifier (VIN) [SIM]")
        delay(120)
        onLogFrame(FrameDirection.RX, "SIM-HSFZ", "62 F1 90 57 42 41 38 42 37 47 35 39 48 4B 30 30 31 32 33 34", "VIN Response [SIM]")
        onLogFrame(FrameDirection.TX, "SIM-HSFZ", "22 F4 42", "ReadDataByIdentifier (Battery Voltage) [SIM]")
        delay(90)
        onLogFrame(FrameDirection.RX, "SIM-HSFZ", "62 F4 42 32 C8", "13.00 V Nominal [SIM]")

        return EcuInfo(
            vin = "WBA8B7G59HK001234",
            chassis = "F30 LCI 340i (B58B30)",
            dmeFamily = "Bosch MG1CS003",
            hardwareId = "HWEL_00002819_001_002",
            softwareId = "SWFL_0000462A_074_040",
            activeSession = UdsSession.DEFAULT,
            batteryVoltage = 13.0,
            ecuAddress = 0x12
        )
    }

    suspend fun readDtcs(): List<DtcFault> {
        onLogFrame(FrameDirection.TX, "SIM-HSFZ", "19 02 FF", "ReadDTCInformation [SIM]")
        delay(240)
        onLogFrame(FrameDirection.RX, "SIM-HSFZ", "59 02 FF ...", "${simulatedDtcs.size} DTC(s) returned [SIM]")
        return simulatedDtcs
    }

    suspend fun clearDtcs() {
        onLogFrame(FrameDirection.TX, "SIM-HSFZ", "14 FF FF FF", "ClearDiagnosticInformation [SIM]")
        delay(350)
        simulatedDtcs = emptyList()
        onLogFrame(FrameDirection.RX, "SIM-HSFZ", "54", "Fault memory cleared [SIM]")
    }

    suspend fun resetEcu() {
        onLogFrame(FrameDirection.TX, "SIM-HSFZ", "11 01", "ECUReset Hard [SIM]")
        delay(500)
        onLogFrame(FrameDirection.RX, "SIM-HSFZ", "51 01", "DME Reboot acknowledged [SIM]")
    }

    suspend fun sendRaw(rawBytes: ByteArray): ByteArray {
        val hex = HsfzCodec.toHexString(rawBytes, 32)
        onLogFrame(FrameDirection.TX, "SIM-HSFZ", hex, HsfzCodec.describeUdsRequest(rawBytes) + " [SIM]")
        delay(160)
        val sid = rawBytes.firstOrNull()?.toInt()?.and(0xFF) ?: 0x3E
        val resp = when (sid) {
            0x3E -> byteArrayOf(0x7E, 0x00)
            0x10 -> byteArrayOf(0x50, rawBytes.getOrNull(1) ?: 0x01, 0x00, 0x32, 0x01, 0xF4.toByte())
            0x11 -> byteArrayOf(0x51, rawBytes.getOrNull(1) ?: 0x01)
            0x14 -> byteArrayOf(0x54)
            0x22 -> byteArrayOf(0x62, rawBytes.getOrNull(1) ?: 0xF4.toByte(), rawBytes.getOrNull(2) ?: 0x42, 0x32, 0xC8.toByte())
            else -> byteArrayOf(0x7F, sid.toByte(), 0x11)
        }
        onLogFrame(FrameDirection.RX, "SIM-HSFZ", HsfzCodec.toHexString(resp, 32), "Dry-run response [SIM]")
        return resp
    }

    suspend fun simulateRead(
        sizeBytes: Int = 64 * 1024,
        onProgress: (TransferProgress) -> Unit
    ): ByteArray {
        val startMs = System.currentTimeMillis()
        val blockSize = 2048
        val totalBlocks = (sizeBytes + blockSize - 1) / blockSize
        val buffer = ByteBuffer.allocate(sizeBytes).order(ByteOrder.BIG_ENDIAN)
        val header = "BMW_DME_SIM|MG1CS003|SWFL_0000462A_074_040|WBA8B7G59HK001234|SAFE_DRY_RUN|".toByteArray(Charsets.US_ASCII)
        buffer.put(header)
        val rng = Random(462040)
        val rest = ByteArray(sizeBytes - header.size)
        rng.nextBytes(rest)
        // Stamp deterministic readable calibration table strings inside the binary for hex viewer inspection
        val calTag = "CAL_BOOST_TARGET_MAP_14PSI_STOCK".toByteArray(Charsets.US_ASCII)
        if (rest.size > 0x1000) System.arraycopy(calTag, 0, rest, 0x1000, calTag.size)
        buffer.put(rest)

        try {
            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.SESSION,
                    totalBytes = sizeBytes,
                    totalBlocks = totalBlocks,
                    message = "Entering Extended Session (dry-run)",
                    isSimulated = true
                )
            )
            onLogFrame(FrameDirection.TX, "SIM-HSFZ", "10 03", "Extended Session [SIM]")
            delay(350)
            onLogFrame(FrameDirection.RX, "SIM-HSFZ", "50 03 00 32 01 F4", "Session Active [SIM]")

            var offset = 0
            var blk = 0
            while (offset < sizeBytes) {
                currentCoroutineContext().ensureActive()
                val chunk = minOf(blockSize, sizeBytes - offset)
                offset += chunk
                blk++
                if (blk % 8 == 1 || blk == totalBlocks) {
                    val addr = 0x00080000L + (offset - chunk)
                    onLogFrame(
                        FrameDirection.TX,
                        "SIM-HSFZ",
                        String.format("23 24 %08X %04X", addr, chunk),
                        "ReadMemoryByAddress block $blk [SIM]"
                    )
                }
                delay(75)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                onProgress(
                    TransferProgress(
                        isActive = true,
                        direction = TransferDirection.READ,
                        phase = TransferPhase.TRANSFERRING,
                        bytesTransferred = offset,
                        totalBytes = sizeBytes,
                        currentBlock = blk,
                        totalBlocks = totalBlocks,
                        speedBytesPerSec = (offset.toLong() * 1000L) / elapsed,
                        elapsedMs = elapsed,
                        message = "Dry-run reading block $blk / $totalBlocks",
                        isSimulated = true
                    )
                )
            }
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.COMPLETED,
                    bytesTransferred = sizeBytes,
                    totalBytes = sizeBytes,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    message = "Dry-run backup complete",
                    isSimulated = true
                )
            )
            return buffer.array()
        } catch (ce: CancellationException) {
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.READ,
                    phase = TransferPhase.ABORTED,
                    message = "Dry-run read aborted",
                    isSimulated = true
                )
            )
            throw ce
        }
    }

    suspend fun simulateWrite(
        payloadSize: Int,
        onProgress: (TransferProgress) -> Unit
    ) {
        val startMs = System.currentTimeMillis()
        val total = payloadSize.coerceAtLeast(4096)
        val blockSize = (total / 24).coerceAtLeast(256)
        val totalBlocks = (total + blockSize - 1) / blockSize

        try {
            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.SESSION,
                    totalBytes = total,
                    totalBlocks = totalBlocks,
                    message = "Programming Session (dry-run)",
                    isSimulated = true
                )
            )
            onLogFrame(FrameDirection.TX, "SIM-HSFZ", "10 02", "Programming Session [SIM]")
            delay(400)

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.SECURITY,
                    totalBytes = total,
                    totalBlocks = totalBlocks,
                    message = "SecurityAccess seed/key handshake [SIM]",
                    isSimulated = true
                )
            )
            onLogFrame(FrameDirection.TX, "SIM-HSFZ", "27 11", "RequestSeed [SIM]")
            delay(380)
            onLogFrame(FrameDirection.RX, "SIM-HSFZ", "67 11 A4 19 8C 02", "Seed Received [SIM]")
            onLogFrame(FrameDirection.TX, "SIM-HSFZ", "27 12 3F 90 E1 7B", "SendKey [SIM]")
            delay(320)

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.ERASING,
                    totalBytes = total,
                    totalBlocks = totalBlocks,
                    message = "Erasing flash sector 0xFF00 [SIM]",
                    isSimulated = true
                )
            )
            onLogFrame(FrameDirection.TX, "SIM-HSFZ", "31 01 FF 00 44", "EraseMemory Routine [SIM]")
            delay(750)

            var offset = 0
            var blk = 0
            while (offset < total) {
                currentCoroutineContext().ensureActive()
                val chunk = minOf(blockSize, total - offset)
                offset += chunk
                blk++
                if (blk % 4 == 1 || blk == totalBlocks) {
                    onLogFrame(
                        FrameDirection.TX,
                        "SIM-HSFZ",
                        String.format("36 %02X ... (%dB)", blk and 0xFF, chunk),
                        "TransferData block $blk [SIM]"
                    )
                }
                delay(110)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1)
                onProgress(
                    TransferProgress(
                        isActive = true,
                        direction = TransferDirection.WRITE,
                        phase = TransferPhase.TRANSFERRING,
                        bytesTransferred = offset,
                        totalBytes = total,
                        currentBlock = blk,
                        totalBlocks = totalBlocks,
                        speedBytesPerSec = (offset.toLong() * 1000L) / elapsed,
                        elapsedMs = elapsed,
                        message = "Dry-run writing block $blk / $totalBlocks",
                        isSimulated = true
                    )
                )
            }

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.VERIFYING,
                    bytesTransferred = total,
                    totalBytes = total,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    message = "Verifying CRC32 & dependencies [SIM]",
                    isSimulated = true
                )
            )
            delay(500)

            onProgress(
                TransferProgress(
                    isActive = true,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.RESETTING,
                    bytesTransferred = total,
                    totalBytes = total,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    message = "DME Hard Reset [SIM]",
                    isSimulated = true
                )
            )
            delay(450)

            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.COMPLETED,
                    bytesTransferred = total,
                    totalBytes = total,
                    currentBlock = totalBlocks,
                    totalBlocks = totalBlocks,
                    elapsedMs = System.currentTimeMillis() - startMs,
                    message = "Dry-run flash verified",
                    isSimulated = true
                )
            )
        } catch (ce: CancellationException) {
            onProgress(
                TransferProgress(
                    isActive = false,
                    direction = TransferDirection.WRITE,
                    phase = TransferPhase.ABORTED,
                    message = "Dry-run flash aborted",
                    isSimulated = true
                )
            )
            throw ce
        }
    }
}
