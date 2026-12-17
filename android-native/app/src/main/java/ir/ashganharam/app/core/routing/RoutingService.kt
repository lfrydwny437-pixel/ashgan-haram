package ir.ashganharam.app.core.routing

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface RouteOutcome {
    data class Ok(val points: List<DoubleArray>, val lengthM: Double, val walkMinutes: Int, val startSnapM: Double, val endSnapM: Double) : RouteOutcome
    data class Failed(val messageFa: String) : RouteOutcome
}

/** Loads the bundled pedestrian graph lazily (off the main thread) and answers route requests. */
class RoutingService(private val context: Context) {
    private val lock = Mutex()
    @Volatile private var graph: PedGraph? = null

    suspend fun graph(): PedGraph = lock.withLock {
        graph ?: withContext(Dispatchers.IO) {
            context.assets.open("routing/ped-graph-v1.bin").use { PedGraph.read(it) }
        }.also { graph = it }
    }

    suspend fun route(fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): RouteOutcome = withContext(Dispatchers.Default) {
        val g = runCatching { graph() }.getOrElse { return@withContext RouteOutcome.Failed("دادهٔ مسیریابی بارگذاری نشد.") }
        val a = g.nearest(fromLat, fromLon, 2000.0)
        val b = g.nearest(toLat, toLon, 2000.0)
        if (a < 0) return@withContext RouteOutcome.Failed("نقطهٔ شروع از مسیرهای پیادهٔ شناخته‌شده دور است (بیش از ۲ کیلومتر). روی نقشه نقطهٔ دیگری انتخاب کنید.")
        if (b < 0) return@withContext RouteOutcome.Failed("مقصد از مسیرهای پیادهٔ شناخته‌شده دور است.")
        val r = g.route(a, b, 2_500_000) ?: return@withContext RouteOutcome.Failed("بین این دو نقطه مسیر پیادهٔ متصلی در دادهٔ نقشه پیدا نشد.")
        val pts = ArrayList<DoubleArray>(r.nodes.size + 2)
        pts += doubleArrayOf(fromLat, fromLon)
        r.nodes.forEach { pts += doubleArrayOf(g.lat(it), g.lon(it)) }
        pts += doubleArrayOf(toLat, toLon)
        val s1 = PedGraph.distanceM(fromLat, fromLon, g.lat(a), g.lon(a))
        val s2 = PedGraph.distanceM(toLat, toLon, g.lat(b), g.lon(b))
        val total = r.lengthM + s1 + s2
        RouteOutcome.Ok(pts, total, kotlin.math.ceil(total / 75.0).toInt(), s1, s2)
    }
}
