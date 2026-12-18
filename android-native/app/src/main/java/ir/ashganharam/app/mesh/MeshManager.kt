package ir.ashganharam.app.mesh

import ir.ashganharam.app.core.i18n.tr

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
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
import com.google.android.gms.tasks.Task
import ir.ashganharam.app.core.ProfileStore
import ir.ashganharam.app.core.mawkib.MawkibMerge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/** A nearby phone. [key]/[displayName]/[avatar] are filled once its signed "hello" arrived (v1.4+ phones). */
data class MeshPeer(val endpointId: String, val name: String, val connected: Boolean, val key: String? = null, val displayName: String = "", val avatar: String? = null)

enum class MeshPhase { OFF, CHECKING, STARTING, ACTIVE, PARTIAL, WAITING_RADIO, FAILED }

data class MeshState(
    val phase: MeshPhase = MeshPhase.OFF,
    val peers: List<MeshPeer> = emptyList(),
    val lastError: String? = null,
    val errorCode: Int? = null,
    val attempt: Int = 0,
    val playServicesOk: Boolean = true,
    val radio: RadioStatus? = null,
) {
    val connectedCount get() = peers.count { it.connected }
    /** The user wants the network on (the switch). */
    val running get() = phase != MeshPhase.OFF
    val working get() = phase == MeshPhase.ACTIVE || phase == MeshPhase.PARTIAL
}

sealed interface MeshEvent {
    data class SosChanged(val sosId: String, val kind: String, val fromOther: Boolean) : MeshEvent
}

/**
 * Offline nearby network over Google Nearby Connections (Strategy.P2P_CLUSTER: Bluetooth, BLE and Wi-Fi,
 * no internet). Every device both advertises and discovers, connects automatically without pairing,
 * and relays signed envelopes (store-and-forward) with message-ID de-duplication and a hop limit.
 *
 * Start-up is staged and self-healing: radios are checked first; advertising starts, then discovery
 * ~0.6 s later (starting both at once on a cold Bluetooth stack is a common cause of STATUS_RADIO_ERROR
 * 8007); failures are retried with exponential back-off (low-power advertising from the 3rd try); when only
 * discovery works the network runs in a "partial" mode; Bluetooth/Wi-Fi/location changes restart it.
 */
