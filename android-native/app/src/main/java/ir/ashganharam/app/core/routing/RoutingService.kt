package ir.ashganharam.app.core.routing

import android.content.Context
import ir.ashganharam.app.core.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.nio.channels.FileChannel

sealed interface RouteOutcome {
    data class Ok(
        val points: List<DoubleArray>, val lengthM: Double, val walkMinutes: Int, val startSnapM: Double, val endSnapM: Double,
        val steps: List<RouteStep>, val corridorM: Double,
    ) : RouteOutcome
    data class Failed(val messageFa: String) : RouteOutcome
}

/** Memory-maps the bundled all-Iraq pedestrian graph from the APK (off the main thread) and answers route requests. */
class RoutingService(private val context: Context) {
    companion object { const val ASSET = "routing/ped-graph-v2.bin" }
    private val lock = Mutex()
    @Volatile private var graph: PedGraph? = null

    suspend fun graph(): PedGraph = lock.withLock {
        graph ?: withContext(Dispatchers.IO) {
            val afd = context.assets.openFd(ASSET)   // stored uncompressed (noCompress "bin"), so it can be mapped
            afd.use { fd ->
                FileInputStream(fd.fileDescriptor).use { fis ->
                    PedGraph.fromBuffer(fis.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length))
                }
            }
        }.also { graph = it }
    }

    suspend fun route(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): RouteOutcome = withContext(Dispatchers.Default) {
        val g = runCatching { graph() }.getOrElse { return@withContext RouteOutcome.Failed(tr("دادهٔ مسیریابی بارگذاری نشد.", "تعذّر تحميل بيانات المسارات.", "The routing data could not be loaded.")) }
        val a = g.nearest(fromLat, fromLon, 2500.0)
        val b = g.nearest(toLat, toLon, 2500.0)
        if (a < 0) return@withContext RouteOutcome.Failed(tr("نقطهٔ شروع از راه‌های شناخته‌شده دور است (بیش از ۲٫۵ کیلومتر). نقطهٔ دیگری انتخاب کنید.",
            "نقطة البداية بعيدة عن الطرق المعروفة (أكثر من ٢٫٥ كم). اختر نقطة أخرى.", "The start is more than 2.5 km from any known road or path. Choose another point."))
        if (b < 0) return@withContext RouteOutcome.Failed(tr("مقصد از راه‌های شناخته‌شده دور است.", "الوجهة بعيدة عن الطرق المعروفة.", "The destination is far from any known road or path."))
        val r = g.route(a, b) ?: return@withContext RouteOutcome.Failed(tr("بین این دو نقطه مسیر پیادهٔ متصلی در دادهٔ نقشه پیدا نشد.",
            "لم يُعثر على مسار مشي متصل بين النقطتين في بيانات الخريطة.", "No connected walking path between these points was found in the map data."))
        val pts = ArrayList<DoubleArray>(r.nodes.size + 2)
        val corr = BooleanArray(r.nodes.size + 2)
        pts += doubleArrayOf(fromLat, fromLon)
        r.nodes.forEachIndexed { i, n -> corr[pts.size] = r.edgeClass[i] == PedGraph.CLASS_CORRIDOR; pts += doubleArrayOf(g.lat(n), g.lon(n)) }
        pts += doubleArrayOf(toLat, toLon)
        val s1 = PedGraph.distanceM(fromLat, fromLon, g.lat(a), g.lon(a))
        val s2 = PedGraph.distanceM(toLat, toLon, g.lat(b), g.lon(b))
        val total = r.lengthM + s1 + s2
        var corrM = 0.0
        for (i in 1 until pts.size) if (corr[i]) corrM += PedGraph.distanceM(pts[i - 1][0], pts[i - 1][1], pts[i][0], pts[i][1])
        RouteOutcome.Ok(pts, total, kotlin.math.ceil(total / 75.0).toInt(), s1, s2, Directions.steps(pts, corr), corrM)
    }
}
