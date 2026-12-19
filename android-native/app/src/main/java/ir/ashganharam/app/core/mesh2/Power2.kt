package ir.ashganharam.app.core.mesh2

/**
 * Battery tiers (roadmap §3.12). Pure, unit-tested.
 *   A relay   — charging or > 60 %, or relay-station mode: continuous advertise/discover, 5 links, P4 and bulk windows
 *   B normal  — 20–60 %: adaptive duty cycle, 3 links, P4 only for my own caravan
 *   C saver   — < 20 % (or the low-power switch): rendezvous windows, low-power advertising, only P0–P2
 *   D survive — < 8 %: Nearby off; only the BLE beacon (low power) and low-power scanning; SOS still goes out
 */
enum class BatteryTier {
    A, B, C, D;

    val allowsBulk get() = this == A
    fun allows(p: Prio, ownCaravan: Boolean = false): Boolean = when (this) {
        A -> true
        B -> p != Prio.P4 || ownCaravan
        C -> p.ordinal <= Prio.P2.ordinal
        D -> p == Prio.P0
    }
    val nearbyOn get() = this != D

    companion object {
        const val A_ABOVE = 60
        const val C_BELOW = 20
        const val D_BELOW = 8

        /** [lowPowerSwitch] = the existing low-power mode decided by MeshPower (manual or automatic). */
        fun of(pct: Int?, charging: Boolean, relayStation: Boolean, lowPowerSwitch: Boolean = false): BatteryTier = when {
            relayStation && (charging || (pct ?: 100) >= C_BELOW) -> A
            charging -> A
            pct == null -> if (lowPowerSwitch) C else B
            pct < D_BELOW -> D
            pct < C_BELOW || lowPowerSwitch -> C
            pct > A_ABOVE -> A
            else -> B
        }
    }
}

/**
 * Adaptive duty cycling and GPS-time rendezvous windows (roadmap §3.8). Pure, unit-tested.
 *
 * Phones that only search part of the time still find each other because they all search in the SAME window:
 * seconds 0–10 of every minute (or of every 2nd/3rd minute when saving harder). The shared clock is GPS time:
 * [clockOffsetMs] = Location.getTime − System.currentTimeMillis at the last fix, so two phones with wrong clocks agree.
 */
object DutyCycle {
    const val WINDOW_MS = 10_000L
    const val MINUTE = 60_000L

    data class Plan(val continuous: Boolean, val periodMs: Long, val windowMs: Long) {
        val duty get() = if (continuous) 1.0 else windowMs.toDouble() / periodMs
    }

    /**
     * @param moving walking (accelerometer): many new neighbours, search more
     * @param newPeers5Min new neighbours met in the last 5 minutes
     */
    fun plan(tier: BatteryTier, moving: Boolean, newPeers5Min: Int, sosOpen: Boolean, critical: Boolean = false): Plan = when {
        sosOpen -> Plan(true, 0, 0)
        tier == BatteryTier.A -> Plan(true, 0, 0)
        tier == BatteryTier.B -> when {
            moving || newPeers5Min >= 3 -> Plan(true, 0, 0)
            newPeers5Min >= 1 -> Plan(false, MINUTE, 30_000)
            else -> Plan(false, MINUTE, 20_000)
        }
        tier == BatteryTier.C -> if (critical) Plan(false, 3 * MINUTE, WINDOW_MS) else if (moving) Plan(false, MINUTE, WINDOW_MS) else Plan(false, 2 * MINUTE, WINDOW_MS)
        else -> Plan(false, 5 * MINUTE, WINDOW_MS)   // D: only the BLE scan follows this
    }

    /** Shared time (GPS-corrected). */
    fun sharedNow(localNow: Long, clockOffsetMs: Long) = localNow + clockOffsetMs

    /** Is the shared clock inside a search window right now? Windows start at the top of the minute. */
    fun inWindow(plan: Plan, shared: Long): Boolean = plan.continuous || Math.floorMod(shared, plan.periodMs) < plan.windowMs

    /** Milliseconds until the next state change (window opens or closes). */
    fun msToNextChange(plan: Plan, shared: Long): Long {
        if (plan.continuous) return Long.MAX_VALUE
        val pos = Math.floorMod(shared, plan.periodMs)
        return if (pos < plan.windowMs) plan.windowMs - pos else plan.periodMs - pos
    }

    /** Accept a GPS clock offset only when it is plausible (GPS fix younger than 2 min). */
    fun gpsOffset(fixTimeMs: Long, fixElapsedAgeMs: Long, localNow: Long): Long? {
        if (fixElapsedAgeMs !in 0..120_000) return null
        val off = fixTimeMs + fixElapsedAgeMs - localNow
        return if (kotlin.math.abs(off) < 24L * 3600_000) off else null
    }
}

/** Motion from accelerometer magnitudes (m/s²): walking shows a clear variance around g. Pure. */
object Motion {
    fun isMoving(magnitudes: List<Float>): Boolean {
        if (magnitudes.size < 10) return false
        val mean = magnitudes.average()
        val variance = magnitudes.sumOf { (it - mean) * (it - mean) } / magnitudes.size
        return variance > 0.6   // ~0.77 m/s² std-dev; standing still with a phone in hand stays well under 0.3
    }
}

/** Mesh watchdog (roadmap §3.11): restart Nearby when the loop stayed silent too long. Pure. */
object Watchdog {
    const val SILENT_MS = 5L * 60 * 1000
    const val MIN_GAP_MS = 5L * 60 * 1000
    fun shouldRestart(running: Boolean, lastEventMs: Long, lastRestartMs: Long, now: Long): Boolean =
        running && now - lastEventMs > SILENT_MS && now - lastRestartMs > MIN_GAP_MS
}
