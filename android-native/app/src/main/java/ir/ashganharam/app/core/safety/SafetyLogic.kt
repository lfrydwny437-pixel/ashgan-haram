package ir.ashganharam.app.core.safety

import org.json.JSONArray
import org.json.JSONObject

/**
 * Personal-safety logic of v1.7 (roadmap §1, features 1–10). Pure Kotlin, unit-tested (SafetyTest).
 */

/** The "I'm lost" card (feature 1) and the medical profile (feature 4). Shown in Persian AND Arabic. */
data class LostCard(
    val name: String = "",
    val caravan: String = "",
    val meetingPoint: String = "",
    val leaderPhone: String = "",
    val showOnLockScreen: Boolean = false,
    val includeMedical: Boolean = false,
) {
    fun isEmpty() = name.isBlank() && caravan.isBlank() && meetingPoint.isBlank() && leaderPhone.isBlank()

    fun toJson(): JSONObject = JSONObject().put("n", name).put("c", caravan).put("m", meetingPoint).put("p", leaderPhone)
        .put("lock", showOnLockScreen).put("med", includeMedical)

    /** Lines for the lock-screen notification: Persian and Arabic, readable by an Iraqi helper. */
    fun lines(medical: MedicalProfile?): List<String> = buildList {
        add("گم شده‌ام — أنا تائه")
        if (name.isNotBlank()) add("نام / الاسم: $name")
        if (caravan.isNotBlank()) add("کاروان / القافلة: $caravan")
        if (meetingPoint.isNotBlank()) add("محل قرار / مكان اللقاء: $meetingPoint")
        if (leaderPhone.isNotBlank()) add("مدیر کاروان / مسؤول القافلة: ${Phone.clean(leaderPhone)}")
        if (includeMedical && medical != null && !medical.isEmpty()) add(medical.oneLine())
    }

    companion object {
        fun parse(s: String?): LostCard = runCatching {
            val o = JSONObject(s ?: return LostCard())
            LostCard(o.optString("n").take(60), o.optString("c").take(60), o.optString("m").take(120), o.optString("p").take(24),
                o.optBoolean("lock"), o.optBoolean("med"))
        }.getOrDefault(LostCard())
    }
}

object Phone {
    /** Keeps digits, a leading +, spaces; converts Persian/Arabic digits to ASCII so the dialer understands them. */
    fun clean(s: String): String {
        val ascii = s.map { c -> when (c) { in '۰'..'۹' -> '0' + (c - '۰'); in '٠'..'٩' -> '0' + (c - '٠'); else -> c } }.joinToString("")
        return ascii.filterIndexed { i, c -> c.isDigit() || c == ' ' || (c == '+' && i == 0) }.trim().take(20)
    }
    fun valid(s: String) = clean(s).count { it.isDigit() } in 7..15
}

data class MedicalProfile(
    val bloodType: String = "",
    val allergies: String = "",
    val medications: String = "",
    val conditions: String = "",
    /** Explicit consent to attach this to a help request (SOS). */
    val attachToSos: Boolean = false,
) {
    fun isEmpty() = bloodType.isBlank() && allergies.isBlank() && medications.isBlank() && conditions.isBlank()
    fun toJson(): JSONObject = JSONObject().put("b", bloodType).put("a", allergies).put("d", medications).put("c", conditions).put("sos", attachToSos)
    fun oneLine(): String = buildList {
        if (bloodType.isNotBlank()) add("گروه خون/فصيلة الدم $bloodType")
        if (allergies.isNotBlank()) add("حساسیت/حساسية: $allergies")
        if (medications.isNotBlank()) add("دارو/دواء: $medications")
        if (conditions.isNotBlank()) add("بیماری/مرض: $conditions")
    }.joinToString(" • ").take(300)

    /** Compact field for the SOS payload ("med"), only with consent. */
    fun sosField(): String? = if (attachToSos && !isEmpty()) oneLine() else null

    companion object {
        val BLOOD_TYPES = listOf("O+", "O−", "A+", "A−", "B+", "B−", "AB+", "AB−")
        fun parse(s: String?): MedicalProfile = runCatching {
            val o = JSONObject(s ?: return MedicalProfile())
            MedicalProfile(o.optString("b").take(4), o.optString("a").take(120), o.optString("d").take(160), o.optString("c").take(160), o.optBoolean("sos"))
        }.getOrDefault(MedicalProfile())
    }
}

/** A dependent (child / elderly companion) with a printable QR card (feature 2). */
data class Dependent(val id: String, val name: String, val kind: Kind, val age: String, val note: String, val caravan: String, val leaderPhone: String, val leaderKey: String) {
    enum class Kind { CHILD, ELDER }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("n", name).put("k", kind.name).put("age", age).put("note", note)
        .put("c", caravan).put("p", leaderPhone).put("key", leaderKey)

    /** QR text: a link the app opens (private message to the leader) and that any QR reader shows as readable text. */
    fun qrText(): String = buildString {
        append(QR_PREFIX)
        append("n=").append(enc(name)).append("&c=").append(enc(caravan)).append("&p=").append(enc(Phone.clean(leaderPhone)))
        if (leaderKey.isNotBlank()) append("&k=").append(enc(leaderKey))
        append("&t=").append(if (kind == Kind.CHILD) "c" else "e")
    }

