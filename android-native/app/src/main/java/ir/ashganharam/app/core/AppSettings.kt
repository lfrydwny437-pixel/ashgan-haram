package ir.ashganharam.app.core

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
            "گذرنامه و روادید", "کپی مدارک (کاغذی)", "پاوربانک و شارژر", "کفش راحت و جوراب اضافه",
            "داروهای شخصی", "بطری آب", "کیسهٔ خواب سبک", "چراغ‌قوه", "ماسک و دستمال مرطوب", "پول نقد (دینار)",
        ).mapIndexed { i, s -> EssentialItem("d$i", s, false) }
    }
}
