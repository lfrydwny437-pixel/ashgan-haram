package ir.ashganharam.app

import ir.ashganharam.app.core.caravan.CaravanCrypto
import ir.ashganharam.app.core.caravan.CaravanLedger
import ir.ashganharam.app.core.caravan.CaravanRow
import ir.ashganharam.app.core.caravan.DeliveryStage
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaravanCryptoTest {
    private val gid = "g0123456789abcdef0123456789abcd"

    @Test fun groupMessageRoundTrip() {
        val k = CaravanCrypto.newGroupKey()
        val aad = CaravanCrypto.messageAad(gid, 1, "m1")
        val sealed = CaravanCrypto.seal(k, "سلام کاروان".toByteArray(), aad)
        assertEquals("سلام کاروان", String(CaravanCrypto.open(k, sealed, aad)!!))
        assertFalse(String(sealed, Charsets.ISO_8859_1).contains("سلام"))
    }

    @Test fun relayWithoutKeyOrWithTamperingCannotRead() {
        val k = CaravanCrypto.newGroupKey()
        val aad = CaravanCrypto.messageAad(gid, 1, "m1")
        val sealed = CaravanCrypto.seal(k, "secret".toByteArray(), aad)
        assertNull(CaravanCrypto.open(CaravanCrypto.newGroupKey(), sealed, aad))
        val bad = sealed.copyOf(); bad[bad.size - 3] = (bad[bad.size - 3].toInt() xor 1).toByte()
        assertNull(CaravanCrypto.open(k, bad, aad))
        // a message cannot be replayed under another id / epoch / group
        assertNull(CaravanCrypto.open(k, sealed, CaravanCrypto.messageAad(gid, 1, "m2")))
        assertNull(CaravanCrypto.open(k, sealed, CaravanCrypto.messageAad(gid, 2, "m1")))
    }

    @Test fun keyWrapOnlyForTheMember() {
        val member = CaravanCrypto.newX25519(); val other = CaravanCrypto.newX25519()
        val gk = CaravanCrypto.newGroupKey()
        val w = CaravanCrypto.wrapTo(member.publicKey, gk, "$gid|1")
        assertArrayEquals(gk, CaravanCrypto.unwrap(member.privateKey, w, "$gid|1"))
        assertNull(CaravanCrypto.unwrap(other.privateKey, w, "$gid|1"))
        assertNull(CaravanCrypto.unwrap(member.privateKey, w, "$gid|2"))
    }

    @Test fun rotationExcludesRemovedMember() {
        val stay = CaravanCrypto.newX25519(); val removed = CaravanCrypto.newX25519()
        val k1 = CaravanCrypto.newGroupKey()
        val k2 = CaravanCrypto.newGroupKey()
        assertNotEquals(k1.toList(), k2.toList())
        // Leader wraps epoch 2 only to the remaining member.
        val wStay = CaravanCrypto.wrapTo(stay.publicKey, k2, "$gid|2")
        val sealed = CaravanCrypto.seal(k2, "بعد از حذف".toByteArray(), CaravanCrypto.messageAad(gid, 2, "m9"))
        assertNull(CaravanCrypto.unwrap(removed.privateKey, wStay, "$gid|2"))
        assertNull(CaravanCrypto.open(k1, sealed, CaravanCrypto.messageAad(gid, 2, "m9")))  // old key is useless
        val got = CaravanCrypto.unwrap(stay.privateKey, wStay, "$gid|2")!!
        assertEquals("بعد از حذف", String(CaravanCrypto.open(got, sealed, CaravanCrypto.messageAad(gid, 2, "m9"))!!))
    }

    @Test fun joinCodeProof() {
        val code = CaravanCrypto.newJoinCode()
        assertTrue(code.matches(Regex("[A-Z2-9]{5}-[A-Z2-9]{5}")))
        val kp = CaravanCrypto.newX25519()
        val proof = CaravanCrypto.joinProof(code, kp.publicKey, "SIGNKEY")
        assertTrue(CaravanCrypto.verifyJoinProof(code.lowercase().replace("-", " "), kp.publicKey, "SIGNKEY", proof))
        assertFalse(CaravanCrypto.verifyJoinProof("AAAAA-BBBBB", kp.publicKey, "SIGNKEY", proof))
        assertFalse(CaravanCrypto.verifyJoinProof(code, kp.publicKey, "OTHER", proof))
        assertEquals(CaravanCrypto.codeTag(code), CaravanCrypto.codeTag(code.lowercase()))
    }

    private fun msg(id: String, who: String, mine: Boolean, handed: Int = 0, t: Long = 1) =
        CaravanRow(id, gid, who, mine, t, handed, "msg", text = "t-$id")
    private fun ack(id: String, who: String, vararg ids: String) = CaravanRow(id, gid, who, false, 2, 0, "ack", ids.toList())

    @Test fun dedupeAndDeliveryStatus() {
        val me = "ME"; val members = setOf("ME", "A", "B")
        val rows = listOf(
            msg("m1", me, true, handed = 0), msg("m2", me, true, handed = 2), msg("m3", me, true, handed = 1),
            msg("m3", me, true, handed = 1),                      // same message seen twice
            msg("x1", "A", false), msg("x1", "A", false),
            ack("a1", "A", "m3"), ack("a1", "A", "m3"),            // duplicate receipt
            ack("a2", "B", "m3"), ack("a3", "B", "m3"),            // same member acking twice
            ack("a4", "STRANGER", "m3"), ack("a5", me, "m3"),      // non-member and myself do not count
        )
        val items = CaravanLedger.build(rows, gid, me, members)
        assertEquals(listOf("m1", "m2", "m3", "x1"), items.map { it.messageId }.sorted())
        val byId = items.associateBy { it.messageId }
        assertEquals(DeliveryStage.QUEUED, byId["m1"]!!.stage)
        assertEquals(DeliveryStage.SENT_TO_NETWORK, byId["m2"]!!.stage)
        assertEquals(DeliveryStage.DELIVERED, byId["m3"]!!.stage)
        assertEquals(2, byId["m3"]!!.deliveredTo)
    }

    @Test fun pendingAcksAreSentOnce() {
        val rows = listOf(msg("x1", "A", false), msg("x2", "A", false), ack("k1", "ME", "x1"))
        assertEquals(listOf("x2"), CaravanLedger.pendingAcks(rows, gid, "ME"))
    }
}
