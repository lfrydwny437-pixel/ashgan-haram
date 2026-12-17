package ir.ashganharam.app.mesh

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * offline-message-envelope-v1 (assets/data/offline-message-envelope-v1.schema.json).
 *
 * Stage 1 carries only PUBLIC broadcast traffic (nearby chat and SOS) addressed to the
 * [PUBLIC_CHANNEL] recipient id. Its payload is NOT encrypted: anyone nearby running the app can
 * read it, and the UI says so. Private, end-to-end encrypted messages to verified contacts are a later stage.
 */
data class Envelope(
    val schemaVersion: Int,
    val messageId: String,
    val senderKeyId: String,
    val recipientKeyIds: List<String>,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val maxHops: Int,
    val hopCount: Int,
    val ciphertextBase64: String,
    val ciphertextSha256: String,
    val originSignatureBase64: String,
) {
    fun toJson(): String = JSONObject()
        .put("schemaVersion", schemaVersion).put("messageId", messageId).put("senderKeyId", senderKeyId)
        .put("recipientKeyIds", JSONArray(recipientKeyIds)).put("createdAtMs", createdAtMs).put("expiresAtMs", expiresAtMs)
        .put("maxHops", maxHops).put("hopCount", hopCount).put("ciphertextBase64", ciphertextBase64)
        .put("ciphertextSha256", ciphertextSha256).put("originSignatureBase64", originSignatureBase64)
        .toString()

    fun payloadBytes(): ByteArray = Base64.decode(ciphertextBase64, Base64.NO_WRAP)

    /** Bytes covered by the origin signature. hopCount is excluded because relays change it. */
    fun signedBytes(): ByteArray = signedBytes(messageId, senderKeyId, recipientKeyIds, createdAtMs, expiresAtMs, maxHops, ciphertextSha256)

    companion object {
        const val PUBLIC_CHANNEL = "public-broadcast-channel-v1"
        /** Keeps the whole envelope (base64 payload + signature) well under Nearby's BYTES payload limit. */
        const val MAX_PAYLOAD_BYTES = 24 * 1024
        private const val MAX_LIFETIME_MS = 24L * 60 * 60 * 1000
        private const val CLOCK_SKEW_MS = 10L * 60 * 1000

        fun signedBytes(id: String, sender: String, rcpt: List<String>, created: Long, expires: Long, maxHops: Int, sha: String) =
            "ashgan-mesh-v1|$id|$sender|${rcpt.joinToString(",")}|$created|$expires|$maxHops|$sha".toByteArray(Charsets.UTF_8)

        fun newId(): String = UUID.randomUUID().toString().replace("-", "")

        fun create(payload: JSONObject, ttlMs: Long, maxHops: Int, id: String = newId(), recipients: List<String> = listOf(PUBLIC_CHANNEL)): Envelope {
            val bytes = payload.toString().toByteArray(Charsets.UTF_8)
            require(bytes.size <= MAX_PAYLOAD_BYTES) { "payload too large" }
            val now = System.currentTimeMillis()
            val sha = MeshIdentity.sha256Hex(bytes)
            val rcpt = recipients
            val sender = MeshIdentity.senderKeyId
            val sig = MeshIdentity.sign(signedBytes(id, sender, rcpt, now, now + ttlMs, maxHops, sha))
            return Envelope(1, id, sender, rcpt, now, now + ttlMs, maxHops, 0,
                Base64.encodeToString(bytes, Base64.NO_WRAP), sha, sig)
        }

        /** Parses and fully validates an incoming envelope. Returns null when anything is wrong. */
        fun parseAndVerify(json: String, now: Long = System.currentTimeMillis()): Envelope? = runCatching {
            val o = JSONObject(json)
            val allowed = setOf("schemaVersion", "messageId", "senderKeyId", "recipientKeyIds", "createdAtMs", "expiresAtMs",
                "maxHops", "hopCount", "ciphertextBase64", "ciphertextSha256", "originSignatureBase64")
            o.keys().forEach { if (it !in allowed) return null }
            val r = o.getJSONArray("recipientKeyIds")
            val e = Envelope(
                o.getInt("schemaVersion"), o.getString("messageId"), o.getString("senderKeyId"),
                (0 until r.length()).map { r.getString(it) }, o.getLong("createdAtMs"), o.getLong("expiresAtMs"),
                o.getInt("maxHops"), o.getInt("hopCount"), o.getString("ciphertextBase64"), o.getString("ciphertextSha256"),
                o.getString("originSignatureBase64"),
            )
            if (e.schemaVersion != 1) return null
            if (e.messageId.length !in 16..128 || e.senderKeyId.length !in 16..128) return null
            if (e.recipientKeyIds.isEmpty() || e.recipientKeyIds.size > 128 || e.recipientKeyIds.any { it.length !in 16..128 }) return null
            if (e.maxHops !in 1..16 || e.hopCount !in 0..16 || e.hopCount > e.maxHops) return null
            if (e.expiresAtMs <= now || e.createdAtMs > now + CLOCK_SKEW_MS || e.expiresAtMs - e.createdAtMs > MAX_LIFETIME_MS) return null
            if (!Regex("^[a-fA-F0-9]{64}$").matches(e.ciphertextSha256)) return null
            if (e.ciphertextBase64.length > 262144 || e.originSignatureBase64.length > 1024) return null
            val payload = e.payloadBytes()
            if (payload.size > MAX_PAYLOAD_BYTES) return null
            if (!MeshIdentity.sha256Hex(payload).equals(e.ciphertextSha256, ignoreCase = true)) return null
            if (!MeshIdentity.verify(e.senderKeyId, e.signedBytes(), e.originSignatureBase64)) return null
            e
        }.getOrNull()
    }
}
