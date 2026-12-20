package ir.ashganharam.app.mesh

import android.content.Context
import ir.ashganharam.app.core.i18n.tr
import ir.ashganharam.app.core.services.Confirm
import ir.ashganharam.app.core.services.Housing
import ir.ashganharam.app.core.services.MawkibStatus
import ir.ashganharam.app.core.services.Queue
import ir.ashganharam.app.core.services.Rating
import ir.ashganharam.app.core.services.Spot
import ir.ashganharam.app.core.services.VolunteerNeed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * Roadmap §2.25–2.31 (v1.17): mawkib & service boards on the offline mesh. Rules live in core/services/ServiceBoards.kt;
 * this class publishes, re-announces (ratings for 7 days, my open queues) and runs the owner side of digital queues.
 */
class ServiceBoardService(private val context: Context, private val mesh: MeshManager) {
    private val dao = mesh.dao
    private val prefs = context.getSharedPreferences("service_boards", Context.MODE_PRIVATE)
    private val lock = Mutex()
    private val alerted = HashSet<String>()

    fun flow(kind: String, now: Long = System.currentTimeMillis()): Flow<List<MeshMessageEntity>> = dao.byKind(kind, now - 1)

    /** My open (or recently closed) queues as their owner, by [Queue.key]. */
    private val _myQueues = MutableStateFlow(loadQueues())
    val myQueues: StateFlow<Map<String, Queue.Q>> = _myQueues

    val myTag: String get() = Queue.tagOf(MeshIdentity.fingerprintOf(MeshIdentity.senderKeyId))

    init {
        val prevBoard = mesh.boardHandler
        mesh.boardHandler = { e, p -> prevBoard?.invoke(e, p); onBoard(e, p) }
        val prevSync = mesh.extraSync
        mesh.extraSync = { prevSync?.invoke(); runCatching { reannounce() } }
    }

    private suspend fun onBoard(e: MeshMessageEntity, p: JSONObject) {
        when (e.kind) {
            MeshManager.MK_TICKET -> if (!e.isMine) lock.withLock {
                val key = Queue.key(p.optString("mid"), p.optString("svc"))
                val q = _myQueues.value[key] ?: return@withLock
                val next = Queue.issue(q, Queue.tagOf(MeshIdentity.fingerprintOf(e.senderKeyId)))
                if (next != q) saveAndSend(next)
            }
            MeshManager.MK_QUEUE -> if (!e.isMine) {
                val q = Queue.parse(p, e.senderKeyId, e.createdAtMs) ?: return
                val mine = Queue.myNumber(q, myTag)
                val a = Queue.alert(mine, q.serving)
                if (a != Queue.Alert.NONE && alerted.add("${Queue.key(q.mid, q.svc)}:$mine:$a")) {
                    val name = dao.mawkib(q.mid)?.name ?: tr("موکب", "موكب", "Mawkib")
                    ir.ashganharam.app.service.HealthWatch.notify(context, 6300 + (Queue.key(q.mid, q.svc).hashCode() and 0xff),
                        if (a == Queue.Alert.NOW) tr("نوبت شماست", "حان دورك", "It's your turn") else tr("نوبت شما نزدیک است", "اقترب دورك", "Your turn is close"),
                        name + " • " + queueServiceLabel(q.svc) + " • " + tr("شمارهٔ شما ", "رقمك ", "your number ") + ir.ashganharam.app.core.Geo.faDigits("$mine") +
                            tr(" • الان: ", " • الآن: ", " • now: ") + ir.ashganharam.app.core.Geo.faDigits("${q.serving}"), "mawkib:${q.mid}")
                }
            }
            MeshManager.VOLUNTEER -> if (!e.isMine && createdRecently(e) && near(e.lat, e.lon, 5_000.0)) {
                val app = context.applicationContext as? ir.ashganharam.app.AshganApplication
                val volunteer = app != null && (app.settings.isOn(ir.ashganharam.app.core.Keys.MEDIC_ROLE, false) || app.care.helperRole)
                if (volunteer) ir.ashganharam.app.service.HealthWatch.notify(context, 6400 + (e.messageId.hashCode() and 0xff),
                    tr("موکب به داوطلب نیاز دارد", "موكب يحتاج متطوعين", "A mawkib needs volunteers"), p.optString("ti"), "services")
            }
        }
    }

