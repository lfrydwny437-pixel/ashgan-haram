package ir.ashganharam.app.core.care

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/*
 * Pilgrim-problem features N8–N13 (v1.15). Pure logic, unit-tested in CareLogicTest.
 */

/** N8: private cycle calendar. Stored sealed with LocalVault; never sent over the mesh. */
object Cycle {
    data class Entry(val startDay: Long, val endDay: Long?, val note: String = "") {
        fun toJson() = JSONObject().put("s", startDay).put("e", endDay ?: -1L).put("n", note)
    }
    /** Days since 1970 in [tz] (calendar day, not 24 h blocks). */
    fun dayOf(ms: Long, tz: TimeZone = TimeZone.getDefault()): Long = Math.floorDiv(ms + tz.getOffset(ms), 86_400_000L)

    fun listFrom(s: String?): List<Entry> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it) }.map { o -> Entry(o.getLong("s"), o.optLong("e", -1L).takeIf { it >= 0 }, o.optString("n").take(200)) }
    }.getOrDefault(emptyList()).sortedBy { it.startDay }
    fun listToJson(l: List<Entry>) = JSONArray().also { a -> l.sortedBy { it.startDay }.forEach { a.put(it.toJson()) } }.toString()

    /** Average cycle length from the gaps between starts (only plausible gaps 15–60 days, last 6). Null with fewer than two starts. */
    fun averageCycle(l: List<Entry>): Int? {
        val gaps = l.sortedBy { it.startDay }.zipWithNext { a, b -> (b.startDay - a.startDay).toInt() }.filter { it in 15..60 }.takeLast(6)
        return if (gaps.isEmpty()) null else Math.round(gaps.average()).toInt()
    }
    fun averageLength(l: List<Entry>): Int? {
        val d = l.mapNotNull { e -> e.endDay?.let { (it - e.startDay + 1).toInt() } }.filter { it in 1..15 }.takeLast(6)
        return if (d.isEmpty()) null else Math.round(d.average()).toInt()
    }
    /** Expected start of the next cycle (day number), or null when there is not enough history. */
    fun nextStart(l: List<Entry>): Long? { val avg = averageCycle(l) ?: return null; return l.maxOfOrNull { it.startDay }?.plus(avg) }
    /** Whether a trip window [fromDay, toDay] overlaps the predicted next period (± 2 days of uncertainty). */
    fun overlapsTrip(l: List<Entry>, fromDay: Long, toDay: Long): Boolean {
        val n = nextStart(l) ?: return false
        val len = averageLength(l) ?: 5
        return n - 2 <= toDay && n + len + 2 >= fromDay
    }
    fun open(l: List<Entry>): Entry? = l.lastOrNull { it.endDay == null }
}

/** A short numeric PIN for a private section, stored as a salted PBKDF2 hash (never the PIN). */
object SectionPin {
    fun valid(pin: String) = pin.length in 4..8 && pin.all { it in '0'..'9' }
    fun hash(pin: String, salt: ByteArray, iterations: Int = 20_000): ByteArray {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        return javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    }
    fun matches(pin: String, salt: ByteArray, expected: ByteArray) = java.security.MessageDigest.isEqual(hash(pin, salt), expected)
}

/** N9: picture communication board (AAC). Six groups; each card has a Persian and an Arabic label. */
object Aac {
    enum class Group { PAIN, FOOD, TOILET, LOST, MEDICINE, HELP }
    data class Card(val id: String, val group: Group, val icon: Int, val fa: String, val ar: String, val en: String)
}

/** N11: cooked-food timer and ORS amounts (WHO treatment plan A). */
object FoodSafety {
    /** Nutrition expert on IRIB (Mordad 1405): in Karbala heat keep cooked food at most one hour. */
    const val HOLD_MS = 60L * 60 * 1000
    fun dueAt(gotAtMs: Long) = gotAtMs + HOLD_MS
    fun minutesLeft(gotAtMs: Long, now: Long) = ((dueAt(gotAtMs) - now) / 60_000L).coerceAtLeast(0)

    enum class Age { UNDER2, TWO_TO_TEN, OVER10 }
    /** ml of ORS after each loose stool (low, high; high = null means "as much as wanted") and the guide amount per day. */
    fun orsPerStool(a: Age): Pair<Int, Int?> = when (a) { Age.UNDER2 -> 50 to 100; Age.TWO_TO_TEN -> 100 to 200; Age.OVER10 -> 200 to null }
    fun orsPerDayMl(a: Age): Int = when (a) { Age.UNDER2 -> 500; Age.TWO_TO_TEN -> 1000; Age.OVER10 -> 2000 }
    /** Guide total for [stools] loose stools so far today (lower bound; adults drink as much as they want). */
    fun orsSoFarMl(a: Age, stools: Int): IntRange { val (lo, hi) = orsPerStool(a); return (lo * stools)..((hi ?: lo) * stools) }
    /** Sachets needed for the daily guide amount, for a sachet made up to [sachetMl] (WHO sachet = 1000 ml). */
    fun sachetsPerDay(a: Age, sachetMl: Int = 1000): Int = Math.ceil(orsPerDayMl(a).toDouble() / sachetMl.coerceAtLeast(100)).toInt()
    /** Prepared ORS is kept at most 24 h at room temperature. */
    const val ORS_KEEP_H = 24
}

