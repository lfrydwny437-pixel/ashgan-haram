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
import ir.ashganharam.app.core.mesh2.BatteryTier
import ir.ashganharam.app.core.mesh2.BeaconCodec
import ir.ashganharam.app.core.mesh2.BloomFilter
import ir.ashganharam.app.core.mesh2.Backoff
import ir.ashganharam.app.core.mesh2.ConnectPolicy
import ir.ashganharam.app.core.mesh2.DutyCycle
import ir.ashganharam.app.core.mesh2.EndpointHeader
import ir.ashganharam.app.core.mesh2.EvictionPolicy
import ir.ashganharam.app.core.mesh2.Frame
import ir.ashganharam.app.core.mesh2.Gossip
import ir.ashganharam.app.core.mesh2.InventoryDigest
import ir.ashganharam.app.core.mesh2.MeshMetrics
import ir.ashganharam.app.core.mesh2.Prio
import ir.ashganharam.app.core.mesh2.ServantCounts
import ir.ashganharam.app.core.mesh2.WfqScheduler
import ir.ashganharam.app.core.mesh2.WireEnvelope
import ir.ashganharam.app.core.mesh2.LinkTracker
import ir.ashganharam.app.core.mesh2.LinkWatchdog
import ir.ashganharam.app.core.mesh2.MeshPermissions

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
    /** Battery tier D: Nearby is off; only the BLE beacon and low-power scanning run (roadmap §3.12). */
    val survival: Boolean = false,
) {
    val connectedCount get() = peers.count { it.connected }
    /** The user wants the network on (the switch). */
    val running get() = phase != MeshPhase.OFF
    val working get() = phase == MeshPhase.ACTIVE || phase == MeshPhase.PARTIAL
}

sealed interface MeshEvent {
    data class SosChanged(val sosId: String, val kind: String, val fromOther: Boolean) : MeshEvent
}

