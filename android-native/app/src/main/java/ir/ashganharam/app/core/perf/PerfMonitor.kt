package ir.ashganharam.app.core.perf

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import androidx.metrics.performance.JankStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Live frame statistics for the Diagnostics screen (JankStats; nothing leaves the phone). */
data class PerfSnapshot(
    val fps: Float = 0f,
    val frames: Long = 0,
    val jankFrames: Long = 0,
    val worstFrameMs: Float = 0f,
    val heapUsedMb: Long = 0,
    val heapMaxMb: Long = 0,
    val availRamMb: Long = 0,
    val lowMemory: Boolean = false,
) {
    val jankPercent: Float get() = if (frames == 0L) 0f else jankFrames * 100f / frames
}

object PerfMonitor {
    private val _snap = MutableStateFlow(PerfSnapshot())
    val snapshot: StateFlow<PerfSnapshot> = _snap
    private var stats: JankStats? = null
    private var windowStart = 0L
    private var windowFrames = 0
    private var frames = 0L
    private var jank = 0L
    private var worst = 0f

    fun attach(activity: Activity) {
        runCatching {
            stats = JankStats.createAndTrack(activity.window) { f ->
                frames++
                if (f.isJank) jank++
                val ms = f.frameDurationUiNanos / 1_000_000f
                if (ms > worst) worst = ms
                val now = f.frameStartNanos
                if (windowStart == 0L) windowStart = now
                windowFrames++
                val dt = now - windowStart
                if (dt >= 1_000_000_000L) {
                    val rt = Runtime.getRuntime()
                    _snap.value = _snap.value.copy(
                        fps = windowFrames * 1e9f / dt, frames = frames, jankFrames = jank, worstFrameMs = worst,
                        heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024), heapMaxMb = rt.maxMemory() / (1024 * 1024),
                    )
                    windowStart = now; windowFrames = 0
                }
            }
        }
    }

    fun refreshMemory(c: Context) {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        _snap.value = _snap.value.copy(availRamMb = mi.availMem / (1024 * 1024), lowMemory = mi.lowMemory)
    }

    fun reset() { frames = 0; jank = 0; worst = 0f; _snap.value = PerfSnapshot() }

    /** Plain-text report for "export diagnostics". */
    fun report(c: Context, extra: String): String {
        refreshMemory(c)
        val s = _snap.value
        return buildString {
            appendLine("Ashgan Haram diagnostics")
            appendLine("version: " + runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull())
            appendLine("android: " + android.os.Build.VERSION.SDK_INT + " device: " + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
            appendLine("fps: %.1f frames: %d jank: %d (%.1f%%) worst: %.0f ms".format(s.fps, s.frames, s.jankFrames, s.jankPercent, s.worstFrameMs))
            appendLine("heap: ${s.heapUsedMb}/${s.heapMaxMb} MB, available RAM: ${s.availRamMb} MB, low: ${s.lowMemory}")
            append(extra)
        }
    }
}
