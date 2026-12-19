package ir.ashganharam.app

import ir.ashganharam.app.core.health.*
import org.junit.Assert.*
import org.junit.Test

class HealthTest {
    @Test fun hydration() {
        assertEquals(30, Hydration.intervalMin(13, true)); assertEquals(60, Hydration.intervalMin(9, true))
        assertNull(Hydration.intervalMin(13, false)); assertNull(Hydration.intervalMin(2, true))
        assertTrue(Hydration.due(0, 31 * 60_000L, 12, true)); assertFalse(Hydration.due(0, 31 * 60_000L, 9, true))
        assertTrue(Hydration.walking(1000, 600)); assertFalse(Hydration.walking(1000, 900)); assertFalse(Hydration.walking(1000, null))
    }

    @Test fun medicationTimesFollowZone() {
        // 2026-08-01 05:00 UTC
        val now = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 7, 1, 5, 0, 0) }.timeInMillis
        val m = Medication("1", "انسولین", "۱۰ واحد", listOf("08:00", "20:00"), followLocal = true)
        // In Baghdad (UTC+3) local 08:00 = 05:00 UTC → already passed (equal) → next is 20:00 local = 17:00 UTC
        assertEquals(now + 12 * 3600_000L, m.nextFire(now, "Asia/Baghdad"))
        // Keep Iran time: 08:00 Tehran (UTC+3:30) = 04:30 UTC passed → 20:00 Tehran = 16:30 UTC
        assertEquals(now + 11 * 3600_000L + 30 * 60_000L, m.copy(followLocal = false).nextFire(now, "Asia/Baghdad"))
        assertTrue(Medication.validTime("7:05")); assertFalse(Medication.validTime("25:00"))
        assertEquals(listOf(m), Medication.listFrom(Medication.listToJson(listOf(m))))
    }

    @Test fun energy() {
        assertTrue(Energy.overheating(43.0)); assertFalse(Energy.overheating(40.0)); assertFalse(Energy.overheating(null))
        val s = (0..30 step 5).map { it * 60_000L to (80 - it / 5) }   // 1 % per 5 min
        val at = Energy.emptyAt(s, 30 * 60_000L)!!
        assertEquals((30 * 60_000L + 74 * 5 * 60_000L).toDouble(), at.toDouble(), 60_000.0)
        assertNull(Energy.emptyAt(s.map { it.first to 80 }, 30 * 60_000L))
        assertNull(Energy.emptyAt(s.take(2), 30 * 60_000L))
    }

    @Test fun ledger() {
        val e = listOf(
            Expense("1", "علی", 30_000, "IQD", listOf("علی", "زهرا", "حسن"), "ناهار", 1),
            Expense("2", "زهرا", 9_000, "IQD", listOf("علی", "زهرا", "حسن"), "آب", 2),
            Expense("3", "حسن", 5, "USD", listOf("حسن", "علی"), "", 3))
        val b = Ledger.balances(e, "IQD")
        assertEquals(17_000L, b["علی"]); assertEquals(-4_000L, b["زهرا"]); assertEquals(-13_000L, b["حسن"])
        assertEquals(0L, b.values.sum())
        val t = Ledger.settle(b)
        assertEquals(2, t.size); assertTrue(t.contains(Triple("حسن", "علی", 13_000L))); assertTrue(t.contains(Triple("زهرا", "علی", 4_000L)))
        val u = Ledger.balances(e, "USD"); assertEquals(0L, u.values.sum())
        assertEquals(e, Expense.listFrom(Expense.listToJson(e)))
    }

    @Test fun shrinesAndRequests() {
        val (s, d) = Shrines.nearest(32.6160, 44.0330)
        assertEquals("husayn", s.id); assertTrue(d < 200)
        assertEquals("ali", Shrines.nearest(31.99, 44.31).first.id)
        val l = listOf(Request("1", "مادربزرگ", Request.NIYABA, false))
        assertEquals(l, Request.listFrom(Request.listToJson(l)))
    }

    @Test fun tasbih() {
        var t = Tasbih(goal = 3)
        t = t.tap(); t = t.tap(); assertEquals(2, t.count)
        t = t.tap(); assertEquals(0, t.count); assertEquals(1, t.rounds); assertTrue(t.completedRound)
        assertEquals(1, Tasbih(goal = 0).tap().count)
    }
}
