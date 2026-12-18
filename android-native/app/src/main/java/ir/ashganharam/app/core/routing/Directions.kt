package ir.ashganharam.app.core.routing

import kotlin.math.abs

/** A manoeuvre of a walking route. The text is built by the UI in the current language from [type]. */
data class RouteStep(
    val type: StepType,
    /** Index into the route polyline where the manoeuvre happens. */
    val pointIndex: Int,
    /** Walking distance of the leg that follows this manoeuvre, in metres. */
    val distanceM: Double,
    /** Initial compass bearing of that leg (0..360). */
    val bearingDeg: Double,
    /** True when the leg follows an Arbaeen pilgrim corridor. */
    val corridor: Boolean,
)

enum class StepType { DEPART, CONTINUE, SLIGHT_LEFT, LEFT, SHARP_LEFT, SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, U_TURN, ENTER_CORRIDOR, ARRIVE }

/**
 * Turn-by-turn steps from a polyline. Pure and deterministic (unit-tested). The graph has no street names, so steps
 * are "turn left, then walk 300 m north", plus a note when the route joins an Arbaeen pilgrim corridor.
 */
object Directions {
    /** [pts] = [lat, lon] pairs; [corridor] optional per-point flag (point reached via a corridor edge). */
    fun steps(pts: List<DoubleArray>, corridor: BooleanArray? = null): List<RouteStep> {
        if (pts.size < 2) return listOf(RouteStep(StepType.ARRIVE, 0, 0.0, 0.0, false))
        // drop zero-length segments
        val idx = ArrayList<Int>()
        idx.add(0)
        for (i in 1 until pts.size) if (PedGraph.distanceM(pts[idx.last()][0], pts[idx.last()][1], pts[i][0], pts[i][1]) > 0.5) idx.add(i)
        if (idx.size < 2) return listOf(RouteStep(StepType.ARRIVE, pts.size - 1, 0.0, 0.0, false))
        fun seg(k: Int) = bearing(pts[idx[k]], pts[idx[k + 1]])
        fun len(k: Int) = PedGraph.distanceM(pts[idx[k]][0], pts[idx[k]][1], pts[idx[k + 1]][0], pts[idx[k + 1]][1])
        fun corr(k: Int) = corridor?.getOrNull(idx[k + 1]) == true

        val out = ArrayList<RouteStep>()
        var legStart = 0
        var legType = StepType.DEPART
        var legLen = len(0)
        var legBearing = seg(0)
        var legCorr = corr(0)
        // A bend is accumulated over short segments so a curving road is not a "turn".
        var k = 1
        while (k < idx.size - 1) {
            val turn = norm(seg(k) - seg(k - 1))
            val c = corr(k)
            val type = classify(turn)
            val enteringCorridor = c && !legCorr
            if (type != StepType.CONTINUE && (len(k - 1) > 8 || abs(turn) > 60) || enteringCorridor) {
                out += RouteStep(legType, idx[legStart], legLen, legBearing, legCorr)
                legStart = k
                legType = if (enteringCorridor && type == StepType.CONTINUE) StepType.ENTER_CORRIDOR else type
                legLen = 0.0; legBearing = seg(k); legCorr = c
            }
            legLen += len(k)
            if (c) legCorr = true
            k++
        }
        out += RouteStep(legType, idx[legStart], legLen, legBearing, legCorr)
        out += RouteStep(StepType.ARRIVE, pts.size - 1, 0.0, 0.0, false)
        return merge(out)
    }

    /** Merges consecutive CONTINUE legs and very short legs (< 12 m) into their neighbours. */
    private fun merge(s: List<RouteStep>): List<RouteStep> {
        val out = ArrayList<RouteStep>()
        for (st in s) {
            val last = out.lastOrNull()
            if (last != null && st.type == StepType.CONTINUE && last.type != StepType.ARRIVE) {
                out[out.lastIndex] = last.copy(distanceM = last.distanceM + st.distanceM, corridor = last.corridor || st.corridor)
            } else out += st
        }
        return out
    }

