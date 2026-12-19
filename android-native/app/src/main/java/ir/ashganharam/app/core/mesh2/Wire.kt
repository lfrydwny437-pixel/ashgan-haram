package ir.ashganharam.app.core.mesh2

import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Standard Base64 (RFC 4648, padded, no line breaks) without android.util / java.util.Base64 (API 26). */
object B64 {
    private const val A = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val INV = IntArray(128) { -1 }.also { t -> A.forEachIndexed { i, c -> t[c.code] = i } }

    fun encode(b: ByteArray, url: Boolean = false): String {
        val sb = StringBuilder((b.size + 2) / 3 * 4)
        var i = 0
        while (i < b.size) {
            val n = (b[i].toInt() and 0xff shl 16) or ((if (i + 1 < b.size) b[i + 1].toInt() and 0xff else 0) shl 8) or (if (i + 2 < b.size) b[i + 2].toInt() and 0xff else 0)
            sb.append(A[n ushr 18 and 63]).append(A[n ushr 12 and 63])
            sb.append(if (i + 1 < b.size) A[n ushr 6 and 63] else '=')
            sb.append(if (i + 2 < b.size) A[n and 63] else '=')
            i += 3
        }
        return if (url) sb.toString().replace('+', '-').replace('/', '_').trimEnd('=') else sb.toString()
    }

    fun decode(s0: String): ByteArray {
        val s = s0.replace('-', '+').replace('_', '/').trimEnd('=')
        val out = ByteArrayOutputStream(s.length * 3 / 4)
        var buf = 0; var bits = 0
        for (c in s) {
            val v = if (c.code < 128) INV[c.code] else -1
            require(v >= 0) { "bad base64" }
            buf = (buf shl 6) or v; bits += 6
            if (bits >= 8) { bits -= 8; out.write(buf ushr bits and 0xff) }
        }
        return out.toByteArray()
    }
}

/** Small binary writer/reader: unsigned LEB128 varints and length-prefixed fields. */
class BinWriter(cap: Int = 256) {
    private val o = ByteArrayOutputStream(cap)
    fun byte(v: Int) = apply { o.write(v and 0xff) }
    fun varint(v0: Long) = apply { var v = v0; require(v >= 0); while (v >= 0x80) { o.write(((v and 0x7f) or 0x80).toInt()); v = v ushr 7 }; o.write(v.toInt()) }
    fun varint(v: Int) = varint(v.toLong())
    fun bytes(b: ByteArray) = apply { varint(b.size); o.write(b) }
    fun raw(b: ByteArray) = apply { o.write(b) }
    fun str(s: String) = bytes(s.toByteArray(Charsets.UTF_8))
    fun long(v: Long) = apply { for (i in 7 downTo 0) o.write((v ushr (i * 8)).toInt() and 0xff) }
    fun size() = o.size()
    fun toByteArray(): ByteArray = o.toByteArray()
}

class BinReader(private val b: ByteArray, private var p: Int = 0, private val end: Int = b.size) {
    val remaining get() = end - p
    fun byte(): Int { require(p < end); return b[p++].toInt() and 0xff }
    fun varint(): Long {
        var r = 0L; var shift = 0
        while (true) { val x = byte(); r = r or ((x and 0x7f).toLong() shl shift); if (x and 0x80 == 0) break; shift += 7; require(shift < 64) }
        return r
    }
    fun int(max: Int = Int.MAX_VALUE): Int { val v = varint(); require(v in 0..max.toLong()); return v.toInt() }
    fun raw(n: Int): ByteArray { require(n in 0..remaining); return b.copyOfRange(p, p + n).also { p += n } }
    fun bytes(max: Int): ByteArray = raw(int(max))
    fun str(max: Int): String = String(bytes(max), Charsets.UTF_8)
    fun long(): Long { var r = 0L; repeat(8) { r = (r shl 8) or byte().toLong() }; return r }
}

/**
 * The signed envelope's fields in binary form (no JSON, no Base64: about 25–35 % smaller before compression).
 * Converts losslessly to/from the v1 JSON envelope, whose signature covers the fields, not their encoding.
 */
