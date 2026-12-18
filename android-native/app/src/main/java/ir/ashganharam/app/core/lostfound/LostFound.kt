package ir.ashganharam.app.core.lostfound

import org.json.JSONObject
import java.security.MessageDigest

/**
 * Lost & found board over the offline mesh. Pure rules, unit-tested (LostFoundTest).
 *
 * A post is a signed public envelope of kind "lostfound":
 *   {id, u: updatedAtMs, t: "lost"|"found", ti: title, d: description, pl: place, [lat, lon], [ph: small WebP base64],
 *    exp: expiresAtMs, [res: true], [del: true], n: name, x: X25519 key (to be contacted privately in the app)}
 *
 *  - The id is bound to its author: the first 8 hex characters are sha256(author signing key). A post with an id that
 *    does not match its signer is rejected, so nobody can edit, resolve or delete someone else's post.
 *  - The newest update (u) of the author wins. "Resolved" (پیدا شد / تحویل شد) stays visible, marked, until expiry.
 *  - Lifetime: the author picks 1–3 days. The author's phone re-signs the post every 12 h so it keeps travelling past
 *    the 24 h envelope limit; it stops at expiry, after resolving, or when the post is deleted.
 *  - No phone number field: contact happens through the in-app private (end-to-end encrypted) chat. Report and block
 *    apply as for mawkibs.
 */
object LostFound {
    const val MAX_DAYS = 3
    const val DAY_MS = 24L * 60 * 60 * 1000
    const val REANNOUNCE_MS = 12L * 60 * 60 * 1000
    const val TITLE_MAX = 80
    const val DESC_MAX = 500
    const val PLACE_MAX = 120
    const val PHOTO_B64_MAX = 16000
    const val MAX_HOPS = 6

    enum class Type(val wire: String) { LOST("lost"), FOUND("found"); companion object { fun of(s: String?) = entries.firstOrNull { it.wire == s } } }

    data class Post(
        val id: String, val authorKey: String, val authorName: String, val authorX: String,
        val type: Type, val title: String, val description: String, val place: String,
        val lat: Double?, val lon: Double?, val photoB64: String?,
        val updatedAtMs: Long, val expiresAtMs: Long, val resolved: Boolean, val deleted: Boolean,
    ) {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("u", updatedAtMs).put("t", type.wire).put("ti", title).put("d", description)
            .put("pl", place).put("exp", expiresAtMs).apply {
                if (lat != null && lon != null) put("lat", lat).put("lon", lon)
                photoB64?.let { put("ph", it) }
                if (resolved) put("res", true)
                if (deleted) put("del", true)
                if (authorName.isNotBlank()) put("n", authorName)
                if (authorX.isNotBlank()) put("x", authorX)
            }
        fun active(now: Long) = !deleted && expiresAtMs > now
    }

    fun ownerTag(authorKey: String): String =
        MessageDigest.getInstance("SHA-256").digest(authorKey.toByteArray()).joinToString("") { "%02x".format(it) }.take(8)

    fun newId(authorKey: String, random: ByteArray): String = ownerTag(authorKey) + random.joinToString("") { "%02x".format(it) }.take(16)

    fun idBelongsTo(id: String, authorKey: String) = id.length == 24 && Regex("^[0-9a-f]{24}$").matches(id) && id.startsWith(ownerTag(authorKey))

    fun clampExpiry(createdMs: Long, days: Int) = createdMs + days.coerceIn(1, MAX_DAYS) * DAY_MS

    private fun clean(s: String, max: Int) = s.replace(Regex("[\\p{Cntrl}&&[^\n]]"), "").trim().take(max)

    /** Strict parse of a received post; null when invalid (wrong owner, out of bounds, expired too far ahead…). */
    fun parse(p: JSONObject, signer: String, now: Long): Post? = runCatching {
        val id = p.optString("id")
        if (!idBelongsTo(id, signer)) return null
        val type = Type.of(p.optString("t")) ?: return null
        val u = p.optLong("u", 0); val exp = p.optLong("exp", 0)
        if (u <= 0 || u > now + 10 * 60_000) return null
        if (exp <= u || exp - u > MAX_DAYS * DAY_MS + 60_000) return null
        val deleted = p.optBoolean("del", false)
        val title = clean(p.optString("ti"), TITLE_MAX)
        if (!deleted && title.length < 2) return null
        val lat = if (p.has("lat")) p.optDouble("lat").takeIf { it in 29.0..37.5 } else null
        val lon = if (p.has("lon")) p.optDouble("lon").takeIf { it in 38.5..49.6 } else null
        val ph = p.optString("ph").takeIf { it.length in 16..PHOTO_B64_MAX && Regex("^[A-Za-z0-9+/=]+$").matches(it) }
        val x = p.optString("x").takeIf { Regex("^[A-Za-z0-9+/=]{40,48}$").matches(it) }.orEmpty()
        Post(id, signer, clean(p.optString("n"), 40), x, type, title, clean(p.optString("d"), DESC_MAX), clean(p.optString("pl"), PLACE_MAX),
            if (lat != null && lon != null) lat else null, if (lat != null && lon != null) lon else null, ph, u, exp,
            p.optBoolean("res", false), deleted)
    }.getOrNull()

    /** Board view: newest version of each post by its author, minus deleted/expired, open posts first, then newest. */
    fun board(versions: List<Post>, now: Long, blocked: Set<String> = emptySet()): List<Post> =
        versions.filter { idBelongsTo(it.id, it.authorKey) }
            .groupBy { it.id }
            .mapNotNull { (_, l) -> l.maxByOrNull { it.updatedAtMs } }
            .filter { it.active(now) && it.authorKey !in blocked && it.id !in blocked }
            .sortedWith(compareBy<Post> { it.resolved }.thenByDescending { it.updatedAtMs })

    /** Does the author's phone need to re-sign the post now? */
    fun reannounceDue(p: Post, lastAnnouncedMs: Long, now: Long) = !p.deleted && p.expiresAtMs > now && now - lastAnnouncedMs >= REANNOUNCE_MS

    /** Simple offline search over title, description and place (Persian/Arabic letter variants folded). */
    fun matches(p: Post, q: String): Boolean {
        val n = fold(q.trim()); if (n.isEmpty()) return true
        return fold(p.title + " " + p.description + " " + p.place).contains(n)
    }

    fun fold(s: String) = s.lowercase().replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه').replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا')
        .replace("\u200c", " ").replace(Regex("[\u064B-\u0652]"), "")
}
