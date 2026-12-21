package ir.ashganharam.app

import ir.ashganharam.app.core.pilgrim.Abandoned
import ir.ashganharam.app.core.pilgrim.BagTag
import ir.ashganharam.app.core.pilgrim.DriveFatigue
import ir.ashganharam.app.core.pilgrim.ParkingFee
import org.junit.Assert.*
import org.junit.Test

/** v1.19: pilgrim problems N14 (abandoned), N16 (bag tag), N17 (parking fee), N18 (driver fatigue). */
class V119Test {
    private val min = 60_000L

    @Test fun fatigueAlertsAfterTwoHoursOnlyWhileDriving() {
        var s = DriveFatigue.State()
        var alerts = 0
        var t = 0L
        while (t <= 125 * min) { val o = DriveFatigue.step(s, t, 80.0); s = o.state; if (o.alert) alerts++; t += min }
        assertEquals(1, alerts)
        // keeps reminding every 30 minutes while still driving
        while (t <= 156 * min) { val o = DriveFatigue.step(s, t, 80.0); s = o.state; if (o.alert) alerts++; t += min }
        assertEquals(2, alerts)
        assertTrue(DriveFatigue.drivingMinutes(s, t) >= 150)
    }

    @Test fun fifteenMinuteRestResetsButShortStopDoesNot() {
        var s = DriveFatigue.step(DriveFatigue.State(), 0, 90.0).state
        s = DriveFatigue.step(s, 60 * min, 0.0).state          // traffic light
        s = DriveFatigue.step(s, 70 * min, 90.0).state         // 10 min stop: not a rest
        assertEquals(0L, s.drivingSince)
        s = DriveFatigue.step(s, 80 * min, 0.0).state
        s = DriveFatigue.step(s, 95 * min, 0.0).state          // 15 min: rested
        assertNull(s.drivingSince)
        assertFalse(DriveFatigue.step(s, 96 * min, 0.0).alert)
    }

    @Test fun parkingFeePerStartedDay() {
        val day = 86_400_000L
        assertEquals(1, ParkingFee.days(0, 1))
        assertEquals(1, ParkingFee.days(0, day))
        assertEquals(2, ParkingFee.days(0, day + 1))
        assertEquals(180_000L, ParkingFee.maxLegal(0, 2 * day + 5, 60_000))
        assertTrue(ParkingFee.overcharged(200_000, 0, 2 * day + 5, 60_000))
        assertFalse(ParkingFee.overcharged(60_000, 0, 10, 60_000))
        assertEquals(0L, ParkingFee.maxLegal(0, 10, -5))
    }

    @Test fun bagTagRoundTripAndPrivacy() {
        val key = "A".repeat(60) + "_-b9"
        val noPhone = BagTag.parse(BagTag.encode(key, "علی", null))!!
        assertEquals(key, noPhone.key); assertEquals("علی", noPhone.name); assertNull(noPhone.phone)
        assertFalse(BagTag.encode(key, "x", null).contains("\"p\""))
        assertEquals("+989121234567", BagTag.parse(BagTag.encode(key, "x", "+98 912-123-4567"))!!.phone)
        assertNull(BagTag.parse("hello"))
        assertNull("short key", BagTag.parse(BagTag.PREFIX + "{\"k\":\"abc\"}"))
        assertNull("bad json", BagTag.parse(BagTag.PREFIX + "{"))
        val m = BagTag.finderMessage(32.6, 44.02, "8G3Q+XX", "  near pole 1200 ")
        assertTrue(m.contains("near pole 1200")); assertTrue(m.contains("geo:32.60000,44.02000")); assertTrue(m.contains("8G3Q+XX"))
    }

    @Test fun abandonedMessages() {
        val f = Abandoned.familyMessage("نور", "۱۲۳", "هتل الزهراء")
        assertTrue(f.contains("«نور»")); assertTrue(f.contains("۱۲۸")); assertTrue(f.contains("هتل الزهراء"))
        assertFalse(Abandoned.familyMessage("", "", "").contains("«"))
        assertTrue(Abandoned.arabicCard("فندق الزهراء", "باب القبلة").contains("فندق الزهراء — باب القبلة"))
    }
}
