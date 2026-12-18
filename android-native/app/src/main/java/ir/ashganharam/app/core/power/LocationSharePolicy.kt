package ir.ashganharam.app.core.power

import ir.ashganharam.app.core.perf.Tier

/**
 * Automatic, periodic caravan location sharing (opt-in per member, per caravan). Pure policy, unit-tested.
 *
 * Interval = base by graphics tier (a proxy for how much the phone can afford), stretched by battery:
 *   HIGH 3 min, MEDIUM 5 min, LIGHT 10 min;  charging → base;  < 50 % ×2;  < 30 % ×3;  < 15 % → 30 min;
 *   low-power mesh mode → at least 15 min.
 * A share is skipped when the phone has not moved [MIN_MOVE_M] m since the last one, unless [STILL_REFRESH_FACTOR]
 * intervals passed (so members still see a fresh "last seen" time).
 */
object LocationSharePolicy {
    const val MIN_MOVE_M = 25.0
    const val STILL_REFRESH_FACTOR = 3
    /** Automatic shares live 2 h in the mesh (manual shares 6 h): only the newest matters. */
    const val AUTO_TTL_MS = 2L * 60 * 60 * 1000
    /** A member answers the leader's "where are you?" at most once a minute. */
    const val REQUEST_COOLDOWN_MS = 60_000L
    /** The leader's request is shown to members for 30 minutes. */
    const val REQUEST_VISIBLE_MS = 30L * 60 * 1000
    private const val MIN = 60_000L

    fun baseMs(tier: Tier): Long = when (tier) { Tier.HIGH -> 3 * MIN; Tier.MEDIUM -> 5 * MIN; Tier.LIGHT -> 10 * MIN }

    fun intervalMs(tier: Tier, batteryPct: Int?, charging: Boolean, meshLowPower: Boolean): Long {
        var ms = baseMs(tier)
        if (!charging && batteryPct != null) ms = when {
            batteryPct < 15 -> 30 * MIN
            batteryPct < 30 -> ms * 3
            batteryPct < 50 -> ms * 2
            else -> ms
        }
        if (meshLowPower) ms = maxOf(ms, 15 * MIN)
        return ms
    }

    /** Should an automatic share go out now? [movedM] = metres since the last share (null = no previous share). */
    fun shouldSend(lastSentMs: Long, now: Long, intervalMs: Long, movedM: Double?): Boolean {
        if (lastSentMs <= 0 || movedM == null) return true
        val since = now - lastSentMs
        if (since < intervalMs) return false
        return movedM >= MIN_MOVE_M || since >= intervalMs * STILL_REFRESH_FACTOR
    }

    /** Should this member answer a leader's location request automatically? */
    fun answerRequest(optedIn: Boolean, lastAnsweredMs: Long, requestAtMs: Long, now: Long): Boolean =
        optedIn && now - requestAtMs in 0..REQUEST_VISIBLE_MS && now - lastAnsweredMs >= REQUEST_COOLDOWN_MS

    /** Minutes since a member was last seen, for the map label ("۵ دقیقه پیش"). */
    fun minutesAgo(atMs: Long, now: Long): Long = ((now - atMs).coerceAtLeast(0)) / MIN
}