    fun classify(turnDeg: Double): StepType {
        val a = abs(turnDeg)
        val right = turnDeg > 0
        return when {
            a < 30 -> StepType.CONTINUE
            a < 60 -> if (right) StepType.SLIGHT_RIGHT else StepType.SLIGHT_LEFT
            a < 135 -> if (right) StepType.RIGHT else StepType.LEFT
            a < 165 -> if (right) StepType.SHARP_RIGHT else StepType.SHARP_LEFT
            else -> StepType.U_TURN
        }
    }

    /** Normalises an angle difference to -180..180 (positive = clockwise = right). */
    fun norm(d: Double): Double { var x = d % 360; if (x > 180) x -= 360; if (x < -180) x += 360; return x }

    fun bearing(a: DoubleArray, b: DoubleArray): Double {
        val p1 = Math.toRadians(a[0]); val p2 = Math.toRadians(b[0]); val dl = Math.toRadians(b[1] - a[1])
        val y = kotlin.math.sin(dl) * kotlin.math.cos(p2)
        val x = kotlin.math.cos(p1) * kotlin.math.sin(p2) - kotlin.math.sin(p1) * kotlin.math.cos(p2) * kotlin.math.cos(dl)
        return (Math.toDegrees(kotlin.math.atan2(y, x)) + 360) % 360
    }
}

/** Where the walker is along the route ("follow me" navigation). Pure; unit-tested. */
data class NavProgress(
    val nearestPoint: Int,
    val offRouteM: Double,
    val stepIndex: Int,
    val toNextStepM: Double,
    val remainingM: Double,
) {
    val offRoute get() = offRouteM > OFF_ROUTE_M
    val arrived get() = remainingM < ARRIVED_M

    companion object {
        const val OFF_ROUTE_M = 60.0
        const val ARRIVED_M = 25.0

        fun of(pts: List<DoubleArray>, steps: List<RouteStep>, la: Double, lo: Double): NavProgress {
            // nearest segment by local projection
            var best = Double.MAX_VALUE; var bi = 0; var bt = 0.0
            val k = kotlin.math.cos(Math.toRadians(la)) * 111320.0
            for (i in 0 until pts.size - 1) {
                val ax = pts[i][1] * k; val ay = pts[i][0] * 110540.0; val bx = pts[i + 1][1] * k; val by = pts[i + 1][0] * 110540.0
                val px = lo * k; val py = la * 110540.0
                val dx = bx - ax; val dy = by - ay; val l2 = dx * dx + dy * dy
                val t = if (l2 == 0.0) 0.0 else (((px - ax) * dx + (py - ay) * dy) / l2).coerceIn(0.0, 1.0)
                val ex = ax + t * dx - px; val ey = ay + t * dy - py
                val d = kotlin.math.sqrt(ex * ex + ey * ey)
                if (d < best) { best = d; bi = i; bt = t }
            }
            if (pts.size == 1) best = PedGraph.distanceM(la, lo, pts[0][0], pts[0][1])
            // remaining distance from the projected point
            var rem = 0.0
            if (pts.size > 1) {
                val segLen = PedGraph.distanceM(pts[bi][0], pts[bi][1], pts[bi + 1][0], pts[bi + 1][1])
                rem = segLen * (1 - bt)
                for (i in bi + 1 until pts.size - 1) rem += PedGraph.distanceM(pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1])
            }
            // next manoeuvre = first step whose point is after our segment
            val si = steps.indexOfFirst { it.pointIndex > bi }.let { if (it < 0) steps.lastIndex else it }
            var toNext = 0.0
            if (pts.size > 1 && si >= 0) {
                val target = steps[si].pointIndex
                val segLen = PedGraph.distanceM(pts[bi][0], pts[bi][1], pts[bi + 1][0], pts[bi + 1][1])
                toNext = segLen * (1 - bt)
                for (i in bi + 1 until minOf(target, pts.size - 1)) toNext += PedGraph.distanceM(pts[i][0], pts[i][1], pts[i + 1][0], pts[i + 1][1])
            }
            return NavProgress(bi, best, si, toNext, rem)
        }
    }
}
