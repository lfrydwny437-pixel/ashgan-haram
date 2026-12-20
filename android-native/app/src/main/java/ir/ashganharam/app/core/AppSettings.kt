package ir.ashganharam.app.core

import ir.ashganharam.app.core.i18n.tr

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** A place the user saved on this device. Nothing leaves the phone. */
data class SavedPlace(val id: String, val name: String, val lat: Double, val lon: Double, val kind: String)

data class EssentialItem(val id: String, val label: String, val done: Boolean)

/** Small local settings store (SharedPreferences) exposed as StateFlows for Compose. */
class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("ashgan_settings", Context.MODE_PRIVATE)

    private val _textScale = MutableStateFlow(prefs.getFloat("text_scale", 1f))
    val textScale: StateFlow<Float> = _textScale
    private val _reduceMotion = MutableStateFlow(prefs.getBoolean("reduce_motion", false))
    val reduceMotion: StateFlow<Boolean> = _reduceMotion
    private val _saved = MutableStateFlow(loadSaved())
    val saved: StateFlow<List<SavedPlace>> = _saved
    private val _essentials = MutableStateFlow(loadEssentials())
    val essentials: StateFlow<List<EssentialItem>> = _essentials

    // ---- v1.2 settings (all local; nothing leaves the phone)
    private val flags = HashMap<String, MutableStateFlow<Boolean>>()
    /** A boolean setting as a StateFlow (created on first use with its default). */
    fun flag(key: String, default: Boolean): StateFlow<Boolean> = synchronized(flags) {
        flags.getOrPut(key) { MutableStateFlow(prefs.getBoolean(key, default)) }
    }
    fun setFlag(key: String, value: Boolean) {
        synchronized(flags) { flags.getOrPut(key) { MutableStateFlow(value) } }.value = value
        prefs.edit().putBoolean(key, value).apply()
    }
    fun isOn(key: String, default: Boolean) = flag(key, default).value
    /** True when the user (or the app) has ever stored this key. */
    fun has(key: String) = prefs.contains(key)

    private val _blocked = MutableStateFlow(prefs.getStringSet("blocked_keys", emptySet())!!.toSet())
    /** Locally blocked senders (mesh signing-key ids) and mawkib ids. Their content is hidden on this phone only. */
    val blocked: StateFlow<Set<String>> = _blocked
    fun block(id: String) { _blocked.value = _blocked.value + id; prefs.edit().putStringSet("blocked_keys", _blocked.value).apply() }
    fun unblock(id: String) { _blocked.value = _blocked.value - id; prefs.edit().putStringSet("blocked_keys", _blocked.value).apply() }
    private val _blockedNames = MutableStateFlow(runCatching { JSONObject(prefs.getString("blocked_names", "{}")!!) }.getOrDefault(JSONObject()))
    fun blockedName(id: String): String = _blockedNames.value.optString(id)
    fun block(id: String, label: String) {
        _blockedNames.value = JSONObject(_blockedNames.value.toString()).put(id, label.take(60))
        prefs.edit().putString("blocked_names", _blockedNames.value.toString()).apply()
        block(id)
    }

    // Owner (2026-12-20): Persian is the default on every phone; the device language never switches the UI by itself.
    // Arabic, English and «phone language» stay selectable in Settings.
    private val _langChoice = MutableStateFlow(prefs.getString("lang_choice", "fa") ?: "fa")
    val langChoice: StateFlow<String> = _langChoice
    fun setLangChoice(v: String) { _langChoice.value = v; prefs.edit().putString("lang_choice", v).apply() }

    fun setTextScale(v: Float) { _textScale.value = v; prefs.edit().putFloat("text_scale", v).apply() }
    fun setReduceMotion(v: Boolean) { _reduceMotion.value = v; prefs.edit().putBoolean("reduce_motion", v).apply() }

    fun isSaved(id: String) = _saved.value.any { it.id == id }
    fun toggleSaved(p: SavedPlace) {
        val list = _saved.value.toMutableList()
        if (list.any { it.id == p.id }) list.removeAll { it.id == p.id } else list.add(0, p)
        _saved.value = list
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lon", it.lon).put("kind", it.kind)) }
        prefs.edit().putString("saved_places", arr.toString()).apply()
    }

    private fun loadSaved(): List<SavedPlace> = runCatching {
        val arr = JSONArray(prefs.getString("saved_places", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SavedPlace(o.getString("id"), o.getString("name"), o.getDouble("lat"), o.getDouble("lon"), o.optString("kind"))
        }
    }.getOrDefault(emptyList())

    fun toggleEssential(id: String) { saveEssentials(_essentials.value.map { if (it.id == id) it.copy(done = !it.done) else it }) }
    fun addEssential(label: String) {
        if (label.isBlank()) return
        saveEssentials(_essentials.value + EssentialItem("u" + System.currentTimeMillis(), label.trim().take(80), false))
    }
    fun removeEssential(id: String) { saveEssentials(_essentials.value.filterNot { it.id == id }) }

    private fun saveEssentials(list: List<EssentialItem>) {
        _essentials.value = list
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("label", it.label).put("done", it.done)) }
        prefs.edit().putString("essentials", arr.toString()).apply()
    }

    private fun loadEssentials(): List<EssentialItem> {
        val raw = prefs.getString("essentials", null)
        if (raw != null) return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i -> arr.getJSONObject(i).let { EssentialItem(it.getString("id"), it.getString("label"), it.getBoolean("done")) } }
        }.getOrDefault(emptyList())
        // A suggested starter checklist; the user can edit it freely.
        return listOf(
            tr("گذرنامه و روادید", "جواز السفر والتأشيرة", "Passport and visa"), tr("کپی مدارک (کاغذی)", "نسخ ورقية من المستندات", "Paper copies of documents"), tr("پاوربانک و شارژر", "باور بانك وشاحن", "Power bank and charger"), tr("کفش راحت و جوراب اضافه", "حذاء مريح وجوارب إضافية", "Comfortable shoes and spare socks"),
            tr("داروهای شخصی", "أدويتك الشخصية", "Personal medicines"), tr("بطری آب", "قنينة ماء", "Water bottle"), tr("کیسهٔ خواب سبک", "كيس نوم خفيف", "Light sleeping bag"), tr("چراغ‌قوه", "مصباح يدوي", "Torch"), tr("ماسک و دستمال مرطوب", "كمامة ومناديل مبللة", "Masks and wet wipes"), tr("پول نقد (دینار)", "نقود (دينار)", "Cash (dinars)"),
        ).mapIndexed { i, s -> EssentialItem("d$i", s, false) }
    }
}
