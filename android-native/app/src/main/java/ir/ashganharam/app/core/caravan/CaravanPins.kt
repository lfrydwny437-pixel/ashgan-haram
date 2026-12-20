package ir.ashganharam.app.core.caravan

import org.json.JSONArray
import org.json.JSONObject

/** Roadmap §2.24: caravan pins (tent, water, toilet, ...) shared encrypted with the caravan; per id the newest wins. */
object CaravanPins {
    val TYPES = listOf("tent", "water", "toilet", "food", "meet", "other")
    data class Pin(val id: String, val type: String, val label: String, val lat: Double, val lon: Double, val atMs: Long, val by: String, val deleted: Boolean = false)

    fun toJson(p: Pin) = JSONObject().put("id", p.id).put("ty", p.type).put("lb", p.label).put("lat", p.lat).put("lon", p.lon).put("at", p.atMs).put("by", p.by).put("del", p.deleted)
    /** From a decrypted packet: [signer] is the envelope's signer (the «by» field inside is not trusted). */
    fun fromJson(o: JSONObject, signer: String): Pin? {
        val id = o.optString("id"); val ty = o.optString("ty")
        if (id.length !in 8..40 || ty !in TYPES) return null
        val lat = o.optDouble("lat", Double.NaN); val lon = o.optDouble("lon", Double.NaN)
        if (lat.isNaN() || lon.isNaN() || lat !in 29.0..37.5 || lon !in 38.5..49.6) return null
        return Pin(id, ty, o.optString("lb").replace(Regex("\\p{Cntrl}"), " ").take(60), lat, lon, o.optLong("at"), signer, o.optBoolean("del"))
    }
    /**
     * Merges [p] into [list]: a newer version replaces the older; only the pin's author edits it; the author or a caravan manager
     * ([canManage]) may delete it.
     */
    fun merge(list: List<Pin>, p: Pin, canManage: (String) -> Boolean): List<Pin> {
        val old = list.firstOrNull { it.id == p.id }
        if (old != null) {
            if (p.atMs <= old.atMs) return list
            if (p.by != old.by && !(p.deleted && canManage(p.by))) return list
        }
        return list.filterNot { it.id == p.id } + p.copy(by = old?.by ?: p.by)
    }
    fun listFrom(s: String?): List<Pin> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).map { a.getJSONObject(it) }.mapNotNull { o -> fromJson(o, o.optString("by")) } }.getOrDefault(emptyList())
    fun listToJson(l: List<Pin>) = JSONArray().also { a -> l.takeLast(200).forEach { a.put(toJson(it)) } }.toString()
    fun visible(l: List<Pin>) = l.filter { !it.deleted }
}
