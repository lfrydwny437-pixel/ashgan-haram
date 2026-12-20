package ir.ashganharam.app

import ir.ashganharam.app.core.routing.PedGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RoutingTest {
    companion object {
        lateinit var real: PedGraph
        @BeforeClass @JvmStatic fun load() {
            real = PedGraph.map(File("src/main/assets/routing/ped-graph-v2.bin"))
        }
    }

    /** A 3x3 grid (100 m spacing) with one missing link, to check A* picks the shortest legal path. */
    private class Arrays(val lat: IntArray, val lon: IntArray, val first: IntArray, val target: IntArray, val packed: IntArray)
    private fun grid(): PedGraph = gridArrays().let { PedGraph(it.lat, it.lon, it.first, it.target, it.packed) }

    private fun gridArrays(): Arrays {
        val lat = IntArray(9); val lon = IntArray(9)
        for (r in 0..2) for (c in 0..2) { lat[r * 3 + c] = 32_600_000 + r * 900; lon[r * 3 + c] = 44_000_000 + c * 1065 }
        val edges = mutableListOf<Pair<Int, Int>>()
        for (r in 0..2) for (c in 0..2) {
            val i = r * 3 + c
            if (c < 2 && i != 3) { edges += i to i + 1; edges += i + 1 to i }   // 3-4 removed
            if (r < 2) { edges += i to i + 3; edges += i + 3 to i }
        }
        val byFrom = edges.groupBy { it.first }
        val first = IntArray(10); val tgt = ArrayList<Int>(); val pk = ArrayList<Int>()
        for (i in 0 until 9) {
            first[i] = tgt.size
            byFrom[i].orEmpty().forEach { (a, b) ->
                tgt += b
                val d = PedGraph.distanceM(lat[a] / 1e6, lon[a] / 1e6, lat[b] / 1e6, lon[b] / 1e6)
                pk += (0 shl 24) or (d * 10).toInt()
            }
        }
        first[9] = tgt.size
        return Arrays(lat, lon, first, tgt.toIntArray(), pk.toIntArray())
    }

    @Test fun astarFindsShortestOnGrid() {
        val g = grid()
        val r = g.route(0, 8)!!
        assertEquals(0, r.nodes.first()); assertEquals(8, r.nodes.last())
        assertEquals(5, r.nodes.size)                   // 4 steps of ~100 m
        assertTrue(r.lengthM in 380.0..420.0)
        val r2 = g.route(3, 4)!!                        // direct link missing → detour of 3 steps
        assertEquals(4, r2.nodes.size)
    }

    /** §2.17: a hazard zone around node 1 makes A* walk round it; penalties below 1 are clamped (admissible). */
    @Test fun avoidZoneDetours() {
        val g = grid()
        assertEquals(listOf(0, 1, 2), g.route(0, 2)!!.nodes.toList())
        val zone = ir.ashganharam.app.core.routing.Avoid.fromHazard("closed", g.lat(1), g.lon(1))
        val r = g.route(0, 2, penalty = { la, lo -> ir.ashganharam.app.core.routing.Avoid.factor(listOf(zone), la, lo) })!!
        assertTrue(1 !in r.nodes.toList()); assertEquals(0, r.nodes.first()); assertEquals(2, r.nodes.last())
        assertTrue(r.lengthM in 560.0..640.0)         // real metres, not the penalised cost
        assertEquals(listOf(0, 1, 2), g.route(0, 2, penalty = { _, _ -> 0.1 })!!.nodes.toList())
    }

    @Test fun binaryRoundTrip() {
        val g = grid(); val a = gridArrays()
        val out = ByteArrayOutputStream()
        fun ints(a: IntArray) { val b = ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN); a.forEach { b.putInt(it) }; out.write(b.array()) }
        val h = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
        h.put("AHRG".toByteArray()); h.putShort(1); h.putShort(0); h.putInt(g.nodeCount); h.putInt(g.edgeCount)
        out.write(h.array())
        ints(a.lat); ints(a.lon); ints(a.first); ints(a.target); ints(a.packed)
        val back = PedGraph.read(ByteArrayInputStream(out.toByteArray()))
        assertEquals(g.route(0, 8)!!.lengthM, back.route(0, 8)!!.lengthM, 0.001)
    }

    @Test fun realGraphLoads() {
        assertTrue(real.nodeCount > 100_000)
        assertTrue(real.edgeCount > 2 * 100_000)
    }

    @Test fun husaynToAbbasIsShortWalk() {
        val a = real.nearest(32.6164, 44.0324); val b = real.nearest(32.6172, 44.0358)
        val r = real.route(a, b)
        assertNotNull(r)
        // Straight line is ~330 m; the walk must be at least that and not absurdly longer.
        assertTrue("length ${r!!.lengthM}", r.lengthM in 320.0..900.0)
        assertTrue(r.walkMinutes in 4..15)
    }

    @Test fun najafToKarbalaFollowsTheRoad() {
        val a = real.nearest(31.9958, 44.3146); val b = real.nearest(32.6164, 44.0324)
        val r = real.route(a, b, maxExpanded = 2_000_000)
        assertNotNull(r)
        // ~74 km straight line; the walking road (Ya Husayn road) is ~80 km.
        assertTrue("length ${r!!.lengthM}", r.lengthM in 74_000.0..95_000.0)
    }

    @Test fun graphV2CoversAllIraq() {
        // Baghdad (Kadhimiya), Samarra and Basra are now inside the graph.
        assertTrue(real.nearest(33.3799, 44.3381) >= 0)
        assertTrue(real.nearest(34.1986, 43.8739) >= 0)
        assertTrue(real.nearest(30.5085, 47.7804) >= 0)
    }

    @Test fun kadhimiyaToBaghdadCentreRoutes() {
        val a = real.nearest(33.3799, 44.3381); val b = real.nearest(33.3152, 44.3661)
        val r = real.route(a, b)
        assertNotNull(r)
        assertTrue("length ${r!!.lengthM}", r.lengthM in 7_000.0..16_000.0)
    }

    @Test fun nearestRejectsFarPoints() {
        assertEquals(-1, real.nearest(35.7, 51.4))     // Tehran: outside the graph
        assertTrue(real.nearest(32.6168, 44.0341) >= 0)
        assertNull(real.route(-1, 5))
    }
}
