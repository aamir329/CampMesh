package com.campmesh.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import android.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.TreeMap
import java.util.concurrent.TimeUnit
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * CampMesh live internet gateway.
 *
 * A gateway phone opens real TCP/UDP sockets over its cellular network. A client
 * phone runs a local SOCKS5 endpoint; tun2socks feeds the Android VPN packets to
 * that endpoint. SOCKS control/data frames travel over the existing encrypted
 * Nearby Connections peer mesh. Frames are addressed by device name and may be
 * forwarded by intermediate CampMesh peers (TTL 8).
 */
class InternetShareController(
    private val context: Context,
    private val mesh: MeshChat,
    private val onStatus: (String) -> Unit,
    private val onGatewaysChanged: (List<String>) -> Unit = {},
    private val onAccessRequest: (String, (Boolean) -> Unit) -> Unit = { _, decision -> decision(false) }
) {
    companion object {
        const val LOCAL_SOCKS_PORT = 10808
        private const val MAX_TCP_CLIENTS = 12
        private const val CHUNK_SIZE = 6 * 1024
    }

    private data class PendingTcp(
        val socket: Socket,
        val latch: CountDownLatch = CountDownLatch(1),
        @Volatile var accepted: Boolean = false,
        @Volatile var error: String = ""
    )

    private data class UdpAssociation(
        val socket: DatagramSocket,
        @Volatile var lastClient: InetSocketAddress? = null
    )

    private data class TcpStream(
        val socket: Socket,
        var nextSequence: Int = 0,
        val waiting: TreeMap<Int, ByteArray> = TreeMap()
    )

    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private var gatewayNetworkCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile private var gatewayNetwork: Network? = null
    @Volatile private var gatewayActive = false
    @Volatile private var clientTarget = ""
    @Volatile private var localProxy: ServerSocket? = null
    private val gatewaySockets = ConcurrentHashMap<String, TcpStream>()
    private val gatewayUdpSockets = ConcurrentHashMap<String, DatagramSocket>()
    private val clientSockets = ConcurrentHashMap<String, TcpStream>()
    private val pendingTcp = ConcurrentHashMap<String, PendingTcp>()
    private val udpAssociations = ConcurrentHashMap<String, UdpAssociation>()
    private val udpExecutor = Executors.newFixedThreadPool(4)
    private val knownGateways = ConcurrentHashMap.newKeySet<String>()
    private val gatewayPublicKeys = ConcurrentHashMap<String, String>()
    private val peerKeys = ConcurrentHashMap<String, SecretKeySpec>()
    private val localKeyPair: KeyPair = createKeyPair()
    private val localPublicKey: String = Base64.encodeToString(localKeyPair.public.encoded, Base64.NO_WRAP)
    @Volatile private var clientHandshakeLatch: CountDownLatch? = null
    @Volatile private var handshakeStartedFor = ""
    private val allowedGatewayPeers = ConcurrentHashMap.newKeySet<String>()
    private val deniedGatewayPeers = ConcurrentHashMap.newKeySet<String>()
    private val pendingGatewayPeers = ConcurrentHashMap.newKeySet<String>()
    private val pendingGatewayOpens = ConcurrentHashMap<String, ConcurrentLinkedQueue<JSONObject>>()

    init {
        mesh.onTunnelPacket = { _, packet -> handleTunnelPacket(packet) }
        mesh.onPeerConnected = { if (gatewayActive) announceGateway() }
    }

    fun startGateway(source: String = "cellular") {
        if (gatewayActive) {
            onStatus("Internet Gateway is already running.")
            return
        }
        gatewayActive = true
        allowedGatewayPeers.clear()
        deniedGatewayPeers.clear()
        pendingGatewayPeers.clear()
        pendingGatewayOpens.clear()
        requestGatewayNetwork(source)
        announceGateway()
        onStatus("Gateway starting with ${if (source == "wifi") "Wi-Fi" else "SIM mobile data"}. Keep CampMesh open while it selects the internet connection.")
    }

    fun stopGateway() {
        if (gatewayActive) {
            mesh.sendTunnel("*", JSONObject().put("op", "gateway_off").put("connection", "gateway"))
        }
        gatewayActive = false
        allowedGatewayPeers.clear()
        deniedGatewayPeers.clear()
        pendingGatewayPeers.clear()
        pendingGatewayOpens.clear()
        gatewaySockets.values.forEach { closeQuietly(it.socket) }
        gatewaySockets.clear()
        gatewayUdpSockets.values.forEach { try { it.close() } catch (_: Exception) { } }
        gatewayUdpSockets.clear()
        gatewayNetworkCallback?.let { try { connectivity.unregisterNetworkCallback(it) } catch (_: Exception) { } }
        gatewayNetworkCallback = null
        gatewayNetwork = null
        onStatus("Internet Gateway stopped.")
    }

    fun startClient(gatewayName: String) {
        if (gatewayName.isBlank()) {
            onStatus("Select a nearby CampMesh gateway first.")
            return
        }
        stopClient()
        clientTarget = gatewayName
        clientHandshakeLatch = CountDownLatch(1)
        handshakeStartedFor = ""
        gatewayPublicKeys[gatewayName]?.let { beginClientHandshake(gatewayName, it) }
        try {
            val server = ServerSocket()
            server.reuseAddress = true
            server.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), LOCAL_SOCKS_PORT), 16)
            localProxy = server
            Thread({ acceptLocalSocks(server) }, "campmesh-socks-local").start()
            onStatus("Connected to gateway route $gatewayName. Starting the VPN permission step…")
        } catch (e: Exception) {
            stopClient()
            onStatus("Could not start the local internet tunnel: ${e.message}")
        }
    }

    fun stopClient() {
        clientTarget = ""
        clientHandshakeLatch?.countDown()
        clientHandshakeLatch = null
        handshakeStartedFor = ""
        try { localProxy?.close() } catch (_: Exception) { }
        localProxy = null
        clientSockets.values.forEach { closeQuietly(it.socket) }
        clientSockets.clear()
        pendingTcp.values.forEach { it.latch.countDown(); closeQuietly(it.socket) }
        pendingTcp.clear()
        udpAssociations.values.forEach { try { it.socket.close() } catch (_: Exception) { } }
        udpAssociations.clear()
        onStatus("Client internet tunnel stopped.")
    }

    fun isGatewayActive() = gatewayActive
    fun isClientActive() = clientTarget.isNotBlank()

    private fun requestGatewayNetwork(source: String) {
        try {
            val request = NetworkRequest.Builder()
                .addTransportType(if (source == "wifi") NetworkCapabilities.TRANSPORT_WIFI else NetworkCapabilities.TRANSPORT_CELLULAR)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    gatewayNetwork = network
                    onStatus("Gateway ON — ${if (source == "wifi") "Wi-Fi" else "SIM mobile data"} network selected. Waiting for CampMesh clients…")
                }
                override fun onLost(network: Network) {
                    if (gatewayNetwork == network) {
                        gatewayNetwork = null
                        gatewaySockets.values.forEach { closeQuietly(it.socket) }
                        gatewaySockets.clear()
                        gatewayUdpSockets.values.forEach { try { it.close() } catch (_: Exception) { } }
                        gatewayUdpSockets.clear()
                    }
                    onStatus("Gateway warning: selected ${if (source == "wifi") "Wi-Fi" else "mobile data"} network was lost. Check its internet connection.")
                }
                override fun onUnavailable() {
                    onStatus("Gateway warning: Android could not provide the selected ${if (source == "wifi") "Wi-Fi" else "mobile data"} network. Check that it has internet access.")
                }
            }
            gatewayNetworkCallback = callback
            connectivity.requestNetwork(request, callback)
        } catch (e: Exception) {
            onStatus("Gateway is running, but Android could not select the requested internet network: ${e.message}")
        }
    }

    private fun announceGateway() {
        if (gatewayActive) {
            mesh.sendTunnel("*", JSONObject().put("op", "gateway_announce").put("connection", "gateway").put("pub", localPublicKey))
        }
    }

    fun gatewayNames(): List<String> = knownGateways.toList().sorted()

    private fun handleTunnelPacket(packet: JSONObject) {
        val op = packet.optString("op")
        val peer = packet.optString("from")
        if (peer.isBlank()) return

        when (op) {
            "gateway_announce" -> {
                if (peer != mesh.localDisplayName()) {
                    knownGateways.add(peer)
                    val publicKey = packet.optString("pub")
                    if (publicKey.isNotBlank()) {
                        val oldKey = gatewayPublicKeys.put(peer, publicKey)
                        if (clientTarget == peer && (oldKey != publicKey || handshakeStartedFor != peer)) {
                            if (oldKey != null && oldKey != publicKey) {
                                peerKeys.remove(peer)
                                clientHandshakeLatch = CountDownLatch(1)
                                handshakeStartedFor = ""
                            }
                            beginClientHandshake(peer, publicKey)
                        }
                    }
                    onGatewaysChanged(gatewayNames())
                }
                return
            }
            "gateway_off" -> {
                knownGateways.remove(peer)
                gatewayPublicKeys.remove(peer)
                peerKeys.remove(peer)
                if (clientTarget == peer) {
                    stopClient()
                    onStatus("Gateway $peer stopped sharing its connection. The VPN route has been disconnected.")
                }
                onGatewaysChanged(gatewayNames())
                return
            }
            "hello" -> {
                if (!gatewayActive) return
                try {
                    val key = derivePeerKey(packet.optString("pub"))
                    peerKeys[peer] = key
                    sendFrame(peer, "hello_ack", "handshake")
                } catch (e: Exception) {
                    onStatus("Could not establish a secure tunnel with $peer: ${e.message}")
                }
                return
            }
            "sealed" -> {
                val key = peerKeys[peer] ?: return
                val inner = try { JSONObject(decryptFrame(key, packet.optString("payload"))) } catch (_: Exception) { return }
                val innerOp = inner.optString("op")
                val id = inner.optString("connection")
                if (innerOp == "hello_ack" && clientTarget == peer) {
                    clientHandshakeLatch?.countDown()
                    onStatus("Secure VPN link established with $peer.")
                    return
                }
                if (gatewayActive && (innerOp == "open" || innerOp == "data" || innerOp == "close" || innerOp == "udp")) {
                    handleGatewayFrame(peer, id, inner)
                }
                if (clientTarget == peer) handleClientFrame(id, inner)
                return
            }
        }
    }

    private fun beginClientHandshake(peer: String, gatewayPublicKey: String) {
        synchronized(this) {
            if (clientTarget != peer || handshakeStartedFor == peer) return
            try {
                peerKeys[peer] = derivePeerKey(gatewayPublicKey)
                val latch = clientHandshakeLatch ?: CountDownLatch(1)
                clientHandshakeLatch = latch
                handshakeStartedFor = peer
                mesh.sendTunnel(peer, JSONObject()
                    .put("op", "hello")
                    .put("connection", "handshake")
                    .put("pub", localPublicKey))
                Thread({
                    if (!latch.await(15, TimeUnit.SECONDS) && clientTarget == peer) {
                        handshakeStartedFor = ""
                        onStatus("Secure gateway handshake timed out. Check that the gateway is still running, then reconnect.")
                    }
                }, "campmesh-vpn-handshake").start()
            } catch (e: Exception) {
                handshakeStartedFor = ""
                onStatus("Could not prepare a secure tunnel: ${e.message}")
            }
        }
    }

    private fun createKeyPair(): KeyPair {
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        return generator.generateKeyPair()
    }

    private fun derivePeerKey(encodedPublicKey: String): SecretKeySpec {
        val remoteBytes = Base64.decode(encodedPublicKey, Base64.DEFAULT)
        val remotePublic = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(remoteBytes))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(localKeyPair.private)
        agreement.doPhase(remotePublic, true)
        val sharedSecret = agreement.generateSecret()
        val extract = Mac.getInstance("HmacSHA256")
        extract.init(SecretKeySpec("CampMesh-VPN-v1".toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val pseudoRandomKey = extract.doFinal(sharedSecret)
        val expand = Mac.getInstance("HmacSHA256")
        expand.init(SecretKeySpec(pseudoRandomKey, "HmacSHA256"))
        val keyBytes = expand.doFinal("campmesh-aes-gcm".toByteArray(Charsets.UTF_8)).copyOf(32)
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun encryptFrame(key: SecretKeySpec, plaintext: String): String {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)
    }

    private fun decryptFrame(key: SecretKeySpec, encoded: String): String {
        val bytes = Base64.decode(encoded, Base64.DEFAULT)
        if (bytes.size < 29) throw IOException("Encrypted tunnel frame is too short")
        val iv = bytes.copyOfRange(0, 12)
        val ciphertext = bytes.copyOfRange(12, bytes.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun handleGatewayFrame(peer: String, id: String, packet: JSONObject) {
        val operation = packet.optString("op")
        if (!allowedGatewayPeers.contains(peer)) {
            if (operation == "open" || operation == "udp") {
                requestGatewayAccess(peer, packet)
            } else if (operation == "data") {
                sendFrame(peer, "close", id)
            }
            return
        }
        when (operation) {
            "open" -> {
                if (gatewaySockets.size >= MAX_TCP_CLIENTS) {
                    sendFrame(peer, "open_err", id, JSONObject().put("message", "Gateway is busy"))
                    return
                }
                Thread({
                    var socket: Socket? = null
                    try {
                        val host = packet.optString("host")
                        val port = packet.optInt("port")
                        if (!validDestination(host, port)) throw IOException("Destination is not allowed")
                        val network = gatewayNetwork ?: throw IOException("The selected internet connection is not ready. Check Wi-Fi or mobile data on the gateway phone.")
                        val destination = network.getAllByName(host).firstOrNull() ?: throw IOException("Could not resolve destination")
                        if (destination.isAnyLocalAddress || destination.isLoopbackAddress || destination.isLinkLocalAddress || destination.isSiteLocalAddress || destination.isMulticastAddress) {
                            throw IOException("Private or local destinations are blocked")
                        }
                        val opened = network.socketFactory.createSocket()
                        socket = opened
                        opened.connect(InetSocketAddress(destination, port), 12000)
                        opened.soTimeout = 0
                        val key = "$peer|$id"
                        val stream = TcpStream(opened)
                        gatewaySockets[key] = stream
                        sendFrame(peer, "open_ok", id)
                        pumpGatewaySocket(peer, id, stream)
                    } catch (e: Exception) {
                        closeQuietly(socket)
                        sendFrame(peer, "open_err", id, JSONObject().put("message", e.message ?: "Connection failed"))
                    }
                }, "campmesh-gateway-open").start()
            }
            "data" -> {
                val stream = gatewaySockets["$peer|$id"] ?: return
                try {
                    val bytes = Base64.decode(packet.optString("data"), Base64.DEFAULT)
                    writeOrdered(stream, packet.optInt("sequence", -1), bytes)
                } catch (_: Exception) { closeGatewaySocket(peer, id) }
            }
            "close" -> {
                closeGatewaySocket(peer, id)
                closeGatewayUdp(peer, id)
            }
            "udp" -> handleGatewayUdp(peer, id, packet)
        }
    }

    private fun requestGatewayAccess(peer: String, packet: JSONObject) {
        if (deniedGatewayPeers.contains(peer)) {
            rejectGatewayRequest(peer, packet)
            return
        }
        val queue = pendingGatewayOpens.computeIfAbsent(peer) { ConcurrentLinkedQueue() }
        queue.add(JSONObject(packet.toString()))
        if (pendingGatewayPeers.add(peer)) {
            onAccessRequest(peer) { approved ->
                pendingGatewayPeers.remove(peer)
                val pending = pendingGatewayOpens.remove(peer)?.toList() ?: emptyList()
                if (approved && gatewayActive) {
                    allowedGatewayPeers.add(peer)
                    pending.forEach { request ->
                        handleGatewayFrame(peer, request.optString("connection"), request)
                    }
                } else {
                    deniedGatewayPeers.add(peer)
                    pending.forEach { request -> rejectGatewayRequest(peer, request) }
                    onStatus("Internet access denied for $peer.")
                }
            }
        }
    }

    private fun rejectGatewayRequest(peer: String, packet: JSONObject) {
        val id = packet.optString("connection")
        if (packet.optString("op") == "udp") {
            sendFrame(peer, "udp_denied", id)
        } else {
            sendFrame(peer, "open_err", id, JSONObject().put("message", "Gateway owner denied access"))
        }
    }

    private fun pumpGatewaySocket(peer: String, id: String, stream: TcpStream) {
        try {
            val input = stream.socket.getInputStream()
            val buffer = ByteArray(CHUNK_SIZE)
            var sequence = 0
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                val chunk = buffer.copyOf(count)
                sendFrame(peer, "data", id, JSONObject().put("data", Base64.encodeToString(chunk, Base64.NO_WRAP)).put("sequence", sequence++))
            }
        } catch (_: Exception) { }
        finally { closeGatewaySocket(peer, id); sendFrame(peer, "close", id) }
    }

    private fun writeOrdered(stream: TcpStream, sequence: Int, bytes: ByteArray) {
        synchronized(stream) {
            if (sequence < 0) {
                stream.socket.getOutputStream().write(bytes)
                stream.socket.getOutputStream().flush()
                return
            }
            if (sequence < stream.nextSequence) return
            stream.waiting[sequence] = bytes
            while (true) {
                val next = stream.waiting.remove(stream.nextSequence) ?: break
                stream.socket.getOutputStream().write(next)
                stream.nextSequence++
            }
            stream.socket.getOutputStream().flush()
        }
    }

    private fun closeGatewaySocket(peer: String, id: String) {
        gatewaySockets.remove("$peer|$id")?.let { closeQuietly(it.socket) }
    }

    private fun handleGatewayUdp(peer: String, id: String, packet: JSONObject) {
        try {
            udpExecutor.execute {
                try {
                    if (!gatewayActive) return@execute
                    val host = packet.optString("host")
                    val port = packet.optInt("port")
                    if (!validDestination(host, port)) return@execute
                    val payload = Base64.decode(packet.optString("data"), Base64.DEFAULT)
                    if (payload.size > 12000) return@execute
                    val network = gatewayNetwork ?: return@execute
                    val address = network.getAllByName(host).firstOrNull() ?: return@execute
                    if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress) return@execute
                    val key = "$peer|$id"
                    var udp = gatewayUdpSockets[key]
                    if (udp == null) {
                        synchronized(gatewayUdpSockets) {
                            udp = gatewayUdpSockets[key]
                            if (udp == null) {
                                val created = DatagramSocket()
                                network.bindSocket(created)
                                created.soTimeout = 0
                                gatewayUdpSockets[key] = created
                                udp = created
                                Thread({ pumpGatewayUdp(peer, id, created) }, "campmesh-gateway-udp-recv").start()
                            }
                        }
                    }
                    val active = udp ?: return@execute
                    synchronized(active) {
                        active.send(DatagramPacket(payload, payload.size, address, port))
                    }
                } catch (_: Exception) { }
            }
        } catch (_: Exception) { }
    }

    private fun pumpGatewayUdp(peer: String, id: String, udp: DatagramSocket) {
        val buffer = ByteArray(15000)
        while (!udp.isClosed && gatewayActive) {
            try {
                val response = DatagramPacket(buffer, buffer.size)
                udp.receive(response)
                val reply = response.data.copyOfRange(response.offset, response.offset + response.length)
                sendFrame(peer, "udp_reply", id, JSONObject()
                    .put("host", response.address.hostAddress ?: "")
                    .put("port", response.port)
                    .put("data", Base64.encodeToString(reply, Base64.NO_WRAP)))
            } catch (_: SocketException) { break }
            catch (_: Exception) { }
        }
    }

    private fun closeGatewayUdp(peer: String, id: String) {
        gatewayUdpSockets.remove("$peer|$id")?.let { try { it.close() } catch (_: Exception) { } }
    }

    private fun handleClientFrame(id: String, packet: JSONObject) {
        when (packet.optString("op")) {
            "open_ok" -> pendingTcp[id]?.let { it.accepted = true; it.latch.countDown() }
            "open_err" -> pendingTcp[id]?.let { it.error = packet.optString("message", "Gateway refused connection"); it.latch.countDown() }
            "data" -> {
                val stream = clientSockets[id] ?: return
                try {
                    val bytes = Base64.decode(packet.optString("data"), Base64.DEFAULT)
                    writeOrdered(stream, packet.optInt("sequence", -1), bytes)
                } catch (_: Exception) { closeClientSocket(id) }
            }
            "close" -> closeClientSocket(id)
            "udp_denied" -> {
                udpAssociations.remove(id)?.socket?.close()
                onStatus("Gateway owner denied internet access for this phone.")
            }
            "udp_reply" -> {
                val association = udpAssociations[id] ?: return
                val target = association.lastClient ?: return
                try {
                    val host = packet.optString("host")
                    val port = packet.optInt("port")
                    val data = Base64.decode(packet.optString("data"), Base64.DEFAULT)
                    val address = InetAddress.getByName(host)
                    val header = socksUdpPacket(address, port, data)
                    association.socket.send(DatagramPacket(header, header.size, target))
                } catch (_: Exception) { }
            }
        }
    }

    private fun acceptLocalSocks(server: ServerSocket) {
        while (!server.isClosed) {
            try {
                val socket = server.accept()
                socket.tcpNoDelay = true
                Thread({ handleSocksClient(socket) }, "campmesh-socks-client").start()
            } catch (_: SocketException) { break }
            catch (e: Exception) { if (!server.isClosed) onStatus("Local SOCKS proxy error: ${e.message}") }
        }
    }

    private fun handleSocksClient(socket: Socket) {
        val input = DataInputStream(socket.getInputStream())
        val output = DataOutputStream(socket.getOutputStream())
        try {
            val version = input.readUnsignedByte()
            if (version != 5) throw IOException("SOCKS5 required")
            val methodCount = input.readUnsignedByte()
            repeat(methodCount) { input.readUnsignedByte() }
            output.write(byteArrayOf(5, 0)); output.flush()

            val reqVersion = input.readUnsignedByte()
            val command = input.readUnsignedByte()
            input.readUnsignedByte() // reserved
            val atyp = input.readUnsignedByte()
            if (reqVersion != 5) throw IOException("Invalid SOCKS request")
            val host = readSocksHost(input, atyp)
            val port = input.readUnsignedShort()
            val id = UUID.randomUUID().toString()
            val secureReady = clientHandshakeLatch?.await(15, TimeUnit.SECONDS) == true
            if (!secureReady) {
                writeSocksReply(output, 5)
                return
            }

            when (command) {
                1 -> {
                    if (!validDestination(host, port)) { writeSocksReply(output, 2); return }
                    val pending = PendingTcp(socket)
                    pendingTcp[id] = pending
                    clientSockets[id] = TcpStream(socket)
                    sendFrame(clientTarget, "open", id, JSONObject().put("host", host).put("port", port))
                    if (!pending.latch.await(15, TimeUnit.SECONDS) || !pending.accepted) {
                        writeSocksReply(output, 5)
                        sendFrame(clientTarget, "close", id)
                        closeClientSocket(id)
                        return
                    }
                    pendingTcp.remove(id)
                    writeSocksReply(output, 0)
                    pumpClientSocket(id, clientSockets[id] ?: TcpStream(socket))
                }
                3 -> {
                    val relay = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
                    relay.soTimeout = 0
                    val association = UdpAssociation(relay)
                    udpAssociations[id] = association
                    writeUdpAssociateReply(output, relay.localPort)
                    Thread({ readClientUdp(id, association) }, "campmesh-socks-udp").start()
                    // Keep the TCP control socket alive until the client closes it.
                    while (!socket.isClosed && input.read() != -1) { }
                    udpAssociations.remove(id)?.socket?.close()
                    sendFrame(clientTarget, "close", id)
                }
                else -> writeSocksReply(output, 7)
            }
        } catch (_: Exception) {
        } finally {
            closeQuietly(socket)
        }
    }

    private fun pumpClientSocket(id: String, stream: TcpStream) {
        try {
            val input = stream.socket.getInputStream()
            val buffer = ByteArray(CHUNK_SIZE)
            var sequence = 0
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                sendFrame(clientTarget, "data", id, JSONObject().put("data", Base64.encodeToString(buffer.copyOf(count), Base64.NO_WRAP)).put("sequence", sequence++))
            }
        } catch (_: Exception) { }
        finally { sendFrame(clientTarget, "close", id); closeClientSocket(id) }
    }

    private fun readClientUdp(id: String, association: UdpAssociation) {
        val buffer = ByteArray(16000)
        while (!association.socket.isClosed && clientTarget.isNotBlank()) {
            try {
                val datagram = DatagramPacket(buffer, buffer.size)
                association.socket.receive(datagram)
                association.lastClient = datagram.socketAddress as? InetSocketAddress
                val parsed = parseSocksUdp(datagram.data.copyOfRange(datagram.offset, datagram.offset + datagram.length)) ?: continue
                sendFrame(clientTarget, "udp", id, JSONObject()
                    .put("host", parsed.first)
                    .put("port", parsed.second)
                    .put("data", Base64.encodeToString(parsed.third, Base64.NO_WRAP)))
            } catch (_: SocketException) { break }
            catch (_: Exception) { }
        }
    }

    private fun sendFrame(target: String, op: String, id: String, extra: JSONObject = JSONObject()) {
        if (target.isBlank()) return
        val key = peerKeys[target] ?: return
        val frame = JSONObject().put("op", op).put("connection", id)
        val keys = extra.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            frame.put(name, extra.get(name))
        }
        try {
            mesh.sendTunnel(target, JSONObject()
                .put("op", "sealed")
                .put("connection", "sealed")
                .put("payload", encryptFrame(key, frame.toString())))
        } catch (e: Exception) {
            onStatus("Could not encrypt internet tunnel data: ${e.message}")
        }
    }

    private fun closeClientSocket(id: String) {
        clientSockets.remove(id)?.let { closeQuietly(it.socket) }
        pendingTcp.remove(id)?.let { closeQuietly(it.socket); it.latch.countDown() }
    }

    private fun validDestination(host: String, port: Int): Boolean {
        if (host.isBlank() || port !in 1..65535) return false
        val lower = host.lowercase()
        if (lower == "localhost" || lower.endsWith(".local")) return false
        if (lower == "127.0.0.1" || lower.startsWith("10.") || lower.startsWith("192.168.") || lower.startsWith("169.254.")) return false
        if (lower.startsWith("172.")) {
            val second = lower.removePrefix("172.").substringBefore(".").toIntOrNull() ?: -1
            if (second in 16..31) return false
        }
        return true
    }

    private fun readSocksHost(input: DataInputStream, atyp: Int): String = when (atyp) {
        1 -> InetAddress.getByAddress(ByteArray(4).also { input.readFully(it) }).hostAddress
        3 -> ByteArray(input.readUnsignedByte()).also { input.readFully(it) }.toString(Charsets.UTF_8)
        4 -> InetAddress.getByAddress(ByteArray(16).also { input.readFully(it) }).hostAddress
        else -> throw IOException("Unsupported SOCKS address type")
    }

    private fun writeSocksReply(output: DataOutputStream, code: Int) {
        output.write(byteArrayOf(5, code.toByte(), 0, 1, 0, 0, 0, 0, 0, 0)); output.flush()
    }

    private fun writeUdpAssociateReply(output: DataOutputStream, port: Int) {
        output.write(byteArrayOf(5, 0, 0, 1, 127, 0, 0, 1, (port shr 8).toByte(), port.toByte())); output.flush()
    }

    private fun parseSocksUdp(packet: ByteArray): Triple<String, Int, ByteArray>? {
        try {
            val input = DataInputStream(packet.inputStream())
            if (input.readUnsignedByte() != 0 || input.readUnsignedByte() != 0) return null
            if (input.readUnsignedByte() != 0) return null // FRAG unsupported
            val atyp = input.readUnsignedByte()
            val host = readSocksHost(input, atyp)
            val port = input.readUnsignedShort()
            val data = ByteArray(input.available())
            input.readFully(data)
            return Triple(host, port, data)
        } catch (_: Exception) { return null }
    }

    private fun socksUdpPacket(address: InetAddress, port: Int, data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val bytes = address.address
        out.write(byteArrayOf(0, 0, 0, if (bytes.size == 16) 4 else 1))
        out.write(bytes)
        out.write(byteArrayOf((port shr 8).toByte(), port.toByte()))
        out.write(data)
        return out.toByteArray()
    }

    private fun closeQuietly(socket: Socket?) { try { socket?.close() } catch (_: Exception) { } }

    fun close() {
        stopClient()
        stopGateway()
        mesh.onTunnelPacket = null
        mesh.onPeerConnected = null
        udpExecutor.shutdownNow()
    }
}
