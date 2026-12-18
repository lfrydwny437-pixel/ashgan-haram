package ir.ashganharam.app.core.sos

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The lost-pilgrim SOS flow as a pure, deterministic state machine.
 *
 * Every device keeps the signed mesh events it has seen for one SOS and folds them with [SosReducer.reduce].
 * Because the fold sorts events by (time, id) and applies fixed rules, every phone that has the same events
 * reaches the same state, whatever order the mesh delivered them in:
 *   OPEN ─claim→ CLAIMED ─release("نتوانستم پیدا کنم")→ OPEN (round+1, re-alerts a wider ring)
 *   CLAIMED ─found→ FOUND (closed)        any non-terminal ─cancel (requester only)→ CANCELLED
 * Only one responder at a time: when two claims race, the earlier one wins on every phone.
 */
enum class SosKind(val wire: String) {
    OPEN("sos"), CLAIM("sos-claim"), RELEASE("sos-release"), FOUND("sos-found"), CANCEL("sos-cancel");
    companion object { fun of(wire: String) = entries.firstOrNull { it.wire == wire } }
}

data class SosEvent(
    val id: String,
    val kind: SosKind,
    val sosId: String,
    val senderKey: String,
    val senderName: String,
    val atMs: Long,
    val note: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
)

sealed interface SosStatus {
    data class Open(val round: Int) : SosStatus
    data class Claimed(val responderKey: String, val responderName: String, val atMs: Long, val lat: Double?, val lon: Double?) : SosStatus
    data class Found(val byKey: String, val byName: String, val byRequester: Boolean, val atMs: Long) : SosStatus
    data class Cancelled(val atMs: Long) : SosStatus
    /** No re-announcement heard for [SosPolicy.ANNOUNCE_TTL_MS]: the requester's phone went silent (NOT closed). */
    data object Expired : SosStatus
}

data class SosRelease(val responderKey: String, val responderName: String, val atMs: Long, val note: String?)

data class SosView(
    val sosId: String,
    val requesterKey: String,
    val requesterName: String,
    val openedAtMs: Long,
    val expiresAtMs: Long,
    val lat: Double?,
    val lon: Double?,
    val status: SosStatus,
    val round: Int,
    /** When the current round started (open or last release). */
    val roundStartedMs: Long,
    val releases: List<SosRelease>,
    /** Events that were applied, in order (the timeline shown to users). */
    val timeline: List<SosEvent>,
) {
    val isClosed get() = status is SosStatus.Found || status is SosStatus.Cancelled || status is SosStatus.Expired
}

object SosReducer {
    fun reduce(open: SosEvent, events: List<SosEvent>, expiresAtMs: Long, nowMs: Long): SosView {
        require(open.kind == SosKind.OPEN)
        val ordered = events.asSequence()
            .filter { it.sosId == open.sosId && it.kind != SosKind.OPEN }
            .distinctBy { it.id }
            .sortedWith(compareBy<SosEvent> { it.atMs }.thenBy { it.id })
            .toList()
        val claimants = ordered.filter { it.kind == SosKind.CLAIM }.map { it.senderKey }.toSet()
        var status: SosStatus = SosStatus.Open(0)
        var round = 0
        var roundStart = open.atMs
        val releases = mutableListOf<SosRelease>()
        val timeline = mutableListOf(open)
        for (e in ordered) {
            if (status is SosStatus.Found || status is SosStatus.Cancelled) break
            when (e.kind) {
                SosKind.CLAIM -> if (status is SosStatus.Open && e.senderKey != open.senderKey) {
                    status = SosStatus.Claimed(e.senderKey, e.senderName, e.atMs, e.lat, e.lon); timeline += e
                }
                SosKind.RELEASE -> {
                    val s = status
                    if (s is SosStatus.Claimed && s.responderKey == e.senderKey) {
                        releases += SosRelease(e.senderKey, e.senderName, e.atMs, e.note)
                        round += 1; roundStart = e.atMs
                        status = SosStatus.Open(round); timeline += e
                    }
                }
                SosKind.FOUND -> {
                    val byRequester = e.senderKey == open.senderKey
                    // The requester, or anyone who claimed this SOS (a claim may still be in flight on the mesh).
                    if (byRequester || e.senderKey in claimants) {
                        status = SosStatus.Found(e.senderKey, e.senderName, byRequester, e.atMs); timeline += e
                    }
                }
                SosKind.CANCEL -> if (e.senderKey == open.senderKey) {
                    status = SosStatus.Cancelled(e.atMs); timeline += e
                }
                SosKind.OPEN -> {}
            }
        }
        if (status !is SosStatus.Found && status !is SosStatus.Cancelled && nowMs >= expiresAtMs) status = SosStatus.Expired
        return SosView(open.sosId, open.senderKey, open.senderName, open.atMs, expiresAtMs, open.lat, open.lon,
            status, round, roundStart, releases, timeline)
    }
}

