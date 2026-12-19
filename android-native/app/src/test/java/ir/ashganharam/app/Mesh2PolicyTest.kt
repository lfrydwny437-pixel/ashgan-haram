package ir.ashganharam.app

import ir.ashganharam.app.core.mesh2.*
import org.junit.Assert.*
import org.junit.Test

class Mesh2PolicyTest {
    private val d1 = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
    private val d2 = byteArrayOf(8, 7, 6, 5, 4, 3, 2, 1)

    @Test fun headerRoundTrip() {
        val h = EndpointHeader(2, true, EndpointHeader.Role.RELAY, BatteryTier.A, d1)
        val name = EndpointHeader.name("1A2B3C4D", h)
        assertTrue(name.startsWith("AH2-1A2B3C4D-")); assertTrue(name.length < 40)
        assertEquals(h, EndpointHeader.parse(name))
        assertEquals("1A2B3C4D", EndpointHeader.identity(name)); assertEquals("1A2B3C4D", EndpointHeader.identity("AH1-1A2B3C4D"))
        assertEquals(2, EndpointHeader.protocolOf(name)); assertEquals(1, EndpointHeader.protocolOf("AH1-1A2B3C4D"))
        assertNull(EndpointHeader.parse("AH1-1A2B3C4D"))
    }

    @Test fun tieBreakStableAndOneSided() {
        val a = EndpointHeader.name("AAAA0000", EndpointHeader(2, false, EndpointHeader.Role.PILGRIM, BatteryTier.B, d1))
        val a2 = EndpointHeader.name("AAAA0000", EndpointHeader(2, true, EndpointHeader.Role.PILGRIM, BatteryTier.C, d2))
        val b = EndpointHeader.name("BBBB0000", EndpointHeader(2, false, EndpointHeader.Role.PILGRIM, BatteryTier.B, d2))
        assertNotEquals(EndpointHeader.iInitiate(a, b), EndpointHeader.iInitiate(b, a))
        assertEquals(EndpointHeader.iInitiate(a, b), EndpointHeader.iInitiate(a2, b))
        // vs a v1 phone: the v1 phone compares whole names and "AH2" > "AH1", so we must be the initiator
        assertTrue(EndpointHeader.iInitiate(a, "AH1-ZZZZ9999"))
        assertTrue(a > "AH1-ZZZZ9999")
    }

    @Test fun selectiveConnect() {
        val same = EndpointHeader(2, false, EndpointHeader.Role.PILGRIM, BatteryTier.B, d1)
        val sos = same.copy(sosOpen = true)
        assertFalse(ConnectPolicy.shouldConnect(same, d1, false, lastSyncMs = 0, now = 60_000, linksInUse = 0, maxLinks = 3))
        assertTrue(ConnectPolicy.shouldConnect(same, d1, false, lastSyncMs = null, now = 60_000, linksInUse = 0, maxLinks = 3))
        assertTrue(ConnectPolicy.shouldConnect(same.copy(digest = d2), d1, false, 0, 60_000, 0, 3))
        assertFalse(ConnectPolicy.shouldConnect(same.copy(digest = d2), d1, false, null, 0, 3, 3))
        assertTrue(ConnectPolicy.shouldConnect(sos, d1, false, 0, 1, 3, 3))
        assertTrue(ConnectPolicy.score(sos, d1) > ConnectPolicy.score(same.copy(digest = d2), d1))
        assertTrue(ConnectPolicy.score(same.copy(digest = d2), d1) > ConnectPolicy.score(null, d1))
        assertTrue(ConnectPolicy.score(null, d1) > ConnectPolicy.score(same, d1))
    }

    @Test fun rotation() {
        assertEquals("b", ConnectPolicy.linkToRotate(mapOf("a" to 50_000L, "b" to 90_000L, "c" to 10_000L), 3, 3, 1, emptySet()))
        assertNull(ConnectPolicy.linkToRotate(mapOf("a" to 50_000L), 1, 3, 1, emptySet()))
        assertNull(ConnectPolicy.linkToRotate(mapOf("a" to 50_000L, "b" to 90_000L, "c" to 10_000L), 3, 3, 0, emptySet()))
        assertEquals("a", ConnectPolicy.linkToRotate(mapOf("a" to 50_000L, "b" to 90_000L, "c" to 10_000L), 3, 3, 2, setOf("b")))
    }

    @Test fun tiers() {
        assertEquals(BatteryTier.A, BatteryTier.of(70, false, false)); assertEquals(BatteryTier.A, BatteryTier.of(5, true, false))
        assertEquals(BatteryTier.B, BatteryTier.of(40, false, false)); assertEquals(BatteryTier.C, BatteryTier.of(15, false, false))
        assertEquals(BatteryTier.C, BatteryTier.of(50, false, false, lowPowerSwitch = true))
        assertEquals(BatteryTier.D, BatteryTier.of(5, false, false)); assertEquals(BatteryTier.A, BatteryTier.of(30, false, true))
        assertEquals(BatteryTier.D, BatteryTier.of(5, false, true))
        assertTrue(BatteryTier.C.allows(Prio.P2)); assertFalse(BatteryTier.C.allows(Prio.P3))
        assertFalse(BatteryTier.B.allows(Prio.P4)); assertTrue(BatteryTier.B.allows(Prio.P4, ownCaravan = true))
        assertTrue(BatteryTier.D.allows(Prio.P0)); assertFalse(BatteryTier.D.nearbyOn)
        assertEquals(5, ConnectPolicy.maxLinks(BatteryTier.A, false)); assertEquals(3, ConnectPolicy.maxLinks(BatteryTier.B, false))
    }

