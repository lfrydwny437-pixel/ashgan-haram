package ir.ashganharam.app.core.routing

import java.io.DataInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offline pedestrian graph for Karbala–Najaf built from OpenStreetMap ways (tools/build_ped_graph.py).
 * Pure Kotlin (no Android types) so it is unit-tested on the JVM.
 *
 * File format "AHRG" v1, little-endian:
 *   magic[4] "AHRG", u16 version, u16 reserved, i32 nodeCount N, i32 edgeCount E,
 *   i32 minLatE6, minLonE6, maxLatE6, maxLonE6,
 *   i32 latE6[N], i32 lonE6[N], i32 firstEdge[N+1], i32 target[E], i32 packed[E]
 *   packed = (class << 24) | lengthInDecimetres. Class selects a walking cost factor (see [CLASS_FACTOR]).
 */
class PedGraph(
    val latE6: IntArray,
    val lonE6: IntArray,
    val first: IntArray,
    val target: IntArray,
    val packed: IntArray,
) {
    val nodeCount get() = latE6.size
    val edgeCount get() = target.size

    // Uniform grid over the nodes for nearest-node lookup (~550 m cells).
    private val cellDeg = 0.005
    private val minLat: Double = (latE6.minOrNull() ?: 0) / 1e6
    private val minLon: Double = (lonE6.minOrNull() ?: 0) / 1e6
    private val cols: Int
    private val rows: Int
    private val cellStart: IntArray
    private val cellNodes: IntArray

    init {
        val maxLat = (latE6.maxOrNull() ?: 0) / 1e6
        val maxLon = (lonE6.maxOrNull() ?: 0) / 1e6
        cols = ((maxLon - minLon) / cellDeg).toInt() + 1
        rows = ((maxLat - minLat) / cellDeg).toInt() + 1
        val counts = IntArray(cols * rows + 1)
        val cellOf = IntArray(nodeCount)
        for (i in 0 until nodeCount) {
            val c = cell(latE6[i] / 1e6, lonE6[i] / 1e6)
            cellOf[i] = c; counts[c + 1]++
        }
        for (i in 1 until counts.size) counts[i] += counts[i - 1]
        cellStart = counts.copyOf()
        val fill = counts.copyOf()
        cellNodes = IntArray(nodeCount)
        for (i in 0 until nodeCount) cellNodes[fill[cellOf[i]]++] = i
    }

    private fun cell(lat: Double, lon: Double): Int {
        val cx = ((lon - minLon) / cellDeg).toInt().coerceIn(0, cols - 1)
        val cy = ((lat - minLat) / cellDeg).toInt().coerceIn(0, rows - 1)
        return cy * cols + cx
    }

    fun lat(i: Int) = latE6[i] / 1e6
    fun lon(i: Int) = lonE6[i] / 1e6

    /** Nearest graph node within [maxRadiusM], or -1. */
    fun nearest(lat: Double, lon: Double, maxRadiusM: Double = 1500.0): Int {
        val cx = ((lon - minLon) / cellDeg).toInt()
        val cy = ((lat - minLat) / cellDeg).toInt()
        val ring = (maxRadiusM / 450.0).toInt() + 1
        var best = -1
        var bestD = Double.MAX_VALUE
        for (r in 0..ring) {
            for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
                if (maxOf(kotlin.math.abs(x - cx), kotlin.math.abs(y - cy)) != r) continue
                if (x < 0 || y < 0 || x >= cols || y >= rows) continue
                val c = y * cols + x
                for (k in cellStart[c] until cellStart[c + 1]) {
                    val n = cellNodes[k]
                    val d = distanceM(lat, lon, lat(n), lon(n))
                    if (d < bestD) { bestD = d; best = n }
                }
            }
            // Once something is found, one more ring guarantees the true nearest.
            if (best >= 0 && bestD < (r) * 450.0) break
        }
        return if (bestD <= maxRadiusM) best else -1
    }

    /** A* over the graph. Cost = length × class factor (≥ 1), so the straight-line heuristic stays admissible. */
    fun route(from: Int, to: Int, maxExpanded: Int = 400_000): Route? {
        if (from < 0 || to < 0) return null
        if (from == to) return Route(intArrayOf(from), 0.0)
        val n = nodeCount
        val g = DoubleArray(n) { Double.MAX_VALUE }
        val prev = IntArray(n) { -1 }
        val closed = BooleanArray(n)
        val heap = MinHeap(1024)
        val tLat = lat(to); val tLon = lon(to)
        g[from] = 0.0
        heap.push(from, distanceM(lat(from), lon(from), tLat, tLon))
        var expanded = 0
        while (heap.size > 0) {
            val u = heap.pop()
            if (closed[u]) continue
            if (u == to) break
            closed[u] = true
            if (++expanded > maxExpanded) return null
            for (e in first[u] until first[u + 1]) {
                val v = target[e]
                if (closed[v]) continue
                val p = packed[e]
                val len = (p and 0xFFFFFF) / 10.0
                val ng = g[u] + len * CLASS_FACTOR[(p ushr 24) and 7]
                if (ng < g[v]) {
                    g[v] = ng; prev[v] = u
                    heap.push(v, ng + distanceM(lat(v), lon(v), tLat, tLon))
                }
            }
        }
        if (prev[to] == -1) return null
        val path = ArrayList<Int>()
        var c = to
        while (c != -1) { path.add(c); if (c == from) break; c = prev[c] }
        if (path.last() != from) return null
        path.reverse()
        var length = 0.0
        for (i in 1 until path.size) length += distanceM(lat(path[i - 1]), lon(path[i - 1]), lat(path[i]), lon(path[i]))
        return Route(path.toIntArray(), length)
    }

    data class Route(val nodes: IntArray, val lengthM: Double) {
        /** Walking time at a pilgrim's pace (4.5 km/h), in minutes. */
        val walkMinutes: Int get() = kotlin.math.ceil(lengthM / (4500.0 / 60.0)).toInt()
    }

    private class MinHeap(cap: Int) {
        private var ids = IntArray(cap)
        private var keys = DoubleArray(cap)
        var size = 0; private set
        fun push(id: Int, key: Double) {
            if (size == ids.size) { ids = ids.copyOf(size * 2); keys = keys.copyOf(size * 2) }
            var i = size++
            while (i > 0) {
                val p = (i - 1) / 2
                if (keys[p] <= key) break
                ids[i] = ids[p]; keys[i] = keys[p]; i = p
            }
            ids[i] = id; keys[i] = key
        }
        fun pop(): Int {
            val top = ids[0]
            size--
            if (size > 0) {
                val id = ids[size]; val key = keys[size]
                var i = 0
                while (true) {
                    var c = 2 * i + 1
                    if (c >= size) break
                    if (c + 1 < size && keys[c + 1] < keys[c]) c++
                    if (keys[c] >= key) break
                    ids[i] = ids[c]; keys[i] = keys[c]; i = c
                }
                ids[i] = id; keys[i] = key
            }
            return top
        }
    }

    companion object {
        /** footway/pedestrian, steps, residential/service, tertiary/track, secondary/primary, trunk, -, - */
        val CLASS_FACTOR = doubleArrayOf(1.0, 1.15, 1.05, 1.1, 1.1, 1.15, 1.2, 1.3)

        fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371008.8
            val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
            val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
            val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
            return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
        }

        fun read(input: InputStream): PedGraph {
            val din = DataInputStream(input.buffered(1 shl 16))
            val head = ByteArray(32)
            din.readFully(head)
            val hb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            val magic = String(head, 0, 4, Charsets.US_ASCII)
            require(magic == "AHRG") { "not a routing graph" }
            val version = hb.getShort(4).toInt()
            require(version == 1) { "unsupported graph version $version" }
            val n = hb.getInt(8); val e = hb.getInt(12)
            require(n in 1..5_000_000 && e in 0..20_000_000) { "bad graph size" }
            fun ints(count: Int): IntArray {
                val out = IntArray(count)
                val buf = ByteArray(64 * 1024)
                var done = 0
                while (done < count) {
                    val take = minOf(buf.size / 4, count - done)
                    din.readFully(buf, 0, take * 4)
                    ByteBuffer.wrap(buf, 0, take * 4).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(out, done, take)
                    done += take
                }
                return out
            }
            val lat = ints(n); val lon = ints(n); val first = ints(n + 1); val tgt = ints(e); val packed = ints(e)
            require(first[n] == e) { "corrupt graph" }
            return PedGraph(lat, lon, first, tgt, packed)
        }
    }
}
