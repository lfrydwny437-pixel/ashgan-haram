package ir.ashganharam.app.core.perf

/**
 * Device class (graphics tier) detection. Pure logic, unit-tested (DeviceTierTest); the Android probes live in
 * [DeviceProbe]. Three tiers, same look in every tier — only how much work the GPU/CPU does at once changes:
 *  - HIGH   (بالا):   full motion, map at the display refresh rate (≤ 90 fps), dense map symbols, large photos.
 *  - MEDIUM (متوسط): full motion, map 60 fps, normal symbol density, 1080 px photos.
 *  - LIGHT  (سبک):   "حالت سبک": fewer simultaneous animations, map capped at 30 fps, sparser map symbols,
 *                     720 px photos, no blur.
 */
enum class Tier(val wire: String) {
    HIGH("high"), MEDIUM("medium"), LIGHT("light");
    companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } }
}

/** What the phone reports about itself. All fields are best-effort; 0 means "unknown". */
data class DeviceSpecs(
    val totalRamMb: Long,
    val cpuCores: Int,
    val maxCpuMhz: Int,
    val sdkInt: Int,
    val isLowRamDevice: Boolean,
    /** Build.VERSION.MEDIA_PERFORMANCE_CLASS on Android 12+ (31, 33, 34 …), 0 when not declared. */
    val performanceClass: Int,
    val refreshRateHz: Float,
    /** OpenGL ES version as major*10+minor (30 = 3.0); 0 when unknown. MapLibre needs 3.0. */
    val glEs: Int,
)

object DeviceTier {
    /** Scores the phone; documented thresholds so a support report can explain the result. */
    fun classify(s: DeviceSpecs): Tier {
        // Hard "light" signals: Android's own low-RAM flag, < 2.5 GB RAM, Android 5/6, or a slow quad-core.
        if (s.isLowRamDevice) return Tier.LIGHT
        if (s.totalRamMb in 1 until 2500) return Tier.LIGHT
        if (s.sdkInt in 1..23) return Tier.LIGHT
        if (s.cpuCores in 1..4 && s.maxCpuMhz in 1 until 1600) return Tier.LIGHT
        // Android 12+ Media Performance Class is a strong, certified signal of a capable phone.
        if (s.performanceClass >= 31 && s.totalRamMb >= 6000) return Tier.HIGH
        var score = 0
        if (s.totalRamMb >= 4000) score += 2
        if (s.totalRamMb >= 6000) score += 1
        if (s.totalRamMb >= 8000) score += 1
        if (s.cpuCores >= 8) score += 1
        if (s.maxCpuMhz >= 2000) score += 1
        if (s.maxCpuMhz >= 2400) score += 1
        if (s.sdkInt >= 29) score += 1
        if (s.refreshRateHz >= 89f) score += 1
        if (s.performanceClass >= 31) score += 1
        return when {
            score >= 6 -> Tier.HIGH
            score >= 3 -> Tier.MEDIUM
            else -> Tier.LIGHT
        }
    }

    /** User override from Settings ("auto" | "high" | "medium" | "light"); anything else = auto. */
    fun effective(detected: Tier, choice: String?): Tier = Tier.of(choice) ?: detected
}
