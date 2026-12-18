package ir.ashganharam.app.mesh

import ir.ashganharam.app.core.i18n.tr

import android.content.Context
import android.util.Base64
import ir.ashganharam.app.core.LocalVault
import ir.ashganharam.app.core.ProfileStore
import ir.ashganharam.app.core.caravan.CaravanCrypto
import ir.ashganharam.app.core.caravan.CaravanLedger
import ir.ashganharam.app.core.caravan.CaravanRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

data class CaravanMember(val key: String, val name: String, val xpub: String, val removed: Boolean, val joinTag: String = "")

/**
 * Caravan (group) chat on top of the mesh. See CaravanCrypto for the cryptography.
 *
 * Wire kinds (all signed envelopes, relayed by every phone, readable only by members):
 *  - caravan-join   → recipients ["join-<codeTag>"]  {tag, x: memberX25519Pub, p: HMAC proof}
 *  - caravan-key    → recipients [memberSignKey]      {gid, ep, w: key bundle wrapped to the member's X25519 key}
 *  - caravan-remove → recipients [removedSignKey]     {gid, ep}
 *  - caravan-msg    → recipients ["grp-<gid>"]        {gid, ep, c: AES-GCM ciphertext}; plaintext
 *                     {y:"t", t: text, n: name} | {y:"a", ids:[…]} (receipt) | {y:"r", m:[members]} (roster)
 * TTL 24 h (the envelope maximum); hop limit 10.
 */
class CaravanService(private val context: Context, private val mesh: MeshManager, private val profile: ProfileStore) {
    private val dao = mesh.dao
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private val prefs = context.getSharedPreferences("ashgan_caravan", Context.MODE_PRIVATE)
    private var ackJob: Job? = null
    val caravans by lazy { dao.caravans() }

    companion object {
        const val TTL_MS = 23L * 60 * 60 * 1000
        const val ACK_TTL_MS = 6L * 60 * 60 * 1000
        const val HOPS = 10
        fun groupRecipient(gid: String) = "grp-$gid"
    }

    init {
        mesh.caravanHandler = { e, p -> onIncoming(e, p) }
        mesh.caravanSos = { sid, text, lat, lon -> sendSos(sid, text, lat, lon) }
        mesh.isCaravanMember = { gid -> gid in memberGids }
        mesh.media?.keyFor = { gid, ep -> dao.caravan(gid)?.takeIf { it.status == "active" }?.let { keysOf(it)[ep] } }
        scope.launch { refreshMates() }
    }

    /** Signing keys of everyone in my active caravans (their SOS always alerts me, at any distance). */
    @Volatile var mateKeys: Set<String> = emptySet(); private set
    /** Caravans this phone is an active member of (their media is relayed without the non-member hop limit). */
    @Volatile var memberGids: Set<String> = emptySet(); private set
    private suspend fun refreshMates() {
        memberGids = dao.caravansNow().filter { it.status == "active" }.map { it.groupId }.toSet()
        mateKeys = dao.caravansNow().filter { it.status == "active" }.flatMap { c -> members(c).filter { !it.removed }.map { it.key } + c.leaderKeyId }.toSet() - me
    }

    data class MemberLocation(val groupId: String, val caravanName: String, val key: String, val name: String, val lat: Double, val lon: Double, val atMs: Long)

