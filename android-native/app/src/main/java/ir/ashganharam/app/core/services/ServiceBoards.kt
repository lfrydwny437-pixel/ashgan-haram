package ir.ashganharam.app.core.services

import org.json.JSONArray
import org.json.JSONObject

/**
 * Roadmap §2.25–2.31 (v1.17): mawkib & service boards on the offline mesh. Pure rules, unit-tested (V117Test).
 * Every post is a signed public envelope; the rules below decide what counts.
 */
private fun inIraq(lat: Double, lon: Double) = lat in 29.0..37.5 && lon in 38.5..49.6
private fun clean(s: String, max: Int) = s.replace(Regex("\\p{Cntrl}"), " ").trim().take(max)
private fun validMid(s: String) = s.length in 8..64 && Regex("^[A-Za-z0-9_-]+$").matches(s)

/** §2.25 live mawkib status, signed by the mawkib owner's key, 2 h. Anyone else's status for that mawkib is ignored. */
object MawkibStatus {
    const val TTL_MS = 2L * 60 * 60 * 1000
    val BEDS = listOf("none", "few", "many")
    data class S(val mid: String, val beds: String, val food: Boolean, val charging: Boolean, val shower: Boolean, val note: String, val atMs: Long, val signer: String)

    fun payload(mid: String, beds: String, food: Boolean, charging: Boolean, shower: Boolean, note: String) =
        JSONObject().put("mid", mid).put("bed", beds).put("fd", food).put("ch", charging).put("sh", shower).put("note", clean(note, 120))
    fun valid(p: JSONObject) = validMid(p.optString("mid")) && p.optString("bed") in BEDS && p.optString("note").length <= 120
    fun parse(p: JSONObject, signer: String, atMs: Long): S? = if (!valid(p)) null else
        S(p.optString("mid"), p.optString("bed"), p.optBoolean("fd"), p.optBoolean("ch"), p.optBoolean("sh"), clean(p.optString("note"), 120), atMs, signer)
    /** Newest status signed by [owner] and younger than 2 h. */
    fun current(all: List<S>, owner: String, now: Long): S? = all.filter { it.signer == owner && now - it.atMs in -600_000L..TTL_MS }.maxByOrNull { it.atMs }
}

/** §2.26 one rating per key per mawkib (latest wins), the owner cannot rate their own; raters re-sign theirs for 7 days. */
object Rating {
    const val TTL_MS = 24L * 60 * 60 * 1000
    const val KEEP_MS = 7L * 24 * 60 * 60 * 1000
    data class R(val mid: String, val stars: Int, val note: String, val by: String, val atMs: Long)
    data class Summary(val avg: Double, val count: Int, val latest: List<R>)

    fun payload(mid: String, stars: Int, note: String, firstAtMs: Long) = JSONObject().put("mid", mid).put("st", stars.coerceIn(1, 5)).put("note", clean(note, 200)).put("at0", firstAtMs)
    fun valid(p: JSONObject) = validMid(p.optString("mid")) && p.optInt("st", 0) in 1..5 && p.optString("note").length <= 200
    fun parse(p: JSONObject, signer: String, atMs: Long): R? = if (!valid(p)) null else R(p.optString("mid"), p.optInt("st"), clean(p.optString("note"), 200), signer, atMs)
    fun summary(all: List<R>, mid: String, owner: String, blocked: Set<String> = emptySet()): Summary? {
        val per = all.filter { it.mid == mid && it.by != owner && it.by !in blocked }.groupBy { it.by }.map { (_, l) -> l.maxByOrNull { it.atMs }!! }
        if (per.isEmpty()) return null
        return Summary(per.map { it.stars }.average(), per.size, per.sortedByDescending { it.atMs })
    }
    /** Re-sign my rating while it is younger than 7 days, every 12 h. */
    fun reannounceDue(firstAtMs: Long, lastSentMs: Long, now: Long) = now - firstAtMs < KEEP_MS && now - lastSentMs >= 12L * 60 * 60 * 1000
}

