package ir.ashganharam.app.core.mesh2

/**
 * v1.19 phone-to-phone connection state machine (pure, unit-tested in ConnectionStateTest).
 *
 * Nearby Connections reports events per *endpoint id*, but one phone can show up under several endpoint ids (it
 * re-advertises with a new header every few minutes). The bugs this class fixes:
 *  - a request whose result never arrives kept the endpoint "pending" forever, so it was never tried again;
 *  - two links to the same phone (one per endpoint id) doubled every message and later both dropped;
 *  - after an unexpected disconnect nothing reconnected for up to 10 minutes (the digest skip);
 *  - the 5-minute silence watchdog restarted Nearby while two idle phones were happily connected, which
 *    dropped the link every 5 minutes (the "reconnect loop");
 *  - a half-dead link (peer walked away without a disconnect callback) stayed "connected" for minutes.
 */
class LinkTracker(
    private val pendingTimeoutMs: Long = PENDING_TIMEOUT_MS,
    private val keepaliveMs: Long = KEEPALIVE_MS,
    private val deadMs: Long = DEAD_MS,
) {
    companion object {
        const val PENDING_TIMEOUT_MS = 30_000L
        const val KEEPALIVE_MS = 60_000L
        const val DEAD_MS = 150_000L
        /** After an unexpected drop, the same phone is reconnected even if our queues look identical. */
        const val RECONNECT_WINDOW_MS = 10L * 60 * 1000
    }

    enum class State { DISCOVERED, REQUESTING, ACCEPTING, CONNECTED }

    data class Entry(val endpointId: String, val identity: String, val state: State, val since: Long, val lastAlive: Long, val keepaliveSentAt: Long = 0L)

    sealed interface Result {
        /** The link is new and unique: start the session (hello, Bloom, sync). */
        data object Fresh : Result
        /** Another endpoint id of the same phone is already connected: drop this one. */
        data class Duplicate(val keep: String) : Result
        data object Failed : Result
    }

    private val map = HashMap<String, Entry>()
    private val dropped = HashMap<String, Long>()     // identity -> time of the unexpected drop
    private val sticky = HashSet<String>()            // identities the user is talking to right now (chat/call)

    @Synchronized fun state(ep: String): State? = map[ep]?.state
    @Synchronized fun entries(): List<Entry> = map.values.toList()
    @Synchronized fun connected(): List<String> = map.values.filter { it.state == State.CONNECTED }.map { it.endpointId }
    @Synchronized fun busyCount(): Int = map.values.count { it.state != State.DISCOVERED }

    @Synchronized fun onFound(ep: String, identity: String, now: Long) {
        val e = map[ep]
        map[ep] = if (e == null) Entry(ep, identity, State.DISCOVERED, now, now) else e.copy(identity = identity)
    }

    /** Discovery lost the endpoint. A connected link survives (Nearby often reports "lost" while the link lives on). */
    @Synchronized fun onLost(ep: String) {
        val e = map[ep] ?: return
        if (e.state == State.DISCOVERED) map.remove(ep)
    }

    /**
     * May I request a connection to [ep] now? No when it is already requesting/connected, or when the same phone
     * (identity) is already requesting/connected under another endpoint id.
     */
    @Synchronized fun canRequest(ep: String): Boolean {
        val e = map[ep] ?: return false
        if (e.state != State.DISCOVERED) return false
        return map.values.none { it.endpointId != ep && it.identity == e.identity && it.state != State.DISCOVERED }
    }

    @Synchronized fun onRequest(ep: String, now: Long): Boolean {
        if (!canRequest(ep)) return false
        map[ep] = map.getValue(ep).copy(state = State.REQUESTING, since = now)
        return true
    }

    /** The request call itself failed: back to discovered. */
    @Synchronized fun onRequestFailed(ep: String) {
        val e = map[ep] ?: return
        if (e.state == State.REQUESTING) map[ep] = e.copy(state = State.DISCOVERED)
    }

    /** onConnectionInitiated (either side started it). */
    @Synchronized fun onInitiated(ep: String, identity: String, now: Long) {
        val e = map[ep]
        if (e?.state == State.CONNECTED) return
        map[ep] = (e ?: Entry(ep, identity, State.ACCEPTING, now, now)).copy(identity = identity, state = State.ACCEPTING, since = e?.since ?: now)
    }

    @Synchronized fun onResult(ep: String, ok: Boolean, identity: String, now: Long): Result {
        val e = map[ep] ?: Entry(ep, identity, State.ACCEPTING, now, now)
        if (!ok) { map[ep] = e.copy(state = State.DISCOVERED, identity = identity); return Result.Failed }
        val other = map.values.firstOrNull { it.endpointId != ep && it.identity == identity && it.state == State.CONNECTED }
        if (other != null) { map[ep] = e.copy(state = State.DISCOVERED, identity = identity); return Result.Duplicate(other.endpointId) }
        map[ep] = e.copy(identity = identity, state = State.CONNECTED, since = now, lastAlive = now, keepaliveSentAt = 0L)
        dropped.remove(identity)
        return Result.Fresh
    }

    /**
     * Disconnected. [expected] = we closed it on purpose (rotation, duplicate, stop). Returns true when the phone
     * should be reconnected as soon as it is seen again.
     */
    @Synchronized fun onDisconnected(ep: String, now: Long, expected: Boolean): Boolean {
        val e = map.remove(ep) ?: return false
        if (e.state != State.CONNECTED || expected) return false
        dropped[e.identity] = now
        return true
    }

    /** Any payload in from [ep] (including a pong). */
    @Synchronized fun onAlive(ep: String, now: Long) {
        val e = map[ep] ?: return
        if (e.state == State.CONNECTED) map[ep] = e.copy(lastAlive = now, keepaliveSentAt = 0L)
    }

    /** Requests whose result never came: the caller cancels them and they return to DISCOVERED. */
    @Synchronized fun expiredPending(now: Long): List<String> {
        val out = map.values.filter { (it.state == State.REQUESTING || it.state == State.ACCEPTING) && now - it.since >= pendingTimeoutMs }.map { it.endpointId }
        out.forEach { ep -> map[ep] = map.getValue(ep).copy(state = State.DISCOVERED) }
        return out
    }

    /** Links quiet for [keepaliveMs] get one ping (only peers that understand ping: [supportsPing]). */
    @Synchronized fun keepaliveDue(now: Long, supportsPing: (String) -> Boolean): List<String> {
        val out = map.values.filter { it.state == State.CONNECTED && now - it.lastAlive >= keepaliveMs && it.keepaliveSentAt == 0L && supportsPing(it.endpointId) }.map { it.endpointId }
        out.forEach { ep -> map[ep] = map.getValue(ep).copy(keepaliveSentAt = now) }
        return out
    }

    /** Links that answered nothing for [deadMs] although pinged: close them (the phone walked away). */
    @Synchronized fun deadLinks(now: Long, supportsPing: (String) -> Boolean): List<String> =
        map.values.filter { it.state == State.CONNECTED && supportsPing(it.endpointId) && it.keepaliveSentAt > 0 && now - it.lastAlive >= deadMs }.map { it.endpointId }

    /** Reconnect even when our queues look the same: dropped recently, or the user is chatting/calling with it. */
    @Synchronized fun wantsReconnect(identity: String, now: Long): Boolean =
        identity in sticky || (dropped[identity]?.let { now - it < RECONNECT_WINDOW_MS } == true)

    @Synchronized fun setSticky(identity: String, on: Boolean) { if (on) sticky.add(identity) else sticky.remove(identity) }
    @Synchronized fun isSticky(identity: String) = identity in sticky
    /** Sticky links are never rotated away for a fresher neighbour. */
    @Synchronized fun protectedLinks(): Set<String> = map.values.filter { it.state == State.CONNECTED && it.identity in sticky }.map { it.endpointId }.toSet()

    @Synchronized fun clear() { map.clear() }
}

