package ir.ashganharam.app.core.contacts

import ir.ashganharam.app.core.caravan.DeliveryStage
import ir.ashganharam.app.core.media.MediaFiles
import ir.ashganharam.app.core.media.MediaKind
import ir.ashganharam.app.core.media.MediaMeta
import org.json.JSONObject

/**
 * v1.20 messenger rules (pure, MessagingTest). The messenger is built on the existing private chat (DmService:
 * end-to-end encryption, store-and-forward, acks) — nothing is duplicated, only contacts, profiles, read receipts,
 * per-contact mute and the media tabs are added.
 */
object Messaging {
    /** What the user sees under a message I sent. */
    enum class Stage { SENT, RELAYED, DELIVERED, READ }

    fun stage(base: DeliveryStage, read: Boolean): Stage = when {
        read -> Stage.READ
        base == DeliveryStage.DELIVERED -> Stage.DELIVERED
        base == DeliveryStage.SENT_TO_NETWORK -> Stage.RELAYED
        else -> Stage.SENT
    }

    /** Ids the other person reported as read (their "rd" receipts). */
    fun readIds(receipts: List<Pair<String, List<String>>>, peer: String): Set<String> =
        receipts.filter { it.first == peer }.flatMap { it.second }.toSet()

    /** Received message ids I have not yet reported as read. */
    fun unreadToReport(received: List<String>, alreadyReported: Set<String>): List<String> = received.filter { it !in alreadyReported }.distinct().take(100)

    // ---------------------------------------------------------------- profile fields
    private val USER = Regex("^[a-z0-9_]{3,20}$")
    fun cleanUsername(raw: String) = raw.trim().removePrefix("@").lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(20)
    fun validUsername(u: String) = USER.matches(u)
    fun cleanBio(raw: String) = raw.replace(Regex("[\\p{Cntrl}&&[^\\n]]"), "").trim().take(140)

    /** Up to two initials (works for Persian/Arabic names: first letter of the first two words). */
    fun initials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return "?"
        return words.take(2).joinToString("") { w -> (w.firstOrNull { it.isLetterOrDigit() } ?: w.first()).toString() }.uppercase()
    }

    /** «last seen» bucket for the profile header. */
    enum class Seen { NEARBY_NOW, JUST_NOW, MINUTES, HOURS, DAYS, NEVER }
    fun seen(now: Long, lastSeenMs: Long?, direct: Boolean): Pair<Seen, Long> {
        if (direct) return Seen.NEARBY_NOW to 0
        if (lastSeenMs == null || lastSeenMs <= 0) return Seen.NEVER to 0
        val d = (now - lastSeenMs).coerceAtLeast(0)
        return when {
            d < 2 * 60_000 -> Seen.JUST_NOW to 0
            d < 60 * 60_000 -> Seen.MINUTES to d / 60_000
            d < 24 * 3_600_000 -> Seen.HOURS to d / 3_600_000
            else -> Seen.DAYS to d / 86_400_000
        }
    }

    // ---------------------------------------------------------------- contact QR
    const val PREFIX = "ashgan:contact:"
    data class Card(val key: String, val xpub: String?, val name: String, val username: String?, val bio: String?)

    fun encodeCard(c: Card): String = PREFIX + JSONObject().put("k", c.key).put("n", c.name.take(40)).apply {
        c.xpub?.let { put("x", it) }; c.username?.takeIf { validUsername(it) }?.let { put("u", it) }; c.bio?.takeIf { it.isNotBlank() }?.let { put("b", cleanBio(it)) }
    }.toString()

    fun parseCard(raw: String): Card? {
        val t = raw.trim(); if (!t.startsWith(PREFIX)) return null
        val o = runCatching { JSONObject(t.removePrefix(PREFIX)) }.getOrNull() ?: return null
        val k = o.optString("k"); if (k.length !in 40..200 || !k.matches(Regex("^[A-Za-z0-9_-]+$"))) return null
        val x = o.optString("x").takeIf { it.length in 40..64 && it.matches(Regex("^[A-Za-z0-9+/=]+$")) }
        val u = o.optString("u").takeIf { validUsername(it) }
        return Card(k, x, o.optString("n").replace(Regex("\\p{Cntrl}"), "").trim().take(40), u, o.optString("b").takeIf { it.isNotBlank() }?.let { cleanBio(it) })
    }

    // ---------------------------------------------------------------- shared media tabs
    enum class Tab { MEDIA, FILES, LINKS, MUSIC, VOICE }
    data class Item(val messageId: String, val atMs: Long, val mine: Boolean, val meta: MediaMeta?, val link: String?)

    private val URL = Regex("(?i)\\b((?:https?://|www\\.)[^\\s<>\"']{3,200})")
    fun links(text: String): List<String> = URL.findAll(text).map { it.value.trimEnd('.', ',', ')', '»', '،') }.toList()

    fun tabOf(meta: MediaMeta): Tab = when (meta.kind) {
        MediaKind.PHOTO -> Tab.MEDIA
        MediaKind.VOICE -> Tab.VOICE
        MediaKind.FILE -> if (MediaFiles.isMusic(meta)) Tab.MUSIC else if (meta.mime.startsWith("image/") || meta.mime.startsWith("video/")) Tab.MEDIA else Tab.FILES
    }

    /** Groups one conversation's messages into the profile tabs, newest first. */
    fun tabs(messages: List<Triple<String, Long, Boolean>>, metaOf: (String) -> MediaMeta?, textOf: (String) -> String): Map<Tab, List<Item>> {
        val out = Tab.entries.associateWith { ArrayList<Item>() }
        messages.sortedByDescending { it.second }.forEach { (id, at, mine) ->
            metaOf(id)?.let { m -> out.getValue(tabOf(m)).add(Item(id, at, mine, m, null)) }
            links(textOf(id)).forEach { l -> out.getValue(Tab.LINKS).add(Item(id, at, mine, null, l)) }
        }
        return out
    }

    /** Human file size (KB with one decimal under 10 KB). */
    fun sizeLabel(bytes: Int): String = if (bytes < 10 * 1024) String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0) else "${(bytes + 512) / 1024} KB"
}