/** §2.28 charging points and cold water reported by pilgrims (12 h), confirmed or denied by others with [Confirm]. */
object Spot {
    const val TTL_MS = 12L * 60 * 60 * 1000
    val TYPES = listOf("charge", "coldwater")
    fun payload(type: String, note: String, lat: Double, lon: Double) = JSONObject().put("ty", type).put("note", clean(note, 160)).put("lat", lat).put("lon", lon)
    fun valid(p: JSONObject) = p.optString("ty") in TYPES && p.has("lat") && p.has("lon") && inIraq(p.optDouble("lat"), p.optDouble("lon")) && p.optString("note").length <= 160
}

/**
 * §2.28/§2.29 a signed «still here?» vote, one per key (latest wins), 24 h. Target: a spot's message id or an OSM point («osm:<id>»).
 * The reporter's own vote does not count.
 */
object Confirm {
    const val TTL_MS = 24L * 60 * 60 * 1000
    data class V(val target: String, val voter: String, val up: Boolean, val atMs: Long)
    enum class State { UNVERIFIED, CONFIRMED, DISPUTED, GONE }
    fun validTarget(t: String) = (t.length in 16..128 && Regex("^[A-Za-z0-9_=-]+$").matches(t)) || Regex("^osm:[A-Za-z0-9_.-]{1,40}$").matches(t)
    fun osmTarget(id: String) = "osm:" + id.filter { it.isLetterOrDigit() || it in "_.-" }.take(40)
    fun valid(p: JSONObject) = validTarget(p.optString("rid")) && p.has("up")
    fun state(votes: List<V>, target: String, reporter: String? = null): Pair<State, Pair<Int, Int>> {
        val latest = votes.filter { it.target == target && it.voter != reporter }.groupBy { it.voter }.mapValues { (_, l) -> l.maxByOrNull { it.atMs }!!.up }
        val up = latest.count { it.value }; val down = latest.count { !it.value }
        val st = when {
            down >= up + 2 -> State.GONE
            down > up -> State.DISPUTED
            up >= down + 2 -> State.CONFIRMED
            else -> State.UNVERIFIED
        }
        return st to (up to down)
    }
}

/**
 * §2.30 digital queue. The mawkib owner's phone opens a queue for a service and is the only one that hands out numbers:
 * a pilgrim sends a signed «ticket» request; the owner's phone gives the next number to that key (once) and re-broadcasts
 * the queue: {mid, svc, open, now (serving), next, iss: [[tag, n], ...]}. A pilgrim reads its number by its key tag.
 */
object Queue {
    const val TTL_MS = 6L * 60 * 60 * 1000
    const val MAX_ISSUED = 150
    val SERVICES = listOf("clinic", "shower", "laundry", "food", "other")
    data class Q(val mid: String, val svc: String, val open: Boolean, val serving: Int, val next: Int, val issued: List<Pair<String, Int>>, val atMs: Long, val signer: String)

    fun key(mid: String, svc: String) = "$mid:$svc"
    fun tagOf(fingerprint: String) = fingerprint.take(8).uppercase()
    fun valid(p: JSONObject): Boolean {
        if (!validMid(p.optString("mid")) || p.optString("svc") !in SERVICES) return false
        val a = p.optJSONArray("iss") ?: JSONArray()
        return p.optInt("now", -1) in 0..9999 && p.optInt("nx", -1) in 1..10000 && a.length() <= MAX_ISSUED
    }
    fun ticketValid(p: JSONObject) = validMid(p.optString("mid")) && p.optString("svc") in SERVICES
    fun parse(p: JSONObject, signer: String, atMs: Long): Q? = if (!valid(p)) null else {
        val a = p.optJSONArray("iss") ?: JSONArray()
        val iss = (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { x -> x.optString(0).takeIf { it.matches(Regex("^[A-Z0-9?]{1,8}$")) }?.let { it to x.optInt(1) } } }
        Q(p.optString("mid"), p.optString("svc"), p.optBoolean("open"), p.optInt("now"), p.optInt("nx"), iss, atMs, signer)
    }
    fun toJson(q: Q) = JSONObject().put("mid", q.mid).put("svc", q.svc).put("open", q.open).put("now", q.serving).put("nx", q.next)
        .put("iss", JSONArray().also { a -> q.issued.takeLast(MAX_ISSUED).forEach { (t, n) -> a.put(JSONArray().put(t).put(n)) } })
    /** Owner side: give [tag] the next number (once); closed queues give nothing. */
    fun issue(q: Q, tag: String): Q {
        if (!q.open || q.issued.any { it.first == tag && it.second > q.serving }) return q
        return q.copy(issued = (q.issued + (tag to q.next)).takeLast(MAX_ISSUED), next = q.next + 1)
    }
    fun advance(q: Q) = if (q.serving + 1 < q.next) q.copy(serving = q.serving + 1) else q
    fun waiting(q: Q) = (q.next - 1 - q.serving).coerceAtLeast(0)
    /** My number in this queue, if I still have one waiting or being served. */
    fun myNumber(q: Q, tag: String) = q.issued.lastOrNull { it.first == tag }?.second?.takeIf { it >= q.serving }
    /** Newest queue state signed by [owner]. */
    fun current(all: List<Q>, owner: String, mid: String, svc: String) = all.filter { it.signer == owner && it.mid == mid && it.svc == svc }.maxByOrNull { it.atMs }
    enum class Alert { NONE, SOON, NOW }
    fun alert(myNumber: Int?, serving: Int): Alert = when {
        myNumber == null -> Alert.NONE
        myNumber == serving -> Alert.NOW
        myNumber - serving in 1..2 -> Alert.SOON
        else -> Alert.NONE
    }
}

