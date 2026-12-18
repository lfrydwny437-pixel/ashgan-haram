package ir.ashganharam.app.core.dm

/**
 * Who is who: signing key → (X25519 public key for private messages, self-declared name, small photo, last seen).
 * Learned only from SIGNED traffic (the nearby "hello", public chat, lost & found posts, caravan rosters, private
 * messages), so an entry always belongs to the key that signed it. Pure; the Android store persists [Entry]s.
 */
object KeyDirectory {
    const val MAX_ENTRIES = 400

    data class Entry(val key: String, val xpubB64: String, val name: String, val avatar: String?, val seenMs: Long)

    /** Merge a new sighting: newer wins for name/photo; an X25519 key is only replaced by a newer signed sighting. */
    fun merge(old: Entry?, new: Entry): Entry {
        if (old == null) return new
        if (new.seenMs < old.seenMs) return old.copy(
            xpubB64 = old.xpubB64.ifBlank { new.xpubB64 }, name = old.name.ifBlank { new.name }, avatar = old.avatar ?: new.avatar)
        return new.copy(xpubB64 = new.xpubB64.ifBlank { old.xpubB64 }, name = new.name.ifBlank { old.name }, avatar = new.avatar ?: old.avatar)
    }

    /** Keeps the most recently seen [MAX_ENTRIES]. */
    fun trim(all: Map<String, Entry>): Map<String, Entry> =
        if (all.size <= MAX_ENTRIES) all else all.values.sortedByDescending { it.seenMs }.take(MAX_ENTRIES).associateBy { it.key }
}