    private fun createdRecently(e: MeshMessageEntity) = System.currentTimeMillis() - e.createdAtMs < 60 * 60_000L

    private fun near(lat: Double?, lon: Double?, m: Double): Boolean {
        val me = ir.ashganharam.app.core.LocationHelper.lastKnown(context) ?: return true
        return lat == null || lon == null || ir.ashganharam.app.core.Geo.distanceM(me.latitude, me.longitude, lat, lon) < m
    }

    // ------------------------------------------------------------------ §2.25 mawkib status (owner only)
    suspend fun postStatus(m: MawkibEntity, beds: String, food: Boolean, charging: Boolean, shower: Boolean, note: String) {
        val p = MawkibStatus.payload(m.id, beds, food, charging, shower, note)
        mesh.publish(MeshManager.MK_STATUS, p, MawkibStatus.TTL_MS, 6, refId = m.id, body = note.take(120), lat = m.lat, lon = m.lon, extra = p.toString())
    }

    fun statuses(rows: List<MeshMessageEntity>): List<MawkibStatus.S> =
        rows.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { MawkibStatus.parse(it, r.senderKeyId, r.createdAtMs) } }

    // ------------------------------------------------------------------ §2.26 ratings (re-signed for 7 days)
    suspend fun rate(m: MawkibEntity, stars: Int, note: String) {
        val now = System.currentTimeMillis()
        val first = prefs.getLong("rate0_${m.id}", 0).takeIf { it > 0 && now - it < Rating.KEEP_MS } ?: now
        prefs.edit().putLong("rate0_${m.id}", first).putInt("rateS_${m.id}", stars.coerceIn(1, 5)).putString("rateN_${m.id}", note.take(200)).putLong("rateT_${m.id}", now).apply()
        sendRating(m.id, stars, note, first)
    }

    private suspend fun sendRating(mid: String, stars: Int, note: String, first: Long) {
        val p = Rating.payload(mid, stars, note, first)
        mesh.publish(MeshManager.MK_RATE, mesh.identityPayload(p), Rating.TTL_MS, 6, refId = mid, body = note.take(200), extra = p.toString())
    }

    fun myRating(mid: String): Pair<Int, String>? = prefs.getInt("rateS_$mid", 0).takeIf { it in 1..5 }?.let { it to (prefs.getString("rateN_$mid", "") ?: "") }

    fun ratings(rows: List<MeshMessageEntity>): List<Rating.R> =
        rows.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { Rating.parse(it, r.senderKeyId, r.createdAtMs) } }

    // ------------------------------------------------------------------ §2.27 host homes
    suspend fun postHousing(type: String, forWho: String, beds: Int, area: String, note: String, hours: Int, lat: Double?, lon: Double?) {
        val until = System.currentTimeMillis() + hours.coerceIn(1, 24) * 3600_000L
        val p = Housing.payload(type, forWho, beds, area, note, until, lat, lon)
        mesh.publish(MeshManager.HOUSING, mesh.identityPayload(p), (until - System.currentTimeMillis()).coerceAtMost(Housing.MAX_MS), 6, body = area.take(80), lat = lat, lon = lon, extra = p.toString())
    }

    // ------------------------------------------------------------------ §2.28 / §2.29 spots and «still here?»
    suspend fun postSpot(type: String, note: String, lat: Double, lon: Double) {
        val p = Spot.payload(type, note, lat, lon)
        mesh.publish(MeshManager.SPOT, mesh.identityPayload(p), Spot.TTL_MS, 6, body = note.take(160), lat = lat, lon = lon, extra = p.toString())
    }

    suspend fun confirm(target: String, up: Boolean) {
        val p = JSONObject().put("rid", target).put("up", up)
        mesh.publish(MeshManager.CONFIRM, p, Confirm.TTL_MS, 6, refId = target, extra = p.toString())
    }

    fun votes(rows: List<MeshMessageEntity>): List<Confirm.V> =
        rows.mapNotNull { r -> r.refId?.let { t -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { Confirm.V(t, r.senderKeyId, it.optBoolean("up"), r.createdAtMs) } } }

    // ------------------------------------------------------------------ §2.30 digital queue
    suspend fun openQueue(m: MawkibEntity, svc: String) = lock.withLock {
        val key = Queue.key(m.id, svc)
        val old = _myQueues.value[key]
        val q = if (old != null && old.issued.isNotEmpty()) old.copy(open = true, atMs = System.currentTimeMillis())
            else Queue.Q(m.id, svc, true, 0, 1, emptyList(), System.currentTimeMillis(), MeshIdentity.senderKeyId)
        saveAndSend(q)
    }

    suspend fun advance(key: String) = lock.withLock { _myQueues.value[key]?.let { q -> Queue.advance(q).takeIf { it != q }?.let { saveAndSend(it) } } }

    suspend fun closeQueue(key: String) = lock.withLock { _myQueues.value[key]?.let { saveAndSend(it.copy(open = false)) } }

    /** Start over at number 1 (e.g. next day). */
    suspend fun resetQueue(key: String) = lock.withLock { _myQueues.value[key]?.let { saveAndSend(it.copy(serving = 0, next = 1, issued = emptyList())) } }

    suspend fun requestTicket(mid: String, svc: String) {
        val p = JSONObject().put("mid", mid).put("svc", svc)
        mesh.publish(MeshManager.MK_TICKET, p, 60 * 60_000L, 6, refId = Queue.key(mid, svc), extra = p.toString())
    }

    fun queues(rows: List<MeshMessageEntity>): List<Queue.Q> =
        rows.mapNotNull { r -> runCatching { JSONObject(r.extra ?: "{}") }.getOrNull()?.let { Queue.parse(it, r.senderKeyId, r.createdAtMs) } }

    private suspend fun saveAndSend(q: Queue.Q) {
        val now = System.currentTimeMillis()
        val stamped = q.copy(atMs = now)
        _myQueues.value = _myQueues.value + (Queue.key(q.mid, q.svc) to stamped)
        persistQueues()
        prefs.edit().putLong("qsent_" + Queue.key(q.mid, q.svc), now).apply()
        val p = Queue.toJson(stamped)
        mesh.publish(MeshManager.MK_QUEUE, p, Queue.TTL_MS, 6, refId = Queue.key(q.mid, q.svc), extra = p.toString())
    }

    private fun persistQueues() {
        val a = JSONArray()
        _myQueues.value.values.forEach { a.put(Queue.toJson(it).put("at", it.atMs)) }
        prefs.edit().putString("queues", a.toString()).apply()
    }

    private fun loadQueues(): Map<String, Queue.Q> = runCatching {
        val a = JSONArray(prefs.getString("queues", "[]"))
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { o -> Queue.parse(o, MeshIdentity.senderKeyId, o.optLong("at")) } }
            .filter { System.currentTimeMillis() - it.atMs < 24 * 3600_000L }.associateBy { Queue.key(it.mid, it.svc) }
    }.getOrDefault(emptyMap())

    // ------------------------------------------------------------------ §2.31 volunteer needs
    suspend fun postVolunteer(m: MawkibEntity?, title: String, desc: String, skills: Set<String>, hours: Int, lat: Double?, lon: Double?) {
        val until = System.currentTimeMillis() + hours.coerceIn(1, 24) * 3600_000L
        val p = VolunteerNeed.payload(m?.id, title, desc, skills, until)
        val la = m?.lat ?: lat; val lo = m?.lon ?: lon
        if (la != null && lo != null) p.put("lat", la).put("lon", lo)
        mesh.publish(MeshManager.VOLUNTEER, mesh.identityPayload(p), (until - System.currentTimeMillis()).coerceAtMost(VolunteerNeed.MAX_MS), 6, body = title.take(80), lat = la, lon = lo, extra = p.toString())
    }

    // ------------------------------------------------------------------ re-announce on each new neighbour (throttled)
    suspend fun reannounce() {
        val now = System.currentTimeMillis()
        prefs.all.keys.filter { it.startsWith("rate0_") }.forEach { k ->
            val mid = k.removePrefix("rate0_")
            val first = prefs.getLong(k, 0)
            if (now - first >= Rating.KEEP_MS) { prefs.edit().remove(k).apply(); return@forEach }
            if (Rating.reannounceDue(first, prefs.getLong("rateT_$mid", 0), now)) {
                prefs.edit().putLong("rateT_$mid", now).apply()
                sendRating(mid, prefs.getInt("rateS_$mid", 0).coerceIn(1, 5), prefs.getString("rateN_$mid", "") ?: "", first)
            }
        }
        lock.withLock {
            _myQueues.value.values.filter { it.open }.forEach { q ->
                if (now - prefs.getLong("qsent_" + Queue.key(q.mid, q.svc), 0) >= 2 * 3600_000L) saveAndSend(q)
            }
        }
    }

    companion object {
        fun queueServiceLabel(s: String) = when (s) {
            "clinic" -> tr("درمانگاه", "المستوصف", "Clinic"); "shower" -> tr("حمام", "الحمّام", "Shower"); "laundry" -> tr("لباسشویی", "الغسيل", "Laundry")
            "food" -> tr("غذا", "الطعام", "Food"); else -> tr("خدمت دیگر", "خدمة أخرى", "Other service")
        }
        fun bedsLabel(b: String) = when (b) {
            "none" -> tr("جای خواب: پر", "المبيت: ممتلئ", "Beds: full"); "few" -> tr("جای خواب: کم", "المبيت: قليل", "Beds: few"); else -> tr("جای خواب: زیاد", "المبيت: متوفر", "Beds: plenty")
        }
        fun forLabel(f: String) = when (f) {
            "men" -> tr("آقایان", "رجال", "Men"); "women" -> tr("بانوان", "نساء", "Women"); "family" -> tr("خانواده", "عوائل", "Families"); else -> tr("همه", "الجميع", "Anyone")
        }
        fun skillLabel(s: String) = when (s) {
            "cook" -> tr("آشپزی", "الطبخ", "Cooking"); "clean" -> tr("نظافت", "التنظيف", "Cleaning"); "serve" -> tr("پذیرایی", "الضيافة", "Serving")
            "medic" -> tr("امداد و پزشکی", "الإسعاف", "First aid / medical"); "translate" -> tr("ترجمهٔ فارسی-عربی", "الترجمة فارسي-عربي", "Persian–Arabic translation")
            "carry" -> tr("حمل بار", "حمل الأغراض", "Carrying"); else -> tr("شیفت شب", "مناوبة ليلية", "Night shift")
        }
        fun spotLabel(t: String) = if (t == "charge") tr("شارژ گوشی", "شحن الهاتف", "Phone charging") else tr("آب سرد", "ماء بارد", "Cold water")
        fun confirmLabel(s: Confirm.State) = when (s) {
            Confirm.State.CONFIRMED -> tr("تأیید جمعی", "مؤكَّد من الزوار", "Confirmed by pilgrims")
            Confirm.State.DISPUTED -> tr("مورد تردید", "مشكوك فيه", "Disputed")
            Confirm.State.GONE -> tr("احتمالاً دیگر نیست", "على الأرجح لم يعد موجودًا", "Probably gone")
            Confirm.State.UNVERIFIED -> tr("تأییدنشده", "غير موثَّق", "Unverified")
        }
    }
}
