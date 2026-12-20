package ir.ashganharam.app.core.mesh2

/**
 * Mesh traffic classes (roadmap §3.5). Pure, unit-tested (MeshQueueTest).
 *
 * P0 SOS / SOS cancel / lost child — always first, bypasses low power, never evicted before expiry
 * P1 caravan control, location, roll-call, receipts (anti-messages)
 * P2 private text
 * P3 public chat, lost & found, mawkibs, reports
 * P4 media chunks, map pieces, APK — only when the queue is otherwise empty or in a bulk window
 */
enum class Prio(val weight: Int) {
    P0(50), P1(25), P2(15), P3(8), P4(2);

    companion object {
        private val SOS = setOf("sos", "sos-claim", "sos-release", "sos-found", "sos-cancel", "sos-ping", "lost-child", "lost-child-cancel")
        private val CONTROL = setOf("caravan-join", "caravan-key", "caravan-remove", "ack", "anti", "hazard", "hazard-vote", "dm-key", "rollcall", "rollcall-reply", "status", "checkin")

        /** Class of a stored/received message by its kind. [carriesLocation] marks a caravan message that is a position update. */
        fun of(kind: String, carriesLocation: Boolean = false): Prio = when {
            kind in SOS -> P0
            kind in CONTROL -> P1
            kind == "caravan-msg" -> if (carriesLocation) P1 else P2
            kind == "dm-msg" || kind == "assist" || kind == "assist-act" -> P2
            kind == "media-chunk" || kind == "map-piece" || kind == "apk-piece" -> P4
            else -> P3
        }
    }
}

/**
 * Weighted fair queuing (deficit round robin) over the five classes, shares 50/25/15/8/2.
 * Higher classes get most of the link, lower classes still progress (no starvation): every round each
 * non-empty class earns credit proportional to its weight.
 *
 * Items are opaque; [cost] is the size used for fairness (bytes, or 1 for "per message").
 */
class WfqScheduler<T>(private val cost: (T) -> Int = { 1 }) {
    private val queues = Array(Prio.entries.size) { ArrayDeque<T>() }
    private val deficit = IntArray(Prio.entries.size)
    private var cursor = 0
    /** Quantum unit: a class gets weight × quantum credit per round. */
    var quantum = 1

    val size get() = queues.sumOf { it.size }
    fun isEmpty() = queues.all { it.isEmpty() }
    fun sizeOf(p: Prio) = queues[p.ordinal].size

    fun add(p: Prio, item: T) { queues[p.ordinal].addLast(item) }

    /** Removes queued items matching [pred] (e.g. a message an anti-message cancelled). */
    fun removeIf(pred: (T) -> Boolean): Int {
        var n = 0
        queues.forEach { q -> val it = q.iterator(); while (it.hasNext()) if (pred(it.next())) { it.remove(); n++ } }
        return n
    }

    /** Drops the whole class (e.g. "essential only" mode drops P3/P4 from a link). */
    fun clear(p: Prio) { queues[p.ordinal].clear(); deficit[p.ordinal] = 0 }

    /**
     * Next item to send. P0 is strict priority (an SOS never waits behind anything); the rest share by weight.
     */
    fun poll(): Pair<Prio, T>? {
        queues[0].removeFirstOrNull()?.let { return Prio.P0 to it }
        if (queues.drop(1).all { it.isEmpty() }) return null
        // Deficit round robin over P1..P4.
        var guard = 0
        while (guard++ < 10_000) {
            val i = 1 + (cursor % 4)
            val q = queues[i]
            if (q.isEmpty()) { deficit[i] = 0; cursor++; continue }
            val head = q.first()
            val c = cost(head).coerceAtLeast(1)
            if (deficit[i] >= c) {
                deficit[i] -= c
                q.removeFirst()
                if (q.isEmpty()) deficit[i] = 0
                return Prio.entries[i] to head
            }
            deficit[i] += Prio.entries[i].weight * quantum
            cursor++
        }
        // Unreachable in practice; fall back to the first non-empty class.
        for (i in 1 until queues.size) queues[i].removeFirstOrNull()?.let { return Prio.entries[i] to it }
        return null
    }

    /** Drains everything in WFQ order (used to order a sync burst). */
    fun drain(): List<Pair<Prio, T>> = buildList { while (true) add(poll() ?: break) }
}

/**
 * Storage pressure (roadmap §3.5/§3.7): which classes to evict first when the queue is full.
 * P4 first, then old P3, then P2, then P1. P0 is never evicted before it expires.
 */
object EvictionPolicy {
    val ORDER = listOf(Prio.P4, Prio.P3, Prio.P2, Prio.P1)

    /** Per-class caps for stored foreign messages; a relay station keeps more. */
    fun cap(p: Prio, relayStation: Boolean): Int = when (p) {
        Prio.P0 -> Int.MAX_VALUE
        Prio.P1 -> if (relayStation) 1500 else 400
        Prio.P2 -> if (relayStation) 1500 else 400
        Prio.P3 -> if (relayStation) 2000 else 600
        Prio.P4 -> if (relayStation) 3000 else 800
    }

    /**
     * Given counts of foreign rows per class and a total cap, returns how many rows to evict from each class
     * (oldest first inside a class), never touching P0.
     */
    fun plan(counts: Map<Prio, Int>, totalCap: Int, relayStation: Boolean): Map<Prio, Int> {
        val out = mutableMapOf<Prio, Int>()
        // 1) per-class caps
        for (p in ORDER) { val over = (counts[p] ?: 0) - cap(p, relayStation); if (over > 0) out[p] = over }
        // 2) total cap, lowest class first
        var total = counts.values.sum() - out.values.sum()
        for (p in ORDER) {
            if (total <= totalCap) break
            val left = (counts[p] ?: 0) - (out[p] ?: 0)
            val take = minOf(left, total - totalCap)
            if (take > 0) { out[p] = (out[p] ?: 0) + take; total -= take }
        }
        return out
    }
}
