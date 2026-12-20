package ir.ashganharam.app.core.care

import android.content.Context
import ir.ashganharam.app.core.LocalVault
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Local data of N8–N13. Private parts are sealed with LocalVault (hardware key where available). */
class CareStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("ashgan_care", Context.MODE_PRIVATE)

    // ---- N8 cycle calendar (sealed; never on the mesh)
    private val _cycle = MutableStateFlow(loadCycle())
    val cycle: StateFlow<List<Cycle.Entry>> = _cycle
    private fun loadCycle(): List<Cycle.Entry> = prefs.getString("cycle", null)?.let { s -> LocalVault.open(s)?.let { Cycle.listFrom(String(it, Charsets.UTF_8)) } } ?: emptyList()
    private fun saveCycle(l: List<Cycle.Entry>) { _cycle.value = l.sortedBy { it.startDay }; prefs.edit().putString("cycle", LocalVault.seal(Cycle.listToJson(l).toByteArray())).apply() }
    fun startPeriod(day: Long) { val l = _cycle.value.filterNot { it.startDay == day }; saveCycle(l.map { if (it.endDay == null) it.copy(endDay = maxOf(it.startDay, day - 1)) else it } + Cycle.Entry(day, null)) }
    fun endPeriod(day: Long) { saveCycle(_cycle.value.map { if (it.endDay == null) it.copy(endDay = maxOf(it.startDay, day)) else it }) }
    fun removeEntry(start: Long) = saveCycle(_cycle.value.filterNot { it.startDay == start })
    fun clearCycle() { _cycle.value = emptyList(); prefs.edit().remove("cycle").apply() }

    /** Optional PIN for the women's-health section (salted PBKDF2 hash). */
    fun hasPin() = prefs.getString("pin_h", null) != null
    fun setPin(pin: String) {
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        prefs.edit().putString("pin_s", b64(salt)).putString("pin_h", b64(SectionPin.hash(pin, salt))).apply()
    }
    fun checkPin(pin: String): Boolean {
        val s = prefs.getString("pin_s", null) ?: return true; val h = prefs.getString("pin_h", null) ?: return true
        return SectionPin.matches(pin, unb64(s), unb64(h))
    }
    fun clearPin() = prefs.edit().remove("pin_s").remove("pin_h").apply()

    // ---- N11 food timers
    data class Food(val id: String, val label: String, val gotAtMs: Long)
    private val _foods = MutableStateFlow(loadFoods())
    val foods: StateFlow<List<Food>> = _foods
    private fun loadFoods(): List<Food> = runCatching { val a = JSONArray(prefs.getString("foods", "[]")); (0 until a.length()).map { a.getJSONObject(it) }.map { Food(it.getString("id"), it.optString("l"), it.getLong("t")) } }.getOrDefault(emptyList())
    private fun saveFoods(l: List<Food>) { _foods.value = l; prefs.edit().putString("foods", JSONArray().also { a -> l.forEach { a.put(JSONObject().put("id", it.id).put("l", it.label).put("t", it.gotAtMs)) } }.toString()).apply() }
    fun addFood(label: String, gotAtMs: Long): Food { val f = Food(java.util.UUID.randomUUID().toString().take(12), label.take(40), gotAtMs); saveFoods(prune(_foods.value) + f); return f }
    fun removeFood(id: String) = saveFoods(_foods.value.filterNot { it.id == id })
    private fun prune(l: List<Food>) = l.filter { System.currentTimeMillis() - it.gotAtMs < 12L * 60 * 60 * 1000 }
    fun dueFoods(now: Long) = _foods.value.filter { FoodSafety.dueAt(it.gotAtMs) in (now - 5 * 60_000L)..(now + 60_000L) }
    fun nextFoodDue(now: Long) = _foods.value.map { FoodSafety.dueAt(it.gotAtMs) }.filter { it > now }.minOrNull()
    var waterReminder: Boolean
        get() = prefs.getBoolean("water_pack", false)
        set(v) = prefs.edit().putBoolean("water_pack", v).apply()

    // ---- N12 cool-walk plan
    data class SavedPlan(val legs: List<CoolWalk.Leg>, val label: String)
    fun savePlan(p: CoolWalk.Plan, label: String) = prefs.edit().putString("cw", JSONObject().put("lb", label.take(60)).put("legs", JSONArray().also { a -> p.legs.forEach { a.put(JSONObject().put("s", it.startMs).put("e", it.endMs).put("k", it.km)) } }).toString()).apply()
    fun plan(): SavedPlan? = runCatching { val o = JSONObject(prefs.getString("cw", null) ?: return null); val a = o.getJSONArray("legs")
        SavedPlan((0 until a.length()).map { a.getJSONObject(it) }.map { CoolWalk.Leg(it.getLong("s"), it.getLong("e"), it.getDouble("k")) }, o.optString("lb")) }.getOrNull()
    fun clearPlan() = prefs.edit().remove("cw").apply()

    // ---- N13 helper role
    var helperRole: Boolean
        get() = prefs.getBoolean("helper_role", false)
        set(v) = prefs.edit().putBoolean("helper_role", v).apply()

    // ---- N10 phone identifiers (sealed)
    data class Ids(val imei1: String, val imei2: String, val serial: String, val model: String, val note: String)
    fun ids(): Ids? = prefs.getString("ids", null)?.let { LocalVault.open(it) }?.let { runCatching { val o = JSONObject(String(it, Charsets.UTF_8)); Ids(o.optString("i1"), o.optString("i2"), o.optString("sn"), o.optString("m"), o.optString("n")) }.getOrNull() }
    fun saveIds(i: Ids) = prefs.edit().putString("ids", LocalVault.seal(JSONObject().put("i1", i.imei1).put("i2", i.imei2).put("sn", i.serial).put("m", i.model).put("n", i.note).toString().toByteArray())).apply()

    // Backup: Backup.kt copies "ashgan_care" (cycle and ids opened and re-sealed like the medical profile).

    private fun b64(b: ByteArray) = android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP)
    private fun unb64(s: String) = android.util.Base64.decode(s, android.util.Base64.NO_WRAP)
}
