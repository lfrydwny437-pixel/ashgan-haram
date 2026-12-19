package ir.ashganharam.app.core.media

import java.util.Locale
import kotlin.math.sqrt

/**
 * Pure logic behind the Telegram-style voice recording gesture (unit-tested, VoiceRecordLogicTest).
 *
 * Hold the mic → recording. While holding: slide toward the cancel side (away from the mic) to cancel, or slide up to
 * the lock bubble to keep recording hands-free. Lift the finger → send.
 */
object RecordGesture {
    enum class Decision { NONE, CANCEL, LOCK }

    /** [cancel] and [lock] are 0..1 progress toward each threshold; [decision] is set once one is crossed. */
    data class Phase(val cancel: Float, val lock: Float, val decision: Decision)

    /**
     * @param towardCancel pixels moved toward the cancel side (≥ 0)
     * @param up pixels moved upward (≥ 0)
     */
    fun evaluate(towardCancel: Float, up: Float, cancelPx: Float, lockPx: Float): Phase {
        val t = towardCancel.coerceAtLeast(0f); val u = up.coerceAtLeast(0f)
        val c = (t / cancelPx).coerceIn(0f, 1f)
        val l = (u / lockPx).coerceIn(0f, 1f)
        // The axis the finger mostly moves along wins, so a diagonal drag never both locks and cancels.
        val d = when {
            l >= 1f && u >= t -> Decision.LOCK
            c >= 1f && t > u -> Decision.CANCEL
            else -> Decision.NONE
        }
        return Phase(c, l, d)
    }

    /** "0:01,2" — minutes, seconds and tenths, like the owner's reference (digits are localised by the UI). */
    fun timer(ms: Long): String {
        val t = ms.coerceAtLeast(0); val s = t / 1000
        return String.format(Locale.US, "%d:%02d,%d", s / 60, s % 60, (t % 1000) / 100)
    }

    fun remainingSec(ms: Long, max: Int = MediaPolicy.RECORD_MAX_MS): Int = ((max - ms + 999) / 1000).toInt().coerceAtLeast(0)

    /** The last 10 seconds show a countdown instead of the cancel hint. */
    fun showCountdown(ms: Long, max: Int = MediaPolicy.RECORD_MAX_MS): Boolean = ms >= max - 10_000

    /** MediaRecorder amplitude (0..32767) → 0..1 on a perceptual (square-root) scale for the pulse ring. */
    fun level(amplitude: Int): Float = sqrt((amplitude / 24_000f).coerceIn(0f, 1f))
}
