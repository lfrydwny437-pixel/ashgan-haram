package ir.ashganharam.app.core

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.staticCompositionLocalOf
import ir.ashganharam.app.core.perf.DeviceSpecs
import ir.ashganharam.app.core.perf.DeviceTier
import ir.ashganharam.app.core.perf.Tier
import java.io.File

/**
 * Graphics settings for the current phone. [tier] is the effective tier (auto-detected, or the user's override in
 * Settings → Display → Graphics). The look stays the same in every tier; only the amount of simultaneous work changes.
 */
data class PerfConfig(
    val tier: Tier,
    val detected: Tier,
    val choice: String,               // auto | high | medium | light
    val specs: DeviceSpecs,
) {
    /** "حالت سبک": fewer simultaneous animations, short fades instead of slides, no infinite pulses, no blur. */
    val lite: Boolean get() = tier == Tier.LIGHT
    val totalRamMb: Long get() = specs.totalRamMb
    val mapMaxFps: Int get() = when (tier) {
        Tier.LIGHT -> 30
        Tier.MEDIUM -> 60
        Tier.HIGH -> specs.refreshRateHz.toInt().coerceIn(60, 90)
    }
    /** Longest side used when decoding large photos (pixels). */
    val photoMaxPx: Int get() = when (tier) { Tier.LIGHT -> 720; Tier.MEDIUM -> 1080; Tier.HIGH -> 1440 }
    /** Marker clustering radius on the map (px): larger = fewer symbols drawn at once. */
    val clusterRadius: Int get() = when (tier) { Tier.LIGHT -> 70; Tier.MEDIUM -> 52; Tier.HIGH -> 44 }
    /** How many list items animate their entry at the same time. */
    val maxStaggered: Int get() = when (tier) { Tier.LIGHT -> 0; Tier.MEDIUM -> 8; Tier.HIGH -> 14 }
    val allowBlur: Boolean get() = tier != Tier.LIGHT && Build.VERSION.SDK_INT >= 31
    /** MapLibre 11 draws with OpenGL ES 3.0; very old phones without it get the list view instead of a broken map. */
    val mapSupported: Boolean get() = specs.glEs == 0 || specs.glEs >= 30

    companion object {
        private const val PREFS = "ashgan_perf"
        const val KEY_CHOICE = "perf_mode"
        const val KEY_TOLD = "perf_told_v1"

        fun choice(c: Context): String = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CHOICE, "auto") ?: "auto"
        fun setChoice(c: Context, v: String) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CHOICE, v).apply()
        /** True exactly once (first run): the app shows "گوشی شما: … — حالت … فعال شد". */
        fun shouldAnnounce(c: Context): Boolean {
            val p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (p.getBoolean(KEY_TOLD, false)) return false
            p.edit().putBoolean(KEY_TOLD, true).apply(); return true
        }

        fun detect(c: Context): PerfConfig {
            val specs = probe(c)
            val detected = DeviceTier.classify(specs)
            val ch = choice(c)
            return PerfConfig(DeviceTier.effective(detected, ch), detected, ch, specs)
        }

        fun probe(c: Context): DeviceSpecs {
            val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val cores = Runtime.getRuntime().availableProcessors()
            val maxKhz = runCatching {
                (0 until cores.coerceAtMost(16)).maxOfOrNull { i ->
                    File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq").takeIf { it.canRead() }?.readText()?.trim()?.toIntOrNull() ?: 0
                } ?: 0
            }.getOrDefault(0)
            val pc = if (Build.VERSION.SDK_INT >= 31) Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0
            @Suppress("DEPRECATION")
            val hz = runCatching { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.refreshRate }.getOrDefault(60f)
            val gl = runCatching { am.deviceConfigurationInfo.reqGlEsVersion }.getOrDefault(0)
            val glEs = if (gl > 0) (gl shr 16) * 10 + (gl and 0xffff) else 0
            return DeviceSpecs(mi.totalMem / (1024 * 1024), cores, maxKhz / 1000, Build.VERSION.SDK_INT, am.isLowRamDevice, pc, hz, glEs)
        }
    }
}

val LocalPerf = staticCompositionLocalOf {
    PerfConfig(Tier.MEDIUM, Tier.MEDIUM, "auto", DeviceSpecs(0, 0, 0, 0, false, 0, 60f, 0))
}
