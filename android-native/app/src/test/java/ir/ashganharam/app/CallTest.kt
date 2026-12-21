package ir.ashganharam.app

import ir.ashganharam.app.core.call.CallFrame
import ir.ashganharam.app.core.call.CallMachine
import ir.ashganharam.app.core.call.CallMachine.Phase
import ir.ashganharam.app.core.call.CallRouter
import ir.ashganharam.app.core.call.ImaAdpcm
import ir.ashganharam.app.core.call.JitterBuffer
import ir.ashganharam.app.core.call.Reach
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

/** v1.20 offline calls: codec, jitter buffer, signaling state machine, frame header, router, reach estimate. */
class CallTest {
    @Test fun adpcmRoundTripIsCloseAndQuarterSize() {
        val pcm = ShortArray(320) { (8000 * sin(it * 2 * Math.PI * 440 / 8000)).toInt().toShort() }
        val enc = ImaAdpcm.encode(pcm)
        assertEquals(4 + 160, enc.size)
        val dec = ImaAdpcm.decode(enc, 320)
        val err = pcm.indices.drop(20).map { abs(pcm[it] - dec[it]) }.average()
        assertTrue("mean error $err", err < 600)
        assertTrue(ImaAdpcm.decode(ByteArray(2), 10).all { it.toInt() == 0 })
        assertTrue(ImaAdpcm.decode(ImaAdpcm.encode(ShortArray(320)), 320).all { abs(it.toInt()) < 16 })
    }

    @Test fun jitterBufferReordersAndConceals() {
        val j = JitterBuffer(depth = 3)
        j.put(1, byteArrayOf(1)); assertNull("not primed", j.take())
        j.put(0, byteArrayOf(0)); j.put(3, byteArrayOf(3))
        assertArrayEquals(byteArrayOf(0), j.take())
        assertArrayEquals(byteArrayOf(1), j.take())
        assertNull("2 lost", j.take()); assertEquals(1, j.lost)
        assertArrayEquals(byteArrayOf(3), j.take())
        j.put(1, byteArrayOf(9)); assertEquals("late packet dropped", 1, j.late)
    }

    @Test fun callHappyPath() {
        val a = CallMachine(); val b = CallMachine()
        val o = a.dial("B", "c1", false, 0)
        assertEquals(CallMachine.Send.OFFER, o.send); assertEquals(Phase.OUTGOING, a.state.phase)
        assertEquals(Phase.INCOMING, b.onOffer("A", "c1", false, 100).state.phase)
        assertEquals(CallMachine.Send.ANSWER, b.accept(200).send)
        assertEquals(Phase.CONNECTING, a.onAnswer("B", "c1", 300).state.phase)
        assertEquals(Phase.ACTIVE, a.onMedia("c1", 400).state.phase)
        assertEquals(Phase.ACTIVE, b.onMedia("c1", 400).state.phase)
        assertEquals(CallMachine.Send.HANGUP, a.hangup(1000).send)
        assertEquals(CallMachine.End.REMOTE_HANGUP, b.onRemoteHangup("A", "c1", 1100).state.end)
    }

    @Test fun busyDeclineNoAnswerAndLost() {
        val m = CallMachine(ringMs = 1000, connectMs = 1000, silenceMs = 1000)
        m.dial("B", "c1", false, 0)
        assertEquals("third person gets busy", CallMachine.Send.REJECT_BUSY, m.onOffer("C", "c9", false, 10).send)
        assertEquals(CallMachine.End.NO_ANSWER, m.tick(1000).state.end)
        m.reset(); m.dial("B", "c2", false, 0)
        assertEquals(CallMachine.End.BUSY, m.onReject("B", "c2", true, 5).state.end)
        m.reset(); m.onOffer("B", "c3", true, 0)
        assertEquals(CallMachine.Send.REJECT_DECLINED, m.decline(5).send)
        m.reset(); m.onOffer("B", "c4", false, 0)
        assertEquals(CallMachine.End.MISSED, m.tick(1000).state.end)
        m.reset(); m.dial("B", "c5", false, 0); m.onAnswer("B", "c5", 10); m.onMedia("c5", 20)
        assertEquals(Phase.ACTIVE, m.tick(900).state.phase)
        assertEquals(CallMachine.End.LOST, m.tick(1100).state.end)
        m.reset(); m.dial("B", "c6", false, 0); m.onAnswer("B", "c6", 10)
        assertEquals(CallMachine.End.FAILED, m.tick(1100).state.end)
        m.reset(); m.dial("B", "c7", false, 0)
        assertEquals("answer for another call ignored", Phase.OUTGOING, m.onAnswer("B", "zz", 5).state.phase)
    }

