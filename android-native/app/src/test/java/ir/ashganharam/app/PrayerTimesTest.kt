package ir.ashganharam.app

import ir.ashganharam.app.core.prayer.PrayerMethod
import ir.ashganharam.app.core.prayer.PrayerTimes
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PrayerTimesTest {
    @Test fun karbalaOrderAndNoon() {
        val t = PrayerTimes.compute(2026, 8, 4, 32.616, 44.0249, 3.0, PrayerMethod.JAFARI)!!
        val l = listOf(t.fajr, t.sunrise, t.dhuhr, t.asr, t.sunset, t.maghrib, t.isha, t.midnight)
        assertTrue(l.zipWithNext().all { (a, b) -> a < b })
        // solar noon in Karbala (UTC+3, 44° E) is around 12:00–12:15
        assertTrue(t.dhuhr in 12 * 60..12 * 60 + 15)
        // Jafari maghrib is after sunset (sun 4° below the horizon), about 15–20 min in summer
        assertTrue(t.maghrib - t.sunset in 12..25)
        // summer fajr ~ 03:50–04:20, sunset ~ 19:00–19:20
        assertTrue(t.fajr in 3 * 60 + 40..4 * 60 + 30); assertTrue(t.sunset in 18 * 60 + 50..19 * 60 + 25)
        assertTrue(t.imsak == t.fajr - 10)
    }
    @Test fun winterIsShorter() {
        val s = PrayerTimes.compute(2026, 6, 21, 32.616, 44.0249, 3.0)!!
        val w = PrayerTimes.compute(2026, 12, 21, 32.616, 44.0249, 3.0)!!
        assertTrue((w.sunset - w.sunrise) < (s.sunset - s.sunrise))
    }
    @Test fun hanafiAsrIsLater() {
        val a = PrayerTimes.compute(2026, 3, 1, 35.69, 51.39, 3.5, PrayerMethod.TEHRAN, 1)!!
        val b = PrayerTimes.compute(2026, 3, 1, 35.69, 51.39, 3.5, PrayerMethod.TEHRAN, 2)!!
        assertTrue(b.asr > a.asr)
    }
    @Test fun polarReturnsNull() { assertNull(PrayerTimes.compute(2026, 6, 21, 70.0, 20.0, 1.0)); assertNotNull(PrayerTimes.compute(2026, 6, 21, 50.0, 20.0, 1.0)) }
    @Test fun qiblaBearings() {
        assertTrue(abs(PrayerTimes.qiblaBearing(32.616, 44.0249) - 199.5) < 1.0)   // Karbala
        assertTrue(abs(PrayerTimes.qiblaBearing(35.6892, 51.389) - 218.4) < 1.0)   // Tehran
        assertTrue(abs(PrayerTimes.qiblaBearing(36.288, 59.6157) - 234.6) < 1.0)   // Mashhad
    }
    @Test fun hhmm() { assertTrue(PrayerTimes.hhmm(25 * 60 + 5) == "01:05"); assertTrue(PrayerTimes.hhmm(4 * 60) == "04:00") }
}
