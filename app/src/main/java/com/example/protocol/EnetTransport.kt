package com.example.protocol

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * Real Android ENET transport layer using ConnectivityManager Ethernet binding,
 * UDP discovery broadcasts (port 6811 ZGW / port 13400 DoIP), and TCP diagnostic sockets.
 */
class EnetTransport(context: Context) {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _interfaceInfo = MutableStateFlow(EthernetInterfaceInfo())
    val interfaceInfo: StateFlow<EthernetInterfaceInfo> = _interfaceInfo.asStateFlow()

    @Volatile
    private var boundEthernetNetwork: Network? = null

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var inputStream: DataInputStream? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var activeProtocol: EnetProtocol = EnetProtocol.HSFZ

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            boundEthernetNetwork = network
            refreshInterfaceInfo()
        }

        override fun onLost(network: Network) {
            if (boundEthernetNetwork == network) {
                boundEthernetNetwork = null
            }
            refreshInterfaceInfo()
        }
    }

    fun startMonitoring() {
        refreshInterfaceInfo()
        val cm = connectivityManager ?: return
        runCatching {
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .build()
            cm.registerNetworkCallback(request, networkCallback)
        }
    }

    fun stopMonitoring() {
        runCatching {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        }
    }

    fun refreshInterfaceInfo(): EthernetInterfaceInfo {
        var ethName = "None"
        var localIp = "—"
        var broadcastIp = "255.255.255.255"
        var hasEth = false
        var hasLink = false

        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidate = interfaces.firstOrNull { ni ->
                val name = ni.name.lowercase()
                ni.isUp && !ni.isLoopback && (name.startsWith("eth") || name.startsWith("usb") || name.startsWith("enx"))
            } ?: interfaces.firstOrNull { ni ->
                ni.isUp && !ni.isLoopback && ni.inetAddresses.toList().any {
                    it is Inet4Address && it.hostAddress?.startsWith("169.254.") == true
                }
            }

            if (candidate != null) {
                hasEth = true
                hasLink = candidate.isUp
                ethName = candidate.displayName
                val addr = candidate.interfaceAddresses.firstOrNull { it.address is Inet4Address }
                if (addr != null) {
                    localIp = addr.address.hostAddress ?: "—"
                    broadcastIp = addr.broadcast?.hostAddress ?: "169.254.255.255"
                }
            }
        }

        val info = EthernetInterfaceInfo(
            isEthernetAvailable = hasEth || boundEthernetNetwork != null,
            interfaceName = if (ethName != "None") ethName else if (boundEthernetNetwork != null) "Ethernet (USB)" else "None",
            localIp = localIp,
            broadcastIp = broadcastIp,
            hasActiveLink = hasLink || boundEthernetNetwork != null
        )
        _interfaceInfo.value = info
        return info
    }

    /**
     * Broadcasts real BMW ZGW (UDP 6811) and DoIP (UDP 13400) discovery packets on the LAN.
     */
    suspend fun discoverGateways(timeoutMs: Int = 2500): List<DiscoveredGateway> =
        withContext(Dispatchers.IO) {
            val found = linkedMapOf<String, DiscoveredGateway>()
            val info = refreshInterfaceInfo()
            val targets = listOfNotNull(
                "255.255.255.255",
                "169.254.255.255",
                info.broadcastIp.takeIf { it.isNotBlank() }
            ).distinct()

            // 1. BMW HSFZ / ZGW UDP 6811
            runCatching {
                DatagramSocket().use { udp ->
                    udp.broadcast = true
                    udp.soTimeout = 600
                    boundEthernetNetwork?.bindSocket(udp)
                    val payload = HsfzCodec.ZGW_DISCOVERY_PAYLOAD
                    for (ip in targets) {
                        runCatching {
                            val packet = DatagramPacket(
                                payload,
                                payload.size,
                                InetAddress.getByName(ip),
                                EnetProtocol.HSFZ.discoveryPort
                            )
                            udp.send(packet)
                        }
                    }

                    val deadline = System.currentTimeMillis() + (timeoutMs / 2)
                    val buf = ByteArray(512)
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val resp = DatagramPacket(buf, buf.size)
                            udp.receive(resp)
                            val senderIp = resp.address.hostAddress ?: continue
                            val data = resp.data.copyOfRange(0, resp.length)
                            val vin = HsfzCodec.extractVinFromBytes(data)
                            found[senderIp] = DiscoveredGateway(
                                ipAddress = senderIp,
                                protocol = EnetProtocol.HSFZ,
                                vin = vin
                            )
                        } catch (_: SocketTimeoutException) {
                            // Keep waiting until deadline
                        }
                    }
                }
            }

            // 2. ISO 13400 DoIP UDP 13400
            runCatching {
                DatagramSocket().use { udp ->
                    udp.broadcast = true
                    udp.soTimeout = 600
                    boundEthernetNetwork?.bindSocket(udp)
                    val payload = HsfzCodec.encodeDoipVehicleIdRequest()
                    for (ip in targets) {
                        runCatching {
                            val packet = DatagramPacket(
                                payload,
                                payload.size,
                                InetAddress.getByName(ip),
                                EnetProtocol.DOIP.discoveryPort
                            )
                            udp.send(packet)
                        }
                    }

                    val deadline = System.currentTimeMillis() + (timeoutMs / 2)
                    val buf = ByteArray(512)
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            val resp = DatagramPacket(buf, buf.size)
                            udp.receive(resp)
                            val senderIp = resp.address.hostAddress ?: continue
                            val data = resp.data.copyOfRange(0, resp.length)
                            val vin = HsfzCodec.extractVinFromBytes(data)
                            val logicalAddr = if (data.size >= 27) {
                                ((data[25].toInt() and 0xFF) shl 8) or (data[26].toInt() and 0xFF)
                            } else null
                            found[senderIp] = DiscoveredGateway(
                                ipAddress = senderIp,
                                protocol = EnetProtocol.DOIP,
                                vin = vin,
                                logicalAddress = logicalAddr
                            )
                        } catch (_: SocketTimeoutException) {
                            // Keep waiting
                        }
                    }
                }
            }

            found.values.toList()
        }

    suspend fun connect(config: EnetConfig) = withContext(Dispatchers.IO) {
        disconnect()
        val s = Socket()
        s.tcpNoDelay = true
        s.soTimeout = config.readTimeoutMs
        boundEthernetNetwork?.bindSocket(s)
        s.connect(InetSocketAddress(config.gatewayIp, config.port), config.connectTimeoutMs)
        socket = s
        inputStream = DataInputStream(s.getInputStream())
        outputStream = s.getOutputStream()
        activeProtocol = config.protocol

        if (config.protocol == EnetProtocol.DOIP) {
            val req = HsfzCodec.encodeDoipRoutingActivation(config.testerAddress)
            outputStream?.write(req)
            outputStream?.flush()
            val header = ByteArray(8)
            inputStream?.readFully(header)
            val parsed = HsfzCodec.decodeDoipHeader(header)
                ?: throw IOException("Invalid DoIP routing activation header")
            val body = ByteArray(parsed.second)
            if (body.isNotEmpty()) inputStream?.readFully(body)
        }
    }

    suspend fun exchangeUds(
        config: EnetConfig,
        udsRequest: ByteArray
    ): ByteArray = withContext(Dispatchers.IO) {
        val out = outputStream ?: throw IOException("ENET socket not connected")
        val inp = inputStream ?: throw IOException("ENET socket not connected")

        when (activeProtocol) {
            EnetProtocol.HSFZ -> {
                val frame = HsfzCodec.encodeHsfzDiag(config.testerAddress, config.targetAddress, udsRequest)
                out.write(frame)
                out.flush()

                // Read frames until we receive the diagnostic response (skipping ACK / Alive check)
                val maxFrames = 12
                repeat(maxFrames) {
                    val header = ByteArray(6)
                    inp.readFully(header)
                    val (len, ctrl) = HsfzCodec.decodeHsfzHeader(header)
                        ?: throw IOException("Malformed HSFZ frame header")
                    val body = ByteArray(len)
                    if (len > 0) inp.readFully(body)

                    when (ctrl) {
                        HsfzCodec.HSFZ_CTRL_ACK -> Unit // Wait for actual diagnostic response
                        HsfzCodec.HSFZ_CTRL_ALIVE_CHECK -> {
                            out.write(HsfzCodec.encodeHsfzAliveResponse(config.testerAddress))
                            out.flush()
                        }
                        HsfzCodec.HSFZ_CTRL_NACK -> {
                            throw IOException("Gateway returned HSFZ NACK")
                        }
                        HsfzCodec.HSFZ_CTRL_DIAG -> {
                            val uds = if (body.size > 2) body.copyOfRange(2, body.size) else ByteArray(0)
                            // Handle UDS NRC 0x78 (responsePending)
                            if (uds.size >= 3 && (uds[0].toInt() and 0xFF) == 0x7F && (uds[2].toInt() and 0xFF) == 0x78) {
                                // Keep looping for final positive/negative response
                            } else {
                                return@withContext uds
                            }
                        }
                    }
                }
                throw IOException("Timed out waiting for HSFZ diagnostic response")
            }

            EnetProtocol.DOIP -> {
                val frame = HsfzCodec.encodeDoipDiag(config.testerAddress, config.targetAddress, udsRequest)
                out.write(frame)
                out.flush()

                val maxFrames = 12
                repeat(maxFrames) {
                    val header = ByteArray(8)
                    inp.readFully(header)
                    val (type, len) = HsfzCodec.decodeDoipHeader(header)
                        ?: throw IOException("Malformed DoIP frame header")
                    val body = ByteArray(len)
                    if (len > 0) inp.readFully(body)

                    when (type) {
                        HsfzCodec.DOIP_TYPE_DIAG_ACK -> Unit
                        HsfzCodec.DOIP_TYPE_DIAG_NACK -> {
                            throw IOException("Gateway returned DoIP diagnostic NACK")
                        }
                        HsfzCodec.DOIP_TYPE_DIAG_MSG -> {
                            val uds = if (body.size > 4) body.copyOfRange(4, body.size) else ByteArray(0)
                            if (uds.size >= 3 && (uds[0].toInt() and 0xFF) == 0x7F && (uds[2].toInt() and 0xFF) == 0x78) {
                                // Wait for final response
                            } else {
                                return@withContext uds
                            }
                        }
                    }
                }
                throw IOException("Timed out waiting for DoIP diagnostic response")
            }
        }
    }

    fun isConnected(): Boolean = socket?.let { it.isConnected && !it.isClosed } == true

    fun disconnect() {
        runCatching { inputStream?.close() }
        runCatching { outputStream?.close() }
        runCatching { socket?.close() }
        inputStream = null
        outputStream = null
        socket = null
    }
}
