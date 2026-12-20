package ir.ashganharam.app.core.feedback

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * «رأيك / نظر شما» (v1.14, Iraq outreach & feedback). No backend: feedback is stored on the phone, queued while offline,
 * and handed to the user's own browser as a prefilled GitHub issue (or to their mail app) when they choose to send.
 * Pure parts are unit-tested.
 */
object Feedback {
    const val REPO = "lfrydwny437-pixel/ashgan-haram"
    const val EMAIL = "lfrydwny437@gmail.com"
    const val RELEASES_URL = "https://github.com/$REPO/releases/latest"
    val CATEGORIES = listOf("bug", "idea", "map", "mesh", "language", "other")
    const val PROMPT_AFTER_MS = 3L * 24 * 60 * 60 * 1000
    /** GitHub accepts long URLs, but browsers and Android intents get unreliable past ~8 KB. */
    const val MAX_URL = 7000

    data class Item(
        val id: String, val atMs: Long, val stars: Int, val category: String, val text: String,
        val screenshot: String? = null, val sentAtMs: Long = 0L,
    ) {
        val queued get() = sentAtMs == 0L
        fun toJson(): JSONObject = JSONObject().put("id", id).put("at", atMs).put("s", stars).put("c", category).put("t", text)
            .put("sent", sentAtMs).also { o -> screenshot?.let { o.put("shot", it) } }
        companion object {
            fun from(o: JSONObject) = Item(o.getString("id"), o.getLong("at"), o.optInt("s").coerceIn(0, 5), o.optString("c", "other"), o.optString("t"),
                o.optString("shot").takeIf { it.isNotBlank() }, o.optLong("sent"))
        }
    }

    fun valid(stars: Int, category: String, text: String) = stars in 1..5 && category in CATEGORIES && (text.isNotBlank() || stars > 0) && text.length <= 4000

    data class Env(val versionName: String, val sdk: Int, val device: String, val lang: String)

    fun title(i: Item) = "[feedback/" + i.category + "] " + "★".repeat(i.stars) + " " + i.text.lineSequence().firstOrNull().orEmpty().take(60)

    fun body(i: Item, env: Env) = buildString {
        append("**Rating:** ").append(i.stars).append("/5\n")
        append("**Category:** ").append(i.category).append("\n\n")
        append(i.text.trim()).append("\n\n---\n")
        append("App ").append(env.versionName).append(" • Android API ").append(env.sdk).append(" • ").append(env.device).append(" • UI: ").append(env.lang).append('\n')
        if (i.screenshot != null) append("(A screenshot was attached to the e-mail copy; GitHub links cannot carry images.)\n")
        append("_Sent from the app's feedback screen. No personal data is added automatically._")
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Prefilled «new issue» link; the body is shortened (never cut mid-character) to keep the URL under [MAX_URL]. */
    fun issueUrl(i: Item, env: Env): String {
        val base = "https://github.com/$REPO/issues/new?labels=feedback&title=" + enc(title(i)) + "&body="
        var b = body(i, env)
        while (b.isNotEmpty() && base.length + enc(b).length > MAX_URL) b = b.take((b.length * 0.85).toInt()).trimEnd() + "…"
        return base + enc(b)
    }

    fun mailSubject(i: Item) = "Ashgan Haram feedback: " + i.category + " " + i.stars + "/5"

    /** Show the gentle prompt once, after 3 days of use, unless already answered or dismissed. */
    fun shouldPrompt(firstUseMs: Long, now: Long, prompted: Boolean) = !prompted && firstUseMs > 0 && now - firstUseMs >= PROMPT_AFTER_MS
}

class FeedbackStore(context: Context) {
    private val c = context.applicationContext
    private val prefs = c.getSharedPreferences("ashgan_feedback", Context.MODE_PRIVATE)
    val shotDir = File(c.filesDir, "feedback").apply { mkdirs() }
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Feedback.Item>> = _items

    init { if (prefs.getLong("first_use", 0L) == 0L) prefs.edit().putLong("first_use", System.currentTimeMillis()).apply() }
    val firstUse get() = prefs.getLong("first_use", 0L)
    var prompted: Boolean
        get() = prefs.getBoolean("prompted", false)
        set(v) { prefs.edit().putBoolean("prompted", v).apply() }

    private fun load(): List<Feedback.Item> = runCatching {
        val a = JSONArray(prefs.getString("items", "[]")); (0 until a.length()).map { Feedback.Item.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun save(l: List<Feedback.Item>) { _items.value = l; prefs.edit().putString("items", JSONArray().also { a -> l.forEach { a.put(it.toJson()) } }.toString()).apply() }

    fun add(i: Feedback.Item) = save((_items.value + i).takeLast(50))
    fun markSent(id: String, now: Long) = save(_items.value.map { if (it.id == id) it.copy(sentAtMs = now) else it })
    fun remove(id: String) {
        _items.value.firstOrNull { it.id == id }?.screenshot?.let { File(shotDir, it).delete() }
        save(_items.value.filterNot { it.id == id })
    }
    val queued get() = _items.value.filter { it.queued }
}