/** §2.31 a signed «volunteers needed» notice (until ≤ 24 h). Contact by private message only. */
object VolunteerNeed {
    const val MAX_MS = 24L * 60 * 60 * 1000
    val SKILLS = listOf("cook", "clean", "serve", "medic", "translate", "carry", "night")
    fun payload(mid: String?, title: String, desc: String, skills: Set<String>, untilMs: Long) = JSONObject().put("ti", clean(title, 80)).put("d", clean(desc, 300))
        .put("sk", JSONArray(skills.filter { it in SKILLS })).put("until", untilMs).apply { mid?.let { put("mid", it) } }
    fun valid(p: JSONObject, createdMs: Long): Boolean {
        val until = p.optLong("until", 0)
        val sk = p.optJSONArray("sk") ?: JSONArray()
        return p.optString("ti").trim().length in 2..80 && p.optString("d").length <= 300 && until > createdMs && until - createdMs <= MAX_MS + 60_000 &&
            sk.length() <= SKILLS.size && (0 until sk.length()).all { sk.optString(it) in SKILLS } && (!p.has("mid") || validMid(p.optString("mid")))
    }
    fun skills(p: JSONObject): List<String> = (p.optJSONArray("sk") ?: JSONArray()).let { a -> (0 until a.length()).map { a.optString(it) }.filter { it in SKILLS } }
}

/**
 * §2.27 host homes («اسکان»): the lost & found board pattern with an accommodation category. An Iraqi host offers beds
 * (who for, until ≤ 24 h), or a pilgrim posts a need. Contact by private message only; no address is ever required.
 */
object Housing {
    const val MAX_MS = 24L * 60 * 60 * 1000
    val TYPES = listOf("offer", "need")
    val FOR = listOf("men", "women", "family", "any")
    fun payload(type: String, forWho: String, beds: Int, area: String, note: String, untilMs: Long, lat: Double?, lon: Double?) =
        JSONObject().put("ty", type).put("fo", forWho).put("bd", beds.coerceIn(1, 200)).put("ar", clean(area, 80)).put("note", clean(note, 200)).put("until", untilMs)
            .apply { if (lat != null && lon != null) put("lat", lat).put("lon", lon) }
    fun valid(p: JSONObject, createdMs: Long): Boolean {
        val until = p.optLong("until", 0)
        val loc = !p.has("lat") && !p.has("lon") || p.has("lat") && p.has("lon") && inIraq(p.optDouble("lat"), p.optDouble("lon"))
        return p.optString("ty") in TYPES && p.optString("fo") in FOR && p.optInt("bd", 0) in 1..200 && p.optString("ar").trim().length in 2..80 &&
            p.optString("note").length <= 200 && until > createdMs && until - createdMs <= MAX_MS + 60_000 && loc
    }
    fun live(p: JSONObject, now: Long) = p.optLong("until", 0) > now
    /** Filter by who they are for («any» matches every filter). */
    fun matches(p: JSONObject, forWho: String?) = forWho == null || p.optString("fo") == "any" || p.optString("fo") == forWho
}
