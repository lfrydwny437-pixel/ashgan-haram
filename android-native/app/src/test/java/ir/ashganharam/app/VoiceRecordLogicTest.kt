package ir.ashganharam.app

import ir.ashganharam.app.core.media.MediaChunker
import ir.ashganharam.app.core.media.MediaPolicy
import ir.ashganharam.app.core.media.RecordGesture
import ir.ashganharam.app.core.media.RecordGesture.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceRecordLogicTest {
    private val cancelPx = 300f
    private val lockPx = 240f

    @Test fun holdingStillDecidesNothing() {
        val p = RecordGesture.evaluate(0f, 0f, cancelPx, lockPx)
        assertEquals(Decision.NONE, p.decision); assertEquals(0f, p.cancel, 0f); assertEquals(0f, p.lock, 0f)
    }

    @Test fun slidingTowardHintCancels() {
        val half = RecordGesture.evaluate(150f, 10f, cancelPx, lockPx)
        assertEquals(Decision.NONE, half.decision); assertEquals(0.5f, half.cancel, 0.001f)
        assertEquals(Decision.CANCEL, RecordGesture.evaluate(310f, 20f, cancelPx, lockPx).decision)
    }

    @Test fun slidingUpLocks() {
        assertEquals(Decision.LOCK, RecordGesture.evaluate(10f, 250f, cancelPx, lockPx).decision)
        assertEquals(1f, RecordGesture.evaluate(0f, 900f, cancelPx, lockPx).lock, 0f)
    }

    @Test fun diagonalPicksDominantAxisOnly() {
        // both thresholds crossed: the larger movement wins, never both
        assertEquals(Decision.CANCEL, RecordGesture.evaluate(400f, 260f, cancelPx, lockPx).decision)
        assertEquals(Decision.LOCK, RecordGesture.evaluate(320f, 330f, cancelPx, lockPx).decision)
    }

    @Test fun negativeMovesAreIgnored() {
        val p = RecordGesture.evaluate(-500f, -500f, cancelPx, lockPx)
        assertEquals(Decision.NONE, p.decision); assertEquals(0f, p.cancel, 0f); assertEquals(0f, p.lock, 0f)
    }

    @Test fun timerFormatMatchesReference() {
        assertEquals("0:01,2", RecordGesture.timer(1_234))
        assertEquals("0:00,0", RecordGesture.timer(-5))
        assertEquals("1:00,0", RecordGesture.timer(60_000))
        assertEquals("0:59,9", RecordGesture.timer(59_999))
    }

    @Test fun countdownInLastTenSeconds() {
        assertFalse(RecordGesture.showCountdown(49_999))
        assertTrue(RecordGesture.showCountdown(50_000))
        assertEquals(10, RecordGesture.remainingSec(50_000))
        assertEquals(1, RecordGesture.remainingSec(59_100))
        assertEquals(0, RecordGesture.remainingSec(61_000))
    }

    @Test fun levelIsPerceptualAndBounded() {
        assertEquals(0f, RecordGesture.level(0), 0f)
        assertEquals(1f, RecordGesture.level(32_767), 0f)
        assertEquals(0.5f, RecordGesture.level(6_000), 0.001f)
    }

    @Test fun sixtySecondCapFitsNearbyBudget() {
        assertEquals(60_000, MediaPolicy.RECORD_MAX_MS)
        // still accept 2-minute notes from older versions on the network
        assertTrue(MediaPolicy.MAX_VOICE_MS >= MediaPolicy.RECORD_MAX_MS)
        val bytes = MediaPolicy.VOICE_BITRATE / 8 * (MediaPolicy.RECORD_MAX_MS / 1000) * 11 / 10   // +10 % container
        assertTrue(bytes <= MediaPolicy.MAX_VOICE_BYTES)
        assertTrue(MediaChunker.count(bytes) <= 12)
    }
}
