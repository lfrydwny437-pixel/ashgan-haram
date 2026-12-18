package ir.ashganharam.app.core

import ir.ashganharam.app.core.i18n.AppLang
import ir.ashganharam.app.core.i18n.I18n
import ir.ashganharam.app.core.i18n.tr

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object Geo {
    /** Great-circle distance in metres (haversine). */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371008.8
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    /** Initial bearing in degrees 0..360. */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2); val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** Digits in the current UI language's script (name kept from v1; Persian, Arabic-Indic or Latin). */
    fun faDigits(s: String): String = I18n.digits(s)

    fun formatDistance(m: Double): String =
        if (m < 1000) faDigits("${m.roundToInt()}") + tr(" متر", " م", " m")
        else faDigits(String.format(java.util.Locale.US, "%.1f", m / 1000).let { if (I18n.lang == AppLang.EN) it else it.replace('.', '٫') }) + tr(" کیلومتر", " كم", " km")

    fun compassFa(deg: Double): String {
        val names = when (I18n.lang) {
            AppLang.FA -> listOf("شمال", "شمال‌شرق", "شرق", "جنوب‌شرق", "جنوب", "جنوب‌غرب", "غرب", "شمال‌غرب")
            AppLang.AR -> listOf("الشمال", "الشمال الشرقي", "الشرق", "الجنوب الشرقي", "الجنوب", "الجنوب الغربي", "الغرب", "الشمال الغربي")
            AppLang.EN -> listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
        }
        return names[(((deg + 22.5) % 360) / 45).toInt()]
    }
}
