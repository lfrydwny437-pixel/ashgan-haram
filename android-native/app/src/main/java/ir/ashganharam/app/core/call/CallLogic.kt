package ir.ashganharam.app.core.call

/**
 * v1.20 offline voice and video calls — pure parts (CallTest): IMA-ADPCM codec, jitter buffer, call state machine,
 * frame header, hop-limited router and the honest range estimate.
 *
 * Why these choices (minSdk 21, no backend, small APK):
 *  - Audio: 8 kHz mono PCM from AudioRecord, IMA-ADPCM 4:1 in pure Kotlin (32 kb/s, public-domain algorithm, no
 *    native code, no licence). Opus is only a platform encoder from Android 10, and WebRTC would add ~10–20 MB of
 *    native libraries per ABI — too much for a ~190 MB offline app that is passed phone to phone.
 *  - Video: JPEG frames (YuvImage, API 8+) at ~320×240 and ~6 fps, direct link only.
 *  - Encryption: AES-256-GCM with a fresh per-call key sent inside the end-to-end encrypted private-message offer.
 */
object ImaAdpcm {
    private val STEP = intArrayOf(7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
        130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552,
        1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899,
        15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767)
    private val INDEX = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8, -1, -1, -1, -1, 2, 4, 6, 8)

    /** Encodes [pcm] (even count) into 4 header bytes (predictor, index) + one nibble per sample. Self-contained block. */
    fun encode(pcm: ShortArray): ByteArray {
        val out = ByteArray(4 + (pcm.size + 1) / 2)
        var pred = if (pcm.isNotEmpty()) pcm[0].toInt() else 0
        var idx = 0
        out[0] = (pred and 0xff).toByte(); out[1] = ((pred shr 8) and 0xff).toByte(); out[2] = idx.toByte(); out[3] = 0
        for (i in pcm.indices) {
            val step = STEP[idx]
            var diff = pcm[i] - pred
            var code = 0
            if (diff < 0) { code = 8; diff = -diff }
            var delta = step shr 3
            if (diff >= step) { code = code or 4; diff -= step; delta += step }
            if (diff >= step shr 1) { code = code or 2; diff -= step shr 1; delta += step shr 1 }
            if (diff >= step shr 2) { code = code or 1; delta += step shr 2 }
            pred = if (code and 8 != 0) pred - delta else pred + delta
            pred = pred.coerceIn(-32768, 32767)
            idx = (idx + INDEX[code]).coerceIn(0, 88)
            val b = 4 + i / 2
            out[b] = if (i % 2 == 0) (code and 0x0f).toByte() else (out[b].toInt() or (code shl 4)).toByte()
        }
        return out
    }

    fun decode(block: ByteArray, samples: Int): ShortArray {
        val out = ShortArray(samples)
        if (block.size < 4) return out
        var pred = ((block[0].toInt() and 0xff) or (block[1].toInt() shl 8)).toShort().toInt()
        var idx = block[2].toInt().coerceIn(0, 88)
        for (i in 0 until samples) {
            val b = 4 + i / 2
            if (b >= block.size) break
            val code = if (i % 2 == 0) block[b].toInt() and 0x0f else (block[b].toInt() shr 4) and 0x0f
            val step = STEP[idx]
            var delta = step shr 3
            if (code and 4 != 0) delta += step
            if (code and 2 != 0) delta += step shr 1
            if (code and 1 != 0) delta += step shr 2
            pred = (if (code and 8 != 0) pred - delta else pred + delta).coerceIn(-32768, 32767)
            idx = (idx + INDEX[code]).coerceIn(0, 88)
            out[i] = pred.toShort()
        }
        return out
    }
}

/**
 * Reorders packets by sequence number and releases one per playout tick after [depth] packets of delay. A missing
 * packet returns null (the player conceals it); late packets (older than what was already played) are dropped.
 */
class JitterBuffer(private val depth: Int = 3, private val capacity: Int = 50) {
    private val map = java.util.TreeMap<Int, ByteArray>()
    private var next: Int? = null
    private var primed = false
    var lost = 0; private set
    var late = 0; private set

