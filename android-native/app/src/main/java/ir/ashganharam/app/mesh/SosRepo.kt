package ir.ashganharam.app.mesh

import ir.ashganharam.app.core.sos.SosEvent
import ir.ashganharam.app.core.sos.SosKind
import ir.ashganharam.app.core.sos.SosReducer
import ir.ashganharam.app.core.sos.SosView

/** Display data that is not part of the state machine (photos, landmarks, delivery counters). */
data class SosCard(
    val view: SosView,
    val open: MeshMessageEntity,
    val responderAvatar: String?,
    val handedToPeers: Int,
)

object SosRepo {
    fun displayName(m: MeshMessageEntity) = m.senderName.ifBlank { m.senderLabel }

    /**
     * Re-announcement of an open SOS. A separate wire kind so v1.1 phones (which only know "sos") never show it as a new
     * request; v1.2 merges it into the original (same sosId in refId).
     */
    const val PING = "sos-ping"
    fun isOpen(kind: String) = kind == SosKind.OPEN.wire || kind == PING

    fun toEvent(m: MeshMessageEntity): SosEvent? {
        val k = if (m.kind == PING) SosKind.OPEN else SosKind.of(m.kind) ?: return null
        // Re-announcements of an open SOS carry the original sosId in refId.
        val sid = if (k == SosKind.OPEN) (m.refId ?: m.messageId) else m.refId ?: return null
        return SosEvent(m.messageId, k, sid, m.senderKeyId, displayName(m), m.createdAtMs, m.body.ifBlank { null }, m.lat, m.lon)
    }

    /** Folds all SOS rows into one card per request. */
    fun cards(rows: List<MeshMessageEntity>, now: Long): List<SosCard> {
        val openGroups = rows.filter { isOpen(it.kind) }.groupBy { it.refId ?: it.messageId }
        val bySos = rows.filter { !isOpen(it.kind) }.groupBy { it.refId }
        return openGroups.mapNotNull { (sid, all) ->
            // Only copies signed by the original requester count (the original's messageId IS the sosId); a copy with
            // the same id signed by anyone else is ignored, so nobody can hijack or suppress someone else's SOS.
            val owner = (all.firstOrNull { it.messageId == sid } ?: all.minByOrNull { it.createdAtMs }!!).senderKeyId
            val copies = all.filter { it.senderKeyId == owner }
            // The original request (or the earliest copy we have) defines the card; the newest copy gives the latest
            // position; the request stays alive as long as any copy is alive.
            val first = copies.minByOrNull { it.createdAtMs }!!
            val latest = copies.maxByOrNull { it.createdAtMs }!!
            val withLoc = copies.filter { it.lat != null && it.lon != null }.maxByOrNull { it.createdAtMs }
            val o = first.copy(
                messageId = sid, lat = withLoc?.lat ?: first.lat, lon = withLoc?.lon ?: first.lon,
                body = first.body, landmark = latest.landmark ?: first.landmark,
                handedToPeers = copies.sumOf { it.handedToPeers }, hopCount = copies.minOf { it.hopCount },
            )
            val oe = toEvent(o)?.copy(sosId = sid, atMs = first.createdAtMs) ?: return@mapNotNull null
            val evRows = bySos[sid].orEmpty()
            val view = SosReducer.reduce(oe, evRows.mapNotNull { toEvent(it) }, copies.maxOf { it.expiresAtMs }, now)
            val responderKey = (view.status as? ir.ashganharam.app.core.sos.SosStatus.Claimed)?.responderKey
            val avatar = evRows.lastOrNull { it.senderKeyId == responderKey && it.kind == SosKind.CLAIM.wire }?.senderAvatar
            SosCard(view, o, avatar, o.handedToPeers)
        }
    }

    /** SOS ids that are closed (found/cancelled/expired): their open/claim/release rows stop being relayed. */
    fun closedIds(rows: List<MeshMessageEntity>, now: Long): Set<String> =
        cards(rows, now).filter { it.view.isClosed }.map { it.view.sosId }.toSet()

    fun isTerminal(kind: String) = kind == SosKind.FOUND.wire || kind == SosKind.CANCEL.wire
}
