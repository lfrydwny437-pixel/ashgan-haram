package ir.ashganharam.app.core.rescue

import org.json.JSONObject

/** Safety & rescue on the mesh (roadmap §2, features 1–8). Pure, unit-tested (RescueTest). */

/** Geohash (base32). Precision 7 ≈ 153 m × 153 m — coarse enough to be anonymous in a crowd. */
object Geohash {
    private const val B32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    fun encode(lat: Double, lon: Double, precision: Int = 7): String {
        var latR = -90.0 to 90.0; var lonR = -180.0 to 180.0
        val sb = StringBuilder(); var bit = 0; var ch = 0; var even = true
        while (sb.length < precision) {
            if (even) { val mid = (lonR.first + lonR.second) / 2; if (lon >= mid) { ch = ch or (1 shl (4 - bit)); lonR = mid to lonR.second } else lonR = lonR.first to mid }
            else { val mid = (latR.first + latR.second) / 2; if (lat >= mid) { ch = ch or (1 shl (4 - bit)); latR = mid to latR.second } else latR = latR.first to mid }
            even = !even
            if (bit < 4) bit++ else { sb.append(B32[ch]); bit = 0; ch = 0 }
        }
        return sb.toString()
    }
    /** Centre of a cell. */
    fun decode(h: String): Pair<Double, Double>? {
        var latR = -90.0 to 90.0; var lonR = -180.0 to 180.0; var even = true
        for (c in h) {
            val v = B32.indexOf(c); if (v < 0) return null
            for (b in 4 downTo 0) {
                val on = (v shr b) and 1 == 1
                if (even) { val mid = (lonR.first + lonR.second) / 2; lonR = if (on) mid to lonR.second else lonR.first to mid }
                else { val mid = (latR.first + latR.second) / 2; latR = if (on) mid to latR.second else latR.first to mid }
                even = !even
            }
        }
        return (latR.first + latR.second) / 2 to (lonR.first + lonR.second) / 2
    }
    fun valid(h: String, precision: Int = 7) = h.length == precision && h.all { it in B32 }
}

/** Feature 2: anonymous crowd reports (neighbour count per coarse cell, short TTL). Newest report per sender counts. */
object Crowd {
    const val TTL_MS = 10L * 60 * 1000
    data class Report(val sender: String, val cell: String, val neighbours: Int, val atMs: Long)
    data class Cell(val cell: String, val lat: Double, val lon: Double, val reporters: Int, val avgNeighbours: Double, val level: Int)

    /** Level 0..3 from the average neighbour count seen by phones in the cell (a proxy for how dense it is). */
    fun level(avg: Double, reporters: Int): Int = when {
        avg >= 12 || reporters >= 15 -> 3
        avg >= 7 || reporters >= 8 -> 2
        avg >= 3 -> 1
        else -> 0
    }

    fun aggregate(reports: List<Report>, now: Long): List<Cell> = reports.filter { now - it.atMs in 0..TTL_MS && Geohash.valid(it.cell) && it.neighbours in 0..200 }
        .groupBy { it.sender }.mapNotNull { (_, l) -> l.maxByOrNull { it.atMs } }
        .groupBy { it.cell }.mapNotNull { (cell, l) ->
            val (la, lo) = Geohash.decode(cell) ?: return@mapNotNull null
            val avg = l.map { it.neighbours }.average()
            Cell(cell, la, lo, l.size, avg, level(avg, l.size))
        }.sortedByDescending { it.level * 1000 + it.reporters }
}

/** Feature 3: route hazards with crowd confirmation. */
object Hazard {
    const val TTL_MS = 3L * 60 * 60 * 1000
    val TYPES = listOf("closed", "flood", "crowd", "fire", "other")
    data class Vote(val voter: String, val up: Boolean, val atMs: Long)
    enum class State { NEW, CONFIRMED, DISPUTED, FADED }

    /** One vote per key (latest wins); the reporter's own vote does not count. */
    fun state(reporter: String, votes: List<Vote>): Pair<State, Pair<Int, Int>> {
        val latest = votes.filter { it.voter != reporter }.groupBy { it.voter }.mapValues { (_, l) -> l.maxByOrNull { it.atMs }!!.up }
        val up = latest.count { it.value }; val down = latest.count { !it.value }
        val st = when {
            down >= up + 2 -> State.FADED
            down > up -> State.DISPUTED
            up >= 2 -> State.CONFIRMED
            else -> State.NEW
        }
        return st to (up to down)
    }

    fun validPayload(p: JSONObject): Boolean = p.optString("ty") in TYPES && p.has("lat") && p.has("lon") &&
        p.optDouble("lat") in 29.0..37.5 && p.optDouble("lon") in 38.5..49.6 && p.optString("note").length <= 200
}