class MeshManager(private val context: Context, private val db: MeshDatabase, private val profile: ProfileStore) {
    companion object {
        const val SERVICE_ID = "ir.ashganharam.mesh.v1"
        private const val TAG = "AshganMesh"
        const val MAX_STORED_FOREIGN = 600
        const val CHAT_TTL_MS = 6L * 60 * 60 * 1000
        const val SOS_TTL_MS = 2L * 60 * 60 * 1000
        const val MAWKIB_TTL_MS = 23L * 60 * 60 * 1000
        const val CHAT_MAX_HOPS = 4
        const val SOS_MAX_HOPS = 8
        const val MAWKIB_MAX_HOPS = 6
        private const val MAX_ATTEMPTS = 6
        val SOS_KINDS = setOf("sos", "sos-claim", "sos-release", "sos-found", "sos-cancel", SosRepo.PING)
        const val REPORT_KIND = "report"
        const val REPORT_TTL_MS = 23L * 60 * 60 * 1000
        const val REPORT_MAX_HOPS = 6
        val CARAVAN_KINDS = setOf("caravan-msg", "caravan-join", "caravan-key", "caravan-remove")
        /** A piece of a photo or voice message (see core/media). */
        const val MEDIA_CHUNK = "media-chunk"
        /** Private 1:1 messages (end-to-end encrypted, see core/dm) and the X25519 key exchange for them. */
        const val DM_MSG = "dm-msg"
        const val DM_KEY = "dm-key"
        val DM_KINDS = setOf(DM_MSG, DM_KEY)
        /** Lost & found board post (public, signed, see core/lostfound). */
        const val LOST_FOUND = "lostfound"
        /** Signed hello sent once to each directly connected phone: who I am (name/photo per privacy, X25519 key). Never stored or relayed. */
        const val HELLO = "hello"
        const val HELLO_RCPT = "direct-hello-channel-v1"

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
    val dao = db.dao()
    private val writeLock = Mutex()
    private val _state = MutableStateFlow(MeshState())
    val state: StateFlow<MeshState> = _state
    private val _events = MutableSharedFlow<MeshEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<MeshEvent> = _events

    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }
    private val localName: String by lazy { "AH1-" + MeshIdentity.fingerprint }
    private val found = ConcurrentHashMap<String, String>()      // endpointId -> name
    private val connected = ConcurrentHashMap<String, String>()  // endpointId -> name
    private val pending = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())  // newKeySet() needs API 24
    private val outgoing = ConcurrentHashMap<Long, String>()     // payloadId -> messageId
    private var startJob: Job? = null
    private var receiverRegistered = false

    /** Chat media files and their chunk transfer. Set by the app. */
    var media: MediaStore? = null
    /** True when this phone is an active member of the caravan (set by CaravanService). */
    var isCaravanMember: (String) -> Boolean = { false }
    private val mediaQuota = ir.ashganharam.app.core.media.MediaPolicy.SenderQuota()

    /** Set by the app; receives every verified caravan envelope after it is stored. */
    var caravanHandler: (suspend (MeshMessageEntity, JSONObject) -> Unit)? = null
    /** Set by CaravanService: sends an SOS (same sosId) to every caravan of mine, encrypted, BEFORE the public broadcast. */
    var caravanSos: (suspend (sosId: String, text: String, lat: Double?, lon: Double?) -> Unit)? = null
    /** Returns a fresh GPS fix for SOS re-announcements (null = keep the last one). Set by the app. */
    var freshLocation: (suspend () -> android.location.Location?)? = null
    val reports by lazy { dao.reports() }
    private var reannounceJob: Job? = null

    /** Set by DmService: every verified private-message envelope addressed to ME, after it is stored. */
    var dmHandler: (suspend (MeshMessageEntity, JSONObject) -> Unit)? = null
    /** Set by LostFoundService: every verified lost & found post, after it is stored. */
    var lostFoundHandler: (suspend (MeshMessageEntity, org.json.JSONObject) -> Unit)? = null
    /** Set by DmService: a signed sighting of (signing key, X25519 key, name, photo). */
    var keyLearned: ((key: String, xB64: String?, name: String, avatar: String?, atMs: Long) -> Unit)? = null
    /** My X25519 public key (base64) for private messages; set by DmService. */
    var myXPub: () -> String? = { null }
    /** Runs on every new neighbour, after the queue sync (lost & found re-announcements). */
    var extraSync: (suspend () -> Unit)? = null
    /** Low-power settings: (manual switch, automatic below 20 %). Set by the app. */
    var powerPrefs: () -> Pair<Boolean, Boolean> = { false to true }
    private val _power = MutableStateFlow(ir.ashganharam.app.core.power.MeshPower.NORMAL)
    /** Current power mode of the mesh (shown in Settings). */
    val power: StateFlow<ir.ashganharam.app.core.power.MeshPower.Mode> = _power
    private val _battery = MutableStateFlow(ir.ashganharam.app.core.power.Battery.Status(null, false))
    val battery: StateFlow<ir.ashganharam.app.core.power.Battery.Status> = _battery
    private var powerJob: Job? = null
    private val powerKick = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    @Volatile private var discoveryPaused = false
    private val helloInfo = ConcurrentHashMap<String, Triple<String, String, String?>>()   // endpointId -> (key, name, avatar)

    // Single Flow instances so Compose collectors are not restarted on every recomposition.
    val chat by lazy { dao.chat() }
    val sos by lazy { dao.sos() }
    val mawkibs by lazy { dao.mawkibs() }

    fun hasPermissions(): Boolean = requiredPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    fun missingPermissions(): List<String> = requiredPermissions().filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }

    fun radioStatus() = RadioCheck.status(context).also { r -> _state.update { it.copy(radio = r) } }

    suspend fun housekeeping() {
        val now = System.currentTimeMillis()
        dao.pruneExpired(now)
        dao.pruneSeen(now - 48L * 60 * 60 * 1000)
        dao.pruneMawkibs(now - 10L * 24 * 60 * 60 * 1000)
        dao.pruneReports(now - 7L * 24 * 60 * 60 * 1000)
        runCatching { media?.prune(now) }
    }

    private fun publishPeers() {
        val list = (found.keys + connected.keys).toSet().map { id ->
            val h = helloInfo[id]
            MeshPeer(id, connected[id] ?: found[id] ?: id, connected.containsKey(id), h?.first, h?.second.orEmpty(), h?.third)
        }.sortedByDescending { it.connected }
        _state.update { it.copy(peers = list) }
    }

    // ------------------------------------------------------------------ start / stop

    fun start() {
        registerRadioReceiver()
        startJob?.cancel()
        startJob = scope.launch { startSequence() }
    }

    fun stop() {
        startJob?.cancel(); startJob = null
        stopRadios()
        found.clear(); connected.clear(); pending.clear()
        _state.update { MeshState(phase = MeshPhase.OFF, playServicesOk = it.playServicesOk, radio = it.radio) }
    }

    private fun stopRadios() {
        runCatching { client.stopAdvertising() }
        runCatching { client.stopDiscovery() }
        runCatching { client.stopAllEndpoints() }
    }

    private suspend fun <T> Task<T>.awaitCode(): Int? = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { if (cont.isActive) cont.resume(null) }
        addOnFailureListener { e -> if (cont.isActive) cont.resume((e as? ApiException)?.statusCode ?: ConnectionsStatusCodes.STATUS_ERROR) }
        addOnCanceledListener { if (cont.isActive) cont.resume(ConnectionsStatusCodes.STATUS_ERROR) }
    }

    private suspend fun startSequence() {
        _state.update { it.copy(phase = MeshPhase.CHECKING, lastError = null, errorCode = null, attempt = 0) }
        val gms = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        if (gms != ConnectionResult.SUCCESS) {
            _state.update { it.copy(phase = MeshPhase.FAILED, playServicesOk = false,
                lastError = tr("سرویس‌های Google Play روی این گوشی در دسترس نیست یا قدیمی است؛ شبکهٔ آفلاین به آن نیاز دارد.", "خدمات Google Play غير متوفرة أو قديمة على هذا الهاتف؛ والشبكة دون إنترنت تحتاجها.", "Google Play services are missing or outdated on this phone; the offline network needs them.")) }
            return
        }
        if (!hasPermissions()) {
            _state.update { it.copy(phase = MeshPhase.FAILED, lastError = tr("مجوزهای «دستگاه‌های نزدیک» و «موقعیت» داده نشده است.", "لم تُمنح أذونات «الأجهزة القريبة» و«الموقع».", "The «Nearby devices» and «Location» permissions were not granted.")) }
            return
        }
        scope.launch { housekeeping(); reannounceMawkibs(force = false) }
        var attempt = 0
        var lastCode: Int? = null
        while (scope.isActive) {
            val radio = radioStatus()
            if (radio.blocking) {
                _state.update { it.copy(phase = MeshPhase.WAITING_RADIO, lastError = waitingText(radio)) }
                return  // the radio receiver restarts us when the user turns it on
            }
            attempt++
            _state.update { it.copy(phase = MeshPhase.STARTING, attempt = attempt) }
            stopRadios()
            delay(if (attempt == 1) 250 else 600)
            val lowPower = attempt >= 3 || _power.value.lowPower
            discoveryPaused = false
            val strategy = Strategy.P2P_CLUSTER
            val adv = client.startAdvertising(localName, SERVICE_ID, lifecycle,
                AdvertisingOptions.Builder().setStrategy(strategy).setLowPower(lowPower).build()).awaitCode()
            val advOk = adv == null || adv == ConnectionsStatusCodes.STATUS_ALREADY_ADVERTISING
            delay(600)
            val disc = client.startDiscovery(SERVICE_ID, discovery, DiscoveryOptions.Builder().setStrategy(strategy).build()).awaitCode()
            val discOk = disc == null || disc == ConnectionsStatusCodes.STATUS_ALREADY_DISCOVERING
            Log.i(TAG, "start attempt $attempt adv=$adv disc=$disc lowPower=$lowPower")
            if (advOk && discOk) {
                _state.update { it.copy(phase = MeshPhase.ACTIVE, lastError = null, errorCode = null) }
                ensurePowerLoop()
                return
            }
            lastCode = if (!advOk) adv else disc
            if (discOk && attempt >= 3) {
                // Others cannot find us, but we can still find and connect to them.
                ensurePowerLoop()
                _state.update { it.copy(phase = MeshPhase.PARTIAL, errorCode = adv,
                    lastError = tr("فقط جست‌وجو فعال است: گوشی شما گوشی‌های نزدیک را پیدا می‌کند ولی خودش دیده نمی‌شود. برنامه هر دقیقه دوباره امتحان می‌کند.", "البحث فقط يعمل: هاتفك يجد الهواتف القريبة لكنه غير مرئي لها. يعيد التطبيق المحاولة كل دقيقة.", "Only searching works: your phone finds nearby phones but they cannot see it. The app retries every minute.")) }
                delay(60_000)
                continue
            }
            if (!RadioCheck.retryable(lastCode) || attempt >= MAX_ATTEMPTS) break
            _state.update { it.copy(errorCode = lastCode, lastError = RadioCheck.friendly(lastCode) + tr(" (تلاش ", " (محاولة ", " (attempt ") + faNum(attempt) + tr(" از ", " من ", " of ") + faNum(MAX_ATTEMPTS) + ")") }
            delay((1500L shl (attempt - 1)).coerceAtMost(30_000))
        }
        stopRadios()
        _state.update { it.copy(phase = MeshPhase.FAILED, errorCode = lastCode, lastError = RadioCheck.friendly(lastCode)) }
        // Keep trying slowly in the background while the switch is on.
        delay(90_000)
        if (_state.value.phase == MeshPhase.FAILED) start()
    }

    private fun faNum(n: Int) = n.toString().map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")

    private fun waitingText(r: RadioStatus) = buildString {
        if (!r.bluetoothOn) append(tr("بلوتوث خاموش است. برای پیدا کردن گوشی‌های نزدیک، بلوتوث را روشن کنید (اینترنت لازم نیست).", "البلوتوث مطفأ. شغّله للعثور على الهواتف القريبة (لا حاجة للإنترنت).", "Bluetooth is off. Turn it on to find nearby phones (no internet needed)."))
        if (r.locationRequired && !r.locationOn) { if (isNotEmpty()) append(" "); append(tr("موقعیت مکانی (Location) گوشی خاموش است؛ اندروید این نسخه برای جست‌وجوی دستگاه‌ها به آن نیاز دارد.", "خدمة الموقع (Location) مطفأة؛ وهذا الإصدار من أندرويد يحتاجها للبحث عن الأجهزة.", "Location is off; this Android version needs it to search for devices.")) }
    }

    private val radioReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val st = _state.value
            if (st.phase == MeshPhase.OFF) return
            val r = radioStatus()
            if (r.blocking && st.phase != MeshPhase.WAITING_RADIO) {
                startJob?.cancel(); stopRadios(); found.clear(); connected.clear(); publishPeers()
                _state.update { it.copy(phase = MeshPhase.WAITING_RADIO, lastError = waitingText(r)) }
            } else if (!r.blocking && (st.phase == MeshPhase.WAITING_RADIO || st.phase == MeshPhase.FAILED)) {
                start()
            }
        }
    }

    private fun registerRadioReceiver() {
        if (receiverRegistered) return
        val f = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        runCatching { ContextCompat.registerReceiver(context.applicationContext, radioReceiver, f, ContextCompat.RECEIVER_EXPORTED); receiverRegistered = true }
    }

    // ------------------------------------------------------------------ connections

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            found[endpointId] = info.endpointName
            publishPeers()
            // Tie-break so that only one side initiates; the other side retries later if needed.
            if (localName > info.endpointName || _state.value.phase == MeshPhase.PARTIAL) requestConnection(endpointId)
            else scope.launch {
                delay(8000)
                if (found.containsKey(endpointId) && !connected.containsKey(endpointId)) requestConnection(endpointId)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            found.remove(endpointId); publishPeers()
        }
    }

    private fun requestConnection(endpointId: String, tries: Int = 0) {
        if (connected.containsKey(endpointId) || !pending.add(endpointId)) return
        client.requestConnection(localName, endpointId, lifecycle)
            .addOnFailureListener { e ->
                pending.remove(endpointId)
                val code = (e as? ApiException)?.statusCode
                Log.d(TAG, "requestConnection failed $endpointId: $code")
                if (code != ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT && tries < 3) scope.launch {
                    delay(2000L * (tries + 1) + (0..1500).random())
                    if (found.containsKey(endpointId)) requestConnection(endpointId, tries + 1)
                }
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
                    scope.launch { runCatching { sendHello(endpointId) }; syncTo(endpointId) }
                }
                else -> publishPeers()
            }
        }

        override fun onDisconnected(endpointId: String) {
            connected.remove(endpointId); helloInfo.remove(endpointId); publishPeers()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            scope.launch { runCatching { handleIncoming(String(bytes, Charsets.UTF_8), endpointId) }.onFailure { Log.w(TAG, "incoming", it) } }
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

    // ------------------------------------------------------------------ store and forward

    /** Store-and-forward: a new neighbour receives everything still alive in our queue (minus closed SOS traffic). */
    private suspend fun syncTo(endpointId: String) {
        housekeeping()
        reannounceMawkibs(force = false)
        val now = System.currentTimeMillis()
        val closed = SosRepo.closedIds(dao.sosNow(), now)
        dao.forwardable(now).forEach { m ->
            if (m.kind in SOS_KINDS && !SosRepo.isTerminal(m.kind)) {
                val sid = m.refId ?: m.messageId
                if (sid in closed) return@forEach
            }
            transmit(m, listOf(endpointId))
        }
        runCatching { extraSync?.invoke() }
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

    private fun cleanAvatar(s: String?) = s?.takeIf { it.length in 16..4000 && it.matches(Regex("^[A-Za-z0-9+/=]+$")) }
    private fun cleanName(s: String?) = s.orEmpty().replace(Regex("[\\p{Cntrl}]"), "").trim().take(40)

    private suspend fun handleIncoming(json: String, fromEndpoint: String) {
        val env = Envelope.parseAndVerify(json) ?: run { Log.d(TAG, "dropped invalid envelope"); return }
        if (env.senderKeyId == MeshIdentity.senderKeyId) return // our own message echoed back
        val payload = runCatching { JSONObject(String(env.payloadBytes(), Charsets.UTF_8)) }.getOrNull() ?: return
        val kind = payload.optString("kind")
        if (kind == HELLO) { onHello(env, payload, fromEndpoint); return }
        val known = kind == "chat" || kind in SOS_KINDS || kind == "mawkib" || kind in CARAVAN_KINDS || kind == REPORT_KIND || kind == MEDIA_CHUNK ||
            kind in DM_KINDS || kind == LOST_FOUND
        if (!known) return
        if (kind == MEDIA_CHUNK) { handleChunk(env, payload, json, fromEndpoint); return }
        val isPublic = Envelope.PUBLIC_CHANNEL in env.recipientKeyIds
        if ((kind == "chat" || kind in SOS_KINDS || kind == "mawkib" || kind == REPORT_KIND || kind == LOST_FOUND) && !isPublic) return
        val now = System.currentTimeMillis()
        val isDm = kind in DM_KINDS
        if (isDm && (env.recipientKeyIds.size != 1 || isPublic)) return
        val dmForMe = isDm && env.recipientKeyIds[0] == MeshIdentity.senderKeyId
        if (kind == LOST_FOUND && ir.ashganharam.app.core.lostfound.LostFound.parse(payload, env.senderKeyId, now) == null) return
        val refId = when {
            kind == "sos" -> env.messageId
            kind in SOS_KINDS -> payload.optString("sid").takeIf { it.length in 16..128 } ?: return
            kind == "mawkib" -> payload.optString("id").takeIf { it.length in 8..64 } ?: return
            kind == REPORT_KIND -> payload.optString("id").takeIf { ir.ashganharam.app.core.abuse.Abuse.valid(payload.optString("t"), it, env.createdAtMs, now) } ?: return
            kind in CARAVAN_KINDS -> payload.optString("gid").takeIf { it.length in 8..64 } ?: payload.optString("tag")
            kind == LOST_FOUND -> payload.optString("id")
            isDm -> if (dmForMe) env.senderKeyId else "relay"
            else -> null
        }
        val isCaravan = kind in CARAVAN_KINDS || isDm
        val lfTitle = if (kind == LOST_FOUND) payload.optString("ti").take(80) else null
        val chatMedia = if (kind == "chat") ir.ashganharam.app.core.media.MediaMeta.parse(payload.optJSONObject("m")) else null
        val entity = writeLock.withLock {
            if (dao.seenCount(env.messageId) > 0) return
            dao.markSeen(SeenIdEntity(env.messageId, now))
            val e = MeshMessageEntity(
                messageId = env.messageId, kind = kind, senderKeyId = env.senderKeyId,
                senderLabel = tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(env.senderKeyId).take(4),
                senderName = if (isCaravan) "" else cleanName(payload.optString("n")),
                senderAvatar = if (isCaravan) null else cleanAvatar(payload.optString("a")),
                body = if (isCaravan) "" else lfTitle ?: if (chatMedia != null) payload.optString("cap").take(500) else payload.optString("text").take(1000),
                lat = if (!isCaravan && payload.has("lat")) payload.optDouble("lat").takeIf { it in -90.0..90.0 } else null,
                lon = if (!isCaravan && payload.has("lon")) payload.optDouble("lon").takeIf { it in -180.0..180.0 } else null,
                landmark = payload.optString("landmark").takeIf { it.isNotBlank() && !isCaravan }?.take(200),
                refId = refId, extra = if (kind == LOST_FOUND) payload.toString() else chatMedia?.let { JSONObject().put("m", it.toJson()).toString() },
                createdAtMs = env.createdAtMs, expiresAtMs = env.expiresAtMs, maxHops = env.maxHops, hopCount = env.hopCount,
                envelopeJson = json, isMine = false, receivedAtMs = now, handedToPeers = 0,
            )
            if (dao.insert(e) == -1L) return
            val over = dao.foreignCount() - MAX_STORED_FOREIGN
            if (over > 0) dao.evictOldestForeign(over)
            e
        }
        if (chatMedia != null) runCatching { media?.expect(chatMedia, null, 0) }
        when {
            kind == "mawkib" -> applyMawkib(env.senderKeyId, payload, now)
            kind == REPORT_KIND -> dao.insertReport(ReportEntity(env.messageId, env.senderKeyId, payload.optString("t"), refId!!,
                ir.ashganharam.app.core.abuse.Abuse.Reason.of(payload.optString("r")).wire, env.createdAtMs))
            isDm -> if (dmForMe) runCatching { dmHandler?.invoke(entity, payload) }.onFailure { Log.w(TAG, "dm", it) }
            isCaravan -> runCatching { caravanHandler?.invoke(entity, payload) }.onFailure { Log.w(TAG, "caravan", it) }
            kind == LOST_FOUND -> runCatching { lostFoundHandler?.invoke(entity, payload) }.onFailure { Log.w(TAG, "lostfound", it) }
        }
        // A signed public post can carry the sender's X25519 key: remember it so a private message can be started.
        if (kind == "chat" || kind == LOST_FOUND) runCatching {
            keyLearned?.invoke(env.senderKeyId, payload.optString("x").takeIf { it.isNotEmpty() }, cleanName(payload.optString("n")), cleanAvatar(payload.optString("a")), env.createdAtMs)
        }
        var relay = !dmForMe   // a private message that reached its recipient travels no further
        if (kind in SOS_KINDS) {
            _events.tryEmit(MeshEvent.SosChanged(refId!!, kind, true))
            if (!SosRepo.isTerminal(kind) && refId in SosRepo.closedIds(dao.sosNow(), now)) relay = false  // stop relaying closed SOS
        }
        if (relay) transmit(entity, connected.keys.filter { it != fromEndpoint })
    }

    /**
     * A media chunk: saved for my own chats (public, or a caravan I belong to), and stored + relayed only within the
     * media limits (hop limits, non-members carry caravan media at most 2 hops, per-sender hourly quota, total cap).
     */
    private suspend fun handleChunk(env: Envelope, payload: JSONObject, json: String, fromEndpoint: String) {
        val now = System.currentTimeMillis()
        val gid = payload.optString("gid").takeIf { it.isNotEmpty() }
        val isPublic = Envelope.PUBLIC_CHANNEL in env.recipientKeyIds
        if (gid == null && !isPublic) return
        val dmChunk = gid != null && gid.startsWith("dm-")
        if (dmChunk) { if (env.recipientKeyIds.size != 1 || isPublic) return }
        else if (gid != null && env.recipientKeyIds != listOf(CaravanService.groupRecipient(gid))) return
        val mid = payload.optString("mid").takeIf { Regex("^[0-9a-f]{32}$").matches(it) } ?: return
        writeLock.withLock {
            if (dao.seenCount(env.messageId) > 0) return
            dao.markSeen(SeenIdEntity(env.messageId, now))
        }
        val mine = dmChunk && env.recipientKeyIds[0] == MeshIdentity.senderKeyId
        val member = gid != null && (if (dmChunk) mine else isCaravanMember(gid))
        if (gid == null || member) runCatching { media?.onChunk(payload) }.onFailure { Log.w(TAG, "chunk", it) }
        if (mine) return   // reached its recipient
        val relayOk = if (dmChunk) env.hopCount < env.maxHops else ir.ashganharam.app.core.media.MediaPolicy.shouldRelay(gid != null, member, env.hopCount, env.maxHops)
        if (!relayOk) return
        if (!mediaQuota.allow(env.senderKeyId, now)) return
        val e = MeshMessageEntity(env.messageId, MEDIA_CHUNK, env.senderKeyId, "", "", null, "", null, null, null, mid, null,
            env.createdAtMs, env.expiresAtMs, env.maxHops, env.hopCount, json, false, now, 0)
        writeLock.withLock {
            if (dao.insert(e) == -1L) return
            val over = dao.foreignCountOf(MEDIA_CHUNK) - ir.ashganharam.app.core.media.MediaPolicy.MAX_FOREIGN_CHUNKS
            if (over > 0) dao.evictOldestForeignOf(MEDIA_CHUNK, over)
        }
        transmit(e, connected.keys.filter { it != fromEndpoint })
    }

    /** Adds my name/photo to a public payload according to the privacy switches. */
    fun identityPayload(p: JSONObject): JSONObject = identity(p)

    private suspend fun applyMawkib(signer: String, p: JSONObject, now: Long) {
        val id = p.optString("id")
        val updated = p.optLong("u", 0)
        if (updated <= 0 || updated > now + 10 * 60_000) return
        val existing = dao.mawkib(id)
        when (MawkibMerge.decide(existing?.ownerKeyId, existing?.updatedAtMs, signer, updated)) {
            MawkibMerge.Decision.REJECT_NOT_OWNER -> return
            MawkibMerge.Decision.IGNORE_OLD -> { dao.touchMawkib(id, now); return }
            else -> {}
        }
        val deleted = p.optBoolean("del", false)
        val name = p.optString("name").trim().take(80)
        if (!deleted && !MawkibMerge.validName(name)) return
        val lat = p.optDouble("lat", Double.NaN); val lon = p.optDouble("lon", Double.NaN)
        if (!deleted && (lat !in 29.0..37.5 || lon !in 38.5..49.6)) return
        dao.upsertMawkib(MawkibEntity(
            id = id, ownerKeyId = signer, ownerName = cleanName(p.optString("n")), name = name,
            services = p.optString("svc").split(',').map { it.trim() }.filter { it.matches(Regex("^[a-z]{2,16}$")) }.take(16).joinToString(","),
            capacity = p.optInt("cap", -1).takeIf { it in 0..100000 }, hours = p.optString("hours").take(80),
            contact = p.optString("contact").take(200), photoB64 = cleanPhoto(p.optString("photo")),
            lat = if (lat.isNaN()) 0.0 else lat, lon = if (lon.isNaN()) 0.0 else lon,
            updatedAtMs = updated, deleted = deleted, isMine = false, lastSeenMs = now, lastAnnouncedMs = 0,
        ))
    }

    private fun cleanPhoto(s: String?) = s?.takeIf { it.length in 16..16000 && it.matches(Regex("^[A-Za-z0-9+/=]+$")) }

    /**
     * Creates, stores and broadcasts one signed envelope. The row goes into the durable queue first, so a
     * message that finds no neighbour now is sent automatically to every phone that connects later.
     * Returns the stored row and the number of neighbours it was handed to right now.
     */
    suspend fun publish(
        kind: String, payload: JSONObject, ttlMs: Long, maxHops: Int,
        recipients: List<String> = listOf(Envelope.PUBLIC_CHANNEL), refId: String? = null,
        body: String = "", lat: Double? = null, lon: Double? = null, landmark: String? = null,
        extra: String? = null, id: String = Envelope.newId(), localName: String? = null, localAvatar: String? = null,
    ): Pair<MeshMessageEntity, Int> {
        payload.put("v", 1).put("kind", kind)
        val env = Envelope.create(payload, ttlMs, maxHops, id, recipients)
        val e = MeshMessageEntity(
            env.messageId, kind, env.senderKeyId, tr("من", "أنا", "Me"), localName ?: profile.name, localAvatar ?: profile.thumbB64,
            body, lat, lon, landmark, refId ?: if (kind == "sos") env.messageId else null, extra,
            env.createdAtMs, env.expiresAtMs, env.maxHops, 0, env.toJson(), true, env.createdAtMs, 0,
        )
        writeLock.withLock {
            dao.markSeen(SeenIdEntity(env.messageId, env.createdAtMs))
            dao.insert(e)
        }
        val targets = connected.keys.toList()
        transmit(e, targets)
        return e to targets.size
    }

    /** Privacy switches from Settings: (send my name, send my photo). Set by the app; default both on. */
    var privacy: () -> Pair<Boolean, Boolean> = { true to true }

    private fun identity(p: JSONObject): JSONObject {
        val (name, photo) = privacy()
        if (name && profile.name.isNotBlank()) p.put("n", profile.name)
        if (photo) profile.thumbB64?.let { p.put("a", it) }
        myXPub()?.let { p.put("x", it) }
        return p
    }

    /** Public chat or SOS-family message. */
    suspend fun send(kind: String, text: String, lat: Double? = null, lon: Double? = null, landmark: String? = null, sosId: String? = null): Int {
        if (kind == "sos") {
            // Caravan first: the same sosId goes to my caravans (encrypted) before the public broadcast, so members who
            // also receive the public copy see ONE request.
            val id = Envelope.newId()
            sosWake()
            runCatching { caravanSos?.invoke(id, text, lat, lon) }.onFailure { Log.w(TAG, "caravan sos", it) }
            val n = sendSos(id, text, lat, lon, landmark)
            ensureReannounce()
            return n
        }
        val payload = identity(JSONObject().put("text", text.take(1000)))
        if (lat != null && lon != null) { payload.put("lat", lat); payload.put("lon", lon) }
        if (!landmark.isNullOrBlank()) payload.put("landmark", landmark.take(200))
        if (sosId != null) payload.put("sid", sosId)
        val isSos = kind in SOS_KINDS
        val (row, n) = publish(kind, payload, if (isSos) SOS_TTL_MS else CHAT_TTL_MS, if (isSos) SOS_MAX_HOPS else CHAT_MAX_HOPS,
            refId = sosId, body = text.take(1000), lat = lat, lon = lon, landmark = landmark)
        if (isSos) {
            // SOS follow-ups expire with the request itself.
            _events.tryEmit(MeshEvent.SosChanged(row.refId ?: row.messageId, kind, false))
        }
        return n
    }

    private suspend fun sendSos(id: String, text: String, lat: Double?, lon: Double?, landmark: String?): Int {
        val payload = identity(JSONObject().put("text", text.take(1000)))
        if (lat != null && lon != null) { payload.put("lat", lat); payload.put("lon", lon) }
        if (!landmark.isNullOrBlank()) payload.put("landmark", landmark.take(200))
        val (row, n) = publish("sos", payload, SOS_TTL_MS, SOS_MAX_HOPS, refId = id, body = text.take(1000), lat = lat, lon = lon, landmark = landmark, id = id)
        _events.tryEmit(MeshEvent.SosChanged(row.messageId, "sos", false))
        return n
    }

    /**
     * While one of MY requests is open, re-announce it every 3 minutes (SosPolicy) with the same sosId and the latest
     * position, as kind "sos-ping" (v1.1 phones ignore that kind, so they never show a duplicate). Runs as long as the
     * process lives (the foreground service keeps it alive with the app closed).
     */
    fun ensureReannounce() {
        if (reannounceJob?.isActive == true) return
        reannounceJob = scope.launch {
            while (isActive) {
                delay(20_000)
                val now = System.currentTimeMillis()
                val rows = dao.sosNow()
                val mine = SosRepo.cards(rows, now).filter { it.view.requesterKey == MeshIdentity.senderKeyId && !it.view.isClosed }
                if (mine.isEmpty()) {
                    // nothing open any more; stop when no request of mine is still alive
                    if (rows.none { it.isMine && SosRepo.isOpen(it.kind) && it.expiresAtMs > now }) break else continue
                }
                for (c in mine) {
                    val last = rows.filter { it.isMine && SosRepo.isOpen(it.kind) && (it.refId ?: it.messageId) == c.view.sosId }.maxOfOrNull { it.createdAtMs } ?: 0L
                    if (!ir.ashganharam.app.core.sos.SosPolicy.reannounceDue(c.view, last, now)) continue
                    val loc = runCatching { freshLocation?.invoke() }.getOrNull()
                    val lat = loc?.latitude ?: c.view.lat; val lon = loc?.longitude ?: c.view.lon
                    val p = identity(JSONObject().put("text", c.open.body.take(1000)).put("sid", c.view.sosId))
                    if (lat != null && lon != null) { p.put("lat", lat); p.put("lon", lon) }
                    c.open.landmark?.let { p.put("landmark", it.take(200)) }
                    publish(SosRepo.PING, p, ir.ashganharam.app.core.sos.SosPolicy.ANNOUNCE_TTL_MS, SOS_MAX_HOPS, refId = c.view.sosId,
                        body = c.open.body, lat = lat, lon = lon, landmark = c.open.landmark)
                }
            }
        }
    }

    /** A signed public report. One per (target, phone): a repeat by the same phone counts once everywhere. */
    suspend fun report(type: ir.ashganharam.app.core.abuse.Abuse.TargetType, targetId: String, reason: ir.ashganharam.app.core.abuse.Abuse.Reason) {
        val p = JSONObject().put("t", type.wire).put("id", targetId).put("r", reason.wire)
        val (row, _) = publish(REPORT_KIND, p, REPORT_TTL_MS, REPORT_MAX_HOPS, refId = targetId)
        dao.insertReport(ReportEntity(row.messageId, row.senderKeyId, type.wire, targetId, reason.wire, row.createdAtMs))
    }

    /** Inserts a local, non-relayed copy (maxHops 0) of an SOS that reached us inside a caravan. */
    suspend fun storeCaravanSos(src: MeshMessageEntity, sosId: String, text: String, name: String, lat: Double?, lon: Double?) {
        val e = src.copy(messageId = "cv-" + src.messageId, kind = SosRepo.PING, refId = sosId, body = text.take(1000), senderName = name.take(40),
            lat = lat, lon = lon, maxHops = 0, extra = null)
        writeLock.withLock { dao.insert(e) }
        _events.tryEmit(MeshEvent.SosChanged(sosId, SosRepo.PING, true))
    }

    // ------------------------------------------------------------------ hello (direct neighbours only)

    /** Tells a directly connected phone who I am (name/photo per the privacy switches, X25519 key). Not stored, not relayed. */
    private fun sendHello(endpointId: String) {
        val p = identity(JSONObject()).put("v", 1).put("kind", HELLO)
        val env = Envelope.create(p, 10 * 60_000L, 1, recipients = listOf(HELLO_RCPT))
        client.sendPayload(endpointId, Payload.fromBytes(env.toJson().toByteArray(Charsets.UTF_8)))
    }

    private fun onHello(env: Envelope, p: JSONObject, fromEndpoint: String) {
        if (env.recipientKeyIds != listOf(HELLO_RCPT) || env.hopCount > 0) return
        val name = cleanName(p.optString("n")); val avatar = cleanAvatar(p.optString("a"))
        helloInfo[fromEndpoint] = Triple(env.senderKeyId, name, avatar)
        publishPeers()
        runCatching { keyLearned?.invoke(env.senderKeyId, p.optString("x").takeIf { it.isNotEmpty() }, name, avatar, env.createdAtMs) }
    }

    // ------------------------------------------------------------------ low-power mode (see core/power/MeshPower)

    /** An SOS was just sent: leave low-power mode at once (the loop re-checks immediately). */
    fun sosWake() { powerKick.trySend(Unit) }
    /** Settings changed: re-evaluate now. */
    fun powerChanged() { powerKick.trySend(Unit); if (_state.value.working) ensurePowerLoop() }

    private suspend fun sosActiveNow(): Boolean = runCatching {
        val now = System.currentTimeMillis()
        SosRepo.cards(dao.sosNow(), now).any { !it.view.isClosed }
    }.getOrDefault(false)

    private fun ensurePowerLoop() {
        if (powerJob?.isActive == true) return
        powerJob = scope.launch {
            var wasBattery = false
            var phaseUntil = 0L
            while (isActive) {
                val st = _state.value
                if (st.phase == MeshPhase.OFF) { _power.value = ir.ashganharam.app.core.power.MeshPower.NORMAL; break }
                val b = ir.ashganharam.app.core.power.Battery.read(context); _battery.value = b
                val (manual, auto) = powerPrefs()
                val mode = ir.ashganharam.app.core.power.MeshPower.decide(manual, auto, b.pct, b.charging, sosActiveNow(), wasBattery)
                wasBattery = mode.reason == ir.ashganharam.app.core.power.MeshPower.Reason.BATTERY
                val prev = _power.value
                _power.value = mode
                if (st.working) {
                    if (prev.lowPower != mode.lowPower && st.phase == MeshPhase.ACTIVE) {
                        // Re-advertise in the new power mode (low power = BLE only). Connections stay up.
                        runCatching { client.stopAdvertising() }
                        client.startAdvertising(localName, SERVICE_ID, lifecycle,
                            AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).setLowPower(mode.lowPower).build()).awaitCode()
                    }
                    val now = System.currentTimeMillis()
                    if (!mode.dutyCycled) {
                        if (discoveryPaused) { startDiscoveryNow(); discoveryPaused = false }
                        phaseUntil = 0L
                    } else if (now >= phaseUntil) {
                        if (!discoveryPaused) { runCatching { client.stopDiscovery() }; discoveryPaused = true; phaseUntil = now + mode.discoveryOffMs }
                        else { startDiscoveryNow(); discoveryPaused = false; phaseUntil = now + mode.discoveryOnMs }
                    }
                }
                kotlinx.coroutines.withTimeoutOrNull(5_000) { powerKick.receive() }
            }
        }
    }

    private suspend fun startDiscoveryNow() {
        client.startDiscovery(SERVICE_ID, discovery, DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()).awaitCode()
    }

    // ------------------------------------------------------------------ mawkibs

    suspend fun saveMyMawkib(m: MawkibEntity) {
        dao.upsertMawkib(m)
        announceMawkib(m)
    }

    private suspend fun announceMawkib(m: MawkibEntity) {
        val p = JSONObject().put("id", m.id).put("u", m.updatedAtMs).put("del", m.deleted)
        if (!m.deleted) {
            p.put("name", m.name).put("svc", m.services).put("hours", m.hours).put("contact", m.contact)
                .put("lat", m.lat).put("lon", m.lon)
            m.capacity?.let { p.put("cap", it) }
            m.photoB64?.let { p.put("photo", it) }
        }
        if (profile.name.isNotBlank()) p.put("n", profile.name)
        publish("mawkib", p, MAWKIB_TTL_MS, MAWKIB_MAX_HOPS, refId = m.id, body = m.name)
        dao.upsertMawkib(m.copy(lastAnnouncedMs = System.currentTimeMillis()))
    }

    /** Owners re-sign their records twice a day so the record keeps travelling after the 24 h envelope limit. */
    private suspend fun reannounceMawkibs(force: Boolean) {
        val now = System.currentTimeMillis()
        dao.myMawkibs().forEach { m ->
            if (force || now - m.lastAnnouncedMs > 12L * 60 * 60 * 1000) announceMawkib(m)
        }
    }
}
