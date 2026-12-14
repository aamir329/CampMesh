package com.campmesh.app

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

data class NearbyPeer(val endpointId: String, val name: String)

/**
 * Offline phone-to-phone chat using Nearby Connections (Bluetooth/Wi-Fi Direct).
 * Group messages are store-and-forward relayed with a hop limit. Private messages
 * are sent only to the selected connected endpoint and are never relayed or cached.
 */
class MeshChat(
    private val context: Context,
    private val displayName: String,
    private val onMessage: (String) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onPeersChanged: (List<NearbyPeer>) -> Unit = {}
) {
    private val client: ConnectionsClient = Nearby.getConnectionsClient(context)
    private val serviceId = "com.campmesh.app"
    private val strategy = Strategy.P2P_CLUSTER
    private val peers = ConcurrentHashMap<String, String>()
    private val connecting = ConcurrentHashMap.newKeySet<String>()
    private val seen = LinkedHashSet<String>()
    private val messageCache = LinkedHashMap<String, String>()
    private val gatewayBeacons = ConcurrentHashMap<String, String>()
    private val prefs = context.getSharedPreferences("campmesh-mesh", Context.MODE_PRIVATE)
    var onAudio: ((ByteArray) -> Unit)? = null
    var onTunnelPacket: ((String, JSONObject) -> Unit)? = null
    var onPeerConnected: (() -> Unit)? = null

    fun localDisplayName(): String = displayName

    /** Send a live internet-tunnel frame to a named CampMesh peer through the mesh. */
    fun sendTunnel(targetName: String, frame: JSONObject) {
        if (targetName.isBlank()) return
        val envelope = JSONObject(frame.toString()).apply {
            put("type", "tunnel")
            put("id", UUID.randomUUID().toString())
            put("from", displayName)
            put("to", targetName)
            put("ttl", 8)
        }
        val packet = envelope.toString()
        if (targetName == "*") {
            when (envelope.optString("op")) {
                "gateway_announce" -> gatewayBeacons[displayName] = packet
                "gateway_off" -> gatewayBeacons.remove(displayName)
            }
        }
        synchronized(this) { markSeen("tunnel:${messageId(packet)}") }
        relay(packet, exceptEndpoint = null)
    }

    init {
        try {
            val saved = JSONArray(prefs.getString("relay-cache", "[]") ?: "[]")
            for (i in 0 until saved.length()) {
                val raw = saved.optString(i)
                val id = messageId(raw)
                if (id.isNotBlank()) {
                    messageCache[id] = raw
                    seen.add(id)
                }
            }
        } catch (_: Exception) { }
    }

    private fun messageId(raw: String): String = try {
        JSONObject(raw).optString("id")
    } catch (_: Exception) { raw.substringBefore('|') }

    @Synchronized
    private fun remember(raw: String) {
        val id = messageId(raw)
        if (id.isBlank()) return
        messageCache[id] = raw
        seen.add(id)
        while (messageCache.size > 150) {
            val oldest = messageCache.keys.first()
            messageCache.remove(oldest)
            seen.remove(oldest)
        }
        val saved = JSONArray()
        messageCache.values.forEach { saved.put(it) }
        prefs.edit().putString("relay-cache", saved.toString()).apply()
    }

    @Synchronized
    private fun markSeen(id: String): Boolean {
        if (id.isBlank() || seen.contains(id)) return false
        seen.add(id)
        while (seen.size > 5000) seen.remove(seen.first())
        return true
    }

    fun connectedPeers(): List<NearbyPeer> = peers.entries
        .map { NearbyPeer(it.key, it.value) }
        .sortedBy { it.name.lowercase() }

    private fun notifyPeers() = onPeersChanged(connectedPeers())

    private fun sendCachedTo(endpointId: String) {
        val payloads = synchronized(this) { messageCache.values.toList() }
        payloads.forEach { raw ->
            client.sendPayload(endpointId, Payload.fromBytes(raw.toByteArray(Charsets.UTF_8)))
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            if (bytes.isNotEmpty() && bytes[0] == 1.toByte()) {
                onAudio?.invoke(bytes)
                return
            }
            val raw = String(bytes, Charsets.UTF_8)
            val packet = try { JSONObject(raw) } catch (_: Exception) { null }
            if (packet == null) {
                // Read messages from older CampMesh builds during an upgrade.
                val old = raw.split("|", limit = 3)
                if (old.size == 3 && markSeen(old[0])) {
                    remember(raw)
                    onMessage("${old[1]}: ${old[2]}")
                    relay(raw, exceptEndpoint = endpointId)
                }
                return
            }
            val type = packet.optString("type", "group")
            val id = packet.optString("id")
            if (type == "tunnel") {
                if (!markSeen("tunnel:${id}")) return
                val destination = packet.optString("to")
                if (destination == displayName || destination == "*") {
                    onTunnelPacket?.invoke(endpointId, packet)
                }
                if (destination == "*") {
                    when (packet.optString("op")) {
                        "gateway_announce" -> gatewayBeacons[packet.optString("from")] = packet.toString()
                        "gateway_off" -> gatewayBeacons.remove(packet.optString("from"))
                    }
                }
                if (destination != displayName) {
                    val ttl = packet.optInt("ttl", 0)
                    if (ttl > 1) {
                        packet.put("ttl", ttl - 1)
                        relay(packet.toString(), exceptEndpoint = endpointId)
                    }
                }
                return
            }
            if (type == "private") {
                if (packet.optString("to") == displayName) {
                    onMessage("[Private] ${packet.optString("from", "Camper")}: ${packet.optString("text")}")
                } else if (packet.optString("toEndpoint") == "") {
                    // No forwarding: private traffic is intentionally endpoint-only.
                }
                return
            }
            if (type != "group" || !markSeen(id)) return
            val ttl = packet.optInt("ttl", 0)
            val sender = packet.optString("from", "Camper")
            val text = packet.optString("text")
            remember(raw)
            onMessage("$sender: $text")
            if (ttl > 1) {
                packet.put("ttl", ttl - 1)
                relay(packet.toString(), exceptEndpoint = endpointId)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }

    private val connectionCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            connecting.remove(endpointId)
            peers[endpointId] = info.endpointName
            notifyPeers()
            onStatus("Connecting to ${info.endpointName}; confirmation code ${info.authenticationDigits}")
            client.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            connecting.remove(endpointId)
            if (resolution.status.isSuccess) {
                sendCachedTo(endpointId)
                gatewayBeacons.values.forEach { raw ->
                    try {
                        val beacon = JSONObject(raw).put("ttl", 8)
                        client.sendPayload(endpointId, Payload.fromBytes(beacon.toString().toByteArray(Charsets.UTF_8)))
                    } catch (_: Exception) { }
                }
                onPeerConnected?.invoke()
                onStatus("Offline relay connected: ${peers.size} nearby device(s)")
            } else {
                peers.remove(endpointId)
                notifyPeers()
                onStatus("Could not connect to a nearby phone")
            }
        }

        override fun onDisconnected(endpointId: String) {
            connecting.remove(endpointId)
            peers.remove(endpointId)
            notifyPeers()
            onStatus("A phone left. ${peers.size} connected")
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (peers.containsKey(endpointId) || !connecting.add(endpointId)) return
            client.requestConnection(displayName, endpointId, connectionCallback)
                .addOnFailureListener {
                    connecting.remove(endpointId)
                    onStatus("Could not connect to ${info.endpointName}: ${it.message}")
                }
        }
        override fun onEndpointLost(endpointId: String) {}
    }

    fun start() {
        val adOptions = AdvertisingOptions.Builder().setStrategy(strategy).build()
        client.startAdvertising(displayName, serviceId, connectionCallback, adOptions)
            .addOnFailureListener { onStatus("Could not start advertising: ${it.message}") }
        val discOptions = DiscoveryOptions.Builder().setStrategy(strategy).build()
        client.startDiscovery(serviceId, discoveryCallback, discOptions)
            .addOnFailureListener { onStatus("Could not start searching: ${it.message}") }
        onStatus("Searching for nearby CampMesh phones...")
    }

    fun send(text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        if (body.length > 1500) { onStatus("Keep offline messages under 1,500 characters."); return }
        val packet = JSONObject().apply {
            put("type", "group")
            put("id", UUID.randomUUID().toString())
            put("from", displayName)
            put("text", body)
            put("createdAt", System.currentTimeMillis())
            put("ttl", 8)
        }.toString()
        remember(packet)
        if (peers.isEmpty()) onStatus("Saved on this phone. It will relay when another camper connects.")
        else relay(packet, exceptEndpoint = null)
    }

    fun sendPrivate(endpointId: String, text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        if (!peers.containsKey(endpointId)) { onStatus("That camper is no longer connected."); return }
        if (body.length > 1500) { onStatus("Keep private messages under 1,500 characters."); return }
        val packet = JSONObject().apply {
            put("type", "private")
            put("id", UUID.randomUUID().toString())
            put("from", displayName)
            put("to", peers[endpointId] ?: "Camper")
            put("text", body)
            put("createdAt", System.currentTimeMillis())
        }.toString()
        client.sendPayload(endpointId, Payload.fromBytes(packet.toByteArray(Charsets.UTF_8)))
    }

    private fun relay(raw: String, exceptEndpoint: String?) {
        val targets = peers.keys.filter { it != exceptEndpoint }
        if (targets.isNotEmpty()) client.sendPayload(targets, Payload.fromBytes(raw.toByteArray(Charsets.UTF_8)))
    }

    fun sendAudio(bytes: ByteArray) {
        val ids = peers.keys.toList()
        if (ids.isNotEmpty()) client.sendPayload(ids, Payload.fromBytes(bytes))
    }

    fun stop() {
        client.stopAllEndpoints()
        client.stopAdvertising()
        client.stopDiscovery()
        peers.clear()
        connecting.clear()
        notifyPeers()
    }
}
