package ir.ashganharam.app.core.media

import ir.ashganharam.app.core.caravan.CaravanCrypto
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Chat media (photos and voice) over the offline mesh. Pure logic, unit-tested (MediaTest).
 *
 * Wire format — why not Nearby FILE/STREAM payloads: those go to ONE directly connected phone and cannot be stored,
 * forwarded or resumed by relays. Media here is split into small signed envelopes ("media-chunk"), so it uses the
 * same store-and-forward path as text: every chunk is queued, relayed hop by hop, de-duplicated by message id and
 * resumed automatically (a phone that reconnects receives only the chunks it is still missing; duplicates are
 * dropped by the seen-id table). The small thumbnail travels inside the chat message itself, so it shows first.
 *
 *  chat / caravan message  → {..., "m": MediaMeta}       (caravan: inside the AES-GCM plaintext)
 *  media-chunk             → {"mid","i","n","d":base64, ["gid","ep"]}  (caravan: d = AES-GCM(groupKey, chunk, aad))
 */
enum class MediaKind(val wire: String) {
    PHOTO("p"), VOICE("v"),
    /** v1.20: any small file in a private chat (documents, music); music = a file whose mime is audio/(star). */
    FILE("f");
    companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } }
}

data class MediaMeta(
    val id: String,              // media id (random, 32 hex)
    val kind: MediaKind,
    val mime: String,            // image/webp | audio/mp4
    val size: Int,               // bytes of the full file (plaintext)
    val chunks: Int,
    val sha256: String,          // of the full plaintext file
    val thumbB64: String? = null,// photo: small WebP preview (≤ ~6 KB)
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Int = 0,     // voice
    val wave: String? = null,    // voice: 48 amplitude bars, base64 bytes 0..255
    val fileName: String? = null,// file: the original name (cleaned, ≤ 60 chars)
) {
    fun toJson(): JSONObject = JSONObject().put("id", id).put("k", kind.wire).put("mt", mime).put("sz", size).put("n", chunks)
        .put("h", sha256).apply {
            thumbB64?.let { put("th", it) }
            if (width > 0) put("w", width); if (height > 0) put("hh", height)
            if (durationMs > 0) put("du", durationMs); wave?.let { put("wv", it) }; fileName?.let { put("fn", it) }
        }

    companion object {
        private val HEX = Regex("^[0-9a-f]{32,64}$")
        private val B64 = Regex("^[A-Za-z0-9+/=]+$")

        /** Strict parse with the size limits; null when anything is out of bounds. */
        fun parse(o: JSONObject?): MediaMeta? = runCatching {
            if (o == null) return null
            val kind = MediaKind.of(o.optString("k")) ?: return null
            val m = MediaMeta(
                o.getString("id"), kind, o.optString("mt").take(40), o.getInt("sz"), o.getInt("n"), o.getString("h").lowercase(),
                o.optString("th").takeIf { it.isNotEmpty() }, o.optInt("w"), o.optInt("hh"), o.optInt("du"), o.optString("wv").takeIf { it.isNotEmpty() },
                MediaFiles.cleanName(o.optString("fn")).takeIf { kind == MediaKind.FILE && it.isNotEmpty() },
            )
            if (!HEX.matches(m.id) || !Regex("^[0-9a-f]{64}$").matches(m.sha256)) return null
            if (m.size !in 1..MediaPolicy.maxBytes(kind) || m.chunks != MediaChunker.count(m.size)) return null
            if (m.thumbB64 != null && (m.thumbB64.length > MediaPolicy.MAX_THUMB_B64 || !B64.matches(m.thumbB64))) return null
            if (m.wave != null && (m.wave.length > 200 || !B64.matches(m.wave))) return null
            if (kind == MediaKind.VOICE && m.durationMs !in 1..MediaPolicy.MAX_VOICE_MS + 2000) return null
            if (kind == MediaKind.FILE) { if (!MediaFiles.validMime(m.mime) || m.fileName == null) return null }
            else if (m.mime !in setOf("image/webp", "image/jpeg", "audio/mp4", "audio/aac", "audio/ogg")) return null
            m
        }.getOrNull()
    }
}

object MediaPolicy {
    const val MAX_PHOTO_BYTES = 220 * 1024        // target ~150 KB; hard cap
    const val MAX_VOICE_BYTES = 320 * 1024        // 2 min at ~16 kb/s ≈ 240 KB
    /** Longest voice note ACCEPTED from the network (v1.3–v1.4 phones could record 2 minutes). */
    const val MAX_VOICE_MS = 120_000
    /** Longest voice note this version RECORDS (≈ 120 KB at 16 kb/s, about 10 mesh chunks: friendly to Nearby). */
    const val RECORD_MAX_MS = 60_000
    const val MAX_THUMB_B64 = 9000
    const val PHOTO_MAX_PX = 1280
    const val PHOTO_TARGET_BYTES = 150 * 1024
    const val VOICE_BITRATE = 16_000