/** Feature 4: a simple offline triage tree. Answers → severity; never a diagnosis. */
object Triage {
    enum class Level { EMERGENCY, URGENT, CLINIC, SELF_CARE }
    data class Answers(
        val unconscious: Boolean = false, val breathingTrouble: Boolean = false, val chestPain: Boolean = false, val heavyBleeding: Boolean = false,
        val confused: Boolean = false, val hotDrySkin: Boolean = false, val cannotDrink: Boolean = false, val highFever: Boolean = false,
        val vomitingDiarrhoea: Boolean = false, val pain: Boolean = false, val blister: Boolean = false,
    )
    fun assess(a: Answers): Level = when {
        a.unconscious || a.breathingTrouble || a.chestPain || a.heavyBleeding -> Level.EMERGENCY
        a.confused || a.hotDrySkin -> Level.EMERGENCY     // possible heat stroke
        a.cannotDrink || a.highFever -> Level.URGENT
        a.vomitingDiarrhoea || a.pain -> Level.CLINIC
        else -> Level.SELF_CARE
    }
}

/** Feature 5: medics see nearby open SOS sorted by distance (and urgency). */
object MedicSort {
    data class Item(val id: String, val distanceM: Double?, val ageMin: Long, val claimed: Boolean)
    fun sort(items: List<Item>): List<Item> = items.sortedWith(compareBy({ it.claimed }, { it.distanceM ?: Double.MAX_VALUE }, { -it.ageMin }))
}

/** Feature 6: lost-child alert payload checks. */
object LostChild {
    const val TTL_MS = 6L * 60 * 60 * 1000
    fun valid(p: JSONObject): Boolean {
        val name = p.optString("cn"); val photo = p.optString("ph")
        return name.length in 1..60 && p.optString("cv").length <= 60 && p.optString("d").length <= 300 &&
            (photo.isEmpty() || (photo.length in 16..12_000 && photo.matches(Regex("^[A-Za-z0-9+/=]+$"))))
    }
    /** A cancel counts only when signed by the same key as the alert. */
    fun cancelValid(alertSigner: String, cancelSigner: String) = alertSigner == cancelSigner
}

/** Feature 7: «12 km without a rest». A rest = 15 minutes with less than 100 m moved. */
object Fatigue {
    data class P(val lat: Double, val lon: Double, val t: Long)
    private fun d(a: P, b: P): Double {
        val r = 6371000.0; val dLat = Math.toRadians(b.lat - a.lat); val dLon = Math.toRadians(b.lon - a.lon)
        val h = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(a.lat)) * Math.cos(Math.toRadians(b.lat)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return 2 * r * Math.asin(Math.sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Distance walked since the last rest. */
    fun sinceRestM(points: List<P>, restMs: Long = 15 * 60_000L, restRadiusM: Double = 100.0): Double {
        if (points.size < 2) return 0.0
        var start = 0
        // find the last window of ≥ restMs with everything within restRadius of its first point
        var i = points.size - 1
        while (i > 0) {
            var j = i
            while (j > 0 && d(points[j - 1], points[i]) <= restRadiusM) j--
            if (points[i].t - points[j].t >= restMs) { start = i; break }
            i = j - 1
        }
        var sum = 0.0
        for (k in start + 1 until points.size) { val s = d(points[k - 1], points[k]); if (s / ((points[k].t - points[k - 1].t).coerceAtLeast(1) / 1000.0) < 15) sum += s }
        return sum
    }

    fun thresholdKm(age: Int?, chronic: Boolean): Double = when {
        chronic || (age != null && age >= 65) -> 6.0
        age != null && age >= 50 -> 9.0
        else -> 12.0
    }
}

/** Feature 8: blood sugar / blood pressure log. */
data class Vital(val atMs: Long, val kind: String, val a: Int, val b: Int = 0) {
    fun toJson() = JSONObject().put("t", atMs).put("k", kind).put("a", a).put("b", b)
    companion object {
        const val SUGAR = "sugar"; const val BP = "bp"
        fun valid(kind: String, a: Int, b: Int) = when (kind) {
            SUGAR -> a in 20..600
            BP -> a in 60..260 && b in 30..160 && a > b
            else -> false
        }
        /** Plain-language flag, not a diagnosis. */
        fun flag(v: Vital): Int = when (v.kind) {     // 0 ok, 1 attention, 2 high-risk
            SUGAR -> if (v.a < 70 || v.a > 250) 2 else if (v.a > 180) 1 else 0
            BP -> if (v.a >= 180 || v.b >= 120 || v.a < 90) 2 else if (v.a >= 140 || v.b >= 90) 1 else 0
            else -> 0
        }
        fun listFrom(s: String?): List<Vital> = runCatching {
            val a = org.json.JSONArray(s ?: return emptyList())
            (0 until a.length()).map { a.getJSONObject(it) }.map { Vital(it.getLong("t"), it.getString("k"), it.getInt("a"), it.optInt("b")) }
        }.getOrDefault(emptyList())
        fun listToJson(l: List<Vital>) = org.json.JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
    }
}

/** Feature 1: wellness check tally. */
object Wellness {
    enum class Answer { OK, HELP, NONE }
    fun tally(members: List<String>, answers: Map<String, Pair<Boolean, Long>>): Map<String, Answer> =
        members.associateWith { k -> answers[k]?.let { if (it.first) Answer.OK else Answer.HELP } ?: Answer.NONE }
}
