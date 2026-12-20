package ir.ashganharam.app.core.pilgrim

import org.json.JSONArray
import org.json.JSONObject

/**
 * Pilgrim problems research, priority 1 (N1–N7). Pure logic and sourced data, unit-tested.
 * Every fact carries its source and the date the source was published; places not checked on the ground are
 * marked unverified in the UI.
 */

data class Source(val title: String, val url: String, val date: String)

/** N1: Iranian services in Iraq. */
object IranServices {
    val SRC_128 = Source("خبرگزاری حوزه — توصیه‌های کمیتهٔ سیاسی و کنسولی ستاد اربعین", "https://www.hawzahnews.com/news/1411471/", "۷ مرداد ۱۴۰۵")
    val SRC_117 = Source("میزان — اطلاعیهٔ شمارهٔ ۷ ستاد مرکزی اربعین", "https://www.mizanonline.ir/fa/news/4910076/", "۴ مرداد ۱۴۰۵")
    val SRC_ADDR = Source("همشهری آنلاین — بی‌گذرنامه نمی‌مانید", "https://www.hamshahrionline.ir/news/785542/", "۱۱ شهریور ۱۴۰۲")
    const val OSM = "OpenStreetMap (ODbL)"

    data class Office(
        val id: String, val fa: String, val ar: String, val en: String, val city: String,
        val address: String?, val phone: String?, val lat: Double?, val lon: Double?, val osmRef: String?,
    )

    /** Year-round missions (hawzah 1405) with addresses/phones where the 1402 source gives them; pins only where OSM has the office. */
    val OFFICES = listOf(
        Office("bgd", "سفارت ایران در بغداد", "سفارة إيران في بغداد", "Embassy of Iran, Baghdad", "بغداد",
            "منطقهٔ صالحیه، کراده مریم، محلهٔ ۲۲۲، کوچهٔ ۱۹، پلاک ۳۵", "کد عراق ۰۰۹۶۴، کد بغداد ۱: ۸۸۵۳۷۱۴ / ۸۸۵۳۵۷۴ / ۵۳۷۶۳۳۹ / ۵۳۷۶۳۴۰", 33.3247059, 44.3887836, "node/10853813923"),
        Office("kbl", "سرکنسولگری ایران در کربلا", "القنصلية العامة الإيرانية في كربلاء", "Consulate General of Iran, Karbala", "کربلا",
            "خیابان مرکزی (منبع ۱۴۰۲)؛ نقشهٔ OSM: شارع الاسکان", "کد کربلا ۳۲: ۳۲۲۹۰۵", 32.5915939, 44.0210114, "relation/9149158"),
        Office("njf", "سرکنسولگری ایران در نجف", "القنصلية العامة الإيرانية في النجف", "Consulate General of Iran, Najaf", "نجف",
            "منطقهٔ حی السعد، خیابان ۶۰", "۷۸۱۴۱۳۲۸۲۱ / ۷۸۱۴۱۳۲۸۱۹", null, null, null),
        Office("bsr", "سرکنسولگری ایران در بصره", "القنصلية العامة الإيرانية في البصرة", "Consulate General of Iran, Basra", "بصره",
            "براضعیه، خیابان السراجی، جادهٔ ابوالخصیب", "کد بصره ۴۰: ۶۶۷۵۲۲۴۳ / ۶۱۱۵۷۸۰۱", null, null, null),
        Office("erb", "سرکنسولگری ایران در اربیل", "القنصلية العامة الإيرانية في أربيل", "Consulate General of Iran, Erbil", "اربیل", null, null, null, null, null),
        Office("sul", "سرکنسولگری ایران در سلیمانیه", "القنصلية العامة الإيرانية في السليمانية", "Consulate General of Iran, Sulaymaniyah", "سلیمانیه", null, null, null, null, null),
    )

    /** Temporary Arbaeen consular offices (hawzah 1405): lost passports are handled here, no need to go to a consulate. */
    val ARBAEEN_OFFICES_FA = listOf("کربلا", "نجف", "کاظمین", "سامرا", "مسیر مرز خسروی", "منطقهٔ حسینیه", "پایانه‌های مرزی")

    fun dialUri(number: String) = "tel:" + number.filter { it.isDigit() || it == '+' }
}

