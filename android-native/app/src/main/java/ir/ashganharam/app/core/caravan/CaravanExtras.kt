package ir.ashganharam.app.core.caravan

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** Roadmap §2, features 9–16: pure logic for roles, schedule, polls, status, day report and temporary location sharing. */

/** §2.9 Roles and succession. Only the leader assigns roles; the latest assignment wins. Deputies may run every
 *  control action (roll call, wellness check, meeting point, schedule, polls); key rotation and removal stay with the leader. */
object Roles {
    const val DEPUTY = "deputy"; const val SISTERS = "sisters"
    val ALL = setOf(DEPUTY, SISTERS)
    data class Assignment(val sender: String, val atMs: Long, val roles: Map<String, String>)

    fun current(leader: String, list: List<Assignment>): Map<String, String> =
        list.filter { it.sender == leader }.maxByOrNull { it.atMs }?.roles?.filterValues { it in ALL }.orEmpty()

    fun canManage(who: String, leader: String, roles: Map<String, String>) = who == leader || roles[who] == DEPUTY

    fun toJson(m: Map<String, String>) = JSONObject().also { o -> m.forEach { (k, v) -> if (v in ALL) o.put(k, v) } }
    fun fromJson(o: JSONObject?): Map<String, String> = o?.let { j -> j.keys().asSequence().associateWith { j.optString(it) }.filterValues { it in ALL } }.orEmpty()
}

/** §2.10 Caravan daily schedule: items at local times on one date; members get a reminder [LEAD_MIN] minutes before. */
object Schedule {
    const val LEAD_MIN = 10
    data class Item(val h: Int, val m: Int, val text: String)
    data class Plan(val day: String, val items: List<Item>, val atMs: Long)  // day = yyyy-MM-dd

    fun valid(i: Item) = i.h in 0..23 && i.m in 0..59 && i.text.isNotBlank() && i.text.length <= 120

    /** "05:00 حرکت" lines → items (invalid lines dropped, sorted, at most 20). */
    fun parse(text: String): List<Item> = text.lines().mapNotNull { l ->
        val m = Regex("""^\s*([0-9۰-۹]{1,2})[:٫.]([0-9۰-۹]{2})\s+(.+)$""").find(l) ?: return@mapNotNull null
        fun n(s: String) = s.map { c -> if (c in '۰'..'۹') '0' + (c - '۰') else c }.joinToString("").toInt()
        Item(n(m.groupValues[1]), n(m.groupValues[2]), m.groupValues[3].trim().take(120)).takeIf(::valid)
    }.sortedBy { it.h * 60 + it.m }.take(20)

    fun toJson(p: Plan) = JSONObject().put("day", p.day).put("i", JSONArray().also { a -> p.items.forEach { a.put(JSONObject().put("h", it.h).put("m", it.m).put("x", it.text)) } })
    fun fromJson(o: JSONObject?, atMs: Long): Plan? {
        o ?: return null
        val day = o.optString("day").takeIf { Regex("""\d{4}-\d{2}-\d{2}""").matches(it) } ?: return null
        val a = o.optJSONArray("i") ?: return null
        val items = (0 until minOf(a.length(), 20)).mapNotNull { a.optJSONObject(it)?.let { j -> Item(j.optInt("h", -1), j.optInt("m", -1), j.optString("x").take(120)) }?.takeIf(::valid) }
        return Plan(day, items.sortedBy { it.h * 60 + it.m }, atMs)
    }

    /** Reminder times (epoch ms) still ahead of now, in the phone's zone. */
    fun reminders(p: Plan, now: Long, tz: TimeZone = TimeZone.getDefault()): List<Pair<Long, Item>> {
        val (y, mo, d) = p.day.split("-").map { it.toInt() }
        return p.items.map { i ->
            val c = Calendar.getInstance(tz).apply { clear(); set(y, mo - 1, d, i.h, i.m, 0) }
            (c.timeInMillis - LEAD_MIN * 60_000L) to i
        }.filter { it.first > now }
    }
}

