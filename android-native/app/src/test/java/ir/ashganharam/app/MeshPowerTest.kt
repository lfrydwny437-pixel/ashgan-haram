package ir.ashganharam.app

import ir.ashganharam.app.core.perf.Tier
import ir.ashganharam.app.core.power.LocationSharePolicy
import ir.ashganharam.app.core.power.MeshPower
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshPowerTest {
    @Test fun normalByDefault() {
        val m = MeshPower.decide(manual = false, auto = true, batteryPct = 80, charging = false, sosActive = false)
        assertFalse(m.lowPower); assertEquals(1.0, m.duty, 0.0)
    }

    @Test fun manualTurnsLowPowerOnAndDutyCycles() {
        val m = MeshPower.decide(manual = true, auto = false, batteryPct = 90, charging = true, sosActive = false)
        assertTrue(m.lowPower); assertEquals(MeshPower.Reason.MANUAL, m.reason); assertTrue(m.dutyCycled); assertTrue(m.duty < 0.25)
    }

    @Test fun autoBelow20PercentWithHysteresis() {
        assertTrue(MeshPower.decide(false, true, 19, false, false).lowPower)
        assertFalse(MeshPower.decide(false, true, 21, false, false).lowPower)
        // once low for battery, stays low until 25 %
        assertTrue(MeshPower.decide(false, true, 23, false, false, wasLowForBattery = true).lowPower)
        assertFalse(MeshPower.decide(false, true, 25, false, false, wasLowForBattery = true).lowPower)
        // charging or auto off: normal
        assertFalse(MeshPower.decide(false, true, 5, true, false).lowPower)
        assertFalse(MeshPower.decide(false, false, 5, false, false).lowPower)
        assertFalse(MeshPower.decide(false, true, null, false, false).lowPower)
    }

    @Test fun criticalBatteryPausesLonger() {
        val low = MeshPower.decide(false, true, 15, false, false); val crit = MeshPower.decide(false, true, 8, false, false)
        assertTrue(crit.duty < low.duty)
    }

    @Test fun sosAlwaysOverrides() {
        val m = MeshPower.decide(manual = true, auto = true, batteryPct = 3, charging = false, sosActive = true)
        assertFalse(m.lowPower); assertEquals(MeshPower.Reason.SOS_OVERRIDE, m.reason); assertFalse(m.dutyCycled)
        assertEquals(MeshPower.Reason.NORMAL, MeshPower.decide(false, true, 80, false, true).reason)
    }

    @Test fun locationIntervalsFollowTierAndBattery() {
        val min = 60_000L
        assertEquals(3 * min, LocationSharePolicy.intervalMs(Tier.HIGH, 90, false, false))
        assertEquals(5 * min, LocationSharePolicy.intervalMs(Tier.MEDIUM, 90, false, false))
        assertEquals(10 * min, LocationSharePolicy.intervalMs(Tier.LIGHT, 90, false, false))
        assertEquals(10 * min, LocationSharePolicy.intervalMs(Tier.MEDIUM, 40, false, false))
        assertEquals(15 * min, LocationSharePolicy.intervalMs(Tier.MEDIUM, 25, false, false))
        assertEquals(30 * min, LocationSharePolicy.intervalMs(Tier.HIGH, 10, false, false))
        assertEquals(3 * min, LocationSharePolicy.intervalMs(Tier.HIGH, 10, true, false))   // charging
        assertEquals(15 * min, LocationSharePolicy.intervalMs(Tier.HIGH, 90, false, true))  // low-power mesh
    }

    @Test fun shareOnlyWhenDueAndMovedOrStale() {
        val i = 5 * 60_000L; val t0 = 1_000_000_000L
        assertTrue(LocationSharePolicy.shouldSend(0, t0, i, null))
        assertFalse(LocationSharePolicy.shouldSend(t0, t0 + i - 1, i, 500.0))
        assertTrue(LocationSharePolicy.shouldSend(t0, t0 + i, i, 40.0))
        assertFalse(LocationSharePolicy.shouldSend(t0, t0 + i, i, 5.0))          // did not move
        assertTrue(LocationSharePolicy.shouldSend(t0, t0 + 3 * i, i, 5.0))       // still, but refresh "last seen"
    }

    @Test fun leaderRequestAnsweredOnlyWhenOptedInAndNotTooOften() {
        val now = 10_000_000L
        assertTrue(LocationSharePolicy.answerRequest(true, 0, now - 1000, now))
        assertFalse(LocationSharePolicy.answerRequest(false, 0, now - 1000, now))
        assertFalse(LocationSharePolicy.answerRequest(true, now - 30_000, now - 1000, now))
        assertFalse(LocationSharePolicy.answerRequest(true, 0, now - 31 * 60_000, now))
        assertEquals(5, LocationSharePolicy.minutesAgo(now - 5 * 60_000 - 10, now))
    }
}
