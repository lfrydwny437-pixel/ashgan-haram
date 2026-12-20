package ir.ashganharam.app

import ir.ashganharam.app.core.caravan.CaravanPins
import ir.ashganharam.app.core.city.CityCards
import ir.ashganharam.app.core.routing.Avoid
import ir.ashganharam.app.core.routing.AvoidZone
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** v1.16: roadmap §2.17 (avoid hazards/crowds), §2.21 (city card), §2.24 (caravan pins). */
class V116Test {
    @Test fun avoidFactorInsideAndOutside() {
        val z = Avoid.fromHazard("closed", 32.6160, 44.0324)
        assertEquals(25.0, Avoid.factor(listOf(z), 32.6160, 44.0324), 0.0)
        assertEquals(25.0, Avoid.factor(listOf(z), 32.6160 + 100 / 111_000.0, 44.0324), 0.0)   // 100 m < 120 m
        assertEquals(1.0, Avoid.factor(listOf(z), 32.6160 + 200 / 111_000.0, 44.0324), 0.0)
        assertEquals(1.0, Avoid.factor(emptyList(), 32.0, 44.0), 0.0)
        // overlapping zones: highest factor wins
        val crowd = AvoidZone(32.6160, 44.0324, 300.0, 3.0)
        assertEquals(25.0, Avoid.factor(listOf(crowd, z), 32.6160, 44.0324), 0.0)
        assertEquals(3.0, Avoid.factor(listOf(crowd, z), 32.6160 + 250 / 111_000.0, 44.0324), 0.0)
    }

    @Test fun avoidCrowdLevels() {
        assertNull(Avoid.fromCrowd(0, 32.0, 44.0)); assertNull(Avoid.fromCrowd(1, 32.0, 44.0))
        assertEquals(1.6, Avoid.fromCrowd(2, 32.0, 44.0)!!.factor, 0.0)
        assertEquals(3.0, Avoid.fromCrowd(3, 32.0, 44.0)!!.factor, 0.0)
        assertTrue(Avoid.fromHazard("flood", 32.0, 44.0).factor > Avoid.fromHazard("other", 32.0, 44.0).factor)
    }

    @Test fun cityAtAndShowRule() {
        assertEquals("karbala", CityCards.cityAt(32.6165, 44.0330)?.id)
        assertEquals("najaf", CityCards.cityAt(31.9958, 44.3150)?.id)
        assertEquals("kufa", CityCards.cityAt(32.0290, 44.4000)?.id)       // Kufa, east of Najaf
        assertEquals("kadhimiya", CityCards.cityAt(33.3800, 44.3380)?.id)
        assertEquals("samarra", CityCards.cityAt(34.1985, 43.8740)?.id)
        assertNull(CityCards.cityAt(32.30, 44.20))                            // on the road between Najaf and Karbala
        val h = 3_600_000L
        assertTrue(CityCards.shouldShow("karbala", null, 0, 100 * h))
        assertFalse(CityCards.shouldShow("karbala", "karbala", 0, 100 * h))   // still in the same city
        assertFalse(CityCards.shouldShow("karbala", "najaf", 95 * h, 100 * h)) // shown 5 h ago
        assertTrue(CityCards.shouldShow("karbala", "najaf", 80 * h, 100 * h))
        assertFalse(CityCards.shouldShow(null, "najaf", 0, 100 * h))
        CityCards.CITIES.forEach { assertTrue(CityCards.highlights(it.id).isNotEmpty()) }
    }

    private fun pin(id: String = "pin-0001", at: Long = 1000, by: String = "A", del: Boolean = false, label: String = "x") =
        CaravanPins.Pin(id, "tent", label, 32.6, 44.03, at, by, del)

    @Test fun pinsJsonValidation() {
        val p = pin()
        val back = CaravanPins.fromJson(CaravanPins.toJson(p), "SIGNER")!!
        assertEquals("SIGNER", back.by)                                       // the signer, not the claimed author
        assertEquals(p.copy(by = "SIGNER"), back)
        assertNull(CaravanPins.fromJson(CaravanPins.toJson(p).put("ty", "bomb"), "S"))
        assertNull(CaravanPins.fromJson(CaravanPins.toJson(p).put("id", "x"), "S"))
        assertNull(CaravanPins.fromJson(CaravanPins.toJson(p).put("lat", 48.8), "S"))   // outside Iraq
        assertNull(CaravanPins.fromJson(JSONObject().put("id", "pin-0001").put("ty", "tent"), "S"))
        assertEquals(60, CaravanPins.fromJson(CaravanPins.toJson(p.copy(label = "a\n".repeat(80))), "S")!!.label.length)
        assertFalse(CaravanPins.fromJson(CaravanPins.toJson(p.copy(label = "a\nb")), "S")!!.label.contains('\n'))
    }

    @Test fun pinsMergeRules() {
        val l1 = CaravanPins.merge(emptyList(), pin()) { false }
        assertEquals(1, l1.size)
        assertSame(l1, CaravanPins.merge(l1, pin(at = 900, label = "old")) { false })        // older ignored
        assertSame(l1, CaravanPins.merge(l1, pin(at = 2000, by = "B", label = "hijack")) { false }) // others can't edit
        assertEquals("new", CaravanPins.merge(l1, pin(at = 2000, label = "new")) { false }.single().label)
        assertSame(l1, CaravanPins.merge(l1, pin(at = 2000, by = "B", del = true)) { false })  // non-manager can't delete
        val del = CaravanPins.merge(l1, pin(at = 2000, by = "M", del = true)) { it == "M" }    // manager deletes
        assertTrue(CaravanPins.visible(del).isEmpty()); assertEquals("A", del.single().by)    // author kept
        val round = CaravanPins.listFrom(CaravanPins.listToJson(l1))
        assertEquals(l1, round)
        assertTrue(CaravanPins.listFrom("garbage").isEmpty())
    }
}
