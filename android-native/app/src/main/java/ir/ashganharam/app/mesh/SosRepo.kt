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

    fun toEvent(m: MeshMessageEntity): SosEvent? {
        val k = SosKind.of(m.kind) ?: return null
        val sid = if (k == SosKind.OPEN) m.messageId else m.refId ?: return null
        return SosEvent(m.messageId, k, sid, m.senderKeyId, displayName(m), m.createdAtMs, m.body.ifBlank { null }, m.lat, m.lon)
    }

    /** Folds all SOS rows into one card per request. */
    fun cards(rows: List<MeshMessageEntity>, now: Long): List<SosCard> {
        val opens = rows.filter { it.kind == SosKind.OPEN.wire }
        val bySos = rows.filter { it.kind != SosKind.OPEN.wire }.groupBy { it.refId }
        return opens.mapNotNull { o ->
            val oe = toEvent(o) ?: return@mapNotNull null
            val evRows = bySos[o.messageId].orEmpty()
            val view = SosReducer.reduce(oe, evRows.mapNotNull { toEvent(it) }, o.expiresAtMs, now)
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
