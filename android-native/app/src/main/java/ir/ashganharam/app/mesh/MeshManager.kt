package ir.ashganharam.app.mesh

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

data class MeshPeer(val endpointId: String, val name: String, val connected: Boolean)

data class MeshState(
    val running: Boolean = false,
    val peers: List<MeshPeer> = emptyList(),
    val lastError: String? = null,
    val playServicesOk: Boolean = true,
) { val connectedCount get() = peers.count { it.connected } }

/**
 * Offline nearby network over Google Nearby Connections (Strategy.P2P_CLUSTER: Bluetooth, BLE and Wi-Fi,
 * no internet). Every device both advertises and discovers, connects automatically without pairing,
 * and relays signed envelopes (store-and-forward) with message-ID de-duplication and a hop limit.
 *
 * Limits (stated in the UI too): works only while the app is open; delivery is never guaranteed;
 * public channel messages are readable by anyone nearby running the app.
 */
class MeshManager(private val context: Context, private val db: MeshDatabase) {
    companion object {
        const val SERVICE_ID = "ir.ashganharam.mesh.v1"
        private const val TAG = "AshganMesh"
        const val MAX_STORED_FOREIGN = 500
        const val CHAT_TTL_MS = 6L * 60 * 60 * 1000
        const val SOS_TTL_MS = 2L * 60 * 60 * 1000
        const val CHAT_MAX_HOPS = 4
        const val SOS_MAX_HOPS = 8

        fun requiredPermissions(): Array<String> = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dao = db.dao()
    private val writeLock = Mutex()
    private val _state = MutableStateFlow(MeshState())
    val state: StateFlow<MeshState> = _state

    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }
    private val localName: String by lazy { "AH1-" + MeshIdentity.fingerprint }
    private val found = ConcurrentHashMap<String, String>()      // endpointId -> name
    private val connected = ConcurrentHashMap<String, String>()  // endpointId -> name
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val outgoing = ConcurrentHashMap<Long, String>()     // payloadId -> messageId

    // Single Flow instances so Compose collectors are not restarted on every recomposition.
    val chat by lazy { dao.chat() }
    val sos by lazy { dao.sos() }