    @Test fun rendezvous() {
        val c = DutyCycle.plan(BatteryTier.C, moving = true, newPeers5Min = 0, sosOpen = false)
        assertFalse(c.continuous); assertEquals(60_000, c.periodMs)
        assertTrue(DutyCycle.inWindow(c, 1_700_000_040_000 + 5_000))  // 5 s past a minute boundary
        val t = 1_700_000_040_000L - (1_700_000_040_000L % 60_000) + 30_000
        assertFalse(DutyCycle.inWindow(c, t)); assertEquals(30_000, DutyCycle.msToNextChange(c, t))
        assertTrue(DutyCycle.plan(BatteryTier.C, false, 0, sosOpen = true).continuous)
        assertTrue(DutyCycle.plan(BatteryTier.B, moving = true, newPeers5Min = 0, sosOpen = false).continuous)
        assertTrue(DutyCycle.plan(BatteryTier.B, false, 0, false).duty < 0.5)
        // two phones whose clocks differ by 23 s agree once corrected with GPS time
        val gps = 1_700_000_000_000L + 5_000
        val off1 = DutyCycle.gpsOffset(gps, 0, gps - 23_000)!!; val off2 = DutyCycle.gpsOffset(gps, 0, gps + 4_000)!!
        assertEquals(DutyCycle.sharedNow(gps - 23_000, off1), DutyCycle.sharedNow(gps + 4_000, off2))
        assertNull(DutyCycle.gpsOffset(gps, 600_000, gps))
    }

    @Test fun motionAndWatchdog() {
        assertFalse(Motion.isMoving(List(50) { 9.81f + (it % 2) * 0.05f }))
        assertTrue(Motion.isMoving(List(50) { 9.81f + if (it % 4 < 2) 2.2f else -2.0f }))
        assertTrue(Watchdog.shouldRestart(true, 0, 0, 6 * 60_000))
        assertFalse(Watchdog.shouldRestart(true, 0, 4 * 60_000, 6 * 60_000))
        assertFalse(Watchdog.shouldRestart(false, 0, 0, 60 * 60_000))
    }

    @Test fun beacon() {
        val b = BeaconCodec.Beacon(true, BeaconCodec.shortId("abc123abc123abc123"), 32.6160, 44.0249, 3)
        val enc = BeaconCodec.encode(b)
        assertEquals(13, enc.size); assertTrue(enc.size + 3 + 4 <= 31)
        val d = BeaconCodec.decode(enc)!!
        assertTrue(d.sos); assertEquals(b.sosShortId, d.sosShortId); assertEquals(3, d.ageMin)
        assertEquals(32.6160, d.lat!!, 0.00002); assertEquals(44.0249, d.lon!!, 0.00003)
        val noPos = BeaconCodec.decode(BeaconCodec.encode(b.copy(lat = null, lon = null)))!!
        assertNull(noPos.lat)
        assertNull(BeaconCodec.decode(byteArrayOf(9, 1)))
        val pres = BeaconCodec.decode(BeaconCodec.encode(BeaconCodec.Beacon(false, 0x12345678, null, null, 0, presence = true)))!!
        assertTrue(pres.presence); assertFalse(pres.sos); assertEquals(0x12345678, pres.sosShortId)
        assertTrue(BeaconCodec.roughMetres(-59) in 0.9..1.1); assertTrue(BeaconCodec.roughMetres(-90) > 10)
    }

    @Test fun oemGuides() {
        assertEquals("xiaomi", OemAutostart.brandKey("Xiaomi")); assertEquals("xiaomi", OemAutostart.brandKey("POCO"))
        assertEquals("oppo", OemAutostart.brandKey("realme")); assertEquals("other", OemAutostart.brandKey("Google"))
        assertTrue(OemAutostart.guide("HUAWEI").targets.isNotEmpty())
        assertTrue(OemAutostart.guide("Google").targets.isEmpty())
        listOf("xiaomi", "huawei", "oppo", "vivo", "samsung", "asus", "meizu", "tecno").forEach { assertTrue(OemAutostart.guide(it).steps.isNotEmpty()) }
    }

    @Test fun servantCounter() {
        var c = ServantCounts("2026-12-19", 0, 0, 0, 0)
        c = c.add(true, "2026-12-19").add(false, "2026-12-19")
        assertEquals(2, c.relayed); assertEquals(1, c.sosRelayed)
        c = c.add(false, "2026-12-20")
        assertEquals(1, c.relayed); assertEquals(0, c.sosRelayed); assertEquals(3, c.total); assertEquals(1, c.sosTotal)
        assertEquals(0, c.today("2026-12-21").relayed)
    }

    @Test fun metricsJson() {
        val m = MeshMetrics()
        m.attempt(); m.connected("e1", 1200, 1, 0); m.out("e1", 500, true); m.inbound("e1", 300); m.dm(); m.dmAck(4000); m.hop(2)
        val j = m.toJson(10_000, mapOf(Prio.P0 to 1))
        assertEquals(1, j.getLong("connectOk")); assertEquals(1.0, j.getDouble("dmDeliveryRatio"), 0.0)
        assertEquals(1, j.getJSONObject("queueByClass").getInt("P0")); assertEquals(1, j.getJSONArray("hopHistogram").getInt(2))
        assertEquals(500, j.getJSONArray("links").getJSONObject(0).getLong("bytesOut"))
    }
}