/** §2.11 Offline polls: one vote per member (their latest counts). */
object Polls {
    data class Poll(val id: String, val question: String, val options: List<String>, val by: String, val atMs: Long)
    data class Vote(val poll: String, val voter: String, val option: Int, val atMs: Long)

    fun valid(p: Poll) = p.id.length in 8..40 && p.question.isNotBlank() && p.options.size in 2..6 && p.options.all { it.isNotBlank() && it.length <= 60 }

    fun tally(p: Poll, votes: List<Vote>, members: Set<String>? = null): IntArray {
        val out = IntArray(p.options.size)
        votes.filter { it.poll == p.id && it.option in p.options.indices && (members == null || it.voter in members) }
            .groupBy { it.voter }.values.map { l -> l.maxByOrNull { it.atMs }!! }.forEach { out[it.option]++ }
        return out
    }
    fun myVote(p: Poll, votes: List<Vote>, me: String) = votes.filter { it.poll == p.id && it.voter == me }.maxByOrNull { it.atMs }?.option
}

/** §2.14 One-tap status shown next to each member's name. */
object MemberStatus {
    val CODES = listOf("haram", "mawkib", "rest", "walk", "help")
    const val TTL_MS = 12L * 60 * 60 * 1000
    data class S(val member: String, val code: String, val atMs: Long, val km: Double? = null)
    fun latest(list: List<S>, now: Long): Map<String, S> = list.filter { it.code in CODES && now - it.atMs in 0..TTL_MS }
        .groupBy { it.member }.mapValues { (_, l) -> l.maxByOrNull { it.atMs }!! }
}

/** §2.15 End-of-day caravan report on the leader's phone. */
object DayReport {
    data class Line(val member: String, val name: String, val lastSeenMs: Long?, val lastLat: Double?, val lastLon: Double?, val status: String?, val km: Double?, val presentAtRollCall: Boolean?)
    data class Summary(val lines: List<Line>, val absent: List<Line>)

    /** Absent = not heard from in [absentAfterMs]. Lines sorted: absent first, then by name. */
    fun build(lines: List<Line>, now: Long, absentAfterMs: Long = 3L * 60 * 60 * 1000): Summary {
        val absent = lines.filter { it.lastSeenMs == null || now - it.lastSeenMs > absentAfterMs }
        return Summary(lines.sortedWith(compareBy({ it !in absent }, { it.name })), absent)
    }

    fun text(s: Summary, caravan: String, fmtTime: (Long) -> String, fmtKm: (Double) -> String, labels: Map<String, String>): String = buildString {
        appendLine(caravan)
        s.lines.forEach { l ->
            append(if (l in s.absent) "⚠ " else "✓ ").append(l.name)
            l.km?.let { append(" • ").append(fmtKm(it)) }
            l.status?.let { append(" • ").append(labels[it] ?: it) }
            l.lastSeenMs?.let { append(" • ").append(fmtTime(it)) }
            appendLine()
        }
    }.trim()
}

/** §2.16 Temporary live location to one private contact. */
object LiveShare {
    val DURATIONS_MIN = listOf(15, 60, 180)
    const val EVERY_MS = 3 * 60_000L
    data class Share(val peer: String, val untilMs: Long, val lastSentMs: Long = 0)
    fun active(s: Share, now: Long) = now < s.untilMs
    fun due(s: Share, now: Long) = active(s, now) && now - s.lastSentMs >= EVERY_MS
    /** A received point is shown only until its own expiry. */
    fun visible(expMs: Long, now: Long) = now < expMs
    fun listToJson(l: List<Share>) = JSONArray().also { a -> l.forEach { a.put(JSONObject().put("p", it.peer).put("u", it.untilMs).put("s", it.lastSentMs)) } }.toString()
    fun listFrom(s: String?): List<Share> = runCatching { JSONArray(s ?: "[]").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> Share(o.getString("p"), o.getLong("u"), o.optLong("s")) } } } }.getOrDefault(emptyList())
}

/** §2.12 Family subgroup inside a caravan. Its key is derived from the caravan key of the message's epoch and a family
 *  secret that only family members hold (shared in person by QR or code). Removing someone from the caravan rotates the
 *  caravan key, so they lose the family too; other caravan members relay family messages but cannot read them. */
