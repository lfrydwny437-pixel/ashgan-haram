package ir.ashganharam.app.core.mesh2

import kotlin.math.roundToInt

/**
 * BLE SOS beacon payload (roadmap §3.9): fits a legacy 31-byte advertisement as 16-bit-UUID service data.
 * Pure, unit-tested.
 *
 *   ver(1) · flags(1: bit0 SOS, bit1 has position, bit2 caravan-only) · sosShortId(4) · lat24(3) · lon24(3) · ageMin(1)
 *   = 13 bytes; with the AD headers (flags 3 + service data 4 + 13) = 20 bytes ≤ 31.
 *
 * lat/lon are packed to 24 bits each over the full globe (~1.2 m / ~2.4 m resolution at the equator) — enough to walk to.
 * The beacon is NOT signed (no room): the app marks it «unverified» and shows the verified mesh SOS when it arrives.
 */
object BeaconCodec {
    const val VERSION = 1
    /** 16-bit service UUID used only as a scan-filter key (not a registered SIG UUID); the payload carries its own version. */
    const val UUID16 = 0xA5A7
    const val SIZE = 13

    data class Beacon(val sos: Boolean, val sosShortId: Int, val lat: Double?, val lon: Double?, val ageMin: Int, val caravanOnly: Boolean = false,
        /** Caravan presence token (radar, feature 16): sosShortId carries the rotating token, no position. */
        val presence: Boolean = false)

    fun shortId(sosId: String): Int = (BloomFilter.hash64(sosId, 0x5A5L) ushr 32).toInt()

    fun encode(b: Beacon): ByteArray {
        val hasPos = b.lat != null && b.lon != null
        val flags = (if (b.sos) 1 else 0) or (if (hasPos) 2 else 0) or (if (b.caravanOnly) 4 else 0) or (if (b.presence) 8 else 0)
        val out = ByteArray(SIZE)
        out[0] = VERSION.toByte(); out[1] = flags.toByte()
        for (i in 0..3) out[2 + i] = (b.sosShortId ushr (24 - 8 * i)).toByte()
        val la = if (hasPos) pack(b.lat!!, 90.0) else 0
        val lo = if (hasPos) pack(b.lon!!, 180.0) else 0
        for (i in 0..2) { out[6 + i] = (la ushr (16 - 8 * i)).toByte(); out[9 + i] = (lo ushr (16 - 8 * i)).toByte() }
        out[12] = b.ageMin.coerceIn(0, 255).toByte()
        return out
    }

    fun decode(d: ByteArray?): Beacon? {
        if (d == null || d.size < SIZE || d[0].toInt() != VERSION) return null
        val flags = d[1].toInt() and 0xff
        var id = 0; for (i in 0..3) id = (id shl 8) or (d[2 + i].toInt() and 0xff)
        var la = 0; var lo = 0
        for (i in 0..2) { la = (la shl 8) or (d[6 + i].toInt() and 0xff); lo = (lo shl 8) or (d[9 + i].toInt() and 0xff) }
        val hasPos = flags and 2 != 0
        return Beacon(flags and 1 != 0, id, if (hasPos) unpack(la, 90.0) else null, if (hasPos) unpack(lo, 180.0) else null,
            d[12].toInt() and 0xff, flags and 4 != 0, flags and 8 != 0)
    }

    private const val MAX24 = (1 shl 24) - 1
    fun pack(v: Double, range: Double): Int = (((v.coerceIn(-range, range) + range) / (2 * range)) * MAX24).roundToInt().coerceIn(0, MAX24)
    fun unpack(v: Int, range: Double): Double = v.toDouble() / MAX24 * (2 * range) - range

    /** Rough distance from RSSI (log-distance model, n≈2.5 in a crowd, txPower −59 dBm at 1 m). Shown as a range only. */
    fun roughMetres(rssi: Int, txAt1m: Int = -59, n: Double = 2.5): Double = Math.pow(10.0, (txAt1m - rssi) / (10 * n)).coerceIn(0.5, 100.0)
}
