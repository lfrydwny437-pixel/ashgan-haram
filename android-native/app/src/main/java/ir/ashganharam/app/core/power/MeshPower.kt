package ir.ashganharam.app.core.power

/**
 * Low-power mesh mode. Pure policy, unit-tested (MeshPowerTest).
 *
 *  - Normal: advertising + continuous discovery (as before).
 *  - Low power: low-power (BLE) advertising and discovery DUTY-CYCLED: discovery runs a short window, then pauses.
 *    Existing connections stay up, so messages keep flowing to phones already connected; only finding NEW phones is
 *    slower. Below 10 % battery the pauses get longer.
 *  - Turned on by the user (Settings) or automatically when the battery is under [AUTO_BELOW_PCT] % and not charging.
 *    Auto mode leaves only at [AUTO_EXIT_PCT] % (hysteresis), so it does not flap around 20 %.
 *  - SOS ALWAYS overrides: while a help request of mine is open, or an open request from others is nearby/active,
 *    the mesh runs at full power whatever the setting or the battery.
 */
object MeshPower {
    const val AUTO_BELOW_PCT = 20
    const val AUTO_EXIT_PCT = 25
    const val CRITICAL_PCT = 10

    enum class Reason { NORMAL, MANUAL, BATTERY, SOS_OVERRIDE }

    data class Mode(
        val lowPower: Boolean,
        val reason: Reason,
        /** Discovery window length; 0 = discovery runs continuously. */
        val discoveryOnMs: Long,
        /** Pause between discovery windows; 0 = no pause. */
        val discoveryOffMs: Long,
    ) {
        val dutyCycled get() = discoveryOffMs > 0
        /** Fraction of time discovery is on (1.0 = always). */
        val duty: Double get() = if (!dutyCycled) 1.0 else discoveryOnMs.toDouble() / (discoveryOnMs + discoveryOffMs)
    }

    val NORMAL = Mode(false, Reason.NORMAL, 0, 0)

    /**
     * @param manual the user's switch in Settings
     * @param auto automatic low-power below 20 % (Settings, default on)
     * @param batteryPct 0..100, null when unknown
     * @param wasLowForBattery the previous decision was BATTERY (for the hysteresis)
     * @param sosActive an open SOS that this phone must carry at full power
     */
    fun decide(manual: Boolean, auto: Boolean, batteryPct: Int?, charging: Boolean, sosActive: Boolean, wasLowForBattery: Boolean = false): Mode {
        val batteryLow = auto && !charging && batteryPct != null &&
            (batteryPct < AUTO_BELOW_PCT || (wasLowForBattery && batteryPct < AUTO_EXIT_PCT))
        if (sosActive) return if (manual || batteryLow) Mode(false, Reason.SOS_OVERRIDE, 0, 0) else NORMAL
        if (!manual && !batteryLow) return NORMAL
        val critical = batteryPct != null && !charging && batteryPct < CRITICAL_PCT
        val reason = if (manual) Reason.MANUAL else Reason.BATTERY
        return if (critical) Mode(true, reason, 15_000, 165_000) else Mode(true, reason, 20_000, 100_000)
    }
}