object Family {
    const val PREFIX = "ASHGAN-FAMILY:"
    data class Info(val gid: String, val fid: String, val name: String, val secretHex: String)

    fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    fun unhex(s: String): ByteArray? = runCatching { if (s.length % 2 != 0) null else ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }.getOrNull()
    fun newSecret(): String = hex(java.security.SecureRandom().let { r -> ByteArray(16).also { r.nextBytes(it) } })
    fun fid(secretHex: String) = hex(java.security.MessageDigest.getInstance("SHA-256").digest(("ahk-fam-id|" + secretHex).toByteArray())).take(16)

    /** HKDF-style derivation: HMAC(caravanKey, "ahk-family-v1" | secret). */
    fun key(caravanKey: ByteArray, secretHex: String): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256"); mac.init(javax.crypto.spec.SecretKeySpec(caravanKey, "HmacSHA256"))
        return mac.doFinal(("ahk-family-v1|" + secretHex).toByteArray())
    }
    fun aad(gid: String, fid: String) = "ahk-fam-v1|$gid|$fid".toByteArray()

    fun code(i: Info) = PREFIX + i.gid + ":" + i.secretHex + ":" + i.name.replace(":", " ").take(40)
    fun parse(raw: String): Info? {
        if (!raw.trim().startsWith(PREFIX)) return null
        val p = raw.trim().removePrefix(PREFIX).split(":", limit = 3)
        if (p.size < 2 || p[0].length !in 8..64 || !Regex("[0-9a-f]{32}").matches(p[1])) return null
        return Info(p[0], fid(p[1]), p.getOrNull(2).orEmpty().trim().take(40).ifBlank { "Family" }, p[1])
    }
    fun listToJson(l: List<Info>) = JSONArray().also { a -> l.forEach { a.put(JSONObject().put("g", it.gid).put("n", it.name).put("s", it.secretHex)) } }.toString()
    fun listFrom(s: String?): List<Info> = runCatching { JSONArray(s ?: "[]").let { a -> (0 until a.length()).mapNotNull { a.getJSONObject(it).let { o ->
        o.getString("s").takeIf { x -> Regex("[0-9a-f]{32}").matches(x) }?.let { sec -> Info(o.getString("g"), fid(sec), o.optString("n").take(40), sec) } } } } }.getOrDefault(emptyList())
}

/** §2.13 Batch join: the leader shows a 4-digit PIN for [WINDOW_MS]; phones next to the leader (at most [HOPS] hops)
 *  send a join request proved with the PIN. The PIN itself never goes on the air; the leader admits at most
 *  [MAX_JOINS] phones per session and closes it after [MAX_FAILURES] wrong proofs. */
object BatchJoin {
    const val WINDOW_MS = 3 * 60_000L
    const val HOPS = 2
    const val MAX_JOINS = 40
    const val MAX_FAILURES = 5
    data class Session(val gid: String, val pin: String, val untilMs: Long, val joined: Int = 0, val failures: Int = 0)

    fun newPin(): String = "%04d".format(java.security.SecureRandom().nextInt(10_000))
    fun validPin(pin: String) = Regex("[0-9]{4}").matches(pin)
    fun tag(pin: String) = "bj" + Family.hex(java.security.MessageDigest.getInstance("SHA-256").digest(("ahk-bj-tag-v1|$pin").toByteArray())).take(30)
    fun proof(pin: String, memberPub: ByteArray, memberSignKeyId: String): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256"); mac.init(javax.crypto.spec.SecretKeySpec(("ahk-bj-mac-v1|$pin").toByteArray(), "HmacSHA256"))
        return mac.doFinal(memberPub + "|$memberSignKeyId".toByteArray())
    }
    fun verify(pin: String, memberPub: ByteArray, memberSignKeyId: String, p: ByteArray) = java.security.MessageDigest.isEqual(proof(pin, memberPub, memberSignKeyId), p)
    fun open(s: Session?, now: Long) = s != null && now < s.untilMs && s.joined < MAX_JOINS && s.failures < MAX_FAILURES
}