    @Synchronized fun put(seq: Int, data: ByteArray) {
        val n = next
        if (n != null && seq < n) { late++; return }
        map[seq] = data
        while (map.size > capacity) map.pollFirstEntry()
    }

    /** One playout tick: the packet to play, or null (silence/concealment). */
    @Synchronized fun take(): ByteArray? {
        if (!primed) { if (map.size < depth) return null; primed = true; next = map.firstKey() }
        val n = next ?: return null
        // Far behind (e.g. a long gap): jump to the oldest packet we have.
        if (map.isNotEmpty() && map.firstKey() > n + capacity) next = map.firstKey()
        val cur = next!!
        next = cur + 1
        val d = map.remove(cur)
        if (d == null) { lost++; if (map.isEmpty()) primed = false }
        return d
    }
    @Synchronized fun size() = map.size
}

/** Call state machine (signaling). Pure: inputs are events + time, outputs are the new state and what to send. */
class CallMachine(private val ringMs: Long = RING_MS, private val connectMs: Long = CONNECT_MS, private val silenceMs: Long = SILENCE_MS) {
    companion object {
        const val RING_MS = 45_000L
        const val CONNECT_MS = 25_000L
        const val SILENCE_MS = 20_000L
    }
    enum class Phase { IDLE, OUTGOING, INCOMING, CONNECTING, ACTIVE, ENDED }
    enum class End { NONE, HANGUP, REMOTE_HANGUP, DECLINED, BUSY, NO_ANSWER, LOST, MISSED, FAILED }
    enum class Send { NONE, OFFER, ANSWER, REJECT_BUSY, REJECT_DECLINED, HANGUP }

    data class State(val phase: Phase = Phase.IDLE, val peer: String? = null, val callId: String? = null, val video: Boolean = false,
                     val since: Long = 0, val lastMediaMs: Long = 0, val end: End = End.NONE, val startedActiveMs: Long = 0)
    data class Out(val state: State, val send: Send = Send.NONE, val to: String? = null, val callId: String? = null)

    /** Read from the audio, signaling and tick threads; every transition below is @Synchronized. */
    @Volatile var state = State(); private set
    private fun go(s: State, send: Send = Send.NONE, to: String? = s.peer, cid: String? = s.callId): Out { state = s; return Out(s, send, to, cid) }
    private val busy get() = state.phase in setOf(Phase.OUTGOING, Phase.INCOMING, Phase.CONNECTING, Phase.ACTIVE)

    @Synchronized fun dial(peer: String, callId: String, video: Boolean, now: Long): Out =
        if (busy) Out(state) else go(State(Phase.OUTGOING, peer, callId, video, now), Send.OFFER)

    /**
     * An offer arrived. Busy with someone else → answer «busy». Glare (we both dialled each other): the call whose
     * id sorts higher wins on both phones, so both end up in the same call.
     */
    @Synchronized fun onOffer(peer: String, callId: String, video: Boolean, now: Long): Out {
        val s = state
        if (s.phase == Phase.OUTGOING && s.peer == peer) {
            // Both wanted this call: the higher id is taken by both phones and answered at once.
            return if (callId > (s.callId ?: "")) go(State(Phase.CONNECTING, peer, callId, video || s.video, now), Send.ANSWER) else Out(s)
        }
        if (busy) return if (s.callId == callId) Out(s) else Out(s, Send.REJECT_BUSY, peer, callId)
        return go(State(Phase.INCOMING, peer, callId, video, now))
    }

    @Synchronized fun accept(now: Long): Out = if (state.phase == Phase.INCOMING) go(state.copy(phase = Phase.CONNECTING, since = now), Send.ANSWER) else Out(state)
    @Synchronized fun decline(now: Long): Out = if (state.phase == Phase.INCOMING) go(state.copy(phase = Phase.ENDED, since = now, end = End.DECLINED), Send.REJECT_DECLINED) else Out(state)

    @Synchronized fun onAnswer(peer: String, callId: String, now: Long): Out =
        if (state.phase == Phase.OUTGOING && state.peer == peer && state.callId == callId) go(state.copy(phase = Phase.CONNECTING, since = now)) else Out(state)

