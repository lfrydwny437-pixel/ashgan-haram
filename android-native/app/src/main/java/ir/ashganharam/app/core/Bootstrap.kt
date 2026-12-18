package ir.ashganharam.app.core

import ir.ashganharam.app.core.i18n.tr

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
        /** Whole-Iraq vector tiles, merged at build time from the <100 MB parts in app/mapdata. */
        const val MBTILES_ASSET = "map/iraq-v2.mbtiles"
        const val STYLE_ASSET = "map/style-iraq.json"
        const val CORRIDORS_ASSET = "map/arbaeen-corridors.geojson"
        private const val MAP_VERSION = 2
        fun mbtilesFile(c: Context) = File(c.filesDir, "maps/iraq-v$MAP_VERSION.mbtiles")
        fun styleFile(c: Context) = File(c.filesDir, "maps/style-v$MAP_VERSION-" + ir.ashganharam.app.core.i18n.I18n.lang.tag + ".json")

        /** Fills the style placeholders for the current UI language. */
        fun renderStyle(raw: String, mbtilesPath: String): String {
            val lang = ir.ashganharam.app.core.i18n.I18n.lang
            return raw.replace("__MBTILES_URL__", "mbtiles://$mbtilesPath")
                .replace("__CORRIDORS_URL__", "asset://$CORRIDORS_ASSET")
                .replace("__CORRIDOR_NAME_FIELD__", "name_" + lang.tag)
                .replace("__POLE_WORD__", ir.ashganharam.app.core.i18n.tr("عمود", "عمود", "Pole"))
        }

        /** Map pack status for Settings. */
        fun packInfo(c: Context): Pair<Boolean, Long> = mbtilesFile(c).let { it.exists() to it.length() }
    }

    // Weights add up to 1.0
    private val wMap = 0.55f; private val wStyle = 0.05f; private val wServices = 0.15f; private val wQuran = 0.20f; private val wDb = 0.05f

    suspend fun run(report: (Progress) -> Unit) = withContext(Dispatchers.IO) {
        var base = 0f
        report(Progress(0f, tr("در حال آماده‌سازی نقشهٔ آفلاین...", "جارٍ تجهيز الخريطة دون إنترنت...", "Preparing the offline map...")))
        copyMap { f -> report(Progress(base + wMap * f, tr("در حال آماده‌سازی نقشهٔ آفلاین...", "جارٍ تجهيز الخريطة دون إنترنت...", "Preparing the offline map..."))) }
        base += wMap

        report(Progress(base, tr("در حال آماده‌سازی سبک نقشه...", "جارٍ تجهيز نمط الخريطة...", "Preparing the map style...")))
        val style = renderStyle(context.assets.open(STYLE_ASSET).bufferedReader().use { it.readText() }, mbtilesFile(context).absolutePath)
        styleFile(context).writeText(style)
        // Old per-language/old-version styles are tiny; remove the stale ones.
        styleFile(context).parentFile?.listFiles()?.filter { it.name.startsWith("style-") && it.name != styleFile(context).name && !it.name.startsWith("style-v$MAP_VERSION-") }?.forEach { it.delete() }
        base += wStyle

        report(Progress(base, tr("در حال بارگذاری خدمات و مکان‌ها...", "جارٍ تحميل الخدمات والأماكن...", "Loading services and places...")))
        content.loadServices()
        base += wServices

        report(Progress(base, tr("در حال بررسی متن قرآن...", "جارٍ التحقق من نص القرآن...", "Checking the Quran text...")))
        content.loadQuran()
        base += wQuran

        report(Progress(base, tr("در حال آماده‌سازی پیام‌رسان آفلاین...", "جارٍ تجهيز المراسلة دون إنترنت...", "Preparing offline messaging...")))
        onDbReady()
        base += wDb
        report(Progress(1f, tr("آماده است", "جاهز", "Ready")))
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
