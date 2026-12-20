package ir.ashganharam.app.core.health

import org.json.JSONArray
import org.json.JSONObject

/** Health, energy, documents, money and devotion helpers (roadmap §1, features 24–33). Pure, unit-tested (HealthTest). */

/** Feature 24: water & rest reminders, more often in the hot hours (11–16) and only while walking. */
object Hydration {
    fun intervalMin(hour: Int, walking: Boolean): Int? = when {
        !walking -> null
        hour in 11..15 -> 30
        hour in 6..21 -> 60
        else -> null
    }
    fun due(lastMs: Long, now: Long, hour: Int, walking: Boolean): Boolean {
        val i = intervalMin(hour, walking) ?: return false
        return now - lastMs >= i * 60_000L
    }
    /** Walking = at least 300 steps in the last 30 minutes. */
    fun walking(stepsNow: Long, steps30MinAgo: Long?) = steps30MinAgo != null && stepsNow - steps30MinAgo >= 300
}

/** Feature 26: a medication with daily times. Times are wall-clock "HH:mm" in [zone] (phone zone when followLocal). */
data class Medication(
    val id: String, val name: String, val dose: String, val times: List<String>, val followLocal: Boolean = true, val homeZone: String = "Asia/Tehran",
    /** N7 (v1.13): generic (active ingredient) name for the Arabic pharmacy card, and the encrypted box photo's id in the document wallet. */
    val generic: String = "", val boxDoc: String? = null,
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("n", name).put("d", dose).put("t", JSONArray(times)).put("loc", followLocal).put("z", homeZone)
        .put("g", generic).also { o -> boxDoc?.let { o.put("box", it) } }
    /** Doses per day = number of daily times (at least 1). */
    val perDay: Int get() = times.size.coerceAtLeast(1)

    /** Next fire time after [now]; [phoneZone] is the phone's current zone. */
    fun nextFire(now: Long, phoneZone: String): Long? {
        val zone = java.util.TimeZone.getTimeZone(if (followLocal) phoneZone else homeZone)
        return times.mapNotNull { t ->
            val (h, m) = t.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
            val cal = java.util.Calendar.getInstance(zone).apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, h); set(java.util.Calendar.MINUTE, m); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
            if (cal.timeInMillis <= now) cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
            cal.timeInMillis
        }.minOrNull()
    }

    companion object {
        fun validTime(t: String) = Regex("^([01]?\\d|2[0-3]):[0-5]\\d$").matches(t)
        fun listFrom(s: String?): List<Medication> = runCatching {
            val a = JSONArray(s ?: return emptyList())
            (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
                val t = o.optJSONArray("t") ?: JSONArray()
                Medication(o.getString("id"), o.optString("n"), o.optString("d"), (0 until t.length()).map { t.getString(it) }, o.optBoolean("loc", true), o.optString("z", "Asia/Tehran"),
                    o.optString("g"), o.optString("box").takeIf { it.isNotBlank() })
            }
        }.getOrDefault(emptyList())
        fun listToJson(l: List<Medication>) = JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
    }
}

/** Features 27 and 28: overheating and battery-empty prediction. */
object Energy {
    const val HOT_C = 42.0
    fun overheating(tempC: Double?) = tempC != null && tempC >= HOT_C

    /**
     * Linear fit of (time, %) over the last 30 minutes while discharging. Returns the predicted time of 0 %, or null
     * when there is not enough data, the phone is charging, or the level is not falling.
     */
    fun emptyAt(samples: List<Pair<Long, Int>>, now: Long, windowMs: Long = 30 * 60_000L): Long? {
        val s = samples.filter { now - it.first <= windowMs }
        if (s.size < 3 || s.last().first - s.first().first < 10 * 60_000) return null
        val n = s.size.toDouble()
        val mx = s.sumOf { it.first.toDouble() } / n; val my = s.sumOf { it.second.toDouble() } / n
        val cov = s.sumOf { (it.first - mx) * (it.second - my) }; val vx = s.sumOf { (it.first - mx) * (it.first - mx) }
        if (vx == 0.0) return null
        val slope = cov / vx                     // % per ms
        if (slope >= -1e-9) return null
        val last = s.last()
        return (last.first + last.second / -slope).toLong()
    }
}

/** Feature 31: trip expenses and who owes whom. Amounts in the smallest unit (e.g. dinar). */
data class Expense(val id: String, val payer: String, val amount: Long, val currency: String, val among: List<String>, val note: String, val atMs: Long) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("p", payer).put("a", amount).put("c", currency).put("m", JSONArray(among)).put("n", note).put("t", atMs)
    companion object {
        fun listFrom(s: String?): List<Expense> = runCatching {
            val a = JSONArray(s ?: return emptyList())
            (0 until a.length()).map { a.getJSONObject(it) }.map { o -> val m = o.optJSONArray("m") ?: JSONArray()
                Expense(o.getString("id"), o.optString("p"), o.optLong("a"), o.optString("c", "IQD"), (0 until m.length()).map { m.getString(it) }, o.optString("n"), o.optLong("t")) }
        }.getOrDefault(emptyList())
        fun listToJson(l: List<Expense>) = JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
    }
}

