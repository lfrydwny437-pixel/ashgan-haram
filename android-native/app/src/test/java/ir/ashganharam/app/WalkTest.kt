package ir.ashganharam.app

import ir.ashganharam.app.core.walk.*
import org.junit.Assert.*
import org.junit.Test

class WalkTest {
    @Test fun plusCodeKnownValues() {
        assertEquals("8FVC2222+22", PlusCode.encode(47.0000625, 8.0000625, 10))
        assertEquals("4VCPPQGP+Q9", PlusCode.encode(-41.2730625, 174.7859375, 10))
        val c = PlusCode.encode(32.6160, 44.0249)
        assertEquals(12, c.length); assertEquals('+', c[8])
        val (la, lo) = PlusCode.decode(c)!!
        assertEquals(32.6160, la, 0.00003); assertEquals(44.0249, lo, 0.00003)
        assertNull(PlusCode.decode("hello"))
        assertTrue(PlusCode.short(c, "کربلا").endsWith("کربلا"))
    }

    @Test fun polesFromGeoJson() {
        val json = """{"type":"FeatureCollection","features":[
            {"type":"Feature","geometry":{"type":"LineString","coordinates":[[44.3,32.0],[44.0,32.6]]},"properties":{"kind":"corridor"}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[44.31874,32.061929]},"properties":{"kind":"pole","n":1}},
            {"type":"Feature","geometry":{"type":"Point","coordinates":[44.31830,32.062360]},"properties":{"kind":"pole","n":2}}]}"""
        val idx = PoleIndex.fromGeoJson(json)
        assertEquals(2, idx.size)
        assertEquals(2, idx.nearest(32.06237, 44.31829)!!.pole)
        assertNull(idx.nearest(33.3, 44.4))      // Baghdad: not on the road
        assertEquals(32.061929 to 44.31874, idx.position(1))
    }

    @Test fun realPoleAsset() {
        val f = java.io.File("src/main/assets/map/arbaeen-corridors.geojson")
        if (!f.exists()) return
        val idx = PoleIndex.fromGeoJson(f.readText())
        assertTrue(idx.size > 1000)
        val last = idx.position(idx.size)!!
        assertEquals(idx.size, idx.nearest(last.first, last.second)!!.pole)
    }

    @Test fun stepDetector() {
        val d = StepDetector()
        var t = 0L
        repeat(400) { i -> d.onSample(9.81 + 4.0 * Math.sin(i * 2 * Math.PI / 25), t); t += 20 }   // 2 steps/s for 8 s
        assertEquals(16.0, d.steps.toDouble(), 3.0)
        val still = StepDetector(); repeat(200) { still.onSample(9.81, it * 20L) }
        assertEquals(0, still.steps)
    }

    @Test fun trackDistanceAndPace() {
        // 1.2 m/s north for 30 min, points every minute
        val pts = (0..30).map { TrackPoint(32.0 + it * 72.0 / 111_195.0, 44.3, it * 60_000L) }
        assertEquals(2160.0, Track.distanceM(pts), 15.0)
        val pace = Track.paceMps(pts, 30 * 60_000L)!!
        assertEquals(1.2, pace, 0.02)
        assertEquals(10_000_000.0, Track.etaMs(12_000.0, pace)!!.toDouble(), 200_000.0)
        assertNull(Track.paceMps(pts.take(5), 5 * 60_000L))
        val jump = pts + TrackPoint(33.0, 44.3, 31 * 60_000L)   // bad fix: 100 km in a minute
        assertEquals(Track.distanceM(pts), Track.distanceM(jump), 0.001)
    }

    @Test fun gpxAndArrow() {
        val g = Track.gpx(listOf(TrackPoint(32.1, 44.2, 0)), "a<b")
        assertTrue(g.contains("<trkpt lat=\"32.100000\" lon=\"44.200000\">")); assertTrue(g.contains("a&lt;b"))
        assertEquals(90.0, Track.arrowDeg(180.0, 90.0), 0.0)
        assertEquals(350.0, Track.arrowDeg(10.0, 20.0), 0.0)
    }

    @Test fun separationAndArrival() {
        val w = SeparationWatch(500.0)
        assertNull(w.update(300.0))
        assertEquals(SeparationWatch.Event.SEPARATED, w.update(600.0))
        assertNull(w.update(450.0))                      // hysteresis
        assertEquals(SeparationWatch.Event.BACK, w.update(350.0))
        assertNull(w.update(150.0))
        assertEquals(SeparationWatch.Event.ARRIVED, w.update(40.0))
        assertNull(w.update(30.0))
        val fresh = SeparationWatch(500.0); assertNull(fresh.update(20.0))   // starting inside is not an arrival
    }

    @Test fun rollCall() {
        val rows = RollCall.tally(listOf("L" to "مدیر", "a" to "علی", "b" to "زهرا"), mapOf("a" to 5L), mapOf("b" to 2L), "L")
        assertEquals(2, rows.size)
        assertEquals(RollCall.State.ABSENT, rows.first().state); assertEquals("b", rows.first().key); assertEquals(2L, rows.first().lastSeenMs)
        assertEquals(RollCall.State.PRESENT, rows.last().state)
    }

    @Test fun smsAndDrafts() {
        val t = LocationText.sms(32.6160, 44.0249, "8H7R+4C", 850, "کنار موکب")
        assertTrue(t.contains("8H7R+4C")); assertTrue(t.contains("عمود 850")); assertTrue(t.contains("geo:32.616000,44.024900"))
        val l = listOf(Draft("1", "مامان", "رسیدیم", 5), Draft("2", "", "سلام", 6, true))
        assertEquals(l, Draft.listFrom(Draft.listToJson(l)))
    }
}
