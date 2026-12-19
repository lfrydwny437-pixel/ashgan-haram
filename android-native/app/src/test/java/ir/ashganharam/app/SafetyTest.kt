package ir.ashganharam.app

import ir.ashganharam.app.core.safety.*
import org.junit.Assert.*
import org.junit.Test

class SafetyTest {
    @Test fun lostCardLinesBilingual() {
        val c = LostCard("علی", "کاروان نور", "عمود ۸۵۰", "+98 912 ۱۲۳ ۴۵۶۷", true, true)
        val lines = c.lines(MedicalProfile("O+", "پنی‌سیلین", "", ""))
        assertEquals("گم شده‌ام — أنا تائه", lines.first())
        assertTrue(lines.any { it.contains("القافلة") && it.contains("کاروان نور") })
        assertTrue(lines.any { it.contains("+98 912 123 4567") })
        assertTrue(lines.last().contains("O+"))
        assertEquals(c, LostCard.parse(c.toJson().toString()))
        assertTrue(LostCard().isEmpty()); assertEquals(LostCard(), LostCard.parse("garbage"))
    }

    @Test fun medicalConsent() {
        val m = MedicalProfile("A−", "بادام", "انسولین", "دیابت", attachToSos = false)
        assertNull(m.sosField())
        assertNotNull(m.copy(attachToSos = true).sosField())
        assertNull(MedicalProfile(attachToSos = true).sosField())
        assertEquals(m, MedicalProfile.parse(m.toJson().toString()))
    }

    @Test fun phoneCleaning() {
        assertEquals("09121234567", Phone.clean("۰۹۱۲-۱۲۳-۴۵۶۷"))
        assertEquals("+9647701234567", Phone.clean("+٩٦٤٧٧٠١٢٣٤٥٦٧"))
        assertTrue(Phone.valid("0912 123 4567")); assertFalse(Phone.valid("12"))
    }

    @Test fun dependentQrRoundTrip() {
        val d = Dependent("id1", "زهرا & مریم", Dependent.Kind.CHILD, "6", "", "کاروان نور", "0912 123 4567", "k".repeat(40))
        val s = Dependent.parseQr(d.qrText())!!
        assertEquals("زهرا & مریم", s.name); assertEquals("کاروان نور", s.caravan); assertEquals("0912 123 4567", s.phone)
        assertEquals("k".repeat(40), s.leaderKey); assertTrue(s.child)
        assertNull(Dependent.parseQr("https://example.com"))
        val l = listOf(d, d.copy(id = "id2", kind = Dependent.Kind.ELDER))
        assertEquals(l, Dependent.listFrom(Dependent.listToJson(l)))
    }

    @Test fun morseSos() {
        val t = Morse.timings("SOS", 100)
        // S = 3 dots, O = 3 dashes, S = 3 dots → 9 symbols, on/off pairs
        assertEquals(18, t.size)
        assertEquals(listOf(100L, 100L, 100L, 100L, 100L, 300L), t.take(6))
        assertEquals(300L, t[6]); assertEquals(700L, t.last())
    }

    @Test fun fallDetection() {
        val f = FallDetector(stillMs = 5_000)
        var t = 0L
        repeat(20) { assertFalse(f.onSample(1.0, t)); t += 50 }
        assertFalse(f.onSample(0.2, t)); t += 200       // free fall
        assertFalse(f.onSample(3.2, t)); t += 50        // impact
        var fired = false
        repeat(200) { if (f.onSample(1.0, t)) fired = true; t += 50 }   // 10 s lying still
        assertTrue(fired)
    }

    @Test fun noFallWhenMovingOn() {
        val f = FallDetector(stillMs = 5_000)
        var t = 0L
        f.onSample(0.2, t); t += 200; f.onSample(3.0, t); t += 50
        var fired = false
        repeat(200) { i -> if (f.onSample(if (i % 4 < 2) 1.8 else 0.4, t)) fired = true; t += 50 }  // walking away
        assertFalse(fired)
        val g = FallDetector(); assertFalse(g.onSample(0.3, 0)); assertFalse(g.onSample(1.0, 2000)); assertEquals(FallDetector.State.IDLE, g.state)
    }

    @Test fun returnTimer() {
        assertEquals(15 * 60_000L, ReturnTimer.dueAt(0, 60_000))
        assertEquals(2 * 3600_000L, ReturnTimer.dueAt(0, 2 * 3600_000))
        assertEquals(2 * 3600_000L - 600_000, ReturnTimer.reminderAt(0, 2 * 3600_000))
        assertEquals(450_000L, ReturnTimer.reminderAt(0, 900_000))
        assertTrue(ReturnTimer.overdue(100, 200)); assertFalse(ReturnTimer.overdue(0, 200))
    }

    @Test fun powerPresses() {
        val p = PowerPressCounter()
        assertFalse((0 until 4).any { p.onToggle(it * 500L) })
        assertTrue(p.onToggle(2000))
        assertFalse(p.onToggle(2500))     // cooldown
        val q = PowerPressCounter()
        assertFalse((0 until 5).any { q.onToggle(it * 1500L) })   // too slow
    }

    @Test fun sirenSamples() {
        val s = Siren.samples(8000, 0.5)
        assertEquals(4000, s.size)
        assertTrue(s.maxOrNull()!! > 25_000)
        // zero crossings ≈ 2 × frequency (2.5–3.5 kHz) × 0.5 s, but 8 kHz sampling folds it: just check it oscillates
        assertTrue((1 until s.size).count { (s[it - 1] < 0) != (s[it] < 0) } > 1000)
    }
}