    @Synchronized fun onReject(peer: String, callId: String, busyReason: Boolean, now: Long): Out =
        if (state.peer == peer && state.callId == callId && state.phase in setOf(Phase.OUTGOING, Phase.CONNECTING))
            go(state.copy(phase = Phase.ENDED, since = now, end = if (busyReason) End.BUSY else End.DECLINED)) else Out(state)

    @Synchronized fun hangup(now: Long): Out = if (busy) go(state.copy(phase = Phase.ENDED, since = now, end = if (state.phase == Phase.INCOMING) End.DECLINED else End.HANGUP),
        if (state.phase == Phase.INCOMING) Send.REJECT_DECLINED else Send.HANGUP) else Out(state)

    @Synchronized fun onRemoteHangup(peer: String, callId: String, now: Long): Out =
        if (busy && state.peer == peer && state.callId == callId) go(state.copy(phase = Phase.ENDED, since = now,
            end = if (state.phase == Phase.INCOMING) End.MISSED else End.REMOTE_HANGUP)) else Out(state)

    /** Media from the peer: the call is live. */
    @Synchronized fun onMedia(callId: String, now: Long): Out {
        val s = state
        if (s.callId != callId) return Out(s)
        return when (s.phase) {
            Phase.CONNECTING, Phase.OUTGOING -> go(s.copy(phase = Phase.ACTIVE, lastMediaMs = now, startedActiveMs = now))
            Phase.ACTIVE -> { state = s.copy(lastMediaMs = now); Out(state) }
            else -> Out(s)
        }
    }

    /** Timeouts: unanswered ring, connection never established, media silent too long. */
    @Synchronized fun tick(now: Long): Out {
        val s = state
        return when {
            s.phase == Phase.OUTGOING && now - s.since >= ringMs -> go(s.copy(phase = Phase.ENDED, since = now, end = End.NO_ANSWER), Send.HANGUP)
            s.phase == Phase.INCOMING && now - s.since >= ringMs -> go(s.copy(phase = Phase.ENDED, since = now, end = End.MISSED))
            s.phase == Phase.CONNECTING && now - s.since >= connectMs -> go(s.copy(phase = Phase.ENDED, since = now, end = End.FAILED), Send.HANGUP)
            s.phase == Phase.ACTIVE && now - s.lastMediaMs >= silenceMs -> go(s.copy(phase = Phase.ENDED, since = now, end = End.LOST), Send.HANGUP)
            else -> Out(s)
        }
    }

    @Synchronized fun reset() { state = State() }
}

/**
 * Binary call frame: C7 | ver | type | ttl | dst(4) | src(4) | call(4) | seq(4) | payload (AES-GCM, header as AAD).
 * dst/src are the 4-byte phone fingerprints (the 8 hex chars of MeshIdentity.fingerprint).
 */
object CallFrame {
    const val MAGIC = 0xC7
    const val VERSION = 1
    const val HEADER = 20
    const val AUDIO = 1
    const val VIDEO = 2
    const val MAX_TTL = 3

    data class Header(val type: Int, val ttl: Int, val dst: Int, val src: Int, val call: Int, val seq: Int)

    fun isCallFrame(b: ByteArray) = b.size >= HEADER && (b[0].toInt() and 0xff) == MAGIC

    fun fp(hex8: String): Int = hex8.take(8).padEnd(8, '0').toLong(16).toInt()
    fun callNum(callId: String): Int = callId.take(8).padEnd(8, '0').filter { it in "0123456789abcdefABCDEF" }.padEnd(8, '0').toLong(16).toInt()

    fun header(h: Header): ByteArray {
        val b = java.nio.ByteBuffer.allocate(HEADER)
        b.put(MAGIC.toByte()); b.put(VERSION.toByte()); b.put(h.type.toByte()); b.put(h.ttl.coerceIn(0, MAX_TTL).toByte())
        b.putInt(h.dst); b.putInt(h.src); b.putInt(h.call); b.putInt(h.seq)
        return b.array()
    }

    fun parse(b: ByteArray): Header? {
        if (!isCallFrame(b) || b[1].toInt() != VERSION) return null
        val bb = java.nio.ByteBuffer.wrap(b, 0, HEADER); bb.position(2)
        val type = bb.get().toInt(); val ttl = bb.get().toInt()
        if (type != AUDIO && type != VIDEO || ttl !in 0..MAX_TTL) return null
        return Header(type, ttl, bb.int, bb.int, bb.int, bb.int)
    }

