package ir.ashganharam.app.core.mesh2

/**
 * Compact advertisement header carried in the Nearby endpoint name (roadmap §3.2). Pure, unit-tested.
 *
 *   name = "AH2-" + fingerprint + "-" + base64url(header)        (v1.4/1.5 phones advertise "AH1-" + fingerprint)
 *   header = version(1) · flags(1: bit0 SOS open, bit1 relay station, bit2 mawkib, bit3 medic) · tier(1) · digest(8)
 *
 * 11 bytes → 15 characters; the whole name stays far below the ~130-byte budget. Older phones only compare names
 * (tie-break) and show them as a fallback label, so the new form is backward compatible.
 */
data class EndpointHeader(
    val version: Int,
    val sosOpen: Boolean,
    val role: Role,
    val tier: BatteryTier,
    val digest: ByteArray,
) {
    enum class Role(val bit: Int) { PILGRIM(0), RELAY(2), MAWKIB(4), MEDIC(8) }

    fun encode(): String {
        val flags = (if (sosOpen) 1 else 0) or role.bit
        val b = byteArrayOf(version.toByte(), flags.toByte(), tier.ordinal.toByte()) + digest.copyOf(8)
        return B64.encode(b, url = true)
    }

    override fun equals(other: Any?) = other is EndpointHeader && version == other.version && sosOpen == other.sosOpen &&
        role == other.role && tier == other.tier && digest.contentEquals(other.digest)
    override fun hashCode() = digest.contentHashCode() * 31 + version

    companion object {
        const val PREFIX_V2 = "AH2-"
        const val PREFIX_V1 = "AH1-"
        const val PROTOCOL = 2

        fun name(fingerprint: String, h: EndpointHeader) = PREFIX_V2 + fingerprint + "-" + h.encode()

        /** Stable identity of a phone from its endpoint name (fingerprint), independent of the changing header. */
        fun identity(name: String): String = when {
            name.startsWith(PREFIX_V2) -> name.removePrefix(PREFIX_V2).substringBefore('-')
            name.startsWith(PREFIX_V1) -> name.removePrefix(PREFIX_V1)
            else -> name
        }

        /** Protocol version of a neighbour: 2 for v1.6+, 1 for older Ashgan phones (JSON envelopes only). */
        fun protocolOf(name: String): Int = if (name.startsWith(PREFIX_V2)) (parse(name)?.version ?: 2) else 1

        fun parse(name: String): EndpointHeader? = runCatching {
            if (!name.startsWith(PREFIX_V2)) return null
            val b = B64.decode(name.substringAfterLast('-'))
            if (b.size < 11) return null
            val flags = b[1].toInt() and 0xff
            val role = when {
                flags and Role.MEDIC.bit != 0 -> Role.MEDIC
                flags and Role.MAWKIB.bit != 0 -> Role.MAWKIB
                flags and Role.RELAY.bit != 0 -> Role.RELAY
                else -> Role.PILGRIM
            }
            EndpointHeader(b[0].toInt() and 0xff, flags and 1 != 0, role,
                BatteryTier.entries.getOrElse(b[2].toInt()) { BatteryTier.B }, b.copyOfRange(3, 11))
        }.getOrNull()

        /**
         * Deterministic tie-break: only one side of a pair initiates. Compares stable identities so it does not flip
         * when a header changes. Against a v1 phone (which compares whole names, and "AH2-…" > "AH1-…") we initiate.
         */
        fun iInitiate(myName: String, peerName: String): Boolean {
            if (!peerName.startsWith(PREFIX_V2)) return myName > peerName
            return identity(myName) > identity(peerName)
        }
    }
}

/**
 * Selective connect and link budget (roadmap §3.2). Pure.
 * Score: SOS first, then a different inventory, then relay/mawkib phones, then a v1 phone (unknown inventory).
 * A phone whose digest equals ours (and has no SOS) is skipped unless we have not synced with it for 10 minutes
 * (so its "hello" — name and key — still arrives now and then).
 */
object ConnectPolicy {
    const val RESYNC_MS = 10L * 60 * 1000
    const val IDLE_ROTATE_MS = 45_000L

    fun maxLinks(tier: BatteryTier, relayStation: Boolean) = if (relayStation) 5 else when (tier) {
        BatteryTier.A -> 5; BatteryTier.B -> 3; BatteryTier.C -> 2; BatteryTier.D -> 1
    }

    fun score(peer: EndpointHeader?, myDigest: ByteArray): Int {
        if (peer == null) return 30                      // v1 phone: we cannot tell, so moderately worth it
        var s = 0
        if (peer.sosOpen) s += 1000
        if (!peer.digest.contentEquals(myDigest)) s += 100
        if (peer.role == EndpointHeader.Role.RELAY || peer.role == EndpointHeader.Role.MAWKIB) s += 20
        if (peer.tier == BatteryTier.A) s += 5
        return s
    }

    fun shouldConnect(peer: EndpointHeader?, myDigest: ByteArray, mySosOpen: Boolean, lastSyncMs: Long?, now: Long,
                      linksInUse: Int, maxLinks: Int): Boolean {
        val urgent = mySosOpen || peer?.sosOpen == true
        if (linksInUse >= maxLinks && !urgent) return false
        if (peer != null && !urgent && peer.digest.contentEquals(myDigest) && lastSyncMs != null && now - lastSyncMs < RESYNC_MS) return false
        return true
    }

    /**
     * Rotation: when the link budget is full and better candidates wait, the link idle the longest (beyond
     * [IDLE_ROTATE_MS]) is closed so a fresh neighbour can be met. In a moving crowd, many short contacts spread
     * messages faster than a few long ones.
     */
    fun linkToRotate(idleMsByLink: Map<String, Long>, linksInUse: Int, maxLinks: Int, waitingCandidates: Int, protectedLinks: Set<String>): String? {
        if (waitingCandidates <= 0 || linksInUse < maxLinks) return null
        return idleMsByLink.filter { it.key !in protectedLinks && it.value >= IDLE_ROTATE_MS }.maxByOrNull { it.value }?.key
    }
}
