package ir.ashganharam.app

import ir.ashganharam.app.core.caravan.*
import org.junit.Assert.*
import org.junit.Test
import java.util.TimeZone

class CaravanExtrasTest {
    @Test fun rolesOnlyFromLeaderLatestWins() {
        val r = Roles.current("L", listOf(
            Roles.Assignment("L", 1, mapOf("a" to Roles.DEPUTY)),
            Roles.Assignment("X", 5, mapOf("x" to Roles.DEPUTY)),
            Roles.Assignment("L", 3, mapOf("b" to Roles.DEPUTY, "c" to Roles.SISTERS, "d" to "king"))))
        assertEquals(mapOf("b" to Roles.DEPUTY, "c" to Roles.SISTERS), r)
        assertTrue(Roles.canManage("L", "L", r)); assertTrue(Roles.canManage("b", "L", r))
        assertFalse(Roles.canManage("c", "L", r)); assertFalse(Roles.canManage("x", "L", r))
    }

    @Test fun scheduleParseAndReminders() {
        val items = Schedule.parse("۰۵:۰۰ حرکت\n12.30 ناهار موکب\nbad line\n25:00 x")
        assertEquals(2, items.size); assertEquals(5, items[0].h); assertEquals(30, items[1].m)
        val p = Schedule.Plan("2026-08-01", items, 0)
        val back = Schedule.fromJson(Schedule.toJson(p), 0)!!
        assertEquals(items, back.items)
        val tz = TimeZone.getTimeZone("Asia/Baghdad")
        val all = Schedule.reminders(back, 0, tz)
        assertEquals(2, all.size)
        // 04:50 Baghdad (UTC+3) = 01:50 UTC
        assertEquals(java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 7, 1, 1, 50, 0) }.timeInMillis, all[0].first)
        assertEquals(1, Schedule.reminders(back, all[0].first + 1, tz).size)
    }

    @Test fun pollOneVotePerMember() {
        val p = Polls.Poll("poll-0001", "ناهار کجا؟", listOf("الف", "ب"), "L", 0)
        assertTrue(Polls.valid(p)); assertFalse(Polls.valid(p.copy(options = listOf("تنها"))))
        val v = listOf(Polls.Vote("poll-0001", "a", 0, 1), Polls.Vote("poll-0001", "a", 1, 2), Polls.Vote("poll-0001", "b", 1, 1),
            Polls.Vote("poll-0001", "c", 9, 1), Polls.Vote("other", "d", 0, 1), Polls.Vote("poll-0001", "z", 0, 1))
        assertArrayEquals(intArrayOf(1, 2), Polls.tally(p, v))
        assertArrayEquals(intArrayOf(0, 2), Polls.tally(p, v, setOf("a", "b", "c")))
        assertEquals(1, Polls.myVote(p, v, "a"))
    }

    @Test fun statusLatestAndExpiry() {
        val now = 100L * 3600_000
        val m = MemberStatus.latest(listOf(MemberStatus.S("a", "rest", now - 1000), MemberStatus.S("a", "haram", now - 10),
            MemberStatus.S("b", "help", now - MemberStatus.TTL_MS - 1), MemberStatus.S("c", "dance", now)), now)
        assertEquals(setOf("a"), m.keys); assertEquals("haram", m["a"]!!.code)
    }

    @Test fun dayReportAbsentFirst() {
        val now = 10L * 3600_000
        val s = DayReport.build(listOf(
            DayReport.Line("a", "علی", now - 60_000, null, null, "rest", 12.0, true),
            DayReport.Line("b", "بهار", now - 4 * 3600_000L, null, null, null, null, false),
            DayReport.Line("c", "جواد", null, null, null, null, null, null)), now)
        assertEquals(2, s.absent.size); assertEquals("a", s.lines.last().member)
        val t = DayReport.text(s, "کاروان", { "t" }, { "${it.toInt()} km" }, mapOf("rest" to "استراحت"))
        assertTrue(t.contains("✓ علی • 12 km • استراحت")); assertTrue(t.contains("✗ جواد"))  // v1.15: no plain emoji in shared text
    }

    @Test fun liveShareTiming() {
        val s = LiveShare.Share("p", 10 * 60_000L, 0)
        assertTrue(LiveShare.due(s, LiveShare.EVERY_MS)); assertFalse(LiveShare.due(s.copy(lastSentMs = 100_000), 200_000))
        assertFalse(LiveShare.due(s, 10 * 60_000L)); assertFalse(LiveShare.visible(5, 5))
        assertEquals(listOf(s), LiveShare.listFrom(LiveShare.listToJson(listOf(s))))
    }

    @Test fun familyCodeRoundTripAndKeyDependsOnCaravanKeyAndSecret() {
        val sec = Family.newSecret()
        val f = Family.Info("group-12345678", Family.fid(sec), "Ahmadi: family", sec)
        val p = Family.parse(Family.code(f))!!
        assertEquals(f.gid, p.gid); assertEquals(f.fid, p.fid); assertEquals(sec, p.secretHex)
        assertNull(Family.parse("ASHGAN-FAMILY:short:zz"))
        assertNull(Family.parse("hello"))
        val k1 = ByteArray(32) { 1 }; val k2 = ByteArray(32) { 2 }
        assertFalse(Family.key(k1, sec).contentEquals(Family.key(k2, sec)))
        assertFalse(Family.key(k1, sec).contentEquals(Family.key(k1, Family.newSecret())))
        assertArrayEquals(Family.key(k1, sec), Family.key(k1, sec))
        assertEquals(1, Family.listFrom(Family.listToJson(listOf(f, f.copy(secretHex = "bad")))).size)
    }

    @Test fun batchJoinProofAndSessionLimits() {
        val pub = ByteArray(32) { it.toByte() }
        val pr = BatchJoin.proof("0427", pub, "K1")
        assertTrue(BatchJoin.verify("0427", pub, "K1", pr))
        assertFalse(BatchJoin.verify("0428", pub, "K1", pr))
        assertFalse(BatchJoin.verify("0427", pub, "K2", pr))
        assertTrue(BatchJoin.tag("0427").startsWith("bj")); assertNotEquals(BatchJoin.tag("0427"), BatchJoin.tag("0428"))
        assertTrue(BatchJoin.validPin(BatchJoin.newPin())); assertFalse(BatchJoin.validPin("12a4"))
        val s = BatchJoin.Session("g", "0427", 1000)
        assertTrue(BatchJoin.open(s, 999)); assertFalse(BatchJoin.open(s, 1000))
        assertFalse(BatchJoin.open(s.copy(failures = BatchJoin.MAX_FAILURES), 0))
        assertFalse(BatchJoin.open(s.copy(joined = BatchJoin.MAX_JOINS), 0)); assertFalse(BatchJoin.open(null, 0))
    }
}