data class WireEnvelope(
    val schemaVersion: Int, val messageId: String, val senderKeyId: String, val recipients: List<String>,
    val createdAtMs: Long, val expiresAtMs: Long, val maxHops: Int, val hopCount: Int,
    val payload: ByteArray, val sha256Hex: String, val signature: ByteArray,
    /** Unsigned per-hop field: spray-and-wait copies handed with this message (0 = not a sprayed message). */
    val copies: Int = 0,
) {
    fun encode(w: BinWriter) {
        w.varint(schemaVersion).str(messageId).str(senderKeyId).varint(recipients.size)
        recipients.forEach { w.str(it) }
        w.varint(createdAtMs).varint((expiresAtMs - createdAtMs).coerceAtLeast(0)).varint(maxHops).varint(hopCount)
        w.bytes(payload).raw(hexToBytes(sha256Hex)).bytes(signature).varint(copies)
    }

    fun toJson(): String = org.json.JSONObject()
        .put("schemaVersion", schemaVersion).put("messageId", messageId).put("senderKeyId", senderKeyId)
        .put("recipientKeyIds", org.json.JSONArray(recipients)).put("createdAtMs", createdAtMs).put("expiresAtMs", expiresAtMs)
        .put("maxHops", maxHops).put("hopCount", hopCount).put("ciphertextBase64", B64.encode(payload))
        .put("ciphertextSha256", sha256Hex).put("originSignatureBase64", B64.encode(signature))
        .toString()

    override fun equals(other: Any?) = other is WireEnvelope && messageId == other.messageId && hopCount == other.hopCount &&
        payload.contentEquals(other.payload) && signature.contentEquals(other.signature) && recipients == other.recipients &&
        createdAtMs == other.createdAtMs && expiresAtMs == other.expiresAtMs && copies == other.copies
    override fun hashCode() = messageId.hashCode()

    companion object {
        fun decode(r: BinReader): WireEnvelope {
            val sv = r.int(255); val id = r.str(128); val snd = r.str(128)
            val n = r.int(128); val rc = List(n) { r.str(128) }
            val created = r.varint(); val life = r.varint()
            val mh = r.int(64); val hc = r.int(64)
            val payload = r.bytes(64 * 1024); val sha = bytesToHex(r.raw(32)); val sig = r.bytes(1024)
            val copies = if (r.remaining > 0) r.int(64) else 0
            return WireEnvelope(sv, id, snd, rc, created, created + life, mh, hc, payload, sha, sig, copies)
        }

        /** From a v1 JSON envelope string (already verified or about to be). Returns null when it is not one. */
        fun fromJson(json: String, hopOverride: Int? = null, copies: Int = 0): WireEnvelope? = runCatching {
            val o = org.json.JSONObject(json)
            val r = o.getJSONArray("recipientKeyIds")
            WireEnvelope(o.getInt("schemaVersion"), o.getString("messageId"), o.getString("senderKeyId"),
                (0 until r.length()).map { r.getString(it) }, o.getLong("createdAtMs"), o.getLong("expiresAtMs"),
                o.getInt("maxHops"), hopOverride ?: o.getInt("hopCount"), B64.decode(o.getString("ciphertextBase64")),
                o.getString("ciphertextSha256").lowercase(), B64.decode(o.getString("originSignatureBase64")), copies)
        }.getOrNull()

        fun hexToBytes(h: String): ByteArray { require(h.length == 64); return ByteArray(32) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() } }
        fun bytesToHex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Binary frames for v2 phones (roadmap §3.6). A v1/v1.5 phone sends and accepts only the JSON envelope; a frame
 * starts with [MAGIC] (never '{'), so both formats can arrive on one link and are told apart by the first byte.
 * A v2 phone sends frames only to a neighbour that advertised v2 in its endpoint name.
 *
 *   frame  = MAGIC, VERSION, type, flags, body
 *   BATCH  = varint count, count × envelope        (flags bit0: body is raw-Deflate with a preset dictionary)
 *   BLOOM  = long salt, varint hashes, varint bits, bytes filter, varint inventory size
 *   PING   = long sentAtMs   / PONG = long echoedMs
 */
object Frame {
    const val MAGIC = 0xA7
    const val VERSION = 2
    const val T_BATCH = 1
    const val T_BLOOM = 2
    const val T_PING = 3
    const val T_PONG = 4
    private const val F_DEFLATE = 1
    /** Nearby's BYTES payload limit is 32 KiB; batches stay under this before compression. */
    const val MAX_FRAME = 30_000

    /** Field names and values that repeat in almost every payload: primes Deflate so even one small envelope shrinks. */
    val DICTIONARY: ByteArray = ("public-broadcast-channel-v1direct-hello-channel-v1{\"v\":1,\"kind\":\"chat\",\"text\":\"\",\"n\":\"\",\"a\":\"UklGR" +
        "\"lat\":3,\"lon\":4,\"landmark\":\"\",\"sid\":\"\",\"x\":\"\",\"gid\":\"\",\"mid\":\"\",\"caravan-msg\",\"dm-msg\",\"media-chunk\",\"sos-ping\",\"lostfound\"," +
        "\"mawkib\",\"ack\",\"ids\":[\"\"],\"ct\":\"\",\"iv\":\"\",\"e\":").toByteArray(Charsets.UTF_8)

    fun isFrame(b: ByteArray) = b.size >= 4 && (b[0].toInt() and 0xff) == MAGIC

    fun batch(items: List<WireEnvelope>, compress: Boolean = true): ByteArray {
        val body = BinWriter(4096).varint(items.size).also { w -> items.forEach { it.encode(w) } }.toByteArray()
        val packed = if (compress) deflate(body) else null
        val useZ = packed != null && packed.size < body.size
        return BinWriter(body.size + 8).byte(MAGIC).byte(VERSION).byte(T_BATCH).byte(if (useZ) F_DEFLATE else 0)
            .raw(if (useZ) packed!! else body).toByteArray()
    }

    /** Encoded size of one envelope inside a batch (before compression), used to fill frames up to [MAX_FRAME]. */
    fun sizeOf(e: WireEnvelope) = BinWriter(e.payload.size + 512).also { e.encode(it) }.size()

    /** Splits envelopes into frames below [MAX_FRAME] (each frame keeps the given order). */
    fun pack(items: List<WireEnvelope>, compress: Boolean = true): List<ByteArray> = groups(items).map { batch(it, compress) }

    /** The groups [pack] puts in one frame each. */
    fun groups(items: List<WireEnvelope>): List<List<WireEnvelope>> {
        val out = mutableListOf<List<WireEnvelope>>(); var cur = mutableListOf<WireEnvelope>(); var size = 0
        for (e in items) {
            val s = sizeOf(e) + 4
            if (cur.isNotEmpty() && size + s > MAX_FRAME) { out += cur; cur = mutableListOf(); size = 0 }
            cur += e; size += s
        }
        if (cur.isNotEmpty()) out += cur
        return out
    }

    fun bloom(f: BloomFilter, inventory: Int): ByteArray = BinWriter(f.bits / 8 + 32).byte(MAGIC).byte(VERSION).byte(T_BLOOM).byte(0)
        .long(f.salt).varint(f.hashes).varint(f.bits).bytes(f.bytes()).varint(inventory).toByteArray()

    fun ping(t: Long, pong: Boolean = false): ByteArray = BinWriter(16).byte(MAGIC).byte(VERSION).byte(if (pong) T_PONG else T_PING).byte(0).long(t).toByteArray()

    sealed interface Decoded {
        data class Batch(val items: List<WireEnvelope>, val compressed: Boolean) : Decoded
        data class Bloom(val filter: BloomFilter, val inventory: Int) : Decoded
        data class Ping(val t: Long, val pong: Boolean) : Decoded
    }

    /** Parses a frame; null when it is malformed, from a newer major version, or too big when inflated. */
    fun decode(b: ByteArray): Decoded? = runCatching {
        if (!isFrame(b)) return null
        val r = BinReader(b)
        r.byte(); val ver = r.byte(); if (ver != VERSION) return null
        val type = r.byte(); val flags = r.byte()
        when (type) {
            T_BATCH -> {
                val body = r.raw(r.remaining)
                val plain = if (flags and F_DEFLATE != 0) inflate(body, 256 * 1024) ?: return null else body
                val br = BinReader(plain)
                val n = br.int(512)
                Decoded.Batch(List(n) { WireEnvelope.decode(br) }, flags and F_DEFLATE != 0)
            }
            T_BLOOM -> {
                val salt = r.long(); val k = r.int(16); val m = r.int(1 shl 20); val data = r.bytes(1 shl 17)
                val inv = if (r.remaining > 0) r.int() else 0
                Decoded.Bloom(BloomFilter(m, k, salt, data), inv)
            }
            T_PING, T_PONG -> Decoded.Ping(r.long(), type == T_PONG)
            else -> null
        }
    }.getOrNull()

    fun deflate(b: ByteArray): ByteArray {
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            d.setDictionary(DICTIONARY); d.setInput(b); d.finish()
            val out = ByteArrayOutputStream(b.size / 2 + 64); val buf = ByteArray(8192)
            while (!d.finished()) { val n = d.deflate(buf); out.write(buf, 0, n) }
            out.toByteArray()
        } finally { d.end() }
    }

    fun inflate(b: ByteArray, max: Int): ByteArray? {
        val inf = Inflater(true)
        return try {
            inf.setDictionary(DICTIONARY)
            // raw inflate needs one dummy byte at the end on some zlib versions
            inf.setInput(b + byteArrayOf(0))
            val out = ByteArrayOutputStream(b.size * 3); val buf = ByteArray(8192)
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > max) return null
            }
            out.toByteArray()
        } catch (_: Exception) { null } finally { inf.end() }
    }
}
