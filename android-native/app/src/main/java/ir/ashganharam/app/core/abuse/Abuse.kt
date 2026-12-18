package ir.ashganharam.app.core.abuse

/**
 * Report & block. Pure rules; unit-tested.
 *
 *  - Block is local: a blocked sender's chat/SOS/mawkibs are hidden on THIS phone only; nothing is sent.
 *  - Report is a small signed public mesh message {target type, target id, reason}. Every phone collects reports;
 *    an item reported by [HIDE_THRESHOLD] or more DIFFERENT phones (signing keys) is shown behind a warning that the
 *    user can still open. The author of the item cannot report it, and one phone counts once.
 *  - Limits: anyone can make new phone identities (keys), so a determined group can fake reports (Sybil); the item is
 *    therefore only hidden behind a warning, never deleted, and the threshold counts distinct keys seen on this phone.
 */
object Abuse {
    const val HIDE_THRESHOLD = 3

    enum class TargetType(val wire: String) {
        MAWKIB("mawkib"), SENDER("sender"), SOS("sos"), MESSAGE("msg"), LOSTFOUND("lostfound");
        companion object { fun of(w: String) = entries.firstOrNull { it.wire == w } }
    }

    enum class Reason(val wire: String) {
        FAKE("fake"), SPAM("spam"), OFFENSIVE("offensive"), DANGEROUS("danger"), OTHER("other");
        companion object { fun of(w: String) = entries.firstOrNull { it.wire == w } ?: OTHER }
    }

    data class Report(val reporterKey: String, val type: TargetType, val targetId: String, val reason: Reason, val atMs: Long)

    enum class Visibility { VISIBLE, REPORTED, HIDDEN_WARNING, BLOCKED }

    data class Verdict(val visibility: Visibility, val distinctReporters: Int, val topReason: Reason?)

    /**
     * [authorKey] = signing key of whoever published the target (their own reports never count).
     * [blocked] = ids blocked on this phone (sender keys and mawkib ids).
     */
    fun verdict(type: TargetType, targetId: String, authorKey: String?, reports: List<Report>, blocked: Set<String>): Verdict {
        if (targetId in blocked || (authorKey != null && authorKey in blocked)) return Verdict(Visibility.BLOCKED, 0, null)
        val relevant = reports.filter { it.type == type && it.targetId == targetId && it.reporterKey != authorKey }
        val byReporter = relevant.groupBy { it.reporterKey }
        val n = byReporter.size
        val top = relevant.groupingBy { it.reason }.eachCount().maxByOrNull { it.value }?.key
        val vis = when {
            n >= HIDE_THRESHOLD -> Visibility.HIDDEN_WARNING
            n > 0 -> Visibility.REPORTED
            else -> Visibility.VISIBLE
        }
        return Verdict(vis, n, top)
    }

    /** Valid incoming report? (ids bounded, known type, not in the future). */
    fun valid(typeWire: String, targetId: String, atMs: Long, nowMs: Long): Boolean =
        TargetType.of(typeWire) != null && targetId.length in 8..128 && atMs <= nowMs + 10 * 60_000
}