/** N3: land borders, entry stamp, 30-day stay and «return through the same border». */
object Borders {
    data class Crossing(val id: String, val fa: String, val iraqSide: String, val lat: Double, val lon: Double, val osmRef: String)
    /** Points from OSM (Nominatim), radius [RADIUS_M] around them. */
    val CROSSINGS = listOf(
        Crossing("mehran", "مهران", "زرباطیه", 33.1208538, 46.0531422, "way/1044090770"),
        Crossing("shalamcheh", "شلمچه", "شلمچه (عراق)", 30.5020774, 48.0461860, "node/4725573038"),
        Crossing("chazabeh", "چذابه", "الشیب", 31.8523857, 47.8064997, "node/6850254652"),
        Crossing("khosravi", "خسروی", "المنذریه", 34.3893639, 45.4728744, "node/831507652"),
    )
    const val RADIUS_M = 8_000.0
    const val STAY_DAYS = 30
    const val WARN_DAY = 25
    private const val DAY = 24L * 60 * 60 * 1000

    fun near(lat: Double, lon: Double, dist: (Double, Double, Double, Double) -> Double): Crossing? =
        CROSSINGS.map { it to dist(lat, lon, it.lat, it.lon) }.filter { it.second <= RADIUS_M }.minByOrNull { it.second }?.first

    data class Trip(val entryAtMs: Long, val border: String, val stamped: Boolean)

    /** 1-based day of the stay (day 1 = entry day). */
    fun dayOfStay(t: Trip, now: Long) = ((now - t.entryAtMs) / DAY + 1).toInt().coerceAtLeast(1)
    fun daysLeft(t: Trip, now: Long) = STAY_DAYS - dayOfStay(t, now)
    fun mustWarn(t: Trip, now: Long) = dayOfStay(t, now) >= WARN_DAY

    enum class Ask { NONE, ENTRY, EXIT }
    /** What to ask when the phone is at a crossing: entry stamp on a new trip; exit when a trip of over a day is open. */
    fun ask(trip: Trip?, now: Long, lastAskMs: Long): Ask = when {
        now - lastAskMs < 12 * 60 * 60 * 1000L -> Ask.NONE
        trip == null || now - trip.entryAtMs > 45 * DAY -> Ask.ENTRY
        now - trip.entryAtMs > DAY -> Ask.EXIT
        else -> Ask.NONE
    }

    /** Passport must be valid at least 6 months (Mehr, Tir 1405). expiry = yyyy-MM-dd. */
    fun passportOk(expiry: String, now: Long): Boolean? {
        val m = Regex("""(\d{4})-(\d{2})-(\d{2})""").matchEntire(expiry.trim()) ?: return null
        val c = java.util.Calendar.getInstance().apply { timeInMillis = now; add(java.util.Calendar.MONTH, 6) }
        val e = java.util.Calendar.getInstance().apply { clear(); set(m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toInt()) }
        return !e.before(c)
    }

    fun tripToJson(t: Trip) = JSONObject().put("at", t.entryAtMs).put("b", t.border).put("s", t.stamped).toString()
    fun tripFrom(s: String?): Trip? = runCatching { JSONObject(s ?: return null).let { Trip(it.getLong("at"), it.getString("b"), it.optBoolean("s")) } }.getOrNull()
    val SRC_STAMP = IranServices.SRC_117
    val SRC_STAY = IranServices.SRC_128
    val SRC_PASSPORT = Source("خبرگزاری مهر — توضیحات پلیس دربارهٔ گذرنامهٔ اربعین", "https://www.mehrnews.com/news/6882164/", "۱۸ تیر ۱۴۰۵")
}

/** N4: announced fares (JSON in assets, versioned) and the Arabic fare-agreement card. */
object Fares {
    data class Route(val from: String, val to: String, val car: IntRange, val van: IntRange, val bus: IntRange)
    data class Table(val version: Int, val title: String, val source: Source, val routes: List<Route>)

    fun parse(json: String): Table? = runCatching {
        val o = JSONObject(json)
        fun r(a: JSONArray?) = a?.let { it.getInt(0)..it.getInt(1) } ?: throw IllegalArgumentException()
        val rs = o.getJSONArray("routes")
        Table(o.getInt("version"), o.getString("title"), o.getJSONObject("source").let { Source(it.getString("title"), it.getString("url"), it.getString("date")) },
            (0 until rs.length()).map { rs.getJSONObject(it) }.map { Route(it.getString("from"), it.getString("to"), r(it.optJSONArray("car")), r(it.optJSONArray("van")), r(it.optJSONArray("bus"))) })
    }.getOrNull()

