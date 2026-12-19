package ir.ashganharam.app

import ir.ashganharam.app.core.mesh2.BloomFilter
import ir.ashganharam.app.core.mesh2.InventoryDigest
import org.junit.Assert.*
import org.junit.Test

class BloomTest {
    private fun ids(n: Int, p: String = "m") = List(n) { "$p${it}abcdef0123456789" }

    @Test fun sizing() {
        val m = BloomFilter.optimalBits(500, 0.01)
        assertEquals(4793.0, m.toDouble(), 5.0)          // ≈ 4.8 kbit ≈ 600 bytes
        assertEquals(7, BloomFilter.optimalHashes(500, m))
    }

    @Test fun noFalseNegatives() {
        val f = BloomFilter.of(ids(500), 0.01, salt = 42)
        ids(500).forEach { assertTrue(f.mightContain(it)) }
    }

    @Test fun falsePositiveRateNearTarget() {
        val f = BloomFilter.of(ids(500), 0.01, salt = 7)
        val fp = ids(20_000, "x").count { f.mightContain(it) }
        assertTrue("fp=$fp", fp < 20_000 * 0.025)
    }

    @Test fun saltChangesFalsePositives() {
        val have = ids(500)
        val probe = ids(5000, "q")
        val a = BloomFilter.of(have, 0.05, salt = 1).let { f -> probe.filter { f.mightContain(it) }.toSet() }
        val b = BloomFilter.of(have, 0.05, salt = 2).let { f -> probe.filter { f.mightContain(it) }.toSet() }
        // the same message is rarely a false positive in two sessions with different salts
        assertTrue(a.intersect(b).size < maxOf(3, a.size / 5))
    }

    @Test fun roundTripBytes() {
        val f = BloomFilter.of(ids(100), 0.01, salt = 99)
        val g = BloomFilter(f.bits, f.hashes, f.salt, f.bytes())
        ids(100).forEach { assertTrue(g.mightContain(it)) }
    }

    @Test fun emptyFilterContainsNothing() {
        val f = BloomFilter.of(emptyList(), 0.01, salt = 3)
        assertFalse(f.mightContain("anything-at-all-123"))
    }

    @Test fun digestOrderIndependent() {
        val a = InventoryDigest.of(listOf("a1", "b2", "c3")); val b = InventoryDigest.of(listOf("c3", "a1", "b2"))
        assertArrayEquals(a, b)
        assertFalse(a.contentEquals(InventoryDigest.of(listOf("a1", "b2"))))
        assertTrue(InventoryDigest.isEmpty(InventoryDigest.of(emptyList())))
        assertEquals(8, a.size)
    }
}