object Ledger {
    /** Net balance per person in one currency (positive = should receive). Remainders go to the payer. */
    fun balances(list: List<Expense>, currency: String): Map<String, Long> {
        val b = HashMap<String, Long>()
        list.filter { it.currency == currency && it.among.isNotEmpty() && it.amount > 0 }.forEach { e ->
            val share = e.amount / e.among.size
            val rest = e.amount - share * e.among.size
            b[e.payer] = (b[e.payer] ?: 0) + e.amount
            e.among.forEachIndexed { i, p -> b[p] = (b[p] ?: 0) - share - if (i == 0 && p == e.payer) rest else 0 }
            if (e.payer !in e.among) b[e.among[0]] = (b[e.among[0]] ?: 0) - rest
        }
        return b.filterValues { it != 0L }
    }

    /** Fewest transfers that settle everyone (greedy largest-first). */
    fun settle(bal: Map<String, Long>): List<Triple<String, String, Long>> {
        val cred = bal.filter { it.value > 0 }.map { it.key to it.value }.sortedByDescending { it.second }.toMutableList()
        val debt = bal.filter { it.value < 0 }.map { it.key to -it.value }.sortedByDescending { it.second }.toMutableList()
        val out = ArrayList<Triple<String, String, Long>>()
        while (cred.isNotEmpty() && debt.isNotEmpty()) {
            val (c, ca) = cred[0]; val (d, da) = debt[0]
            val x = minOf(ca, da)
            out += Triple(d, c, x)
            if (ca == x) cred.removeAt(0) else cred[0] = c to (ca - x)
            if (da == x) debt.removeAt(0) else debt[0] = d to (da - x)
        }
        return out
    }
}

/** Feature 32: prayer requests / proxy pilgrimage list. */
data class Request(val id: String, val name: String, val kind: String, val done: Boolean) {
    fun toJson() = JSONObject().put("id", id).put("n", name).put("k", kind).put("d", done)
    companion object {
        const val DUA = "dua"; const val NIYABA = "niyaba"
        fun listFrom(s: String?): List<Request> = runCatching {
            val a = JSONArray(s ?: return emptyList())
            (0 until a.length()).map { a.getJSONObject(it) }.map { Request(it.getString("id"), it.optString("n"), it.optString("k", DUA), it.optBoolean("d")) }
        }.getOrDefault(emptyList())
        fun listToJson(l: List<Request>) = JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
    }
}

/** Shrine coordinates (for "near the shrine" reminders and the silent mode). Positions of the shrine buildings (OSM). */
object Shrines {
    data class Shrine(val id: String, val fa: String, val ar: String, val en: String, val lat: Double, val lon: Double)
    val ALL = listOf(
        Shrine("husayn", "حرم امام حسین (ع)", "حرم الإمام الحسين (ع)", "Imam Husayn shrine", 32.61648, 44.03239),
        Shrine("abbas", "حرم حضرت عباس (ع)", "حرم العباس (ع)", "Al-Abbas shrine", 32.61464, 44.03589),
        Shrine("ali", "حرم امام علی (ع)", "حرم الإمام علي (ع)", "Imam Ali shrine", 31.99584, 44.31446),
        Shrine("kadhimayn", "حرم کاظمین (ع)", "حرم الكاظمين (ع)", "Kadhimayn shrine", 33.38008, 44.33780),
        Shrine("askari", "حرم عسکریین (ع)", "حرم العسكريين (ع)", "Al-Askari shrine", 34.19876, 43.87369),
    )
    fun nearest(lat: Double, lon: Double): Pair<Shrine, Double> = ALL.map { it to dist(lat, lon, it.lat, it.lon) }.minByOrNull { it.second }!!
    private fun dist(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371000.0; val dLat = Math.toRadians(c - a); val dLon = Math.toRadians(d - b)
        val h = Math.sin(dLat / 2) * Math.sin(dLat / 2) + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return 2 * r * Math.asin(Math.sqrt(h.coerceIn(0.0, 1.0)))
    }
}

/** Feature 33: tasbih counter state with a goal and rounds. */
data class Tasbih(val count: Int = 0, val goal: Int = 33, val rounds: Int = 0) {
    fun tap(): Tasbih = if (goal > 0 && count + 1 >= goal) copy(count = 0, rounds = rounds + 1) else copy(count = count + 1)
    val completedRound get() = count == 0 && rounds > 0
}