    /** Shares my current position with one caravan (encrypted; members see it on the map under "caravan members"). */
    suspend fun shareLocation(gid: String, lat: Double, lon: Double): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (keysOf(c)[c.epoch] == null) return false
        sendEncrypted(c, JSONObject().put("y", "l").put("lat", lat).put("lon", lon).put("n", profile.name), 6L * 60 * 60 * 1000)
        return true
    }

    /** Latest shared position of every member of my caravans (location shares and caravan SOS). */
    suspend fun memberLocations(): List<MemberLocation> {
        val cs = dao.caravansNow().associateBy { it.groupId }
        return dao.caravanLocationRowsNow().mapNotNull { m ->
            val x = m.extra?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
            if (!x.has("lat") || x.optString("y") == "mp") return@mapNotNull null
            val c = cs[m.refId] ?: return@mapNotNull null
            MemberLocation(c.groupId, c.name, m.senderKeyId, if (m.isMine) profile.name.ifBlank { tr("من", "أنا", "Me") } else m.senderName.ifBlank { m.senderLabel },
                x.getDouble("lat"), x.getDouble("lon"), m.createdAtMs)
        }.groupBy { it.groupId + it.key }.map { (_, l) -> l.maxByOrNull { it.atMs }!! }
    }

    data class MeetingPoint(val lat: Double, val lon: Double, val label: String, val setBy: String, val atMs: Long, val mine: Boolean)

    /** Sets the caravan's meeting point ("محل قرار"), encrypted to members; the newest one wins. */
    suspend fun setMeetingPoint(gid: String, lat: Double, lon: Double, label: String): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (keysOf(c)[c.epoch] == null) return false
        sendEncrypted(c, JSONObject().put("y", "mp").put("lat", lat).put("lon", lon).put("lb", label.trim().take(80)).put("n", profile.name), TTL_MS)
        return true
    }

    /** The newest meeting point of a caravan (from any member), or null. */
    fun meetingPoint(rows: List<MeshMessageEntity>): MeetingPoint? = rows.mapNotNull { m ->
        val x = m.extra?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
        if (x.optString("y") != "mp" || !x.has("lat")) return@mapNotNull null
        MeetingPoint(x.getDouble("lat"), x.getDouble("lon"), x.optString("lb"), if (m.isMine) tr("من", "أنا", "Me") else m.senderName.ifBlank { m.senderLabel }, m.createdAtMs, m.isMine)
    }.maxByOrNull { it.atMs }

    /** SOS to every active caravan of mine, encrypted, with the SAME sosId as the public request (caravan first). */
    suspend fun sendSos(sid: String, text: String, lat: Double?, lon: Double?) {
        dao.caravansNow().filter { it.status == "active" }.forEach { c ->
            val p = JSONObject().put("y", "s").put("sid", sid).put("t", text.take(1000)).put("n", profile.name)
            if (lat != null && lon != null) p.put("lat", lat).put("lon", lon)
            runCatching { sendEncrypted(c, p, MeshManager.SOS_TTL_MS) }
        }
    }

    // ---------------------------------------------------------------- identity (X25519, sealed in Keystore)
    private fun myX25519Priv(): ByteArray {
        prefs.getString("x_priv", null)?.let { s -> LocalVault.open(s)?.let { return it } }
        val kp = CaravanCrypto.newX25519()
        prefs.edit().putString("x_priv", LocalVault.seal(kp.privateKey)).apply()
        return kp.privateKey
    }
    private fun myX25519Pub(): ByteArray = CaravanCrypto.publicFromPrivate(myX25519Priv())
    private val me get() = MeshIdentity.senderKeyId

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    private fun keysOf(c: CaravanEntity): Map<Int, ByteArray> {
        if (c.keysSealed.isBlank()) return emptyMap()
        val j = JSONObject(String(LocalVault.open(c.keysSealed) ?: return emptyMap()))
        return j.keys().asSequence().associate { it.toInt() to unb64(j.getString(it)) }
    }
    private fun sealKeys(m: Map<Int, ByteArray>): String {
        val j = JSONObject(); m.forEach { (k, v) -> j.put(k.toString(), b64(v)) }
        return LocalVault.seal(j.toString().toByteArray())
    }
    fun members(c: CaravanEntity): List<CaravanMember> = runCatching {
        val a = JSONArray(c.membersJson)
        (0 until a.length()).map { a.getJSONObject(it).let { o -> CaravanMember(o.getString("k"), o.optString("n"), o.optString("x"), o.optBoolean("r")) } }
    }.getOrDefault(emptyList())
    private fun membersJson(list: List<CaravanMember>) = JSONArray().apply {
        list.forEach { put(JSONObject().put("k", it.key).put("n", it.name).put("x", it.xpub).put("r", it.removed)) }
    }.toString()
    fun joinCode(c: CaravanEntity): String? = c.joinCodeSealed?.let { LocalVault.open(it)?.let(::String) }

    // ---------------------------------------------------------------- leader: create / remove
    suspend fun create(name: String, photoB64: String?): CaravanEntity = lock.withLock {
        val gid = b64url(CaravanCrypto.randomBytes(16))
        val code = CaravanCrypto.newJoinCode()
        val now = System.currentTimeMillis()
        val c = CaravanEntity(gid, name.trim().take(60), photoB64, true, me, 1, sealKeys(mapOf(1 to CaravanCrypto.newGroupKey())),
            LocalVault.seal(code.toByteArray()), CaravanCrypto.codeTag(code),
            membersJson(listOf(CaravanMember(me, profile.name, b64(myX25519Pub()), false))), "active", now, now)
        dao.upsertCaravan(c); refreshMates(); c
    }

    /** Removes a member: new epoch key and new join code; the key goes only to the members who stay. */
    suspend fun removeMember(gid: String, memberKey: String) = lock.withLock {
        val c = dao.caravan(gid) ?: return@withLock
        if (!c.isLeader || memberKey == me) return@withLock
        val ms = members(c).map { if (it.key == memberKey) it.copy(removed = true) else it }
        val ep = c.epoch + 1
        val keys = keysOf(c) + (ep to CaravanCrypto.newGroupKey())
        val code = CaravanCrypto.newJoinCode()
        val updated = c.copy(epoch = ep, keysSealed = sealKeys(keys), joinCodeSealed = LocalVault.seal(code.toByteArray()),
            codeTag = CaravanCrypto.codeTag(code), membersJson = membersJson(ms), updatedAtMs = System.currentTimeMillis())
        dao.upsertCaravan(updated)
        ms.filter { !it.removed && it.key != me }.forEach { sendKeyBundle(updated, it, keys) }
        mesh.publish("caravan-remove", JSONObject().put("gid", gid).put("ep", ep), TTL_MS, HOPS, recipients = listOf(memberKey), refId = gid)
    }

    private suspend fun sendKeyBundle(c: CaravanEntity, m: CaravanMember, keys: Map<Int, ByteArray>) {
        val bundle = JSONObject().put("gid", c.groupId).put("name", c.name).put("ep", c.epoch).put("leader", c.leaderKeyId)
            .put("tag", m.joinTag)
        c.photoB64?.let { bundle.put("photo", it) }
        val k = JSONObject(); keys.forEach { (e, v) -> k.put(e.toString(), b64(v)) }
        bundle.put("keys", k)
        bundle.put("m", JSONArray().apply { members(c).filter { !it.removed }.forEach { put(JSONObject().put("k", it.key).put("n", it.name)) } })
        val wrapped = CaravanCrypto.wrapTo(unb64(m.xpub), bundle.toString().toByteArray(), "${c.groupId}|${m.key}")
        mesh.publish("caravan-key", JSONObject().put("gid", c.groupId).put("ep", c.epoch).put("w", b64(wrapped)), TTL_MS, HOPS,
            recipients = listOf(m.key), refId = c.groupId)
    }

    // ---------------------------------------------------------------- member: join
    /** Sends a join request; it waits in the queue until a path to the leader's phone appears. */
    suspend fun requestJoin(code: String): Boolean = lock.withLock {
        val norm = CaravanCrypto.normalizeCode(code)
        if (norm.length != 10) return@withLock false
        val tag = CaravanCrypto.codeTag(norm)
        val proof = CaravanCrypto.joinProof(norm, myX25519Pub(), me)
        val p = JSONObject().put("tag", tag).put("x", b64(myX25519Pub())).put("p", b64(proof))
        if (profile.name.isNotBlank()) p.put("n", profile.name)
        val now = System.currentTimeMillis()
        if (dao.caravansNow().none { it.codeTag == tag }) {
            dao.upsertCaravan(CaravanEntity("pending-$tag", tr("در انتظار تأیید مدیر کاروان", "بانتظار موافقة قائد القافلة", "Waiting for the caravan leader"), null, false, "", 0, "", null, tag, "[]", "pending", now, now))
        }
        mesh.publish("caravan-join", p, TTL_MS, HOPS, recipients = listOf("join-$tag"), refId = tag)
        true
    }

    // ---------------------------------------------------------------- messages
    suspend fun sendText(gid: String, text: String): Boolean {
        val c = dao.caravan(gid) ?: return false
        val key = keysOf(c)[c.epoch] ?: return false
        val id = Envelope.newId()
        val plain = JSONObject().put("y", "t").put("t", text.take(1000)).put("n", profile.name)
        val ct = CaravanCrypto.seal(key, plain.toString().toByteArray(), CaravanCrypto.messageAad(gid, c.epoch, id))
        mesh.publish("caravan-msg", JSONObject().put("gid", gid).put("ep", c.epoch).put("c", b64(ct)), TTL_MS, HOPS,
            recipients = listOf(groupRecipient(gid)), refId = gid, body = text.take(1000), id = id,
            extra = JSONObject().put("y", "t").put("dec", true).toString())
        return true
    }

    /**
     * Photo or voice to the caravan: the encrypted message carries the media description (and the small photo preview),
     * then the file follows as encrypted chunks. Both wait in the queue like text and resume when paths appear.
     */
    suspend fun sendMedia(gid: String, meta: ir.ashganharam.app.core.media.MediaMeta, data: ByteArray, caption: String): Boolean {
        val c = dao.caravan(gid) ?: return false
        val key = keysOf(c)[c.epoch] ?: return false
        val store = mesh.media ?: return false
        val id = Envelope.newId()
        val plain = JSONObject().put("y", meta.kind.wire).put("t", caption.take(500)).put("n", profile.name).put("m", meta.toJson())
        val ct = CaravanCrypto.seal(key, plain.toString().toByteArray(), CaravanCrypto.messageAad(gid, c.epoch, id))
        mesh.publish("caravan-msg", JSONObject().put("gid", gid).put("ep", c.epoch).put("c", b64(ct)), TTL_MS, HOPS,
            recipients = listOf(groupRecipient(gid)), refId = gid, body = caption.take(500), id = id,
            extra = JSONObject().put("y", meta.kind.wire).put("dec", true).put("m", meta.toJson()).put("ep", c.epoch).toString())
        store.sendChunks(meta, data, gid, c.epoch, key, TTL_MS, ir.ashganharam.app.core.media.MediaPolicy.CARAVAN_MEDIA_HOPS, listOf(groupRecipient(gid)))
        return true
    }

    private suspend fun sendEncrypted(c: CaravanEntity, plain: JSONObject, ttl: Long) {
        val key = keysOf(c)[c.epoch] ?: return
        val id = Envelope.newId()
        val ct = CaravanCrypto.seal(key, plain.toString().toByteArray(), CaravanCrypto.messageAad(c.groupId, c.epoch, id))
        val extra = JSONObject().put("y", plain.getString("y")).put("dec", true)
        plain.optJSONArray("ids")?.let { extra.put("ids", it) }
        if (plain.has("lat") && plain.has("lon")) extra.put("lat", plain.getDouble("lat")).put("lon", plain.getDouble("lon"))
        if (plain.has("lb")) extra.put("lb", plain.optString("lb"))
        mesh.publish("caravan-msg", JSONObject().put("gid", c.groupId).put("ep", c.epoch).put("c", b64(ct)), ttl, HOPS,
            recipients = listOf(groupRecipient(c.groupId)), refId = c.groupId, id = id, extra = extra.toString())
    }

    /** Batches receipts for messages read from others: one small encrypted "ack" a few seconds later. */
    private fun scheduleAcks(gid: String) {
        ackJob?.cancel()
        ackJob = scope.launch {
            delay(3000)
            val c = dao.caravan(gid) ?: return@launch
            val pending = CaravanLedger.pendingAcks(rows(dao.caravanRowsNow(gid)), gid, me)
            if (pending.isEmpty()) return@launch
            sendEncrypted(c, JSONObject().put("y", "a").put("ids", JSONArray(pending.take(100))), ACK_TTL_MS)
        }
    }

    fun rows(list: List<MeshMessageEntity>): List<CaravanRow> = list.mapNotNull { m ->
        val x = m.extra?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
        if (!x.optBoolean("dec")) return@mapNotNull null
        val y = x.optString("y")
        val ids = x.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        val media = if (y == "p" || y == "v") x.optJSONObject("m")?.let { JSONObject().put("m", it).put("_g", m.refId ?: "").put("_ep", x.optInt("ep")).toString() } else null
        CaravanRow(m.messageId, m.refId ?: "", m.senderKeyId, m.isMine, m.createdAtMs, m.handedToPeers,
            if (y == "a") "ack" else if (y == "t" || media != null) "msg" else if (y == "s") "sos" else "other", ids,
            if (y == "t" || y == "s" || media != null) m.body else null,
            m.senderName.ifBlank { m.senderLabel }, media)
    }

    // ---------------------------------------------------------------- incoming
    private suspend fun onIncoming(e: MeshMessageEntity, p: JSONObject) = lock.withLock {
        when (e.kind) {
            "caravan-join" -> {
                val tag = p.optString("tag")
                val c = dao.caravansNow().firstOrNull { it.isLeader && it.codeTag == tag && it.status == "active" } ?: return@withLock
                val code = joinCode(c) ?: return@withLock
                val x = runCatching { unb64(p.getString("x")) }.getOrNull()?.takeIf { it.size == 32 } ?: return@withLock
                val proof = runCatching { unb64(p.getString("p")) }.getOrNull() ?: return@withLock
                if (!CaravanCrypto.verifyJoinProof(code, x, e.senderKeyId, proof)) return@withLock
                val name = p.optString("n").take(40)
                val ms = members(c).filter { it.key != e.senderKeyId } + CaravanMember(e.senderKeyId, name, b64(x), false, tag)
                val updated = c.copy(membersJson = membersJson(ms), updatedAtMs = System.currentTimeMillis())
                dao.upsertCaravan(updated)
                sendKeyBundle(updated, ms.last(), keysOf(updated))
                // tell the group who is in it now (names for the member list)
                sendEncrypted(updated, JSONObject().put("y", "r").put("m", JSONArray().apply {
                    ms.filter { !it.removed }.forEach { put(JSONObject().put("k", it.key).put("n", it.name)) } }), TTL_MS)
            }
            "caravan-key" -> {
                val env = JSONObject(e.envelopeJson)
                if (!env.getJSONArray("recipientKeyIds").toString().contains(me)) return@withLock
                val gid = p.optString("gid")
                val wrapped = runCatching { unb64(p.getString("w")) }.getOrNull() ?: return@withLock
                val bundle = CaravanCrypto.unwrap(myX25519Priv(), wrapped, "$gid|$me")?.let { JSONObject(String(it)) } ?: return@withLock
                if (bundle.optString("gid") != gid || bundle.optString("leader") != e.senderKeyId) return@withLock
                val existing = dao.caravan(gid)
                if (existing != null && existing.leaderKeyId != e.senderKeyId) return@withLock
                val ep = bundle.getInt("ep")
                if (existing != null && existing.epoch > ep) return@withLock
                val kj = bundle.getJSONObject("keys")
                val keys = (existing?.let { keysOf(it) } ?: emptyMap()) + kj.keys().asSequence().associate { it.toInt() to unb64(kj.getString(it)) }
                val ma = bundle.optJSONArray("m") ?: JSONArray()
                val ms = (0 until ma.length()).map { ma.getJSONObject(it).let { o -> CaravanMember(o.getString("k"), o.optString("n"), "", false) } }
                val now = System.currentTimeMillis()
                // drop the matching pending placeholder
                val tag = bundle.optString("tag")
                if (tag.isNotBlank()) dao.deleteCaravan("pending-$tag")
                dao.upsertCaravan(CaravanEntity(gid, bundle.optString("name").take(60), bundle.optString("photo").takeIf { it.length in 16..16000 },
                    false, e.senderKeyId, ep, sealKeys(keys), null, existing?.codeTag ?: tag, membersJson(ms), "active",
                    existing?.createdAtMs ?: now, now))
                refreshMates()
                decryptPending(gid)
            }
            "caravan-remove" -> {
                val env = JSONObject(e.envelopeJson)
                if (!env.getJSONArray("recipientKeyIds").toString().contains(me)) return@withLock
                val c = dao.caravan(p.optString("gid")) ?: return@withLock
                if (c.leaderKeyId == e.senderKeyId) dao.upsertCaravan(c.copy(status = "removed", updatedAtMs = System.currentTimeMillis()))
            }
            "caravan-msg" -> { tryDecrypt(e, p) }
        }
    }

    private suspend fun tryDecrypt(e: MeshMessageEntity, p: JSONObject): Boolean {
        val gid = p.optString("gid")
        val c = dao.caravan(gid) ?: return false
        val ep = p.optInt("ep")
        val key = keysOf(c)[ep] ?: return false
        val ct = runCatching { unb64(p.getString("c")) }.getOrNull() ?: return false
        val plain = CaravanCrypto.open(key, ct, CaravanCrypto.messageAad(gid, ep, e.messageId))?.let { JSONObject(String(it)) } ?: return false
        val y = plain.optString("y")
        val extra = JSONObject().put("y", y).put("dec", true)
        val media = if (y == "p" || y == "v") ir.ashganharam.app.core.media.MediaMeta.parse(plain.optJSONObject("m")) else null
        if ((y == "p" || y == "v") && media == null) return false   // malformed or over the limits: ignored
        media?.let { extra.put("m", it.toJson()).put("ep", ep) }
        when (y) {
            "a" -> extra.put("ids", plain.optJSONArray("ids") ?: JSONArray())
            "r" -> if (e.senderKeyId == c.leaderKeyId) {
                val ma = plain.optJSONArray("m") ?: JSONArray()
                val known = members(c).associateBy { it.key }
                val ms = (0 until ma.length()).map { ma.getJSONObject(it).let { o -> known[o.getString("k")]?.copy(name = o.optString("n")) ?: CaravanMember(o.getString("k"), o.optString("n"), "", false) } }
                if (!c.isLeader) dao.upsertCaravan(c.copy(membersJson = membersJson(ms), updatedAtMs = System.currentTimeMillis()))
            }
        }
        dao.setDecrypted(e.messageId, if (y == "t" || y == "s" || media != null) plain.optString("t").take(1000) else "", plain.optString("n").take(40), null, extra.toString())
        if (media != null) runCatching { mesh.media?.expect(media, gid, ep) }
        if ((y == "l" || y == "s" || y == "mp") && plain.has("lat") && plain.has("lon")) {
            val la = plain.optDouble("lat"); val lo = plain.optDouble("lon")
            if (y == "mp") extra.put("lb", plain.optString("lb").take(80))
            if (la in -90.0..90.0 && lo in -180.0..180.0) { extra.put("lat", la).put("lon", lo); dao.setDecrypted(e.messageId, if (y == "s") plain.optString("t").take(1000) else "", plain.optString("n").take(40), null, extra.toString()) }
        }
        if (y == "s") {
            val sid = plain.optString("sid")
            if (sid.length in 16..128) {
                extra.put("sid", sid)
                val la = plain.optDouble("lat", Double.NaN).takeIf { !it.isNaN() && it in -90.0..90.0 }
                val lo = plain.optDouble("lon", Double.NaN).takeIf { !it.isNaN() && it in -180.0..180.0 }
                mesh.storeCaravanSos(e, sid, plain.optString("t"), plain.optString("n"), la, lo)
            }
        }
        refreshMates()
        if (y == "mp" && plain.has("lat")) ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, plain.optString("n").take(40).ifBlank { e.senderLabel },
            tr("📍 محل قرار کاروان: ", "📍 مكان لقاء القافلة: ", "📍 Caravan meeting point: ") + plain.optString("lb").take(80), gid)
        if (y == "t" || media != null) {
            scheduleAcks(gid)
            val shown = if (media == null) plain.optString("t") else (if (y == "p") tr("📷 عکس ", "📷 صورة ", "📷 Photo ") else tr("🎤 پیام صوتی ", "🎤 رسالة صوتية ", "🎤 Voice message ")) + plain.optString("t")
            ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, plain.optString("n").take(40).ifBlank { e.senderLabel }, shown, gid)
        }
        return true
    }

    /** Messages that arrived before the key did are decrypted as soon as the key bundle arrives. */
    private suspend fun decryptPending(gid: String) {
        dao.caravanRowsNow(gid).filter { it.extra == null && !it.isMine }.forEach { m ->
            val env = runCatching { Envelope.parseAndVerify(m.envelopeJson, System.currentTimeMillis()) }.getOrNull() ?: return@forEach
            val p = runCatching { JSONObject(String(env.payloadBytes())) }.getOrNull() ?: return@forEach
            tryDecrypt(m, p)
        }
    }

    suspend fun leave(gid: String) = lock.withLock { dao.deleteCaravan(gid) }

    private fun b64url(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}
