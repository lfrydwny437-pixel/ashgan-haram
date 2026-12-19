package ir.ashganharam.app

import ir.ashganharam.app.core.mesh2.EvictionPolicy
import ir.ashganharam.app.core.mesh2.Prio
import ir.ashganharam.app.core.mesh2.WfqScheduler
import org.junit.Assert.*
import org.junit.Test

class MeshQueueTest {
    @Test fun classes() {
        assertEquals(Prio.P0, Prio.of("sos")); assertEquals(Prio.P0, Prio.of("sos-cancel")); assertEquals(Prio.P0, Prio.of("sos-ping"))
        assertEquals(Prio.P1, Prio.of("ack")); assertEquals(Prio.P1, Prio.of("caravan-key"))
        assertEquals(Prio.P1, Prio.of("caravan-msg", carriesLocation = true)); assertEquals(Prio.P2, Prio.of("caravan-msg"))
        assertEquals(Prio.P2, Prio.of("dm-msg")); assertEquals(Prio.P3, Prio.of("chat")); assertEquals(Prio.P3, Prio.of("lostfound"))
        assertEquals(Prio.P4, Prio.of("media-chunk"))
    }

    @Test fun sosAlwaysFirst() {
        val q = WfqScheduler<String>()
        repeat(20) { q.add(Prio.P3, "c$it") }; repeat(5) { q.add(Prio.P4, "m$it") }
        q.add(Prio.P0, "sos")
        assertEquals("sos", q.poll()!!.second)
        q.add(Prio.P0, "sos2")
        assertEquals("sos2", q.poll()!!.second)
    }

    @Test fun weightedShares() {
        val q = WfqScheduler<Int>()
        for (p in listOf(Prio.P1, Prio.P2, Prio.P3, Prio.P4)) repeat(1000) { q.add(p, it) }
        val first = List(500) { q.poll()!!.first }.groupingBy { it }.eachCount()
        // Shares 25/15/8/2 of 50 → 50 %, 30 %, 16 %, 4 %
        assertEquals(250.0, first[Prio.P1]!!.toDouble(), 15.0)
        assertEquals(150.0, first[Prio.P2]!!.toDouble(), 15.0)
        assertEquals(80.0, first[Prio.P3]!!.toDouble(), 12.0)
        assertTrue("P4 must not starve", (first[Prio.P4] ?: 0) >= 10)
    }

    @Test fun lowClassProgressesAlone() {
        val q = WfqScheduler<Int>()
        q.add(Prio.P4, 1); q.add(Prio.P4, 2)
        assertEquals(Prio.P4 to 1, q.poll()); assertEquals(Prio.P4 to 2, q.poll()); assertNull(q.poll())
    }

    @Test fun byteCostFairness() {
        val q = WfqScheduler<Int> { it }
        q.quantum = 100
        repeat(50) { q.add(Prio.P1, 2000) }   // big caravan items
        repeat(50) { q.add(Prio.P2, 100) }    // small private texts
        val order = List(30) { q.poll()!!.first }
        assertTrue(order.count { it == Prio.P2 } > 10)
    }

    @Test fun removeAndDrain() {
        val q = WfqScheduler<String>()
        q.add(Prio.P2, "a"); q.add(Prio.P2, "b"); q.add(Prio.P3, "c")
        assertEquals(1, q.removeIf { it == "b" })
        assertEquals(listOf("a", "c"), q.drain().map { it.second })
        assertTrue(q.isEmpty())
    }

    @Test fun evictionNeverTouchesSos() {
        val plan = EvictionPolicy.plan(mapOf(Prio.P0 to 900, Prio.P3 to 100, Prio.P4 to 50), totalCap = 600, relayStation = false)
        assertNull(plan[Prio.P0])
        assertEquals(50, plan[Prio.P4]); assertEquals(100, plan[Prio.P3])
    }

    @Test fun evictionLowestFirst() {
        val plan = EvictionPolicy.plan(mapOf(Prio.P1 to 100, Prio.P2 to 100, Prio.P3 to 300, Prio.P4 to 200), totalCap = 600, relayStation = false)
        assertEquals(100, plan[Prio.P4]); assertNull(plan[Prio.P3]); assertNull(plan[Prio.P1])
        val relay = EvictionPolicy.plan(mapOf(Prio.P4 to 900), 5000, relayStation = true)
        assertTrue(relay.isEmpty())
    }
}