    fun hasPermissions(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun housekeeping() {
        val now = System.currentTimeMillis()
        dao.pruneExpired(now)
        dao.pruneSeen(now - 48L * 60 * 60 * 1000)
    }

    private fun publishPeers() {
        val list = (found.keys + connected.keys).toSet().map { id ->
            MeshPeer(id, connected[id] ?: found[id] ?: id, connected.containsKey(id))
        }.sortedByDescending { it.connected }
        _state.update { it.copy(peers = list) }
    }

    fun start() {
        if (_state.value.running) return
        val gms = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        if (gms != ConnectionResult.SUCCESS) {
            _state.update { it.copy(playServicesOk = false, lastError = "سرویس‌های Google Play روی این گوشی در دسترس نیست؛ شبکهٔ آفلاین به آن نیاز دارد.") }
            return
        }
        if (!hasPermissions()) {
            _state.update { it.copy(lastError = "مجوزهای لازم داده نشده است.") }
            return
        }
        _state.update { it.copy(running = true, lastError = null, playServicesOk = true) }
        val strategy = Strategy.P2P_CLUSTER
        client.startAdvertising(localName, SERVICE_ID, lifecycle, AdvertisingOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { e -> onError("تبلیغ حضور ناموفق بود", e) }
        client.startDiscovery(SERVICE_ID, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build())
            .addOnFailureListener { e -> onError("جست‌وجوی دستگاه‌ها ناموفق بود", e) }
        scope.launch { housekeeping() }
    }

    fun stop() {
        runCatching {
            client.stopAdvertising(); client.stopDiscovery(); client.stopAllEndpoints()
        }
        found.clear(); connected.clear(); pending.clear()
        _state.update { MeshState(running = false, playServicesOk = it.playServicesOk) }
    }

    private fun onError(what: String, e: Exception) {
        Log.w(TAG, what, e)
        _state.update { it.copy(lastError = "$what: ${e.message ?: e.javaClass.simpleName}") }
    }

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            found[endpointId] = info.endpointName
            publishPeers()
            // Tie-break so that only one side initiates; the other side retries later if needed.
            if (localName > info.endpointName) requestConnection(endpointId)
            else scope.launch {
                delay(8000)
                if (found.containsKey(endpointId) && !connected.containsKey(endpointId)) requestConnection(endpointId)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            found.remove(endpointId); publishPeers()
        }
    }

    private fun requestConnection(endpointId: String) {
        if (connected.containsKey(endpointId) || !pending.add(endpointId)) return
        client.requestConnection(localName, endpointId, lifecycle)
            .addOnFailureListener { e ->
                pending.remove(endpointId)
                Log.d(TAG, "requestConnection failed $endpointId: ${e.message}")
            }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // No Bluetooth pairing dialog: both sides accept automatically.
            found[endpointId] = info.endpointName
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            pending.remove(endpointId)
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connected[endpointId] = found[endpointId] ?: endpointId
                    publishPeers()
                    scope.launch { syncTo(endpointId) }
                }
                else -> publishPeers()
            }
        }

        override fun onDisconnected(endpointId: String) {
            connected.remove(endpointId); publishPeers()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            scope.launch { handleIncoming(String(bytes, Charsets.UTF_8), endpointId) }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                val id = outgoing.remove(update.payloadId) ?: return
                scope.launch { dao.incHanded(id) }
            } else if (update.status == PayloadTransferUpdate.Status.FAILURE || update.status == PayloadTransferUpdate.Status.CANCELED) {
                outgoing.remove(update.payloadId)
            }
        }
    }

    /** Store-and-forward: a new neighbour receives everything still alive in our queue. */
    private suspend fun syncTo(endpointId: String) {
        housekeeping()
        dao.forwardable(System.currentTimeMillis()).forEach { transmit(it, listOf(endpointId)) }
    }

    private fun transmit(m: MeshMessageEntity, targets: List<String>) {
        if (targets.isEmpty()) return
        val hop = if (m.isMine) m.hopCount else m.hopCount + 1
        if (hop > m.maxHops) return
        val json = JSONObject(m.envelopeJson).put("hopCount", hop).toString()
        targets.forEach { ep ->
            val p = Payload.fromBytes(json.toByteArray(Charsets.UTF_8))
            outgoing[p.id] = m.messageId
            client.sendPayload(ep, p).addOnFailureListener { outgoing.remove(p.id) }
        }
    }

    private suspend fun handleIncoming(json: String, fromEndpoint: String) {
        val env = Envelope.parseAndVerify(json) ?: run { Log.d(TAG, "dropped invalid envelope"); return }
        if (Envelope.PUBLIC_CHANNEL !in env.recipientKeyIds) return
        if (env.senderKeyId == MeshIdentity.senderKeyId) return // our own message echoed back
        val payload = runCatching { JSONObject(String(env.payloadBytes(), Charsets.UTF_8)) }.getOrNull() ?: return
        val kind = payload.optString("kind")
        if (kind !in setOf("chat", "sos", "sos-cancel")) return
        val entity = writeLock.withLock {
            if (dao.seenCount(env.messageId) > 0) return
            dao.markSeen(SeenIdEntity(env.messageId, System.currentTimeMillis()))
            val e = MeshMessageEntity(
                messageId = env.messageId, kind = kind, senderKeyId = env.senderKeyId,
                senderLabel = "زائر " + MeshIdentity.fingerprintOf(env.senderKeyId).take(4),
                body = payload.optString("text").take(1000),
                lat = if (payload.has("lat")) payload.optDouble("lat") else null,
                lon = if (payload.has("lon")) payload.optDouble("lon") else null,
                landmark = payload.optString("landmark").takeIf { it.isNotBlank() }?.take(200),
                createdAtMs = env.createdAtMs, expiresAtMs = env.expiresAtMs, maxHops = env.maxHops, hopCount = env.hopCount,
                envelopeJson = json, isMine = false, receivedAtMs = System.currentTimeMillis(), handedToPeers = 0,
            )
            if (dao.insert(e) == -1L) return
            val over = dao.foreignCount() - MAX_STORED_FOREIGN
            if (over > 0) dao.evictOldestForeign(over)
            e
        }
        // Relay to every other neighbour.
        transmit(entity, connected.keys.filter { it != fromEndpoint })
    }

    /** Creates, stores and broadcasts a message. Returns the number of neighbours it was handed to right now. */
    suspend fun send(kind: String, text: String, lat: Double? = null, lon: Double? = null, landmark: String? = null): Int {
        val payload = JSONObject().put("v", 1).put("kind", kind).put("text", text.take(1000))
        if (lat != null && lon != null) { payload.put("lat", lat); payload.put("lon", lon) }
        if (!landmark.isNullOrBlank()) payload.put("landmark", landmark.take(200))
        val isSos = kind != "chat"
        val env = Envelope.create(payload, if (isSos) SOS_TTL_MS else CHAT_TTL_MS, if (isSos) SOS_MAX_HOPS else CHAT_MAX_HOPS)
        val e = MeshMessageEntity(
            env.messageId, kind, env.senderKeyId, "من", text.take(1000), lat, lon, landmark,
            env.createdAtMs, env.expiresAtMs, env.maxHops, 0, env.toJson(), true, env.createdAtMs, 0,
        )
        writeLock.withLock {
            dao.markSeen(SeenIdEntity(env.messageId, env.createdAtMs))
            dao.insert(e)
        }
        val targets = connected.keys.toList()
        transmit(e, targets)
        return targets.size
    }
}
