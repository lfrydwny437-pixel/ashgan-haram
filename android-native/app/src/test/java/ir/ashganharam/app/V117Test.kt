package ir.ashganharam.app

import ir.ashganharam.app.core.services.Confirm
import ir.ashganharam.app.core.services.Housing
import ir.ashganharam.app.core.services.MawkibStatus
import ir.ashganharam.app.core.services.Queue
import ir.ashganharam.app.core.services.Rating
import ir.ashganharam.app.core.services.Spot
import ir.ashganharam.app.core.services.VolunteerNeed
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** v1.17: roadmap §2.25–2.31 service boards. */
class V117Test {
    private val mid = "mawkib_0001ab"
    private val h = 3_600_000L

    @Test fun statusOnlyFromOwnerAndFresh() {
        val p = MawkibStatus.payload(mid, "few", true, false, true, "شام ساعت ۲۰")
        assertTrue(MawkibStatus.valid(p))
        assertFalse(MawkibStatus.valid(JSONObject(p.toString()).put("bed", "lots")))
        assertFalse(MawkibStatus.valid(JSONObject(p.toString()).put("mid", "x")))
        val own = MawkibStatus.parse(p, "OWNER", 10 * h)!!
        val fake = MawkibStatus.parse(MawkibStatus.payload(mid, "many", true, true, true, ""), "OTHER", 11 * h)!!
        assertEquals("few", MawkibStatus.current(listOf(own, fake), "OWNER", 11 * h)?.beds)
        assertNull(MawkibStatus.current(listOf(own, fake), "OWNER", 12 * h + 1))      // older than 2 h
        val newer = own.copy(beds = "none", atMs = 11 * h)
        assertEquals("none", MawkibStatus.current(listOf(own, newer), "OWNER", 11 * h)?.beds)
    }

    @Test fun ratingOnePerKeyOwnerExcluded() {
        val rs = listOf(
            Rating.R(mid, 5, "", "A", 1), Rating.R(mid, 1, "بد", "A", 2),   // A changed their mind: 1 counts
            Rating.R(mid, 4, "", "B", 3), Rating.R(mid, 5, "", "OWNER", 4), Rating.R("other_mawkib", 1, "", "C", 5),
        )
        val s = Rating.summary(rs, mid, "OWNER")!!
        assertEquals(2, s.count); assertEquals(2.5, s.avg, 1e-9)
        assertEquals(1, Rating.summary(rs, mid, "OWNER", setOf("A"))!!.count)
        assertNull(Rating.summary(rs, "nobody_here", "OWNER"))
        assertEquals(5, Rating.payload(mid, 9, "", 0).optInt("st"))
        assertFalse(Rating.valid(JSONObject().put("mid", mid).put("st", 0)))
        assertTrue(Rating.reannounceDue(0, 0, 12 * h)); assertFalse(Rating.reannounceDue(0, 6 * h, 12 * h)); assertFalse(Rating.reannounceDue(0, 0, 7 * 24 * h))
    }

    @Test fun housingValidation() {
        val now = 1_000_000L
        val p = Housing.payload("offer", "family", 4, "حی الحسین", "", now + 12 * h, 32.61, 44.03)
        assertTrue(Housing.valid(p, now))
        assertFalse(Housing.valid(Housing.payload("offer", "family", 4, "حی", "", now + 30 * h, null, null), now))   // longer than 24 h
        assertFalse(Housing.valid(Housing.payload("offer", "family", 4, "حی", "", now + h, 35.7, 51.4), now))         // Tehran: outside Iraq
        assertFalse(Housing.valid(JSONObject(p.toString()).put("fo", "kids"), now))
        assertFalse(Housing.valid(JSONObject(p.toString()).put("ar", " "), now))
        assertTrue(Housing.valid(Housing.payload("need", "men", 1, "بین الحرمین", "", now + h, null, null), now))
        assertTrue(Housing.matches(JSONObject().put("fo", "any"), "women")); assertFalse(Housing.matches(JSONObject().put("fo", "men"), "women"))
        assertTrue(Housing.live(p, now)); assertFalse(Housing.live(p, now + 13 * h))
    }

