package ir.ashganharam.app

import ir.ashganharam.app.core.sos.SosEvent
import ir.ashganharam.app.core.sos.SosKind
import ir.ashganharam.app.core.sos.SosReducer
import ir.ashganharam.app.core.sos.SosStatus
import ir.ashganharam.app.core.sos.SosTargeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SosStateMachineTest {
    private val t0 = 1_700_000_000_000L
    private val exp = t0 + 2 * 3600_000L
    private val open = SosEvent("open-1", SosKind.OPEN, "S1", "REQ", "زائر الف", t0, lat = 32.6168, lon = 44.0341)
    private fun ev(id: String, k: SosKind, who: String, dt: Long, note: String? = null) =
        SosEvent(id, k, "S1", who, "name-$who", t0 + dt, note)
    private fun reduce(vararg e: SosEvent, now: Long = t0 + 60_000) = SosReducer.reduce(open, e.toList(), exp, now)

    @Test fun startsOpen() { assertEquals(SosStatus.Open(0), reduce().status) }

    @Test fun claimMakesItTaken() {
        val v = reduce(ev("c1", SosKind.CLAIM, "A", 10))
        val s = v.status as SosStatus.Claimed
        assertEquals("A", s.responderKey)
    }

    @Test fun onlyOneResponderEarliestWinsRegardlessOfArrivalOrder() {
        val c1 = ev("c1", SosKind.CLAIM, "A", 10); val c2 = ev("c2", SosKind.CLAIM, "B", 12)
        assertEquals("A", (reduce(c2, c1).status as SosStatus.Claimed).responderKey)
        assertEquals("A", (reduce(c1, c2).status as SosStatus.Claimed).responderKey)
    }

    @Test fun releaseReopensAndNextResponderCanClaim() {
        val v = reduce(ev("c1", SosKind.CLAIM, "A", 10), ev("r1", SosKind.RELEASE, "A", 20, "نبود"), ev("c2", SosKind.CLAIM, "B", 30))
        assertEquals("B", (v.status as SosStatus.Claimed).responderKey)
        assertEquals(1, v.round)
        assertEquals("نبود", v.releases.single().note)
    }

    @Test fun releaseByNonResponderIsIgnored() {
        val v = reduce(ev("c1", SosKind.CLAIM, "A", 10), ev("r1", SosKind.RELEASE, "B", 20))
        assertEquals("A", (v.status as SosStatus.Claimed).responderKey)
        assertEquals(0, v.round)
    }

    @Test fun foundClosesForEveryoneAndLaterEventsAreIgnored() {
        val v = reduce(ev("c1", SosKind.CLAIM, "A", 10), ev("f1", SosKind.FOUND, "A", 20), ev("c2", SosKind.CLAIM, "B", 30))
        assertTrue(v.status is SosStatus.Found); assertTrue(v.isClosed)
        assertFalse((v.status as SosStatus.Found).byRequester)
    }

    @Test fun requesterCanConfirmFound() {
        val v = reduce(ev("f1", SosKind.FOUND, "REQ", 20))
        assertTrue((v.status as SosStatus.Found).byRequester)
    }

    @Test fun strangerCannotCloseOrCancel() {
        val v = reduce(ev("f1", SosKind.FOUND, "X", 20), ev("x1", SosKind.CANCEL, "X", 21))
        assertEquals(SosStatus.Open(0), v.status)
    }

    @Test fun foundFromClaimantCountsEvenIfClaimArrivesLater() {
        // found has an earlier timestamp than the claim because of clock skew; still accepted
        val v = reduce(ev("f1", SosKind.FOUND, "A", 5), ev("c1", SosKind.CLAIM, "A", 10))
        assertTrue(v.status is SosStatus.Found)
    }

    @Test fun requesterCancels() { assertTrue(reduce(ev("x", SosKind.CANCEL, "REQ", 5)).status is SosStatus.Cancelled) }

    @Test fun expiresWhenNotClosed() { assertEquals(SosStatus.Expired, reduce(now = exp + 1).status) }

    @Test fun requesterCannotClaimOwnSos() { assertEquals(SosStatus.Open(0), reduce(ev("c", SosKind.CLAIM, "REQ", 5)).status) }

    @Test fun duplicateEventsAreIdempotent() {
        val c = ev("c1", SosKind.CLAIM, "A", 10)
        assertEquals(reduce(c).status, reduce(c, c, c).status)
        assertEquals(2, reduce(c, c).timeline.size)
    }

    @Test fun alertRingGrowsAndReleasedHelperIsNotNagged() {
        val v0 = reduce()
        assertEquals(300.0, SosTargeting.radiusM(v0, t0)!!, 0.1)
        assertEquals(600.0, SosTargeting.radiusM(v0, t0 + 4 * 60_000)!!, 0.1)
        assertNull(SosTargeting.radiusM(v0, t0 + 60 * 60_000))
        // 0.01° lat ≈ 1.1 km away: not alerted at first, alerted later
        assertFalse(SosTargeting.shouldAlert(v0, "Z", 32.6268, 44.0341, t0))
        assertTrue(SosTargeting.shouldAlert(v0, "Z", 32.6268, 44.0341, t0 + 9 * 60_000))
        assertTrue(SosTargeting.shouldAlert(v0, "Z", null, null, t0))
        val released = reduce(ev("c1", SosKind.CLAIM, "A", 10), ev("r1", SosKind.RELEASE, "A", 20))
        assertFalse(SosTargeting.shouldAlert(released, "A", 32.6168, 44.0341, t0 + 30))
        assertTrue(SosTargeting.shouldAlert(released, "B", 32.6168, 44.0341, t0 + 30))
        assertFalse(SosTargeting.shouldAlert(released, "REQ", 32.6168, 44.0341, t0 + 30))
    }
}
