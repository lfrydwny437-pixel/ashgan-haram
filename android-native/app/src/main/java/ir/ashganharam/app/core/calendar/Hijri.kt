package ir.ashganharam.app.core.calendar

/**
 * Tabular (arithmetic, "Kuwaiti") Islamic calendar — works on every Android version (ICU's IslamicCalendar needs API 24).
 * The real start of a lunar month depends on moon sighting and can differ by a day or two, so the user can shift
 * it by −2…+2 days. Pure, unit-tested (CalendarTest).
 */
object Hijri {
    data class Date(val year: Int, val month: Int, val day: Int)

    val MONTHS_FA = listOf("محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی", "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان", "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجه")
    val MONTHS_AR = listOf("محرّم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوّال", "ذو القعدة", "ذو الحجة")
    val MONTHS_EN = listOf("Muharram", "Safar", "Rabi' I", "Rabi' II", "Jumada I", "Jumada II", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah")

    /** Julian Day Number of a Gregorian date. */
    fun jdn(y: Int, m: Int, d: Int): Long {
        val a = (14 - m) / 12; val yy = y + 4800 - a; val mm = m + 12 * a - 3
        return d + (153 * mm + 2) / 5 + 365L * yy + yy / 4 - yy / 100 + yy / 400 - 32045
    }

    fun gregorian(jdn: Long): Triple<Int, Int, Int> {
        val a = jdn + 32044; val b = (4 * a + 3) / 146097; val c = a - 146097 * b / 4
        val d = (4 * c + 3) / 1461; val e = c - 1461 * d / 4; val m = (5 * e + 2) / 153
        return Triple((100 * b + d - 4800 + m / 10).toInt(), (m + 3 - 12 * (m / 10)).toInt(), (e - (153 * m + 2) / 5 + 1).toInt())
    }

    fun fromJdn(jdn: Long): Date {
        var l = jdn - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val m = (24 * l) / 709; val d = l - (709 * m) / 24; val y = 30 * n + j - 30
        return Date(y.toInt(), m.toInt(), d.toInt())
    }

    fun toJdn(h: Date): Long = (11L * h.year + 3) / 30 + 354L * h.year + 30L * h.month - (h.month - 1) / 2 + h.day + 1948440 - 385

    /** Hijri date of a moment in a time zone, with the user's correction in days. */
    fun of(epochMs: Long, zone: java.util.TimeZone, offsetDays: Int = 0): Date {
        val c = java.util.Calendar.getInstance(zone).apply { timeInMillis = epochMs }
        return fromJdn(jdn(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)) + offsetDays)
    }

    /** Whole days from today (local) until the next 20 Safar (Arbaeen); 0 = today. */
    fun daysToArbaeen(epochMs: Long, zone: java.util.TimeZone, offsetDays: Int = 0): Int {
        val c = java.util.Calendar.getInstance(zone).apply { timeInMillis = epochMs }
        val today = jdn(c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
        val h = fromJdn(today + offsetDays)
        var target = toJdn(Date(h.year, 2, 20)) - offsetDays
        if (target < today) target = toJdn(Date(h.year + 1, 2, 20)) - offsetDays
        return (target - today).toInt()
    }

    /** Special nights/days (feature 45 uses this too). */
    fun occasion(h: Date, weekdayIsThursday: Boolean): String? = when {
        h.month == 2 && h.day == 20 -> "arbaeen"
        h.month == 1 && h.day == 10 -> "ashura"
        h.month == 9 && h.day in 19..23 -> "qadr"
        weekdayIsThursday -> "jumuah_eve"
        else -> null
    }
}
