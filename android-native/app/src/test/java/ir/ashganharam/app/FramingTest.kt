package ir.ashganharam.app

import ir.ashganharam.app.core.mesh2.B64
import ir.ashganharam.app.core.mesh2.BinReader
import ir.ashganharam.app.core.mesh2.BinWriter
import ir.ashganharam.app.core.mesh2.BloomFilter
import ir.ashganharam.app.core.mesh2.Frame
import ir.ashganharam.app.core.mesh2.WireEnvelope
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FramingTest {
    private fun env(i: Int, payload: String = "{\"v\":1,\"kind\":\"chat\",\"text\":\"سلام زائر $i\",\"n\":\"علی\"}", copies: Int = 0): WireEnvelope {
        val p = payload.toByteArray()
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(p).joinToString("") { "%02x".format(it) }
        return WireEnvelope(1, "%032x".format(i), "MCowBQYDK2VwAyEA" + "k".repeat(40), listOf("public-broadcast-channel-v1"),
            1_700_000_000_000 + i, 1_700_000_000_000 + i + 6 * 3600_000, 4, i % 4, p, sha, ByteArray(64) { (it * 7 + i).toByte() }, copies)
    }

    @Test fun base64MatchesJdk() {
        for (n in 0..40) {
            val b = ByteArray(n) { (it * 37 + n).toByte() }
            val ours = B64.encode(b); assertEquals(java.util.Base64.getEncoder().encodeToString(b), ours)
            assertArrayEquals(b, B64.decode(ours))
            assertArrayEquals(b, B64.decode(B64.encode(b, url = true)))
        }
    }

    @Test fun varints() {
        val w = BinWriter(); listOf(0L, 1L, 127L, 128L, 300L, 1_700_000_000_000L, Long.MAX_VALUE).forEach { w.varint(it) }
        val r = BinReader(w.toByteArray())
        listOf(0L, 1L, 127L, 128L, 300L, 1_700_000_000_000L, Long.MAX_VALUE).forEach { assertEquals(it, r.varint()) }
    }

    @Test fun batchRoundTripCompressed() {
        val items = List(20) { env(it, copies = it % 3) }
        val f = Frame.batch(items)
        assertTrue(Frame.isFrame(f)); assertNotEquals('{'.code.toByte(), f[0])
        val d = Frame.decode(f) as Frame.Decoded.Batch
        assertTrue(d.compressed)
        assertEquals(items, d.items)
    }

    @Test fun binaryIsSmallerThanJson() {
        val items = List(10) { env(it) }
        val json = items.sumOf { it.toJson().toByteArray().size }
        val bin = Frame.batch(items).size
        assertTrue("bin=$bin json=$json", bin < json / 2)
    }

    @Test fun jsonRoundTripKeepsSignedFields() {
        val e = env(5, copies = 4)
        val back = WireEnvelope.fromJson(e.toJson(), copies = 4)!!
        assertEquals(e, back)
        val o = JSONObject(e.toJson())
        assertEquals(11, o.length())   // exactly the v1 field set, so v1.4/1.5 phones accept it
    }

    @Test fun packSplitsUnderLimit() {
        val big = "x".repeat(20_000)
        val items = List(5) { env(it, "{\"v\":1,\"kind\":\"media-chunk\",\"d\":\"$big$it\"}") }
        val frames = Frame.pack(items, compress = false)
        assertTrue(frames.size >= 4)
        frames.forEach { assertTrue(it.size <= 32 * 1024) }
        assertEquals(items, frames.flatMap { (Frame.decode(it) as Frame.Decoded.Batch).items })
    }

    @Test fun bloomAndPingFrames() {
        val bf = BloomFilter.of(listOf("a", "b", "c"), 0.01, 1234L)
        val d = Frame.decode(Frame.bloom(bf, 3)) as Frame.Decoded.Bloom
        assertEquals(1234L, d.filter.salt); assertEquals(3, d.inventory); assertTrue(d.filter.mightContain("b"))
        val p = Frame.decode(Frame.ping(777L)) as Frame.Decoded.Ping
        assertEquals(777L, p.t); assertFalse(p.pong)
        assertTrue((Frame.decode(Frame.ping(5L, pong = true)) as Frame.Decoded.Ping).pong)
    }

    @Test fun rejectsGarbageAndJson() {
        assertNull(Frame.decode("{\"schemaVersion\":1}".toByteArray()))
        assertNull(Frame.decode(byteArrayOf(0xA7.toByte(), 9, 1, 0, 1)))              // future version
        assertNull(Frame.decode(byteArrayOf(0xA7.toByte(), 2, 1, 1, 5, 6, 7, 8)))       // broken deflate
        assertNull(Frame.decode(byteArrayOf(0xA7.toByte(), 2, 1, 0, 0x7f)))             // claims 127 envelopes
        assertFalse(Frame.isFrame("{}".toByteArray()))
    }

    @Test fun zipBombLimited() {
        val huge = ByteArray(2_000_000)
        assertNull(Frame.inflate(Frame.deflate(huge), 256 * 1024))
    }
}