    /** Paid fare vs announced range: -1 below, 0 inside, 1 above, 2 more than 1.5× the top. */
    fun compare(paid: Int, range: IntRange) = when { paid < range.first -> -1; paid <= range.last -> 0; paid <= range.last * 3 / 2 -> 1; else -> 2 }

    fun arabicDigits(n: Int) = "%,d".format(n).map { c -> if (c in '0'..'9') '٠' + (c - '0') else if (c == ',') '٬' else c }.joinToString("")
    fun agreementArabic(amount: Int, from: String, to: String) = "الأجرة المتفق عليها: " + arabicDigits(amount) + " دينار" +
        (if (from.isNotBlank()) " من $from" else "") + (if (to.isNotBlank()) " إلى $to" else "") + " — للشخص الواحد، قبل الركوب."

    data class Paid(val atMs: Long, val from: String, val to: String, val vehicle: String, val amount: Int)
    fun paidToJson(l: List<Paid>) = JSONArray().also { a -> l.forEach { a.put(JSONObject().put("at", it.atMs).put("f", it.from).put("t", it.to).put("v", it.vehicle).put("x", it.amount)) } }.toString()
    fun paidFrom(s: String?): List<Paid> = runCatching { JSONArray(s ?: "[]").let { a -> (0 until a.length()).map { a.getJSONObject(it).let { o -> Paid(o.getLong("at"), o.optString("f"), o.optString("t"), o.optString("v"), o.optInt("x")) } } } }.getOrDefault(emptyList())
}

/** N5: border queue report (TTL 1 h, confirmations like route hazards). */
object BorderQueue {
    const val TTL_MS = 60L * 60 * 1000
    val SIDES = listOf("in", "out")
    fun valid(p: JSONObject) = Borders.CROSSINGS.any { it.id == p.optString("b") } && p.optString("sd") in SIDES &&
        p.optInt("w", -1) in 0..24 * 60 && p.optString("note").length <= 200 && p.optString("ph").length <= 12_000
}

/** N6: «return companion» board (TTL 6 h, contact only by private message, no payments in the app). */
object RideBoard {
    const val TTL_MS = 6L * 60 * 60 * 1000
    val VEHICLES = listOf("car", "van", "bus")
    fun valid(p: JSONObject, now: Long) = p.optString("fr").trim().length in 2..60 && p.optString("to").trim().length in 2..60 &&
        p.optString("vh") in VEHICLES && p.optInt("st", -1) in 1..60 && p.optInt("fa", -1) in 0..100_000_000 &&
        p.optLong("dep") in (now - 12 * 3600_000L)..(now + 3 * 24 * 3600_000L) && p.optString("note").length <= 200
}

/** N7: medication card for pharmacies, the codeine ban, and how many pills to pack. */
object MedCard {
    val SRC_BAN = IranServices.SRC_128
    /** Lower-case keywords: Latin, Persian spellings, Arabic. */
    val BANNED = listOf("codeine", "کدئین", "کودئین", "کدیین", "كودايين", "كوديين", "acetaminophen codeine", "استامینوفن کدئین")
    fun banned(name: String): Boolean { val n = name.lowercase().replace('ي', 'ی').replace('ك', 'ک'); return BANNED.any { n.contains(it.replace('ي', 'ی').replace('ك', 'ک')) } }
    fun pillsNeeded(perDay: Int, days: Int, spareDays: Int = 3) = (perDay.coerceAtLeast(0)) * (days.coerceAtLeast(0) + spareDays.coerceAtLeast(0))
    fun arabicCard(generic: String, brand: String, dose: String) = "أحتاج هذا الدواء: " + generic.ifBlank { brand } +
        (if (brand.isNotBlank() && generic.isNotBlank()) " ($brand)" else "") + (if (dose.isNotBlank()) " — الجرعة: $dose" else "") + ". هل يتوفر لديكم هذا الدواء أو بديل بنفس المادة الفعالة؟"
}
