package ir.ashganharam.app.core.walk

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt

/** Walking & finding each other (roadmap §1, features 12–23). Pure Kotlin, unit-tested (WalkTest). */

private fun dist(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2).let { it * it } + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
    return 2 * r * Math.asin(sqrt(a.coerceIn(0.0, 1.0)))
}

/**
 * Feature 12: «عمود من». The estimated pole points of the Najaf–Karbala road (map asset, ~50 m apart, numbers fitted to
 * the distance along the road) → nearest pole. Always labelled as an estimate.
 */
class PoleIndex(private val poles: List<Triple<Int, Double, Double>>) {
    data class Hit(val pole: Int, val offRoadM: Double)
    val size get() = poles.size

    fun nearest(lat: Double, lon: Double, maxOffRoadM: Double = 300.0): Hit? {
        if (poles.isEmpty()) return null
        // fast pre-filter on degrees, then exact distance
        var best: Triple<Int, Double, Double>? = null; var bestD = Double.MAX_VALUE
        for (p in poles) {
            val dd = abs(p.second - lat) + abs(p.third - lon)
            if (dd > 0.05) continue
            val d = dist(lat, lon, p.second, p.third)
            if (d < bestD) { bestD = d; best = p }
        }
        return best?.takeIf { bestD <= maxOffRoadM }?.let { Hit(it.first, bestD) }
    }

    /** Position of a pole (to walk to "pole 850"). */
    fun position(n: Int): Pair<Double, Double>? = poles.firstOrNull { it.first == n }?.let { it.second to it.third }

    companion object {
        /** Parses pole points ({"kind":"pole","n":…}) from the corridors GeoJSON. */
        fun fromGeoJson(json: String): PoleIndex = runCatching {
            val fs = org.json.JSONObject(json).getJSONArray("features")
            val out = ArrayList<Triple<Int, Double, Double>>()
            for (i in 0 until fs.length()) {
                val f = fs.getJSONObject(i); val p = f.optJSONObject("properties") ?: continue
                if (p.optString("kind") != "pole") continue
                val c = f.getJSONObject("geometry").getJSONArray("coordinates")
                out += Triple(p.getInt("n"), c.getDouble(1), c.getDouble(0))
            }
            PoleIndex(out)
        }.getOrDefault(PoleIndex(emptyList()))
    }
}

/**
 * Feature 20: Open Location Code ("Plus Code"), implemented from the public specification
 * (github.com/google/open-location-code, Apache-2.0). 10 digits ≈ 14 m; 11 digits ≈ 3 m.
 */
object PlusCode {
    private const val ALPHABET = "23456789CFGHJMPQRVWX"
    private const val SEP = '+'

    fun encode(lat0: Double, lon0: Double, length: Int = 11): String {
        require(length in 10..11)
        val lat = lat0.coerceIn(-90.0, 90.0 - 1e-9)
        var lon = lon0; while (lon < -180) lon += 360.0; while (lon >= 180) lon -= 360.0
        // units of 1/40000° latitude and 1/32000° longitude (5 pairs = 1/8000°, then a 5 × 4 grid cell)
        val latFine = floor((lat + 90) * 40000.0 + 1e-7).toLong()
        val lngFine = floor((lon + 180) * 32000.0 + 1e-7).toLong()
        var la = latFine / 5; var lo = lngFine / 4
        val pairs = CharArray(10)
        for (i in 4 downTo 0) { pairs[i * 2] = ALPHABET[(la % 20).toInt()]; pairs[i * 2 + 1] = ALPHABET[(lo % 20).toInt()]; la /= 20; lo /= 20 }
        val s = StringBuilder(12)
        for (i in 0 until 8) s.append(pairs[i])
        s.append(SEP).append(pairs[8]).append(pairs[9])
        if (length == 11) s.append(ALPHABET[(latFine % 5).toInt() * 4 + (lngFine % 4).toInt()])
        return s.toString()
    }

    /** Centre of a full code (for tests and "go to this code"). */
    fun decode(code: String): Pair<Double, Double>? = runCatching {
        val c = code.uppercase().replace("+", "")
        require(c.length in 10..11 && c.all { it in ALPHABET })
        var lat = -90.0; var lon = -180.0; var step = 20.0
        for (i in 0 until 5) {
            lat += ALPHABET.indexOf(c[i * 2]) * step; lon += ALPHABET.indexOf(c[i * 2 + 1]) * step
            if (i < 4) step /= 20
        }
        var hLat = step; var hLon = step
        if (c.length == 11) {
            val d = ALPHABET.indexOf(c[10]); hLat = step / 5; hLon = step / 4
            lat += (d / 4) * hLat; lon += (d % 4) * hLon
        }
        (lat + hLat / 2) to (lon + hLon / 2)
    }.getOrNull()

    /** The short form people say: last 4+ digits and the city ("8H7R+4C کربلا"). */
    fun short(code: String, place: String) = code.substring(4) + " " + place
}

/** Feature 13: a simple step detector from accelerometer magnitude (fallback when TYPE_STEP_COUNTER is missing). */
class StepDetector(private val threshold: Double = 11.2, private val minGapMs: Long = 280) {
    var steps = 0L; private set
    private var above = false
    private var lastStep = 0L
    private var smooth = 9.81

