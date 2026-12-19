package ir.ashganharam.app

import ir.ashganharam.app.core.rescue.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RescueTest {
    @Test fun geohash() {
        assertEquals("ezs42", Geohash.encode(42.6, -5.6, 5))       // classic example
        val h = Geohash.encode(32.6160, 44.0324)
        assertEquals(7, h.length); assertTrue(Geohash.valid(h))
        val (la, lo) = Geohash.decode(h)!!
        assertEquals(32.6160, la, 0.001); assertEquals(44.0324, lo, 0.001)
        assertNull(Geohash.decode("aaa!"))
    }

    @Test fun crowdAggregation() {
        val c = Geohash.encode(32.6160, 44.0324)
        val r = listOf(Crowd.Report("a", c, 10, 100), Crowd.Report("a", c, 14, 200), Crowd.Report("b", c, 12, 150), Crowd.Report("x", "bad", 3, 150),
            Crowd.Report("old", c, 50, -TTL()))
        val cells = Crowd.aggregate(r, 300)
        assertEquals(1, cells.size); assertEquals(2, cells[0].reporters); assertEquals(13.0, cells[0].avgNeighbours, 0.01); assertEquals(3, cells[0].level)
        assertEquals(0, Crowd.level(1.0, 1))
    }
    private fun TTL() = Crowd.TTL_MS * 2

    @Test fun hazardVotes() {
        assertEquals(Hazard.State.NEW, Hazard.state("r", emptyList()).first)
        val v = listOf(Hazard.Vote("a", true, 1), Hazard.Vote("b", true, 2), Hazard.Vote("r", false, 3))
        assertEquals(Hazard.State.CONFIRMED, Hazard.state("r", v).first)
        val d = listOf(Hazard.Vote("a", false, 1), Hazard.Vote("b", false, 2), Hazard.Vote("c", true, 2), Hazard.Vote("e", false, 3))
        assertEquals(Hazard.State.FADED, Hazard.state("r", d).first)
        val change = listOf(Hazard.Vote("a", false, 1), Hazard.Vote("a", true, 5))
        assertEquals(1 to 0, Hazard.state("r", change).second)
        assertTrue(Hazard.validPayload(JSONObject().put("ty", "flood").put("lat", 32.5).put("lon", 44.1)))
        assertFalse(Hazard.validPayload(JSONObject().put("ty", "zombies").put("lat", 32.5).put("lon", 44.1)))
    }

    @Test fun triage() {
        assertEquals(Triage.Level.EMERGENCY, Triage.assess(Triage.Answers(breathingTrouble = true)))
        assertEquals(Triage.Level.EMERGENCY, Triage.assess(Triage.Answers(confused = true)))
        assertEquals(Triage.Level.URGENT, Triage.assess(Triage.Answers(cannotDrink = true)))
        assertEquals(Triage.Level.CLINIC, Triage.assess(Triage.Answers(pain = true)))
        assertEquals(Triage.Level.SELF_CARE, Triage.assess(Triage.Answers(blister = true)))
    }

    @Test fun medicSortAndLostChild() {
        val s = MedicSort.sort(listOf(MedicSort.Item("far", 900.0, 1, false), MedicSort.Item("near", 50.0, 1, false), MedicSort.Item("claimed", 10.0, 1, true), MedicSort.Item("nopos", null, 30, false)))
        assertEquals(listOf("near", "far", "nopos", "claimed"), s.map { it.id })
        assertTrue(LostChild.valid(JSONObject().put("cn", "زهرا").put("cv", "نور")))
        assertFalse(LostChild.valid(JSONObject().put("cn", "")))
        assertFalse(LostChild.valid(JSONObject().put("cn", "a").put("ph", "<script>")))
        assertTrue(LostChild.cancelValid("k1", "k1")); assertFalse(LostChild.cancelValid("k1", "k2"))
    }

    @Test fun fatigue() {
        // rest 20 min at the start, then walk 13 km north at ~1.2 m/s
        val pts = ArrayList<Fatigue.P>()
        for (i in 0..20) pts += Fatigue.P(32.0, 44.0, i * 60_000L)
        for (i in 1..180) pts += Fatigue.P(32.0 + i * 72.0 / 111_195.0, 44.0, 20 * 60_000L + i * 60_000L)
        assertEquals(12_960.0, Fatigue.sinceRestM(pts), 100.0)
        assertEquals(12.0, Fatigue.thresholdKm(30, false), 0.0); assertEquals(6.0, Fatigue.thresholdKm(70, false), 0.0); assertEquals(6.0, Fatigue.thresholdKm(null, true), 0.0)
    }

    @Test fun vitals() {
        assertTrue(Vital.valid(Vital.SUGAR, 110, 0)); assertFalse(Vital.valid(Vital.BP, 80, 120))
        assertEquals(2, Vital.flag(Vital(0, Vital.SUGAR, 60))); assertEquals(1, Vital.flag(Vital(0, Vital.BP, 150, 85))); assertEquals(0, Vital.flag(Vital(0, Vital.BP, 120, 80)))
        val l = listOf(Vital(1, Vital.BP, 130, 85), Vital(2, Vital.SUGAR, 140))
        assertEquals(l, Vital.listFrom(Vital.listToJson(l)))
        val t = Wellness.tally(listOf("a", "b", "c"), mapOf("a" to (true to 1L), "b" to (false to 2L)))
        assertEquals(Wellness.Answer.OK, t["a"]); assertEquals(Wellness.Answer.HELP, t["b"]); assertEquals(Wellness.Answer.NONE, t["c"])
    }
}