    @Test fun glareBothSidesEndInTheSameCall() {
        val a = CallMachine(); val b = CallMachine()
        a.dial("B", "aaaa", false, 0); b.dial("A", "bbbb", false, 0)
        val ra = a.onOffer("B", "bbbb", false, 5)    // B's id is higher: A answers it
        assertEquals(CallMachine.Send.ANSWER, ra.send); assertEquals("bbbb", a.state.callId)
        val rb = b.onOffer("A", "aaaa", false, 5)    // lower id: B keeps its own call
        assertEquals(CallMachine.Send.NONE, rb.send); assertEquals("bbbb", b.state.callId)
        assertEquals(Phase.CONNECTING, b.onAnswer("A", "bbbb", 6).state.phase)
    }

    @Test fun frameHeaderRoundTrip() {
        val h = CallFrame.Header(CallFrame.AUDIO, 3, CallFrame.fp("ABCDEF12"), CallFrame.fp("00000001"), CallFrame.callNum("deadbeef0011"), 77)
        val b = CallFrame.header(h)
        assertEquals(CallFrame.HEADER, b.size)
        assertEquals(h, CallFrame.parse(b))
        assertEquals(2, CallFrame.parse(CallFrame.withTtl(b, 2))!!.ttl)
        assertArrayEquals("relays may change ttl without breaking the tag", CallFrame.aad(b), CallFrame.aad(CallFrame.withTtl(b, 1)))
        assertNull(CallFrame.parse("{\"json\":1}xxxxxxxxxxxxxxxx".toByteArray()))
        assertFalse(CallFrame.nonce(1, 1, 5).contentEquals(CallFrame.nonce(2, 1, 5)))
        assertFalse(CallFrame.nonce(1, 1, 5).contentEquals(CallFrame.nonce(1, 2, 5)))
    }

    @Test fun routerDeliversForwardsLearnsAndDropsDuplicates() {
        val me = 1; val r = CallRouter(me)
        val toMe = CallFrame.Header(CallFrame.AUDIO, 3, me, 9, 5, 1)
        assertEquals(CallRouter.Decision.Deliver, r.onFrame(toMe, "eA", mapOf("eA" to 9), 0))
        assertEquals("duplicate", CallRouter.Decision.Drop, r.onFrame(toMe, "eA", mapOf("eA" to 9), 1))
        // relay: destination directly linked
        val toB = CallFrame.Header(CallFrame.AUDIO, 3, 7, 9, 5, 2)
        assertEquals(CallRouter.Decision.Forward(listOf("eB"), 2), r.onFrame(toB, "eA", mapOf("eA" to 9, "eB" to 7, "eC" to 8), 2))
        // learnt reverse path: frames for 9 go back on eA only
        val back = CallFrame.Header(CallFrame.AUDIO, 3, 9, 7, 5, 3)
        assertEquals(CallRouter.Decision.Forward(listOf("eA"), 2), r.onFrame(back, "eB", mapOf("eA" to 3, "eB" to 7, "eC" to 8), 3))
        // unknown destination: flood to the other links; ttl 0 is dropped
        val unk = CallFrame.Header(CallFrame.AUDIO, 1, 42, 9, 5, 4)
        assertEquals(CallRouter.Decision.Forward(listOf("eB", "eC"), 0), r.onFrame(unk, "eA", linkedMapOf("eA" to 9, "eB" to 7, "eC" to 8), 4))
        assertEquals(CallRouter.Decision.Drop, r.onFrame(CallFrame.Header(CallFrame.AUDIO, 0, 42, 9, 5, 5), "eA", mapOf("eA" to 9, "eB" to 7), 5))
        assertEquals(listOf("eB"), r.firstHop(7, mapOf("eA" to 9, "eB" to 7), 6))
        assertEquals(listOf("eA"), r.firstHop(9, mapOf("eA" to 9, "eB" to 7), 6))
    }

    @Test fun honestReach() {
        assertEquals(20..60, Reach.estimate(1, false))
        assertEquals(150..360, Reach.estimate(3, true))
        val n = Reach.phonesFor(2000, true)
        assertEquals(17, n.first); assertEquals(40, n.last)
        assertEquals(3, Reach.VOICE_MAX_RELAYS)
    }
}