    companion object {
        const val QR_PREFIX = "ashgan://dep?"
        private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
        private fun dec(s: String) = java.net.URLDecoder.decode(s, "UTF-8")

        data class Scanned(val name: String, val caravan: String, val phone: String, val leaderKey: String?, val child: Boolean)

        fun parseQr(text: String): Scanned? = runCatching {
            if (!text.startsWith(QR_PREFIX)) return null
            val m = text.removePrefix(QR_PREFIX).split('&').mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to dec(it[1]) } }.toMap()
            val name = m["n"]?.take(60) ?: return null
            Scanned(name, m["c"].orEmpty().take(60), Phone.clean(m["p"].orEmpty()), m["k"]?.takeIf { it.length in 16..256 }, m["t"] != "e")
        }.getOrNull()

        fun listToJson(l: List<Dependent>) = JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()
        fun listFrom(s: String?): List<Dependent> = runCatching {
            val a = JSONArray(s ?: return emptyList())
            (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
                Dependent(o.getString("id"), o.optString("n"), runCatching { Kind.valueOf(o.optString("k")) }.getOrDefault(Kind.CHILD), o.optString("age"),
                    o.optString("note"), o.optString("c"), o.optString("p"), o.optString("key"))
            }
        }.getOrDefault(emptyList())
    }
}

/** International Morse for SOS and short words (feature 5). Unit = one dot. */
object Morse {
    private val TABLE = mapOf('S' to "...", 'O' to "---", 'A' to ".-", 'B' to "-...", 'C' to "-.-.", 'D' to "-..", 'E' to ".", 'F' to "..-.", 'G' to "--.", 'H' to "....",
        'I' to "..", 'J' to ".---", 'K' to "-.-", 'L' to ".-..", 'M' to "--", 'N' to "-.", 'P' to ".--.", 'Q' to "--.-", 'R' to ".-.", 'T' to "-", 'U' to "..-",
        'V' to "...-", 'W' to ".--", 'X' to "-..-", 'Y' to "-.--", 'Z' to "--..")

    /** On/off durations in ms, starting with ON. Dot 1u, dash 3u, gap 1u, letter gap 3u, word gap 7u. */
    fun timings(text: String, unitMs: Long = 200): List<Long> {
        val out = mutableListOf<Long>()
        val words = text.uppercase().split(' ').filter { it.isNotBlank() }
        words.forEachIndexed { wi, w ->
            val letters = w.mapNotNull { TABLE[it] }
            letters.forEachIndexed { li, code ->
                code.forEachIndexed { si, c ->
                    out += (if (c == '.') 1 else 3) * unitMs
                    out += (if (si < code.length - 1) 1 else if (li < letters.size - 1) 3 else if (wi < words.size - 1) 7 else 7) * unitMs
                }
            }
        }
        return out
    }
}

/** Fall detection (feature 7): free fall (< 0.5 g) → impact (> 2.5 g) within 1 s → stillness for [STILL_MS]. */
class FallDetector(private val stillMs: Long = 10_000) {
    enum class State { IDLE, FREE_FALL, IMPACT, FALLEN }
    var state = State.IDLE; private set
    private var t0 = 0L
    private var lastMove = 0L

    /** [g] = acceleration magnitude in units of g. Returns true once, when a fall is confirmed. */
    fun onSample(g: Double, t: Long): Boolean {
        when (state) {
            State.IDLE -> if (g < 0.5) { state = State.FREE_FALL; t0 = t }
            State.FREE_FALL -> when {
                g > 2.5 -> { state = State.IMPACT; t0 = t; lastMove = t }
                t - t0 > 1000 -> state = State.IDLE
            }
            State.IMPACT -> {
                if (kotlin.math.abs(g - 1.0) > 0.35 && t - t0 > 1500) lastMove = t
                if (t - lastMove > stillMs && t - t0 > stillMs) { state = State.FALLEN; return true }
                if (t - t0 > 60_000) state = State.IDLE
            }
            State.FALLEN -> {}
        }
        return false
    }
    fun reset() { state = State.IDLE }
}

/** "If I'm not back by…" timer (feature 8). */
object ReturnTimer {
    const val MIN_MS = 15L * 60 * 1000
    const val MAX_MS = 24L * 60 * 60 * 1000
    fun dueAt(now: Long, durationMs: Long) = now + durationMs.coerceIn(MIN_MS, MAX_MS)
    /** A reminder 10 minutes before (or halfway for short timers). */
    fun reminderAt(start: Long, due: Long) = maxOf(start, due - minOf(10L * 60 * 1000, (due - start) / 2))
    fun overdue(due: Long, now: Long) = due in 1..now
}

/** Hidden SOS by pressing power 5 times (feature 9): 5 screen on/off changes within 4 s. */
class PowerPressCounter(private val needed: Int = 5, private val windowMs: Long = 4_000, private val cooldownMs: Long = 30_000) {
    private val times = ArrayDeque<Long>()
    private var lastFire = -cooldownMs
    fun onToggle(t: Long): Boolean {
        times.addLast(t)
        while (times.isNotEmpty() && t - times.first() > windowMs) times.removeFirst()
        if (times.size >= needed && t - lastFire >= cooldownMs) { times.clear(); lastFire = t; return true }
        return false
    }
}

/** Siren / whistle samples (feature 6): a sweep between 2.5 and 3.5 kHz, 16-bit PCM. */
object Siren {
    fun samples(sampleRate: Int = 22050, seconds: Double = 1.0, lowHz: Double = 2500.0, highHz: Double = 3500.0, sweepHz: Double = 2.0): ShortArray {
        val n = (sampleRate * seconds).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val f = lowHz + (highHz - lowHz) * (0.5 + 0.5 * kotlin.math.sin(2 * Math.PI * sweepHz * t))
            phase += 2 * Math.PI * f / sampleRate
            out[i] = (kotlin.math.sin(phase) * Short.MAX_VALUE * 0.95).toInt().toShort()
        }
        return out
    }
}