    fun onSample(magnitude: Double, t: Long): Boolean {
        smooth = smooth * 0.8 + magnitude * 0.2
        if (!above && smooth > threshold && t - lastStep > minGapMs) { above = true; lastStep = t; steps++; return true }
        if (above && smooth < threshold - 1.2) above = false
        return false
    }
}

/** A recorded GPS point. */
data class TrackPoint(val lat: Double, val lon: Double, val t: Long, val acc: Float = 0f)

object Track {
    /** Total distance, ignoring jumps implausible for walking (> 15 m/s, i.e. a bad fix). */
    fun distanceM(points: List<TrackPoint>): Double {
        var d = 0.0
        for (i in 1 until points.size) {
            val a = points[i - 1]; val b = points[i]
            val s = dist(a.lat, a.lon, b.lat, b.lon); val dt = (b.t - a.t).coerceAtLeast(1) / 1000.0
            if (s / dt <= 15) d += s
        }
        return d
    }

    /**
     * Feature 14: the pilgrim's own pace INCLUDING rests — distance over elapsed time in the last [windowMs] —
     * so the ETA reflects how this person really walks. Null until 10 minutes / 300 m of data.
     */
    fun paceMps(points: List<TrackPoint>, now: Long, windowMs: Long = 3 * 3600_000L): Double? {
        val recent = points.filter { now - it.t <= windowMs }
        if (recent.size < 2) return null
        val span = recent.last().t - recent.first().t
        val d = distanceM(recent)
        if (span < 10 * 60_000 || d < 300) return null
        return d / (span / 1000.0)
    }

    fun etaMs(remainingM: Double, paceMps: Double?): Long? = paceMps?.takeIf { it > 0.05 }?.let { (remainingM / it * 1000).toLong() }

    /** GPX 1.1 for export (feature 15). */
    fun gpx(points: List<TrackPoint>, name: String): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<gpx version=\"1.1\" creator=\"Ashgan Haram\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        append("<trk><name>").append(name.replace("&", "&amp;").replace("<", "&lt;")).append("</name><trkseg>\n")
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        points.forEach { p -> append("<trkpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time></trkpt>\n".format(java.util.Locale.US, p.lat, p.lon, fmt.format(java.util.Date(p.t)))) }
        append("</trkseg></trk>\n</gpx>\n")
    }

    /** Arrow angle on screen: bearing to target minus the phone's heading (degrees, 0 = straight ahead). */
    fun arrowDeg(bearingToTarget: Double, heading: Double): Double = ((bearingToTarget - heading) % 360 + 360) % 360
}

/** Features 17 and 18: separation alert and automatic «I've arrived» at the meeting point, with hysteresis. */
class SeparationWatch(private val thresholdM: Double, private val arriveM: Double = 60.0) {
    enum class Event { SEPARATED, BACK, ARRIVED }
    private var separated = false
    private var inside: Boolean? = null

    fun update(distanceM: Double): Event? {
        var ev: Event? = null
        if (!separated && distanceM > thresholdM) { separated = true; ev = Event.SEPARATED }
        else if (separated && distanceM < thresholdM * 0.8) { separated = false; ev = Event.BACK }
        val nowInside = distanceM <= arriveM
        val was = inside
        inside = if (nowInside) true else if (distanceM > arriveM * 2) false else was
        if (was == false && nowInside) ev = Event.ARRIVED
        return ev
    }
}

/** Feature 19: roll call tally. */
object RollCall {
    enum class State { PRESENT, ABSENT }
    data class Row(val key: String, val name: String, val state: State, val lastSeenMs: Long?)

    fun tally(members: List<Pair<String, String>>, replies: Map<String, Long>, lastSeen: Map<String, Long>, leaderKey: String): List<Row> =
        members.filter { it.first != leaderKey }.map { (k, n) ->
            Row(k, n, if (replies.containsKey(k)) State.PRESENT else State.ABSENT, replies[k] ?: lastSeen[k])
        }.sortedWith(compareBy({ it.state != State.ABSENT }, { it.name }))
}

/** Feature 21: SMS text (no SMS permission: the user's own messaging app sends it). */
object LocationText {
    fun sms(lat: Double, lon: Double, plus: String, pole: Int?, note: String = ""): String = buildString {
        append("موقعیت من / موقعي: ").append(plus)
        if (pole != null) append(" • عمود ").append(pole).append(" (تخمینی/تقريبي)")
        append("\nhttps://maps.google.com/?q=%.6f,%.6f".format(java.util.Locale.US, lat, lon))
        append("\ngeo:%.6f,%.6f".format(java.util.Locale.US, lat, lon))
        if (note.isNotBlank()) append("\n").append(note.take(120))
    }
}

/** Feature 22: drafts to send once the internet is back. */
data class Draft(val id: String, val to: String, val text: String, val atMs: Long, val sent: Boolean = false) {
    fun toJson() = org.json.JSONObject().put("id", id).put("to", to).put("t", text).put("at", atMs).put("s", sent)
    companion object {
        fun listFrom(s: String?): List<Draft> = runCatching {
            val a = org.json.JSONArray(s ?: return emptyList())
            (0 until a.length()).map { a.getJSONObject(it) }.map { Draft(it.getString("id"), it.optString("to"), it.optString("t"), it.optLong("at"), it.optBoolean("s")) }
        }.getOrDefault(emptyList())
        fun listToJson(l: List<Draft>) = org.json.JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
    }
}
