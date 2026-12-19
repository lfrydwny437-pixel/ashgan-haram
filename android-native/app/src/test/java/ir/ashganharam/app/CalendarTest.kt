package ir.ashganharam.app

import ir.ashganharam.app.core.backup.BackupCrypto
import ir.ashganharam.app.core.calendar.Hijri
import org.junit.Assert.*
import org.junit.Test

class CalendarTest {
    @Test fun gregorianJdnRoundTrip() {
        assertEquals(2451545L, Hijri.jdn(2000, 1, 1))
        assertEquals(Triple(2026, 12, 19), Hijri.gregorian(Hijri.jdn(2026, 12, 19)))
    }

    @Test fun hijriKnownDates() {
        // 1 Ramadan 1445 ≈ 11 March 2024 (tabular calendars may be a day off the sighted date)
        val r = Hijri.fromJdn(Hijri.jdn(2024, 3, 11))
        assertEquals(1445, r.year); assertEquals(9, r.month); assertTrue(r.day in 1..2)
        // Epoch: 1 Muharram 1 AH = 16 July 622 (Julian) = JDN 1948440
        assertEquals(Hijri.Date(1, 1, 1), Hijri.fromJdn(1948440))
        for (j in 2_400_000L..2_400_800L step 37) assertEquals(j, Hijri.toJdn(Hijri.fromJdn(j)))
    }

    @Test fun arbaeenCountdown() {
        val z = java.util.TimeZone.getTimeZone("Asia/Baghdad")
        val now = java.util.Calendar.getInstance(z).apply { clear(); set(2026, 11, 19, 12, 0) }.timeInMillis
        val d = Hijri.daysToArbaeen(now, z)
        assertTrue(d in 1..355)
        val (y, m, day) = Hijri.gregorian(Hijri.jdn(2026, 12, 19) + d)
        val h = Hijri.fromJdn(Hijri.jdn(y, m, day)); assertEquals(2, h.month); assertEquals(20, h.day)
        // shifting the calendar by +1 moves Arbaeen one day earlier
        assertEquals(d - 1, Hijri.daysToArbaeen(now, z, 1))
        assertEquals("arbaeen", Hijri.occasion(Hijri.Date(1448, 2, 20), false))
        assertEquals("jumuah_eve", Hijri.occasion(Hijri.Date(1448, 3, 5), true))
    }

    @Test fun backupCrypto() {
        val data = "{\"caravans\":[1,2,3],\"name\":\"علی\"}".toByteArray()
        val f = BackupCrypto.encrypt(data, "secret-123", iterations = 2000)
        assertArrayEquals(data, BackupCrypto.decrypt(f, "secret-123"))
        assertNull(BackupCrypto.decrypt(f, "wrong-pass"))
        assertNull(BackupCrypto.decrypt("not a backup at all, really not".toByteArray(), "secret-123"))
        val g = f.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertNull(BackupCrypto.decrypt(g, "secret-123"))
    }
}