/**
 * The silence watchdog (roadmap §3, fixed in v1.19): restart Nearby only when nothing is connected and nothing has
 * been heard for [SILENT_MS]. Idle but connected phones are kept alive by pings instead.
 */
object LinkWatchdog {
    const val SILENT_MS = 5L * 60 * 1000
    const val MIN_GAP_MS = 5L * 60 * 1000
    fun shouldRestart(running: Boolean, links: Int, lastEventMs: Long, lastRestartMs: Long, now: Long): Boolean =
        running && links == 0 && now - lastEventMs > SILENT_MS && now - lastRestartMs > MIN_GAP_MS
}

/**
 * Runtime permissions the offline network really needs, per Android version (Google Nearby Connections docs):
 *  - Android 5–9: location (coarse is enough for BLE/Wi-Fi scans).
 *  - Android 10–11: fine location.
 *  - Android 12–12L: BLUETOOTH_SCAN/ADVERTISE/CONNECT + fine location (Wi-Fi scans still need it).
 *  - Android 13+: BLUETOOTH_* + NEARBY_WIFI_DEVICES; location is not needed for the network any more.
 * Location for the map and SOS is asked separately, so a user who refuses location on Android 13+ still gets the mesh.
 */
object MeshPermissions {
    const val FINE = "android.permission.ACCESS_FINE_LOCATION"
    const val COARSE = "android.permission.ACCESS_COARSE_LOCATION"
    const val BT_SCAN = "android.permission.BLUETOOTH_SCAN"
    const val BT_ADV = "android.permission.BLUETOOTH_ADVERTISE"
    const val BT_CONNECT = "android.permission.BLUETOOTH_CONNECT"
    const val WIFI_NEARBY = "android.permission.NEARBY_WIFI_DEVICES"

