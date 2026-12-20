package ir.ashganharam.app

import ir.ashganharam.app.core.pilgrim.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PilgrimTest {
    private fun hav(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371000.0; val dLat = Math.toRadians(c - a); val dLon = Math.toRadians(d - b)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }

    @Test fun faresAssetParsesWithSourceAndRanges() {
        val f = listOf("src/main/assets/pilgrim/fares.json", "app/src/main/assets/pilgrim/fares.json").map(::File).first { it.exists() }
        val t = Fares.parse(f.readText())!!
        assertEquals(1405, t.version); assertEquals(6, t.routes.size)
        assertTrue(t.source.url.startsWith("https://aghigh.ir"))
        val mn = t.routes.first { it.from.contains("مهران") && it.to == "نجف" }
        assertEquals(20000..30000, mn.car); assertEquals(10000..13000, mn.bus)
        assertTrue(t.routes.all { it.car.first <= it.car.last && it.bus.last <= it.car.last })
        assertEquals(0, Fares.compare(25000, mn.car)); assertEquals(1, Fares.compare(40000, mn.car)); assertEquals(2, Fares.compare(90000, mn.car)); assertEquals(-1, Fares.compare(1000, mn.car))
        assertTrue(Fares.agreementArabic(25000, "مهران", "النجف").contains("٢٥٬٠٠٠"))
        assertNull(Fares.parse("{}"))
        val p = listOf(Fares.Paid(1, "a", "b", "car", 30000)); assertEquals(p, Fares.paidFrom(Fares.paidToJson(p)))
    }

    @Test fun bordersGeofenceTripAndAsk() {
        assertEquals("mehran", Borders.near(33.12, 46.06, ::hav)?.id)
        assertNull(Borders.near(32.6, 44.02, ::hav))   // Karbala
        val day = 24L * 3600_000
        val t = Borders.Trip(0, "mehran", true)
        assertEquals(1, Borders.dayOfStay(t, 1000)); assertEquals(25, Borders.dayOfStay(t, 24 * day + 5))
        assertTrue(Borders.mustWarn(t, 24 * day + 5)); assertFalse(Borders.mustWarn(t, 10 * day))
        assertEquals(Borders.Ask.ENTRY, Borders.ask(null, 100 * day, 0))
        assertEquals(Borders.Ask.EXIT, Borders.ask(t, 10 * day, 0))
        assertEquals(Borders.Ask.NONE, Borders.ask(t, 10 * day, 10 * day - 1000))
        assertEquals(Borders.Ask.NONE, Borders.ask(t, day / 2, 0))
        assertEquals(t, Borders.tripFrom(Borders.tripToJson(t)))
        val now = java.util.Calendar.getInstance().apply { clear(); set(2026, 6, 1) }.timeInMillis
        assertEquals(true, Borders.passportOk("2027-02-01", now)); assertEquals(false, Borders.passportOk("2026-11-30", now)); assertNull(Borders.passportOk("soon", now))
    }

    @Test fun boardsValidate() {
        assertTrue(BorderQueue.valid(JSONObject().put("b", "mehran").put("sd", "in").put("w", 120)))
        assertFalse(BorderQueue.valid(JSONObject().put("b", "nowhere").put("sd", "in").put("w", 120)))
        assertFalse(BorderQueue.valid(JSONObject().put("b", "mehran").put("sd", "up").put("w", 120)))
        val now = 10_000_000_000L
        val ok = JSONObject().put("fr", "مرز مهران").put("to", "اصفهان").put("vh", "van").put("st", 3).put("fa", 2_000_000).put("dep", now + 3600_000)
        assertTrue(RideBoard.valid(ok, now))
        assertFalse(RideBoard.valid(JSONObject(ok.toString()).put("st", 0), now))
        assertFalse(RideBoard.valid(JSONObject(ok.toString()).put("dep", now + 10L * 24 * 3600_000), now))
    }

    @Test fun medCard() {
        assertTrue(MedCard.banned("Acetaminophen Codeine 300")); assertTrue(MedCard.banned("قرص استامینوفن کدئین")); assertTrue(MedCard.banned("كودايين"))
        assertFalse(MedCard.banned("Metformin"))
        assertEquals(66, MedCard.pillsNeeded(2, 30)); assertEquals(0, MedCard.pillsNeeded(-1, 5))
        assertTrue(MedCard.arabicCard("Metformin", "Glucophage", "500 mg").startsWith("أحتاج هذا الدواء: Metformin (Glucophage)"))
    }

    @Test fun iranServicesData() {
        assertTrue(IranServices.OFFICES.size >= 6)
        assertTrue(IranServices.OFFICES.filter { it.lat != null }.all { it.osmRef != null })
        assertEquals("tel:128", IranServices.dialUri("۱۲۸".map { if (it in '۰'..'۹') '0' + (it - '۰') else it }.joinToString("")))
    }
}
