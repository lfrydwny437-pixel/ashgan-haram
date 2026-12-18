package ir.ashganharam.app

import ir.ashganharam.app.core.caravan.CaravanCrypto
import ir.ashganharam.app.core.media.MediaChunker
import ir.ashganharam.app.core.media.MediaCrypto
import ir.ashganharam.app.core.media.MediaKind
import ir.ashganharam.app.core.media.MediaMeta
import ir.ashganharam.app.core.media.MediaPolicy
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MediaTest {
    private fun photo(size: Int): Pair<MediaMeta, ByteArray> {
        val data = Random(size).nextBytes(size)
        return MediaMeta(MediaChunker.newId(), MediaKind.PHOTO, "image/webp", size, MediaChunker.count(size), MediaChunker.sha256Hex(data), "AAAA", 1280, 960) to data
    }

    @Test fun splitJoinRoundTrip() {
        for (size in listOf(1, MediaChunker.CHUNK - 1, MediaChunker.CHUNK, MediaChunker.CHUNK + 1, 150 * 1024)) {
            val (meta, data) = photo(size)
            val parts = MediaChunker.split(data)
            assertEquals(meta.chunks, parts.size)
            assertTrue(parts.all { it.size <= MediaChunker.CHUNK })
            assertArrayEquals(data, MediaChunker.join(parts.withIndex().associate { it.index to it.value }, meta))
        }
    }

    @Test fun joinNeedsEveryChunkAndRightHash() {
        val (meta, data) = photo(40_000)
        val parts = MediaChunker.split(data).withIndex().associate { it.index to it.value }
        assertNull(MediaChunker.join(parts - 2, meta))                                        // missing
        assertEquals(listOf(2), MediaChunker.missing(parts.keys - 2, meta.chunks))
        val tampered = parts.toMutableMap().apply { put(1, get(1)!!.copyOf().also { it[5] = (it[5] + 1).toByte() }) }
        assertNull(MediaChunker.join(tampered, meta))                                          // hash mismatch
        // duplicates are harmless: receiving the same chunk again keeps one copy (map key)
        val dup = parts.toMutableMap().apply { put(0, parts[0]!!) }
        assertArrayEquals(data, MediaChunker.join(dup, meta))
    }

    @Test fun chunksFitNearbyBytesLimit() {
        // AES-GCM adds 28 bytes; base64 ×4/3 inside the payload; envelope base64 ×4/3 again + ~700 bytes of fields.
        val sealed = MediaChunker.CHUNK + 28
        val payload = (sealed + 2) / 3 * 4 + 200
        val envelope = (payload + 2) / 3 * 4 + 700
        assertTrue("envelope $envelope", envelope < 32 * 1024)
    }

    @Test fun caravanChunkEncryption() {
        val key = CaravanCrypto.newGroupKey()
        val chunk = Random(1).nextBytes(MediaChunker.CHUNK)
        val sealed = MediaCrypto.seal(key, "gid12345", 2, "a".repeat(32), 3, chunk)
        assertFalse(sealed.contentEquals(chunk))
        assertArrayEquals(chunk, MediaCrypto.open(key, "gid12345", 2, "a".repeat(32), 3, sealed))
        assertNull(MediaCrypto.open(key, "gid12345", 2, "a".repeat(32), 4, sealed))            // moved to another index
        assertNull(MediaCrypto.open(key, "other-gid", 2, "a".repeat(32), 3, sealed))           // another caravan
        assertNull(MediaCrypto.open(CaravanCrypto.newGroupKey(), "gid12345", 2, "a".repeat(32), 3, sealed)) // non-member
    }

    @Test fun metaJsonRoundTripAndLimits() {
        val (meta, _) = photo(100_000)
        assertEquals(meta, MediaMeta.parse(meta.toJson()))
        assertNull(MediaMeta.parse(meta.copy(size = MediaPolicy.MAX_PHOTO_BYTES + 1, chunks = MediaChunker.count(MediaPolicy.MAX_PHOTO_BYTES + 1)).toJson()))
        assertNull(MediaMeta.parse(meta.copy(chunks = meta.chunks + 1).toJson()))
        assertNull(MediaMeta.parse(meta.copy(mime = "application/x-msdownload").toJson()))
        val voice = MediaMeta(MediaChunker.newId(), MediaKind.VOICE, "audio/mp4", 200_000, MediaChunker.count(200_000), "0".repeat(64), durationMs = 100_000, wave = "AAAA")
        assertNotNull(MediaMeta.parse(voice.toJson()))
        assertNull(MediaMeta.parse(voice.copy(durationMs = 10 * 60_000).toJson()))
    }

    @Test fun relayLimitsProtectTheMesh() {
        // public media: only 2 hops
        assertTrue(MediaPolicy.shouldRelay(false, false, 0, 2)); assertTrue(MediaPolicy.shouldRelay(false, false, 1, 2))
        assertFalse(MediaPolicy.shouldRelay(false, false, 2, 2))
        // caravan media: members relay up to maxHops, non-members only near the sender
        assertTrue(MediaPolicy.shouldRelay(true, true, 5, 6)); assertFalse(MediaPolicy.shouldRelay(true, true, 6, 6))
        assertTrue(MediaPolicy.shouldRelay(true, false, 1, 6)); assertFalse(MediaPolicy.shouldRelay(true, false, 2, 6))
    }

    @Test fun senderQuota() {
        val q = MediaPolicy.SenderQuota(3)
        assertTrue(q.allow("s", 0)); assertTrue(q.allow("s", 1)); assertTrue(q.allow("s", 2)); assertFalse(q.allow("s", 3))
        assertTrue(q.allow("other", 3))
        assertTrue(q.allow("s", 3_600_001))   // an hour later
    }
}