    @Test fun spotAndConfirmStates() {
        assertTrue(Spot.valid(Spot.payload("charge", "موکب", 32.6, 44.0)))
        assertFalse(Spot.valid(Spot.payload("wifi", "", 32.6, 44.0)))
        assertFalse(Spot.valid(Spot.payload("coldwater", "", 10.0, 10.0)))
        val t = "abcdefghijklmnop1234"
        fun v(who: String, up: Boolean, at: Long = 1) = Confirm.V(t, who, up, at)
        assertEquals(Confirm.State.UNVERIFIED, Confirm.state(emptyList(), t).first)
        assertEquals(Confirm.State.CONFIRMED, Confirm.state(listOf(v("a", true), v("b", true)), t).first)
        assertEquals(Confirm.State.DISPUTED, Confirm.state(listOf(v("a", true), v("b", false), v("c", false)), t).first)
        assertEquals(Confirm.State.GONE, Confirm.state(listOf(v("b", false), v("c", false)), t).first)
        // latest vote per voter wins; the reporter's own vote is ignored
        assertEquals(Confirm.State.UNVERIFIED, Confirm.state(listOf(v("a", false, 1), v("a", true, 2)), t).first)
        assertEquals(1 to 0, Confirm.state(listOf(v("a", false, 1), v("a", true, 2)), t).second)
        assertEquals(0 to 0, Confirm.state(listOf(v("rep", true), v("rep", true)), t, reporter = "rep").second)
        assertEquals("osm:node123", Confirm.osmTarget("node/123"))
        assertTrue(Confirm.validTarget(Confirm.osmTarget("w-77.5"))); assertFalse(Confirm.validTarget("osm:")); assertFalse(Confirm.validTarget("short"))
    }

    @Test fun queueIssueAdvanceAlert() {
        var q = Queue.Q(mid, "clinic", true, 0, 1, emptyList(), 0, "OWNER")
        q = Queue.issue(q, "AAAA1111"); q = Queue.issue(q, "BBBB2222"); q = Queue.issue(q, "AAAA1111")   // repeat: same number
        assertEquals(3, q.next); assertEquals(2, Queue.waiting(q))
        assertEquals(1, Queue.myNumber(q, "AAAA1111")); assertEquals(2, Queue.myNumber(q, "BBBB2222")); assertNull(Queue.myNumber(q, "CCCC3333"))
        assertEquals(Queue.Alert.SOON, Queue.alert(1, 0))
        q = Queue.advance(q); assertEquals(1, q.serving); assertEquals(Queue.Alert.NOW, Queue.alert(Queue.myNumber(q, "AAAA1111"), q.serving))
        q = Queue.advance(q); q = Queue.advance(q); assertEquals(2, q.serving)                                  // cannot pass the last issued number
        assertNull(Queue.myNumber(q, "AAAA1111"))                                                               // already served
        q = Queue.issue(q, "AAAA1111"); assertEquals(3, Queue.myNumber(q, "AAAA1111"))                          // served before: may take a new one
        val closed = Queue.issue(q.copy(open = false), "DDDD4444"); assertEquals(q.next, closed.next)
        assertEquals(Queue.Alert.NONE, Queue.alert(10, 2))
        // wire round trip and validation
        val j = Queue.toJson(q)
        assertTrue(Queue.valid(j))
        val back = Queue.parse(j, "OWNER", 5)!!
        assertEquals(q.issued, back.issued); assertEquals(q.serving, back.serving); assertEquals(q.next, back.next)
        assertFalse(Queue.valid(JSONObject(j.toString()).put("svc", "barber")))
        assertTrue(Queue.ticketValid(JSONObject().put("mid", mid).put("svc", "shower")))
        assertEquals("ABCDEF12", Queue.tagOf("abcdef1234"))
        val newest = Queue.current(listOf(back, back.copy(atMs = 9, serving = 0), back.copy(atMs = 99, signer = "FAKE")), "OWNER", mid, "clinic")
        assertEquals(9L, newest?.atMs)
    }

    @Test fun queueCapsIssued() {
        var q = Queue.Q(mid, "food", true, 0, 1, emptyList(), 0, "OWNER")
        repeat(Queue.MAX_ISSUED + 20) { q = Queue.issue(q, "T" + it.toString().padStart(4, '0')) }
        assertEquals(Queue.MAX_ISSUED, q.issued.size)
        assertTrue(Queue.valid(Queue.toJson(q)))
    }

    @Test fun volunteerNeedValidation() {
        val now = 5_000_000L
        val p = VolunteerNeed.payload(mid, "۳ نفر برای پخت", "", setOf("cook", "serve", "dance"), now + 6 * h)
        assertTrue(VolunteerNeed.valid(p, now))
        assertEquals(listOf("cook", "serve"), VolunteerNeed.skills(p).sorted())
        assertFalse(VolunteerNeed.valid(VolunteerNeed.payload(null, "x", "", emptySet(), now + h), now))           // title too short
        assertFalse(VolunteerNeed.valid(VolunteerNeed.payload(null, "داوطلب", "", emptySet(), now + 25 * h), now))  // > 24 h
        assertFalse(VolunteerNeed.valid(VolunteerNeed.payload(null, "داوطلب", "", emptySet(), now - 1), now))       // already over
        assertFalse(VolunteerNeed.valid(VolunteerNeed.payload("bad id!", "داوطلب", "", emptySet(), now + h), now))
    }
}
