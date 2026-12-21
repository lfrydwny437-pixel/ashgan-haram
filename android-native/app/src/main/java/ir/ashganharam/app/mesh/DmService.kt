package ir.ashganharam.app.mesh

import android.content.Context
import android.util.Base64
import android.util.Log
import ir.ashganharam.app.core.LocalVault
import ir.ashganharam.app.core.ProfileStore
import ir.ashganharam.app.core.caravan.CaravanLedger
import ir.ashganharam.app.core.caravan.CaravanRow
import ir.ashganharam.app.core.dm.DmCrypto
import ir.ashganharam.app.core.dm.KeyDirectory
import ir.ashganharam.app.core.contacts.Messaging
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.media.MediaMeta
import ir.ashganharam.app.core.media.MediaPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Private 1:1 chat over the mesh, end-to-end encrypted (see core/dm/DmCrypto). Text, photo and voice, store-and-forward
 * through relays exactly like caravan messages.
 *
 * Wire kinds (signed envelopes, recipients = [the other person's signing key]):
 *  - dm-msg → {c: sealed(plaintext), x: my X25519 key}; plaintext {y:"t"|"p"|"v"|"a", t, n, [m, k: media key], [ids]}
 *  - dm-key → {x, n, [q: true = "please send me yours"]}: used when I want to write to someone whose X25519 key I
 *             have not seen yet. Every other signed sighting (nearby hello, public chat, lost & found, caravan roster)
 *             also teaches the key directory.
 * A message waits on this phone ("waiting for the key") until the other person's key is known, then goes out by itself.
 * Blocked people: their messages are not shown and do not notify; I cannot write to them until I unblock.
 */
class DmService(private val context: Context, private val mesh: MeshManager, private val profile: ProfileStore, private val caravan: CaravanService,
                private val isBlocked: (String) -> Boolean, private val contacts: ir.ashganharam.app.core.contacts.ContactStore? = null) {
    private val dao = mesh.dao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val prefs = context.getSharedPreferences("ashgan_dm", Context.MODE_PRIVATE)
    private val ackJobs = ConcurrentHashMap<String, Job>()
    private val keyAsked = ConcurrentHashMap<String, Long>()
    private val keyAnswered = ConcurrentHashMap<String, Long>()
    private val me get() = MeshIdentity.senderKeyId

    companion object {
        const val TTL_MS = 23L * 60 * 60 * 1000
        const val ACK_TTL_MS = 6L * 60 * 60 * 1000
        const val HOPS = 10
        const val KEY_TTL_MS = 12L * 60 * 60 * 1000
        /** The conversation that is on screen right now (its messages do not notify). */
        @Volatile var openPeer: String? = null
    }

    // ------------------------------------------------------------------ §2.16 temporary live location
    private val _live = MutableStateFlow(ir.ashganharam.app.core.caravan.LiveShare.listFrom(prefs.getString("live", null)).filter { it.untilMs > System.currentTimeMillis() })
    val liveShares: StateFlow<List<ir.ashganharam.app.core.caravan.LiveShare.Share>> = _live
    private var liveJob: Job? = null
    private fun saveLive(l: List<ir.ashganharam.app.core.caravan.LiveShare.Share>) { _live.value = l; prefs.edit().putString("live", ir.ashganharam.app.core.caravan.LiveShare.listToJson(l)).apply() }

    /** Shares my position with one contact every 3 minutes for [minutes], end-to-end encrypted; every point expires with the share. */
    fun startLive(peer: String, minutes: Int): Boolean {
        if (isBlocked(peer) || !hasKey(peer)) return false
        saveLive(_live.value.filter { it.peer != peer } + ir.ashganharam.app.core.caravan.LiveShare.Share(peer, System.currentTimeMillis() + minutes * 60_000L, 0))
        ensureLiveLoop(); return true
    }
    fun stopLive(peer: String) {
        val had = _live.value.firstOrNull { it.peer == peer }
        saveLive(_live.value.filter { it.peer != peer })
        if (had != null) scope.launch { runCatching { sendSealed(peer, JSONObject().put("y", "ll").put("stop", true), "", JSONObject().put("y", "ll").put("dec", true).put("exp", 0L), ACK_TTL_MS) } }
    }
    fun ensureLiveLoop() {
        if (liveJob?.isActive == true || _live.value.isEmpty()) return
        liveJob = scope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val active = _live.value.filter { ir.ashganharam.app.core.caravan.LiveShare.active(it, now) }
                if (active.size != _live.value.size) saveLive(active)
                if (active.isEmpty()) break
                val due = active.filter { ir.ashganharam.app.core.caravan.LiveShare.due(it, now) }
                if (due.isNotEmpty()) {
                    val loc = runCatching { ir.ashganharam.app.core.LocationHelper.current(context, 15_000) }.getOrNull()
                    if (loc != null) {
                        due.forEach { sh -> runCatching {
                            val plain = JSONObject().put("y", "ll").put("lat", loc.latitude).put("lon", loc.longitude).put("exp", sh.untilMs).put("n", profile.name)
                            sendSealed(sh.peer, plain, "", JSONObject().put("y", "ll").put("dec", true).put("lat", loc.latitude).put("lon", loc.longitude).put("exp", sh.untilMs),
                                (sh.untilMs - now).coerceIn(60_000L, 3L * 60 * 60 * 1000))
                        } }
                        saveLive(_live.value.map { s -> if (due.any { it.peer == s.peer }) s.copy(lastSentMs = now) else s })
                    }
                }
                delay(30_000)
            }
        }
    }
    data class LivePoint(val lat: Double, val lon: Double, val atMs: Long, val expMs: Long)
    /** The contact's newest live point that has not expired (a «stop» ends it early). */
    fun livePoint(rows: List<MeshMessageEntity>, peer: String, now: Long): LivePoint? {
        val last = rows.filter { !it.isMine && it.senderKeyId == peer && it.extra?.contains("\"ll\"") == true }.maxByOrNull { it.createdAtMs } ?: return null
        val x = runCatching { JSONObject(last.extra!!) }.getOrNull() ?: return null
        val exp = x.optLong("exp"); if (!x.has("lat") || !ir.ashganharam.app.core.caravan.LiveShare.visible(exp, now)) return null
        return LivePoint(x.optDouble("lat"), x.optDouble("lon"), last.createdAtMs, exp)
    }

    // ------------------------------------------------------------------ key directory
    private val _directory = MutableStateFlow(loadDirectory())
    val directory: StateFlow<Map<String, KeyDirectory.Entry>> = _directory

    private fun loadDirectory(): Map<String, KeyDirectory.Entry> = runCatching {
        val o = JSONObject(prefs.getString("dir", "{}")!!)
        o.keys().asSequence().associateWith { k -> o.getJSONObject(k).let { e -> KeyDirectory.Entry(k, e.optString("x"), e.optString("n"), e.optString("a").takeIf { it.isNotEmpty() }, e.optLong("t")) } }
    }.getOrDefault(emptyMap())

    private fun saveDirectory(m: Map<String, KeyDirectory.Entry>) {
        val o = JSONObject()
        m.values.forEach { e -> o.put(e.key, JSONObject().put("x", e.xpubB64).put("n", e.name).put("t", e.seenMs).apply { e.avatar?.let { put("a", it) } }) }
        prefs.edit().putString("dir", o.toString()).apply()
    }

    @Synchronized fun learn(key: String, xB64: String?, name: String, avatar: String?, atMs: Long) {
        if (key == me || !DmCrypto.validKeyId(key)) return
        val x = xB64?.takeIf { runCatching { DmCrypto.validXPub(Base64.decode(it, Base64.NO_WRAP)) }.getOrDefault(false) }.orEmpty()
        val old = _directory.value[key]
        val merged = KeyDirectory.merge(old, KeyDirectory.Entry(key, x, name.take(40), avatar, atMs))
        if (merged == old) return
        val next = KeyDirectory.trim(_directory.value + (key to merged))
        _directory.value = next
        saveDirectory(next)
        if (merged.xpubB64.isNotBlank() && (old == null || old.xpubB64.isBlank())) scope.launch { flushPending(key) }
    }

    fun entry(key: String) = _directory.value[key]
    fun hasKey(key: String) = _directory.value[key]?.xpubB64?.isNotBlank() == true

    private fun xpubOf(key: String): ByteArray? = _directory.value[key]?.xpubB64?.takeIf { it.isNotBlank() }?.let { Base64.decode(it, Base64.NO_WRAP) }

    init {
        mesh.keyLearned = { k, x, n, a, t -> learn(k, x, n, a, t) }
        mesh.myXPub = { runCatching { caravan.xPublicB64() }.getOrNull() }
        mesh.dmHandler = { e, p -> onIncoming(e, p) }
        val prev = mesh.media?.keyFor
        mesh.media?.keyFor = { gid, ep -> if (gid.startsWith("dm-")) mediaKey(gid.removePrefix("dm-")) else prev?.invoke(gid, ep) }
    }

    // ------------------------------------------------------------------ media keys (sealed in the vault)
    private fun saveMediaKey(mediaId: String, key: ByteArray) { prefs.edit().putString("mk_$mediaId", LocalVault.seal(key)).apply() }
    private fun mediaKey(mediaId: String): ByteArray? = prefs.getString("mk_$mediaId", null)?.let { LocalVault.open(it) }

    // ------------------------------------------------------------------ waiting for the other person's key
    data class Pending(val peer: String, val id: String, val text: String, val atMs: Long)
    private val _pending = MutableStateFlow(loadPending())
    /** Messages written to someone whose key has not arrived yet (sent automatically when it does). */
    val pending: StateFlow<List<Pending>> = _pending
    private fun loadPending(): List<Pending> = runCatching {
        val a = JSONArray(prefs.getString("pending", "[]")); (0 until a.length()).map { a.getJSONObject(it).let { o -> Pending(o.getString("p"), o.getString("i"), o.getString("t"), o.getLong("a")) } }
    }.getOrDefault(emptyList()).filter { System.currentTimeMillis() - it.atMs < TTL_MS }
    private fun savePending(l: List<Pending>) {
        _pending.value = l
        prefs.edit().putString("pending", JSONArray().apply { l.forEach { put(JSONObject().put("p", it.peer).put("i", it.id).put("t", it.text).put("a", it.atMs)) } }.toString()).apply()
    }

    private suspend fun flushPending(peer: String) = lock.withLock {
        val mine = _pending.value.filter { it.peer == peer }
        if (mine.isEmpty() || !hasKey(peer)) return@withLock
        savePending(_pending.value - mine.toSet())
        mine.forEach { runCatching { sendTextNow(peer, it.text) } }
    }

    /** Asks the other phone for its key (and gives mine). Rate-limited to once per 10 minutes per person. */
    suspend fun requestKey(peer: String) {
        val now = System.currentTimeMillis()
        if (now - (keyAsked[peer] ?: 0L) < 10 * 60_000) return
        keyAsked[peer] = now
        val p = JSONObject().put("x", caravan.xPublicB64()).put("q", true)
        if (profile.name.isNotBlank()) p.put("n", profile.name)
        mesh.publish(MeshManager.DM_KEY, p, KEY_TTL_MS, HOPS, recipients = listOf(peer), refId = "relay")
    }

    // ------------------------------------------------------------------ sending
    sealed interface SendResult { data object Sent : SendResult; data object WaitingForKey : SendResult; data object Blocked : SendResult }

    suspend fun sendText(peer: String, text: String): SendResult {
        if (isBlocked(peer)) return SendResult.Blocked
        if (!hasKey(peer)) {
            savePending(_pending.value + Pending(peer, Envelope.newId(), text.take(1000), System.currentTimeMillis()))
            requestKey(peer)
            return SendResult.WaitingForKey
        }
        sendTextNow(peer, text); return SendResult.Sent
    }

    private suspend fun sendTextNow(peer: String, text: String) {
        val plain = JSONObject().put("y", "t").put("t", text.take(1000)).put("n", profile.name)
        sendSealed(peer, plain, body = text.take(1000), extra = JSONObject().put("y", "t").put("dec", true))
    }

    suspend fun sendMedia(peer: String, meta: MediaMeta, data: ByteArray, caption: String): SendResult {
        if (isBlocked(peer)) return SendResult.Blocked
        if (!hasKey(peer)) { requestKey(peer); return SendResult.WaitingForKey }
        val store = mesh.media ?: return SendResult.WaitingForKey
        val key = DmCrypto.newMediaKey()
        saveMediaKey(meta.id, key)
        val plain = JSONObject().put("y", meta.kind.wire).put("t", caption.take(500)).put("n", profile.name).put("m", meta.toJson())
            .put("k", Base64.encodeToString(key, Base64.NO_WRAP))
        sendSealed(peer, plain, body = caption.take(500), extra = JSONObject().put("y", meta.kind.wire).put("dec", true).put("m", meta.toJson()))
        store.sendChunks(meta, data, DmCrypto.mediaGroup(meta.id), 0, key, TTL_MS, MediaPolicy.CARAVAN_MEDIA_HOPS, listOf(peer))
        return SendResult.Sent
    }

    private suspend fun sendSealed(peer: String, plain: JSONObject, body: String, extra: JSONObject, ttl: Long = TTL_MS) {
        val x = xpubOf(peer) ?: return
        val id = Envelope.newId()
        val sealed = DmCrypto.seal(x, me, peer, id, plain.toString().toByteArray())
        mesh.publish(MeshManager.DM_MSG, JSONObject().put("c", Base64.encodeToString(sealed, Base64.NO_WRAP)).put("x", caravan.xPublicB64()), ttl, HOPS,
            recipients = listOf(peer), refId = peer, body = body, id = id, extra = extra.toString())
    }

    // ------------------------------------------------------------------ receiving
    private suspend fun onIncoming(e: MeshMessageEntity, p: JSONObject) {
        learn(e.senderKeyId, p.optString("x").takeIf { it.isNotEmpty() }, p.optString("n").take(40), null, e.createdAtMs)
        if (e.kind == MeshManager.DM_KEY) {
            if (p.optBoolean("q") && !isBlocked(e.senderKeyId)) {
                val now = System.currentTimeMillis()
                if (now - (keyAnswered[e.senderKeyId] ?: 0L) > 10 * 60_000) {
                    keyAnswered[e.senderKeyId] = now
                    val r = JSONObject().put("x", caravan.xPublicB64()); if (profile.name.isNotBlank()) r.put("n", profile.name)
                    mesh.publish(MeshManager.DM_KEY, r, KEY_TTL_MS, HOPS, recipients = listOf(e.senderKeyId), refId = "relay")
                }
            }
            return
        }
        val sealed = runCatching { Base64.decode(p.getString("c"), Base64.NO_WRAP) }.getOrNull() ?: return
        val plainBytes = DmCrypto.open(caravan.xPrivate(), e.senderKeyId, me, e.messageId, sealed) ?: run { Log.d("AshganDm", "cannot open ${e.messageId}"); return }
        val plain = runCatching { JSONObject(String(plainBytes)) }.getOrNull() ?: return
        val y = plain.optString("y")
        val extra = JSONObject().put("y", y).put("dec", true)
        if (y == "pc") { contacts?.learnProfile(e.senderKeyId, plain.optString("u"), plain.optString("b").takeIf { plain.has("b") }); dao.setDecrypted(e.messageId, "", plain.optString("n").take(40), null, extra.toString()); return }
        if (y == "cl") {
            dao.setDecrypted(e.messageId, "", plain.optString("n").take(40), null, extra.toString())
            if (!isBlocked(e.senderKeyId) && System.currentTimeMillis() - e.createdAtMs < 3 * 60_000) runCatching { callSignal?.invoke(e.senderKeyId, plain) }
            return
        }
        if (y == "rd") { extra.put("ids", plain.optJSONArray("ids") ?: JSONArray()); dao.setDecrypted(e.messageId, "", plain.optString("n").take(40), null, extra.toString()); return }
        val media = if (y == "p" || y == "v" || y == "f") MediaMeta.parse(plain.optJSONObject("m")) ?: return else null
        if (media != null) {
            val k = runCatching { Base64.decode(plain.getString("k"), Base64.NO_WRAP) }.getOrNull()?.takeIf { it.size == 32 } ?: return
            saveMediaKey(media.id, k)
            extra.put("m", media.toJson())
        }
        if (y == "a") extra.put("ids", plain.optJSONArray("ids") ?: JSONArray())
        val name = plain.optString("n").take(40)
        if (y == "ll") {
            val la = plain.optDouble("lat", Double.NaN); val lo = plain.optDouble("lon", Double.NaN)
            val exp = if (plain.optBoolean("stop")) 0L else plain.optLong("exp").coerceAtMost(e.createdAtMs + 3L * 60 * 60 * 1000)
            val first = dao.dmRowsNow(e.senderKeyId).none { !it.isMine && it.messageId != e.messageId && it.extra?.contains("\"ll\"") == true && e.createdAtMs - it.createdAtMs < 30 * 60_000 }
            extra.put("exp", exp)
            if (la in -90.0..90.0 && lo in -180.0..180.0) extra.put("lat", la).put("lon", lo)
            dao.setDecrypted(e.messageId, "", name, null, extra.toString())
            if (first && exp > System.currentTimeMillis() && extra.has("lat") && !isBlocked(e.senderKeyId) && openPeer != e.senderKeyId)
                ir.ashganharam.app.service.Notifications.privateMessage(context, name.ifBlank { tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(e.senderKeyId).take(4) },
                    tr("موقعیت زنده‌اش را با شما به اشتراک گذاشت", "شارك موقعه المباشر معك", "shared their live location with you"), e.senderKeyId, icon = ir.ashganharam.app.R.drawable.ic3d_round_pushpin)
            return
        }
        dao.setDecrypted(e.messageId, if (y == "t" || media != null) plain.optString("t").take(1000) else "", name, null, extra.toString())
        if (media != null) runCatching { mesh.media?.expect(media, DmCrypto.mediaGroup(media.id), 0) }
        if ((y == "t" || media != null) && !isBlocked(e.senderKeyId)) {
            scheduleAck(e.senderKeyId)
            if (openPeer != e.senderKeyId && contacts?.isMuted(e.senderKeyId) != true) {
                val shown = if (media == null) plain.optString("t") else (when (y) { "p" -> tr("عکس ", "صورة ", "Photo "); "f" -> tr("فایل ", "ملف ", "File ") + (media.fileName ?: "") + " "; else -> tr("پیام صوتی ", "رسالة صوتية ", "Voice message ") }) + plain.optString("t")
                ir.ashganharam.app.service.Notifications.privateMessage(context, name.ifBlank { tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(e.senderKeyId).take(4) }, shown, e.senderKeyId,
                    icon = if (media == null) null else when (y) { "p" -> ir.ashganharam.app.R.drawable.ic3d_camera; "f" -> ir.ashganharam.app.R.drawable.ic3d_paperclip; else -> ir.ashganharam.app.R.drawable.ic3d_microphone })
            }
        }
    }

    /** Receipts: one small encrypted "ack" a few seconds after messages arrive. */
    private fun scheduleAck(peer: String) {
        ackJobs[peer]?.cancel()
        ackJobs[peer] = scope.launch {
            delay(3000)
            val pend = CaravanLedger.pendingAcks(rows(dao.dmRowsNow(peer)), peer, me)
            if (pend.isEmpty()) return@launch
            sendSealed(peer, JSONObject().put("y", "a").put("ids", JSONArray(pend.take(100))), "", JSONObject().put("y", "a").put("dec", true).put("ids", JSONArray(pend.take(100))), ACK_TTL_MS)
        }
    }

    /** Rows of one conversation in the caravan ledger's shape (same de-duplication and delivery stages). */
    fun rows(list: List<MeshMessageEntity>): List<CaravanRow> = list.mapNotNull { m ->
        val x = m.extra?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
        if (!x.optBoolean("dec")) return@mapNotNull null
        val y = x.optString("y")
        val ids = x.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val media = if (y == "p" || y == "v" || y == "f") x.optJSONObject("m")?.let { mm ->
            JSONObject().put("m", mm).put("_g", DmCrypto.mediaGroup(mm.optString("id"))).put("_ep", 0).toString() } else null
        CaravanRow(m.messageId, m.refId ?: "", m.senderKeyId, m.isMine, m.createdAtMs, m.handedToPeers,
            if (y == "a") "ack" else if (y == "rd") "read" else if (y == "t" || media != null) "msg" else "other", ids,
            if (y == "t" || media != null) m.body else null, m.senderName.ifBlank { m.senderLabel }, media)
    }

    data class Conversation(val peer: String, val name: String, val avatar: String?, val lastText: String, val lastAtMs: Long, val unreadHint: Boolean)

    /** Conversation list from all private rows (blocked people hidden). */
    fun conversations(all: List<MeshMessageEntity>, dir: Map<String, KeyDirectory.Entry>, blocked: Set<String>): List<Conversation> =
        all.groupBy { it.refId ?: "" }.filterKeys { it.isNotEmpty() && it !in blocked }.mapNotNull { (peer, list) ->
            val items = rows(list).filter { it.kind == "msg" }
            val last = items.maxByOrNull { it.createdAtMs } ?: return@mapNotNull null
            val d = dir[peer]
            val name = d?.name?.takeIf { it.isNotBlank() } ?: list.lastOrNull { !it.isMine && it.senderName.isNotBlank() }?.senderName
                ?: (tr("زائر ", "زائر ", "Pilgrim ") + MeshIdentity.fingerprintOf(peer).take(4))
            val preview = when {
                last.media != null -> if (last.media.contains("\"k\":\"p\"")) tr("عکس", "صورة", "Photo") else if (last.media.contains("\"k\":\"f\"")) tr("فایل", "ملف", "File") else tr("پیام صوتی", "رسالة صوتية", "Voice message")
                else -> last.text.orEmpty()
            }
            Conversation(peer, name, d?.avatar, (if (last.isMine) tr("من: ", "أنا: ", "Me: ") else "") + preview, last.createdAtMs, !last.isMine)
        }.sortedByDescending { it.lastAtMs }

    // ------------------------------------------------------------------ v1.20 messenger: read receipts, profile card, call signals
    /** Set by CallService: a call signal ({y:"cl", op, cid, ...}) from [peer], already decrypted and verified. */
    var callSignal: (suspend (peer: String, plain: JSONObject) -> Unit)? = null

    /** Sends a call signal end-to-end encrypted over the mesh (short life: a call that waits minutes is over). */
    suspend fun sendCallSignal(peer: String, plain: JSONObject): Boolean {
        if (isBlocked(peer)) return false
        if (!hasKey(peer)) { requestKey(peer); return false }
        plain.put("y", "cl").put("n", profile.name)
        sendSealed(peer, plain, "", JSONObject().put("y", "cl").put("dec", true), 2L * 60 * 1000)
        return true
    }

    /** Ids of messages from [peer] that I reported as read, and the ids [peer] reported as read of mine. */
    fun readState(list: List<MeshMessageEntity>, peer: String): Pair<Set<String>, Set<String>> {
        val r = rows(list).filter { it.kind == "read" }
        return r.filter { it.isMine }.flatMap { it.ackedIds }.toSet() to Messaging.readIds(r.filter { !it.isMine }.map { it.senderKey to it.ackedIds }, peer)
    }

    /** The chat is on screen: tell [peer] which of their messages I have now seen (if read receipts are on). */
    suspend fun markRead(peer: String) {
        if (contacts?.readReceipts == false || isBlocked(peer) || !hasKey(peer)) return
        val list = dao.dmRowsNow(peer)
        val (reported, _) = readState(list, peer)
        val received = rows(list).filter { !it.isMine && it.kind == "msg" }.map { it.messageId }
        val ids = Messaging.unreadToReport(received, reported)
        if (ids.isEmpty()) return
        sendSealed(peer, JSONObject().put("y", "rd").put("ids", JSONArray(ids)), "", JSONObject().put("y", "rd").put("dec", true).put("ids", JSONArray(ids)), ACK_TTL_MS)
    }

    /** My username and bio, sent once to each contact (and again when I change them). */
    suspend fun sendProfileCardIfNeeded(peer: String) {
        val c = contacts ?: return
        if (!c.isContact(peer) || !hasKey(peer) || isBlocked(peer)) return
        if (c.cardSentVersion(peer) == c.cardVersion) return
        if (c.myUsername.isBlank() && c.myBio.isBlank()) return
        sendSealed(peer, JSONObject().put("y", "pc").put("u", c.myUsername).put("b", c.myBio).put("n", profile.name), "", JSONObject().put("y", "pc").put("dec", true), KEY_TTL_MS)
        c.markCardSent(peer, c.cardVersion)
    }
}