    /** Same frame with ttl − 1 (forwarding). The AAD is the header with ttl zeroed, so relays can change it. */
    fun withTtl(b: ByteArray, ttl: Int): ByteArray = b.copyOf().also { it[3] = ttl.toByte() }
    fun aad(b: ByteArray): ByteArray = b.copyOfRange(0, HEADER).also { it[3] = 0 }

    /** 12-byte GCM nonce, unique per (sender, type, seq) under one call key. */
    fun nonce(src: Int, type: Int, seq: Int): ByteArray = java.nio.ByteBuffer.allocate(12).putInt(src).put(type.toByte()).put(0).put(0).put(0).putInt(seq).array()
}

/**
 * Hop-limited call routing (≤ [CallFrame.MAX_TTL] relays). Each relay learns «src came in on endpoint E» (reverse
 * path) and afterwards forwards frames for that phone only on E; until a path is known a frame is flooded to the
 * other links with a small TTL. Duplicates are dropped.
 */
class CallRouter(private val me: Int, private val routeTtlMs: Long = 30_000) {
    sealed interface Decision {
        data object Deliver : Decision
        data class Forward(val endpoints: List<String>, val ttl: Int) : Decision
        data object Drop : Decision
    }
    private data class Route(val ep: String, val at: Long)
    private val routes = HashMap<Int, Route>()
    private val seen = object : LinkedHashMap<Long, Boolean>(512, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<Long, Boolean>?) = size > 2000 }

    @Synchronized fun route(fp: Int, now: Long): String? = routes[fp]?.takeIf { now - it.at < routeTtlMs }?.ep

    /**
     * @param fromEp the endpoint the frame came in on
     * @param links all live links: endpoint → phone fingerprint
     */
    @Synchronized fun onFrame(h: CallFrame.Header, fromEp: String, links: Map<String, Int>, now: Long): Decision {
        routes[h.src] = Route(fromEp, now)
        val key = (h.src.toLong() shl 32) xor (h.call.toLong() shl 8) xor (h.seq.toLong() and 0xffffffffL) xor (h.type.toLong() shl 60)
        if (seen.put(key, true) != null) return Decision.Drop
        if (h.dst == me) return Decision.Deliver
        if (h.ttl <= 0) return Decision.Drop
        links.entries.firstOrNull { it.value == h.dst }?.let { return Decision.Forward(listOf(it.key), h.ttl - 1) }
        route(h.dst, now)?.takeIf { it != fromEp && it in links }?.let { return Decision.Forward(listOf(it), h.ttl - 1) }
        val others = links.keys.filter { it != fromEp }
        return if (others.isEmpty()) Decision.Drop else Decision.Forward(others, h.ttl - 1)
    }

    /** Where my own frame to [dst] goes: the direct link, else the learnt path, else all links (flood). */
    @Synchronized fun firstHop(dst: Int, links: Map<String, Int>, now: Long): List<String> {
        links.entries.firstOrNull { it.value == dst }?.let { return listOf(it.key) }
        route(dst, now)?.takeIf { it in links }?.let { return listOf(it) }
        return links.keys.toList()
    }
}

/** Honest reach of the offline network (shown in the app; mesh range goal 2 km is reached by many phones in a chain). */
object Reach {
    /** Typical single-hop range in a crowd (metres): Bluetooth/BLE ~20–60 m, Wi-Fi ~50–120 m. */
    fun perHop(wifi: Boolean): IntRange = if (wifi) 50..120 else 20..60
    fun estimate(hops: Int, wifi: Boolean): IntRange { val h = hops.coerceIn(1, 20); val p = perHop(wifi); return (p.first * h)..(p.last * h) }
    /** Phones needed in a chain to cover [metres] (lower and upper estimate). */
    fun phonesFor(metres: Int, wifi: Boolean): IntRange { val p = perHop(wifi); return ((metres + p.last - 1) / p.last)..((metres + p.first - 1) / p.first) }
    /** Voice calls cross at most this many relays; video only on a direct link. */
    const val VOICE_MAX_RELAYS = CallFrame.MAX_TTL
}
