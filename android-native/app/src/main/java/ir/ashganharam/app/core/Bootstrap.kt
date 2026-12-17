package ir.ashganharam.app.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Real first-run preparation. Progress is computed from actual work (bytes copied, steps finished);
 * there is no timer. A second launch finishes quickly because already-prepared files are verified, not recopied.
 */
class Bootstrap(private val context: Context, private val content: ContentRepository, private val onDbReady: suspend () -> Unit) {

    data class Progress(val fraction: Float, val label: String)

    companion object {
        const val MBTILES_ASSET = "map/karbala-najaf.mbtiles"
        const val STYLE_ASSET = "map/style-eclipse.json"
        private const val MAP_VERSION = 1
        fun mbtilesFile(c: Context) = File(c.filesDir, "maps/karbala-najaf-v$MAP_VERSION.mbtiles")
        fun styleFile(c: Context) = File(c.filesDir, "maps/style-v$MAP_VERSION.json")
    }

    // Weights add up to 1.0
    private val wMap = 0.55f; private val wStyle = 0.05f; private val wServices = 0.15f; private val wQuran = 0.20f; private val wDb = 0.05f

    suspend fun run(report: (Progress) -> Unit) = withContext(Dispatchers.IO) {
        var base = 0f
        report(Progress(0f, "در حال آماده‌سازی نقشهٔ آفلاین..."))
        copyMap { f -> report(Progress(base + wMap * f, "در حال آماده‌سازی نقشهٔ آفلاین...")) }
        base += wMap

        report(Progress(base, "در حال آماده‌سازی سبک نقشه..."))
        val style = context.assets.open(STYLE_ASSET).bufferedReader().use { it.readText() }
            .replace("__MBTILES_URL__", "mbtiles://" + mbtilesFile(context).absolutePath)
        styleFile(context).writeText(style)
        base += wStyle

        report(Progress(base, "در حال بارگذاری خدمات و مکان‌ها..."))
        content.loadServices()
        base += wServices

        report(Progress(base, "در حال بررسی متن قرآن..."))
        content.loadQuran()
        base += wQuran

        report(Progress(base, "در حال آماده‌سازی پیام‌رسان آفلاین..."))
        onDbReady()
        base += wDb
        report(Progress(1f, "آماده است"))
    }

    private fun copyMap(onFraction: (Float) -> Unit) {
        val out = mbtilesFile(context)
        out.parentFile?.mkdirs()
        val fd = context.assets.openFd(MBTILES_ASSET)
        val total = fd.length
        fd.close()
        if (out.exists() && out.length() == total) { onFraction(1f); return }
        val tmp = File(out.parentFile, out.name + ".part")
        context.assets.open(MBTILES_ASSET).use { input ->
            tmp.outputStream().use { output ->
                val buf = ByteArray(256 * 1024)
                var copied = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    copied += n
                    onFraction((copied.toFloat() / total).coerceIn(0f, 1f))
                }
            }
        }
        out.delete()
        check(tmp.renameTo(out)) { "map copy failed" }
        // Remove older map versions.
        out.parentFile?.listFiles()?.filter { it.name.endsWith(".mbtiles") && it.name != out.name }?.forEach { it.delete() }
    }
}
