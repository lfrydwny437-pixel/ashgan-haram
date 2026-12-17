package ir.ashganharam.app.core

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Device class detection. On low-RAM phones (Android "low RAM" flag or < 3 GB) the app keeps the same
 * look but uses lighter motion: no infinite pulse, short fades instead of slides, no staggered entry,
 * a 30 fps map cap and smaller decoded photos.
 */
data class PerfConfig(val lite: Boolean, val totalRamMb: Long) {
    val mapMaxFps: Int get() = if (lite) 30 else 60
    /** Longest side used when decoding large photos (pixels). */
    val photoMaxPx: Int get() = if (lite) 720 else 1080

    companion object {
        fun detect(c: Context): PerfConfig {
            val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val mb = mi.totalMem / (1024 * 1024)
            return PerfConfig(am.isLowRamDevice || mb in 1 until 3000, mb)
        }
    }
}

val LocalPerf = staticCompositionLocalOf { PerfConfig(false, 0) }