/** One message waiting on one link (roadmap §3.5): its class, its JSON (v1 phones) and binary form (v2 phones). */
private class OutItem(val messageId: String, val prio: Prio, val json: String, val wire: WireEnvelope?, val size: Int, val foreign: Boolean, val sos: Boolean)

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
        /** Anti-message (roadmap §3.3): a signed list of private-message ids that reached their recipient; relays drop their copies. */
        const val ANTI = "anti"
        /** Public boards of v1.11 (roadmap §2): hazards and votes, anonymous crowd cells, lost-child alerts. */
        const val HAZARD = "hazard"; const val HAZARD_VOTE = "hazard-vote"; const val CROWD = "crowd"
        const val LOST_CHILD = "lost-child"; const val LOST_CHILD_CANCEL = "lost-child-cancel"
        /** Pilgrim problems N5 (border queue report) and N6 («return companion» ride offer). */
        const val BORDER_Q = "border-q"; const val RIDE = "ride"
        const val ACCESS = "access"; const val ASSIST = "assist"; const val ASSIST_ACT = "assist-act"
        /** v1.17 service boards (roadmap §2.25–2.31): mawkib status, ratings, host homes, spots, «still here?» votes, queues, volunteer needs. */
        const val MK_STATUS = "mk-status"; const val MK_RATE = "mk-rate"; const val HOUSING = "housing"; const val SPOT = "spot"; const val CONFIRM = "confirm"
        const val MK_QUEUE = "mk-queue"; const val MK_TICKET = "mk-ticket"; const val VOLUNTEER = "volunteer"
        val SERVICE_KINDS = setOf(MK_STATUS, MK_RATE, HOUSING, SPOT, CONFIRM, MK_QUEUE, MK_TICKET, VOLUNTEER)
        val BOARD_KINDS = setOf(HAZARD, HAZARD_VOTE, CROWD, LOST_CHILD, LOST_CHILD_CANCEL, BORDER_Q, RIDE, ACCESS, ASSIST, ASSIST_ACT) + SERVICE_KINDS
        const val ANTI_TTL_MS = 6L * 60 * 60 * 1000
        const val ANTI_MAX_HOPS = 8
        /** Payloads in flight per link: small, so a new SOS never waits behind a long backlog inside Nearby. */
        private const val MAX_INFLIGHT = 3
        const val MAX_STORED_FOREIGN_RELAY = 3000

        /** v1.19: what to ask for, per Android version (see core/mesh2/MeshPermissions). */
        fun requiredPermissions(): Array<String> = MeshPermissions.request(Build.VERSION.SDK_INT).toTypedArray()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val dao = db.dao()
    private val writeLock = Mutex()
    private val _state = MutableStateFlow(MeshState())
    val state: StateFlow<MeshState> = _state
    private val _events = MutableSharedFlow<MeshEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<MeshEvent> = _events

    private val client: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }
    /** Endpoint name: "AH2-<fingerprint>-<header>" (version, battery tier, role, inventory digest, SOS flag). */
    @Volatile private var currentName: String = "AH2-" + MeshIdentity.fingerprint
    private val localName: String get() = currentName
    @Volatile private var advertisedName: String = ""

    // ---- v1.6 mesh engine (roadmap §3): metrics, links, policies
    val metrics = MeshMetrics()
    val ble by lazy { BleSos(context) }
    private val motion by lazy { MotionProbe(context) }
    private val peerName = ConcurrentHashMap<String, String>()            // endpointId -> endpoint name (latest)
    private val backoff = Backoff()
    private val lastSync = ConcurrentHashMap<String, Long>()              // identity -> last sync
    private val lastActivity = ConcurrentHashMap<String, Long>()          // endpointId -> last payload in/out
    private val connectStart = ConcurrentHashMap<String, Long>()
    private val newPeerTimes = java.util.Collections.synchronizedList(ArrayList<Long>())
    private val heard = object : LinkedHashMap<String, Int>(256, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Int>?) = size > 4000 }
    private val sprayCopies = ConcurrentHashMap<String, Int>()
    private val links = ConcurrentHashMap<String, Link>()
    private val bloomWait = ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<BloomFilter?>>()
    private val servantCounted = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Boolean>?) = size > 4000 }
    private val antiPending = java.util.Collections.synchronizedSet(LinkedHashSet<String>())
    private var antiJob: Job? = null
    @Volatile private var myDigest = ByteArray(8)
    @Volatile private var mySosOpen = false
    @Volatile private var lastEventMs = System.currentTimeMillis()
    @Volatile private var lastRestartMs = 0L
    @Volatile private var clockOffsetMs = 0L
    @Volatile private var lastClockCheck = 0L
    private val _tier = MutableStateFlow(BatteryTier.B)
    /** Current battery tier A–D (Settings and the mesh-health screen show it). */
    val tier: StateFlow<BatteryTier> = _tier
    /** Relay-station mode (Settings): tier A permanently, more storage, preferred in connections. Set by the app. */
    var relayStation: () -> Boolean = { false }
    private val servantPrefs by lazy { context.getSharedPreferences("mesh_servant", Context.MODE_PRIVATE) }
    private val _servant = MutableStateFlow(ServantCounts("", 0, 0, 0, 0))
    /** "خادم شبکه": what this phone carried for others today (and in total). Local only. */
    val servant: StateFlow<ServantCounts> by lazy { _servant.value = loadServant(); _servant }
    private val found = ConcurrentHashMap<String, String>()      // endpointId -> name
    private val connected = ConcurrentHashMap<String, String>()  // endpointId -> name
    private val pending = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())  // newKeySet() needs API 24
    private val outgoing = ConcurrentHashMap<Long, List<Triple<String, Boolean, Boolean>>>()  // payloadId -> (messageId, foreign, sos)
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

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    fun hasPermissions(): Boolean = MeshPermissions.missing(Build.VERSION.SDK_INT, ::granted).isEmpty()
    fun missingPermissions(): List<String> = MeshPermissions.missing(Build.VERSION.SDK_INT, ::granted)
    /** The one permission problem to explain first (Android 12 «approximate location only» has its own text). */
    fun permissionProblem(): MeshPermissions.Problem = MeshPermissions.problem(Build.VERSION.SDK_INT, ::granted)

    // ---- v1.19 connection state machine (core/mesh2/LinkTracker)
    private val tracker = LinkTracker()
    /** Endpoints we close on purpose (rotation, duplicate, stop): their disconnect is not "unexpected". */
    private val closingOnPurpose = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val _connecting = MutableStateFlow(0)
    /** Phones being connected right now (the animated status chip shows «در حال اتصال»). */
    val connecting: StateFlow<Int> = _connecting
    private fun publishConnecting() { _connecting.value = tracker.entries().count { it.state == LinkTracker.State.REQUESTING || it.state == LinkTracker.State.ACCEPTING } }
    /** Keep a link to this phone (by its signing key) while the user chats or calls with it; never rotate it away. */
    fun setSticky(senderKeyId: String, on: Boolean) {
        tracker.setSticky(MeshIdentity.fingerprintOf(senderKeyId), on)
        if (on) found.keys.filter { identityOf(it) == MeshIdentity.fingerprintOf(senderKeyId) }.forEach { maybeConnect(it) }
    }
    /** v1.20: receives every call frame (CallManager routes, decrypts and plays it). */
    var callFrames: ((ByteArray, String) -> Unit)? = null
    /** Sends one call frame now on one link (no queue: late audio is useless). */
    fun sendCallFrame(endpointId: String, bytes: ByteArray) {
        if (!connected.containsKey(endpointId)) return
        metrics.out(endpointId, bytes.size, true)
        runCatching { client.sendPayload(endpointId, Payload.fromBytes(bytes)) }
    }
    /** Live links that can carry calls (v2 phones): endpoint → 4-byte phone fingerprint. */
    fun callLinks(): Map<String, Int> = connected.keys.filter { protoOf(it) >= 2 }.associateWith { ir.ashganharam.app.core.call.CallFrame.fp(identityOf(it)) }
    /** v1.20 honest reach: the most relays a message to me crossed in the last 30 minutes. */
    @Volatile private var maxHopsSeen = 0
    @Volatile private var maxHopsAt = 0L
    fun recentMaxHops(now: Long = System.currentTimeMillis()): Int = if (now - maxHopsAt < 30 * 60_000) maxHopsSeen else 0
    internal fun noteHops(h: Int) { val now = System.currentTimeMillis(); if (h >= maxHopsSeen || now - maxHopsAt > 30 * 60_000) { maxHopsSeen = h; maxHopsAt = now } }

    /** True when the phone with this signing key is directly linked right now. */
    fun isDirect(senderKeyId: String): Boolean = connected.keys.any { helloInfo[it]?.first == senderKeyId }
    /** Endpoint id of a direct link to this key (calls use it), or null. */
    fun endpointOf(senderKeyId: String): String? = connected.keys.firstOrNull { helloInfo[it]?.first == senderKeyId }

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
        val connectedIds = connected.keys.map { identityOf(it) }.toSet()
        val list = (found.keys.filter { connected.containsKey(it) || identityOf(it) !in connectedIds } + connected.keys).toSet().map { id ->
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
        runCatching { ble.stopAll() }
        links.values.forEach { it.close() }; links.clear(); outgoing.clear()
        found.clear(); connected.clear(); pending.clear(); tracker.clear(); publishConnecting()
        _state.update { MeshState(phase = MeshPhase.OFF, playServicesOk = it.playServicesOk, radio = it.radio) }
    }

    private fun stopRadios() {
        links.values.forEach { it.close() }; links.clear(); outgoing.clear()
        closingOnPurpose.clear(); tracker.clear(); pending.clear(); publishConnecting()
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
            advertisedName = localName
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
        runCatching { ContextCompat.registerReceiver(context.applicationContext, radioReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED); receiverRegistered = true }
    }

    // ------------------------------------------------------------------ connections

    private val discovery = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (info.serviceId != SERVICE_ID) return
            found[endpointId] = info.endpointName
            peerName[endpointId] = info.endpointName
            val now = System.currentTimeMillis()
            tracker.onFound(endpointId, EndpointHeader.identity(info.endpointName), now)
            lastEventMs = now; metrics.discovered()
            synchronized(newPeerTimes) { newPeerTimes.add(now); newPeerTimes.removeAll { now - it > 5 * 60_000 } }
            publishPeers()
            maybeConnect(endpointId)
        }

        override fun onEndpointLost(endpointId: String) {
            found.remove(endpointId); tracker.onLost(endpointId); publishPeers()
        }
    }

    private fun identityOf(endpointId: String) = EndpointHeader.identity(peerName[endpointId] ?: found[endpointId] ?: endpointId)
    private fun headerOf(endpointId: String) = (peerName[endpointId] ?: found[endpointId])?.let { EndpointHeader.parse(it) }
    private fun protoOf(endpointId: String) = EndpointHeader.protocolOf(peerName[endpointId] ?: found[endpointId] ?: "")
    private fun maxLinks() = ConnectPolicy.maxLinks(_tier.value, relayStation())

    /**
     * Selective connect (roadmap §3.2): a phone with the same queue digest is skipped (unless not synced for 10 min),
     * an SOS phone always gets a link, the link budget follows the battery tier, and failing endpoints back off.
     */
    private fun maybeConnect(endpointId: String) {
        if (connected.containsKey(endpointId) || pending.contains(endpointId)) return
        val name = found[endpointId] ?: return
        val id = EndpointHeader.identity(name)
        if (connected.keys.any { identityOf(it) == id } || pending.any { identityOf(it) == id }) return   // same phone, new advertisement
        if (tracker.state(endpointId) == null) tracker.onFound(endpointId, id, System.currentTimeMillis())
        if (!tracker.canRequest(endpointId)) return
        val now = System.currentTimeMillis()
        if (!backoff.allowed(id, now)) return
        // v1.19: a phone that dropped unexpectedly, or that the user is chatting/calling with, is reconnected even if
        // our queues look the same (before, nothing reconnected for up to 10 minutes).
        val again = tracker.wantsReconnect(id, now)
        if (!ConnectPolicy.shouldConnect(EndpointHeader.parse(name), myDigest, mySosOpen || again, if (again) null else lastSync[id], now, connected.size + pending.size, maxLinks())) return
        // Tie-break so that only one side initiates; the other side retries later if needed.
        if (EndpointHeader.iInitiate(localName, name) || _state.value.phase == MeshPhase.PARTIAL) requestConnection(endpointId)
        else scope.launch {
            delay(8000)
            if (found.containsKey(endpointId) && !connected.containsKey(endpointId) && !pending.contains(endpointId)) requestConnection(endpointId)
        }
    }

    private fun requestConnection(endpointId: String, tries: Int = 0) {
        if (connected.containsKey(endpointId)) return
        if (tracker.state(endpointId) == null) found[endpointId]?.let { tracker.onFound(endpointId, EndpointHeader.identity(it), System.currentTimeMillis()) }
        if (!tracker.onRequest(endpointId, System.currentTimeMillis())) return
        if (!pending.add(endpointId)) { tracker.onRequestFailed(endpointId); return }
        publishConnecting()
        metrics.attempt(); connectStart[endpointId] = System.currentTimeMillis()
        client.requestConnection(localName, endpointId, lifecycle)
            .addOnFailureListener { e ->
                pending.remove(endpointId); tracker.onRequestFailed(endpointId); publishConnecting()
                val code = (e as? ApiException)?.statusCode
                Log.d(TAG, "requestConnection failed $endpointId: $code")
                if (code != ConnectionsStatusCodes.STATUS_ALREADY_CONNECTED_TO_ENDPOINT) {
                    metrics.failed()
                    val wait = backoff.onFailure(identityOf(endpointId), System.currentTimeMillis())
                    if (tries < 3) scope.launch {
                        delay(wait + (0..1500).random())
                        if (found.containsKey(endpointId)) requestConnection(endpointId, tries + 1)
                    }
                }
            }
    }

    private val lifecycle = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // No Bluetooth pairing dialog: both sides accept automatically (within the link budget; SOS always).
            found[endpointId] = info.endpointName
            peerName[endpointId] = info.endpointName
            connectStart.putIfAbsent(endpointId, System.currentTimeMillis())
            tracker.onInitiated(endpointId, EndpointHeader.identity(info.endpointName), System.currentTimeMillis()); publishConnecting()
            val urgent = mySosOpen || EndpointHeader.parse(info.endpointName)?.sosOpen == true
            val sticky = tracker.isSticky(EndpointHeader.identity(info.endpointName))
            if (!urgent && !sticky && connected.size >= maxLinks() + 1) { runCatching { client.rejectConnection(endpointId) }; return }
            client.acceptConnection(endpointId, payloads)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            pending.remove(endpointId)
            val ident = identityOf(endpointId)
            val ok = result.status.statusCode == ConnectionsStatusCodes.STATUS_OK
            val res = tracker.onResult(endpointId, ok, ident, System.currentTimeMillis()); publishConnecting()
            if (res is LinkTracker.Result.Duplicate) {
                // Same phone under a second endpoint id: keep the older link, close this one quietly.
                Log.d(TAG, "duplicate link to $ident, keeping ${res.keep}")
                connectStart.remove(endpointId)
                runCatching { client.disconnectFromEndpoint(endpointId) }
                return
            }
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    connected[endpointId] = found[endpointId] ?: endpointId
                    val now = System.currentTimeMillis()
                    lastEventMs = now; lastActivity[endpointId] = now
                    backoff.onSuccess(identityOf(endpointId))
                    metrics.connected(endpointId, now - (connectStart.remove(endpointId) ?: now), connected.size, now)
                    links.getOrPut(endpointId) { Link(endpointId) }
                    publishPeers()
                    scope.launch {
                        runCatching { sendHello(endpointId) }
                        if (protoOf(endpointId) >= 2) runCatching { sendBloom(endpointId) }
                        syncTo(endpointId)
                    }
                }
                else -> {
                    connectStart.remove(endpointId)
                    if (result.status.statusCode != ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED) backoff.onFailure(identityOf(endpointId), System.currentTimeMillis())
                    publishPeers()
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            val ident = identityOf(endpointId)
            val reconnect = tracker.onDisconnected(endpointId, System.currentTimeMillis(), expected = closingOnPurpose.remove(endpointId))
            pending.remove(endpointId); publishConnecting()
            if (reconnect && _state.value.working) scope.launch {
                // Unexpected drop (background, walked out of range for a moment): try again while the phone is still seen.
                delay(1_500L + (0..1_500).random())
                found.keys.filter { identityOf(it) == ident }.forEach { maybeConnect(it) }
            }
            connected.remove(endpointId); helloInfo.remove(endpointId); lastActivity.remove(endpointId)
            links.remove(endpointId)?.close(); bloomWait.remove(endpointId)?.complete(null); metrics.disconnected(endpointId)
            publishPeers()
        }
    }

    private val payloads = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val now = System.currentTimeMillis()
            lastEventMs = now; lastActivity[endpointId] = now; tracker.onAlive(endpointId, now)
            metrics.inbound(endpointId, bytes.size)
            // v1.20 call frames (voice/video): handled at once, never stored or queued.
            if (ir.ashganharam.app.core.call.CallFrame.isCallFrame(bytes)) { runCatching { callFrames?.invoke(bytes, endpointId) }; return }
            scope.launch { runCatching { onBytes(bytes, endpointId) }.onFailure { Log.w(TAG, "incoming", it) } }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.IN_PROGRESS) return
            val sent = outgoing.remove(update.payloadId) ?: return
            links[endpointId]?.done()
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                lastActivity[endpointId] = System.currentTimeMillis()
                scope.launch { sent.forEach { (id, foreign, sos) -> dao.incHanded(id); if (foreign) countServant(id, sos) } }
            }
        }
    }

    // ------------------------------------------------------------------ store and forward

    /** Store-and-forward: a new neighbour receives everything still alive in our queue (minus closed SOS traffic). */
    private suspend fun syncTo(endpointId: String) {
        housekeeping()
        reannounceMawkibs(force = false)
        // v2 neighbour: wait (≤ 5 s) for its Bloom filter and send only what it lacks (roadmap §3.3). v1: everything.
        val peerFilter = if (protoOf(endpointId) >= 2) {
            val d = bloomWait.getOrPut(endpointId) { kotlinx.coroutines.CompletableDeferred() }
            kotlinx.coroutines.withTimeoutOrNull(5_000) { d.await() }.also { bloomWait.remove(endpointId) }
        } else null
        val now = System.currentTimeMillis()
        val closed = SosRepo.closedIds(dao.sosNow(), now)
        var skipped = 0
        dao.forwardable(now).forEach { m ->
            if (m.kind in SOS_KINDS && !SosRepo.isTerminal(m.kind)) {
                val sid = m.refId ?: m.messageId
                if (sid in closed) return@forEach
            }
            if (peerFilter != null && peerFilter.mightContain(m.messageId)) { skipped++; return@forEach }
            transmit(m, listOf(endpointId), sync = true)
        }
        metrics.bloomSkip(skipped)
        lastSync[identityOf(endpointId)] = now
        runCatching { extraSync?.invoke() }
    }

    /** Sends my Bloom filter (fresh random salt per session) of every message id I hold or have seen recently. */
    private suspend fun sendBloom(endpointId: String) {
        val ids = dao.recentSeen(System.currentTimeMillis() - 24L * 60 * 60 * 1000, 3000)
        val f = BloomFilter.of(ids, 0.01, java.security.SecureRandom().nextLong())
        sendRaw(endpointId, Frame.bloom(f, ids.size), emptyList(), binary = true)
    }

    private fun prioOf(m: MeshMessageEntity) = Prio.of(m.kind, m.kind == "caravan-msg" && m.extra?.contains("\"lat\"") == true)

    /**
     * Queues a message for neighbours (roadmap §3.4/§3.5): battery tier filter ("essential only" in tier C),
     * density-aware hop cap for relayed traffic, Spray-and-Wait for private messages, then the link's WFQ queue.
     */
    private fun transmit(m: MeshMessageEntity, targets: List<String>, sync: Boolean = false) {
        if (targets.isEmpty()) return
        val hop = if (m.isMine) m.hopCount else m.hopCount + 1
        if (hop > m.maxHops) return
        val prio = prioOf(m)
        val tier = _tier.value
        val ownCaravan = m.kind == MEDIA_CHUNK && m.isMine
        if (!m.isMine && !tier.allows(prio, ownCaravan) && prio != Prio.P0) return
        if (!m.isMine && hop > Gossip.hopCap(prio, connected.size, m.maxHops)) return
        val isDm = m.kind == DM_MSG
        val recipient = if (m.kind == DM_MSG) runCatching { JSONObject(m.envelopeJson).getJSONArray("recipientKeyIds").getString(0) }.getOrNull() else null
        val json by lazy { JSONObject(m.envelopeJson).put("hopCount", hop).toString() }
        targets.forEach { ep ->
            var give = 0
            if (isDm) {
                val have = sprayCopies[m.messageId] ?: if (m.isMine) Gossip.SPRAY_COPIES else Gossip.defaultCopies(m.hopCount)
                val toRecipient = recipient != null && helloInfo[ep]?.first == recipient
                val (g, keep) = Gossip.spray(have, toRecipient)
                if (g == 0) return@forEach            // wait phase: only direct delivery from now on
                give = if (toRecipient) 1 else g
                if (!toRecipient) sprayCopies[m.messageId] = keep
            }
            val link = links.getOrPut(ep) { Link(ep) }
            val v2 = protoOf(ep) >= 2
            val wire = if (v2) WireEnvelope.fromJson(m.envelopeJson, hop, give) else null
            val size = wire?.payload?.size?.plus(200) ?: json.length
            link.add(OutItem(m.messageId, prio, if (v2) "" else json, wire, size, !m.isMine, prio == Prio.P0))
        }
    }

    /** Sends raw bytes now (frames that are not queued messages: Bloom, ping). */
    private fun sendRaw(endpointId: String, bytes: ByteArray, ids: List<Triple<String, Boolean, Boolean>>, binary: Boolean) {
        val p = Payload.fromBytes(bytes)
        if (ids.isNotEmpty()) outgoing[p.id] = ids
        metrics.out(endpointId, bytes.size, binary)
        client.sendPayload(endpointId, p).addOnFailureListener { if (outgoing.remove(p.id) != null) links[endpointId]?.done() }
    }

    /**
     * One link's outbound queue: weighted fair queuing over P0–P4 with a few payloads in flight, so an SOS queued now
     * goes out before a backlog of photos. v2 neighbours get compact binary batches (Deflate + preset dictionary,
     * under Nearby's 32 KiB payload limit); v1.4/1.5 neighbours get the JSON envelope they understand.
     */
    private inner class Link(val ep: String) {
        private val q = WfqScheduler<OutItem> { it.size }.also { it.quantum = 256 }
        private val queued = HashSet<String>()
        private val inflight = java.util.concurrent.atomic.AtomicInteger(0)
        private val kick = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
        private val job = scope.launch { loop() }

        fun add(item: OutItem) {
            synchronized(q) { if (!queued.add(item.messageId)) return; q.add(item.prio, item) }
            kick.trySend(Unit)
        }
        fun remove(ids: Set<String>) = synchronized(q) { q.removeIf { it.messageId in ids }; queued.removeAll(ids) }
        fun done() { inflight.updateAndGetCompat(); kick.trySend(Unit) }
        fun close() { job.cancel() }
        fun pending(): Map<Prio, Int> = synchronized(q) { Prio.entries.associateWith { q.sizeOf(it) } }

        private fun java.util.concurrent.atomic.AtomicInteger.updateAndGetCompat() { while (true) { val c = get(); if (c <= 0 || compareAndSet(c, c - 1)) return } }

        private suspend fun loop() {
            while (scope.isActive) {
                kotlinx.coroutines.withTimeoutOrNull(10_000) { kick.receive() }
                while (inflight.get() < MAX_INFLIGHT) {
                    val batch = ArrayList<OutItem>()
                    var bytes = 0
                    synchronized(q) {
                        while (true) {
                            val (_, it) = q.poll() ?: break
                            queued.remove(it.messageId)
                            batch += it; bytes += it.size
                            if (it.wire == null || bytes >= Frame.MAX_FRAME - 4_000) break   // JSON: one per payload
                        }
                    }
                    if (batch.isEmpty()) break
                    if (batch.first().wire != null) {
                        val byId = batch.associateBy { it.messageId }
                        Frame.groups(batch.mapNotNull { it.wire }).forEach { g ->
                            inflight.incrementAndGet()
                            sendRaw(ep, Frame.batch(g), g.mapNotNull { w -> byId[w.messageId]?.let { Triple(it.messageId, it.foreign, it.sos) } }, binary = true)
                        }
                    } else batch.forEach {
                        inflight.incrementAndGet()
                        sendRaw(ep, it.json.toByteArray(Charsets.UTF_8), listOf(Triple(it.messageId, it.foreign, it.sos)), binary = false)
                    }
                }
            }
        }
    }

    /** Bytes from a neighbour: a v2 binary frame, or a v1 JSON envelope. */
    private suspend fun onBytes(bytes: ByteArray, fromEndpoint: String) {
        if (!Frame.isFrame(bytes)) { handleIncoming(String(bytes, Charsets.UTF_8), fromEndpoint); return }
        when (val f = Frame.decode(bytes) ?: return) {
            is Frame.Decoded.Batch -> f.items.forEach { w -> runCatching { handleIncoming(w.toJson(), fromEndpoint, w.copies) }.onFailure { Log.w(TAG, "frame item", it) } }
            is Frame.Decoded.Bloom -> bloomWait.getOrPut(fromEndpoint) { kotlinx.coroutines.CompletableDeferred() }.complete(f.filter)
            is Frame.Decoded.Ping -> if (f.pong) metrics.rtt(System.currentTimeMillis() - f.t) else sendRaw(fromEndpoint, Frame.ping(f.t, pong = true), emptyList(), true)
        }
    }

    /** Measures round-trip time to every v2 neighbour (mesh-health screen). */
    fun pingAll() { val t = System.currentTimeMillis(); connected.keys.filter { protoOf(it) >= 2 }.forEach { sendRaw(it, Frame.ping(t), emptyList(), true) } }

    /** Relay right after receipt: probabilistic, density-aware, suppressed when already heard from 3 neighbours. */
    private fun relayPush(entity: MeshMessageEntity, fromEndpoint: String) {
        val targets = connected.keys.filter { it != fromEndpoint }
        if (targets.isEmpty()) return
        val prio = prioOf(entity)
        val heardN = synchronized(heard) { heard[entity.messageId] ?: 1 }
        if (entity.kind != DM_MSG && !Gossip.shouldPush(prio, connected.size, heardN, kotlin.random.Random.nextDouble())) { metrics.gossipSkip(); return }
        transmit(entity, targets)
    }

    private fun noteHeard(id: String) = synchronized(heard) { heard[id] = (heard[id] ?: 1) + 1 }

    // ---- storage pressure by priority (roadmap §3.5/§3.7)
    private suspend fun evictByPriority() {
        val counts = HashMap<Prio, Int>()
        dao.foreignCountsByKind().forEach { kc -> if (kc.kind != MEDIA_CHUNK) { val p = Prio.of(kc.kind); counts[p] = (counts[p] ?: 0) + kc.n } }
        val relay = relayStation()
        val plan = EvictionPolicy.plan(counts, if (relay) MAX_STORED_FOREIGN_RELAY else MAX_STORED_FOREIGN, relay)
        plan.forEach { (p, n) -> if (n > 0 && p != Prio.P0) dao.evictOldestForeignIn(kindsOf(p), n) }
    }

    private fun kindsOf(p: Prio): List<String> = when (p) {
        Prio.P1 -> listOf("caravan-join", "caravan-key", "caravan-remove", ANTI, DM_KEY, HAZARD, HAZARD_VOTE)
        Prio.P2 -> listOf("caravan-msg", DM_MSG, ASSIST, ASSIST_ACT)
        Prio.P3 -> listOf("chat", "mawkib", REPORT_KIND, LOST_FOUND, CROWD, BORDER_Q, RIDE, ACCESS) + SERVICE_KINDS
        Prio.P4 -> listOf(MEDIA_CHUNK)
        Prio.P0 -> emptyList()
    }

    // ---- anti-messages (roadmap §3.3)
    private fun queueAnti(id: String) {
        antiPending.add(id)
        if (antiJob?.isActive == true) return
        antiJob = scope.launch {
            delay(4_000)
            val ids = synchronized(antiPending) { antiPending.take(64).also { antiPending.removeAll(it.toSet()) } }
            if (ids.isNotEmpty()) runCatching {
                publish(ANTI, JSONObject().put("ids", org.json.JSONArray(ids)), ANTI_TTL_MS, ANTI_MAX_HOPS)
            }
            if (antiPending.isNotEmpty()) { antiJob = null; queueAnti(antiPending.first()) }
        }
    }

    /** A recipient's signed receipt: drop my relay copies of those private messages and never take them again. */
    private suspend fun applyAnti(signer: String, payload: JSONObject) {
        val arr = payload.optJSONArray("ids") ?: return
        val ids = (0 until minOf(arr.length(), 64)).map { arr.optString(it) }.filter { it.length in 16..128 }
        val now = System.currentTimeMillis()
        val dropped = HashSet<String>()
        for (id in ids) {
            val row = dao.byId(id)
            if (row != null && (row.kind == DM_MSG || row.kind == MEDIA_CHUNK)) {
                val rcpt = runCatching { JSONObject(row.envelopeJson).getJSONArray("recipientKeyIds").getString(0) }.getOrNull()
                if (rcpt != signer) continue
                if (row.isMine) { if (row.kind == DM_MSG) metrics.dmAck(now - row.createdAtMs); continue }
                dao.deleteById(id); dropped += id
            }
            dao.markSeen(SeenIdEntity(id, now))
        }
        if (dropped.isNotEmpty()) { links.values.forEach { it.remove(dropped) }; dropped.forEach { sprayCopies.remove(it) }; metrics.antiDelete(dropped.size) }
    }

    // ---- "خادم شبکه" counter (roadmap §3.13)
    private fun today() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
    private fun loadServant(): ServantCounts = ServantCounts(servantPrefs.getString("day", "") ?: "", servantPrefs.getInt("relayed", 0),
        servantPrefs.getInt("sos", 0), servantPrefs.getInt("total", 0), servantPrefs.getInt("sosTotal", 0)).today(today())
    private fun countServant(id: String, sos: Boolean) {
        synchronized(servantCounted) { if (servantCounted.put(id, true) != null) return }
        servant  // ensure loaded
        val c = _servant.value.add(sos, today())
        _servant.value = c
        servantPrefs.edit().putString("day", c.day).putInt("relayed", c.relayed).putInt("sos", c.sosRelayed).putInt("total", c.total).putInt("sosTotal", c.sosTotal).apply()
    }

    /** Messages waiting per class over all links (mesh-health screen). */
    fun queueByClass(): Map<Prio, Int> { val m = HashMap<Prio, Int>(); links.values.forEach { l -> l.pending().forEach { (p, n) -> m[p] = (m[p] ?: 0) + n } }; return m }
    fun linkCount() = connected.size
    fun clockOffset() = clockOffsetMs
    fun peerProtocols(): Map<String, Int> = connected.keys.associate { (helloInfo[it]?.second?.takeIf { n -> n.isNotBlank() } ?: identityOf(it)) to protoOf(it) }

    private fun cleanAvatar(s: String?) = s?.takeIf { it.length in 16..4000 && it.matches(Regex("^[A-Za-z0-9+/=]+$")) }
    private fun cleanName(s: String?) = s.orEmpty().replace(Regex("[\\p{Cntrl}]"), "").trim().take(40)

    private suspend fun handleIncoming(json: String, fromEndpoint: String, copiesIn: Int = 0) {
        val env = Envelope.parseAndVerify(json) ?: run { Log.d(TAG, "dropped invalid envelope"); return }
        if (env.senderKeyId == MeshIdentity.senderKeyId) return // our own message echoed back
        val payload = runCatching { JSONObject(String(env.payloadBytes(), Charsets.UTF_8)) }.getOrNull() ?: return
        val kind = payload.optString("kind")
        if (kind == HELLO) { onHello(env, payload, fromEndpoint); return }
        runCatching { noteHops(env.hopCount + 1) }
        val known = kind == "chat" || kind in SOS_KINDS || kind == "mawkib" || kind in CARAVAN_KINDS || kind == REPORT_KIND || kind == MEDIA_CHUNK ||
            kind in DM_KINDS || kind == LOST_FOUND || kind == ANTI || kind in BOARD_KINDS
        if (!known) return
        if (kind == MEDIA_CHUNK) { handleChunk(env, payload, json, fromEndpoint); return }
        val isPublic = Envelope.PUBLIC_CHANNEL in env.recipientKeyIds
        if ((kind == "chat" || kind in SOS_KINDS || kind == "mawkib" || kind == REPORT_KIND || kind == LOST_FOUND || kind == ANTI || kind in BOARD_KINDS) && !isPublic) return
        if (kind in BOARD_KINDS && !boardValid(kind, payload, env.createdAtMs)) return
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
            kind == HAZARD || kind == LOST_CHILD || kind == BORDER_Q || kind == RIDE || kind == ACCESS || kind == ASSIST -> env.messageId
            kind == ASSIST_ACT -> payload.optString("aid").takeIf { it.length in 16..128 } ?: return
            kind == HAZARD_VOTE -> payload.optString("hid").takeIf { it.length in 16..128 } ?: return
            kind == LOST_CHILD_CANCEL -> payload.optString("lid").takeIf { it.length in 16..128 } ?: return
            kind == CROWD -> payload.optString("gh")
            kind == MK_STATUS || kind == MK_RATE -> payload.optString("mid")
            kind == MK_QUEUE || kind == MK_TICKET -> ir.ashganharam.app.core.services.Queue.key(payload.optString("mid"), payload.optString("svc"))
            kind == CONFIRM -> payload.optString("rid")
            kind == HOUSING || kind == SPOT || kind == VOLUNTEER -> env.messageId
            isDm -> if (dmForMe) env.senderKeyId else "relay"
            else -> null
        }
        val isCaravan = kind in CARAVAN_KINDS || isDm
        val lfTitle = if (kind == LOST_FOUND) payload.optString("ti").take(80) else null
        val chatMedia = if (kind == "chat") ir.ashganharam.app.core.media.MediaMeta.parse(payload.optJSONObject("m")) else null
        val entity = writeLock.withLock {
            if (dao.seenCount(env.messageId) > 0) { noteHeard(env.messageId); return }
            dao.markSeen(SeenIdEntity(env.messageId, now))
            metrics.hop(env.hopCount)
            val e = MeshMessageEntity(
                messageId = env.messageId, kind = kind, senderKeyId = env.senderKeyId,
                senderLabel = tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(env.senderKeyId).take(4),
                senderName = if (isCaravan) "" else cleanName(payload.optString("n")),
                senderAvatar = if (isCaravan) null else cleanAvatar(payload.optString("a")),
                body = if (isCaravan) "" else lfTitle ?: if (chatMedia != null) payload.optString("cap").take(500) else payload.optString("text").take(1000),
                lat = if (!isCaravan && payload.has("lat")) payload.optDouble("lat").takeIf { it in -90.0..90.0 } else null,
                lon = if (!isCaravan && payload.has("lon")) payload.optDouble("lon").takeIf { it in -180.0..180.0 } else null,
                landmark = payload.optString("landmark").takeIf { it.isNotBlank() && !isCaravan }?.take(200),
                refId = refId, extra = if (kind == LOST_FOUND || kind in BOARD_KINDS) payload.toString() else if (kind == "sos" && payload.optString("med").isNotBlank()) JSONObject().put("med", payload.optString("med").replace(Regex("\\p{Cntrl}"), " ").take(300)).toString() else chatMedia?.let { JSONObject().put("m", it.toJson()).toString() },
                createdAtMs = env.createdAtMs, expiresAtMs = env.expiresAtMs, maxHops = env.maxHops, hopCount = env.hopCount,
                envelopeJson = json, isMine = false, receivedAtMs = now, handedToPeers = 0,
            )
            if (dao.insert(e) == -1L) return
            evictByPriority()
            e
        }
        if (chatMedia != null) runCatching { media?.expect(chatMedia, null, 0) }
        if (isDm && !dmForMe && kind == DM_MSG) sprayCopies[env.messageId] = if (copiesIn > 0) copiesIn else Gossip.defaultCopies(env.hopCount)
        if (dmForMe && kind == DM_MSG) queueAnti(env.messageId)
        if (kind in BOARD_KINDS) runCatching { boardHandler?.invoke(entity, payload) }
        when {
            kind == ANTI -> applyAnti(env.senderKeyId, payload)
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
        if (relay) relayPush(entity, fromEndpoint)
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
            if (dao.seenCount(env.messageId) > 0) { noteHeard(env.messageId); return }
            dao.markSeen(SeenIdEntity(env.messageId, now))
        }
        val mine = dmChunk && env.recipientKeyIds[0] == MeshIdentity.senderKeyId
        if (mine) queueAnti(env.messageId)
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
        relayPush(e, fromEndpoint)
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
        if (kind == DM_MSG) metrics.dm()
        if (kind in SOS_KINDS) { mySosOpen = true; powerKick.trySend(Unit) }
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

    /** Set by the app: every verified board post (hazard, vote, crowd, lost child) after it is stored. */
    var boardHandler: (suspend (MeshMessageEntity, JSONObject) -> Unit)? = null
    /** Medic role (Settings): advertised in the endpoint header. */
    var medicRole: () -> Boolean = { false }

    private fun boardValid(kind: String, p: JSONObject, createdMs: Long): Boolean = when (kind) {
        MK_STATUS -> ir.ashganharam.app.core.services.MawkibStatus.valid(p)
        MK_RATE -> ir.ashganharam.app.core.services.Rating.valid(p)
        HOUSING -> ir.ashganharam.app.core.services.Housing.valid(p, createdMs)
        SPOT -> ir.ashganharam.app.core.services.Spot.valid(p)
        CONFIRM -> ir.ashganharam.app.core.services.Confirm.valid(p)
        MK_QUEUE -> ir.ashganharam.app.core.services.Queue.valid(p)
        MK_TICKET -> ir.ashganharam.app.core.services.Queue.ticketValid(p)
        VOLUNTEER -> ir.ashganharam.app.core.services.VolunteerNeed.valid(p, createdMs)
        HAZARD -> ir.ashganharam.app.core.rescue.Hazard.validPayload(p)
        HAZARD_VOTE -> p.has("up")
        CROWD -> ir.ashganharam.app.core.rescue.Geohash.valid(p.optString("gh")) && p.optInt("nb", -1) in 0..200
        LOST_CHILD -> ir.ashganharam.app.core.rescue.LostChild.valid(p)
        BORDER_Q -> ir.ashganharam.app.core.pilgrim.BorderQueue.valid(p)
        RIDE -> ir.ashganharam.app.core.pilgrim.RideBoard.valid(p, System.currentTimeMillis())
        ACCESS -> ir.ashganharam.app.core.care.AccessPoint.valid(p)
        ASSIST -> ir.ashganharam.app.core.care.Assist.valid(p)
        ASSIST_ACT -> ir.ashganharam.app.core.care.Assist.actValid(p)
        else -> true
    }

    /** Phones discovered or connected right now (the crowd estimate counts these). */
    fun neighbourCount() = (found.keys + connected.keys).map { identityOf(it) }.toSet().size

    /** Medical one-liner to attach to my SOS (only with the user's consent; set by the app). */
    var sosMedical: () -> String? = { null }

    private suspend fun sendSos(id: String, text: String, lat: Double?, lon: Double?, landmark: String?): Int {
        val payload = identity(JSONObject().put("text", text.take(1000)))
        sosMedical()?.let { payload.put("med", it.take(300)) }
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
            var lastDigestMs = 0L
            var lastAdvertiseMs = 0L
            while (isActive) {
                val st = _state.value
                if (st.phase == MeshPhase.OFF) { _power.value = ir.ashganharam.app.core.power.MeshPower.NORMAL; ble.stopAll(); break }
                val now = System.currentTimeMillis()
                val b = ir.ashganharam.app.core.power.Battery.read(context); _battery.value = b
                val (manual, auto) = powerPrefs()
                val sosActive = sosActiveNow()
                val mySos = runCatching { mySosNow(now) }.getOrNull()
                mySosOpen = mySos != null
                val mode = ir.ashganharam.app.core.power.MeshPower.decide(manual, auto, b.pct, b.charging, sosActive, wasBattery)
                wasBattery = mode.reason == ir.ashganharam.app.core.power.MeshPower.Reason.BATTERY
                val prev = _power.value
                _power.value = mode
                val relay = relayStation()
                val tier = BatteryTier.of(b.pct, b.charging, relay, mode.lowPower)
                _tier.value = tier
                runCatching { motion.sampleIfDue(now) }
                if (now - lastClockCheck > 5 * 60_000) { lastClockCheck = now; refreshClockOffset(now) }
                runCatching { if (metrics.battery0 == null) metrics.batteryStart(chargeCounter()) }

                // Tier D (< 8 %): Nearby off, BLE only — unless an SOS of mine is open (it must get out).
                val survival = !tier.nearbyOn && mySos == null
                if (survival && !st.survival && st.working) {
                    stopRadios(); found.clear(); connected.clear(); links.values.forEach { it.close() }; links.clear(); publishPeers()
                    _state.update { it.copy(survival = true) }
                } else if (!survival && st.survival) {
                    _state.update { it.copy(survival = false) }
                    powerJob = null; start(); break
                }

                // BLE side-channel: my open SOS is beaconed (any tier); scan in rendezvous windows.
                val plan = DutyCycle.plan(tier, motion.moving, synchronized(newPeerTimes) { newPeerTimes.count { now - it < 5 * 60_000 } }, sosActive,
                    critical = b.pct != null && !b.charging && b.pct < ir.ashganharam.app.core.power.MeshPower.CRITICAL_PCT)
                val shared = DutyCycle.sharedNow(now, clockOffsetMs)
                val window = DutyCycle.inWindow(if (plan.continuous) DutyCycle.Plan(false, DutyCycle.MINUTE, DutyCycle.WINDOW_MS) else plan, shared)
                runCatching {
                    if (mySos != null) ble.startBeacon(mySos, lowPower = tier == BatteryTier.D) else ble.stopBeacon()
                    if (window) ble.startScan(lowPower = tier != BatteryTier.A) else ble.stopScan()
                    ble.prune(now)
                }

                if (st.working && !_state.value.survival) {
                    // Inventory digest and endpoint header (re-advertise at most once a minute, at once for SOS).
                    if (now - lastDigestMs > 30_000) { lastDigestMs = now; runCatching { myDigest = InventoryDigest.of(dao.liveIds(now)) } }
                    val role = if (medicRole()) EndpointHeader.Role.MEDIC else if (relay) EndpointHeader.Role.RELAY else if (runCatching { dao.myMawkibs().isNotEmpty() }.getOrDefault(false)) EndpointHeader.Role.MAWKIB else EndpointHeader.Role.PILGRIM
                    currentName = EndpointHeader.name(MeshIdentity.fingerprint, EndpointHeader(EndpointHeader.PROTOCOL, mySosOpen, role, tier, myDigest))
                    val lowAdv = mode.lowPower || tier == BatteryTier.C
                    val nameChanged = currentName != advertisedName
                    if (st.phase == MeshPhase.ACTIVE && (prev.lowPower != mode.lowPower || (nameChanged && (now - lastAdvertiseMs > 60_000 || mySosOpen)))) {
                        // Re-advertise with the new header / power mode. Connections stay up.
                        lastAdvertiseMs = now
                        runCatching { client.stopAdvertising() }
                        client.startAdvertising(localName, SERVICE_ID, lifecycle,
                            AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).setLowPower(lowAdv).build()).awaitCode()
                        advertisedName = localName
                    }
                    // Adaptive duty cycle, aligned to the shared (GPS) clock so saving phones still meet.
                    val searchNow = plan.continuous || DutyCycle.inWindow(plan, shared)
                    if (searchNow && discoveryPaused) { startDiscoveryNow(); discoveryPaused = false }
                    else if (!searchNow && !discoveryPaused) { runCatching { client.stopDiscovery() }; discoveryPaused = true }
                    // Connect to the best waiting neighbours; rotate an idle link when better ones wait.
                    connectCandidates(now)
                    // v1.19 link care: stuck requests time out, quiet links get a ping, dead links are closed (and reconnected).
                    linkCare(now)
                    // Watchdog: nothing connected and silent for 5 minutes → restart Nearby (never while links are up).
                    if (LinkWatchdog.shouldRestart(true, connected.size, lastEventMs, lastRestartMs, now) && !discoveryPaused) {
                        lastRestartMs = now; lastEventMs = now; metrics.restart()
                        Log.i(TAG, "watchdog restart")
                        powerJob = null; start(); break
                    }
                }
                val wait = if (plan.continuous) 5_000L else DutyCycle.msToNextChange(plan, shared).coerceIn(500, 5_000)
                kotlinx.coroutines.withTimeoutOrNull(wait) { powerKick.receive() }
            }
        }
    }

    /** My open SOS as a BLE beacon, or null. */
    private suspend fun mySosNow(now: Long): BeaconCodec.Beacon? {
        val rows = dao.sosNow()
        val mine = SosRepo.cards(rows, now).firstOrNull { it.view.requesterKey == MeshIdentity.senderKeyId && !it.view.isClosed } ?: return null
        val age = ((now - mine.open.createdAtMs) / 60_000).toInt()
        return BeaconCodec.Beacon(true, BeaconCodec.shortId(mine.view.sosId), mine.view.lat, mine.view.lon, age)
    }

    private fun connectCandidates(now: Long) {
        val waiting = found.keys.filter { !connected.containsKey(it) && !pending.contains(it) }
        if (waiting.isEmpty()) return
        val ranked = waiting.sortedByDescending { ConnectPolicy.score(headerOf(it), myDigest) }
        val max = maxLinks()
        if (connected.size + pending.size >= max) {
            val best = ranked.first()
            val bestH = headerOf(best)
            if (!ConnectPolicy.shouldConnect(bestH, myDigest, mySosOpen, lastSync[identityOf(best)], now, 0, max)) return
            val idle = connected.keys.associateWith { now - (lastActivity[it] ?: now) }
            val busy = links.filter { (_, l) -> l.pending().values.sum() > 0 }.keys
            ConnectPolicy.linkToRotate(idle, connected.size, max, ranked.size, busy + tracker.protectedLinks())?.let { ep ->
                Log.d(TAG, "rotating idle link $ep")
                closingOnPurpose.add(ep)
                runCatching { client.disconnectFromEndpoint(ep) }
                lifecycle.onDisconnected(ep)
            }
            return
        }
        ranked.take(max - connected.size - pending.size).forEach { maybeConnect(it) }
    }

    private fun linkCare(now: Long) {
        val pingable = { ep: String -> protoOf(ep) >= 2 }
        tracker.expiredPending(now).forEach { ep ->
            Log.d(TAG, "connection to $ep timed out")
            pending.remove(ep); connectStart.remove(ep); metrics.failed()
            backoff.onFailure(identityOf(ep), now)
            if (!connected.containsKey(ep)) runCatching { client.disconnectFromEndpoint(ep) }
        }
        tracker.keepaliveDue(now, pingable).forEach { ep -> runCatching { sendRaw(ep, Frame.ping(now), emptyList(), true) } }
        tracker.deadLinks(now, pingable).forEach { ep ->
            Log.d(TAG, "link $ep silent after ping: closing")
            runCatching { client.disconnectFromEndpoint(ep) }
            lifecycle.onDisconnected(ep)
        }
        publishConnecting()
    }

    private fun refreshClockOffset(now: Long) = runCatching {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return@runCatching
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        @Suppress("MissingPermission") val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: return@runCatching
        val ageMs = (android.os.SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000
        DutyCycle.gpsOffset(loc.time, ageMs, now)?.let { clockOffsetMs = it }
    }

    /** Remaining battery charge in µAh (API 21), for "battery per MB" on the mesh-health screen. */
    fun chargeCounter(): Long = runCatching {
        (context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager).getLongProperty(android.os.BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
    }.getOrDefault(0L).let { if (it == Long.MIN_VALUE) 0L else it }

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
