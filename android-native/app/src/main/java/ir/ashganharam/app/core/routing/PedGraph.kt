package ir.ashganharam.app.core.routing

import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.IntBuffer
import java.nio.channels.FileChannel
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Offline pedestrian graph built from OpenStreetMap ways (tools/build_iraq_graph.py). Pure Kotlin (no Android types),
 * unit-tested on the JVM.
 *
 * File format "AHRG", little-endian (v1: Karbala–Najaf only; v2: all of Iraq + Arbaeen corridor class):
 *   magic[4] "AHRG", u16 version, u16 reserved, i32 nodeCount N, i32 edgeCount E,
 *   i32 minLatE6, minLonE6, maxLatE6, maxLonE6,
 *   i32 latE6[N], i32 lonE6[N], i32 firstEdge[N+1], i32 target[E], i32 packed[E]
 *   packed = (class << 24) | lengthInDecimetres. Class selects a walking cost factor ([CLASS_FACTOR]); class 6 =
 *   Arbaeen pilgrim corridor (preferred).
 *
 * v2 is ~55 MB, so on the phone it is memory-mapped straight from the (uncompressed) APK asset: it never sits on the
 * Java heap. Per-query search state (~21 MB for all of Iraq) is allocated once and reused.
 */
class PedGraph(
    private val latB: IntBuffer,
    private val lonB: IntBuffer,
    private val firstB: IntBuffer,
    private val targetB: IntBuffer,
    private val packedB: IntBuffer,
) {
    constructor(latE6: IntArray, lonE6: IntArray, first: IntArray, target: IntArray, packed: IntArray) :
        this(IntBuffer.wrap(latE6), IntBuffer.wrap(lonE6), IntBuffer.wrap(first), IntBuffer.wrap(target), IntBuffer.wrap(packed))

    val nodeCount = latB.limit()
    val edgeCount = targetB.limit()

    fun lat(i: Int) = latB.get(i) / 1e6
    fun lon(i: Int) = lonB.get(i) / 1e6
    fun first(i: Int) = firstB.get(i)
    fun target(e: Int) = targetB.get(e)
    fun edgeClass(e: Int) = (packedB.get(e) ushr 24) and 7
    fun edgeLengthM(e: Int) = (packedB.get(e) and 0xFFFFFF) / 10.0

    // ---- uniform grid for nearest-node lookup (~2.2 km cells over all of Iraq: ~200k cells)
    private val cellDeg = 0.02
    private val minLat: Double
    private val minLon: Double
    private val cols: Int
    private val rows: Int
    private val cellStart: IntArray
    private val cellNodes: IntArray

    init {
        var mnLa = Int.MAX_VALUE; var mxLa = Int.MIN_VALUE; var mnLo = Int.MAX_VALUE; var mxLo = Int.MIN_VALUE
        for (i in 0 until nodeCount) {
            val a = latB.get(i); val o = lonB.get(i)
            if (a < mnLa) mnLa = a; if (a > mxLa) mxLa = a; if (o < mnLo) mnLo = o; if (o > mxLo) mxLo = o
        }
        minLat = mnLa / 1e6; minLon = mnLo / 1e6
        cols = ((mxLo / 1e6 - minLon) / cellDeg).toInt() + 1
        rows = ((mxLa / 1e6 - minLat) / cellDeg).toInt() + 1
        val counts = IntArray(cols * rows + 1)
        for (i in 0 until nodeCount) counts[cell(lat(i), lon(i)) + 1]++
        for (i in 1 until counts.size) counts[i] += counts[i - 1]
        cellStart = counts
        val fill = counts.copyOf()
        cellNodes = IntArray(nodeCount)
        for (i in 0 until nodeCount) cellNodes[fill[cell(lat(i), lon(i))]++] = i
    }

    private fun cell(la: Double, lo: Double): Int {
        val cx = ((lo - minLon) / cellDeg).toInt().coerceIn(0, cols - 1)
        val cy = ((la - minLat) / cellDeg).toInt().coerceIn(0, rows - 1)
        return cy * cols + cx
    }

    /** Nearest graph node within [maxRadiusM], or -1. */
    fun nearest(la: Double, lo: Double, maxRadiusM: Double = 1500.0): Int {
        val cx = ((lo - minLon) / cellDeg).toInt()
        val cy = ((la - minLat) / cellDeg).toInt()
        val cellM = cellDeg * 111_000 * cos(Math.toRadians(la)).coerceAtLeast(0.5)
        val ring = (maxRadiusM / cellM).toInt() + 1
        var best = -1
        var bestD = Double.MAX_VALUE
        for (r in 0..ring) {
            for (y in cy - r..cy + r) for (x in cx - r..cx + r) {
                if (maxOf(kotlin.math.abs(x - cx), kotlin.math.abs(y - cy)) != r) continue
                if (x < 0 || y < 0 || x >= cols || y >= rows) continue
                val c = y * cols + x
                for (k in cellStart[c] until cellStart[c + 1]) {
                    val n = cellNodes[k]
                    val d = distanceM(la, lo, lat(n), lon(n))
                    if (d < bestD) { bestD = d; best = n }
                }
            }
            if (best >= 0 && bestD < r * cellM) break
        }
        return if (bestD <= maxRadiusM) best else -1
    }

    // ---- reusable A* state (one query at a time)
    private var g: FloatArray? = null
    private var prev: IntArray? = null
    private var prevEdge: IntArray? = null
    private var stamp: IntArray? = null
    private var closedStamp: IntArray? = null
    private var gen = 0

    /** A* over the graph. Cost = length × class factor (≥ 1), so the straight-line heuristic stays admissible. */
    @Synchronized
    fun route(from: Int, to: Int, maxExpanded: Int = 3_000_000, penalty: ((Double, Double) -> Double)? = null): Route? {
        if (from < 0 || to < 0) return null
        if (from == to) return Route(intArrayOf(from), IntArray(1), 0.0)
        val n = nodeCount
        val g = g ?: FloatArray(n).also { g = it }
        val prev = prev ?: IntArray(n).also { prev = it }
        val prevEdge = prevEdge ?: IntArray(n).also { prevEdge = it }
        val stamp = stamp ?: IntArray(n).also { stamp = it }
        val closed = closedStamp ?: IntArray(n).also { closedStamp = it }
        gen++
        if (gen == Int.MAX_VALUE) { stamp.fill(0); closed.fill(0); gen = 1 }
        val heap = MinHeap(4096)
        val tLat = lat(to); val tLon = lon(to)
        stamp[from] = gen; g[from] = 0f; prev[from] = -1; prevEdge[from] = -1
        heap.push(from, distanceM(lat(from), lon(from), tLat, tLon))
        var expanded = 0
        var found = false
        while (heap.size > 0) {
            val u = heap.pop()
            if (closed[u] == gen) continue
            if (u == to) { found = true; break }
            closed[u] = gen
            if (++expanded > maxExpanded) return null
            val gu = g[u]
            for (e in first(u) until first(u + 1)) {
                val v = target(e)
                if (closed[v] == gen) continue
                val p = packedB.get(e)
                val pen = if (penalty == null) 1.0 else penalty(lat(v), lon(v)).coerceAtLeast(1.0)   // ≥ 1 keeps A* admissible
                val ng = gu + ((p and 0xFFFFFF) / 10.0 * CLASS_FACTOR[(p ushr 24) and 7] * pen).toFloat()
                if (stamp[v] != gen || ng < g[v]) {
                    stamp[v] = gen; g[v] = ng; prev[v] = u; prevEdge[v] = e
                    heap.push(v, ng + distanceM(lat(v), lon(v), tLat, tLon))
                }
            }
        }
        if (!found) return null
        val path = ArrayList<Int>(); val cls = ArrayList<Int>()
        var c = to
        while (c != -1) {
            path.add(c); cls.add(if (prevEdge[c] >= 0) edgeClass(prevEdge[c]) else 0)
            if (c == from) break
            c = prev[c]
        }
        if (path.last() != from) return null
        path.reverse(); cls.reverse()
        var length = 0.0
        for (i in 1 until path.size) length += distanceM(lat(path[i - 1]), lon(path[i - 1]), lat(path[i]), lon(path[i]))
        return Route(path.toIntArray(), cls.toIntArray(), length)
    }

    /** [edgeClass] of each node is the class of the edge that reached it (0 for the start). */
    class Route(val nodes: IntArray, val edgeClass: IntArray, val lengthM: Double) {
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
        const val CLASS_CORRIDOR = 6
        /** footway/pedestrian, steps, residential/service, tertiary, secondary/primary, trunk, Arbaeen corridor, - */
        val CLASS_FACTOR = doubleArrayOf(1.0, 1.15, 1.05, 1.1, 1.1, 1.15, 1.0, 1.3)

        fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6371008.8
            val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
            val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
            val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
            return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
        }

        /** Reads a graph from a little-endian buffer positioned at the magic (heap or memory-mapped). */
        fun fromBuffer(buf: ByteBuffer): PedGraph {
            val b = buf.slice().order(ByteOrder.LITTLE_ENDIAN)
            val magic = ByteArray(4).also { b.get(it) }
            require(String(magic, Charsets.US_ASCII) == "AHRG") { "not a routing graph" }
            val version = b.getShort(4).toInt()
            require(version == 1 || version == 2) { "unsupported graph version $version" }
            val n = b.getInt(8); val e = b.getInt(12)
            require(n in 1..8_000_000 && e in 0..30_000_000) { "bad graph size" }
            fun ints(offset: Int, count: Int): IntBuffer {
                val d = b.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                d.position(offset); d.limit(offset + count * 4)
                return d.slice().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
            }
            var off = 32
            val lat = ints(off, n); off += n * 4
            val lon = ints(off, n); off += n * 4
            val first = ints(off, n + 1); off += (n + 1) * 4
            val tgt = ints(off, e); off += e * 4
            val packed = ints(off, e)
            require(first.get(n) == e) { "corrupt graph" }
            return PedGraph(lat, lon, first, tgt, packed)
        }

        /** Maps [length] bytes of [file] starting at [offset] (an uncompressed APK asset, or a plain file). */
        fun map(file: File, offset: Long = 0, length: Long = file.length() - offset): PedGraph =
            RandomAccessFile(file, "r").use { raf ->
                fromBuffer(raf.channel.map(FileChannel.MapMode.READ_ONLY, offset, length))
            }

        fun read(input: InputStream): PedGraph = fromBuffer(ByteBuffer.wrap(input.readBytes()))
    }
}
