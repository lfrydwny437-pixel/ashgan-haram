package ir.ashganharam.app.core.mesh2

/**
 * Multi-hop spreading rules (roadmap §3.4). Pure, unit-tested (GossipTest).
 *
 *  - Density-aware probabilistic relay: p = min(1, k / neighbours), k ≈ 3. SOS (P0) always p = 1.
 *  - Count suppression: a message already heard from ≥ 3 neighbours is not pushed again (it is clearly around).
 *  - Dynamic hop cap: in a crowded courtyard public posts travel fewer hops; on an empty road the signed limit holds.
 *  - Private messages: binary Spray-and-Wait, L = 8 copies. A carrier with n > 1 copies hands ⌊n/2⌋ to a phone that
 *    lacks the message; with 1 copy left it only delivers directly to the recipient.
 *
 * These rules only govern the immediate push to current neighbours. Store-carry-forward to phones met later
 * still happens through the Bloom-filter sync, so nothing is lost by a "no" here.
 */
object Gossip {
    const val K = 3.0
    const val SUPPRESS_AFTER = 3
    const val SPRAY_COPIES = 8

    fun relayProbability(prio: Prio, neighbours: Int): Double =
        if (prio == Prio.P0 || neighbours <= 0) 1.0 else minOf(1.0, K / neighbours)

    /** [heardCopies] = how many times this message arrived (first copy counts as 1). [rnd] in [0,1). */
    fun shouldPush(prio: Prio, neighbours: Int, heardCopies: Int, rnd: Double): Boolean {
        if (prio == Prio.P0) return true
        if (heardCopies >= SUPPRESS_AFTER) return false
        return rnd < relayProbability(prio, neighbours)
    }

    /** Effective hop limit for relaying, given the signed maxHops and the local density. */
    fun hopCap(prio: Prio, neighbours: Int, signedMax: Int): Int {
        if (prio == Prio.P0 || prio == Prio.P1) return signedMax
        val cap = when {
            neighbours >= 8 -> if (prio == Prio.P3 || prio == Prio.P4) 2 else 4
            neighbours >= 5 -> if (prio == Prio.P3 || prio == Prio.P4) 3 else 6
            else -> signedMax
        }
        return minOf(signedMax, cap)
    }

    /** Copies to hand on a spray step, and copies left. Returns (give, keep); give = 0 means "wait phase". */
    fun spray(copies: Int, peerIsRecipient: Boolean): Pair<Int, Int> = when {
        peerIsRecipient -> copies to copies          // direct delivery; the copy count is irrelevant after that
        copies <= 1 -> 0 to copies
        else -> (copies / 2) to (copies - copies / 2)
    }

    /** Copies assumed for a private message that arrived without a copy count (older phones flood): halves per hop. */
    fun defaultCopies(hopCount: Int): Int = (SPRAY_COPIES shr hopCount.coerceIn(0, 4)).coerceAtLeast(1)
}

/**
 * Per-endpoint exponential back-off with a temporary black-list for unstable endpoints (roadmap §3.2). Pure.
 * Delay = 2 s · 2^(fails−1), max 5 min; after 5 straight failures the endpoint is black-listed for 10 minutes.
 */
class Backoff(private val baseMs: Long = 2_000, private val maxMs: Long = 300_000, private val blacklistAfter: Int = 5, private val blacklistMs: Long = 600_000) {
    private data class S(val fails: Int, val until: Long)
    private val map = HashMap<String, S>()

    @Synchronized fun allowed(key: String, now: Long): Boolean = (map[key]?.until ?: 0L) <= now
    @Synchronized fun waitMs(key: String, now: Long): Long = ((map[key]?.until ?: 0L) - now).coerceAtLeast(0)
    @Synchronized fun failures(key: String) = map[key]?.fails ?: 0
    @Synchronized fun blacklisted(key: String, now: Long) = (map[key]?.let { it.fails >= blacklistAfter && it.until > now }) == true

    @Synchronized fun onFailure(key: String, now: Long): Long {
        val f = (map[key]?.fails ?: 0) + 1
        val d = if (f >= blacklistAfter) blacklistMs else (baseMs shl (f - 1)).coerceAtMost(maxMs)
        map[key] = S(f, now + d)
        if (map.size > 512) map.entries.removeAll { it.value.until < now }
        return d
    }

    @Synchronized fun onSuccess(key: String) { map.remove(key) }
}
