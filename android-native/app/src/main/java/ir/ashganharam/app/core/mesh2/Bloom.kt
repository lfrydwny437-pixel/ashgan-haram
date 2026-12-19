package ir.ashganharam.app.core.mesh2

import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Bloom filter of message IDs for neighbour sync (roadmap §3.3). Pure, unit-tested (BloomTest).
 *
 * Each sync session uses a fresh random [salt], so a false positive never hides the same message twice in a row:
 * a message skipped once is sent in the next session.
 * Size: m = −n·ln p / (ln 2)², k = m/n · ln 2 (500 ids at 1 % ≈ 4.8 kbit ≈ 600 bytes).
 */
class BloomFilter(val bits: Int, val hashes: Int, val salt: Long, private val data: ByteArray = ByteArray((bits + 7) / 8)) {
    init { require(bits in 8..(1 shl 20) && hashes in 1..16 && data.size == (bits + 7) / 8) }

    fun bytes(): ByteArray = data.copyOf()

    fun add(id: String) { forEachIndex(id) { set(it) } }
    fun mightContain(id: String): Boolean { var all = true; forEachIndex(id) { if (!get(it)) all = false }; return all }

    private fun set(i: Int) { data[i ushr 3] = (data[i ushr 3].toInt() or (1 shl (i and 7))).toByte() }
    private fun get(i: Int) = (data[i ushr 3].toInt() and (1 shl (i and 7))) != 0

    private inline fun forEachIndex(id: String, f: (Int) -> Unit) {
        val h1 = hash64(id, salt)
        val h2 = hash64(id, salt xor -0x61c8864680b583ebL) or 1L
        for (i in 0 until hashes) {
            val combined = h1 + i * h2
            f(((combined ushr 1) % bits).toInt())
        }
    }

    companion object {
        fun optimalBits(n: Int, p: Double): Int = ceil(-n.coerceAtLeast(1) * ln(p) / (ln(2.0) * ln(2.0))).toInt().coerceIn(64, 1 shl 20)
        fun optimalHashes(n: Int, bits: Int): Int = (bits.toDouble() / n.coerceAtLeast(1) * ln(2.0)).roundToInt().coerceIn(1, 16)

        fun of(ids: Collection<String>, p: Double = 0.01, salt: Long): BloomFilter {
            val m = optimalBits(ids.size, p)
            val f = BloomFilter(m, optimalHashes(ids.size, m), salt)
            ids.forEach { f.add(it) }
            return f
        }

        /** FNV-1a 64 over the UTF-8 bytes, salted, then a murmur-style finaliser for good bit spread. */
        fun hash64(s: String, salt: Long): Long {
            var h = -0x340d631b7bdddcdbL xor salt
            for (b in s.toByteArray(Charsets.UTF_8)) { h = h xor (b.toLong() and 0xff); h *= 0x100000001b3L }
            h = h xor (h ushr 33); h *= -0xae502812aa7333L; h = h xor (h ushr 33); h *= -0x3b314601e57a13adL; h = h xor (h ushr 33)
            return h
        }
    }
}

/** 8-byte digest of the live queue, advertised in the endpoint header so equal phones need not connect. */
object InventoryDigest {
    fun of(ids: Collection<String>): ByteArray {
        if (ids.isEmpty()) return ByteArray(8)
        val md = java.security.MessageDigest.getInstance("SHA-256")
        ids.sorted().forEach { md.update(it.toByteArray(Charsets.UTF_8)); md.update(0) }
        return md.digest().copyOf(8)
    }
    fun isEmpty(d: ByteArray) = d.all { it.toInt() == 0 }
}
