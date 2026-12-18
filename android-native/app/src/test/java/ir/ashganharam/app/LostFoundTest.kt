package ir.ashganharam.app

import ir.ashganharam.app.core.lostfound.LostFound
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LostFoundTest {
    private val alice = "AliceSigningKey0123456789abcdef"
    private val mallory = "MallorySigningKey0123456789abcd"
    private val now = 1_800_000_000_000L

    private fun post(id: String, u: Long, extra: JSONObject.() -> Unit = {}) = JSONObject().put("id", id).put("u", u).put("t", "lost")
        .put("ti", "کیف مشکی").put("d", "کنار عمود ۱۲۰۰").put("pl", "بین‌الحرمین").put("exp", u + LostFound.DAY_MS).apply(extra)

    @Test fun idIsBoundToItsAuthor() {
        val id = LostFound.newId(alice, ByteArray(8) { it.toByte() })
        assertTrue(LostFound.idBelongsTo(id, alice))
        assertFalse(LostFound.idBelongsTo(id, mallory))
        assertNotNull(LostFound.parse(post(id, now), alice, now))
        assertNull("someone else cannot edit/resolve it", LostFound.parse(post(id, now).put("res", true), mallory, now))
    }

    @Test fun rejectsBadPosts() {
        val id = LostFound.newId(alice, ByteArray(8))
        assertNull(LostFound.parse(post(id, now + 3_600_000), alice, now))                                  // from the future
        assertNull(LostFound.parse(post(id, now) { put("exp", now + 5 * LostFound.DAY_MS) }, alice, now))  // > 3 days
        assertNull(LostFound.parse(post(id, now) { put("ti", "x") }, alice, now))                           // no title
        assertNull(LostFound.parse(post(id, now) { put("t", "sold") }, alice, now))                         // unknown type
        val p = LostFound.parse(post(id, now) { put("lat", 2.0).put("lon", 3.0).put("ph", "not base64 !!") }, alice, now)!!
        assertNull(p.lat); assertNull(p.photoB64)   // outside Iraq / bad photo are dropped, the post stays
    }

    @Test fun newestVersionWinsAndResolvedSortsLast() {
        val a = LostFound.newId(alice, ByteArray(8) { 1 }); val b = LostFound.newId(alice, ByteArray(8) { 2 })
        val v1 = LostFound.parse(post(a, now - 2000), alice, now)!!
        val v2 = LostFound.parse(post(a, now - 1000) { put("res", true) }, alice, now)!!
        val other = LostFound.parse(post(b, now - 3000), alice, now)!!
        val board = LostFound.board(listOf(v1, v2, other), now)
        assertEquals(listOf(b, a), board.map { it.id })
        assertTrue(board.last().resolved)
    }

    @Test fun expiredDeletedAndBlockedAreHidden() {
        val a = LostFound.newId(alice, ByteArray(8) { 3 })
        val p = LostFound.parse(post(a, now - 2000), alice, now)!!
        assertTrue(LostFound.board(listOf(p), now + 2 * LostFound.DAY_MS).isEmpty())
        val del = LostFound.parse(post(a, now - 1000) { put("del", true) }, alice, now)!!
        assertTrue(LostFound.board(listOf(p, del), now).isEmpty())
        assertTrue(LostFound.board(listOf(p), now, blocked = setOf(alice)).isEmpty())
    }

    @Test fun reannounceAndExpiryClamp() {
        val a = LostFound.newId(alice, ByteArray(8) { 4 })
        val p = LostFound.parse(post(a, now), alice, now)!!
        assertFalse(LostFound.reannounceDue(p, now, now + 1000))
        assertTrue(LostFound.reannounceDue(p, now - LostFound.REANNOUNCE_MS, now))
        assertEquals(now + 3 * LostFound.DAY_MS, LostFound.clampExpiry(now, 9))
        assertEquals(now + LostFound.DAY_MS, LostFound.clampExpiry(now, 0))
    }

    @Test fun searchFoldsArabicAndPersianLetters() {
        val a = LostFound.newId(alice, ByteArray(8) { 5 })
        val p = LostFound.parse(post(a, now) { put("ti", "كيف مشكي") }, alice, now)!!
        assertTrue(LostFound.matches(p, "کیف"))
        assertFalse(LostFound.matches(p, "گوشی"))
    }
}