    /** Caravan media hops like caravan text; nearby (public) media only reaches phones ≤ 2 hops away. */
    const val CARAVAN_MEDIA_HOPS = 6
    const val PUBLIC_MEDIA_HOPS = 2
    /** Phones that are NOT members of the caravan carry its media at most this far from the sender. */
    const val NON_MEMBER_RELAY_HOPS = 2
    /** At most this many foreign chunks are kept for relaying (≈ 5 MB); oldest are evicted first. */
    const val MAX_FOREIGN_CHUNKS = 400
    /** Per sender, chunks accepted for relaying per hour (≈ 4 photos or 2 long voice notes). */
    const val SENDER_CHUNKS_PER_HOUR = 60

    /** v1.20 files: small enough for the mesh (30 chunks of 12 KB; receivers accept ≤ 32). */
    const val MAX_FILE_BYTES = 360 * 1024

    fun maxBytes(k: MediaKind) = when (k) { MediaKind.PHOTO -> MAX_PHOTO_BYTES; MediaKind.VOICE -> MAX_VOICE_BYTES; MediaKind.FILE -> MAX_FILE_BYTES }

    /**
     * Whether this phone stores and forwards a chunk it received.
     * @param hopCount hops the chunk already travelled when it reached us
     */
    fun shouldRelay(isCaravan: Boolean, iAmMember: Boolean, hopCount: Int, maxHops: Int): Boolean {
        if (hopCount >= maxHops) return false
        if (!isCaravan) return hopCount < PUBLIC_MEDIA_HOPS
        return iAmMember || hopCount < NON_MEMBER_RELAY_HOPS
    }

    /** Sliding one-hour quota per sender (protects the mesh from a phone flooding media). */
    class SenderQuota(private val perHour: Int = SENDER_CHUNKS_PER_HOUR) {
        private val seen = HashMap<String, ArrayDeque<Long>>()
        @Synchronized fun allow(sender: String, now: Long): Boolean {
            val q = seen.getOrPut(sender) { ArrayDeque() }
            while (q.isNotEmpty() && now - q.first() > 3_600_000) q.removeFirst()
            if (q.size >= perHour) return false
            q.addLast(now); return true
        }
    }
}

object MediaChunker {
    /** Raw bytes per chunk: after AES-GCM (+28), base64 and the signed envelope this stays well under Nearby's 32 KB. */
    const val CHUNK = 12 * 1024
    const val MAX_CHUNKS = 32

    fun count(size: Int) = (size + CHUNK - 1) / CHUNK

    fun split(data: ByteArray): List<ByteArray> = (0 until count(data.size)).map { i ->
        data.copyOfRange(i * CHUNK, minOf(data.size, (i + 1) * CHUNK))
    }

    /** Joins chunks 0..n-1; null when one is missing or has the wrong size. */
    fun join(parts: Map<Int, ByteArray>, meta: MediaMeta): ByteArray? {
        if (parts.size < meta.chunks) return null
        val out = java.io.ByteArrayOutputStream(meta.size)
        for (i in 0 until meta.chunks) {
            val p = parts[i] ?: return null
            val expected = if (i < meta.chunks - 1) CHUNK else meta.size - CHUNK * (meta.chunks - 1)
            if (p.size != expected) return null
            out.write(p)
        }
        val all = out.toByteArray()
        return if (sha256Hex(all) == meta.sha256) all else null
    }

    fun missing(have: Set<Int>, n: Int): List<Int> = (0 until n).filter { it !in have }

    fun sha256Hex(b: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    fun newId(): String = CaravanCrypto.randomBytes(16).joinToString("") { "%02x".format(it) }
}

/** Caravan media chunks are end-to-end encrypted with the caravan's group key, bound to (group, epoch, media, index). */
object MediaCrypto {
    fun aad(gid: String, epoch: Int, mediaId: String, index: Int) = "ahk-media-v1|$gid|$epoch|$mediaId|$index".toByteArray()
    fun seal(groupKey: ByteArray, gid: String, epoch: Int, mediaId: String, index: Int, chunk: ByteArray) =
        CaravanCrypto.seal(groupKey, chunk, aad(gid, epoch, mediaId, index))
    fun open(groupKey: ByteArray, gid: String, epoch: Int, mediaId: String, index: Int, sealed: ByteArray) =
        CaravanCrypto.open(groupKey, sealed, aad(gid, epoch, mediaId, index))
}

/** v1.20 file sharing rules (pure; MessagingTest). */
object MediaFiles {
    private val MIME = Regex("^[a-z]+/[a-z0-9][a-z0-9.+-]{0,38}$")
    fun validMime(m: String) = MIME.matches(m) && !m.startsWith("application/vnd.android.package-archive")
    /** File name without path, control or bidi-override characters; keeps Persian/Arabic letters. */
    fun cleanName(raw: String): String = raw.substringAfterLast('/').substringAfterLast('\\')
        .replace(Regex("[\\p{Cntrl}\u202A-\u202E\u2066-\u2069]"), "").trim().trimStart('.').take(60)
    fun isMusic(meta: MediaMeta) = meta.kind == MediaKind.FILE && meta.mime.startsWith("audio/")
    fun extension(meta: MediaMeta): String = when (meta.kind) {
        MediaKind.PHOTO -> ".webp"; MediaKind.VOICE -> ".m4a"
        MediaKind.FILE -> meta.fileName?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.matches(Regex("^[a-z0-9]{1,6}$")) }?.let { ".$it" } ?: ".bin"
    }
}
