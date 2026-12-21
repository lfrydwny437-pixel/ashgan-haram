package ir.ashganharam.app.core.contacts

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * v1.20 contacts: people the user added (QR, nearby list, or a chat). Local only. Names, usernames and bios come
 * from the people themselves (self-declared, shown as such); the user may set a nickname.
 */
class ContactStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ashgan_contacts", Context.MODE_PRIVATE)

    data class Contact(val key: String, val nick: String = "", val username: String = "", val bio: String = "", val muted: Boolean = false, val addedMs: Long = 0) {
        fun toJson() = JSONObject().put("n", nick).put("u", username).put("b", bio).put("m", muted).put("a", addedMs)
        companion object { fun from(k: String, o: JSONObject) = Contact(k, o.optString("n"), o.optString("u"), o.optString("b"), o.optBoolean("m"), o.optLong("a")) }
    }

    private val _contacts = MutableStateFlow(load())
    val contacts: StateFlow<Map<String, Contact>> = _contacts
    private fun load(): Map<String, Contact> = runCatching {
        val o = JSONObject(prefs.getString("c", "{}")!!); o.keys().asSequence().associateWith { Contact.from(it, o.getJSONObject(it)) }
    }.getOrDefault(emptyMap())
    private fun save(m: Map<String, Contact>) {
        _contacts.value = m
        prefs.edit().putString("c", JSONObject().also { o -> m.values.forEach { o.put(it.key, it.toJson()) } }.toString()).apply()
    }

    fun get(key: String) = _contacts.value[key]
    fun isContact(key: String) = _contacts.value.containsKey(key)
    @Synchronized fun add(key: String, username: String? = null, bio: String? = null) {
        val old = _contacts.value[key]
        save(_contacts.value + (key to (old ?: Contact(key, addedMs = System.currentTimeMillis())).let { c ->
            c.copy(username = username?.takeIf { Messaging.validUsername(it) } ?: c.username, bio = bio?.let { Messaging.cleanBio(it) } ?: c.bio)
        }))
    }
    @Synchronized fun remove(key: String) = save(_contacts.value - key)
    @Synchronized fun setNick(key: String, nick: String) { val c = _contacts.value[key] ?: return; save(_contacts.value + (key to c.copy(nick = nick.replace(Regex("\\p{Cntrl}"), "").trim().take(40)))) }
    @Synchronized fun setMuted(key: String, muted: Boolean) { val c = _contacts.value[key] ?: Contact(key, addedMs = System.currentTimeMillis()); save(_contacts.value + (key to c.copy(muted = muted))) }
    fun isMuted(key: String) = _contacts.value[key]?.muted == true
    /** A profile card the person sent me ("pc" in a private message): only updates people already known. */
    @Synchronized fun learnProfile(key: String, username: String?, bio: String?) {
        val c = _contacts.value[key] ?: return
        save(_contacts.value + (key to c.copy(username = username?.takeIf { Messaging.validUsername(it) } ?: c.username, bio = bio?.let { Messaging.cleanBio(it) } ?: c.bio)))
    }

    // ---- my own profile extras
    var myUsername: String
        get() = prefs.getString("my_u", "") ?: ""
        set(v) = prefs.edit().putString("my_u", Messaging.cleanUsername(v)).apply()
    var myBio: String
        get() = prefs.getString("my_b", "") ?: ""
        set(v) = prefs.edit().putString("my_b", Messaging.cleanBio(v)).apply()
    /** Read receipts (privacy: off = I neither send nor ask for them). */
    var readReceipts: Boolean
        get() = prefs.getBoolean("rr", true)
        set(v) = prefs.edit().putBoolean("rr", v).apply()

    /** Which contacts already got my profile card (sent once, again when I change it). */
    fun cardSentVersion(key: String) = prefs.getInt("pcv_$key", -1)
    fun markCardSent(key: String, v: Int) = prefs.edit().putInt("pcv_$key", v).apply()
    val cardVersion: Int get() = (myUsername + "|" + myBio).hashCode()
}
