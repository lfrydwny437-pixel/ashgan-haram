package ir.ashganharam.app

import ir.ashganharam.app.core.mesh2.LinkStatus
import ir.ashganharam.app.core.mesh2.LinkTracker
import ir.ashganharam.app.core.mesh2.LinkWatchdog
import ir.ashganharam.app.core.mesh2.MeshPermissions
import org.junit.Assert.*
import org.junit.Test

/** v1.19: phone-to-phone connection state machine, watchdog, permissions per Android version, status chip. */
class ConnectionStateTest {
    private val ping = { _: String -> true }

    @Test fun happyPathAndNoDoubleRequest() {
        val t = LinkTracker()
        t.onFound("e1", "AAAA", 0)
        assertTrue(t.onRequest("e1", 10))
        assertFalse("already requesting", t.onRequest("e1", 11))
        assertEquals(LinkTracker.Result.Fresh, t.onResult("e1", true, "AAAA", 20))
        assertEquals(listOf("e1"), t.connected())
        assertFalse("connected endpoints are not requested again", t.canRequest("e1"))
    }

    @Test fun sameIdentityUnderTwoEndpointsIsDeduplicated() {
        val t = LinkTracker()
        t.onFound("e1", "AAAA", 0); t.onFound("e2", "AAAA", 0)
        assertTrue(t.onRequest("e1", 1))
        assertFalse("same phone already being connected", t.canRequest("e2"))
        t.onResult("e1", true, "AAAA", 2)
        // the other side initiated through its new advertisement anyway
        t.onInitiated("e2", "AAAA", 3)
        val r = t.onResult("e2", true, "AAAA", 4)
        assertEquals(LinkTracker.Result.Duplicate("e1"), r)
        assertEquals(listOf("e1"), t.connected())
    }

    @Test fun stuckRequestTimesOutAndCanBeRetried() {
        val t = LinkTracker(pendingTimeoutMs = 30_000)
        t.onFound("e1", "B", 0); t.onRequest("e1", 0)
        assertTrue(t.expiredPending(29_999).isEmpty())
        assertEquals(listOf("e1"), t.expiredPending(30_000))
        assertTrue("back to discovered, retry allowed", t.canRequest("e1"))
    }

    @Test fun failedResultAndFailedRequestReturnToDiscovered() {
        val t = LinkTracker()
        t.onFound("e1", "B", 0); t.onRequest("e1", 0)
        t.onRequestFailed("e1"); assertTrue(t.canRequest("e1"))
        t.onRequest("e1", 1)
        assertEquals(LinkTracker.Result.Failed, t.onResult("e1", false, "B", 2))
        assertTrue(t.canRequest("e1"))
    }

    @Test fun unexpectedDropWantsReconnectButPlannedCloseDoesNot() {
        val t = LinkTracker()
        t.onFound("e1", "C", 0); t.onRequest("e1", 0); t.onResult("e1", true, "C", 1)
        assertTrue(t.onDisconnected("e1", 100, expected = false))
        assertTrue(t.wantsReconnect("C", 200))
        assertFalse("window over", t.wantsReconnect("C", 100 + LinkTracker.RECONNECT_WINDOW_MS))
        t.onFound("e2", "D", 0); t.onRequest("e2", 0); t.onResult("e2", true, "D", 1)
        assertFalse(t.onDisconnected("e2", 100, expected = true))
        assertFalse(t.wantsReconnect("D", 200))
        assertFalse("unknown endpoint", t.onDisconnected("zz", 1, false))
    }

    @Test fun keepaliveThenDeadLinkDetection() {
        val t = LinkTracker(keepaliveMs = 60_000, deadMs = 150_000)
        t.onFound("e1", "E", 0); t.onRequest("e1", 0); t.onResult("e1", true, "E", 0)
        assertTrue(t.keepaliveDue(59_000, ping).isEmpty())
        assertEquals(listOf("e1"), t.keepaliveDue(60_000, ping))
        assertTrue("one ping per quiet period", t.keepaliveDue(70_000, ping).isEmpty())
        assertTrue(t.deadLinks(149_000, ping).isEmpty())
        assertEquals(listOf("e1"), t.deadLinks(150_000, ping))
        t.onAlive("e1", 150_000)   // a pong arrives
        assertTrue(t.deadLinks(160_000, ping).isEmpty())
        assertTrue("old peers without ping are never declared dead", t.deadLinks(10_000_000) { false }.isEmpty())
    }

