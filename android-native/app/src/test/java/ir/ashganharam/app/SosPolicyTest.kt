package ir.ashganharam.app

import ir.ashganharam.app.core.sos.SosPolicy
import ir.ashganharam.app.core.sos.SosStatus
import ir.ashganharam.app.core.sos.SosTargeting
import ir.ashganharam.app.mesh.MeshMessageEntity
import ir.ashganharam.app.mesh.SosRepo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SosPolicyTest {
    private val sid = "a".repeat(32)
    private fun row(id: String, kind: String, sender: String, at: Long, ttl: Long, ref: String? = sid, lat: Double? = 32.6, lon: Double? = 44.0) =
        MeshMessageEntity(id, kind, sender, "زائر", "Ali", null, "help", lat, lon, null, ref, null, at, at + ttl, 8, 0, "{}", false, at, 0)

    @Test fun noRateLimitOnHelpRequests() {
        val many = (0 until 50).map { it * 1000L }
        assertTrue(SosPolicy.canSend(many, 50_000))
    }

    @Test fun reannounceEveryThreeMinutesWhileOpen() {
        val rows = listOf(row(sid, "sos", "REQ", 0, 2 * 3600_000L))
        val v = SosRepo.cards(rows, 1000).single().view
        assertFalse(SosPolicy.reannounceDue(v, 0, 2 * 60_000))
        assertTrue(SosPolicy.reannounceDue(v, 0, 3 * 60_000))
    }

    @Test fun caravanFirstDispatchOrder() {
        assertEquals(listOf("caravan:c1", "caravan:c2", "public"), SosPolicy.dispatchOrder(listOf("c1", "c2")))
    }

    @Test fun pingsMergeIntoOneCardAndKeepItAlive() {
        val ttl = 2 * 3600_000L
        val rows = listOf(
            row(sid, "sos", "REQ", 0, ttl),
            row("p1".padEnd(32, '0'), SosRepo.PING, "REQ", 180_000, SosPolicy.ANNOUNCE_TTL_MS, lat = 32.61, lon = 44.01),
            row("p2".padEnd(32, '0'), SosRepo.PING, "REQ", 3 * 3600_000L, SosPolicy.ANNOUNCE_TTL_MS, lat = 32.62, lon = 44.02),
        )
        val cards = SosRepo.cards(rows, 3 * 3600_000L + 60_000)
        assertEquals(1, cards.size)                               // one request, not three
        val v = cards.single().view
        assertTrue(v.status is SosStatus.Open)                    // still alive after the original 2 h copy expired
        assertEquals(32.62, v.lat!!, 1e-9)                        // newest position
        assertEquals(0L, v.openedAtMs)
    }

    @Test fun pingFromAnotherSenderCannotHijack() {
        val rows = listOf(row(sid, "sos", "REQ", 0, 3600_000L), row("x".padEnd(32, '0'), SosRepo.PING, "EVIL", 10, 3600_000L, lat = 1.0, lon = 1.0))
        val v = SosRepo.cards(rows, 100).single().view
        assertEquals("REQ", v.requesterKey)
        assertEquals(32.6, v.lat!!, 1e-9)
    }

    @Test fun v1ClientsIgnorePingKind() {
        // v1.1 only understands these wire kinds; a ping must not be one of them (no duplicate SOS on old phones).
        val v11Kinds = setOf("sos", "sos-claim", "sos-release", "sos-found", "sos-cancel")
        assertFalse(SosRepo.PING in v11Kinds)
    }

    @Test fun caravanMatesAlwaysAlertedUntilClosed() {
        val rows = listOf(row(sid, "sos", "REQ", 0, 3600_000L, lat = 32.6, lon = 44.0))
        val v = SosRepo.cards(rows, 100).single().view
        // 400 km away: a stranger is not alerted in the first ring, a caravan mate is.
        assertFalse(SosTargeting.shouldAlert(v, "ME", 36.0, 44.0, 100))
        assertTrue(SosTargeting.shouldAlert(v, "ME", 36.0, 44.0, 100, caravanMate = true))
    }
}