/** N12: cool-hours walking planner. Walks only between (maghrib − [preMin]) and (sunrise + [postMin]). */
object CoolWalk {
    data class Leg(val startMs: Long, val endMs: Long, val km: Double)
    data class Plan(val legs: List<Leg>, val totalKm: Double, val feasible: Boolean, val shortKm: Double)

    /**
     * [remainingKm] to walk, [paceKmh] moving speed, [arriveBy] deadline, [nights] = list of (maghribMs, nextSunriseMs) from now on.
     * Each night walks at most [maxHoursPerNight] hours of movement; every hour includes a [restMinPerHour]-minute rest.
     */
    fun plan(remainingKm: Double, paceKmh: Double, now: Long, arriveBy: Long, nights: List<Pair<Long, Long>>,
             maxHoursPerNight: Double = 7.0, restMinPerHour: Int = 10, preMin: Int = 60, postMin: Int = 60): Plan {
        val pace = paceKmh.coerceIn(1.5, 7.0)
        var left = remainingKm.coerceAtLeast(0.0)
        val legs = ArrayList<Leg>()
        val moveFrac = (60.0 - restMinPerHour.coerceIn(0, 30)) / 60.0
        for ((maghrib, sunrise) in nights) {
            if (left <= 0.01) break
            val winStart = maxOf(now, maghrib - preMin * 60_000L)
            val winEnd = minOf(arriveBy, sunrise + postMin * 60_000L)
            if (winEnd - winStart < 20 * 60_000L) continue
            val wallH = (winEnd - winStart) / 3_600_000.0
            val moveH = minOf(wallH * moveFrac, maxHoursPerNight)
            val km = minOf(left, moveH * pace)
            val durMs = (km / pace / moveFrac * 3_600_000.0).toLong()
            legs += Leg(winStart, winStart + durMs, km)
            left -= km
        }
        val total = legs.sumOf { it.km }
        return Plan(legs, total, left <= 0.01, left.coerceAtLeast(0.0))
    }

    /** Remaining kilometres between two pole numbers (poles ≈ 50 m apart on the Najaf–Karbala road). */
    fun kmBetweenPoles(from: Int, to: Int) = Math.abs(to - from) * 0.05
}

/** N8 + N13: pilgrim-reported access points on the mesh (signed, 24 h, others confirm or deny like hazards). */
object AccessPoint {
    const val TTL_MS = 24L * 60 * 60 * 1000
    val TYPES = listOf("wc_lend", "wc_repair", "women", "ramp")
    fun valid(p: JSONObject): Boolean = p.optString("ty") in TYPES && p.has("lat") && p.has("lon") &&
        p.optDouble("lat") in 29.0..37.5 && p.optDouble("lon") in 38.5..49.6 && p.optString("note").length <= 200
}

/** N13: «help with a wheelchair» request (P2) for volunteers with the medic or helper role. */
object Assist {
    const val TTL_MS = 2L * 60 * 60 * 1000
    val KINDS = listOf("push", "carry", "repair", "escort")
    val ACTS = listOf("claim", "close")
    fun valid(p: JSONObject): Boolean = p.optString("k") in KINDS && p.optString("note").length <= 200 &&
        (!p.has("lat") || (p.optDouble("lat") in 29.0..37.5 && p.optDouble("lon") in 38.5..49.6))
    fun actValid(p: JSONObject) = p.optString("act") in ACTS && p.optString("aid").length in 16..128
    /** Only the requester can close; anyone else's close is ignored. Latest claim names the helper. */
    data class State(val closed: Boolean, val helper: String?)
    fun state(requester: String, acts: List<Triple<String, String, Long>>): State {   // (signer, act, at)
        val closed = acts.any { it.second == "close" && it.first == requester }
        val helper = acts.filter { it.second == "claim" && it.first != requester }.maxByOrNull { it.third }?.first
        return State(closed, helper)
    }
    /** Volunteers within 3 km get a notification (unknown position: notify). */
    fun shouldNotify(volunteer: Boolean, distanceM: Double?) = volunteer && (distanceM == null || distanceM <= 3_000)
}

/** N10: phone identifiers kept privately (IMEI cannot be read by apps on Android 10+; the user types it from *#06#). */
object DeviceIds {
    /** IMEI: 15 digits with a valid Luhn check digit. */
    fun imeiValid(s: String): Boolean {
        if (s.length != 15 || !s.all { it.isDigit() }) return false
        var sum = 0
        for (i in 0 until 15) { var d = s[i] - '0'; if (i % 2 == 1) { d *= 2; if (d > 9) d -= 9 }; sum += d }
        return sum % 10 == 0
    }
    const val DIAL_CODE = "*#06#"
}

/** Day helper used by the planner and the cycle calendar (local calendar day start). */
fun startOfDay(ms: Long, tz: TimeZone = TimeZone.getDefault()): Long = Calendar.getInstance(tz).apply {
    timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis
