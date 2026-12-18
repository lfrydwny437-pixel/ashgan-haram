package ir.ashganharam.app.core.prayer

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Offline prayer-time calculation (standard astronomical method of praytimes.org, Hamid Zarrabi-Zadeh; public
 * formulae, re-implemented here) and Qibla bearing. Pure Kotlin, unit-tested (PrayerTimesTest).
 *
 * The results are CALCULATIONS: the app shows the method name with them and asks users to compare with the calendar of
 * their own marja/local authority (see assets/islamic/prayer/README.md).
 */
enum class PrayerMethod(val id: String, val fajr: Double, val isha: Double, val maghrib: Double, val jafariMidnight: Boolean) {
    /** Shia Ithna-Ashari, Leva Institute, Qom — the usual default for Shia pilgrims. */
    JAFARI("jafari", 16.0, 14.0, 4.0, true),
    /** Institute of Geophysics, University of Tehran. */
    TEHRAN("tehran", 17.7, 14.0, 4.5, true),
    /** Muslim World League (for comparison only). */
    MWL("mwl", 18.0, 17.0, 0.0, false);

    companion object { fun of(id: String?) = entries.firstOrNull { it.id == id } ?: JAFARI }
}

/** Times in minutes after local midnight (may exceed 1440 for midnight after 00:00). */
data class DayTimes(
    val imsak: Int, val fajr: Int, val sunrise: Int, val dhuhr: Int, val asr: Int,
    val sunset: Int, val maghrib: Int, val isha: Int, val midnight: Int,
) {
    fun list() = listOf(fajr, sunrise, dhuhr, asr, sunset, maghrib, isha, midnight)
}

