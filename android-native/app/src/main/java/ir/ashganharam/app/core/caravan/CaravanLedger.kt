package ir.ashganharam.app.core.caravan

/**
 * Pure bookkeeping for caravan messages: de-duplication, delivery status and receipt counts.
 * The mesh database already refuses a second row with the same message id; this layer makes the
 * same guarantee for what the screen shows and counts, whatever the mesh repeats.
 */
data class CaravanRow(
    val messageId: String,
    val groupId: String,
    val senderKey: String,
    val isMine: Boolean,
    val createdAtMs: Long,
    val handedToPeers: Int,
    val kind: String,            // "msg" or "ack"
    val ackedIds: List<String> = emptyList(),
    val text: String? = null,
    val senderName: String = "",
    /** MediaMeta JSON for a photo/voice message, null for text. */
    val media: String? = null,
)

enum class DeliveryStage { QUEUED, SENT_TO_NETWORK, DELIVERED }

data class CaravanItem(
    val messageId: String,
    val senderKey: String,
    val senderName: String,
    val isMine: Boolean,
    val text: String,
    val createdAtMs: Long,
    val stage: DeliveryStage,
    val deliveredTo: Int,
    val media: String? = null,
)

object CaravanLedger {
    /**
     * @param members keys of current members (receipts from anyone else are not counted)
     * @param myKey this device's signing key id
     */
    fun build(rows: List<CaravanRow>, groupId: String, myKey: String, members: Set<String>): List<CaravanItem> {
        val inGroup = rows.filter { it.groupId == groupId }
        // receipt counting: distinct member keys per acknowledged message, never myself or the author
        val acks = HashMap<String, MutableSet<String>>()
        inGroup.asSequence().filter { it.kind == "ack" }.distinctBy { it.messageId }.forEach { a ->
            if (a.senderKey == myKey || a.senderKey !in members) return@forEach
            a.ackedIds.forEach { id -> acks.getOrPut(id) { HashSet() }.add(a.senderKey) }
        }
        return inGroup.asSequence()
            .filter { it.kind == "msg" && it.text != null }
            .distinctBy { it.messageId }
            .sortedWith(compareBy<CaravanRow> { it.createdAtMs }.thenBy { it.messageId })
            .map { r ->
                val n = (acks[r.messageId]?.minus(r.senderKey))?.size ?: 0
                val stage = when {
                    !r.isMine -> DeliveryStage.DELIVERED
                    n > 0 -> DeliveryStage.DELIVERED
                    r.handedToPeers > 0 -> DeliveryStage.SENT_TO_NETWORK
                    else -> DeliveryStage.QUEUED
                }
                CaravanItem(r.messageId, r.senderKey, r.senderName, r.isMine, r.text!!, r.createdAtMs, stage, n, r.media)
            }.toList()
    }

    /** Message ids this device still has to acknowledge (received from others, not yet acked by me). */
    fun pendingAcks(rows: List<CaravanRow>, groupId: String, myKey: String): List<String> {
        val acked = rows.filter { it.groupId == groupId && it.kind == "ack" && it.senderKey == myKey }.flatMap { it.ackedIds }.toSet()
        return rows.filter { it.groupId == groupId && it.kind == "msg" && !it.isMine && it.senderKey != myKey && it.messageId !in acked }
            .map { it.messageId }.distinct()
    }
}