    @Test fun stickyPeersAreProtectedAndReconnected() {
        val t = LinkTracker()
        t.onFound("e1", "F", 0); t.onRequest("e1", 0); t.onResult("e1", true, "F", 0)
        assertTrue(t.protectedLinks().isEmpty())
        t.setSticky("F", true)
        assertEquals(setOf("e1"), t.protectedLinks())
        assertTrue(t.wantsReconnect("F", 0))
        t.setSticky("F", false); assertFalse(t.wantsReconnect("F", 0))
    }

    @Test fun lostDiscoveryKeepsLiveLink() {
        val t = LinkTracker()
        t.onFound("e1", "G", 0); t.onRequest("e1", 0); t.onResult("e1", true, "G", 0)
        t.onLost("e1"); assertEquals(listOf("e1"), t.connected())
        t.onFound("e2", "H", 0); t.onLost("e2"); assertNull(t.state("e2"))
    }

    @Test fun watchdogNeverRestartsWhileLinked() {
        val six = 6L * 60 * 1000
        assertFalse(LinkWatchdog.shouldRestart(true, 1, 0, 0, six))
        assertTrue(LinkWatchdog.shouldRestart(true, 0, 0, 0, six))
        assertFalse(LinkWatchdog.shouldRestart(false, 0, 0, 0, six))
        assertFalse("recent restart", LinkWatchdog.shouldRestart(true, 0, 0, six - 1000, six))
    }

    @Test fun permissionsPerAndroidVersion() {
        assertEquals(listOf(MeshPermissions.COARSE), MeshPermissions.required(21))
        assertEquals(listOf(MeshPermissions.FINE), MeshPermissions.required(29))
        assertTrue(MeshPermissions.required(31).containsAll(listOf(MeshPermissions.FINE, MeshPermissions.BT_SCAN, MeshPermissions.BT_ADV, MeshPermissions.BT_CONNECT)))
        val t = MeshPermissions.required(33)
        assertFalse("location not needed for the mesh on 13+", MeshPermissions.FINE in t)
        assertTrue(MeshPermissions.WIFI_NEARBY in t)
        assertTrue(MeshPermissions.FINE in MeshPermissions.request(32))
        assertFalse(MeshPermissions.FINE in MeshPermissions.request(34))
        // fine satisfies coarse on old phones
        assertTrue(MeshPermissions.missing(23) { it == MeshPermissions.FINE }.isEmpty())
        // Android 12 with approximate location only
        val granted = setOf(MeshPermissions.COARSE, MeshPermissions.BT_SCAN, MeshPermissions.BT_ADV, MeshPermissions.BT_CONNECT)
        assertEquals(MeshPermissions.Problem.PRECISE_LOCATION, MeshPermissions.problem(31) { it in granted })
        assertEquals(MeshPermissions.Problem.NEARBY_DEVICES, MeshPermissions.problem(33) { it == MeshPermissions.WIFI_NEARBY })
        assertEquals(MeshPermissions.Problem.WIFI_DEVICES, MeshPermissions.problem(33) { it != MeshPermissions.WIFI_NEARBY })
        assertEquals(MeshPermissions.Problem.NONE, MeshPermissions.problem(33) { true })
    }

    @Test fun statusChip() {
        assertEquals(LinkStatus.Kind.OFF, LinkStatus.of(false, false, false, 0, 0))
        assertEquals(LinkStatus.Kind.PROBLEM, LinkStatus.of(true, false, true, 0, 0))
        assertEquals(LinkStatus.Kind.CONNECTED, LinkStatus.of(true, true, false, 1, 2))
        assertEquals(LinkStatus.Kind.CONNECTING, LinkStatus.of(true, true, false, 1, 0))
        assertEquals(LinkStatus.Kind.SEARCHING, LinkStatus.of(true, true, false, 0, 0))
    }
}