    /** What to ask for (asking for fine also offers coarse on Android 12+). */
    fun request(sdk: Int): List<String> = buildList {
        if (sdk < 33) { add(FINE); add(COARSE) }
        if (sdk >= 31) { add(BT_SCAN); add(BT_ADV); add(BT_CONNECT) }
        if (sdk >= 33) add(WIFI_NEARBY)
    }

    /** What must be granted for Nearby to work. */
    fun required(sdk: Int): List<String> = buildList {
        when {
            sdk <= 28 -> add(COARSE)
            sdk <= 32 -> add(FINE)
        }
        if (sdk >= 31) { add(BT_SCAN); add(BT_ADV); add(BT_CONNECT) }
        if (sdk >= 33) add(WIFI_NEARBY)
    }

    /** Coarse also satisfies "coarse" (fine implies coarse). */
    fun missing(sdk: Int, granted: (String) -> Boolean): List<String> = required(sdk).filter { p ->
        if (p == COARSE) !(granted(COARSE) || granted(FINE)) else !granted(p)
    }

    enum class Problem { NONE, PRECISE_LOCATION, LOCATION, NEARBY_DEVICES, WIFI_DEVICES }

    /** The one problem to explain to the user first (Android 12 "approximate only" gets its own message). */
    fun problem(sdk: Int, granted: (String) -> Boolean): Problem {
        val miss = missing(sdk, granted)
        if (miss.isEmpty()) return Problem.NONE
        if (miss.any { it == BT_SCAN || it == BT_ADV || it == BT_CONNECT }) return Problem.NEARBY_DEVICES
        if (WIFI_NEARBY in miss) return Problem.WIFI_DEVICES
        if (FINE in miss && granted(COARSE)) return Problem.PRECISE_LOCATION
        return Problem.LOCATION
    }
}

/** What the connection-status chip shows (animated radar on the mesh screen). */
object LinkStatus {
    enum class Kind { OFF, SEARCHING, CONNECTING, CONNECTED, PROBLEM }
    fun of(running: Boolean, working: Boolean, failed: Boolean, connecting: Int, connected: Int): Kind = when {
        !running -> Kind.OFF
        failed -> Kind.PROBLEM
        connected > 0 -> Kind.CONNECTED
        connecting > 0 -> Kind.CONNECTING
        working -> Kind.SEARCHING
        else -> Kind.CONNECTING
    }
}
