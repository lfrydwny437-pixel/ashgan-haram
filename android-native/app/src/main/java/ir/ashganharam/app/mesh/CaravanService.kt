package ir.ashganharam.app.mesh

import ir.ashganharam.app.core.i18n.tr

import android.content.Context
import android.util.Base64
import ir.ashganharam.app.core.Geo
import ir.ashganharam.app.core.caravan.BatchJoin
import ir.ashganharam.app.core.caravan.Family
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
    fun rowsFlow(gid: String) = dao.caravanRows(gid)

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
        scope.launch { autoLocationLoop() }
    }

    // ---------------------------------------------------------------- automatic location sharing (opt-in per caravan)
    private val _autoShare = kotlinx.coroutines.flow.MutableStateFlow(prefs.getStringSet("auto_loc", emptySet())!!.toSet())
    /** Caravans in which I share my position automatically (my own choice, per caravan). */
    val autoShare: kotlinx.coroutines.flow.StateFlow<Set<String>> = _autoShare
    private val _lastAuto = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Long>>(emptyMap())
    /** When my last automatic share went out, per caravan (shown under the switch). */
    val lastAuto: kotlinx.coroutines.flow.StateFlow<Map<String, Long>> = _lastAuto
    private val lastAnswer = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun setAutoShare(gid: String, on: Boolean) {
        _autoShare.value = if (on) _autoShare.value + gid else _autoShare.value - gid
        prefs.edit().putStringSet("auto_loc", _autoShare.value).apply()
        if (on) prefs.edit().remove("auto_t_$gid").apply()   // first share goes out at the next tick
    }

    private fun app() = context.applicationContext as? ir.ashganharam.app.AshganApplication

    private suspend fun autoLocationLoop() {
        while (true) {
            delay(30_000)
            runCatching { autoTick() }.onFailure { android.util.Log.w("AshganCaravan", "auto location", it) }
            runCatching { reannouncePins() }
        }
    }

    private suspend fun autoTick() {
        val gids = _autoShare.value
        if (gids.isEmpty()) return
        val active = dao.caravansNow().filter { it.status == "active" && it.groupId in gids }
        if (active.isEmpty()) return
        val tier = app()?.perf?.tier ?: ir.ashganharam.app.core.perf.Tier.MEDIUM
        val b = ir.ashganharam.app.core.power.Battery.read(context)
        val interval = ir.ashganharam.app.core.power.LocationSharePolicy.intervalMs(tier, b.pct, b.charging, mesh.power.value.lowPower)
        val now = System.currentTimeMillis()
        val due = active.filter { now - prefs.getLong("auto_t_${it.groupId}", 0) >= interval }
        if (due.isEmpty()) return
        val loc = ir.ashganharam.app.core.LocationHelper.current(context, 10_000) ?: return
        for (c in due) {
            val last = prefs.getLong("auto_t_${c.groupId}", 0)
            val plat = prefs.getFloat("auto_lat_${c.groupId}", Float.NaN); val plon = prefs.getFloat("auto_lon_${c.groupId}", Float.NaN)
            val moved = if (plat.isNaN() || plon.isNaN()) null else ir.ashganharam.app.core.Geo.distanceM(plat.toDouble(), plon.toDouble(), loc.latitude, loc.longitude)
            if (!ir.ashganharam.app.core.power.LocationSharePolicy.shouldSend(last, now, interval, moved)) continue
            if (shareLocation(c.groupId, loc.latitude, loc.longitude, ir.ashganharam.app.core.power.LocationSharePolicy.AUTO_TTL_MS)) {
                prefs.edit().putLong("auto_t_${c.groupId}", now).putFloat("auto_lat_${c.groupId}", loc.latitude.toFloat())
                    .putFloat("auto_lon_${c.groupId}", loc.longitude.toFloat()).apply()
                _lastAuto.value = _lastAuto.value + (c.groupId to now)
            }
        }
    }

    /** Leader: asks every member for their position (encrypted). Opted-in members answer automatically. */
    suspend fun requestLocations(gid: String): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (!c.isLeader || keysOf(c)[c.epoch] == null) return false
        sendEncrypted(c, JSONObject().put("y", "lr").put("n", profile.name), ir.ashganharam.app.core.power.LocationSharePolicy.REQUEST_VISIBLE_MS)
        return true
    }

    /** The newest location request from the leader that is still recent, or null. */
    fun pendingRequest(c: CaravanEntity, rows: List<MeshMessageEntity>, now: Long): Long? = rows.filter { m ->
        !m.isMine && m.senderKeyId == c.leaderKeyId && m.extra?.contains("\"lr\"") == true
    }.maxOfOrNull { it.createdAtMs }?.takeIf { now - it in 0..ir.ashganharam.app.core.power.LocationSharePolicy.REQUEST_VISIBLE_MS }

    private suspend fun answerRequest(c: CaravanEntity, requestAt: Long) {
        val now = System.currentTimeMillis()
        if (!ir.ashganharam.app.core.power.LocationSharePolicy.answerRequest(c.groupId in _autoShare.value, lastAnswer[c.groupId] ?: 0L, requestAt, now)) {
            if (c.groupId !in _autoShare.value) ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, tr("مدیر کاروان", "قائد القافلة", "Caravan leader"),
                tr("مدیر کاروان موقعیت شما را خواسته است. برای ارسال، صفحهٔ کاروان را باز کنید.", "طلب قائد القافلة موقعك. افتح صفحة القافلة للإرسال.", "The caravan leader asked for your position. Open the caravan page to send it."), c.groupId, icon = ir.ashganharam.app.R.drawable.ic3d_round_pushpin)
            return
        }
        lastAnswer[c.groupId] = now
        scope.launch {
            val loc = ir.ashganharam.app.core.LocationHelper.current(context, 12_000) ?: return@launch
            shareLocation(c.groupId, loc.latitude, loc.longitude, ir.ashganharam.app.core.power.LocationSharePolicy.AUTO_TTL_MS)
        }
    }

    /** My X25519 key pair is also my private-message identity (one key per phone). */
    internal fun xPrivate(): ByteArray = myX25519Priv()
    fun xPublicB64(): String = b64(myX25519Pub())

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
    suspend fun shareLocation(gid: String, lat: Double, lon: Double, ttlMs: Long = 6L * 60 * 60 * 1000): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (keysOf(c)[c.epoch] == null) return false
        sendEncrypted(c, JSONObject().put("y", "l").put("lat", lat).put("lon", lon).put("n", profile.name), ttlMs)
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

    /**
     * Radar (feature 16): a member's rotating BLE token for a 15-minute slot, HMAC-SHA256(caravan key, "presence|key|slot").
     * Only members (who hold the caravan key) can tell whose token it is; outsiders see a random number every 15 minutes.
     */
    suspend fun presenceToken(gid: String, memberKey: String, slot: Long): Int? {
        val c = dao.caravan(gid) ?: return null
        val key = keysOf(c)[c.epoch] ?: return null
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"))
        val h = mac.doFinal("presence|$memberKey|$slot".toByteArray(Charsets.UTF_8))
        return ((h[0].toInt() and 0xff) shl 24) or ((h[1].toInt() and 0xff) shl 16) or ((h[2].toInt() and 0xff) shl 8) or (h[3].toInt() and 0xff)
    }

    // ------------------------------------------------ §2.9–15: roles, schedule, polls, status (all encrypted in the caravan)
    private val xprefs by lazy { context.getSharedPreferences("caravan_extras", Context.MODE_PRIVATE) }
    private val _extrasVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    /** Bumps whenever stored roles or schedules change (screens recompose on it). */
    val extrasVersion: kotlinx.coroutines.flow.StateFlow<Int> = _extrasVersion

    fun roles(gid: String): Map<String, String> = runCatching { ir.ashganharam.app.core.caravan.Roles.fromJson(JSONObject(xprefs.getString("ro_$gid", "{}")!!).optJSONObject("r")) }.getOrDefault(emptyMap())
    private fun saveRoles(gid: String, r: Map<String, String>, at: Long): Boolean {
        val old = runCatching { JSONObject(xprefs.getString("ro_$gid", "{}")!!).optLong("at") }.getOrDefault(0L)
        if (at < old) return false
        xprefs.edit().putString("ro_$gid", JSONObject().put("at", at).put("r", ir.ashganharam.app.core.caravan.Roles.toJson(r)).toString()).apply(); _extrasVersion.value++
        return true
    }
    fun canManage(c: CaravanEntity, who: String = me) = ir.ashganharam.app.core.caravan.Roles.canManage(who, c.leaderKeyId, roles(c.groupId))

    /** Leader only: assigns roles (deputy / sisters' guide); members store the newest assignment. */
    suspend fun setRoles(gid: String, r: Map<String, String>): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (!c.isLeader || keysOf(c)[c.epoch] == null) return false
        val now = System.currentTimeMillis(); saveRoles(gid, r, now)
        sendEncrypted(c, JSONObject().put("y", "ro").put("d", JSONObject().put("r", ir.ashganharam.app.core.caravan.Roles.toJson(r)).put("at", now)).put("n", profile.name), TTL_MS)
        return true
    }

    fun schedule(gid: String): ir.ashganharam.app.core.caravan.Schedule.Plan? = runCatching {
        val o = JSONObject(xprefs.getString("sch_$gid", null) ?: return null); ir.ashganharam.app.core.caravan.Schedule.fromJson(o.optJSONObject("p"), o.optLong("at"))
    }.getOrNull()
    fun allSchedules(): List<Pair<String, ir.ashganharam.app.core.caravan.Schedule.Plan>> = xprefs.all.keys.filter { it.startsWith("sch_") }.mapNotNull { k -> schedule(k.removePrefix("sch_"))?.let { k.removePrefix("sch_") to it } }
    private fun saveSchedule(gid: String, p: ir.ashganharam.app.core.caravan.Schedule.Plan): Boolean {
        if ((schedule(gid)?.atMs ?: 0L) > p.atMs) return false
        xprefs.edit().putString("sch_$gid", JSONObject().put("at", p.atMs).put("p", ir.ashganharam.app.core.caravan.Schedule.toJson(p)).toString()).apply(); _extrasVersion.value++
        ir.ashganharam.app.service.ScheduleAlarm.schedule(context)
        return true
    }

    /** Leader or deputy: sends the day's plan; every member's phone reminds 10 minutes before each item. */
    suspend fun sendSchedule(gid: String, plan: ir.ashganharam.app.core.caravan.Schedule.Plan): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (!canManage(c) || keysOf(c)[c.epoch] == null) return false
        saveSchedule(gid, plan)
        sendEncrypted(c, JSONObject().put("y", "sch").put("d", ir.ashganharam.app.core.caravan.Schedule.toJson(plan)).put("n", profile.name), TTL_MS)
        return true
    }

    suspend fun createPoll(gid: String, question: String, options: List<String>): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (!canManage(c)) return false
        val poll = ir.ashganharam.app.core.caravan.Polls.Poll(Envelope.newId().take(16), question.trim().take(120), options.map { it.trim().take(60) }.filter { it.isNotBlank() }.take(6), me, System.currentTimeMillis())
        if (!ir.ashganharam.app.core.caravan.Polls.valid(poll) || keysOf(c)[c.epoch] == null) return false
        sendEncrypted(c, JSONObject().put("y", "pl").put("d", JSONObject().put("id", poll.id).put("q", poll.question).put("o", JSONArray(poll.options))).put("n", profile.name), TTL_MS)
        return true
    }
    suspend fun vote(gid: String, pollId: String, option: Int) {
        val c = dao.caravan(gid) ?: return
        sendEncrypted(c, JSONObject().put("y", "pv").put("d", JSONObject().put("id", pollId).put("o", option)).put("n", profile.name), TTL_MS)
    }
    fun polls(rows: List<MeshMessageEntity>): Pair<List<ir.ashganharam.app.core.caravan.Polls.Poll>, List<ir.ashganharam.app.core.caravan.Polls.Vote>> {
        val ps = ctrl(rows, "pl").mapNotNull { (m, d) -> val a = d.optJSONArray("o") ?: return@mapNotNull null
            ir.ashganharam.app.core.caravan.Polls.Poll(d.optString("id"), d.optString("q"), (0 until a.length()).map { a.optString(it) }, m.senderKeyId, m.createdAtMs).takeIf { ir.ashganharam.app.core.caravan.Polls.valid(it) } }
        val vs = ctrl(rows, "pv").map { (m, d) -> ir.ashganharam.app.core.caravan.Polls.Vote(d.optString("id"), m.senderKeyId, d.optInt("o", -1), m.createdAtMs) }
        return ps.sortedByDescending { it.atMs } to vs
    }

    /** One-tap status next to my name; carries today's walked distance when the track has it. */
    suspend fun sendStatus(gid: String, code: String, km: Double?) {
        val c = dao.caravan(gid) ?: return
        if (code !in ir.ashganharam.app.core.caravan.MemberStatus.CODES) return
        val d = JSONObject().put("s", code); km?.let { d.put("km", Math.round(it * 10) / 10.0) }
        sendEncrypted(c, JSONObject().put("y", "st").put("d", d).put("n", profile.name), ir.ashganharam.app.core.caravan.MemberStatus.TTL_MS)
    }
    fun statuses(rows: List<MeshMessageEntity>, now: Long) = ir.ashganharam.app.core.caravan.MemberStatus.latest(ctrl(rows, "st").map { (m, d) ->
        ir.ashganharam.app.core.caravan.MemberStatus.S(m.senderKeyId, d.optString("s"), m.createdAtMs, d.optDouble("km", Double.NaN).takeIf { !it.isNaN() }) }, now)

    /** Decrypted control rows of one type with their payload. */
    fun ctrl(rows: List<MeshMessageEntity>, y: String): List<Pair<MeshMessageEntity, JSONObject>> = rows.mapNotNull { m ->
        val x = m.extra?.takeIf { it.contains("\"$y\"") }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
        if (x.optString("y") != y || !x.optBoolean("dec")) return@mapNotNull null
        x.optJSONObject("d")?.let { m to it }
    }

    // ------------------------------------------------ §2.13 batch join (leader side session, member side request)
    private val _batch = kotlinx.coroutines.flow.MutableStateFlow<BatchJoin.Session?>(null)
    val batch: kotlinx.coroutines.flow.StateFlow<BatchJoin.Session?> = _batch
    fun startBatch(gid: String): BatchJoin.Session { val s = BatchJoin.Session(gid, BatchJoin.newPin(), System.currentTimeMillis() + BatchJoin.WINDOW_MS); _batch.value = s; return s }
    fun stopBatch() { _batch.value = null }
    /** Member: join the caravan of the leader standing next to me, with the 4-digit PIN on the leader's screen. */
    suspend fun requestBatchJoin(pin: String): Boolean = lock.withLock {
        if (!BatchJoin.validPin(pin)) return@withLock false
        val tag = BatchJoin.tag(pin)
        val p = JSONObject().put("tag", tag).put("x", b64(myX25519Pub())).put("p", b64(BatchJoin.proof(pin, myX25519Pub(), me)))
        if (profile.name.isNotBlank()) p.put("n", profile.name)
        val now = System.currentTimeMillis()
        dao.upsertCaravan(CaravanEntity("pending-$tag", tr("در انتظار تأیید مدیر کاروان", "بانتظار موافقة قائد القافلة", "Waiting for the caravan leader"), null, false, "", 0, "", null, tag, "[]", "pending", now, now))
        mesh.publish("caravan-join", p, BatchJoin.WINDOW_MS + 60_000, BatchJoin.HOPS, recipients = listOf("join-$tag"), refId = tag)
        true
    }
    /** Members admitted in the current batch session (their join tag is the session's tag). */
    fun batchJoined(c: CaravanEntity, s: BatchJoin.Session) = members(c).filter { !it.removed && it.joinTag == BatchJoin.tag(s.pin) }

    // ------------------------------------------------ §2.12 family subgroup
    fun families(gid: String): List<Family.Info> = Family.listFrom(xprefs.getString("fam", null)).filter { it.gid == gid }
    private fun saveFamilies(l: List<Family.Info>) { xprefs.edit().putString("fam", Family.listToJson(l)).apply(); _extrasVersion.value++ }
    fun createFamily(gid: String, name: String): Family.Info {
        val sec = Family.newSecret(); val f = Family.Info(gid, Family.fid(sec), name.trim().take(40).ifBlank { tr("خانواده", "العائلة", "Family") }, sec)
        saveFamilies(Family.listFrom(xprefs.getString("fam", null)) + f); return f
    }
    /** Joins a family from its code; I must already be in that caravan. */
    suspend fun joinFamily(code: String): Family.Info? {
        val f = Family.parse(code) ?: return null
        if (dao.caravan(f.gid)?.status != "active") return null
        saveFamilies(Family.listFrom(xprefs.getString("fam", null)).filter { it.fid != f.fid || it.gid != f.gid } + f); return f
    }
    fun leaveFamily(gid: String, fid: String) = saveFamilies(Family.listFrom(xprefs.getString("fam", null)).filter { !(it.gid == gid && it.fid == fid) })

    /** Family message (text or position): sealed with the family key, then wrapped in the caravan's own encryption. */
    suspend fun sendFamily(gid: String, f: Family.Info, d: JSONObject): Boolean {
        val c = dao.caravan(gid) ?: return false
        val ck = keysOf(c)[c.epoch] ?: return false
        val ct = CaravanCrypto.seal(Family.key(ck, f.secretHex), d.put("n", profile.name).toString().toByteArray(), Family.aad(gid, f.fid))
        sendEncrypted(c, JSONObject().put("y", "fm").put("f", f.fid).put("fc", b64(ct)).put("n", profile.name), TTL_MS)
        return true
    }
    private fun openFamily(c: CaravanEntity, ep: Int, f: Family.Info, fc: String): JSONObject? = runCatching {
        val ck = keysOf(c)[ep] ?: return null
        CaravanCrypto.open(Family.key(ck, f.secretHex), unb64(fc), Family.aad(c.groupId, f.fid))?.let { JSONObject(String(it)) }
    }.getOrNull()
    data class FamilyMsg(val id: String, val sender: String, val name: String, val mine: Boolean, val atMs: Long, val text: String?, val lat: Double?, val lon: Double?)
    /** Readable family rows, decrypted lazily (so messages that arrived before I joined the family open too). */
    fun familyMessages(c: CaravanEntity, rows: List<MeshMessageEntity>, f: Family.Info): List<FamilyMsg> = rows.mapNotNull { m ->
        val x = m.extra?.takeIf { it.contains("\"fm\"") }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
        if (x.optString("y") != "fm" || x.optString("f") != f.fid) return@mapNotNull null
        val ep = x.optInt("fe", c.epoch)
        val d = openFamily(c, ep, f, x.optString("fc")) ?: return@mapNotNull null
        FamilyMsg(m.messageId, m.senderKeyId, if (m.isMine) tr("من", "أنا", "Me") else d.optString("n").take(40).ifBlank { m.senderName.ifBlank { m.senderLabel } }, m.isMine, m.createdAtMs,
            d.optString("t").take(1000).takeIf { it.isNotBlank() }, d.optDouble("lat", Double.NaN).takeIf { !it.isNaN() && it in -90.0..90.0 }, d.optDouble("lon", Double.NaN).takeIf { !it.isNaN() && it in -180.0..180.0 })
    }.sortedBy { it.atMs }

    /** Roll call (feature 19): the leader asks; members' phones answer automatically (encrypted, signed). */
    suspend fun startRollCall(gid: String): String? {
        val c = dao.caravan(gid) ?: return null
        if (!canManage(c) || keysOf(c)[c.epoch] == null) return null
        val id = Envelope.newId().take(16)
        sendEncrypted(c, JSONObject().put("y", "rc").put("rc", id).put("n", profile.name), 2L * 60 * 60 * 1000)
        return id
    }

    /** Wellness check (§2 feature 1): the leader asks «are you OK?»; each member answers with one tap. */
    /** [remind]: the members who have not answered the current check; they alone are asked again (same check id). */
    suspend fun startWellness(gid: String, remind: Pair<String, List<String>>? = null): String? {
        val c = dao.caravan(gid) ?: return null
        if (!canManage(c) || keysOf(c)[c.epoch] == null) return null
        val id = remind?.first ?: Envelope.newId().take(16)
        val p = JSONObject().put("y", "wc").put("wc", id).put("n", profile.name)
        remind?.let { p.put("only", JSONArray(it.second)) }
        sendEncrypted(c, p, 6L * 60 * 60 * 1000)
        return id
    }

    suspend fun answerWellness(gid: String, wc: String, ok: Boolean) {
        val c = dao.caravan(gid) ?: return
        sendEncrypted(c, JSONObject().put("y", "wcr").put("wc", wc).put("ok", ok).put("n", profile.name), 6L * 60 * 60 * 1000)
    }

    /** Latest wellness check I started: (id, startedAt, answers by member → (ok, time)). */
    fun wellnessStatus(rows: List<MeshMessageEntity>): Triple<String, Long, Map<String, Pair<Boolean, Long>>>? {
        val start = rows.filter { it.isMine && it.extra?.contains("\"y\":\"wc\"") == true && it.extra?.contains("\"re\":true") != true }.maxByOrNull { it.createdAtMs } ?: return null
        val id = runCatching { JSONObject(start.extra!!).optString("wc") }.getOrNull() ?: return null
        val ans = rows.filter { !it.isMine && it.extra?.contains("\"wcr\"") == true }.mapNotNull { r ->
            runCatching { JSONObject(r.extra!!) }.getOrNull()?.takeIf { it.optString("wc") == id }?.let { r.senderKeyId to (it.optBoolean("ok") to r.createdAtMs) } }
            .groupBy { it.first }.mapValues { (_, l) -> l.maxByOrNull { it.second.second }!!.second }
        return Triple(id, start.createdAtMs, ans)
    }

    /** Latest roll call I started in this caravan: (id, startedAt, replies by member key → time). */
    fun rollCallStatus(rows: List<MeshMessageEntity>): Triple<String, Long, Map<String, Long>>? {
        val start = rows.filter { it.isMine && it.extra?.contains("\"rc\"") == true && it.extra.contains("\"y\":\"rc\"") }.maxByOrNull { it.createdAtMs } ?: return null
        val id = runCatching { JSONObject(start.extra!!).optString("rc") }.getOrNull() ?: return null
        val replies = rows.filter { !it.isMine && it.extra?.contains("\"rcr\"") == true && runCatching { JSONObject(it.extra!!).optString("rc") }.getOrNull() == id }
            .groupBy { it.senderKeyId }.mapValues { (_, l) -> l.minOf { it.createdAtMs } }
        return Triple(id, start.createdAtMs, replies)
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

    /** Backup (feature 38): caravans with their keys in the clear — the caller encrypts the whole file with a password. */
    suspend fun exportBackup(): JSONObject {
        val arr = JSONArray()
        dao.caravansNow().filter { it.status != "pending" }.forEach { c ->
            val keys = JSONObject(); keysOf(c).forEach { (k, v) -> keys.put(k.toString(), b64(v)) }
            arr.put(JSONObject().put("gid", c.groupId).put("name", c.name).put("photo", c.photoB64 ?: "").put("leader", c.isLeader).put("leaderKey", c.leaderKeyId)
                .put("epoch", c.epoch).put("keys", keys).put("code", joinCode(c) ?: "").put("tag", c.codeTag).put("members", c.membersJson)
                .put("status", c.status).put("created", c.createdAtMs))
        }
        return JSONObject().put("caravans", arr).put("x", b64(myX25519Priv()))
    }

    /** Restores caravans (keys re-sealed with THIS phone's Keystore) and the private-message key. Returns caravans restored. */
    suspend fun importBackup(o: JSONObject): Int = lock.withLock {
        o.optString("x").takeIf { it.isNotBlank() }?.let { runCatching { val k = unb64(it); if (k.size == 32) prefs.edit().putString("x_priv", LocalVault.seal(k)).apply() } }
        val arr = o.optJSONArray("caravans") ?: return@withLock 0
        var n = 0
        for (i in 0 until arr.length()) runCatching {
            val c = arr.getJSONObject(i)
            val kj = c.getJSONObject("keys")
            val keys = kj.keys().asSequence().associate { it.toInt() to unb64(kj.getString(it)) }
            val code = c.optString("code")
            val now = System.currentTimeMillis()
            dao.upsertCaravan(CaravanEntity(c.getString("gid"), c.optString("name").take(60), c.optString("photo").takeIf { it.length in 16..16000 }, c.optBoolean("leader"),
                c.getString("leaderKey"), c.optInt("epoch"), sealKeys(keys), if (code.isNotBlank()) LocalVault.seal(code.toByteArray()) else null, c.optString("tag"),
                c.optString("members", "[]"), c.optString("status", "active"), c.optLong("created", now), now))
            n++
        }
        refreshMates()
        n
    }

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
    /** N10: the leader marks a member's phone stolen: removed and a new caravan key goes to everyone else, then a notice in the new epoch. */
    suspend fun markStolen(gid: String, memberKey: String): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (!c.isLeader || memberKey == me) return false
        val name = members(c).firstOrNull { it.key == memberKey }?.name.orEmpty()
        removeMember(gid, memberKey)
        clearStolenReports(gid, memberKey)
        val c2 = dao.caravan(gid) ?: return false
        runCatching { sendEncrypted(c2, JSONObject().put("y", "stl").put("k", memberKey).put("nm", name.take(40)).put("n", profile.name), TTL_MS) }
        return true
    }

    /** N10: any member reports that a member's phone (possibly their own, from a borrowed phone) was stolen; the leader gets a one-tap prompt. */
    suspend fun reportStolen(gid: String, memberKey: String): Boolean {
        val c = dao.caravan(gid) ?: return false
        if (c.isLeader) return markStolen(gid, memberKey)
        return runCatching { sendEncrypted(c, JSONObject().put("y", "stlr").put("k", memberKey).put("n", profile.name), TTL_MS); true }.getOrDefault(false)
    }

    // ---- §2.24 shared caravan pins (persisted on every member's phone; the author re-sends every 12 h)
    fun pins(gid: String) = ir.ashganharam.app.core.caravan.CaravanPins.visible(ir.ashganharam.app.core.caravan.CaravanPins.listFrom(xprefs.getString("pins_$gid", null)))
    private fun savePin(gid: String, p: ir.ashganharam.app.core.caravan.CaravanPins.Pin, c: CaravanEntity) {
        val l = ir.ashganharam.app.core.caravan.CaravanPins.listFrom(xprefs.getString("pins_$gid", null))
        val m = ir.ashganharam.app.core.caravan.CaravanPins.merge(l, p) { canManage(c, it) }
        if (m != l) { xprefs.edit().putString("pins_$gid", ir.ashganharam.app.core.caravan.CaravanPins.listToJson(m)).apply(); _extrasVersion.value++ }
    }
    suspend fun sharePin(gid: String, type: String, label: String, lat: Double, lon: Double, id: String? = null, delete: Boolean = false): Boolean {
        val c = dao.caravan(gid) ?: return false
        val p = ir.ashganharam.app.core.caravan.CaravanPins.Pin(id ?: java.util.UUID.randomUUID().toString().take(16), type, label.take(60), lat, lon, System.currentTimeMillis(), me, delete)
        savePin(gid, p, c)
        return runCatching { sendEncrypted(c, JSONObject().put("y", "pin").put("d", ir.ashganharam.app.core.caravan.CaravanPins.toJson(p)).put("n", profile.name), TTL_MS); true }.getOrDefault(false)
    }
    private suspend fun reannouncePins() {
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("pins_re", 0) < 12L * 60 * 60 * 1000) return
        prefs.edit().putLong("pins_re", now).apply()
        dao.caravansNow().filter { it.status == "active" }.forEach { c ->
            pins(c.groupId).filter { it.by == me }.forEach { p ->
                runCatching { sendEncrypted(c, JSONObject().put("y", "pin").put("d", ir.ashganharam.app.core.caravan.CaravanPins.toJson(p)).put("n", profile.name), TTL_MS) }
            }
        }
    }

    data class StolenReport(val memberKey: String, val by: String, val atMs: Long)
    fun stolenReports(gid: String): List<StolenReport> = runCatching {
        val a = org.json.JSONArray(xprefs.getString("stl_$gid", "[]")); (0 until a.length()).map { a.getJSONObject(it) }.map { StolenReport(it.getString("k"), it.optString("b"), it.optLong("at")) }
    }.getOrDefault(emptyList())
    private fun addStolenReport(gid: String, r: StolenReport) {
        val l = (stolenReports(gid).filterNot { it.memberKey == r.memberKey && it.by == r.by } + r).takeLast(20)
        xprefs.edit().putString("stl_$gid", org.json.JSONArray().also { a -> l.forEach { a.put(JSONObject().put("k", it.memberKey).put("b", it.by).put("at", it.atMs)) } }.toString()).apply(); _extrasVersion.value++
    }
    fun clearStolenReports(gid: String, memberKey: String) {
        val l = stolenReports(gid).filterNot { it.memberKey == memberKey }
        xprefs.edit().putString("stl_$gid", org.json.JSONArray().also { a -> l.forEach { a.put(JSONObject().put("k", it.memberKey).put("b", it.by).put("at", it.atMs)) } }.toString()).apply(); _extrasVersion.value++
    }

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
        bundle.put("m", JSONArray().apply { members(c).filter { !it.removed }.forEach { put(JSONObject().put("k", it.key).put("n", it.name).apply { if (it.xpub.isNotBlank()) put("x", it.xpub) }) } })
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
        // my own control messages keep their ids locally too (roll call / wellness status read them from my row)
        for (k in listOf("rc", "wc")) if (plain.has(k)) extra.put(k, plain.optString(k))
        if (plain.has("ok")) extra.put("ok", plain.optBoolean("ok"))
        if (plain.has("only")) extra.put("re", true)
        plain.optJSONObject("d")?.let { extra.put("d", it) }
        if (plain.has("fc")) extra.put("f", plain.optString("f")).put("fc", plain.optString("fc")).put("fe", c.epoch)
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
                val x = runCatching { unb64(p.getString("x")) }.getOrNull()?.takeIf { it.size == 32 } ?: return@withLock
                val proof = runCatching { unb64(p.getString("p")) }.getOrNull() ?: return@withLock
                val c: CaravanEntity
                if (tag.startsWith("bj")) {
                    // §2.13 batch join: only while my session for this PIN is open; wrong proofs count against it
                    val now = System.currentTimeMillis()
                    val s = _batch.value?.takeIf { BatchJoin.open(it, now) && BatchJoin.tag(it.pin) == tag } ?: return@withLock
                    c = dao.caravan(s.gid)?.takeIf { it.isLeader && it.status == "active" } ?: return@withLock
                    if (members(c).any { it.key == e.senderKeyId && !it.removed }) return@withLock
                    if (!BatchJoin.verify(s.pin, x, e.senderKeyId, proof)) { _batch.value = s.copy(failures = s.failures + 1); return@withLock }
                    _batch.value = s.copy(joined = s.joined + 1)
                } else {
                    c = dao.caravansNow().firstOrNull { it.isLeader && it.codeTag == tag && it.status == "active" } ?: return@withLock
                    val code = joinCode(c) ?: return@withLock
                    if (!CaravanCrypto.verifyJoinProof(code, x, e.senderKeyId, proof)) return@withLock
                }
                val name = p.optString("n").take(40)
                val ms = members(c).filter { it.key != e.senderKeyId } + CaravanMember(e.senderKeyId, name, b64(x), false, tag)
                val updated = c.copy(membersJson = membersJson(ms), updatedAtMs = System.currentTimeMillis())
                dao.upsertCaravan(updated)
                sendKeyBundle(updated, ms.last(), keysOf(updated))
                // tell the group who is in it now (names for the member list)
                sendEncrypted(updated, JSONObject().put("y", "r").put("m", JSONArray().apply {
                    ms.filter { !it.removed }.forEach { put(JSONObject().put("k", it.key).put("n", it.name).apply { if (it.xpub.isNotBlank()) put("x", it.xpub) }) } }), TTL_MS)
                runCatching { mesh.keyLearned?.invoke(e.senderKeyId, b64(x), name, null, e.createdAtMs) }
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
                learnRoster(ma, e.createdAtMs)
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

    /** Roster entries signed (inside the leader's encrypted message) carry members' X25519 keys for private messages. */
    private fun learnRoster(ma: JSONArray, at: Long) {
        for (i in 0 until ma.length()) runCatching {
            val o = ma.getJSONObject(i)
            val k = o.getString("k"); if (k == me) return@runCatching
            mesh.keyLearned?.invoke(k, o.optString("x").takeIf { it.isNotEmpty() }, o.optString("n").take(40), null, at)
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
            "rc", "rcr" -> extra.put("rc", plain.optString("rc").take(32))
            "wc", "wcr" -> { extra.put("wc", plain.optString("wc").take(32)); if (y == "wcr") extra.put("ok", plain.optBoolean("ok")); if (plain.has("only")) extra.put("re", true) }
            "a" -> extra.put("ids", plain.optJSONArray("ids") ?: JSONArray())
            "fm" -> { val f = plain.optString("f").take(32); val fc = plain.optString("fc"); if (f.isBlank() || fc.length !in 16..4000) return false; extra.put("f", f).put("fc", fc).put("fe", ep) }
            "ro", "sch", "pl", "pv", "st", "pin" -> plain.optJSONObject("d")?.takeIf { it.toString().length <= 4000 }?.let { extra.put("d", it) } ?: return false
            "r" -> if (e.senderKeyId == c.leaderKeyId) {
                val ma = plain.optJSONArray("m") ?: JSONArray()
                learnRoster(ma, e.createdAtMs)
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
        if (y == "lr" && e.senderKeyId == c.leaderKeyId && !c.isLeader) answerRequest(c, e.createdAtMs)
        val manager = canManage(c, e.senderKeyId) && e.senderKeyId != me
        val who = plain.optString("n").take(40).ifBlank { e.senderLabel }
        val d = plain.optJSONObject("d")
        if (y == "pin" && d != null) ir.ashganharam.app.core.caravan.CaravanPins.fromJson(d, e.senderKeyId)?.let { savePin(gid, it, c) }
        if (y == "stl" && e.senderKeyId == c.leaderKeyId && e.senderKeyId != me) {
            val k = plain.optString("k")
            ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, who,
                if (k == me) tr("گوشی شما دزدیده‌شده اعلام شد و از کاروان بیرون رفت.", "أُعلن أن هاتفك مسروق وأُخرج من القافلة.", "Your phone was reported stolen and removed from the caravan.")
                else tr("گوشی «", "هاتف «", "The phone of «") + plain.optString("nm").take(40).ifBlank { MeshIdentity.fingerprintOf(k).take(4) } + tr("» دزدیده شد؛ از کاروان بیرون رفت و کلید تازه شد. پیام‌ها دیگر به آن گوشی نمی‌رسد.", "» سُرق؛ أُخرج من القافلة وتجدد المفتاح. لن تصله الرسائل بعد الآن.", "» was stolen; it was removed and the key renewed. Messages no longer reach it."),
                gid, icon = ir.ashganharam.app.R.drawable.ic3d_mobile_phone_off)
        }
        if (y == "stlr" && c.isLeader && e.senderKeyId != me) {
            val k = plain.optString("k")
            if (k.isNotBlank() && members(c).any { it.key == k && !it.removed }) {
                addStolenReport(gid, StolenReport(k, who, e.createdAtMs))
                ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, who,
                    tr("گزارش دزدیده شدن گوشی «", "بلاغ سرقة هاتف «", "Stolen-phone report for «") + (members(c).firstOrNull { it.key == k }?.name?.ifBlank { null } ?: MeshIdentity.fingerprintOf(k).take(4)) + tr("». برای بیرون کردن و تعویض کلید، صفحهٔ کاروان را باز کنید.", "». افتح صفحة القافلة لإخراجه وتجديد المفتاح.", "». Open the caravan page to remove it and renew the key."),
                    gid, icon = ir.ashganharam.app.R.drawable.ic3d_mobile_phone_off)
            }
        }
        if (y == "ro" && e.senderKeyId == c.leaderKeyId && d != null) {
            val r = ir.ashganharam.app.core.caravan.Roles.fromJson(d.optJSONObject("r"))
            if (saveRoles(gid, r, d.optLong("at", e.createdAtMs)) && r[me] == ir.ashganharam.app.core.caravan.Roles.DEPUTY)
                ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, who, tr("شما معاون کاروان شدید.", "أصبحت نائب قائد القافلة.", "You are now the caravan deputy."), gid)
        }
        if (y == "sch" && manager && d != null) ir.ashganharam.app.core.caravan.Schedule.fromJson(d, e.createdAtMs)?.let { p ->
            if (saveSchedule(gid, p)) ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, who, tr("برنامهٔ روزانهٔ کاروان رسید (", "وصل برنامج القافلة (", "Caravan day plan arrived (") + Geo.faDigits("${p.items.size}") + tr(" مورد)", " بنود)", " items)"), gid, icon = ir.ashganharam.app.R.drawable.ic3d_spiral_calendar)
        }
        if (y == "fm" && e.senderKeyId != me) families(gid).firstOrNull { it.fid == plain.optString("f") }?.let { f ->
            openFamily(c, ep, f, plain.optString("fc"))?.let { fd ->
                ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name + " • " + f.name, who, if (fd.has("lat")) tr("موقعیتش را برای خانواده فرستاد", "أرسل موقعه للعائلة", "shared their position with the family") else fd.optString("t").take(200), gid, icon = if (fd.has("lat")) ir.ashganharam.app.R.drawable.ic3d_round_pushpin else ir.ashganharam.app.R.drawable.ic3d_people_hugging)
            }
        }
        if (y == "pl" && d != null && e.senderKeyId != me) ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, who, tr("نظرسنجی: ", "استطلاع: ", "Poll: ") + d.optString("q").take(120), gid, icon = ir.ashganharam.app.R.drawable.ic3d_bar_chart)
        if (y == "st" && d?.optString("s") == "help" && e.senderKeyId != me) ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, who, tr("وضعیت: نیاز به کمک", "الحالة: يحتاج مساعدة", "Status: needs help"), gid, icon = ir.ashganharam.app.R.drawable.ic3d_sos_button)
        if (y == "wc" && manager && System.currentTimeMillis() - e.createdAtMs < 6L * 60 * 60 * 1000 &&
            (plain.optJSONArray("only")?.let { a -> (0 until a.length()).any { a.optString(it) == me } } ?: true))
            ir.ashganharam.app.service.WellnessReceiver.ask(context, gid, c.name, plain.optString("wc").take(32))
        if (y == "wcr" && canManage(c) && e.senderKeyId != me && !plain.optBoolean("ok", true))
            ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, plain.optString("n").take(40).ifBlank { e.senderLabel }, tr("به کمک نیاز دارد", "يحتاج مساعدة", "needs help"), gid, icon = ir.ashganharam.app.R.drawable.ic3d_sos_button)
        if (y == "rc" && manager && System.currentTimeMillis() - e.createdAtMs < 2L * 60 * 60 * 1000) {
            val rc = plain.optString("rc").take(32)
            scope.launch { runCatching { sendEncrypted(c, JSONObject().put("y", "rcr").put("rc", rc).put("n", profile.name), 2L * 60 * 60 * 1000) } }
            ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, plain.optString("n").take(40).ifBlank { tr("مدیر کاروان", "قائد القافلة", "Caravan leader") },
                tr("حضور و غیاب: گوشی شما خودکار «حاضرم» فرستاد.", "تفقّد الحضور: أرسل هاتفك «حاضر» تلقائيًا.", "Roll call: your phone answered «present» automatically."), gid, icon = ir.ashganharam.app.R.drawable.ic3d_check_mark_button)
        }
        if (y == "mp" && plain.has("lat")) ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, plain.optString("n").take(40).ifBlank { e.senderLabel },
            tr("محل قرار کاروان: ", "مكان لقاء القافلة: ", "Caravan meeting point: ") + plain.optString("lb").take(80), gid, icon = ir.ashganharam.app.R.drawable.ic3d_round_pushpin)
        if (y == "t" || media != null) {
            scheduleAcks(gid)
            val shown = if (media == null) plain.optString("t") else (if (y == "p") tr("عکس ", "صورة ", "Photo ") else tr("پیام صوتی ", "رسالة صوتية ", "Voice message ")) + plain.optString("t")
            ir.ashganharam.app.service.Notifications.caravanMessage(context, c.name, plain.optString("n").take(40).ifBlank { e.senderLabel }, shown, gid,
                icon = if (media == null) null else if (y == "p") ir.ashganharam.app.R.drawable.ic3d_camera else ir.ashganharam.app.R.drawable.ic3d_microphone)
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
