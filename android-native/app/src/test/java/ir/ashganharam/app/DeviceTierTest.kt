package ir.ashganharam.app

import ir.ashganharam.app.core.perf.DeviceSpecs
import ir.ashganharam.app.core.perf.DeviceTier
import ir.ashganharam.app.core.perf.Tier
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceTierTest {
    private fun spec(ram: Long, cores: Int, mhz: Int, sdk: Int, low: Boolean = false, pc: Int = 0, hz: Float = 60f) =
        DeviceSpecs(ram, cores, mhz, sdk, low, pc, hz, 32)

    @Test fun lowRamFlagIsLight() = assertEquals(Tier.LIGHT, DeviceTier.classify(spec(4000, 8, 2000, 30, low = true)))
    @Test fun twoGbIsLight() = assertEquals(Tier.LIGHT, DeviceTier.classify(spec(1900, 8, 2000, 29)))
    @Test fun android5and6AreLight() {
        assertEquals(Tier.LIGHT, DeviceTier.classify(spec(3000, 8, 1800, 21)))
        assertEquals(Tier.LIGHT, DeviceTier.classify(spec(3000, 8, 1800, 23)))
    }
    @Test fun slowQuadCoreIsLight() = assertEquals(Tier.LIGHT, DeviceTier.classify(spec(3000, 4, 1300, 28)))
    @Test fun samsungA12LikeIsLightOrMedium() {
        // 3 GB, 8 × 2.3 GHz (Helio P35), Android 11, 60 Hz → medium (score 3)
        assertEquals(Tier.MEDIUM, DeviceTier.classify(spec(3000, 8, 2300, 30)))
    }
    @Test fun midRangeIsMedium() = assertEquals(Tier.MEDIUM, DeviceTier.classify(spec(4000, 8, 2000, 30)))
    @Test fun flagshipIsHigh() = assertEquals(Tier.HIGH, DeviceTier.classify(spec(8000, 8, 2800, 34, pc = 33, hz = 120f)))
    @Test fun performanceClassWithRamIsHigh() = assertEquals(Tier.HIGH, DeviceTier.classify(spec(6000, 8, 0, 33, pc = 31)))
    @Test fun unknownValuesDoNotCrash() = assertEquals(Tier.LIGHT, DeviceTier.classify(DeviceSpecs(0, 0, 0, 0, false, 0, 0f, 0)))
    @Test fun userOverrideWins() {
        assertEquals(Tier.LIGHT, DeviceTier.effective(Tier.HIGH, "light"))
        assertEquals(Tier.HIGH, DeviceTier.effective(Tier.LIGHT, "high"))
        assertEquals(Tier.MEDIUM, DeviceTier.effective(Tier.MEDIUM, "auto"))
        assertEquals(Tier.HIGH, DeviceTier.effective(Tier.HIGH, "garbage"))
    }
}
