package ir.ashganharam.app.core.mesh2

import org.json.JSONArray
import org.json.JSONObject

/**
 * Local-only mesh health numbers (roadmap §3.14). Nothing leaves the phone unless the user exports the JSON.
 * Thread-safe; pure apart from the clock passed in.
 */
class MeshMetrics {
    @Volatile var discoveries = 0L; private set
    @Volatile var connectAttempts = 0L; private set
    @Volatile var connectOk = 0L; private set
    @Volatile var connectFail = 0L; private set
    private var connectTimeSumMs = 0L
    @Volatile var maxLinks = 0; private set
    @Volatile var framesOut = 0L; private set
    @Volatile var framesIn = 0L; private set
    @Volatile var bytesOut = 0L; private set
    @Volatile var bytesIn = 0L; private set
    @Volatile var jsonOut = 0L; private set
    @Volatile var binaryOut = 0L; private set
    @Volatile var bloomSaved = 0L; private set      // messages NOT sent because the neighbour already had them
    @Volatile var gossipSkipped = 0L; private set   // immediate pushes skipped by probabilistic gossip / suppression
    @Volatile var dmSent = 0L; private set
    @Volatile var dmAcked = 0L; private set
    @Volatile var antiDeleted = 0L; private set
    @Volatile var restarts = 0L; private set
    private val dmLatency = ArrayList<Long>()
    private val hops = IntArray(17)
    private val rtts = ArrayList<Long>()
    private val perLink = HashMap<String, LongArray>()   // id -> [bytesOut, bytesIn, connectedAt]
    @Volatile var battery0: Pair<Long, Long>? = null; private set   // (chargeCounter µAh, bytes total) at start

    @Synchronized fun discovered() { discoveries++ }
    @Synchronized fun attempt() { connectAttempts++ }
    @Synchronized fun connected(link: String, tookMs: Long, links: Int, now: Long) {
        connectOk++; connectTimeSumMs += tookMs.coerceIn(0, 120_000); maxLinks = maxOf(maxLinks, links)
        perLink[link] = longArrayOf(0, 0, now)
    }
    @Synchronized fun failed() { connectFail++ }
    @Synchronized fun disconnected(link: String) { perLink.remove(link) }
    @Synchronized fun out(link: String, bytes: Int, binary: Boolean) {
        framesOut++; bytesOut += bytes; if (binary) binaryOut++ else jsonOut++
        perLink[link]?.let { it[0] += bytes }
    }
    @Synchronized fun inbound(link: String, bytes: Int) { framesIn++; bytesIn += bytes; perLink[link]?.let { it[1] += bytes } }
    @Synchronized fun hop(h: Int) { hops[h.coerceIn(0, 16)]++ }
    @Synchronized fun rtt(ms: Long) { if (rtts.size > 200) rtts.removeAt(0); rtts.add(ms) }
    @Synchronized fun bloomSkip(n: Int) { bloomSaved += n }
    @Synchronized fun gossipSkip() { gossipSkipped++ }
    @Synchronized fun dm() { dmSent++ }
    @Synchronized fun dmAck(latencyMs: Long?) { dmAcked++; latencyMs?.let { if (dmLatency.size > 200) dmLatency.removeAt(0); dmLatency.add(it) } }
    @Synchronized fun antiDelete(n: Int) { antiDeleted += n }
    @Synchronized fun restart() { restarts++ }
    @Synchronized fun batteryStart(chargeUah: Long) { if (battery0 == null && chargeUah > 0) battery0 = chargeUah to (bytesOut + bytesIn) }

    val avgConnectMs: Long @Synchronized get() = if (connectOk == 0L) 0 else connectTimeSumMs / connectOk
    val deliveryRatio: Double? @Synchronized get() = if (dmSent == 0L) null else dmAcked.toDouble() / dmSent
    val medianRtt: Long? @Synchronized get() = rtts.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    val medianDmLatency: Long? @Synchronized get() = dmLatency.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
    @Synchronized fun hopHistogram(): IntArray = hops.copyOf()
    @Synchronized fun links(now: Long): Map<String, Triple<Long, Long, Long>> = perLink.mapValues { (_, v) -> Triple(v[0], v[1], now - v[2]) }

    /** µAh per MB moved since the first reading; null until enough data (≥ 0.2 MB) and a charge counter. */
    fun batteryPerMb(chargeNowUah: Long): Double? {
        val (c0, b0) = battery0 ?: return null
        val mb = (bytesOut + bytesIn - b0) / 1_048_576.0
        if (mb < 0.2 || chargeNowUah <= 0) return null
        return (c0 - chargeNowUah).coerceAtLeast(0) / mb
    }

    @Synchronized fun toJson(now: Long, queueByClass: Map<Prio, Int>, extra: Map<String, Any?> = emptyMap()): JSONObject = JSONObject().apply {
        put("generatedAtMs", now)
        put("discoveries", discoveries); put("connectAttempts", connectAttempts); put("connectOk", connectOk); put("connectFail", connectFail)
        put("avgConnectMs", avgConnectMs); put("maxConcurrentLinks", maxLinks)
        put("framesOut", framesOut); put("framesIn", framesIn); put("bytesOut", bytesOut); put("bytesIn", bytesIn)
        put("binaryFramesOut", binaryOut); put("jsonEnvelopesOut", jsonOut)
        put("bloomSkipped", bloomSaved); put("gossipSkipped", gossipSkipped)
        put("dmSent", dmSent); put("dmAcked", dmAcked); put("dmDeliveryRatio", deliveryRatio ?: JSONObject.NULL)
        put("dmMedianLatencyMs", medianDmLatency ?: JSONObject.NULL); put("medianRttMs", medianRtt ?: JSONObject.NULL)
        put("antiMessagesDeleted", antiDeleted); put("watchdogRestarts", restarts)
        put("hopHistogram", JSONArray(hops.toList()))
        put("queueByClass", JSONObject().also { o -> Prio.entries.forEach { o.put(it.name, queueByClass[it] ?: 0) } })
        put("links", JSONArray().also { a -> links(now).forEach { (k, v) -> a.put(JSONObject().put("id", k).put("bytesOut", v.first).put("bytesIn", v.second).put("ageMs", v.third)) } })
        extra.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
    }
}

/**
 * "خادم شبکه" — what this phone carried for others, counted locally per day (roadmap §3.13). Never inflated:
 * only messages this phone actually handed to a neighbour (Nearby reported success) are counted, once per message.
 */
data class ServantCounts(val day: String, val relayed: Int, val sosRelayed: Int, val total: Int, val sosTotal: Int) {
    fun add(sos: Boolean, today: String): ServantCounts {
        val base = if (today == day) this else copy(day = today, relayed = 0, sosRelayed = 0)
        return base.copy(relayed = base.relayed + 1, sosRelayed = base.sosRelayed + if (sos) 1 else 0, total = total + 1, sosTotal = sosTotal + if (sos) 1 else 0)
    }
    fun today(today: String) = if (today == day) this else copy(day = today, relayed = 0, sosRelayed = 0)
}
