package ir.ashganharam.app

import ir.ashganharam.app.core.mesh2.Backoff
import ir.ashganharam.app.core.mesh2.Gossip
import ir.ashganharam.app.core.mesh2.Prio
import org.junit.Assert.*
import org.junit.Test

class GossipTest {
    @Test fun probability() {
        assertEquals(1.0, Gossip.relayProbability(Prio.P3, 2), 0.0)
        assertEquals(0.3, Gossip.relayProbability(Prio.P3, 10), 1e-9)
        assertEquals(1.0, Gossip.relayProbability(Prio.P0, 50), 0.0)
    }

    @Test fun sosAlwaysPushed() {
        assertTrue(Gossip.shouldPush(Prio.P0, 40, 10, 0.99))
    }

    @Test fun countSuppression() {
        assertFalse(Gossip.shouldPush(Prio.P3, 1, 3, 0.0))
        assertTrue(Gossip.shouldPush(Prio.P3, 1, 2, 0.0))
    }

    @Test fun densityLimitsStorm() {
        val rnd = java.util.Random(1)
        val pushes = (0 until 1000).count { Gossip.shouldPush(Prio.P3, 30, 1, rnd.nextDouble()) }
        assertEquals(100.0, pushes.toDouble(), 30.0)
    }

    @Test fun hopCap() {
        assertEquals(4, Gossip.hopCap(Prio.P3, 1, 4))
        assertEquals(2, Gossip.hopCap(Prio.P3, 10, 4))
        assertEquals(8, Gossip.hopCap(Prio.P0, 30, 8))
        assertEquals(6, Gossip.hopCap(Prio.P1, 30, 6))
    }

    @Test fun sprayAndWait() {
        assertEquals(4 to 4, Gossip.spray(8, false))
        assertEquals(1 to 2, Gossip.spray(3, false))
        assertEquals(0 to 1, Gossip.spray(1, false))        // wait phase
        assertEquals(1 to 1, Gossip.spray(1, true))         // direct delivery
        // total copies stay ≤ L across a spray tree
        var total = 0
        fun spread(c: Int) { total++; var left = c; while (left > 1) { val (g, k) = Gossip.spray(left, false); spread(g); left = k } }
        spread(Gossip.SPRAY_COPIES)
        assertEquals(Gossip.SPRAY_COPIES, total)
        assertEquals(8, Gossip.defaultCopies(0)); assertEquals(2, Gossip.defaultCopies(2)); assertEquals(1, Gossip.defaultCopies(9))
    }

    @Test fun backoff() {
        val b = Backoff()
        assertTrue(b.allowed("e", 0))
        assertEquals(2000, b.onFailure("e", 0)); assertFalse(b.allowed("e", 1000)); assertTrue(b.allowed("e", 2000))
        assertEquals(4000, b.onFailure("e", 2000)); assertEquals(8000, b.onFailure("e", 6000)); assertEquals(16000, b.onFailure("e", 14000))
        assertEquals(600_000, b.onFailure("e", 30000)); assertTrue(b.blacklisted("e", 40000))
        b.onSuccess("e"); assertTrue(b.allowed("e", 40000)); assertEquals(0, b.failures("e"))
    }
}
