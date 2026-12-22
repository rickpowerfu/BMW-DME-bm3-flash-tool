package com.example.protocol

enum class EnetProtocol(
    val displayName: String,
    val defaultPort: Int,
    val discoveryPort: Int,
    val description: String
) {
    HSFZ(
        displayName = "HSFZ (F-Series)",
        defaultPort = 6801,
        discoveryPort = 6811,
        description = "BMW High-Speed Fahrzeugzugang over TCP 6801"
    ),
    DOIP(
        displayName = "DoIP (G-Series)",
        defaultPort = 13400,
        discoveryPort = 13400,
        description = "ISO 13400 Diagnostics over IP TCP 13400"
    )
}

enum class UdsSession(val id: Byte, val label: String) {
    DEFAULT(0x01, "Default"),
    PROGRAMMING(0x02, "Programming"),
    EXTENDED(0x03, "Extended")
}

enum class TransferDirection { READ, WRITE }

enum class TransferPhase(val label: String) {
    IDLE("Idle"),
    PRE_CHECK("Pre-flight checks"),
    SESSION("Switching diagnostic session"),
    SECURITY("Security access handshake"),
    ERASING("Erasing DME flash sector"),
    REQUESTING("Requesting memory transfer"),
    TRANSFERRING("Transferring map blocks"),
    VERIFYING("Verifying checksum & dependencies"),
    RESETTING("Resetting DME"),
    COMPLETED("Completed"),
    ABORTED("Aborted"),
    FAILED("Failed")
}

enum class FrameDirection { TX, RX, INFO, ERR }

data class EnetConfig(
    val protocol: EnetProtocol = EnetProtocol.HSFZ,
    val gatewayIp: String = "169.254.1.1",
    val port: Int = EnetProtocol.HSFZ.defaultPort,
    val testerAddress: Int = 0xF4,
    val targetAddress: Int = 0x12, // 0x12 = DME
    val blockSizeBytes: Int = 2048,
    val connectTimeoutMs: Int = 3500,
    val readTimeoutMs: Int = 4000,
    val startAddress: Long = 0x00080000L,
    val defaultReadLengthBytes: Int = 128 * 1024 // 128 KB calibration block for fast reads
)

data class EthernetInterfaceInfo(
    val isEthernetAvailable: Boolean = false,
    val interfaceName: String = "None",
    val localIp: String = "—",
    val broadcastIp: String = "255.255.255.255",
    val hasActiveLink: Boolean = false
)

data class DiscoveredGateway(
    val ipAddress: String,
    val protocol: EnetProtocol,
    val vin: String? = null,
    val logicalAddress: Int? = null,
    val macHint: String? = null
)

data class EcuInfo(
    val vin: String = "—",
    val chassis: String = "—",
    val dmeFamily: String = "—",
    val hardwareId: String = "—",
    val softwareId: String = "—",
    val activeSession: UdsSession = UdsSession.DEFAULT,
    val batteryVoltage: Double? = null,
    val ecuAddress: Int = 0x12
)

data class DtcFault(
    val codeHex: String,
    val statusByte: Int,
    val description: String,
    val isConfirmed: Boolean,
    val isPending: Boolean
)

data class ConsoleFrame(
    val id: Long,
    val timestampMs: Long,
    val direction: FrameDirection,
    val protocolTag: String,
    val hexPayload: String,
    val annotation: String
)

data class TransferProgress(
    val isActive: Boolean = false,
    val direction: TransferDirection = TransferDirection.READ,
    val phase: TransferPhase = TransferPhase.IDLE,
    val bytesTransferred: Int = 0,
    val totalBytes: Int = 0,
    val currentBlock: Int = 0,
    val totalBlocks: Int = 0,
    val speedBytesPerSec: Long = 0L,
    val elapsedMs: Long = 0L,
    val message: String = "",
    val errorMessage: String? = null,
    val isSimulated: Boolean = false
) {
    val fraction: Float
        get() = if (totalBytes <= 0) 0f else (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Scanning(val message: String) : ConnectionState
    data class Connecting(val gatewayIp: String, val protocol: EnetProtocol) : ConnectionState
    data class Connected(
        val gatewayIp: String,
        val protocol: EnetProtocol,
        val isSimulated: Boolean = false,
        val connectedAtMs: Long = System.currentTimeMillis()
    ) : ConnectionState
    data class Error(val message: String, val gatewayIp: String? = null) : ConnectionState
}