object PrayerTimes {
    private fun dtr(d: Double) = d * Math.PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / Math.PI
    private fun dsin(d: Double) = sin(dtr(d)); private fun dcos(d: Double) = cos(dtr(d)); private fun dtan(d: Double) = tan(dtr(d))
    private fun darcsin(x: Double) = rtd(asin(x)); private fun darccos(x: Double) = rtd(acos(x))
    private fun darctan2(y: Double, x: Double) = rtd(atan2(y, x)); private fun darccot(x: Double) = rtd(atan(1 / x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }

    private fun julian(y: Int, m: Int, d: Int): Double {
        var yy = y; var mm = m
        if (mm <= 2) { yy -= 1; mm += 12 }
        val a = floor(yy / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (yy + 4716)) + floor(30.6001 * (mm + 1)) + d + b - 1524.5
    }

    private class Sun(val decl: Double, val eqt: Double)
    private fun sun(jd: Double): Sun {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0)
        val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g), 360.0)
        val e = 23.439 - 0.00000036 * d
        val ra = fix(darctan2(dcos(e) * dsin(l), dcos(l)) / 15.0, 24.0)
        return Sun(darcsin(dsin(e) * dsin(l)), q / 15.0 - ra)
    }

    /**
     * @param tzHours UTC offset of the place on that date (e.g. 3.0 for Iraq, 3.5 for Iran)
     * @param asrFactor 1 = standard (Shia and most schools), 2 = Hanafi
     * @return null when the sun never reaches an angle on that day (polar regions) — never a guessed time.
     */
    fun compute(year: Int, month: Int, day: Int, lat: Double, lng: Double, tzHours: Double,
                method: PrayerMethod = PrayerMethod.JAFARI, asrFactor: Int = 1): DayTimes? {
        if (lat !in -66.0..66.0) return null
        val jd = julian(year, month, day) - lng / (15.0 * 24.0)
        fun midDay(t: Double) = fix(12 - sun(jd + t).eqt, 24.0)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double {
            val decl = sun(jd + t).decl
            val c = (-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat))
            if (c !in -1.0..1.0) return Double.NaN
            val time = darccos(c) / 15.0
            return midDay(t) + if (ccw) -time else time
        }
        fun asr(t: Double): Double {
            val decl = sun(jd + t).decl
            return angleTime(-darccot(asrFactor + dtan(abs(lat - decl))), t, false)
        }
        // one refinement pass from the usual first guesses (hours)
        val rise = 0.833
        var fajr = angleTime(method.fajr, 5 / 24.0, true)
        var sunrise = angleTime(rise, 6 / 24.0, true)
        var dhuhr = midDay(12 / 24.0)
        var asrT = asr(13 / 24.0)
        var sunset = angleTime(rise, 18 / 24.0, false)
        var maghrib = if (method.maghrib > 0) angleTime(method.maghrib, 18 / 24.0, false) else sunset
        var isha = angleTime(method.isha, 18 / 24.0, false)
        fajr = angleTime(method.fajr, fajr / 24, true); sunrise = angleTime(rise, sunrise / 24, true); dhuhr = midDay(dhuhr / 24)
        asrT = asr(asrT / 24); sunset = angleTime(rise, sunset / 24, false)
        maghrib = if (method.maghrib > 0) angleTime(method.maghrib, maghrib / 24, false) else sunset
        isha = angleTime(method.isha, isha / 24, false)
        val all = listOf(fajr, sunrise, dhuhr, asrT, sunset, maghrib, isha)
        if (all.any { it.isNaN() }) return null
        val adj = tzHours - lng / 15.0
        fun m(h: Double) = Math.round((h + adj) * 60).toInt()
        // Jafari midnight: halfway between sunset and the next fajr; otherwise between sunset and sunrise.
        val nightEnd = if (method.jafariMidnight) fajr + 24 else sunrise + 24
        val midnight = sunset + (nightEnd - sunset) / 2
        return DayTimes(m(fajr) - 10, m(fajr), m(sunrise), m(dhuhr), m(asrT), m(sunset), m(maghrib), m(isha), m(midnight))
    }

    /** Great-circle initial bearing from (lat, lon) to the Kaaba, degrees clockwise from TRUE north. */
    fun qiblaBearing(lat: Double, lon: Double): Double {
        val kLat = 21.422487; val kLon = 39.826206
        val dLon = dtr(kLon - lon)
        val y = sin(dLon)
        val x = dcos(lat) * dtan(kLat) - dsin(lat) * cos(dLon)
        return fix(rtd(atan2(y, x)), 360.0)
    }

    fun hhmm(minutes: Int): String { val m = ((minutes % 1440) + 1440) % 1440; return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60) }
}

/** Cities pilgrims use most, with their IANA zones (the zone, not the phone's, is used for the times). */
data class PrayerCity(val id: String, val fa: String, val ar: String, val en: String, val lat: Double, val lon: Double, val zone: String)

val PRAYER_CITIES = listOf(
    PrayerCity("karbala", "کربلا", "كربلاء", "Karbala", 32.6160, 44.0249, "Asia/Baghdad"),
    PrayerCity("najaf", "نجف", "النجف", "Najaf", 31.9960, 44.3148, "Asia/Baghdad"),
    PrayerCity("kadhimiya", "کاظمین", "الكاظمية", "Kadhimiya", 33.3800, 44.3383, "Asia/Baghdad"),
    PrayerCity("samarra", "سامرا", "سامراء", "Samarra", 34.1985, 43.8738, "Asia/Baghdad"),
    PrayerCity("kufa", "کوفه", "الكوفة", "Kufa", 32.0285, 44.4013, "Asia/Baghdad"),
    PrayerCity("basra", "بصره", "البصرة", "Basra", 30.5085, 47.7804, "Asia/Baghdad"),
    PrayerCity("mashhad", "مشهد", "مشهد", "Mashhad", 36.2880, 59.6157, "Asia/Tehran"),
    PrayerCity("qom", "قم", "قم", "Qom", 34.6416, 50.8746, "Asia/Tehran"),
    PrayerCity("tehran", "تهران", "طهران", "Tehran", 35.6892, 51.3890, "Asia/Tehran"),
)