/**
 * No limits on asking for help: a pilgrim may send SOS as many times as needed (getting lost 20 times is normal in a
 * crowd of millions), there is no cooldown and no per-time quota. While a request is open the requester's phone
 * re-announces it every [ANNOUNCE_EVERY_MS] with the SAME sosId (receivers merge the copies; nothing is shown twice),
 * each copy living [ANNOUNCE_TTL_MS]; so an open SOS never expires while the requester's phone is on, and if that phone
 * goes silent the request shows "no signal" instead of disappearing.
 */
object SosPolicy {
    const val ANNOUNCE_EVERY_MS = 3L * 60 * 1000
    const val ANNOUNCE_TTL_MS = 30L * 60 * 1000
    /** Claim / release / found / cancel live long so late joiners still learn the state. */
    const val FOLLOWUP_TTL_MS = 23L * 60 * 60 * 1000

    /** Always true: sending help requests is never rate-limited. Kept as a function so tests pin the rule. */
    @Suppress("UNUSED_PARAMETER")
    fun canSend(previousSendsMs: List<Long>, nowMs: Long): Boolean = true

    fun reannounceDue(view: SosView, lastAnnounceMs: Long, nowMs: Long): Boolean =
        !view.isClosed && nowMs - lastAnnounceMs >= ANNOUNCE_EVERY_MS

    /**
     * Dispatch order for a new SOS: every caravan of the requester first (encrypted, high priority), then the public
     * nearby broadcast. Both go out in the same moment; the order decides which bytes leave the radio first.
     */
    fun dispatchOrder(caravanIds: List<String>): List<String> = caravanIds.map { "caravan:$it" } + "public"
}

/**
 * Who gets alerted. Everyone relays an SOS, but only phones inside an alert ring around the requester are
 * alerted (vibration + red banner); the ring doubles each 4 minutes without a responder and after every
 * "couldn't find" release, so the request moves outward to the next-nearest people.
 * A phone with no location, or an SOS without location, is always alerted (distance unknown).
 */
object SosTargeting {
    const val BASE_RADIUS_M = 300.0
    const val GROW_EVERY_MS = 4L * 60 * 1000
    const val MAX_DOUBLINGS = 5   // 300 m → 9.6 km, then everyone

    /** Alert radius in metres, or null when the request is open to everyone. */
    fun radiusM(view: SosView, nowMs: Long): Double? {
        val steps = view.round + ((nowMs - view.roundStartedMs).coerceAtLeast(0) / GROW_EVERY_MS).toInt()
        if (steps > MAX_DOUBLINGS) return null
        return BASE_RADIUS_M * 2.0.pow(steps)
    }

    /**
     * [caravanMate]: the requester is in one of my caravans. Caravan members are ALWAYS alerted (any distance, any
     * round, also while a stranger has claimed it) until the request is closed: the caravan is the first place an
     * SOS goes.
     */
    fun shouldAlert(view: SosView, myKey: String, myLat: Double?, myLon: Double?, nowMs: Long, caravanMate: Boolean = false): Boolean {
        if (view.requesterKey == myKey) return false
        if (caravanMate) return !view.isClosed
        if (view.status !is SosStatus.Open) return false
        if (view.releases.any { it.responderKey == myKey }) return false   // already tried; do not nag them
        val r = radiusM(view, nowMs) ?: return true
        if (view.lat == null || view.lon == null || myLat == null || myLon == null) return true
        return distanceM(myLat, myLon, view.lat, view.lon) <= r
    }

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371008.8
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Ordering for the receiver's list: open & alerting first, then by distance (unknown last), newest first. */
    fun sortForList(views: List<SosView>, myLat: Double?, myLon: Double?): List<SosView> =
        views.sortedWith(compareBy<SosView>({ it.isClosed }, {
            if (myLat == null || myLon == null || it.lat == null || it.lon == null) Double.MAX_VALUE
            else distanceM(myLat, myLon, it.lat, it.lon)
        }, { -it.openedAtMs }))
}
